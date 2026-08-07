package com.youkeda.assistant.feature.learning.application.runtime;

import com.youkeda.assistant.feature.learning.domain.diagnosis.KnowledgePointPerformance;
import com.youkeda.assistant.feature.learning.domain.diagnosis.WrongQuestionAnalysisService;
import com.youkeda.assistant.feature.learning.domain.diagnosis.WrongQuestionRecord;
import com.youkeda.assistant.feature.learning.application.review.WeeklyLearningSnapshot;


import com.youkeda.assistant.platform.knowledge.rag.model.KnowledgeDocumentResponse;
import com.youkeda.assistant.platform.knowledge.rag.model.KnowledgeDocumentStatus;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.time.LocalDate;
import java.time.Clock;
import java.util.List;

@RestController
@RequestMapping("/api/course-learning")
@ConditionalOnProperty(
        prefix = "agent.loop.course-learning",
        name = "enabled",
        havingValue = "true"
)
public final class CourseLearningController {

    private final CourseLearningDataStore dataStore;
    private final CourseMaterialWorkflowService materialWorkflow;
    private final Clock clock;
    private final WrongQuestionAnalysisService analysisService =
            new WrongQuestionAnalysisService();

    public CourseLearningController(
            CourseLearningDataStore dataStore,
            CourseMaterialWorkflowService materialWorkflow,
            Clock courseLearningClock
    ) {
        this.dataStore = dataStore;
        this.materialWorkflow = materialWorkflow;
        this.clock = courseLearningClock;
    }

    @PostMapping(
            value = "/materials/{knowledgeBaseId}",
            consumes = MediaType.MULTIPART_FORM_DATA_VALUE
    )
    public KnowledgeDocumentResponse uploadMaterial(
            @PathVariable String knowledgeBaseId,
            @RequestParam(
                    value = "courseId",
                    required = false
            ) String courseId,
            @RequestParam("file") MultipartFile file
    ) {
        String resolvedCourseId =
                courseId == null || courseId.isBlank()
                        ? knowledgeBaseId
                        : courseId;
        var material = materialWorkflow.upload(
                knowledgeBaseId,
                resolvedCourseId,
                file
        );
        return new KnowledgeDocumentResponse(material.id(), material.knowledgeBaseId(),
                material.fileName(), material.sizeBytes(), material.chunkCount(),
                KnowledgeDocumentStatus.valueOf(material.status().name()),
                material.errorMessage(), material.createdAt(), material.updatedAt());
    }

    @PostMapping("/plans")
    public CourseLearningPlan savePlan(
            @RequestBody CourseLearningPlan plan
    ) {
        dataStore.upsertPlan(plan);
        return plan;
    }

    @PostMapping("/performances")
    public List<KnowledgePointPerformance> savePerformances(
            @RequestBody PerformanceRequest request
    ) {
        dataStore.replacePerformances(
                request.courseId(),
                request.performances()
        );
        return request.performances();
    }

    @PostMapping("/wrong-questions")
    public List<KnowledgePointPerformance> saveWrongQuestions(
            @RequestBody WrongQuestionRequest request
    ) {
        List<KnowledgePointPerformance> values =
                analysisService.summarize(request.records());
        dataStore.replacePerformances(request.courseId(), values);
        if (!request.records().isEmpty()) {
            dataStore.recordActivity(
                    new CourseLearningActivity(
                            "wrong:%s:%s:%s".formatted(
                                    request.courseId(),
                                    LocalDate.now(clock),
                                    request.records().hashCode()
                            ),
                            request.courseId(),
                            LocalDate.now(clock),
                            CourseLearningActivityType
                                    .WRONG_QUESTION_ADDED,
                            request.records().size()
                    )
            );
        }
        return values;
    }

    @PostMapping("/tasks/complete")
    public TaskCompletionRequest completeTask(
            @RequestBody TaskCompletionRequest request
    ) {
        LocalDate completedOn = request.completedOn() == null
                ? LocalDate.now(clock)
                : request.completedOn();
        dataStore.recordActivity(
                new CourseLearningActivity(
                        "completed:%s:%s".formatted(
                                request.courseId(),
                                request.taskId()
                        ),
                        request.courseId(),
                        completedOn,
                        CourseLearningActivityType.TASK_COMPLETED,
                        1
                )
        );
        return new TaskCompletionRequest(
                request.courseId(),
                request.taskId(),
                completedOn
        );
    }

    @PostMapping("/snapshots")
    public WeeklyLearningSnapshot saveSnapshot(
            @RequestBody WeeklyLearningSnapshot snapshot
    ) {
        dataStore.upsertSnapshot(snapshot);
        return snapshot;
    }

    @PostMapping("/exam-date")
    public ExamDateRequest saveExamDate(
            @RequestBody ExamDateRequest request
    ) {
        dataStore.setExamDate(
                request.courseId(),
                request.examDate()
        );
        return request;
    }

    public record PerformanceRequest(
            String courseId,
            List<KnowledgePointPerformance> performances
    ) {
    }

    public record WrongQuestionRequest(
            String courseId,
            List<WrongQuestionRecord> records
    ) {
    }

    public record ExamDateRequest(
            String courseId,
            LocalDate examDate
    ) {
    }

    public record TaskCompletionRequest(
            String courseId,
            String taskId,
            LocalDate completedOn
    ) {
    }
}
