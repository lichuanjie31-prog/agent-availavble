package com.youkeda.assistant.feature.travel.guide.domain;

import com.youkeda.assistant.feature.travel.guide.TravelIntentType;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

/**
 * 旅行攻略状态图的可持久化业务状态。
 */
public record TravelGuideState(
        String input,
        String destination,
        TravelIntentType intent,
        Map<String, String> collectedData,
        String result,
        int searchAttempts) {

    public TravelGuideState {
        input = Objects.requireNonNullElse(input, "");
        destination = Objects.requireNonNullElse(destination, "");
        intent = Objects.requireNonNullElse(intent, TravelIntentType.GENERAL_QUERY);
        collectedData = collectedData == null ? Map.of() : Map.copyOf(collectedData);
        result = Objects.requireNonNullElse(result, "");
    }

    public static TravelGuideState from(String input, String destination, TravelIntentType intent) {
        return new TravelGuideState(input, destination, intent, Map.of(), "", 0);
    }

    public TravelGuideState withCollectedData(String key, String value) {
        Map<String, String> updated = new LinkedHashMap<>(collectedData);
        updated.put(key, value);
        return new TravelGuideState(
                input, destination, intent, updated, result, searchAttempts + 1);
    }

    public TravelGuideState withResult(String result) {
        return new TravelGuideState(
                input, destination, intent, collectedData, result, searchAttempts);
    }
}
