package com.youkeda.assistant.channel.wechat.client;

import com.github.wechat.ilink.sdk.ILinkClient;
import com.github.wechat.ilink.sdk.core.context.ResumeContext;
import com.github.wechat.ilink.sdk.core.listener.OnDisconnectListener;
import com.github.wechat.ilink.sdk.core.listener.OnLoginListener;
import com.github.wechat.ilink.sdk.core.login.LoginContext;
import com.youkeda.assistant.bootstrap.config.WeChatClientProperties;
import com.youkeda.assistant.channel.wechat.message.model.WeChatAccount;
import com.youkeda.assistant.channel.wechat.message.model.WeChatAccountStatus;
import com.youkeda.assistant.channel.wechat.account.dto.WeChatSessionResponse;
import com.youkeda.assistant.infrastructure.persistence.repository.WeChatAccountRepository;
import com.youkeda.assistant.channel.wechat.listener.WeChatMessageListenerFactory;
import com.youkeda.assistant.channel.wechat.session.ResumeContextStore;
import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.beans.factory.annotation.Qualifier;

import java.io.IOException;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;

/**
 * 微信多账号客户端管理器（核心中枢）
 *
 * <p>职责：管理所有微信账号的完整生命周期，包括：
 * <ul>
 *   <li>创建登录会话（扫码登录）</li>
 *   <li>自动恢复已登录账号（服务重启后免扫码）</li>
 *   <li>每个账号独立的虚拟线程轮询消息</li>
 *   <li>断线重连、状态同步、会话持久化</li>
 *   <li>防重复登录（同一微信号不能同时登录多个 accountId）</li>
 * </ul>
 *
 * <p>核心数据结构：
 * <pre>
 *   sessions: Map&lt;accountId, WeChatClientSession&gt;
 *   ┌─────────────┐ ┌─────────────┐ ┌─────────────┐
 *   │ Session A   │ │ Session B   │ │ Session C   │
 *   │ accountId=A │ │ accountId=B │ │ accountId=C │
 *   │ client=...  │ │ client=...  │ │ client=...  │
 *   │ status=ONLINE│ │ status=SCAN │ │ status=OFFLINE│
 *   │ poller=Thread│ │ poller=Thread│ │ poller=null │
 *   └─────────────┘ └─────────────┘ └─────────────┘
 * </pre>
 *
 * <p>消息处理链路：
 * <pre>
 *   虚拟线程 poller → client.getUpdates()
 *       → WeChatMessageListener.onMessages()
 *           → WeChatMessageDispatcher.submit() (并发控制)
 *               → MessageHandler.handle() (Agent处理)
 *                   → WeChatClientRouter.sendText() (通过accountId路由回复)
 * </pre>
 *
 * @see WeChatClientSession 单个账号的运行时状态
 * @see WeChatClientRegistry 在线客户端注册表
 * @see WeChatClientRouter 消息发送路由器
 * @see WeChatMessageDispatcher 消息并发控制器
 */
@Component
public class WeChatClientManager {
    private static final Logger log = LoggerFactory.getLogger(WeChatClientManager.class);

    /**
     * 运行时会话表：accountId → WeChatClientSession
     * 每个在线的微信账号在这里有一个对应的 Session，包含 ILinkClient 实例和轮询线程。
     * 服务重启后此 Map 为空，需要通过 restoreAll() 从 MySQL 恢复。
     */
    private final Map<String, WeChatClientSession> sessions = new ConcurrentHashMap<>();

    /**
     * 延迟检查点任务表：accountId → ScheduledFuture
     * 用于防抖保存：每次收到消息后延迟 1 秒再保存 ResumeContext，
     * 避免高频消息导致频繁写 MySQL。
     */
    private final Map<String, ScheduledFuture<?>> pendingCheckpoints = new ConcurrentHashMap<>();

    /** 账号持久化仓库（MySQL） */
    private final WeChatAccountRepository repository;

