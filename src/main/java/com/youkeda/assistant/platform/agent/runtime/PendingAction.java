package com.youkeda.assistant.platform.agent.runtime;

import java.util.Map;
import java.util.Set;

/** 需要暂停当前 Runtime 的类型化动作。 */
public sealed interface PendingAction permits PendingAction.MissingInformation,
        PendingAction.PendingApproval, PendingAction.ExternalWait,
        PendingAction.RetryableFailure {

    record MissingInformation(String prompt, Set<String> missingFields)
            implements PendingAction {
        public MissingInformation {
            prompt = prompt == null ? "" : prompt;
            missingFields = missingFields == null ? Set.of() : Set.copyOf(missingFields);
        }
    }

    record PendingApproval(String prompt, String approvalId,
                           Set<String> sensitiveToolCallIds,
                           Map<String, Object> details) implements PendingAction {
        public PendingApproval {
            prompt = prompt == null ? "" : prompt;
            approvalId = approvalId == null ? "" : approvalId;
            sensitiveToolCallIds = sensitiveToolCallIds == null
                    ? Set.of() : Set.copyOf(sensitiveToolCallIds);
            details = details == null ? Map.of() : Map.copyOf(details);
        }
    }

    record ExternalWait(String reason) implements PendingAction {}

    record RetryableFailure(String reason) implements PendingAction {}
}
