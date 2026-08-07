package com.youkeda.assistant.infrastructure.mcp.notion.oauth;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

class PkceSupportTest {
    @Test
    void createsRfc7636Challenge() {
        assertEquals("E9Melhoa2OwvFrEMTJguCHaoeK1t8URWbuGJSstw-cM",
                PkceSupport.challenge("dBjftJeZ4CVP-mB92K27uhbUJU1p1r_wW1gFWFOEjXk"));
    }

    @Test
    void randomTokensAreDistinct() {
        assertNotEquals(PkceSupport.randomUrlToken(32), PkceSupport.randomUrlToken(32));
    }
}
