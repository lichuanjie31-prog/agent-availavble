package com.youkeda.assistant.channel.wechat.processor;

import com.github.wechat.ilink.sdk.core.model.CDNMedia;
import com.github.wechat.ilink.sdk.core.model.ImageItem;
import com.youkeda.assistant.channel.wechat.message.model.InboundMessage;
import com.youkeda.assistant.infrastructure.persistence.rag.service.KnowledgeBaseService;
import com.youkeda.assistant.infrastructure.persistence.rag.service.KnowledgeDocumentService;
import com.youkeda.assistant.infrastructure.persistence.rag.service.RecentKnowledgeDocumentContext;
import com.youkeda.assistant.infrastructure.qwen.service.QwenTtsService;
import com.youkeda.assistant.infrastructure.qwen.service.ImageUnderstandingService;
import com.youkeda.assistant.infrastructure.persistence.memory.AgentMemoryManager;
import com.youkeda.assistant.channel.wechat.client.WeChatClientRouter;
import com.youkeda.assistant.channel.wechat.inbound.WeChatRequestMapper;
import com.youkeda.assistant.channel.wechat.session.WeChatIdentityMapper;
import com.youkeda.assistant.platform.agent.model.AgentRequest;
import com.youkeda.assistant.platform.agent.model.AgentResult;
import com.youkeda.assistant.platform.agent.runtime.AgentGateway;
import com.youkeda.assistant.platform.knowledge.rag.DocumentParserPort;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AgentMessageProcessorCompositeTest {
    @Test
    void imagePassesPersistedVisionAnalysisToAgent() throws Exception {
        AgentGateway gateway = mock(AgentGateway.class);
        WeChatClientRouter client = mock(WeChatClientRouter.class);
        when(gateway.execute(any())).thenReturn(new AgentResult.NoReplyResult());
        CDNMedia media = mock(CDNMedia.class);
        when(client.downloadMedia("account", media)).thenReturn(new byte[]{1, 2, 3});
        ImageUnderstandingService vision = mock(ImageUnderstandingService.class);
        when(vision.understand(any())).thenReturn("图片中有一张价格表，苹果 5 元。");
        AgentMemoryManager memory = mock(AgentMemoryManager.class);
        when(memory.startTurn(any(), any(Long.class), any())).thenReturn(
                new AgentMemoryManager.StartTurn("turn-1", false, ""));

        AgentMessageProcessor processor = new AgentMessageProcessor(
                gateway,
                new WeChatRequestMapper(new WeChatIdentityMapper("salt")),
                client,
                mock(QwenTtsService.class),
                mock(KnowledgeBaseService.class),
                mock(KnowledgeDocumentService.class),
                mock(RecentKnowledgeDocumentContext.class),
                mock(VoiceReplyIntentResolver.class), vision, memory,
                mock(DocumentParserPort.class), false);

        InboundMessage image = base(1L, 2, null);
        ImageItem imageItem = mock(ImageItem.class);
        when(imageItem.getMedia()).thenReturn(media);
        image.setImageItem(imageItem);
        processor.process(image);
        ArgumentCaptor<AgentRequest> captor = ArgumentCaptor.forClass(AgentRequest.class);
        verify(gateway).execute(captor.capture());
        assertInstanceOf(AgentRequest.TextContent.class, captor.getValue().content());
        assertEquals("图片解析结果：\n图片中有一张价格表，苹果 5 元。\n\n用户请求：\n请描述这张图片",
                captor.getValue().text());
        verify(memory).add(any(), any(), any());
        verify(memory).completeTurn("turn-1");
    }

    private static InboundMessage base(long id, int type, String text) {
        InboundMessage message = new InboundMessage();
        message.setAccountId("account");
        message.setFromUserId("user");
        message.setMessageId(id);
        message.setType(type);
        message.setText(text);
        return message;
    }
}
