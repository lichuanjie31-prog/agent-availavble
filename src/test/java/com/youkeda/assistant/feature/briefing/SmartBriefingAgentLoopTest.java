package com.youkeda.assistant.feature.briefing;

import com.youkeda.assistant.platform.agent.workflow.contract.AgentLoop;
import com.youkeda.assistant.platform.agent.workflow.contract.AgentLoopContext;
import com.youkeda.assistant.platform.agent.workflow.contract.AgentLoopStatus;
import com.youkeda.assistant.feature.briefing.collection.BriefingCollector;
import com.youkeda.assistant.feature.briefing.graph.SmartBriefingAgentLoop;
import com.youkeda.assistant.feature.briefing.tool.BriefingDeliveryPort;
import dev.langchain4j.data.message.AiMessage;
import dev.langchain4j.data.message.ChatMessage;
import dev.langchain4j.data.message.UserMessage;
import dev.langchain4j.model.chat.ChatLanguageModel;
import dev.langchain4j.model.output.Response;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.io.IOException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class SmartBriefingAgentLoopTest {

    private final ChatLanguageModel model = mock(ChatLanguageModel.class);
    private final BriefingDeliveryPort router = mock(BriefingDeliveryPort.class);

    @Test
    void generatesAndSendsBriefing() throws Exception {
        SmartBriefingAgentLoop loop = loopWith(
                (topic, language, limit) -> topic + "新闻");
        when(model.generate(anyList()))
                .thenReturn(Response.from(AiMessage.from("今日智能简报")));

        var result = loop.execute(context());

        assertEquals(SmartBriefingAgentLoop.ID, loop.id());
        assertEquals(AgentLoopStatus.COMPLETED, result.status());
        assertEquals("今日智能简报", result.output());
        verify(router).deliver("account-1:user-1", "今日智能简报");
    }

    @Test
    void stopsBeforeModelWhenAllNewsSourcesFail() {
        SmartBriefingAgentLoop loop = loopWith(
                (topic, language, limit) -> "新闻查询失败：连接超时");

        var result = loop.execute(context());

        assertEquals(AgentLoopStatus.FAILED, result.status());
        assertEquals("智能简报执行失败：没有可用的新闻资料", result.output());
        verifyNoInteractions(model, router);
    }

    @Test
    void failsWhenModelReturnsBlankText() {
        SmartBriefingAgentLoop loop = loopWith(
                (topic, language, limit) -> topic + "新闻");
        when(model.generate(anyList()))
                .thenReturn(Response.from(AiMessage.from(" ")));

        var result = loop.execute(context());

        assertEquals(AgentLoopStatus.FAILED, result.status());
        verifyNoInteractions(router);
    }

    @Test
    void reportsWechatDeliveryFailure() throws Exception {
        SmartBriefingAgentLoop loop = loopWith(
                (topic, language, limit) -> topic + "新闻");
        when(model.generate(anyList()))
                .thenReturn(Response.from(AiMessage.from("今日智能简报")));
        doThrow(new IOException("账号离线"))
                .when(router)
                .deliver("account-1:user-1", "今日智能简报");

        var result = loop.execute(context());

        assertEquals(AgentLoopStatus.FAILED, result.status());
        assertEquals("智能简报执行失败：账号离线", result.output());
    }

    @Test
    void fallsBackToNewsApiWhenWebSearchFails() throws Exception {
        SmartBriefingAgentLoop loop = loopWith(
                (topic, language, limit) -> topic + "新闻",
                (topic, limit) -> "搜索配额已用完，暂时无法搜索互联网");
        when(model.generate(anyList()))
                .thenReturn(Response.from(AiMessage.from("降级简报")));

        var result = loop.execute(context());

        assertEquals(AgentLoopStatus.COMPLETED, result.status());
        verify(router).deliver("account-1:user-1", "降级简报");
    }

    @Test
    void fallsBackToNewsApiWhenWebSearchTimesOut() throws Exception {
        SmartBriefingAgentLoop loop = loopWith(
                (topic, language, limit) -> topic + "新闻",
                (topic, limit) -> {
                    try {
                        Thread.sleep(200);
                    } catch (InterruptedException error) {
                        Thread.currentThread().interrupt();
                    }
                    return topic + "网页搜索结果";
                },
                Duration.ofMillis(20),
                Duration.ofSeconds(1));
        when(model.generate(anyList()))
                .thenReturn(Response.from(AiMessage.from("超时降级简报")));

        var result = loop.execute(context());

        assertEquals(AgentLoopStatus.COMPLETED, result.status());
        verify(router).deliver("account-1:user-1", "超时降级简报");
    }

    @Test
    void failsWhenModelGenerationTimesOut() {
        SmartBriefingAgentLoop loop = loopWith(
                (topic, language, limit) -> topic + "新闻",
                (topic, limit) -> topic + "网页搜索结果",
                Duration.ofSeconds(1),
                Duration.ofMillis(20));
        when(model.generate(anyList())).thenAnswer(invocation -> {
            try {
                Thread.sleep(200);
            } catch (InterruptedException error) {
                Thread.currentThread().interrupt();
            }
            return Response.from(AiMessage.from("迟到的简报"));
        });

        var result = loop.execute(context());

        assertEquals(AgentLoopStatus.FAILED, result.status());
        assertTrue(result.output().contains("模型生成超过"));
        verifyNoInteractions(router);
    }

    @Test
    void usesWebSearchAsPrimarySourceAndAppendsLinkWhenModelOmitsIt() throws Exception {
        AtomicInteger newsCalls = new AtomicInteger();
        SmartBriefingAgentLoop loop = loopWith(
                (topic, language, limit) -> {
                    newsCalls.incrementAndGet();
                    return topic + "新闻";
                },
                (topic, limit) -> """
                        搜索结果：
                        标题：Kimi 最新进展
                        来源：示例来源
                        链接：https://example.com/kimi
                        """);
        when(model.generate(anyList()))
                .thenReturn(Response.from(AiMessage.from("带来源的简报")));

        var result = loop.execute(new AgentLoopContext(
                "生成简报",
                Map.of(
                        SmartBriefingAgentLoop.CONVERSATION_KEY, "account-1:user-1",
                        "topics", "Kimi")));

        assertEquals(AgentLoopStatus.COMPLETED, result.status());
        assertEquals(0, newsCalls.get());
        assertEquals("""
                带来源的简报

                参考来源：
                1. https://example.com/kimi""", result.output());
        verify(router).deliver("account-1:user-1", result.output());
    }

    @Test
    void avoidsDuplicateReferenceSectionWhenModelIncludesVerifiedLink() throws Exception {
        SmartBriefingAgentLoop loop = loopWith(
                (topic, language, limit) -> topic + "新闻",
                (topic, limit) -> """
                        标题：Kimi 最新进展
                        来源：示例来源
                        链接：https://example.com/kimi
                        """);
        when(model.generate(anyList()))
                .thenReturn(Response.from(AiMessage.from("""
                        重点新闻：Kimi 发布新版本
                        来源：示例来源
                        链接：https://example.com/kimi""")));

        var result = loop.execute(new AgentLoopContext(
                "生成简报",
                Map.of(
                        SmartBriefingAgentLoop.CONVERSATION_KEY, "account-1:user-1",
                        "topics", "Kimi")));

        assertEquals(AgentLoopStatus.COMPLETED, result.status());
        assertEquals(1, result.output().split("https://example.com/kimi", -1).length - 1);
        assertFalse(result.output().contains("参考来源："));
    }

    @Test
    void limitsFallbackReferenceSectionToThreeLinks() {
        SmartBriefingAgentLoop loop = loopWith(
                (topic, language, limit) -> topic + "新闻",
                (topic, limit) -> """
                        https://example.com/article-1
                        https://example.com/article-2
                        https://example.com/article-3
                        https://example.com/article-4
                        https://example.com
                        """);
        when(model.generate(anyList()))
                .thenReturn(Response.from(AiMessage.from("无链接简报")));

        var result = loop.execute(new AgentLoopContext(
                "生成简报",
                Map.of(
                        SmartBriefingAgentLoop.CONVERSATION_KEY, "account-1:user-1",
                        "topics", "Kimi")));

        assertEquals(3, result.output().split("https://", -1).length - 1);
        assertFalse(result.output().contains("article-4"));
        assertFalse(result.output().endsWith("https://example.com"));
    }

    @Test
    void normalizesAndDeduplicatesTopicsInsideTheLoop() {
        List<String> searchedTopics = new ArrayList<>();
        SmartBriefingAgentLoop loop = loopWith((topic, language, limit) -> {
            searchedTopics.add(topic);
            return topic + "新闻";
        });
        when(model.generate(anyList()))
                .thenReturn(Response.from(AiMessage.from("主题简报")));

        loop.execute(new AgentLoopContext(
                "生成简报",
                Map.of(
                        SmartBriefingAgentLoop.CONVERSATION_KEY, "account-1:user-1",
                        "topics", "Kimi 和 Java，Kimi")));

        assertEquals(List.of("Kimi", "Java"), searchedTopics);
    }

    @Test
    void resumesClarificationWithoutDuplicatingInputAndUsesFocus() throws Exception {
        List<String> searchQueries = new ArrayList<>();
        SmartBriefingAgentLoop loop = loopWith(
                (topic, language, limit) -> topic + "新闻",
                (topic, limit) -> {
                    searchQueries.add(topic);
                    return topic + "搜索结果";
                });
        when(model.generate(anyList())).thenReturn(
                Response.from(AiMessage.from("ASK|请问您想关注哪个主题？")),
                Response.from(AiMessage.from("ASK|更关注哪方面？")),
                Response.from(AiMessage.from("READY|世界杯|比赛结果")),
                Response.from(AiMessage.from("世界杯比赛简报")));

        var first = loop.execute(briefingContext("我要做个简报"));
        var second = loop.execute(briefingContext("关于世界杯的"));
        var third = loop.execute(briefingContext("比赛结果"));

        assertEquals(AgentLoopStatus.PAUSED, first.status());
        assertEquals(AgentLoopStatus.PAUSED, second.status());
        assertEquals(AgentLoopStatus.COMPLETED, third.status());
        assertFalse(third.replyRequired());
        assertEquals(List.of("世界杯 比赛结果"), searchQueries);
        verify(router).deliver(
                "account-1:user-1", "世界杯比赛简报");

        ArgumentCaptor<List<ChatMessage>> messages = ArgumentCaptor.forClass(List.class);
        verify(model, times(4)).generate(messages.capture());
        assertEquals("我要做个简报", userText(messages.getAllValues().get(0)));
        assertEquals("我要做个简报\n关于世界杯的",
                userText(messages.getAllValues().get(1)));
        assertEquals("我要做个简报\n关于世界杯的\n比赛结果",
                userText(messages.getAllValues().get(2)));
        assertTrue(userText(messages.getAllValues().get(3))
                .contains("关注重点：比赛结果"));
    }

    @Test
    void rejectsMissingConversationKey() {
        SmartBriefingAgentLoop loop = loopWith(
                (topic, language, limit) -> topic + "新闻");

        var result = loop.execute(new AgentLoopContext(
                "生成简报",
                Map.of("topics", "Kimi")));

        assertEquals(AgentLoopStatus.FAILED, result.status());
        assertEquals("智能简报暂时不可用：缺少会话标识。", result.output());
        verifyNoInteractions(model, router);
    }

    private SmartBriefingAgentLoop loopWith(BriefingCollector.NewsQuery newsQuery) {
        return loopWith(newsQuery, (topic, limit) -> "未找到相关搜索结果");
    }

    private SmartBriefingAgentLoop loopWith(
            BriefingCollector.NewsQuery newsQuery,
            BriefingCollector.WebQuery webQuery) {
        return loopWith(
                newsQuery,
                webQuery,
                Duration.ofSeconds(15),
                Duration.ofSeconds(60));
    }

    private SmartBriefingAgentLoop loopWith(
            BriefingCollector.NewsQuery newsQuery,
            BriefingCollector.WebQuery webQuery,
            Duration searchTimeout,
            Duration modelTimeout) {
        return new SmartBriefingAgentLoop(
                newsQuery,
                webQuery,
                model,
                router,
                searchTimeout,
                modelTimeout);
    }

    private static AgentLoopContext context() {
        return new AgentLoopContext(
                "生成今日智能简报",
                Map.of(
                        SmartBriefingAgentLoop.CONVERSATION_KEY, "account-1:user-1",
                        "topics", List.of("人工智能", "Java"),
                        "maxNewsPerTopic", 3));
    }

    private static AgentLoopContext briefingContext(String input) {
        return new AgentLoopContext(
                input,
                Map.of(SmartBriefingAgentLoop.CONVERSATION_KEY,
                        "account-1:user-1"));
    }

    private static String userText(List<ChatMessage> messages) {
        return ((UserMessage) messages.get(1)).singleText();
    }
}
