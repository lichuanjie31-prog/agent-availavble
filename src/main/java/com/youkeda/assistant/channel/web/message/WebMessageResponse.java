package com.youkeda.assistant.channel.web.message;

import java.util.List;

public record WebMessageResponse(List<WebMessage> items, Long nextCursor) {

    public WebMessageResponse {
        items = List.copyOf(items);
    }
}
