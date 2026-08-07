package com.youkeda.assistant.platform.agent.runtime.internal;

import com.youkeda.assistant.platform.agent.runtime.AgentDefinition;
import com.youkeda.assistant.platform.agent.runtime.AgentState;
import com.youkeda.assistant.platform.agent.runtime.ExitCondition;
import org.springframework.stereotype.Component;

/** Central exit evaluator shared by all runtime handlers. */
@Component
public final class StandardExitCondition implements ExitCondition {
    @Override
    public ExitDecision evaluate(AgentState state, AgentDefinition definition) {
        if (state.step() > definition.maxSteps()) return ExitDecision.exit("MAX_STEPS");
        if (state.pendingAction() != null) return ExitDecision.exit("PENDING_ACTION");
        return switch (state.status()) {
            case COMPLETED -> ExitDecision.exit("FINAL_ANSWER");
            case TIMED_OUT -> ExitDecision.exit("TIMEOUT");
            case BLOCKED -> ExitDecision.exit("GUARDRAIL_BLOCKED");
            case CANCELLED -> ExitDecision.exit("CANCELLED");
            case FAILED -> ExitDecision.exit(
                    state.result() instanceof com.youkeda.assistant.platform.agent.model.AgentResult.ErrorResult error
                            && error.code() == com.youkeda.assistant.platform.agent.model.AgentResult.ErrorCode.TOOL_FAILURE
                            ? "CONSECUTIVE_TOOL_FAILURE" : "FAILED");
            default -> ExitDecision.continueRun();
        };
    }
}