    /** 会话恢复上下文存储（负责 ResumeContext 的加密/解密/持久化） */
    private final ResumeContextStore contextStore;

    /** ILinkClient 工厂（每次调用创建一个全新的微信 SDK 客户端） */
    private final WeChatClientFactory clientFactory;

    /** 消息监听器工厂（为每个 accountId 创建独立的消息监听器） */
    private final WeChatMessageListenerFactory listenerFactory;

    /** 在线客户端注册表（accountId → ILinkClient 的轻量级路由表） */
    private final WeChatClientRegistry registry;

    /** 定时任务调度器（用于延迟保存会话、二维码过期等） */
    private final ScheduledExecutorService scheduler;

    /** 配置属性（最大账号数、并发数、超时时间等） */
    private final WeChatClientProperties properties;

    public WeChatClientManager(WeChatAccountRepository repository,
                               ResumeContextStore contextStore,
                               WeChatClientFactory clientFactory,
                               WeChatMessageListenerFactory listenerFactory,
                               WeChatClientRegistry registry,
                               @Qualifier("weChatSessionScheduler") ScheduledExecutorService weChatSessionScheduler,
                               WeChatClientProperties properties) {
        this.repository = repository;
        this.contextStore = contextStore;
        this.clientFactory = clientFactory;
        this.listenerFactory = listenerFactory;
        this.registry = registry;
        this.scheduler = weChatSessionScheduler;
        this.properties = properties;
    }

    // ==================== 公开 API ====================

    /**
     * 创建一个新的微信登录会话（发起扫码登录）
     *
     * <p>流程：
     * <ol>
     *   <li>检查账号数量是否达到上限（默认20个）</li>
     *   <li>生成 UUID 作为 accountId，保存到 MySQL</li>
     *   <li>创建 ILinkClient 实例，注册到 Registry</li>
     *   <li>调用 SDK 发起扫码登录，获取二维码内容</li>
     *   <li>启动虚拟线程轮询消息</li>
     *   <li>调度二维码过期检查（默认3分钟）</li>
     * </ol>
     *
     * @param displayName 账号显示名称（如"客服1"）
     * @return 登录会话响应（包含二维码URL）
     * @throws IllegalStateException 账号数量已达上限
     */
    public synchronized WeChatSessionResponse createLoginSession(String displayName) {
        if (repository.countByEnabledTrue() >= properties.getMaxAccounts()) {
            throw new IllegalStateException("微信账号数量已达到上限: " + properties.getMaxAccounts());
        }
        Instant now = Instant.now();
        WeChatAccount account = new WeChatAccount();
        account.setAccountId(UUID.randomUUID().toString());
        account.setDisplayName(normalizeName(displayName));
        account.setStatus(WeChatAccountStatus.WAITING_FOR_SCAN);
        account.setEnabled(true);
        account.setCreatedAt(now);
        account.setUpdatedAt(now);
        repository.save(account);
        startLogin(account);
        return view(account.getAccountId());
    }

    /**
     * 批量创建微信登录会话
     *
     * @param displayNamePrefix 显示名称前缀（如"客服"，实际名称为"客服1"、"客服2"...）
     * @param count 要创建的账号数量
     * @return 登录会话响应列表
     * @throws IllegalStateException 剩余名额不足
     */
    public synchronized List<WeChatSessionResponse> createLoginSessions(
            String displayNamePrefix, int count) {
        long current = repository.countByEnabledTrue();
        if (current + count > properties.getMaxAccounts()) {
            throw new IllegalStateException("剩余账号名额不足，最多允许 "
                    + properties.getMaxAccounts() + " 个账号");
        }
        java.util.ArrayList<WeChatSessionResponse> result = new java.util.ArrayList<>(count);
        for (int index = 1; index <= count; index++) {
            String name = count == 1 ? displayNamePrefix : displayNamePrefix + index;
            result.add(createLoginSession(name));
        }
        return List.copyOf(result);
    }

