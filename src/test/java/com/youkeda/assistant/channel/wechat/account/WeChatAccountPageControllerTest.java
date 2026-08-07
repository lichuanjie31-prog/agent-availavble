package com.youkeda.assistant.channel.wechat.account;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class WeChatAccountPageControllerTest {
    @Test
    void forwardsFriendlyUrlToStaticManagerPage() {
        assertEquals("forward:/wechat-account-manager.html",
                new WeChatAccountPageController().accountManager());
    }
}
