package com.youkeda.assistant.platform.agent.workflow.contract;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 标记一个类为工具 Bean，SmartToolProvider 会扫描此注解来发现 @Tool 方法。
 *
 * 使用方式：在工具类上加 @Component 和 @ToolBean 即可。
 */
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
public @interface ToolBean {
}
