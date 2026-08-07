package com.youkeda.assistant.platform.skill;

import java.io.Serializable;
import java.util.LinkedHashSet;
import java.util.Set;

/** 需要用户确认后才可继续的 Skill 状态。 */
public record PendingApproval(String skillId, Set<String> sensitiveToolNames) implements Serializable {

    private static final long serialVersionUID = 1L;

    public PendingApproval {
        sensitiveToolNames = sensitiveToolNames == null
                ? Set.of()
                : new LinkedHashSet<>(sensitiveToolNames);
    }
}
