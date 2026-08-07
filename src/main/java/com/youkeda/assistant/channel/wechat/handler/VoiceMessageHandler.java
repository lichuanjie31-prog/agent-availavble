package com.youkeda.assistant.channel.wechat.handler;

import com.youkeda.assistant.platform.agent.model.AgentResult;
import com.youkeda.assistant.channel.wechat.message.model.InboundMessage;
import com.youkeda.assistant.channel.wechat.inbound.WeChatInboundAdapter;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * 语音消息处理器
 *
 * 转发到 AgentMessageProcessor 统一处理
 */
@Component
@RequiredArgsConstructor
public class VoiceMessageHandler implements MessageHandler {

    private final WeChatInboundAdapter inboundAdapter;

    @Override
    public boolean supports(InboundMessage message) {
        return message.getType() == 3;
    }

    @Override
    public AgentResult handle(InboundMessage message) {
        return inboundAdapter.handle(message);
    }
}
