package com.youkeda.assistant.feature.briefing.graph;

import com.youkeda.assistant.feature.briefing.collection.BriefingCollector;
import com.youkeda.assistant.feature.briefing.collection.BriefingMaterials;
import com.youkeda.assistant.feature.briefing.core.BriefingGenerator;
import com.youkeda.assistant.feature.briefing.domain.BriefingRequest;
import com.youkeda.assistant.platform.agent.workflow.contract.AgentDirective;
import com.youkeda.assistant.platform.agent.workflow.contract.AgentEvent;
import com.youkeda.assistant.feature.briefing.domain.BriefingState;
import com.youkeda.assistant.platform.agent.workflow.engine.AgentGraphRunner;
import dev.langchain4j.model.chat.ChatLanguageModel;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class BriefingGraphTest {

    private final BriefingCollector collector = mock(BriefingCollector.class);
    private final BriefingGenerator generator = mock(BriefingGenerator.class);
    private final ChatLanguageModel chatModel = mock(ChatLanguageModel.class);

    @Test
    void loopsThroughObserveReasonAndActUntilMaterialsAreAvailable()
            throws Exception {
        BriefingRequest request = request();
        when(collector.collect(request))
                .thenReturn(new BriefingMaterials(Map.of(), List.of("暂时失败")))
                .thenReturn(new BriefingMaterials(
                        Map.of("Agent", "新闻资料"), List.of()));
        when(generator.generate(request, new BriefingMaterials(
                Map.of("Agent", "新闻资料"), List.of())))
                .thenReturn("Agent 简报");

        var result = new AgentGraphRunner().run(
                BriefingGraphDefinition.create(collector, generator, chatModel),
                "task-1",
                AgentEvent.userMessage(
                        request.conversationKey(), request.goal(), Map.of()),
                BriefingState.from(request));

        assertEquals(AgentDirective.COMPLETE, result.directive());
        assertEquals(2, result.state().collectionAttempts());
        verify(collector, times(2)).collect(request);
    }

    @Test
    void loopsFromReviewBackToGenerationForAnEmptyDraft() throws Exception {
        BriefingRequest request = request();
        BriefingMaterials materials = new BriefingMaterials(
                Map.of("Agent", "新闻资料"), List.of());
        when(collector.collect(request)).thenReturn(materials);
        when(generator.generate(request, materials))
                .thenReturn("")
                .thenReturn("修订后的简报");

        var result = new AgentGraphRunner().run(
                BriefingGraphDefinition.create(collector, generator, chatModel),
                "task-2",
                AgentEvent.userMessage(
                        request.conversationKey(), request.goal(), Map.of()),
                BriefingState.from(request));

        assertEquals(AgentDirective.COMPLETE, result.directive());
        assertEquals(2, result.state().generationAttempts());
        verify(generator, times(2)).generate(request, materials);
    }

    private static BriefingRequest request() {
        return new BriefingRequest(
                "生成 Agent 简报", "account:user", List.of("Agent"), 3);
    }
}
