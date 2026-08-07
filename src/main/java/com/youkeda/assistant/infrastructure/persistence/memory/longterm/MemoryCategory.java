package com.youkeda.assistant.infrastructure.persistence.memory.longterm;

import java.util.Locale;

public enum MemoryCategory {
    PROFILE, PREFERENCE, GOAL, PROJECT, HABIT, OTHER;

    public static MemoryCategory parse(String value) {
        if (value == null || value.isBlank()) return OTHER;
        try {
            return valueOf(value.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("不支持的记忆分类: " + value);
        }
    }
}
