package com.youkeda.assistant.infrastructure.mcp.notion.security;

import com.youkeda.assistant.infrastructure.mcp.notion.NotionMcpProperties;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class NoteTokenCipherTest {
    @Test
    void encryptsWithRandomNonceAndDecrypts() {
        NotionMcpProperties properties = new NotionMcpProperties();
        properties.setTokenSecret("a-long-local-secret-for-tests");
        NoteTokenCipher cipher = new NoteTokenCipher(properties);

        String first = cipher.encrypt("access-token");
        String second = cipher.encrypt("access-token");

        assertNotEquals(first, second);
        assertEquals("access-token", cipher.decrypt(first));
        assertEquals("access-token", cipher.decrypt(second));
    }

    @Test
    void rejectsShortSecret() {
        NotionMcpProperties properties = new NotionMcpProperties();
        properties.setTokenSecret("short");
        NoteTokenCipher cipher = new NoteTokenCipher(properties);

        assertThrows(IllegalStateException.class, () -> cipher.encrypt("token"));
    }
}
