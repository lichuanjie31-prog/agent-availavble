package com.youkeda.assistant.feature.learning.application.material.workflow;

import com.youkeda.assistant.platform.agent.workflow.contract.AgentExecutionPolicy;
import com.youkeda.assistant.feature.learning.application.material.CourseMaterialIndexingService;
import com.youkeda.assistant.feature.learning.application.material.CourseMaterialInputValidator;
import com.youkeda.assistant.feature.learning.application.material.CourseMaterialOcrService;
import com.youkeda.assistant.feature.learning.application.material.CourseMaterialParsingService;
import com.youkeda.assistant.feature.learning.domain.material.CourseMaterialRetryPolicy;
import com.youkeda.assistant.feature.learning.application.material.CourseMaterialTextStore;
import com.youkeda.assistant.feature.learning.domain.material.workflow.CourseMaterialGraphState;
import com.youkeda.assistant.platform.agent.workflow.graph.AgentGraph;

import java.time.Duration;

/**
 * 课程资料状态图定义。
 *
 * <p>关键循环边：
 * <ul>
 *   <li>INDEX_CHUNK → INDEX_CHUNK — 逐块索引直到完成</li>
 *   <li>OCR 失败 → WAIT_INPUT/RETRY_LATER — 重试或等待用户</li>
 *   <li>WAIT_INPUT → VALIDATE — 用户补充信息后重新校验</li>
 * </ul>
 */
public final class CourseMaterialGraphDefinition {

    public static final String ID = "course_material_indexing";

    private CourseMaterialGraphDefinition() {
    }

    public static AgentGraph<CourseMaterialGraphState> create(
            CourseMaterialInputValidator validator,
            CourseMaterialParsingService parsingService,
            CourseMaterialOcrService ocrService,
            CourseMaterialTextStore textStore,
            CourseMaterialRetryPolicy retryPolicy,
            CourseMaterialIndexingService indexingService) {

        var validate = CourseMaterialGraphNodes.validate(validator);
        var parse = CourseMaterialGraphNodes.parse(parsingService);
        var ocr = CourseMaterialGraphNodes.ocr(ocrService, retryPolicy);
        var saveText = CourseMaterialGraphNodes.saveText(textStore);
        var indexChunk = CourseMaterialGraphNodes.indexChunk(indexingService);
        var waitInput = CourseMaterialGraphNodes.waitInput();

        return AgentGraph.<CourseMaterialGraphState>builder(ID)
                .startAt(validate.id())
                .policy(new AgentExecutionPolicy(
                        50, 8_000, Duration.ofMinutes(10), 20))
                .node(validate)
                .node(parse)
                .node(ocr)
                .node(saveText)
                .node(indexChunk)
                .node(waitInput)

                // Validate routing
                .edgeOn(validate.id(), parse.id(), 100, CourseMaterialGraphNodes.VALID)
                .edgeOn(validate.id(), waitInput.id(), 100, CourseMaterialGraphNodes.NEED_FILE)
                .edgeOn(validate.id(), waitInput.id(), 90, CourseMaterialGraphNodes.NEED_COURSE)

                // Parse routing
                .edgeOn(parse.id(), saveText.id(), 100, CourseMaterialGraphNodes.TEXT_EXTRACTED)
                .edgeOn(parse.id(), ocr.id(), 100, CourseMaterialGraphNodes.TEXT_EMPTY)
                .edgeOn(parse.id(), waitInput.id(), 100, CourseMaterialGraphNodes.FILE_NOT_FOUND)

                // OCR routing
                .edgeOn(ocr.id(), saveText.id(), 100, CourseMaterialGraphNodes.OCR_DONE)
                .edgeOn(ocr.id(), waitInput.id(), 100, CourseMaterialGraphNodes.OCR_EMPTY)
                .edgeOn(ocr.id(), ocr.id(), 90, CourseMaterialGraphNodes.OCR_RETRY)

                // Save → Index
                .edgeOn(saveText.id(), indexChunk.id(), 100, CourseMaterialGraphNodes.CHUNK_INDEXED)

                // Index chunk loop
                .edgeOn(indexChunk.id(), indexChunk.id(), 90, CourseMaterialGraphNodes.CHUNK_INDEXED)

                // Wait input → Validate (cycle for user input)
                .edgeOn(waitInput.id(), validate.id(), 100, CourseMaterialGraphNodes.INPUT_RECEIVED)

                .build();
    }
}
