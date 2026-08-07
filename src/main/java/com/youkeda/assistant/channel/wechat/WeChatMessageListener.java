package com.youkeda.assistant.channel.wechat;

import com.github.wechat.ilink.sdk.core.listener.OnMessageListener;
import com.github.wechat.ilink.sdk.core.model.WeixinMessage;
import com.youkeda.assistant.infrastructure.persistence.memory.AgentMemoryManager;
import com.youkeda.assistant.platform.agent.model.AgentResult;
import com.youkeda.assistant.channel.wechat.message.model.InboundMessage;
import com.youkeda.assistant.channel.wechat.message.converter.MessageParser;
import com.youkeda.assistant.channel.wechat.client.WeChatMessageDispatcher;
import com.youkeda.assistant.channel.wechat.client.WeChatTypingIndicator;
import com.youkeda.assistant.channel.wechat.handler.MessageHandler;
import com.youkeda.assistant.channel.wechat.outbound.WeChatOutboundAdapter;
import com.youkeda.assistant.channel.wechat.session.WeChatIdentityMapper;
import com.youkeda.assistant.platform.logging.LogSupport;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.List;

/**
 * 微信消息监听器（每个账号一个实例）
 *
 * <p>由 {@link com.youkeda.assistant.channel.wechat.listener.WeChatMessageListenerFactory} 创建，
 * 每个实例绑定一个 accountId，负责该账号的消息接收和回复。
 *
 * <p>消息处理链路：
 * <pre>
 *   SDK 轮询线程调用 onMessages()
 *       → MessageParser 解析原始消息
 *       → 设置 accountId（标记来源账号）
 *       → WeChatMessageDispatcher.submit()（并发控制）
 *           → handle()（匹配处理器、调用 Agent）
 *               → sendReply()（通过 Router 发送回复）
 * </pre>
 *
 * <p>并发模型：
 * <ul>
 *   <li>全局：最多 20 条消息并行（Semaphore）</li>
 *   <li>会话：同一用户的消息串行（CompletableFuture 链）</li>
 *   <li>并发满时发送"当前消息较多，请稍后再试"提示</li>
 * </ul>
 *
 * @see com.youkeda.assistant.channel.wechat.listener.WeChatMessageListenerFactory 创建本监听器
 * @see WeChatMessageDispatcher 并发控制
 * @see WeChatOutboundAdapter 消息发送边界
 */
public class WeChatMessageListener implements OnMessageListener {
    private static final Logger log = LoggerFactory.getLogger(WeChatMessageListener.class);

    /** 本监听器绑定的微信账号ID */
    private final String accountId;

    /** 消息处理器链（按优先级排序） */
    private final List<MessageHandler> handlers;

    /** 消息解析器（微信原始消息 → InboundMessage） */
    private final MessageParser messageParser;

    /** 消息发送路由器（通过 accountId 路由回复） */
    private final WeChatOutboundAdapter outboundAdapter;

    private final WeChatIdentityMapper identityMapper;

    /** 消息并发控制器 */
    private final WeChatMessageDispatcher dispatcher;

    /** Agent 记忆管理器（标记投递状态） */
    private final AgentMemoryManager memoryManager;

    /** 耗时处理期间持续维持微信“正在输入”状态 */
    private final WeChatTypingIndicator typingIndicator;

    public WeChatMessageListener(String accountId, List<MessageHandler> handlers,
                                 MessageParser messageParser,
                                 WeChatOutboundAdapter outboundAdapter,
                                 WeChatIdentityMapper identityMapper,
                                 WeChatMessageDispatcher dispatcher,
                                 AgentMemoryManager memoryManager,
                                 WeChatTypingIndicator typingIndicator) {
        this.accountId = accountId;
        this.handlers = handlers;
        this.messageParser = messageParser;
        this.outboundAdapter = outboundAdapter;
        this.identityMapper = identityMapper;
        this.dispatcher = dispatcher;
        this.memoryManager = memoryManager;
        this.typingIndicator = typingIndicator;
    }

    /**
     * SDK 回调：收到新消息时触发
     *
     * <p>由虚拟线程 wechat-poller-{accountId} 调用（在 WeChatClientManager.poll() 中）。
     *
     * @param messages 微信原始消息列表（可能包含多条消息）
     */
    @Override
    public void onMessages(List<WeixinMessage> messages) {
        if (messages == null || messages.isEmpty()) return;
        for (WeixinMessage message : messages) {
            if (message.getItem_list() == null) continue;
            // 解析原始消息为 InboundMessage
            for (InboundMessage inbound : messageParser.parse(message)) {
                // 标记来源账号
                inbound.setAccountId(accountId);
                log.info("📩 收到微信消息 [账号={} 用户={} 类型={}] {}",
                        LogSupport.shortId(accountId), LogSupport.shortId(inbound.getFromUserId()),
                        typeName(inbound.getType()), LogSupport.preview(messageText(inbound)));
                String conversationId = identityMapper.map(inbound).conversationId();
                // 提交到并发控制器
                if (!dispatcher.submit(conversationId, () -> handle(inbound))) {
                    // 并发已满，发送繁忙提示
                    try {
                        outboundAdapter.send(accountId, inbound.getFromUserId(),
                                new AgentResult.ErrorResult(AgentResult.ErrorCode.TIMEOUT,
                                        "当前消息较多，请稍后再试。", true));
                    } catch (Exception e) {
                        log.warn("⚠️ 发送繁忙提示失败: accountId={}, userId={}",
                                accountId, inbound.getFromUserId(), e);
                    }
                }
            }
        }
    }