    /**
     * 重新登录指定账号（清除恢复上下文，重新扫码）
     *
     * <p>使用场景：账号掉线后需要重新扫码登录。
     * 会先停止当前运行时，清除 ResumeContext，然后重新发起扫码。
     *
     * @param accountId 要重新登录的账号ID
     * @return 登录会话响应
     */
    public synchronized WeChatSessionResponse relogin(String accountId) {
        WeChatAccount account = repository.findById(accountId)
                .orElseThrow(() -> new IllegalArgumentException("微信账号不存在: " + accountId));
        // 如果账号已禁用，检查是否还有名额
        if (!account.isEnabled()
                && repository.countByEnabledTrue() >= properties.getMaxAccounts()) {
            throw new IllegalStateException("微信账号数量已达到上限: " + properties.getMaxAccounts());
        }
        stopRuntime(accountId, false);
        account.setResumeContext(null);
        account.setBotId(null);
        account.setBotUserId(null);
        account.setEnabled(true);
        account.setStatus(WeChatAccountStatus.WAITING_FOR_SCAN);
        account.setLastError(null);
        account.setUpdatedAt(Instant.now());
        repository.save(account);
        startLogin(account);
        return view(accountId);
    }

    /**
     * 恢复所有已启用且有 ResumeContext 的账号（服务启动时调用）
     *
     * <p>这是实现"服务重启后免扫码"的关键方法。
     * 从 MySQL 加载每个账号的 ResumeContext（加密的登录凭证），
     * 注入到新的 ILinkClient 中，直接恢复登录状态。
     *
     * <p>恢复失败的账号会被标记为 RELOGIN_REQUIRED，需要手动重新扫码。
     */
    public void restoreAll() {
        if (!properties.isAutoRestore()) return;
        for (WeChatAccount account : repository.findByEnabledTrueOrderByCreatedAtAsc()) {
            if (account.getResumeContext() == null || account.getResumeContext().isBlank()) continue;
            if (sessions.containsKey(account.getAccountId())) continue;
            try {
                ResumeContext context = contextStore.load(account);
                startRestored(account, context);
            } catch (Exception e) {
                log.error("恢复微信账号失败: accountId={}", account.getAccountId(), e);
                contextStore.status(account.getAccountId(),
                        WeChatAccountStatus.RELOGIN_REQUIRED, e.toString());
            }
        }
    }

    /** 列出所有账号（按创建时间排序） */
    public List<WeChatSessionResponse> list() {
        return repository.findAll().stream()
                .sorted(Comparator.comparing(WeChatAccount::getCreatedAt,
                        Comparator.nullsLast(Comparator.naturalOrder())))
                .map(account -> view(account.getAccountId()))
                .toList();
    }

    /** 获取单个账号详情 */
    public WeChatSessionResponse get(String accountId) {
        return view(accountId);
    }

    /** 重命名账号 */
    public synchronized WeChatSessionResponse rename(String accountId, String displayName) {
        WeChatAccount account = repository.findById(accountId)
                .orElseThrow(() -> new IllegalArgumentException("微信账号不存在: " + accountId));
        account.setDisplayName(normalizeName(displayName));
        account.setUpdatedAt(Instant.now());
        repository.save(account);
        return view(accountId);
    }

    /**
     * 获取待扫描的二维码内容
     *
     * @param accountId 账号ID
     * @return 二维码内容（URL 或文本）
     * @throws IllegalStateException 没有待扫描二维码或已过期
     */
    public String requireQrCode(String accountId) {
        WeChatClientSession session = sessions.get(accountId);
        if (session == null || session.getQrCodeContent() == null) {
            throw new IllegalStateException("该账号当前没有待扫描二维码");
        }
        if (session.getQrCodeExpiresAt() != null
                && Instant.now().isAfter(session.getQrCodeExpiresAt())) {
            throw new IllegalStateException("二维码已过期，请重新申请登录");
        }
        return session.getQrCodeContent();
    }

