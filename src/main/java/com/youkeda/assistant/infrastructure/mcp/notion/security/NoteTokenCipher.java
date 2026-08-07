package com.youkeda.assistant.infrastructure.mcp.notion.security;

import com.youkeda.assistant.infrastructure.mcp.notion.NotionMcpProperties;
import org.springframework.stereotype.Component;

import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;

@Component
public final class NoteTokenCipher {
    private static final int GCM_TAG_BITS = 128;
    private static final int NONCE_BYTES = 12;
    private final NotionMcpProperties properties;
    private final SecureRandom random = new SecureRandom();

    public NoteTokenCipher(NotionMcpProperties properties) {
        this.properties = properties;
    }

    public String encrypt(String value) {
        if (value == null || value.isBlank()) return "";
        try {
            byte[] nonce = new byte[NONCE_BYTES];
            random.nextBytes(nonce);
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE, key(), new GCMParameterSpec(GCM_TAG_BITS, nonce));
            byte[] encrypted = cipher.doFinal(value.getBytes(StandardCharsets.UTF_8));
            return Base64.getUrlEncoder().withoutPadding().encodeToString(nonce) + "."
                    + Base64.getUrlEncoder().withoutPadding().encodeToString(encrypted);
        } catch (Exception error) {
            throw new IllegalStateException("Notion 凭证加密失败", error);
        }
    }

    public String decrypt(String value) {
        if (value == null || value.isBlank()) return "";
        try {
            String[] parts = value.split("\\.", 2);
            byte[] nonce = Base64.getUrlDecoder().decode(parts[0]);
            byte[] encrypted = Base64.getUrlDecoder().decode(parts[1]);
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE, key(), new GCMParameterSpec(GCM_TAG_BITS, nonce));
            return new String(cipher.doFinal(encrypted), StandardCharsets.UTF_8);
        } catch (Exception error) {
            throw new IllegalStateException("Notion 凭证解密失败，请检查 NOTE_TOKEN_SECRET", error);
        }
    }

    private SecretKeySpec key() throws Exception {
        String secret = properties.getTokenSecret();
        if (secret == null || secret.length() < 16) {
            throw new IllegalStateException("请配置至少 16 个字符的 NOTE_TOKEN_SECRET");
        }
        byte[] digest = MessageDigest.getInstance("SHA-256")
                .digest(secret.getBytes(StandardCharsets.UTF_8));
        return new SecretKeySpec(digest, "AES");
    }
}