    /**
     * 处理单条消息（在并发控制器的线程中执行）
     *
     * <p>流程：
     * <ol>
     *   <li>匹配消息处理器（第一个 supports() 返回 true 的处理器）</li>
     *   <li>发送"正在输入"状态</li>
     *   <li>调用处理器处理消息（进入 Agent 工作流）</li>
     *   <li>发送回复</li>
     * </ol>
     */
    private void handle(InboundMessage message) {
        MessageHandler handler = handlers.stream()
                .filter(candidate -> candidate.supports(message))
                .findFirst().orElse(null);
        if (handler == null) {
            log.warn("⚠️ 无消息处理器 [账号={} 类型={}]", accountId, message.getType());
            return;
        }
        try (var typing = typingIndicator.begin(accountId, message.getFromUserId())) {
            // 调用处理器（进入 Agent 工作流）
            AgentResult result = handler.handle(message);
            // 发送回复
            sendReply(message, result);
        } catch (Exception e) {
            log.error("处理微信消息失败: accountId={}, userId={}",
                    accountId, message.getFromUserId(), e);
        }
    }

    /**
     * 发送回复消息
     *
     * <p>根据回复类型选择不同的发送方式：
     * <ul>
     *   <li>语音 → sendFile（wav 文件）</li>
     *   <li>图片 → sendImage</li>
     *   <li>文本 → sendText</li>
     * </ul>
     */
    private void sendReply(InboundMessage message, AgentResult result) {
        String userId = message.getFromUserId();
        var identity = identityMapper.map(message);
        String memoryKey = identity.internalUserId() + ":" + identity.conversationId();
        try {
            if (outboundAdapter.send(accountId, userId, result)) {
                memoryManager.markDelivered(memoryKey, message.getMessageId());
                log.info("📤 发送微信回复 [账号={} 用户={} 类型={}] {}",
                        LogSupport.shortId(accountId), LogSupport.shortId(userId),
                        resultType(result), LogSupport.preview(resultText(result)));
            }
        } catch (Exception e) {
            memoryManager.markDeliveryFailed(memoryKey, message.getMessageId(), e);
            log.error("❌ 发送微信回复失败 [账号={} 用户={}]", accountId, userId, e);
        }
    }

    private static String typeName(int type) {
        return switch (type) {
            case 1 -> "文本";
            case 2 -> "图片";
            case 3 -> "语音";
            case 4 -> "文件";
            default -> "未知(" + type + ")";
        };
    }

    private static String messageText(InboundMessage message) {
        return switch (message.getType()) {
            case 1 -> message.getText();
            case 2 -> "图片消息";
            case 3 -> message.getVoiceItem() != null && message.getVoiceItem().getText() != null
                    ? message.getVoiceItem().getText() : "语音消息";
            case 4 -> message.getFileItem() != null
                    ? "文件:" + message.getFileItem().getFile_name() : "文件消息";
            default -> "";
        };
    }

    private static String resultType(AgentResult result) {
        if (result == null) return "无";
        if (result instanceof AgentResult.TextResult) return "文本";
        if (result instanceof AgentResult.VoiceResult) return "语音";
        if (result instanceof AgentResult.ImageResult) return "图片";
        if (result instanceof AgentResult.FileResult) return "文件";
        if (result instanceof AgentResult.CompositeResult) return "组合消息";
        if (result instanceof AgentResult.NoReplyResult) return "无回复";
        if (result instanceof AgentResult.MissingInformationResult) return "追问";
        if (result instanceof AgentResult.PendingApprovalResult) return "待确认";
        return "错误";
    }

    private static String resultText(AgentResult result) {
        if (result instanceof AgentResult.TextResult text) return text.text();
        if (result instanceof AgentResult.MissingInformationResult missing) return missing.prompt();
        if (result instanceof AgentResult.PendingApprovalResult pending) return pending.prompt();
        if (result instanceof AgentResult.ErrorResult error) return error.safeMessage();
        if (result instanceof AgentResult.CompositeResult composite) {
            return composite.results().stream()
                    .map(WeChatMessageListener::resultText)
                    .filter(text -> !text.isBlank())
                    .findFirst().orElse("");
        }
        return "";
    }
}
