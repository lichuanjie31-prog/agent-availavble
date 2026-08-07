package com.youkeda.assistant.feature.briefing.tool;

import com.youkeda.assistant.platform.agent.workflow.contract.AgentDirective;
import com.youkeda.assistant.platform.agent.workflow.contract.AgentEvent;
import com.youkeda.assistant.platform.agent.workflow.contract.ToolBean;
import com.youkeda.assistant.feature.briefing.domain.BriefingRequest;
import com.youkeda.assistant.feature.briefing.domain.BriefingState;
import com.youkeda.assistant.platform.agent.workflow.graph.AgentGraph;
import com.youkeda.assistant.platform.agent.workflow.engine.AgentGraphRunner;
import dev.langchain4j.agent.tool.P;
import dev.langchain4j.agent.tool.Tool;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * 智能简报的 LLM 可调用工具。
 *
 * <p>由 LangGraph 或 AgentLoop 内部的 LLM 按需调用，封装图编排的复杂度。
 */
@Component
@ToolBean
public class BriefingTool {

    private static final Logger log = LoggerFactory.getLogger(BriefingTool.class);

    private final AgentGraph<BriefingState> graph;
    private final AgentGraphRunner runner;

    public BriefingTool(
            @Qualifier("briefingAgentGraph") AgentGraph<BriefingState> graph,
            AgentGraphRunner runner) {
        this.graph = graph;
        this.runner = runner;
    }

    @Tool("生成每日智能简报。用户请求简报、新闻摘要、今日新闻时调用。")
    public String createBriefing(
            @P("简报主题，如：科技、财经、体育、综合") String topic,
            @P("简报风格：简洁/详细，默认简洁") String style) {
        log.info("BriefingTool 调用: topic={}, style={}", topic, style);

        List<String> topics = parseTopics(topic);
        try {
            BriefingRequest request = new BriefingRequest(
                    "生成" + topic + "简报", "", topics, 5);
            BriefingState initialState = BriefingState.from(request);

            var result = runner.run(
                    graph,
                    UUID.randomUUID().toString(),
                    AgentEvent.userMessage("", "生成" + topic + "简报", Map.of()),
                    initialState);

            if (result.directive() == AgentDirective.COMPLETE) {
                return result.output();
            }
            return "简报生成失败：" + cleanFailure(result.output());
        } catch (Exception e) {
            log.error("BriefingTool 执行异常", e);
            return "简报生成失败：" + e.getMessage();
        }
    }

    private static List<String> parseTopics(String topic) {
        if (topic == null || topic.isBlank() || "综合".equals(topic)) {
            return List.of("科技", "财经", "社会");
        }
        return List.of(topic.trim());
    }

    private static String cleanFailure(String value) {
        if (value == null) return "未知错误";
        String prefix = "node execution failed: ";
        return value.startsWith(prefix) ? value.substring(prefix.length()) : value;
    }
}
