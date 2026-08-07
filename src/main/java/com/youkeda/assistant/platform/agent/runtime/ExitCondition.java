package com.youkeda.assistant.platform.agent.runtime;

/** Evaluates whether the current immutable runtime state must stop. */
@FunctionalInterface
public interface ExitCondition {
    ExitDecision evaluate(AgentState state, AgentDefinition definition);

    record ExitDecision(boolean shouldExit, String reason) {
        public static ExitDecision continueRun() {
            return new ExitDecision(false, "CONTINUE");
        }

        public static ExitDecision exit(String reason) {
            return new ExitDecision(true, reason == null ? "UNKNOWN" : reason);
        }
    }
}
