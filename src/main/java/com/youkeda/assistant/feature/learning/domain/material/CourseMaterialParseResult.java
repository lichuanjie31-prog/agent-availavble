package com.youkeda.assistant.feature.learning.domain.material;

public record CourseMaterialParseResult(
        CourseMaterialParseStatus status,
        String text) {

    public static CourseMaterialParseResult extracted(String text) {
        return new CourseMaterialParseResult(CourseMaterialParseStatus.TEXT_EXTRACTED, text);
    }

    public static CourseMaterialParseResult fileNotFound() {
        return new CourseMaterialParseResult(CourseMaterialParseStatus.FILE_NOT_FOUND, "");
    }

    public static CourseMaterialParseResult textEmpty() {
        return new CourseMaterialParseResult(CourseMaterialParseStatus.TEXT_EMPTY, "");
    }
}
