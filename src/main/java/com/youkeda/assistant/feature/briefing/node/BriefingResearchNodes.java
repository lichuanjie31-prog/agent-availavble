package com.youkeda.assistant.feature.briefing.node;

import com.youkeda.assistant.feature.briefing.collection.BriefingCollector;
import com.youkeda.assistant.feature.briefing.domain.BriefingState;
import com.youkeda.assistant.platform.agent.workflow.graph.AgentNode;
import com.youkeda.assistant.platform.agent.workflow.graph.NodeOutcome;
import com.youkeda.assistant.platform.agent.workflow.react.ReActSignals;
import dev.langchain4j.data.message.AiMessage;
import dev.langchain4j.data.message.SystemMessage;
import dev.langchain4j.data.message.UserMessage;
import dev.langchain4j.model.chat.ChatLanguageModel;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.List;
import java.util.Objects;

/**
 * 简报资料研究使用的 Observe、Reason、Act 节点。
 */
public final class BriefingResearchNodes {

    public static final String OBSERVE = "briefing_observe";
    public static final String REASON = "briefing_reason";
    public static final String ACT = "briefing_search";
    public static final String CLARIFY = "briefing_clarify";
    public static final String WAIT_INPUT = "briefing_wait_input";
    public static final String GENERATE = "generate";
    public static final String NEED_INPUT = "need_input";
    private static final int MAX_COLLECTION_ATTEMPTS = 2;
    private static final String CLARIFY_SYSTEM_PROMPT = """
            你是用户简报需求的对话助手，只负责收集用户意图，不负责搜索或生成内容。
            判断是否已经了解以下信息：
            1. 用户想关注的主题（如：科技、财经、某公司、某行业、社会热点）
            2. 关注重点或方向（如：最新动态、深度分析、市场消息、综合）

            当前用户输入：%s

            如果两个信息都已经明确，输出：READY|主题|关注重点
            如果还需要补充信息，输出：ASK|你的问题（自然、简短，像日常对话）
            只输出一行，不要多余文字。
            """;

    private static final Logger log = LoggerFactory.getLogger(BriefingResearchNodes.class);

    private BriefingResearchNodes() {
    }

    /**
     * LLM 驱动的澄清节点 — 判断信息是否足够。
     * 信息不够时返回 NEED_INPUT signal，由 waitForInput 节点处理暂停。
     */
    public static AgentNode<BriefingState> clarify(ChatLanguageModel model) {
        Objects.requireNonNull(model, "model must not be null");
        return node(CLARIFY, (context, state) -> {
            if (state.collectionAttempts() > 0) {
                return NodeOutcome.continueWith(state, ReActSignals.OBSERVED);
            }
            if (state.topics() != null && !state.topics().isEmpty()) {
                return NodeOutcome.continueWith(state, ReActSignals.OBSERVED);
            }

            log.info("简报澄清: accumulatedInput={}", state.accumulatedInput());
            String prompt = CLARIFY_SYSTEM_PROMPT.formatted(state.accumulatedInput());
            try {
                var response = model.generate(List.of(
                        SystemMessage.from(prompt),
                        UserMessage.from(state.accumulatedInput())));
                AiMessage msg = response.content();
                String text = msg == null ? "" : msg.text().trim();
                if (text.startsWith("READY|")) {
                    String[] parts = text.split("\\|", 3);
                    String topics = parts.length > 1 ? parts[1].trim() : "";
                    String focus = parts.length > 2 ? parts[2].trim() : "";
                    BriefingState updated = state;
                    if (!topics.isBlank() && !topics.equals("-")) {
                        updated = updated.withTopics(List.of(topics));
                    }
                    if (!focus.isBlank() && !focus.equals("-")) {
                        updated = updated.withFocus(focus);
                    }
                    log.info("简报澄清完成, 主题={}, 关注重点={}", topics, focus);
                    return NodeOutcome.continueWith(updated, ReActSignals.OBSERVED);
                }
                if (text.startsWith("ASK|")) {
                    String question = text.substring(4).trim();
                    log.info("简报需要补充: {}", question);
                    return NodeOutcome.continueWith(
                            state.withPendingQuestion(question), NEED_INPUT);
                }
                log.warn("简报澄清解析失败, 原始输出={}", text);
                return NodeOutcome.continueWith(state, ReActSignals.OBSERVED);
            } catch (Exception e) {
                log.warn("简报澄清 LLM 调用失败, 默认放行: {}", e.getMessage());
                return NodeOutcome.continueWith(state, ReActSignals.OBSERVED);
            }
        });
    }

    /**
     * 等待用户输入节点 — 遵循 Housing 模式。
     */
    public static AgentNode<BriefingState> waitForInput() {
        return node(WAIT_INPUT, (context, state) -> {
            String question = state.pendingQuestion();
            if (!question.isBlank()) {
                // 首次进入 — 清掉 pendingQuestion 后暂停等用户，
                // 这样恢复时 pendingQuestion 为空就知道是第二次进入
                return NodeOutcome.waitForInput(
                        state.withPendingQuestion(""), question);
            }
            // 用户回复后恢复 — 合并输入，返回 clarify
            String newInput = context.event().input();
            log.info("简报收到用户输入: {}", newInput);
            return NodeOutcome.continueWith(
                    state.withAccumulatedInput(newInput), ReActSignals.OBSERVED);
        });
    }

    public static AgentNode<BriefingState> observe() {
        return node(OBSERVE, (context, state) ->
                NodeOutcome.continueWith(state, ReActSignals.OBSERVED));
    }

    public static AgentNode<BriefingState> reason() {
        return node(REASON, (context, state) -> {
            if (state.materials().hasNews()) {
                return NodeOutcome.continueWith(state, GENERATE);
            }
            if (state.collectionAttempts() >= MAX_COLLECTION_ATTEMPTS) {
                return NodeOutcome.fail(state, "没有可用的新闻资料");
            }
            return NodeOutcome.continueWith(state, ReActSignals.CALL_TOOLS);
        });
    }

    public static AgentNode<BriefingState> act(BriefingCollector collector) {
        Objects.requireNonNull(collector, "collector must not be null");
        return node(ACT, (context, state) -> NodeOutcome.continueWith(
                state.withMaterials(collector.collect(state.request())),
                ReActSignals.ACTED));
    }

    private static AgentNode<BriefingState> node(
            String id, Behavior behavior) {
        return new AgentNode<>() {
            @Override
            public String id() {
                return id;
            }

            @Override
            public NodeOutcome<BriefingState> execute(
                    NodeContext context, BriefingState state) {
                return behavior.execute(context, state);
            }
        };
    }

    @FunctionalInterface
    private interface Behavior {
        NodeOutcome<BriefingState> execute(
                AgentNode.NodeContext context, BriefingState state);
    }
}
