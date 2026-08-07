package com.youkeda.assistant.channel.wechat.processor;

import com.youkeda.assistant.channel.wechat.client.WeChatClientRouter;
import com.youkeda.assistant.channel.wechat.inbound.WeChatRequestMapper;
import com.youkeda.assistant.channel.wechat.session.WeChatIdentityMapper;
import com.youkeda.assistant.infrastructure.persistence.rag.service.KnowledgeBaseService;
import com.youkeda.assistant.infrastructure.persistence.rag.service.KnowledgeDocumentService;
import com.youkeda.assistant.infrastructure.persistence.rag.service.RecentKnowledgeDocumentContext;
import com.youkeda.assistant.infrastructure.qwen.service.QwenTtsService;
import com.youkeda.assistant.infrastructure.qwen.service.ImageUnderstandingService;
import com.youkeda.assistant.infrastructure.persistence.memory.AgentMemoryManager;
import com.youkeda.assistant.platform.agent.runtime.AgentGateway;
import com.youkeda.assistant.platform.knowledge.rag.DocumentParserPort;
import org.aopalliance.intercept.MethodInterceptor;
import org.junit.jupiter.api.Test;
import org.springframework.aop.framework.ProxyFactory;
import org.springframework.aop.support.AopUtils;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;

class AgentMessageProcessorProxyTest {
    @Test
    void supportsClassBasedAspectProxy() {
        var target = new AgentMessageProcessor(
                mock(AgentGateway.class),
                new WeChatRequestMapper(new WeChatIdentityMapper("salt")),
                mock(WeChatClientRouter.class),
                mock(QwenTtsService.class),
                mock(KnowledgeBaseService.class),
                mock(KnowledgeDocumentService.class),
                mock(RecentKnowledgeDocumentContext.class),
                mock(VoiceReplyIntentResolver.class),
                mock(ImageUnderstandingService.class), mock(AgentMemoryManager.class),
                mock(DocumentParserPort.class), false);
        var proxyFactory = new ProxyFactory(target);
        proxyFactory.setProxyTargetClass(true);
        proxyFactory.addAdvice((MethodInterceptor) invocation -> invocation.proceed());

        assertTrue(AopUtils.isCglibProxy(proxyFactory.getProxy()));
    }
}
