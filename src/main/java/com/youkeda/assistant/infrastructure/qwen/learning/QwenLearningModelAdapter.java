package com.youkeda.assistant.infrastructure.qwen.learning;

import com.youkeda.assistant.feature.learning.domain.LearningModelRequest;
import com.youkeda.assistant.feature.learning.domain.LearningModelResponse;
import com.youkeda.assistant.feature.learning.port.LearningModelPort;
import dev.langchain4j.data.message.SystemMessage;
import dev.langchain4j.data.message.UserMessage;
import dev.langchain4j.model.chat.ChatLanguageModel;
import org.springframework.stereotype.Component;

import java.util.List;

/** Qwen-backed learning model adapter. Provider types stay inside infrastructure. */
@Component
public final class QwenLearningModelAdapter implements LearningModelPort {
    private final ChatLanguageModel model;

    public QwenLearningModelAdapter(ChatLanguageModel model) {
        this.model = model;
    }

    @Override
    public LearningModelResponse generate(LearningModelRequest request) {
        String content = model.generate(List.of(
                        SystemMessage.from(structuredOutputInstruction(request.purpose())),
                        UserMessage.from(request.prompt())))
                .content().text();
        return new LearningModelResponse(content);
    }

    private static String structuredOutputInstruction(LearningModelRequest.Purpose purpose) {
        return switch (purpose) {
            case INTENT_ANALYSIS, PLAN_GENERATION ->
                    "Return exactly one valid JSON object. Do not include Markdown, explanation, "
                            + "or text before or after the JSON.";
            default -> "Follow the user's requested output format exactly.";
        };
    }
}
