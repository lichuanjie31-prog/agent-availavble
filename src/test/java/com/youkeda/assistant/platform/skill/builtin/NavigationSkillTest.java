package com.youkeda.assistant.platform.skill.builtin;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertTrue;

class NavigationSkillTest {

    private final NavigationSkill skill = new NavigationSkill();

    @Test
    void exposesOnlyTransitRouteCapability() {
        assertTrue(skill.supports("从北京西站到西二旗地铁站怎么走"));
        assertTrue(skill.getBoundTools().contains("planTransitRoute"));
        org.junit.jupiter.api.Assertions.assertFalse(skill.supports("帮我打车去机场"));
        org.junit.jupiter.api.Assertions.assertEquals(1, skill.getBoundTools().size());
        assertTrue(skill.supportedAgentIds().contains("chat-agent"));
    }
}
