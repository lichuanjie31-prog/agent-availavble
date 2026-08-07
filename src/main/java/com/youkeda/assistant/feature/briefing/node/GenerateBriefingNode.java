package com.youkeda.assistant.feature.briefing.node;

import com.youkeda.assistant.feature.briefing.core.BriefingGenerator;
import com.youkeda.assistant.feature.briefing.domain.BriefingState;
import com.youkeda.assistant.platform.agent.workflow.graph.AgentNode;
import com.youkeda.assistant.platform.agent.workflow.graph.NodeOutcome;

import java.util.Objects;

/**
 * 根据已观察到的资料生成简报草稿。
 */
public final class GenerateBriefingNode implements AgentNode<BriefingState> {

    public static final String ID = "briefing_generate";
    public static final String GENERATED = "generated";
    private final BriefingGenerator generator;

    public GenerateBriefingNode(BriefingGenerator generator) {
        this.generator = Objects.requireNonNull(
                generator, "generator must not be null");
    }

    @Override
    public String id() {
        return ID;
    }

    @Override
    public NodeOutcome<BriefingState> execute(
            NodeContext context, BriefingState state) {
        String draft = generator.generate(state.request(), state.materials());
        return NodeOutcome.continueWith(
                state.withDraft(draft), GENERATED, estimateTokens(draft));
    }

    private static long estimateTokens(String text) {
        return text == null ? 0 : Math.max(1, text.length() / 2L);
    }
}
