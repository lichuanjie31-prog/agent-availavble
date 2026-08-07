package com.youkeda.assistant.channel.wechat.session;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.github.wechat.ilink.sdk.core.context.ResumeContext;
import com.github.wechat.ilink.sdk.core.login.LoginContext;
import com.youkeda.assistant.bootstrap.config.WeChatClientProperties;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ResumeContextCodecTest {
    @Test
    void encryptsAndDecryptsResumeContext() {
        WeChatClientProperties properties = new WeChatClientProperties();
        properties.setSessionSecret("a-long-test-secret-that-is-not-used-in-production");
        ResumeContextCodec codec = new ResumeContextCodec(
                new ObjectMapper(), new ResumeContextMapper(), properties);
        ResumeContext source = ResumeContext.builder(
                        new LoginContext("secret-token", "user", "bot", "https://base"))
                .updatesCursor("cursor")
                .build();

        String encoded = codec.encode(source);
        ResumeContext decoded = codec.decode(encoded);

        assertTrue(encoded.startsWith("v1:"));
        assertTrue(!encoded.contains("secret-token"));
        assertEquals("secret-token", decoded.getLoginContext().getBotToken());
        assertEquals("cursor", decoded.getUpdatesCursor());
    }
}
