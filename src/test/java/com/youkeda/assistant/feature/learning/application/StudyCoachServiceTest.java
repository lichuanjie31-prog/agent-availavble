package com.youkeda.assistant.feature.learning.application;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.youkeda.assistant.feature.learning.domain.LearningModelResponse;
import com.youkeda.assistant.feature.learning.port.LearningModelPort;
import com.youkeda.assistant.feature.learning.port.LearningPlanRepository;
import com.youkeda.assistant.feature.learning.port.LearningTaskRepository;
import com.youkeda.assistant.platform.agent.workflow.contract.AgentLoopContext;
import com.youkeda.assistant.platform.agent.workflow.contract.AgentLoopStatus;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class StudyCoachServiceTest {
    @Test
    void acceptsJsonEmbeddedAfterModelExplanation() {
        LearningPlanRepository plans = mock(LearningPlanRepository.class);
        when(plans.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        LearningModelPort model = request -> new LearningModelResponse("""
                Here is the extracted result:
                {"action":"CREATE","planName":null,"goal":null,"currentLevel":null,
                 "deadline":null,"dailyMinutes":null,"completionPercent":null}
                """);
        StudyCoachService service = new StudyCoachService(plans,
                mock(LearningTaskRepository.class), model, new ObjectMapper(), Clock.systemUTC());

        var result = service.handle(new AgentLoopContext("create a Java study plan",
                Map.of("conversationKey", "user-1")));

        assertEquals(AgentLoopStatus.PAUSED, result.status());
    }
}
