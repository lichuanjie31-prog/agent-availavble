package com.youkeda.assistant.platform.skill;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.Optional;
import java.util.function.Function;
import org.springframework.stereotype.Component;

/** 对声明 JSON 输出 Schema 的 Skill 进行一次校验和至多一次受控修复。 */
@Component
public final class SkillOutputValidator {

    private final ObjectMapper objectMapper;

    public SkillOutputValidator(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    public ValidationResult validate(
            String output,
            Optional<String> schema,
            Function<String, String> repair) {
        if (schema == null || schema.isEmpty()) return ValidationResult.valid(output, false);
        if (valid(output, schema.get())) return ValidationResult.valid(output, false);
        String repaired = repair.apply(output);
        if (valid(repaired, schema.get())) return ValidationResult.valid(repaired, true);
        return new ValidationResult(false, "Skill output validation failed", true);
    }

    private boolean valid(String value, String schemaText) {
        try {
            var output = objectMapper.readTree(value);
            var schema = objectMapper.readTree(schemaText);
            String type = schema.path("type").asText("");
            if ("object".equals(type) && !output.isObject()) return false;
            if ("array".equals(type) && !output.isArray()) return false;
            if (schema.path("required").isArray()) {
                for (var required : schema.path("required")) {
                    if (!output.has(required.asText())) return false;
                }
            }
            return true;
        } catch (Exception ignored) {
            return false;
        }
    }

    public record ValidationResult(boolean valid, String output, boolean repairAttempted) {
        static ValidationResult valid(String output, boolean repaired) {
            return new ValidationResult(true, output, repaired);
        }
    }
}
