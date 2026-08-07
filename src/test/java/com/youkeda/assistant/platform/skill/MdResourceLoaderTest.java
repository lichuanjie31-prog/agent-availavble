package com.youkeda.assistant.platform.skill;

import org.junit.jupiter.api.Test;
import org.springframework.core.io.DefaultResourceLoader;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MdResourceLoaderTest {

    private final MdResourceLoader loader = new MdResourceLoader(new DefaultResourceLoader());

    @Test
    void loadsBundledSkillMarkdown() {
        assertTrue(loader.load("calculation").contains("允许使用的 Tool"));
    }

    @Test
    void returnsEmptyContentForMissingMarkdown() {
        assertTrue(loader.load("missing-skill").isEmpty());
    }
}
