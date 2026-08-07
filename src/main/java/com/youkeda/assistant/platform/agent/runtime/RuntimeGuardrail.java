package com.youkeda.assistant.platform.agent.runtime;

import com.youkeda.assistant.platform.agent.model.AgentRequest;
import com.youkeda.assistant.platform.agent.model.AgentResult;

/** Validates runtime input or output without taking over tool authorization. */
@FunctionalInterface
public interface RuntimeGuardrail {
    GuardrailDecision evaluate(Stage stage, AgentRequest request, AgentResult result);

    enum Stage {
        INPUT,
        BEFORE_TOOL_ARGUMENTS,
        BEFORE_TOOL_RESULT,
        FINAL_OUTPUT
    }

    record GuardrailDecision(boolean allowed, String safeMessage) {
        public static GuardrailDecision allow() {
            return new GuardrailDecision(true, "");
        }

        public static GuardrailDecision block(String safeMessage) {
            return new GuardrailDecision(false,
                    safeMessage == null ? "Request blocked by guardrail" : safeMessage);
        }
    }
}
