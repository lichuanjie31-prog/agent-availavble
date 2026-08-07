package com.youkeda.assistant.platform.tool;

import java.util.Objects;

/** 渠道和框架无关的 Tool 元数据。 */
public record ToolDescriptor(
        String name,
        String description,
        String category,
        String ownerFeature,
        boolean sensitive,
        boolean enabled) {

    public ToolDescriptor {
        name = requireText(name, "name");
        description = Objects.requireNonNullElse(description, "");
        category = requireText(category, "category");
        ownerFeature = requireText(ownerFeature, "ownerFeature");
    }

    private static String requireText(String value, String field) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(field + " must not be blank");
        }
        return value;
    }
}
