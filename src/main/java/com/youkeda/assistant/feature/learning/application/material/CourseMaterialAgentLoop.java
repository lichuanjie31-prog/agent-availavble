package com.youkeda.assistant.feature.learning.application.material;

import com.youkeda.assistant.platform.agent.workflow.contract.AgentDirective;
import com.youkeda.assistant.platform.agent.workflow.contract.AgentEvent;
import com.youkeda.assistant.platform.agent.workflow.contract.AgentLoop;
import com.youkeda.assistant.platform.agent.workflow.contract.AgentLoopContext;
import com.youkeda.assistant.platform.agent.workflow.contract.AgentLoopResult;
import com.youkeda.assistant.feature.learning.domain.material.workflow.CourseMaterialGraphState;
import com.youkeda.assistant.feature.learning.application.material.workflow.CourseMaterialGraphDefinition;
import com.youkeda.assistant.platform.agent.workflow.graph.AgentGraph;
import com.youkeda.assistant.feature.learning.domain.material.CourseMaterialRetryPolicy;
import com.youkeda.assistant.platform.agent.workflow.engine.AgentGraphRunner;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Map;
import java.util.Objects;
import java.util.UUID;

/**
 * 课程资料兼容入口，由全局状态图运行时执行。
 */
public final class CourseMaterialAgentLoop implements AgentLoop {

    private static final Logger log = LoggerFactory.getLogger(CourseMaterialAgentLoop.class);

    public static final String FILE_ID = "fileId";
    public static final String COURSE_ID = "courseId";
    public static final String CURRENT_STEP = "currentStep";
    public static final String RETRY_COUNT = "retryCount";
    public static final String TEXT_ID = "textId";
    public static final String NEXT_CHUNK_INDEX = "nextChunkIndex";
    public static final String TOTAL_CHUNKS = "totalChunks";

    private final AgentGraph<CourseMaterialGraphState> graph;
    private final AgentGraphRunner runner;

    public CourseMaterialAgentLoop(
            CourseMaterialInputValidator validator,
            CourseMaterialParsingService parsingService,
            CourseMaterialOcrService ocrService,
            CourseMaterialTextStore textStore,
            CourseMaterialRetryPolicy retryPolicy) {
        this(validator, parsingService, ocrService, textStore, retryPolicy, null);
    }

    public CourseMaterialAgentLoop(
            CourseMaterialInputValidator validator,
            CourseMaterialParsingService parsingService,
            CourseMaterialOcrService ocrService,
            CourseMaterialTextStore textStore,
            CourseMaterialRetryPolicy retryPolicy,
            CourseMaterialIndexingService indexingService) {
        graph = CourseMaterialGraphDefinition.create(
                validator, parsingService, ocrService, textStore, retryPolicy, indexingService);
        runner = new AgentGraphRunner();
    }

    @Override
    public String id() {
        return CourseMaterialGraphDefinition.ID;
    }

    @Override
    public AgentLoopResult execute(AgentLoopContext context) {
        // === 补全阶段 ===

        Map<String, Object> attrs = context.attributes();
        String fileId = attr(attrs, FILE_ID);
        String courseId = attr(attrs, COURSE_ID);
        if (fileId.isBlank() && courseId.isBlank()) {
            return AgentLoopResult.paused(
                    "缺少课程资料信息，需要 fileId 或 courseId。",
                    attrs);
        }

        // === 执行阶段 ===

        try {
            CourseMaterialGraphState initialState = CourseMaterialGraphState.from(attrs);
            String correlationKey = context.attribute("conversationKey", String.class)
                    .orElse("course-material");
            var result = runner.run(
                    graph,
                    UUID.randomUUID().toString(),
                    AgentEvent.userMessage(correlationKey, context.input(), attrs),
                    initialState);
            if (result.directive() == AgentDirective.COMPLETE) {
                return AgentLoopResult.completed(result.output());
            }
            if (result.directive() == AgentDirective.WAIT_INPUT
                    || result.directive() == AgentDirective.RETRY_LATER) {
                return AgentLoopResult.paused(result.output(), toStateMap(result.state()));
            }
            return AgentLoopResult.failed(result.output());
        } catch (Exception error) {
            log.error("课程资料处理异常: fileId={}, courseId={}", fileId, courseId, error);
            return AgentLoopResult.failed("课程资料处理异常：" + error.getMessage());
        }
    }

    private static String attr(Map<String, Object> attrs, String key) {
        Object v = attrs.get(key);
        return v instanceof String s ? s : "";
    }

    private static Map<String, Object> toStateMap(CourseMaterialGraphState state) {
        Map<String, Object> values = new java.util.LinkedHashMap<>();
        if (!state.fileId().isBlank()) values.put(FILE_ID, state.fileId());
        if (!state.courseId().isBlank()) values.put(COURSE_ID, state.courseId());
        if (!state.textId().isBlank()) values.put(TEXT_ID, state.textId());
        values.put(NEXT_CHUNK_INDEX, state.nextChunkIndex());
        values.put(TOTAL_CHUNKS, state.totalChunks());
        values.put(RETRY_COUNT, state.retryCount());
        return Map.copyOf(values);
    }
}
