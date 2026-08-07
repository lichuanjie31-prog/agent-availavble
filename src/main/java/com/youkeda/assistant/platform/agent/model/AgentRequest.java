package com.youkeda.assistant.platform.agent.model;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/** 渠道无关的 Agent 输入。 */
public record AgentRequest(
        String requestId,
        String conversationId,
        String userId,
        MessageContent content,
        Map<String, Object> attributes,
        RunContext context) {

    public AgentRequest {
        requestId = requireText(requestId, "requestId");
        conversationId = requireText(conversationId, "conversationId");
        userId = requireText(userId, "userId");
        content = Objects.requireNonNull(content, "content must not be null");
        attributes = attributes == null
                ? Map.of() : Map.copyOf(new LinkedHashMap<>(attributes));
        context = Objects.requireNonNull(context, "context must not be null");
    }

    public String text() { return content.text(); }

    private static String requireText(String value, String name) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(name + " must not be blank");
        }
        return value;
    }

    public sealed interface MessageContent
            permits TextContent, ImageContent, VoiceContent,
            DocumentContent, CompositeContent {
        String text();
    }

    public record TextContent(String text) implements MessageContent {
        public TextContent { text = Objects.requireNonNullElse(text, ""); }
    }

    public record ImageContent(String text, String reference, String mediaType)
            implements MessageContent {
        public ImageContent {
            text = Objects.requireNonNullElse(text, "");
            reference = requireText(reference, "reference");
            mediaType = requireText(mediaType, "mediaType");
        }
    }

    public record VoiceContent(String text, String reference, String mediaType)
            implements MessageContent {
        public VoiceContent {
            text = Objects.requireNonNullElse(text, "");
            reference = Objects.requireNonNullElse(reference, "");
            mediaType = Objects.requireNonNullElse(mediaType, "audio/wav");
        }
    }

    public record DocumentContent(String text, String reference, String fileName,
                                  String mediaType) implements MessageContent {
        public DocumentContent {
            text = Objects.requireNonNullElse(text, "");
            reference = Objects.requireNonNullElse(reference, "");
            fileName = requireText(fileName, "fileName");
            mediaType = Objects.requireNonNullElse(mediaType, "application/octet-stream");
        }
    }

    public record CompositeContent(String text, List<MessageContent> parts)
            implements MessageContent {
        public CompositeContent {
            text = Objects.requireNonNullElse(text, "");
            parts = parts == null ? List.of() : List.copyOf(parts);
        }
    }
}
