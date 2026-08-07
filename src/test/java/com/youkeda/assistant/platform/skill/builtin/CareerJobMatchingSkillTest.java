package com.youkeda.assistant.platform.skill.builtin;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CareerJobMatchingSkillTest {

    private final CareerJobMatchingSkill skill = new CareerJobMatchingSkill();

    @Test
    void recognizesResumeAndJobMatchingRequests() {
        assertTrue(skill.supports("这是我的简历，请推荐合适岗位"));
        assertEquals(java.util.List.of("searchLiepinJobs", "readLiepinJob"),
                skill.getBoundTools());
    }

    @Test
    void requiresManualApplication() {
        assertTrue(skill.getPromptSegment().contains("绝不能登录"));
        assertTrue(skill.getPromptSegment().contains("用户自行打开并决定是否投递"));
    }
}
