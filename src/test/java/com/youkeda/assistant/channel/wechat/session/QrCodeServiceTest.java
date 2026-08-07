package com.youkeda.assistant.channel.wechat.session;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class QrCodeServiceTest {
    @Test
    void rendersPng() {
        byte[] png = new QrCodeService().png("https://example.test/login?id=123");
        assertTrue(png.length > 100);
        assertArrayEquals(new byte[] {(byte) 0x89, 0x50, 0x4e, 0x47},
                java.util.Arrays.copyOf(png, 4));
    }
}
