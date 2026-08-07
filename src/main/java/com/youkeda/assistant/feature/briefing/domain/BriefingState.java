package com.youkeda.assistant.feature.briefing.domain;

import com.youkeda.assistant.feature.briefing.collection.BriefingMaterials;

import java.util.List;
import java.util.Map;

/**
 * 智能简报状态图的可持久化业务状态。
 */
public record BriefingState(
        String goal,
        String conversationKey,
        List<String> topics,
        int maxNewsPerTopic,
        Map<String, String> newsByTopic,
        List<String> warnings,
        String draft,
        int collectionAttempts,
        int generationAttempts,
        String accumulatedInput,
        String pendingQuestion,
        String focus) {

    public BriefingState {
        topics = topics == null ? List.of() : List.copyOf(topics);
        newsByTopic = newsByTopic == null ? Map.of() : Map.copyOf(newsByTopic);
        warnings = warnings == null ? List.of() : List.copyOf(warnings);
        draft = draft == null ? "" : draft;
        accumulatedInput = accumulatedInput == null ? "" : accumulatedInput;
        pendingQuestion = pendingQuestion == null ? "" : pendingQuestion;
        focus = focus == null ? "" : focus.trim();
    }

    public BriefingState(
            String goal,
            String conversationKey,
            List<String> topics,
            int maxNewsPerTopic,
            Map<String, String> newsByTopic,
            List<String> warnings,
            String draft,
            int collectionAttempts,
            int generationAttempts,
            String accumulatedInput,
            String pendingQuestion) {
        this(goal, conversationKey, topics, maxNewsPerTopic, newsByTopic,
                warnings, draft, collectionAttempts, generationAttempts,
                accumulatedInput, pendingQuestion, "");
    }

    public static BriefingState from(BriefingRequest request) {
        return new BriefingState(
                request.goal(), request.conversationKey(), request.topics(),
                request.maxNewsPerTopic(), Map.of(), List.of(), "", 0, 0,
                request.goal(), "", request.focus());
    }

    public BriefingRequest request() {
        return new BriefingRequest(
                goal, conversationKey, topics, focus, maxNewsPerTopic);
    }

    public BriefingMaterials materials() {
        return new BriefingMaterials(newsByTopic, warnings);
    }

    public BriefingState withMaterials(BriefingMaterials materials) {
        return new BriefingState(goal, conversationKey, topics,
                maxNewsPerTopic, materials.newsByTopic(), materials.warnings(),
                draft, collectionAttempts + 1, generationAttempts,
                accumulatedInput, pendingQuestion, focus);
    }

    public BriefingState withDraft(String value) {
        return new BriefingState(goal, conversationKey, topics,
                maxNewsPerTopic, newsByTopic, warnings, value,
                collectionAttempts, generationAttempts + 1,
                accumulatedInput, pendingQuestion, focus);
    }

    public BriefingState withPendingQuestion(String question) {
        return new BriefingState(goal, conversationKey, topics,
                maxNewsPerTopic, newsByTopic, warnings, draft,
                collectionAttempts, generationAttempts,
                accumulatedInput, question, focus);
    }

    public BriefingState withAccumulatedInput(String input) {
        return new BriefingState(goal, conversationKey, topics,
                maxNewsPerTopic, newsByTopic, warnings, draft,
                collectionAttempts, generationAttempts,
                accumulatedInput + "\n" + input, "", focus);
    }

    public BriefingState withTopics(List<String> newTopics) {
        return new BriefingState(goal, conversationKey, newTopics,
                maxNewsPerTopic, newsByTopic, warnings, draft,
                collectionAttempts, generationAttempts,
                accumulatedInput, pendingQuestion, focus);
    }

    public BriefingState withFocus(String newFocus) {
        return new BriefingState(goal, conversationKey, topics,
                maxNewsPerTopic, newsByTopic, warnings, draft,
                collectionAttempts, generationAttempts,
                accumulatedInput, pendingQuestion, newFocus);
    }
}
