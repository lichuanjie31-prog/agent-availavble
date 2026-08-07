package com.youkeda.assistant.channel.wechat.listener;

import com.youkeda.assistant.infrastructure.persistence.memory.AgentMemoryManager;
import com.youkeda.assistant.channel.wechat.message.converter.MessageParser;
import com.youkeda.assistant.channel.wechat.WeChatMessageListener;
import com.youkeda.assistant.channel.wechat.client.WeChatMessageDispatcher;
import com.youkeda.assistant.channel.wechat.client.WeChatTypingIndicator;
import com.youkeda.assistant.channel.wechat.handler.MessageHandler;
import com.youkeda.assistant.channel.wechat.outbound.WeChatOutboundAdapter;
import com.youkeda.assistant.channel.wechat.session.WeChatIdentityMapper;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * 微信消息监听器工厂
 *
 * <p>为每个微信账号创建独立的 {@link WeChatMessageListener} 实例。
 * 每个实例绑定一个 accountId，收到消息时通过该 accountId 路由回复。
 *
 * <p>为什么需要工厂模式：
 * <ul>
 *   <li>每个账号需要独立的监听器（因为 accountId 不同）</li>
 *   <li>监听器不是 Spring Bean（因为需要动态创建）</li>
 *   <li>共享的依赖（handlers、parser、router 等）通过构造器注入</li>
 * </ul>
 *
 * @see WeChatMessageListener 由本工厂创建的消息监听器
 * @see WeChatClientManager 调用 create() 为每个账号创建监听器
 */
@Component
public class WeChatMessageListenerFactory {

    /** 消息处理器链（按优先级排序，第一个匹配的处理器处理消息） */
    private final List<MessageHandler> handlers;

    /** 消息解析器（将微信原始消息转为 InboundMessage） */
    private final MessageParser parser;

    /** 消息发送路由器（通过 accountId 路由回复到正确的微信账号） */
    /** 消息并发控制器（全局限流 + 会话串行） */
    private final WeChatMessageDispatcher dispatcher;

    /** Agent 记忆管理器（标记消息投递状态） */
    private final AgentMemoryManager memoryManager;

    /** 微信输入状态生命周期管理器 */
    private final WeChatTypingIndicator typingIndicator;

    private final WeChatOutboundAdapter outboundAdapter;

    private final WeChatIdentityMapper identityMapper;

    public WeChatMessageListenerFactory(List<MessageHandler> handlers, MessageParser parser,
                                        WeChatMessageDispatcher dispatcher,
                                        AgentMemoryManager memoryManager,
                                        WeChatTypingIndicator typingIndicator,
                                        WeChatOutboundAdapter outboundAdapter,
                                        WeChatIdentityMapper identityMapper) {
        this.handlers = handlers;
        this.parser = parser;
        this.dispatcher = dispatcher;
        this.memoryManager = memoryManager;
        this.typingIndicator = typingIndicator;
        this.outboundAdapter = outboundAdapter;
        this.identityMapper = identityMapper;
    }

    /**
     * 为指定账号创建消息监听器
     *
     * @param accountId 微信账号ID
     * @return 绑定了该 accountId 的消息监听器实例
     */
    public WeChatMessageListener create(String accountId) {
        return new WeChatMessageListener(accountId, handlers, parser, outboundAdapter, identityMapper,
                dispatcher, memoryManager, typingIndicator);
    }
}
