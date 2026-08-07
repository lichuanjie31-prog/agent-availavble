package com.youkeda.assistant.feature.learning.domain.diagnosis;


import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class WrongQuestionAnalysisService {

    public List<KnowledgePointPerformance> summarize(
            List<WrongQuestionRecord> records
    ) {
        Map<String, MutablePerformance> grouped =
                new LinkedHashMap<>();
        for (WrongQuestionRecord record : records) {
            MutablePerformance value = grouped.computeIfAbsent(
                    record.knowledgePointId(),
                    ignored -> new MutablePerformance(
                            record.knowledgePointId(),
                            record.knowledgePointName()
                    )
            );
            value.attempts++;
            if (!record.correct()) {
                value.wrongAnswers++;
            }
            value.importance = Math.max(
                    value.importance,
                    record.importance()
            );
        }

        return grouped.values().stream()
                .map(value -> new KnowledgePointPerformance(
                        value.id,
                        value.name,
                        value.attempts,
                        value.wrongAnswers,
                        Math.max(0, value.wrongAnswers - 1),
                        value.importance
                ))
                .toList();
    }

    private static final class MutablePerformance {
        private final String id;
        private final String name;
        private int attempts;
        private int wrongAnswers;
        private double importance;

        private MutablePerformance(String id, String name) {
            this.id = id;
            this.name = name;
        }
    }
}
