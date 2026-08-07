package com.youkeda.assistant.channel.wechat.session;

import com.github.wechat.ilink.sdk.ILinkClient;
import com.github.wechat.ilink.sdk.core.context.ResumeContext;
import com.github.wechat.ilink.sdk.core.login.LoginContext;
import com.youkeda.assistant.channel.wechat.message.model.WeChatAccount;
import com.youkeda.assistant.channel.wechat.message.model.WeChatAccountStatus;
import com.youkeda.assistant.infrastructure.persistence.repository.WeChatAccountRepository;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;

/**
 * 微信会话恢复上下文持久化存储
 *
 * <p>负责将 ILinkClient 的登录凭证（ResumeContext）保存到 MySQL，
 * 使得服务重启后可以免扫码恢复登录。
 *
 * <p>核心流程：
 * <pre>
 *   保存：ILinkClient.exportResumeContext() → ResumeContextCodec.encode() → MySQL
 *   加载：MySQL → ResumeContextCodec.decode() → ResumeContext → ILinkClient.builder().resumeContext()
 * </pre>
 *
 * <p>加密策略：
 * <ul>
 *   <li>配置了 WECHAT_SESSION_SECRET → AES-256-GCM 加密存储（生产环境）</li>
 *   <li>未配置 → Base64 明文存储（仅限本地开发）</li>
 * </ul>
 *
 * @see ResumeContextCodec 负责编解码和加密
 * @see WeChatClientManager 调用 save/load/status 方法
 */
@Component
public class ResumeContextStore {

    /** 账号持久化仓库 */
    private final WeChatAccountRepository repository;

    /** ResumeContext 编解码器（支持 AES 加密和明文两种模式） */
    private final ResumeContextCodec codec;

    public ResumeContextStore(WeChatAccountRepository repository, ResumeContextCodec codec) {
        this.repository = repository;
        this.codec = codec;
    }

    /**
     * 从 MySQL 加载 ResumeContext
     *
     * @param account 账号实体（包含加密的 resumeContext 字段）
     * @return 解密后的 ResumeContext，如果没有保存过则返回 null
     */
    public ResumeContext load(WeChatAccount account) {
        if (account.getResumeContext() == null || account.getResumeContext().isBlank()) return null;
        return codec.decode(account.getResumeContext());
    }

    /**
     * 保存 ResumeContext 到 MySQL（登录成功后或定时检查点调用）
     *
     * <p>同时更新：
     * <ul>
     *   <li>botId / botUserId → 用于防重复登录检查</li>
     *   <li>resumeContext → 加密的登录凭证</li>
     *   <li>status → ONLINE</li>
     *   <li>lastActiveAt / updatedAt → 当前时间</li>
     * </ul>
     *
     * @param accountId 账号ID
     * @param client    ILinkClient 实例（用于导出 ResumeContext）
     */
    @Transactional
    public void save(String accountId, ILinkClient client) {
        WeChatAccount account = repository.findById(accountId).orElseThrow();
        ResumeContext context = client.exportResumeContext();
        LoginContext login = context.getLoginContext();
        account.setBotId(login.getBotId());
        account.setBotUserId(login.getUserId());
        account.setResumeContext(codec.encode(context));
        account.setStatus(WeChatAccountStatus.ONLINE);
        account.setLastError(null);
        account.setLastActiveAt(Instant.now());
        account.setUpdatedAt(Instant.now());
        repository.save(account);
    }

    /**
     * 更新账号状态到 MySQL
     *
     * <p>用于状态变化时同步持久化（如 OFFLINE、RELOGIN_REQUIRED 等）。
     * 错误信息会被截断到 2000 字符以防止数据库字段溢出。
     *
     * @param accountId 账号ID
     * @param status    新状态
     * @param error     错误信息（可为 null）
     */
    @Transactional
    public void status(String accountId, WeChatAccountStatus status, String error) {
        repository.findById(accountId).ifPresent(account -> {
            account.setStatus(status);
            account.setLastError(limit(error));
            account.setUpdatedAt(Instant.now());
            repository.save(account);
        });
    }

    /** 截断错误信息到 2000 字符 */
    private static String limit(String value) {
        if (value == null || value.length() <= 2000) return value;
        return value.substring(0, 2000);
    }
}
