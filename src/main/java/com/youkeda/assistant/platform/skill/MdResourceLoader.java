package com.youkeda.assistant.platform.skill;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.io.Resource;
import org.springframework.core.io.ResourceLoader;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

/**
 * 从 classpath 加载 Skill 的 .md 规则文件。
 *
 * <p>约定路径：{@code classpath:skills/{skillName}/skill.md}
 */
@Component
public class MdResourceLoader {

    private static final Logger log = LoggerFactory.getLogger(MdResourceLoader.class);
    private static final String BASE_PATH = "classpath:skills/";

    private final ResourceLoader resourceLoader;

    public MdResourceLoader(ResourceLoader resourceLoader) {
        this.resourceLoader = resourceLoader;
    }

    /**
     * 加载指定 Skill 的 .md 规则文件。
     *
     * @param skillName Skill 名称（对应目录名）
     * @return .md 文件内容，文件不存在时返回空字符串
     */
    public String load(String skillName) {
        String path = BASE_PATH + skillName + "/skill.md";
        try {
            Resource resource = resourceLoader.getResource(path);
            if (!resource.exists()) {
                log.debug("Skill 规则文件不存在: {}", path);
                return "";
            }
            String content = resource.getContentAsString(StandardCharsets.UTF_8);
            log.debug("加载 Skill 规则文件: {} ({} 字符)", path, content.length());
            return content;
        } catch (IOException e) {
            log.warn("加载 Skill 规则文件失败: path={}, error={}", path, e.getMessage());
            return "";
        }
    }
}
