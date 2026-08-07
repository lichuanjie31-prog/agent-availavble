package com.youkeda.assistant.feature.briefing.collection;

import java.util.List;
import java.util.Map;

/**
 * 已采集的新闻资料和非致命告警。
 */
public record BriefingMaterials(
        Map<String, String> newsByTopic,
        List<String> warnings) {

    public BriefingMaterials {
        newsByTopic = newsByTopic == null ? Map.of() : Map.copyOf(newsByTopic);
        warnings = warnings == null ? List.of() : List.copyOf(warnings);
    }

    public boolean hasNews() {
        return !newsByTopic.isEmpty();
    }
}
