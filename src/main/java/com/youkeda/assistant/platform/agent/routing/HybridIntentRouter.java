package com.youkeda.assistant.platform.agent.routing;

import com.youkeda.assistant.platform.agent.model.AgentRequest;
import org.springframework.stereotype.Component;

import java.util.List;

/** 高置信度规则直达，隐式规划表达交给语义分类器。 */
@Component
public final class HybridIntentRouter implements IntentRouter {
    private final DeterministicIntentRouter deterministic = new DeterministicIntentRouter();
    private final IntentClassifier classifier;

    public HybridIntentRouter(IntentClassifier classifier) {
        this.classifier = classifier;
    }

    @Override
    public IntentDecision route(AgentRequest request) {
        IntentDecision rule = deterministic.route(request);
        if (rule.confidence() >= 0.80 || !needsSemanticClassification(request.text())) {
            return rule;
        }
        return classifier.classify(request).orElse(rule);
    }

    private static boolean needsSemanticClassification(String text) {
        if (text == null || text.isBlank()) return false;
        return List.of("规划", "计划", "成为", "发展", "提升", "转行", "准备", "怎么学", "怎么走")
                .stream().anyMatch(text::contains);
    }
}
