package com.youkeda.assistant.channel.web;

/**
 * Web 资源访问异常，携带错误码供 {@code @ExceptionHandler} 映射为 HTTP 响应。
 * 错误码定义见 {@link WebResourceAccessService}。
 */
public final class WebResourceAccessException extends RuntimeException {

    private final String errorCode;

    public WebResourceAccessException(String errorCode, String message) {
        super(message);
        this.errorCode = errorCode;
    }

    /** 错误码：{@link WebResourceAccessService#WEB_AUTH_REQUIRED} 或 {@link WebResourceAccessService#WEB_RESOURCE_FORBIDDEN}。 */
    public String errorCode() { return errorCode; }
}
