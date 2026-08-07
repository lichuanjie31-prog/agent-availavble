package com.youkeda.assistant.feature.chat.tool.calculator;

final class CalculationException extends RuntimeException {
    private final String code;

    CalculationException(String code, String message) {
        super(message);
        this.code = code;
    }

    String code() { return code; }
}
