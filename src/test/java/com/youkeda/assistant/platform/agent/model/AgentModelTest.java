package com.youkeda.assistant.platform.agent.model;

import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class AgentModelTest {

    @Test
    void requestDefensivelyCopiesCollections() {
        List<AgentRequest.MessageContent> parts = new ArrayList<>();
        Map<String, Object> attributes = new LinkedHashMap<>();
        parts.add(new AgentRequest.ImageContent("", "attachment:1", "image/png"));
        attributes.put("locale", "zh-CN");
        RunContext context = new RunContext(
                "run-1", "session-1", Instant.now(), Map.of());

        AgentRequest request = new AgentRequest("request-1", "session-1", "user-1",
                new AgentRequest.CompositeContent("hello", parts), attributes, context);
        parts.clear();
        attributes.clear();

        AgentRequest.CompositeContent content =
                (AgentRequest.CompositeContent) request.content();
        assertEquals(1, content.parts().size());
        assertEquals("zh-CN", request.attributes().get("locale"));
    }

    @Test
    void validatesRequiredIdentifiersAndFailureCode() {
        RunContext context = new RunContext(
                "run-1", "session-1", Instant.now(), Map.of());
        assertThrows(IllegalArgumentException.class, () -> new AgentRequest(
                "", "session-1", "user-1", new AgentRequest.TextContent("hello"),
                Map.of(), context));
        assertThrows(NullPointerException.class, () -> new AgentResult.ErrorResult(
                null, "failed", false));
        assertThrows(IllegalArgumentException.class, () -> new RunContext(
                "run-1", "", Instant.now(), Map.of()));
    }

    @Test
    void typedResultsPreserveNeutralMeaning() {
        assertEquals("ok", ((AgentResult.TextResult) AgentResult.text("ok")).text());
        AgentResult.ErrorResult failure = (AgentResult.ErrorResult) AgentResult.error(
                AgentResult.ErrorCode.TOOL_FAILURE, "try later", true);
        assertEquals(AgentResult.ErrorCode.TOOL_FAILURE, failure.code());
    }
}
