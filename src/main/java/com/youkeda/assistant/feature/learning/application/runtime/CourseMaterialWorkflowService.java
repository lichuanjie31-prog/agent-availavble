package com.youkeda.assistant.feature.learning.application.runtime;

import com.youkeda.assistant.platform.agent.workflow.contract.AgentLoopContext;
import com.youkeda.assistant.platform.agent.workflow.contract.AgentLoopResult;
import com.youkeda.assistant.platform.agent.workflow.contract.AgentLoopStatus;
import com.youkeda.assistant.feature.learning.application.material.CourseMaterialAgentLoop;
import com.youkeda.assistant.feature.learning.domain.material.CourseMaterialStep;
import com.youkeda.assistant.feature.learning.port.LearningKnowledgePort;
import com.youkeda.assistant.feature.learning.port.LearningKnowledgePort.MaterialDocument;
import com.youkeda.assistant.feature.learning.port.LearningKnowledgePort.MaterialStatus;
import com.youkeda.assistant.feature.learning.port.LearningKnowledgePort.MaterialUpdate;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.event.EventListener;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.time.Instant;
import java.time.Clock;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executor;

/**
 * 课程资料上传与 AgentLoop 之间的编排层。
 * 文件先持久化，再由后台线程按照数据库中的断点状态继续处理。
 */
@Service
@ConditionalOnProperty(
        prefix = "agent.loop.course-learning",
        name = "enabled",
        havingValue = "true"
)
public final class CourseMaterialWorkflowService {

    private final LearningKnowledgePort knowledge;
    private final CourseMaterialAgentLoop materialLoop;
    private final Executor executor;
    private final CourseLearningActivityRecorder activityRecorder;
    private final Clock clock;
    private final Set<String> running = ConcurrentHashMap.newKeySet();

    public CourseMaterialWorkflowService(
            LearningKnowledgePort knowledge,
            CourseMaterialAgentLoop materialLoop,
            CourseLearningActivityRecorder activityRecorder,
            Clock courseLearningClock,
            @Qualifier("ragIndexingExecutor") Executor executor
    ) {
        this.knowledge = knowledge;
        this.materialLoop = materialLoop;
        this.activityRecorder = activityRecorder;
        this.clock = courseLearningClock;
        this.executor = executor;
    }

    public MaterialDocument upload(
            String knowledgeBaseId,
            String courseId,
            MultipartFile file
    ) {
        try {
            MaterialDocument material = knowledge.storeCourseMaterial(
                    knowledgeBaseId, courseId, file.getOriginalFilename(), file.getBytes());
            submit(material.id());
            return material;
        } catch (java.io.IOException error) {
            throw new IllegalStateException("Course material read failed", error);
        }
    }

    @EventListener(ApplicationReadyEvent.class)
    public void resumeAfterRestart() {
        resumePendingMaterials();
    }

    @Scheduled(
            cron = "${agent.loop.course-learning.material-retry-cron:"
                    + "0 */5 * * * *}"
    )
    public void resumePendingMaterials() {
        knowledge
                .findByStatus(MaterialStatus.PROCESSING)
                .stream()
                .filter(value -> value.courseId() != null)
                .filter(this::isAutomaticallyResumable)
                .forEach(value -> submit(value.id()));
    }

    private boolean isAutomaticallyResumable(MaterialDocument document) {
        String step = document.processingStep();
        return CourseMaterialStep.PARSING_DOCUMENT.name().equals(step)
                || CourseMaterialStep.WAITING_FOR_OCR.name().equals(step)
                || CourseMaterialStep.INDEXING.name().equals(step)
                || CourseMaterialStep.WAITING_FOR_INDEX.name().equals(step);
    }

    private void submit(String documentId) {
        if (!running.add(documentId)) {
            return;
        }
        try {
            executor.execute(() -> {
                try {
                    process(documentId);
                } finally {
                    running.remove(documentId);
                }
            });
        } catch (RuntimeException e) {
            running.remove(documentId);
            throw e;
        }
    }

