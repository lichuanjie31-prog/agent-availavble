package com.youkeda.assistant.feature.learning.application.studyplan;


import com.youkeda.assistant.feature.chat.tool.search.WebSearchTool;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(
        prefix = "agent.loop.course-learning",
        name = "enabled",
        havingValue = "true"
)
public final class WebSearchPracticeResourceProvider
        implements PracticeResourceProvider {

    private final WebSearchTool webSearchTool;

    public WebSearchPracticeResourceProvider(
            WebSearchTool webSearchTool
    ) {
        this.webSearchTool = webSearchTool;
    }

    @Override
    public String findPractice(String knowledgePointName) {
        return webSearchTool.searchWeb(
                knowledgePointName + " 练习题 答案 解析",
                null,
                3
        );
    }
}
