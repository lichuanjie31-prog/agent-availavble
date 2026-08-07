package com.youkeda.assistant.feature.learning.studycoach;

import java.util.Map;
import java.util.Optional;

final class StudyCoachState extends org.bsc.langgraph4j.state.AgentState {
    static final String INPUT = "input";
    static final String ATTRIBUTES = "attributes";
    static final String STATUS = "status";
    static final String OUTPUT = "output";
    static final String RESULT_STATE = "resultState";

    StudyCoachState(Map<String, Object> initData) {
        super(initData);
    }

    String input() {
        return value(INPUT).map(Object::toString).orElse("");
    }

    @SuppressWarnings("unchecked")
    Map<String, Object> attributes() {
        return this.<Map<String, Object>>value(ATTRIBUTES).orElse(Map.of());
    }

    String status() {
        return value(STATUS).map(Object::toString).orElse("FAILED");
    }

    String output() {
        return value(OUTPUT).map(Object::toString).orElse("");
    }

    @SuppressWarnings("unchecked")
    Map<String, Object> resultState() {
        return this.<Map<String, Object>>value(RESULT_STATE).orElse(Map.of());
    }
}
