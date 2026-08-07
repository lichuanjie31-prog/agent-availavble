package com.youkeda.assistant.platform.skill;

import com.youkeda.assistant.platform.tool.runtime.AgentToolAllowlistCatalog;
import java.util.Optional;
import java.util.Set;
import org.springframework.stereotype.Component;

/** 加载 Skill 声明，不执行 Tool。 */
@Component
public final class SkillLoader {

    private final AgentToolAllowlistCatalog toolAllowlists;

    public SkillLoader(AgentToolAllowlistCatalog toolAllowlists) {
        this.toolAllowlists = toolAllowlists;
    }

    public LoadedSkill load(SkillMatch match, SkillContext context) {
        if (match.skill().isEmpty()) {
            return new LoadedSkill("NoSkill", "", toolAllowlists.minimalSafeTools(),
                    Optional.empty(), new SkillPolicy(false, false, Integer.MAX_VALUE),
                    Optional.empty(), true);
        }
        Skill skill = match.skill().get();
        Optional<PendingApproval> approval = skill.policy().requiresConfirmation()
                ? Optional.of(new PendingApproval(skill.id(), skill.sensitiveToolNames()))
                : Optional.empty();
        return new LoadedSkill(skill.id(), skill.instructions(), skill.allowedTools(),
                skill.outputSchema(), skill.policy(), approval, false);
    }
}
