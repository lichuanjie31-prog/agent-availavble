package com.youkeda.assistant.platform.agent.routing;

import com.youkeda.assistant.platform.agent.model.AgentRequest;
import com.youkeda.assistant.platform.agent.model.RunContext;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

class DeterministicIntentRouterTest {
    private final DeterministicIntentRouter router = new DeterministicIntentRouter();

    @Test
    void routesOverlappingDomainIntentsWithStablePriority() {
        assertEquals("study-coach", route("帮我设计 Java 学习路线").intent());
        assertEquals("knowledge-search", route("查询培养方案需要多少学分").intent());
        assertEquals("housing-decision", route("租房通勤方案怎么选").intent());
        assertEquals("travel-guide", route("规划杭州旅行路线和酒店").intent());
        assertEquals("travel-guide", route("十一去杭州玩三天").intent());
        assertEquals("travel-guide", route("从阿里巴巴高桥云港园区到龙翔路地铁站走么走").intent());
        assertEquals("ride-hailing", route("帮我从北京西站打车到西二旗").intent());
        assertEquals("chat-agent", route("帮我叫一辆滴滴去机场").agentId());
        assertEquals("lark-approval", route("飞书帮我请个假，今天下午四点到六点，要出去拔牙").intent());
    }

    private IntentDecision route(String text) {
        RunContext context = new RunContext("run", "conversation", Instant.now(), Map.of());
        AgentRequest request = new AgentRequest(text, "conversation", "user",
                new AgentRequest.TextContent(text), Map.of(), context);
        return router.route(request);
    }
}
