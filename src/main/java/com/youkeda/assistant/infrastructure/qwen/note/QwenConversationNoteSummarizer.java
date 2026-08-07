package com.youkeda.assistant.infrastructure.qwen.note;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.youkeda.assistant.feature.note.domain.ConversationNote;
import com.youkeda.assistant.feature.note.domain.ConversationSlice;
import com.youkeda.assistant.feature.note.domain.NoteMessage;
import com.youkeda.assistant.feature.note.port.ConversationNoteSummarizer;
import dev.langchain4j.data.message.SystemMessage;
import dev.langchain4j.data.message.UserMessage;
import dev.langchain4j.model.chat.ChatLanguageModel;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

@Component
public final class QwenConversationNoteSummarizer implements ConversationNoteSummarizer {
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private final ChatLanguageModel model;
    private final ObjectMapper objectMapper;

    public QwenConversationNoteSummarizer(ChatLanguageModel model, ObjectMapper objectMapper) {
        this.model = model;
        this.objectMapper = objectMapper;
    }

    @Override
    public ConversationNote summarize(ConversationSlice conversation, LocalDateTime savedAt) {
        String response = model.generate(List.of(
                SystemMessage.from("""
                        你是对话笔记整理助手。只输出一个有效 JSON 对象，不要 Markdown 代码围栏。
                        字段必须为 title、category、tags、summaryMarkdown。
                        title 简洁明确；category 是一个短分类；tags 是 1 到 5 个字符串；
                        summaryMarkdown 是结构化中文总结，可包含要点、结论和待办，但不得逐字复制原始聊天。
                        不要虚构对话中没有的信息。
                        """),
                UserMessage.from(render(conversation.messages())))).content().text();
        try {
            JsonNode root = objectMapper.readTree(stripFence(response));
            List<String> tags = new ArrayList<>();
            root.path("tags").forEach(tag -> tags.add(tag.asText()));
            if (tags.isEmpty()) tags.add("微信对话");
            return new ConversationNote(required(root, "title"), required(root, "category"),
                    List.copyOf(tags), required(root, "summaryMarkdown"),
                    conversation.startedAt(), conversation.endedAt(), savedAt);
        } catch (Exception error) {
            throw new IllegalStateException("对话总结生成失败，请稍后重试", error);
        }
    }

    private static String render(List<NoteMessage> messages) {
        StringBuilder text = new StringBuilder("请总结以下对话：\n");
        for (NoteMessage message : messages) {
            text.append('[').append(message.timestamp().format(TIME)).append("] ")
                    .append("user".equals(message.role()) ? "用户" : "机器人")
                    .append("：").append(message.content()).append('\n');
        }
        return text.toString();
    }

    private static String stripFence(String text) {
        String value = text == null ? "" : text.trim();
        if (value.startsWith("```")) {
            value = value.replaceFirst("^```(?:json)?\\s*", "")
                    .replaceFirst("\\s*```$", "");
        }
        return value;
    }

    private static String required(JsonNode root, String name) {
        String value = root.path(name).asText("").trim();
        if (value.isEmpty()) throw new IllegalArgumentException("missing " + name);
        return value;
    }
}