    /**
     * 停止指定账号（停止轮询线程，注销客户端，标记为已停止）
     *
     * @param accountId 账号ID
     */
    public synchronized void stop(String accountId) {
        WeChatAccount account = repository.findById(accountId)
                .orElseThrow(() -> new IllegalArgumentException("微信账号不存在: " + accountId));
        stopRuntime(accountId, true);
        account.setEnabled(false);
        account.setStatus(WeChatAccountStatus.STOPPED);
        account.setUpdatedAt(Instant.now());
        repository.save(account);
    }

    // ==================== 内部方法：登录流程 ====================

    /**
     * 发起扫码登录流程
     *
     * <p>完整流程：
     * <pre>
     *   1. buildClient() → 创建 ILinkClient（注入消息/登录/断连监听器）
     *   2. 创建 WeChatClientSession → 放入 sessions Map
     *   3. registry.register() → 注册到在线客户端路由表
     *   4. client.executeLogin() → SDK 发起扫码，返回二维码内容
     *   5. startPoller() → 启动虚拟线程持续拉取消息
     *   6. scheduler.schedule(expireLogin) → 3分钟后检查二维码是否过期
     * </pre>
     */
    private void startLogin(WeChatAccount account) {
        String accountId = account.getAccountId();
        ILinkClient client = buildClient(accountId, null);
        WeChatClientSession session = new WeChatClientSession(
                accountId, client, WeChatAccountStatus.WAITING_FOR_SCAN);
        sessions.put(accountId, session);
        registry.register(accountId, client);
        try {
            String qrCode = client.executeLogin();
            Instant expiresAt = Instant.now().plus(properties.getLoginTimeout());
            session.setQrCodeContent(qrCode);
            session.setQrCodeExpiresAt(expiresAt);
            startPoller(session);
            // 调度二维码过期检查（默认3分钟后）
            scheduler.schedule(() -> expireLogin(accountId),
                    properties.getLoginTimeout().toMillis(), TimeUnit.MILLISECONDS);
        } catch (Exception e) {
            fail(accountId, WeChatAccountStatus.FAILED, e);
            stopRuntime(accountId, false);
            throw e;
        }
    }

    /**
     * 从 ResumeContext 恢复已登录账号（服务重启时调用）
     *
     * <p>与 startLogin 的区别：不需要扫码，直接用保存的登录凭证恢复。
     * 状态直接设为 ONLINE，而不是 WAITING_FOR_SCAN。
     */
    private void startRestored(WeChatAccount account, ResumeContext context) {
        String accountId = account.getAccountId();
        ILinkClient client = buildClient(accountId, context);
        WeChatClientSession session = new WeChatClientSession(
                accountId, client, WeChatAccountStatus.ONLINE);
        sessions.put(accountId, session);
        registry.register(accountId, client);
        contextStore.status(accountId, WeChatAccountStatus.ONLINE, null);
        startPoller(session);
        log.info("已恢复微信账号: accountId={}, botId={}", accountId, account.getBotId());
    }

    /**
     * 构建 ILinkClient 实例
     *
     * @param accountId    账号ID（用于绑定监听器）
     * @param resumeContext 恢复上下文（首次登录为 null，恢复登录时从 MySQL 加载）
     * @return 全新的 ILinkClient 实例
     */
    private ILinkClient buildClient(String accountId, ResumeContext resumeContext) {
        return clientFactory.create(resumeContext, listenerFactory.create(accountId),
                loginListener(accountId), disconnectListener(accountId));
    }

    // ==================== 内部方法：监听器 ====================

