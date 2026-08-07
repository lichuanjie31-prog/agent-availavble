package com.youkeda.assistant.channel.wechat.inbound;

import com.youkeda.assistant.platform.agent.workflow.contract.ProcessedInput;
import com.youkeda.assistant.channel.wechat.message.model.InboundMessage;
import com.youkeda.assistant.channel.wechat.session.WeChatIdentityMapper;
import com.youkeda.assistant.platform.agent.model.AgentRequest;
import com.youkeda.assistant.platform.agent.model.RunContext;
import java.time.Instant;
import java.util.Map;
import org.springframework.stereotype.Component;

/** 将已解析的微信消息映射为中立 AgentRequest。 */
@Component
public final class WeChatRequestMapper {
    public static final String KNOWLEDGE_ACCOUNT_ID = "knowledgeAccountId";

    private final WeChatIdentityMapper identityMapper;

    public WeChatRequestMapper(WeChatIdentityMapper identityMapper) {
        this.identityMapper = identityMapper;
    }

    public AgentRequest map(InboundMessage message, ProcessedInput input) {
        var identity = identityMapper.map(message);
        String accountId = message.getAccountId() == null
                ? "default-account" : message.getAccountId();
        String fromUserId = message.getFromUserId() == null ? "" : message.getFromUserId();
        var context = new RunContext(identity.requestId(), identity.conversationId(),
                Instant.now(), Map.of("channel", "wechat",
                        KNOWLEDGE_ACCOUNT_ID, accountId,
                        "wechatFromUserId", fromUserId));
        return new AgentRequest(identity.requestId(), identity.conversationId(),
                identity.internalUserId(), content(message, input),
                Map.of(KNOWLEDGE_ACCOUNT_ID, accountId,
                        "wechatFromUserId", fromUserId),
                context);
    }

    private static AgentRequest.MessageContent content(
            InboundMessage message, ProcessedInput input) {
        return switch (message.getType()) {
            case 1 -> new AgentRequest.TextContent(input.text());
            case 2 -> new AgentRequest.ImageContent(
                    input.text(), firstReference(input), "image/*");
            case 3 -> new AgentRequest.VoiceContent(input.text(), "", "audio/wav");
            case 4 -> new AgentRequest.DocumentContent(input.text(), "",
                    message.getFileItem().getFile_name(), "application/octet-stream");
            default -> throw new IllegalArgumentException(
                    "Unsupported WeChat message type: " + message.getType());
        };
    }

    private static String firstReference(ProcessedInput input) {
        if (input.multimodalParts() == null || input.multimodalParts().isEmpty()) {
            throw new IllegalArgumentException("Image reference is missing");
        }
        return input.multimodalParts().get(0).data();
    }
}
