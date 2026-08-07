package com.youkeda.assistant.channel.wechat.outbound;

import com.youkeda.assistant.platform.agent.model.AgentResult;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;

class WeChatResultMapperTest {
    private final WeChatResultMapper mapper = new WeChatResultMapper();

    @Test
    void mapsTextAndImageResults() {
        var text = assertInstanceOf(WeChatReply.TextReply.class,
                mapper.map(new AgentResult.TextResult("hello")));
        assertEquals("hello", text.text());

        var image = assertInstanceOf(WeChatReply.ImageReply.class,
                mapper.map(new AgentResult.ImageResult(new byte[]{1, 2}, "image/png", "a.png")));
        assertArrayEquals(new byte[]{1, 2}, image.bytes());
        assertEquals("a.png", image.fileName());
    }

    @Test
    void mapsPendingApprovalToConfirmationPrompt() {
        var reply = assertInstanceOf(WeChatReply.TextReply.class,
                mapper.map(new AgentResult.PendingApprovalResult(
                        "confirm", "approval-1", Map.of())));
        assertEquals("confirm", reply.text());
    }
}