    /**
     * 创建登录结果监听器
     *
     * <p>登录成功 → handleLoginSuccess()（检查重复登录、保存会话）
     * <p>登录失败 → 标记为 RELOGIN_REQUIRED
     */
    private OnLoginListener loginListener(String accountId) {
        return new OnLoginListener() {
            @Override
            public void onLoginSuccess(LoginContext loginContext) {
                handleLoginSuccess(accountId, loginContext);
            }

            @Override
            public void onLoginFailure(Throwable throwable) {
                fail(accountId, WeChatAccountStatus.RELOGIN_REQUIRED, throwable);
            }
        };
    }

    /**
     * 处理登录成功事件
     *
     * <p>关键逻辑：
     * <ol>
     *   <li>防重复登录：检查同一 botId 是否已被其他 accountId 登录</li>
     *   <li>更新会话状态为 ONLINE</li>
     *   <li>清除二维码内容</li>
     *   <li>保存 ResumeContext 到 MySQL（用于服务重启后恢复）</li>
     * </ol>
     */
    private synchronized void handleLoginSuccess(String accountId, LoginContext loginContext) {
        // 防重复登录：检查同一微信号是否已在其他 accountId 下登录
        var duplicate = repository.findByBotId(loginContext.getBotId())
                .filter(existing -> !existing.getAccountId().equals(accountId))
                .filter(WeChatAccount::isEnabled);
        if (duplicate.isPresent()) {
            fail(accountId, WeChatAccountStatus.FAILED,
                    new IllegalStateException("该微信账号已经登录: "
                            + duplicate.get().getAccountId()));
            scheduler.execute(() -> stopRuntime(accountId, false));
            return;
        }
        WeChatClientSession session = sessions.get(accountId);
        if (session == null) return;
        try {
            session.setStatus(WeChatAccountStatus.ONLINE);
            session.setQrCodeContent(null);
            session.setQrCodeExpiresAt(null);
            // 保存 ResumeContext，下次服务重启可免扫码恢复
            contextStore.save(accountId, session.getClient());
            log.info("微信扫码登录成功: accountId={}, botId={}",
                    accountId, loginContext.getBotId());
        } catch (Exception e) {
            fail(accountId, WeChatAccountStatus.FAILED, e);
            scheduler.execute(() -> stopRuntime(accountId, false));
        }
    }

    /**
     * 创建断线重连监听器
     *
     * <p>SDK 内置自动重连机制，此监听器负责同步状态到运行时和 MySQL：
     * <ul>
     *   <li>onDisconnect → 标记 OFFLINE</li>
     *   <li>onReconnectStart → 标记 OFFLINE + 重连次数</li>
     *   <li>onReconnectSuccess → 标记 ONLINE</li>
     *   <li>onReconnectFailed → 标记 RELOGIN_REQUIRED（需重新扫码）</li>
     * </ul>
     */
    private OnDisconnectListener disconnectListener(String accountId) {
        return new OnDisconnectListener() {
            @Override public void onDisconnect(Throwable throwable) {
                runtimeStatus(accountId, WeChatAccountStatus.OFFLINE,
                        throwable == null ? null : throwable.toString());
                contextStore.status(accountId, WeChatAccountStatus.OFFLINE,
                        throwable == null ? null : throwable.toString());
            }
            @Override public void onReconnectStart(int attempt) {
                runtimeStatus(accountId, WeChatAccountStatus.OFFLINE,
                        "正在进行第 " + attempt + " 次重连");
                contextStore.status(accountId, WeChatAccountStatus.OFFLINE,
                        "正在进行第 " + attempt + " 次重连");
            }
            @Override public void onReconnectSuccess() {
                runtimeStatus(accountId, WeChatAccountStatus.ONLINE, null);
                contextStore.status(accountId, WeChatAccountStatus.ONLINE, null);
            }
            @Override public void onReconnectFailed(Throwable throwable) {
                fail(accountId, WeChatAccountStatus.RELOGIN_REQUIRED, throwable);
            }
        };
    }

    // ==================== 内部方法：消息轮询 ====================

