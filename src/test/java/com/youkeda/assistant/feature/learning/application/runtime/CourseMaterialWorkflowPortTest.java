package com.youkeda.assistant.feature.learning.application.runtime;

import com.youkeda.assistant.platform.agent.workflow.contract.AgentLoopResult;
import com.youkeda.assistant.feature.learning.application.material.CourseMaterialAgentLoop;
import com.youkeda.assistant.feature.learning.port.LearningKnowledgePort;
import org.junit.jupiter.api.Test;
import org.springframework.web.multipart.MultipartFile;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class CourseMaterialWorkflowPortTest {
    @Test
    void workflowUsesLearningKnowledgePortForRagState() throws Exception {
        Instant now = Instant.parse("2026-07-30T08:00:00Z");
        FakeKnowledgePort knowledge = new FakeKnowledgePort(now);
        CourseMaterialAgentLoop loop = mock(CourseMaterialAgentLoop.class);
        when(loop.execute(any())).thenReturn(AgentLoopResult.completed("done"));
        List<CourseLearningActivity> activities = new ArrayList<>();
        var workflow = new CourseMaterialWorkflowService(knowledge, loop, activities::add,
                Clock.fixed(now, ZoneOffset.UTC), Runnable::run);
        MultipartFile file = mock(MultipartFile.class);
        when(file.getOriginalFilename()).thenReturn("notes.pdf");
        when(file.getBytes()).thenReturn(new byte[]{1, 2, 3});

        workflow.upload("kb-1", "course-1", file);

        assertEquals(LearningKnowledgePort.MaterialStatus.READY,
                knowledge.updates.get(0).status());
        assertEquals(1, activities.size());
    }

    private static final class FakeKnowledgePort implements LearningKnowledgePort {
        private final MaterialDocument material;
        private final List<MaterialUpdate> updates = new ArrayList<>();

        private FakeKnowledgePort(Instant now) {
            material = new MaterialDocument("material-1", "kb-1", "course-1", "notes.pdf",
                    3, MaterialStatus.PROCESSING, "PARSING_DOCUMENT", 0, null,
                    0, 0, 0, null, now, now);
        }

        @Override public MaterialDocument storeCourseMaterial(
                String knowledgeBaseId, String courseId, String fileName, byte[] content) {
            return material;
        }
        @Override public Optional<MaterialDocument> findById(String id) {
            return Optional.of(material);
        }
        @Override public List<MaterialDocument> findByStatus(MaterialStatus status) {
            return List.of(material);
        }
        @Override public void update(MaterialUpdate update) { updates.add(update); }
    }
}
