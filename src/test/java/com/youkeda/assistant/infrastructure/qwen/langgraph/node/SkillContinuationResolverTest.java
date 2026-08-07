package com.youkeda.assistant.infrastructure.qwen.langgraph.node;

import com.youkeda.assistant.platform.skill.SkillRegistry;
import com.youkeda.assistant.platform.skill.builtin.BrowserSkill;
import com.youkeda.assistant.platform.tool.ToolDescriptor;
import com.youkeda.assistant.platform.tool.ToolRegistry;
import dev.langchain4j.data.message.AiMessage;
import dev.langchain4j.data.message.ChatMessage;
import dev.langchain4j.data.message.ToolExecutionResultMessage;
import dev.langchain4j.data.message.UserMessage;
import org.junit.jupiter.api.Test;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SkillContinuationResolverTest {
    private final SkillContinuationResolver resolver = new SkillContinuationResolver(
            new SkillRegistry(List.of(new BrowserSkill()), browserTools()));

    @Test
    void numericReplyContinuesBrowserSkillUsedInPreviousTurn() {
        List<ChatMessage> history = List.of(
                UserMessage.from("在搜索框输入抖音"),
                ToolExecutionResultMessage.from("call-1", "browserFill", "success"),
                AiMessage.from("已输入。1. 点击百度一下 2. 读取页面"),
                UserMessage.from("1"));

        assertEquals("browser", resolver.resolve("1", history).orElseThrow().id());
    }

    @Test
    void unrelatedOrToolFreeReplyDoesNotContinueSkill() {
        assertTrue(resolver.resolve("1", List.of(UserMessage.from("1"))).isEmpty());
        assertTrue(resolver.resolve("今天怎么样", List.of()).isEmpty());
    }

    private static ToolRegistry browserTools() {
        List<String> names = List.of("browserOpen", "browserClickText", "browserFill",
                "browserReadPage", "browserGoBack", "browserClose");
        return new ToolRegistry() {
            @Override
            public Collection<ToolDescriptor> all() {
                return names.stream().map(this::descriptor).toList();
            }

            @Override
            public Optional<ToolDescriptor> find(String name) {
                return names.contains(name) ? Optional.of(descriptor(name)) : Optional.empty();
            }

            private ToolDescriptor descriptor(String name) {
                return new ToolDescriptor(name, name, "chat", "browser", false, true);
            }
        };
    }
}