    /**
     * 启动消息轮询虚拟线程
     *
     * <p>使用 Java 21 虚拟线程（轻量级，可同时运行数十个）。
     * 每个账号一个独立的虚拟线程，线程名格式：wechat-poller-{accountId}
     */
    private void startPoller(WeChatClientSession session) {
        Thread poller = Thread.ofVirtual().name("wechat-poller-" + session.getAccountId())
                .start(() -> poll(session));
        session.setPoller(poller);
    }

    /**
     * 消息轮询主循环
     *
     * <p>持续调用 client.getUpdates() 拉取新消息。
     * SDK 内部会触发 OnMessageListener.onMessages()，进而调用 WeChatMessageListener。
     *
     * <p>异常处理：
     * <ul>
     *   <li>IOException → 临时离线，等待1秒后重试（SDK 会自动重连）</li>
     *   <li>ExecutionException → 登录凭证失效，需重新扫码</li>
     *   <li>其他异常 → 标记为 FAILED</li>
     * </ul>
     */
    private void poll(WeChatClientSession session) {
        ILinkClient client = session.getClient();
        try {
            // 等待登录完成（扫码登录是异步的）
            if (!client.isLoggedIn()) client.getLoginFuture().get();
            // 持续拉取消息
            while (!Thread.currentThread().isInterrupted() && client.isLoggedIn()) {
                try {
                    client.getUpdates();
                    session.setStatus(WeChatAccountStatus.ONLINE);
                    scheduleCheckpoint(session.getAccountId());
                } catch (IOException e) {
                    // 临时网络异常，标记离线后继续重试
                    session.setStatus(WeChatAccountStatus.OFFLINE);
                    session.setLastError(e.toString());
                    contextStore.status(session.getAccountId(), WeChatAccountStatus.OFFLINE,
                            e.toString());
                    Thread.sleep(1000);
                }
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (ExecutionException e) {
            // 登录 Future 异常，说明登录凭证失效
            fail(session.getAccountId(), WeChatAccountStatus.RELOGIN_REQUIRED, e.getCause());
        } catch (Exception e) {
            fail(session.getAccountId(), WeChatAccountStatus.FAILED, e);
        }
    }

    // ==================== 内部方法：会话持久化 ====================

    /**
     * 调度延迟检查点（防抖保存）
     *
     * <p>每次收到消息后调用，延迟 {@code resumeSaveDelay}（默认1秒）再保存 ResumeContext。
     * 如果在延迟期间又收到新消息，会取消旧的检查点，重新调度。
     * 这样可以避免高频消息导致频繁写 MySQL。
     */
    private void scheduleCheckpoint(String accountId) {
        ScheduledFuture<?> previous = pendingCheckpoints.get(accountId);
        if (previous != null) previous.cancel(false);
        ScheduledFuture<?> next = scheduler.schedule(() -> {
            WeChatClientSession session = sessions.get(accountId);
            if (session != null && session.getClient().isLoggedIn()) {
                try {
                    contextStore.save(accountId, session.getClient());
                } catch (Exception e) {
                    log.error("保存微信会话失败: accountId={}", accountId, e);
                }
            }
            pendingCheckpoints.remove(accountId);
        }, properties.getResumeSaveDelay().toMillis(), TimeUnit.MILLISECONDS);
        pendingCheckpoints.put(accountId, next);
    }

    /**
     * 二维码过期处理
     *
     * <p>如果账号仍在等待扫码状态，取消登录并标记为需要重新登录。
     */
    private void expireLogin(String accountId) {
        WeChatClientSession session = sessions.get(accountId);
        if (session == null || session.getStatus() != WeChatAccountStatus.WAITING_FOR_SCAN) return;
        session.getClient().cancelLogin();
        contextStore.status(accountId, WeChatAccountStatus.RELOGIN_REQUIRED, "登录二维码已过期");
        stopRuntime(accountId, false);
    }

    // ==================== 内部方法：状态管理 ====================

    /**
     * 标记账号异常状态（同时更新运行时和 MySQL）
     */
    private void fail(String accountId, WeChatAccountStatus status, Throwable error) {
        String message = error == null ? null : error.toString();
        WeChatClientSession session = sessions.get(accountId);
        if (session != null) {
            session.setStatus(status);
            session.setLastError(message);
        }
        contextStore.status(accountId, status, message);
        log.warn("微信账号状态异常: accountId={}, status={}, error={}",
                accountId, status, message);
    }

    /**
     * 仅更新运行时状态（不写 MySQL，用于频繁的状态变化如 OFFLINE/ONLINE 切换）
     */
    private void runtimeStatus(String accountId, WeChatAccountStatus status, String error) {
        WeChatClientSession session = sessions.get(accountId);
        if (session == null) return;
        session.setStatus(status);
        session.setLastError(error);
    }

    /**
     * 停止账号运行时（清理所有资源）
     *
     * <p>清理顺序：
     * <ol>
     *   <li>取消待执行的检查点任务</li>
     *   <li>从 sessions Map 移除</li>
     *   <li>可选：关闭前保存一次 ResumeContext</li>
     *   <li>中断轮询线程</li>
     *   <li>从 Registry 注销</li>
     *   <li>关闭 ILinkClient（释放网络连接）</li>
     * </ol>
     *
     * @param accountId 账号ID
     * @param checkpoint 是否在关闭前保存一次会话（stop 命令时为 true，登录失败时为 false）
     */
    private void stopRuntime(String accountId, boolean checkpoint) {
        ScheduledFuture<?> future = pendingCheckpoints.remove(accountId);
        if (future != null) future.cancel(false);
        WeChatClientSession session = sessions.remove(accountId);
        if (session == null) return;
        // 关闭前保存一次会话（如果需要且在线）
        if (checkpoint && session.getClient().isLoggedIn()) {
            try { contextStore.save(accountId, session.getClient()); }
            catch (Exception e) { log.warn("关闭前保存微信会话失败: accountId={}", accountId, e); }
        }
        Thread poller = session.getPoller();
        if (poller != null) poller.interrupt();
        registry.unregister(accountId, session.getClient());
        session.getClient().close();
    }

    // ==================== 内部方法：视图构建 ====================

    /**
     * 构建账号视图（合并 MySQL 持久化数据和运行时状态）
     *
     * <p>运行时状态优先于 MySQL 状态（因为运行时更实时）。
     */
    private WeChatSessionResponse view(String accountId) {
        WeChatAccount account = repository.findById(accountId)
                .orElseThrow(() -> new IllegalArgumentException("微信账号不存在: " + accountId));
        WeChatClientSession runtime = sessions.get(accountId);
        WeChatAccountStatus status = runtime == null ? account.getStatus() : runtime.getStatus();
        String qrUrl = runtime != null && runtime.getQrCodeContent() != null
                ? "/api/wechat/sessions/" + accountId + "/qrcode" : null;
        return new WeChatSessionResponse(accountId, account.getDisplayName(), account.getBotId(),
                status, account.isEnabled(), qrUrl,
                runtime == null ? null : runtime.getQrCodeExpiresAt(),
                account.getLastActiveAt(),
                runtime != null && runtime.getLastError() != null
                        ? runtime.getLastError() : account.getLastError());
    }

    /** 规范化显示名称（去空白、截断到128字符） */
    private static String normalizeName(String displayName) {
        if (displayName == null || displayName.isBlank()) return "微信账号";
        String value = displayName.trim();
        return value.length() <= 128 ? value : value.substring(0, 128);
    }

    /**
     * 应用关闭时的清理钩子
     *
     * <p>遍历所有在线账号，保存会话后停止运行时。
     * 确保下次启动时可以通过 restoreAll() 恢复。
     */
    @PreDestroy
    public void shutdown() {
        for (String accountId : List.copyOf(sessions.keySet())) {
            stopRuntime(accountId, true);
        }
    }
}
