package com.youkeda.assistant.platform.tool.runtime;

import com.youkeda.assistant.platform.agent.workflow.contract.ToolBean;
import dev.langchain4j.agent.tool.ToolSpecification;
import dev.langchain4j.agent.tool.ToolSpecifications;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationContext;
import org.springframework.context.ApplicationContextAware;
import org.springframework.stereotype.Component;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 发现 @ToolBean 中的工具方法，并统一处理重复名称。
 */
@Component
public final class ToolCatalog implements ApplicationContextAware {

    private static final Logger log = LoggerFactory.getLogger(ToolCatalog.class);

    private ApplicationContext applicationContext;
    private volatile Map<String, ToolBinding> bindings = Map.of();
    private volatile Set<String> duplicateNames = Set.of();
    private volatile boolean initialized;

    @Override
    public void setApplicationContext(ApplicationContext value) {
        applicationContext = value;
    }

    public Map<String, ToolBinding> bindings() {
        initialize();
        return bindings;
    }

    public Set<String> duplicateNames() {
        initialize();
        return duplicateNames;
    }

    private void initialize() {
        if (initialized) {
            return;
        }
        synchronized (this) {
            if (initialized) {
                return;
            }
            Map<String, ToolBinding> discovered = new LinkedHashMap<>();
            List<String> duplicates = new ArrayList<>();
            applicationContext.getBeansWithAnnotation(ToolBean.class).entrySet().stream()
                    .sorted(Map.Entry.comparingByKey())
                    .forEach(entry -> registerBean(
                            entry.getKey(), entry.getValue(), discovered, duplicates));
            bindings = Map.copyOf(discovered);
            duplicateNames = Set.copyOf(duplicates);
            initialized = true;
            log.info("发现 {} 个 Tool 方法，重复名称: {}",
                    bindings.size(), duplicateNames);
        }
    }

    private void registerBean(
            String beanName,
            Object bean,
            Map<String, ToolBinding> discovered,
            List<String> duplicates) {
        Map<String, ToolSpecification> specifications = ToolSpecifications
                .toolSpecificationsFrom(bean).stream()
                .collect(java.util.stream.Collectors.toMap(
                        ToolSpecification::name, specification -> specification));
        List<Method> methods = java.util.Arrays.stream(
                        bean.getClass().getDeclaredMethods())
                .filter(method -> method.getAnnotation(
                        dev.langchain4j.agent.tool.Tool.class) != null)
                .sorted(Comparator.comparing(Method::getName))
                .toList();
        for (Method method : methods) {
            String name = method.getName();
            ToolSpecification specification = specifications.get(name);
            if (specification == null) {
                log.warn("工具方法缺少 Schema: bean={}, method={}", beanName, name);
                continue;
            }
            ToolBinding previous = discovered.putIfAbsent(
                    name, new ToolBinding(bean, method, specification));
            if (previous != null) {
                duplicates.add(name);
                log.warn("发现重复工具名 '{}': {}.{} 与 {}.{}，仅保留前者",
                        name,
                        previous.bean().getClass().getSimpleName(),
                        previous.method().getName(),
                        bean.getClass().getSimpleName(),
                        method.getName());
            }
        }
    }

    public record ToolBinding(
            Object bean,
            Method method,
            ToolSpecification specification) {
    }
}
