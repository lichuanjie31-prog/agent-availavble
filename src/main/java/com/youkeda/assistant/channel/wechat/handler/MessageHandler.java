package com.youkeda.assistant.channel.wechat.handler;

import com.youkeda.assistant.platform.agent.model.AgentResult;
import com.youkeda.assistant.channel.wechat.message.model.InboundMessage;

public interface MessageHandler {

    /**
     * 是否能处理该消息类型
     */
    boolean supports(InboundMessage message);

    /**
     * 处理消息，返回结果
     */
    AgentResult handle(InboundMessage message) throws Exception;
}
