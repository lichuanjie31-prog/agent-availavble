package com.youkeda.assistant.channel.wechat.session;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.github.wechat.ilink.sdk.core.context.ResumeContext;
import com.youkeda.assistant.bootstrap.config.WeChatClientProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;

/**
 * ResumeContext 编解码器（支持 AES-256-GCM 加密）
 *
 * <p>负责将微信 SDK 的 ResumeContext 对象序列化为可存储的字符串，
 * 以及从存储的字符串反序列化为 ResumeContext 对象。
 *
 * <p>存储格式（通过前缀区分）：
 * <ul>
 *   <li>{@code plain:base64json} → 明文模式（未配置密钥时，仅限本地开发）</li>
 *   <li>{@code v1:base64(iv+encrypted)} → AES-256-GCM 加密模式（生产环境）</li>
 * </ul>
 *
 * <p>加密流程（encode）：
 * <pre>
 *   ResumeContext → SavedResumeContext → JSON bytes
 *       → AES-256-GCM 加密（随机12字节IV）
 *       → IV || 密文 拼接
 *       → Base64 编码
 *       → "v1:" + base64
 * </pre>
 *
 * <p>解密流程（decode）：
 * <pre>
 *   "v1:base64" → Base64 解码
 *       → 拆分 IV（前12字节）和密文
 *       → AES-256-GCM 解密
 *       → JSON bytes → SavedResumeContext → ResumeContext
 * </pre>
 *
 * @see ResumeContextStore 使用此编解码器
 * @see SavedResumeContext 序列化中间对象
 * @see ResumeContextMapper ResumeContext ↔ SavedResumeContext 映射
 */
@Component
public class ResumeContextCodec {
    private static final Logger log = LoggerFactory.getLogger(ResumeContextCodec.class);

    /** 安全随机数生成器（用于生成 IV） */
    private static final SecureRandom RANDOM = new SecureRandom();

    private final ObjectMapper objectMapper;
    private final ResumeContextMapper mapper;

    /**
     * AES-256 密钥（32字节）
     *
     * <p>由 WECHAT_SESSION_SECRET 经 SHA-256 哈希得到。
     * 为 null 时表示未配置密钥，使用明文模式。
     */
    private final byte[] key;

    public ResumeContextCodec(ObjectMapper objectMapper, ResumeContextMapper mapper,
                              WeChatClientProperties properties) {
        this.objectMapper = objectMapper;
        this.mapper = mapper;
        String secret = properties.getSessionSecret();
        this.key = secret == null || secret.isBlank() ? null : sha256(secret);
        if (this.key == null) {
            log.warn("WECHAT_SESSION_SECRET 未配置，ResumeContext 将以可解码形式保存，仅适合本地开发");
        }
    }

    /**
     * 编码：ResumeContext → 存储字符串
     *
     * @param context 微信 SDK 的 ResumeContext 对象
     * @return 编码后的字符串（plain: 或 v1: 前缀）
     */
    public String encode(ResumeContext context) {
        try {
            // 1. 序列化为 JSON bytes
            byte[] json = objectMapper.writeValueAsBytes(mapper.toSaved(context));

            // 2. 未配置密钥 → 明文模式
            if (key == null) return "plain:" + Base64.getEncoder().encodeToString(json);

            // 3. AES-256-GCM 加密
            byte[] iv = new byte[12];
            RANDOM.nextBytes(iv);
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(key, "AES"),
                    new GCMParameterSpec(128, iv));
            byte[] encrypted = cipher.doFinal(json);

            // 4. IV || 密文 拼接
            byte[] payload = new byte[iv.length + encrypted.length];
            System.arraycopy(iv, 0, payload, 0, iv.length);
            System.arraycopy(encrypted, 0, payload, iv.length, encrypted.length);

            // 5. Base64 编码 + 版本前缀
            return "v1:" + Base64.getEncoder().encodeToString(payload);
        } catch (Exception e) {
            throw new IllegalStateException("无法保存微信 ResumeContext", e);
        }
    }

    /**
     * 解码：存储字符串 → ResumeContext
     *
     * @param encoded 编码后的字符串（plain: 或 v1: 前缀）
     * @return 解码后的 ResumeContext 对象
     * @throws IllegalStateException 密钥不匹配或数据损坏
     */
    public ResumeContext decode(String encoded) {
        try {
            byte[] json;

            if (encoded.startsWith("plain:")) {
                // 明文模式：Base64 解码即可
                json = Base64.getDecoder().decode(encoded.substring(6));
            } else if (encoded.startsWith("v1:")) {
                // 加密模式：AES-256-GCM 解密
                if (key == null) throw new IllegalStateException("缺少 WECHAT_SESSION_SECRET");

                // Base64 解码
                byte[] payload = Base64.getDecoder().decode(encoded.substring(3));

                // 拆分 IV（前12字节）和密文
                byte[] iv = java.util.Arrays.copyOfRange(payload, 0, 12);
                byte[] encrypted = java.util.Arrays.copyOfRange(payload, 12, payload.length);

                // AES-256-GCM 解密
                Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
                cipher.init(Cipher.DECRYPT_MODE, new SecretKeySpec(key, "AES"),
                        new GCMParameterSpec(128, iv));
                json = cipher.doFinal(encrypted);
            } else {
                throw new IllegalArgumentException("未知 ResumeContext 编码版本");
            }

            // 反序列化 JSON → SavedResumeContext → ResumeContext
            SavedResumeContext saved = objectMapper.readValue(json, SavedResumeContext.class);
            return mapper.fromSaved(saved);
        } catch (Exception e) {
            throw new IllegalStateException("无法读取微信 ResumeContext", e);
        }
    }

    /** SHA-256 哈希（将密钥字符串转为32字节密钥） */
    private static byte[] sha256(String value) {
        try {
            return MessageDigest.getInstance("SHA-256")
                    .digest(value.getBytes(StandardCharsets.UTF_8));
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }
}
