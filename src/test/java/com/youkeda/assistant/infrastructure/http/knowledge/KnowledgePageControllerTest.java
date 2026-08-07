package com.youkeda.assistant.infrastructure.http.knowledge;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class KnowledgePageControllerTest {
    @Test
    void forwardsFriendlyUrlToKnowledgeManagerPage() {
        assertEquals("forward:/knowledge-manager.html",
                new KnowledgePageController().page());
    }
}
