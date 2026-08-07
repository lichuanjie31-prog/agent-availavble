package com.youkeda.assistant.infrastructure.qwen.learning;

import com.youkeda.assistant.feature.learning.domain.LearningModelRequest;
import dev.langchain4j.data.message.AiMessage;
import dev.langchain4j.model.chat.ChatLanguageModel;
import dev.langchain4j.model.output.Response;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class QwenLearningModelAdapterTest {
    @Test
    void convertsProviderResponseToLearningModelResponse() {
        ChatLanguageModel model = mock(ChatLanguageModel.class);
        when(model.generate(any(List.class))).thenReturn(Response.from(AiMessage.from("{\"ok\":true}")));
        var adapter = new QwenLearningModelAdapter(model);

        var result = adapter.generate(new LearningModelRequest(
                LearningModelRequest.Purpose.INTENT_ANALYSIS, "analyze"));

        assertEquals("{\"ok\":true}", result.content());
    }

    @Test
    void requestsStrictJsonForStructuredLearningOperations() {
        ChatLanguageModel model = mock(ChatLanguageModel.class);
        when(model.generate(any(List.class))).thenReturn(Response.from(AiMessage.from("{}")));
        var adapter = new QwenLearningModelAdapter(model);

        adapter.generate(new LearningModelRequest(
                LearningModelRequest.Purpose.PLAN_GENERATION, "create a plan"));

        var messages = org.mockito.ArgumentCaptor.forClass(List.class);
        org.mockito.Mockito.verify(model).generate(messages.capture());
        var instruction = assertInstanceOf(dev.langchain4j.data.message.SystemMessage.class,
                messages.getValue().get(0));
        assertTrue(instruction.text().contains("exactly one valid JSON object"));
    }
}
