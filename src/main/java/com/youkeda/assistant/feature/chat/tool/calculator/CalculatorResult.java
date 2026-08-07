package com.youkeda.assistant.feature.chat.tool.calculator;

record CalculatorResult(boolean success, Object data, String errorCode, String message) {
    static CalculatorResult ok(Object data) { return new CalculatorResult(true, data, null, "计算成功"); }
    static CalculatorResult error(String code, String message) { return new CalculatorResult(false, null, code, message); }
}
