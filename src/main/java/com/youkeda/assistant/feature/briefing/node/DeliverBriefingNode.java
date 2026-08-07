package com.youkeda.assistant.feature.briefing.node;

import com.youkeda.assistant.feature.briefing.domain.BriefingState;
import com.youkeda.assistant.feature.briefing.domain.BriefingState;
import com.youkeda.assistant.platform.agent.workflow.graph.AgentNode;
import com.youkeda.assistant.platform.agent.workflow.graph.NodeOutcome;

/**
 * 将检查通过的简报标记为完成，返回草稿文本。
 * <p>实际发送由 SmartBriefingAgentLoop 在 COMPLETE 分支统一处理，
 * 避免走 HandlerResult 重复发送。</p>
 */
public final class DeliverBriefingNode implements AgentNode<BriefingState> {

    public static final String ID = "briefing_deliver";

    @Override
    public String id() {
        return ID;
    }

    @Override
    public NodeOutcome<BriefingState> execute(
            NodeContext context, BriefingState state) {
        return NodeOutcome.complete(state, state.draft(), 0);
    }
}
