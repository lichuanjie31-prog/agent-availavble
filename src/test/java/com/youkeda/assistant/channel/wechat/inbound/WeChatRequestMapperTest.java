package com.youkeda.assistant.channel.wechat.inbound;

import com.github.wechat.ilink.sdk.core.model.FileItem;
import com.youkeda.assistant.platform.agent.workflow.contract.MultimodalPart;
import com.youkeda.assistant.platform.agent.workflow.contract.ProcessedInput;
import com.youkeda.assistant.channel.wechat.message.model.InboundMessage;
import com.youkeda.assistant.channel.wechat.session.WeChatIdentityMapper;
import com.youkeda.assistant.platform.agent.model.AgentRequest;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class WeChatRequestMapperTest {
    private final WeChatRequestMapper mapper = new WeChatRequestMapper(
            new WeChatIdentityMapper("test-salt"));

    @Test
    void mapsTextImageVoiceAndDocumentToTypedContent() {
        assertInstanceOf(AgentRequest.TextContent.class,
                mapper.map(message(1), new ProcessedInput("hello", List.of())).content());
        assertInstanceOf(AgentRequest.ImageContent.class,
                mapper.map(message(2), new ProcessedInput("look", List.of(
                        new MultimodalPart("image_url", "attachment:image")))).content());
        assertInstanceOf(AgentRequest.VoiceContent.class,
                mapper.map(message(3), new ProcessedInput("voice", List.of())).content());

        InboundMessage document = message(4);
        FileItem file = mock(FileItem.class);
        when(file.getFile_name()).thenReturn("guide.pdf");
        document.setFileItem(file);
        assertInstanceOf(AgentRequest.DocumentContent.class,
                mapper.map(document, new ProcessedInput("document", List.of())).content());
    }

    @Test
    void mapsRawChannelIdentifiersToStableInternalValues() {
        AgentRequest request = mapper.map(message(1), new ProcessedInput("hello", List.of()));
        assertNotEquals("wechat-user", request.userId());
        assertNotEquals("account-1:wechat-user", request.conversationId());
        assertEquals("wechat-user", request.attributes().get("wechatFromUserId"));
        assertEquals("account-1",
                request.attributes().get(WeChatRequestMapper.KNOWLEDGE_ACCOUNT_ID));
        assertEquals("account-1", request.context().attributes()
                .get(WeChatRequestMapper.KNOWLEDGE_ACCOUNT_ID));
        assertEquals("wechat-user", request.context().attributes().get("wechatFromUserId"));
    }

    private static InboundMessage message(int type) {
        InboundMessage message = new InboundMessage();
        message.setAccountId("account-1");
        message.setFromUserId("wechat-user");
        message.setMessageId((long) type);
        message.setType(type);
        message.setText("hello");
        return message;
    }
}
