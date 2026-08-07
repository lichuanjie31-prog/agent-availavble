package com.youkeda.assistant.feature.briefing.domain;

import com.youkeda.assistant.platform.agent.workflow.contract.AgentLoopContext;

import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * 一次智能简报执行所需的标准化输入。
 */
public record BriefingRequest(
        String goal,
        String conversationKey,
        List<String> topics,
        String focus,
        int maxNewsPerTopic) {

    private static final int DEFAULT_MAX_NEWS_PER_TOPIC = 5;

    public BriefingRequest {
        goal = requireText(goal, "简报目标不能为空");
        // conversationKey 允许为空（工具直接调用场景，跳过 delivery）
        conversationKey = conversationKey == null ? "" : conversationKey.trim();
        topics = normalizeTopics(topics);
        focus = focus == null ? "" : focus.trim();
        if (maxNewsPerTopic < 1 || maxNewsPerTopic > 10) {
            throw new IllegalArgumentException("每个主题的新闻数量必须在 1 到 10 之间");
        }
    }

    public BriefingRequest(
            String goal,
            String conversationKey,
            List<String> topics,
            int maxNewsPerTopic) {
        this(goal, conversationKey, topics, "", maxNewsPerTopic);
    }

    public static BriefingRequest from(AgentLoopContext context) {
        Map<String, Object> attributes = context.attributes();
        return new BriefingRequest(
                context.input(),
                text(attributes.get("conversationKey")),
                topics(attributes.get("topics")),
                text(attributes.get("focus")),
                maxNewsPerTopic(attributes.get("maxNewsPerTopic")));
    }

    private static List<String> normalizeTopics(List<String> topics) {
        Objects.requireNonNull(topics, "新闻主题不能为空");
        List<String> normalized = topics.stream()
                .filter(Objects::nonNull)
                .map(String::trim)
                .filter(topic -> !topic.isBlank())
                .distinct()
                .toList();
        if (normalized.isEmpty()) {
            throw new IllegalArgumentException("至少需要一个新闻主题");
        }
        if (normalized.size() > 5) {
            throw new IllegalArgumentException("新闻主题不能超过 5 个");
        }
        return List.copyOf(normalized);
    }

    private static List<String> topics(Object value) {
        if (value instanceof String text) {
            return Arrays.stream(text.split("[,，、;；]|和|与|及"))
                    .map(String::trim)
                    .filter(topic -> !topic.isBlank())
                    .toList();
        }
        if (value instanceof List<?> values) {
            return values.stream()
                    .filter(String.class::isInstance)
                    .map(String.class::cast)
                    .toList();
        }
        return List.of();
    }

    private static int maxNewsPerTopic(Object value) {
        if (value == null) {
            return DEFAULT_MAX_NEWS_PER_TOPIC;
        }
        if (value instanceof Number number) {
            return number.intValue();
        }
        throw new IllegalArgumentException("maxNewsPerTopic 必须是整数");
    }

    private static String text(Object value) {
        return value instanceof String text ? text : null;
    }

    private static String requireText(String value, String message) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(message);
        }
        return value.trim();
    }
}
