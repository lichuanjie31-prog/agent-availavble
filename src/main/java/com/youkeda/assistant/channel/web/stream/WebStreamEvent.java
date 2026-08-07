package com.youkeda.assistant.channel.web.stream;

import java.util.LinkedHashMap;
import java.util.Map;

public record WebStreamEvent(String type, Map<String, Object> data) {

    public WebStreamEvent {
        if (type == null || type.isBlank()) {
            throw new IllegalArgumentException("事件类型不能为空");
        }
        data = data == null ? Map.of() : Map.copyOf(new LinkedHashMap<>(data));
    }
}
