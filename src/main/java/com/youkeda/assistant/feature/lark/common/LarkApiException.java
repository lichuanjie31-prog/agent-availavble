package com.youkeda.assistant.feature.lark.common;

/**
 * 飞书 OpenAPI 调用异常。
 */
public class LarkApiException extends RuntimeException {

    public LarkApiException(String message) {
        super(message);
    }

    public LarkApiException(String message, Throwable cause) {
        super(message, cause);
    }
}
