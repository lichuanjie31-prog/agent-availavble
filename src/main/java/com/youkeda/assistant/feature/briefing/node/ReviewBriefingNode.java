package com.youkeda.assistant.feature.briefing.node;

import com.youkeda.assistant.feature.briefing.domain.BriefingState;
import com.youkeda.assistant.platform.agent.workflow.graph.AgentNode;
import com.youkeda.assistant.platform.agent.workflow.graph.NodeOutcome;

/**
 * 检查简报草稿并通过循环边要求重新生成。
 */
public final class ReviewBriefingNode implements AgentNode<BriefingState> {

    public static final String ID = "briefing_review";
    public static final String APPROVED = "approved";
    public static final String REVISE = "revise";
    private static final int MAX_GENERATION_ATTEMPTS = 2;

    @Override
    public String id() {
        return ID;
    }

    @Override
    public NodeOutcome<BriefingState> execute(
            NodeContext context, BriefingState state) {
        if (!state.draft().isBlank()) {
            return NodeOutcome.continueWith(state, APPROVED);
        }
        if (state.generationAttempts() < MAX_GENERATION_ATTEMPTS) {
            return NodeOutcome.continueWith(state, REVISE);
        }
        return NodeOutcome.fail(state, "模型未返回简报内容");
    }
}
