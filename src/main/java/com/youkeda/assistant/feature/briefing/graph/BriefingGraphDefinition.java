package com.youkeda.assistant.feature.briefing.graph;

import com.youkeda.assistant.feature.briefing.collection.BriefingCollector;
import com.youkeda.assistant.feature.briefing.core.BriefingGenerator;
import com.youkeda.assistant.platform.agent.workflow.contract.AgentExecutionPolicy;
import com.youkeda.assistant.feature.briefing.domain.BriefingState;
import com.youkeda.assistant.feature.briefing.node.BriefingResearchNodes;
import com.youkeda.assistant.feature.briefing.node.DeliverBriefingNode;
import com.youkeda.assistant.feature.briefing.node.GenerateBriefingNode;
import com.youkeda.assistant.feature.briefing.node.ReviewBriefingNode;
import com.youkeda.assistant.platform.agent.workflow.graph.AgentGraph;
import com.youkeda.assistant.platform.agent.workflow.react.ReActSignals;
import dev.langchain4j.model.chat.ChatLanguageModel;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Duration;

/**
 * 智能简报状态图 — LLM 驱动的多轮澄清 + ReAct 搜索 + 生成/审核/发送。
 */
@Configuration
public class BriefingGraphDefinition {

    public static final String ID = "smart_briefing";

    @Bean
    public AgentGraph<BriefingState> briefingAgentGraph(
            BriefingCollector collector,
            BriefingGenerator generator,
            ChatLanguageModel chatModel) {
        return create(collector, generator, chatModel);
    }

    public static AgentGraph<BriefingState> create(
            BriefingCollector collector,
            BriefingGenerator generator,
            ChatLanguageModel chatModel) {
        var clarify = BriefingResearchNodes.clarify(chatModel);
        var waitInput = BriefingResearchNodes.waitForInput();
        var observe = BriefingResearchNodes.observe();
        var reason = BriefingResearchNodes.reason();
        var act = BriefingResearchNodes.act(collector);
        var generate = new GenerateBriefingNode(generator);
        var review = new ReviewBriefingNode();
        var deliver = new DeliverBriefingNode();

        return AgentGraph.<BriefingState>builder(ID)
                .startAt(clarify.id())
                .policy(new AgentExecutionPolicy(
                        20, 14_000, Duration.ofMinutes(3), 6))
                // 澄清循环
                .node(clarify)
                .node(waitInput)
                .edgeOn(clarify.id(), observe.id(), 100, ReActSignals.OBSERVED)
                .edgeOn(clarify.id(), waitInput.id(), 90, BriefingResearchNodes.NEED_INPUT)
                .edgeOn(waitInput.id(), clarify.id(), 100, ReActSignals.OBSERVED)
                // ReAct 搜索循环
                .node(observe)
                .node(reason)
                .node(act)
                .edgeOn(observe.id(), reason.id(), 100, ReActSignals.OBSERVED)
                .edgeOn(reason.id(), act.id(), 100, ReActSignals.CALL_TOOLS)
                .edgeOn(reason.id(), observe.id(), 90, ReActSignals.CONTINUE_REASONING)
                .edgeOn(act.id(), observe.id(), 100, ReActSignals.ACTED)
                // 生成 → 审核 → 发送
                .node(generate)
                .node(review)
                .node(deliver)
                .edgeOn(reason.id(), generate.id(), 80, BriefingResearchNodes.GENERATE)
                .edgeOn(generate.id(), review.id(), 100, GenerateBriefingNode.GENERATED)
                .edgeOn(review.id(), generate.id(), 100, ReviewBriefingNode.REVISE)
                .edgeOn(review.id(), deliver.id(), 90, ReviewBriefingNode.APPROVED)
                .build();
    }
}
