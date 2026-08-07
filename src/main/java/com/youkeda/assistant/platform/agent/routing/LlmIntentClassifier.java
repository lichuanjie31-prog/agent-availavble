package com.youkeda.assistant.platform.agent.routing;

import com.youkeda.assistant.feature.housing.graph.HousingDecisionGraphDefinition;
import com.youkeda.assistant.feature.learning.studycoach.StudyCoachAgentLoop;
import com.youkeda.assistant.feature.travel.guide.graph.TravelGuideGraphDefinition;
import com.youkeda.assistant.platform.agent.model.AgentRequest;
import com.youkeda.assistant.platform.agent.runtime.internal.AgentDefinitionCatalog;
import dev.langchain4j.data.message.UserMessage;
import dev.langchain4j.model.chat.ChatLanguageModel;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;

import java.util.Locale;
import java.util.Optional;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

/** 使用短时限模型分类补充确定性规则的语义盲区。 */
@Component
public final class LlmIntentClassifier implements IntentClassifier, AutoCloseable {
    private final ObjectProvider<ChatLanguageModel> models;
    private final java.util.concurrent.ExecutorService executor =
            Executors.newVirtualThreadPerTaskExecutor();

    public LlmIntentClassifier(ObjectProvider<ChatLanguageModel> models) {
        this.models = models;
    }

    @Override
    public Optional<IntentDecision> classify(AgentRequest request) {
        ChatLanguageModel model = models.getIfAvailable();
        if (model == null) return Optional.empty();
        var future = executor.submit(() -> model.generate(UserMessage.from(prompt(request.text())))
                .content().text());
        try {
            return map(future.get(8, TimeUnit.SECONDS));
        } catch (Exception error) {
            future.cancel(true);
            return Optional.empty();
        }
    }

    private static String prompt(String text) {
        return "将用户请求分类。只输出一个标签：LEARNING、TRAVEL、HOUSING、KNOWLEDGE、CHAT。"
                + "学习成长、职业技能规划属于LEARNING；出游行程属于TRAVEL；租房买房属于HOUSING；"
                + "查询已上传资料属于KNOWLEDGE。用户请求：" + text;
    }

    private static Optional<IntentDecision> map(String response) {
        String label = response == null ? "" : response.trim().toUpperCase(Locale.ROOT);
        if (label.contains("LEARNING")) return decision("study-coach", StudyCoachAgentLoop.ID);
        if (label.contains("TRAVEL")) return decision("travel-guide", TravelGuideGraphDefinition.ID);
        if (label.contains("HOUSING")) return decision("housing-decision", HousingDecisionGraphDefinition.ID);
        if (label.contains("KNOWLEDGE")) return decision("knowledge-search", AgentDefinitionCatalog.CHAT_AGENT);
        if (label.contains("CHAT")) return decision("general-chat", AgentDefinitionCatalog.CHAT_AGENT);
        return Optional.empty();
    }

    private static Optional<IntentDecision> decision(String intent, String agentId) {
        return Optional.of(new IntentDecision(intent, agentId, 0.80, "llm-classifier"));
    }

    @Override public void close() { executor.close(); }
}
