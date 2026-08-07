package com.youkeda.assistant.infrastructure.persistence.memory;

import dev.langchain4j.agent.tool.ToolExecutionRequest;
import dev.langchain4j.data.message.AiMessage;
import dev.langchain4j.data.message.ChatMessage;
import dev.langchain4j.data.message.ToolExecutionResultMessage;
import dev.langchain4j.data.message.UserMessage;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class ToolChainRepairTest {

    private final ToolChainRepair repair = new ToolChainRepair();

    @Test
    void removesOrphanedToolResultInTheMiddleOfHistory() {
        List<ChatMessage> repaired = repair.repair(List.of(
                UserMessage.from("first"),
                AiMessage.from("answer"),
                ToolExecutionResultMessage.from("orphan", "getWeather", "sunny"),
                UserMessage.from("next")));

        assertThat(repaired).hasSize(3)
                .noneMatch(ToolExecutionResultMessage.class::isInstance);
    }

    @Test
    void keepsCompleteToolExchangeAndDiscardsIncompleteExchange() {
        ToolExecutionRequest complete = request("complete");
        ToolExecutionRequest incomplete = request("incomplete");

        List<ChatMessage> repaired = repair.repair(List.of(
                UserMessage.from("weather"),
                AiMessage.from(complete),
                ToolExecutionResultMessage.from("complete", "getWeather", "sunny"),
                AiMessage.from(incomplete),
                UserMessage.from("hello")));

        assertThat(repaired).hasSize(4);
        assertThat(repaired.get(1)).isInstanceOf(AiMessage.class);
        assertThat(repaired.get(2)).isInstanceOf(ToolExecutionResultMessage.class);
        assertThat(repaired).noneMatch(message -> message instanceof AiMessage ai
                && ai.hasToolExecutionRequests()
                && ai.toolExecutionRequests().stream().anyMatch(call -> "incomplete".equals(call.id())));
    }

    private static ToolExecutionRequest request(String id) {
        return ToolExecutionRequest.builder().id(id).name("getWeather")
                .arguments("{\"city\":\"Hangzhou\"}").build();
    }
}
