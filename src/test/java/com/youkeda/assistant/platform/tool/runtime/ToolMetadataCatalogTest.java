package com.youkeda.assistant.platform.tool.runtime;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ToolMetadataCatalogTest {

    private final ToolMetadataCatalog catalog = new ToolMetadataCatalog();

    @Test
    void allowsIsolatedBrowserInteractionTools() {
        assertFalse(catalog.sensitive("browserClickText"));
        assertFalse(catalog.sensitive("browserFill"));
        assertTrue(catalog.sensitive("launch"));
    }
}
