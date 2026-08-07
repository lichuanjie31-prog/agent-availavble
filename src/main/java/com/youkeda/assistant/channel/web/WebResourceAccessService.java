package com.youkeda.assistant.channel.web;

import org.springframework.stereotype.Service;

/**
 * Web 资源访问控制：校验当前请求是否有权访问目标资源。
 * 后续会话、消息、附件服务均通过此服务执行归属判断。
 */
@Service
public class WebResourceAccessService {

    /** 未认证（缺少身份）。 */
    public static final String WEB_AUTH_REQUIRED = "WEB_AUTH_REQUIRED";
    /** 已认证但无权访问（身份不匹配）。 */
    public static final String WEB_RESOURCE_FORBIDDEN = "WEB_RESOURCE_FORBIDDEN";

    /**
     * 校验当前请求身份与资源拥有者一致，否则抛 {@link WebResourceAccessException}。
     *
     * @param resourceOwnerId 资源的拥有者标识
     */
    public void requireOwner(String resourceOwnerId) {
        WebPrincipal principal = WebPrincipal.current();
        if (!principal.ownerId().equals(resourceOwnerId)) {
            throw new WebResourceAccessException(WEB_RESOURCE_FORBIDDEN, "无权访问该资源");
        }
    }
}
