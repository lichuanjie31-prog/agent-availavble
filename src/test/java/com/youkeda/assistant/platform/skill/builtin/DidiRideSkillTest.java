package com.youkeda.assistant.platform.skill.builtin;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DidiRideSkillTest {

    private final DidiRideSkill skill = new DidiRideSkill();

    @Test
    void matchesOnlyExplicitRideHailingLanguage() {
        assertTrue(skill.supports("帮我打车从北京西站到西二旗"));
        assertTrue(skill.supports("叫一辆滴滴去机场"));
        assertFalse(skill.supports("从北京西站到西二旗怎么走"));
        assertFalse(skill.supports("规划一条公交路线"));
    }

    @Test
    void exposesOnlyDidiMcpTools() {
        assertTrue(skill.getBoundTools().contains("searchDidiPlace"));
        assertTrue(skill.getBoundTools().contains("estimateDidiRide"));
        assertTrue(skill.getBoundTools().contains("generateDidiRideAppLink"));
        assertFalse(skill.getBoundTools().contains("planTransitRoute"));
    }
}
