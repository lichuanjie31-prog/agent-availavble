package com.youkeda.assistant.feature.learning.studycoach;

import com.youkeda.assistant.platform.agent.workflow.contract.*;
import com.youkeda.assistant.feature.learning.application.StudyCoachService;
import org.bsc.langgraph4j.CompiledGraph;
import org.bsc.langgraph4j.StateGraph;
import org.bsc.langgraph4j.action.NodeAction;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Map;

import static org.bsc.langgraph4j.StateGraph.END;
import static org.bsc.langgraph4j.StateGraph.START;
import static org.bsc.langgraph4j.action.AsyncNodeAction.node_async;

@Deprecated(forRemoval = true)
public final class StudyCoachAgentLoop implements AgentLoop {
    public static final String ID = "study_coach";
    private static final String LOAD = "load_context";
    private static final String HANDLE = "handle_event";

    private static final Logger log = LoggerFactory.getLogger(StudyCoachAgentLoop.class);

    private final CompiledGraph<StudyCoachState> graph;

    public StudyCoachAgentLoop(StudyCoachService service) {
        NodeAction<StudyCoachState> load = state -> Map.of();
        NodeAction<StudyCoachState> handle = state -> {
            AgentLoopResult result = service.handle(
                    new AgentLoopContext(state.input(), state.attributes()));
            return Map.of(
                    StudyCoachState.STATUS, result.status().name(),
                    StudyCoachState.OUTPUT, result.output(),
                    StudyCoachState.RESULT_STATE, result.state());
        };
        try {
            this.graph = new StateGraph<>(StudyCoachState::new)
                    .addNode(LOAD, node_async(load))
                    .addNode(HANDLE, node_async(handle))
                    .addEdge(START, LOAD)
                    .addEdge(LOAD, HANDLE)
                    .addEdge(HANDLE, END)
                    .compile();
        } catch (Exception e) {
            throw new IllegalStateException("Cannot compile study coach graph", e);
        }
    }

    @Override
    public String id() {
        return ID;
    }

    @Override
    public boolean supports(String text) {
        if (text == null) return false;
        return containsAny(text, "学习计划", "每日督学", "学习任务", "学习提醒", "督学",
                "复习计划", "学习进度", "学习打卡", "今天学什么", "课程计划");
    }

    private static boolean containsAny(String text, String... keywords) {
        for (String kw : keywords) {
            if (text.contains(kw)) return true;
        }
        return false;
    }

    @Override
    public AgentLoopResult execute(AgentLoopContext context) {
        // === 补全阶段 ===

        String input = context.input();
        if (input == null || input.isBlank()) {
            return AgentLoopResult.paused(
                    "请描述您的学习需求，例如：\n" +
                    "- 帮我制定今天的学习计划\n" +
                    "- 今天有哪些学习任务\n" +
                    "- 提醒我做数学练习题",
                    context.attributes());
        }

        if (isVagueQuery(input)) {
            return AgentLoopResult.paused(
                    "请告诉我具体的学习内容，例如：\n" +
                    "- 我想重点复习数学的三角函数\n" +
                    "- 今天有 2 小时学习时间，帮我安排\n" +
                    "- 我的英语单词需要复习",
                    context.attributes());
        }

        // === 执行阶段 ===

        try {
            StudyCoachState state = graph.invoke(Map.of(
                            StudyCoachState.INPUT, input,
                            StudyCoachState.ATTRIBUTES, context.attributes()))
                    .orElseThrow(() -> new IllegalStateException("Study coach graph returned no state"));
            return new AgentLoopResult(AgentLoopStatus.valueOf(state.status()),
                    state.output(), state.resultState());
        } catch (Exception e) {
            log.error("学习督学执行异常: input={}", truncate(input, 60), e);
            return AgentLoopResult.failed("学习督学暂时无法处理，请稍后重试。");
        }
    }

    private static boolean isVagueQuery(String text) {
        String t = text.trim();
        // 纯关键词（不超过 4 个字）且无具体学科/时间信息
        if (t.length() > 4) return false;
        return !t.matches(".*[数学语文英语物理化学科目课时].*");
    }

    private static String truncate(String text, int maxLen) {
        if (text == null) return "";
        text = text.replace("\n", " ").trim();
        return text.length() > maxLen ? text.substring(0, maxLen) + "..." : text;
    }
}