    private void process(String documentId) {
        MaterialDocument document = knowledge.findById(documentId).orElse(null);
        if (document == null
                || document.status() != MaterialStatus.PROCESSING) {
            return;
        }
        try {
            AgentLoopResult result = materialLoop.execute(
                    new AgentLoopContext(
                            "处理课程资料",
                            attributes(document)
                    )
            );
            applyResult(document, result);
        } catch (RuntimeException e) {
            knowledge.update(update(document, MaterialStatus.FAILED,
                    document.processingStep(), document.retryCount(), document.textId(),
                    document.nextChunkIndex(), document.totalChunks(), 0,
                    limit(e.getMessage())));
        }
    }

    private Map<String, Object> attributes(
            MaterialDocument document
    ) {
        Map<String, Object> values = new LinkedHashMap<>();
        values.put(CourseMaterialAgentLoop.FILE_ID, document.id());
        values.put(
                CourseMaterialAgentLoop.COURSE_ID,
                document.courseId()
        );
        if (document.processingStep() != null) {
            values.put(
                    CourseMaterialAgentLoop.CURRENT_STEP,
                    document.processingStep()
            );
        }
        values.put(
                CourseMaterialAgentLoop.RETRY_COUNT,
                document.retryCount()
        );
        if (document.textId() != null) {
            values.put(
                    CourseMaterialAgentLoop.TEXT_ID,
                    document.textId()
            );
        }
        values.put(
                CourseMaterialAgentLoop.NEXT_CHUNK_INDEX,
                document.nextChunkIndex()
        );
        values.put(
                CourseMaterialAgentLoop.TOTAL_CHUNKS,
                document.totalChunks()
        );
        return Map.copyOf(values);
    }

    private void applyResult(MaterialDocument document, AgentLoopResult result) {
        MaterialStatus status = MaterialStatus.PROCESSING;
        String step = document.processingStep();
        int retryCount = document.retryCount();
        String textId = document.textId();
        int nextChunkIndex = document.nextChunkIndex();
        int totalChunks = document.totalChunks();
        int chunkCount = document.chunkCount();
        String errorMessage = result.status() == AgentLoopStatus.FAILED
                ? limit(result.output()) : null;

        if (result.status() == AgentLoopStatus.COMPLETED) {
            status = MaterialStatus.READY;
            step = CourseMaterialStep.COMPLETED.name();
            chunkCount = nextChunkIndex;
            totalChunks = nextChunkIndex;
            activityRecorder.recordActivity(
                    new CourseLearningActivity(
                            "material:" + document.id(),
                            document.courseId(),
                            LocalDate.now(clock),
                            CourseLearningActivityType.MATERIAL_INDEXED,
                            1
                    )
            );
        } else if (result.status() == AgentLoopStatus.FAILED) {
            status = MaterialStatus.FAILED;
        } else {
            Map<String, Object> state = result.state();
            Object stateStep = state.get(CourseMaterialAgentLoop.CURRENT_STEP);
            if (stateStep != null) step = stateStep.toString();
            retryCount = number(state.get(CourseMaterialAgentLoop.RETRY_COUNT), retryCount);
            Object stateTextId = state.get(CourseMaterialAgentLoop.TEXT_ID);
            if (stateTextId != null) textId = stateTextId.toString();
            nextChunkIndex = number(
                    state.get(CourseMaterialAgentLoop.NEXT_CHUNK_INDEX), nextChunkIndex);
            totalChunks = number(
                    state.get(CourseMaterialAgentLoop.TOTAL_CHUNKS), totalChunks);
        }
        knowledge.update(update(document, status, step, retryCount, textId,
                nextChunkIndex, totalChunks, chunkCount, errorMessage));
    }

    private MaterialUpdate update(MaterialDocument document, MaterialStatus status,
                                  String step, int retryCount, String textId,
                                  int nextChunkIndex, int totalChunks, int chunkCount,
                                  String errorMessage) {
        return new MaterialUpdate(document.id(), status, step, retryCount, textId,
                nextChunkIndex, totalChunks, chunkCount, errorMessage, Instant.now(clock));
    }

    private int number(Object value, int fallback) {
        return value instanceof Number number
                ? number.intValue()
                : fallback;
    }

    private String limit(String value) {
        if (value == null) {
            return "未知错误";
        }
        return value.length() <= 2000
                ? value
                : value.substring(0, 2000);
    }
}
