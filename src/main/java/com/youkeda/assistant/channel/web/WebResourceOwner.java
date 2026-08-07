package com.youkeda.assistant.channel.web;

/**
 * 拥有者的资源标记接口。
 * 后续会话、消息、附件等服务中的领域对象实现此接口，声明其归属。
 */
@FunctionalInterface
public interface WebResourceOwner {

    /** 资源拥有者标识（与 {@link WebPrincipal#ownerId()} 可比对）。 */
    String ownerId();
}
