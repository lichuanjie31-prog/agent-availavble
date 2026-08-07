package com.youkeda.assistant.feature.learning.application.material.workflow;

import com.youkeda.assistant.feature.learning.domain.material.CourseMaterialIndexingResult;
import com.youkeda.assistant.feature.learning.application.material.CourseMaterialIndexingService;
import com.youkeda.assistant.feature.learning.domain.material.CourseMaterialIndexingState;
import com.youkeda.assistant.feature.learning.application.material.CourseMaterialInputValidator;
import com.youkeda.assistant.feature.learning.application.material.CourseMaterialOcrService;
import com.youkeda.assistant.feature.learning.domain.material.CourseMaterialOcrTemporarilyUnavailableException;
import com.youkeda.assistant.feature.learning.domain.material.CourseMaterialParseResult;
import com.youkeda.assistant.feature.learning.domain.material.CourseMaterialParseStatus;
import com.youkeda.assistant.feature.learning.application.material.CourseMaterialParsingService;
import com.youkeda.assistant.feature.learning.domain.material.CourseMaterialRetryPolicy;
import com.youkeda.assistant.feature.learning.application.material.CourseMaterialState;
import com.youkeda.assistant.feature.learning.domain.material.CourseMaterialStep;
import com.youkeda.assistant.feature.learning.application.material.CourseMaterialTextStore;
import com.youkeda.assistant.feature.learning.domain.material.workflow.CourseMaterialGraphState;
import com.youkeda.assistant.platform.agent.workflow.graph.AgentNode;
import com.youkeda.assistant.platform.agent.workflow.graph.NodeOutcome;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Objects;

/**
 * 课程资料状态图节点定义。
 */
public final class CourseMaterialGraphNodes {

    // --- Signal constants ---
    public static final String VALID = "valid";
    public static final String NEED_FILE = "need_file";
    public static final String NEED_COURSE = "need_course";
    public static final String TEXT_EXTRACTED = "text_extracted";
    public static final String TEXT_EMPTY = "text_empty";
    public static final String FILE_NOT_FOUND = "file_not_found";
    public static final String OCR_DONE = "ocr_done";
    public static final String OCR_EMPTY = "ocr_empty";
    public static final String OCR_RETRY = "ocr_retry";
    public static final String CHUNK_INDEXED = "chunk_indexed";
    public static final String ALL_INDEXED = "all_indexed";
    public static final String INPUT_RECEIVED = "input_received";

    // --- Node IDs ---
    public static final String VALIDATE = "cm_validate";
    public static final String PARSE = "cm_parse";
    public static final String OCR = "cm_ocr";
    public static final String SAVE_TEXT = "cm_save_text";
    public static final String INDEX_CHUNK = "cm_index_chunk";
    public static final String WAIT_INPUT = "cm_wait_input";

    private static final Logger log = LoggerFactory.getLogger(CourseMaterialGraphNodes.class);

    private CourseMaterialGraphNodes() {
    }

    public static AgentNode<CourseMaterialGraphState> validate(
            CourseMaterialInputValidator validator) {
        return node(VALIDATE, (context, state) -> {
            CourseMaterialState validated = validator.validate(state.fileId(), state.courseId());
            return switch (validated.currentStep()) {
                case COMPLETED -> NodeOutcome.complete(
                        state.withMessage("课程资料上传校验完成"), "校验完成", 0);
                case WAITING_FOR_FILE -> NodeOutcome.waitForInput(
                        state.withMessage("请先上传文件"), "请先上传文件");
                case WAITING_FOR_COURSE -> NodeOutcome.waitForInput(
                        state.withMessage("等待选择文件课程"), "等待选择文件课程");
                case PARSING_DOCUMENT -> NodeOutcome.continueWith(state, VALID);
                default -> NodeOutcome.fail(state, "课程资料处理状态异常");
            };
        });
    }

    public static AgentNode<CourseMaterialGraphState> parse(
            CourseMaterialParsingService parsingService) {
        return node(PARSE, (context, state) -> {
            CourseMaterialParseResult result = parsingService.parse(state.fileId());
            return switch (result.status()) {
                case TEXT_EXTRACTED -> NodeOutcome.continueWith(
                        state.withMessage("文本提取成功"), TEXT_EXTRACTED);
                case FILE_NOT_FOUND -> NodeOutcome.waitForInput(
                        state.withMessage("找不到课程资料文件，请重新上传"), FILE_NOT_FOUND);
                case TEXT_EMPTY -> NodeOutcome.continueWith(
                        state.withMessage("普通解析未提取到文字，等待执行 OCR"), TEXT_EMPTY);
            };
        });
    }

    public static AgentNode<CourseMaterialGraphState> ocr(
            CourseMaterialOcrService ocrService,
            CourseMaterialRetryPolicy retryPolicy) {
        return node(OCR, (context, state) -> {
            try {
                CourseMaterialParseResult result = ocrService.recognize(state.fileId());
                return switch (result.status()) {
                    case TEXT_EXTRACTED -> NodeOutcome.continueWith(
                            state.withMessage("OCR 文本提取成功"), OCR_DONE);
                    case FILE_NOT_FOUND -> NodeOutcome.waitForInput(
                            state.withMessage("OCR 时找不到原文件，请重新上传"), FILE_NOT_FOUND);
                    case TEXT_EMPTY -> NodeOutcome.waitForInput(
                            state.withMessage("OCR 仍未识别到文字，请上传更清晰的文件"), OCR_EMPTY);
                };
            } catch (CourseMaterialOcrTemporarilyUnavailableException e) {
                if (retryPolicy.canRetry(state.retryCount())) {
                    return NodeOutcome.retryLater(
                            state.withRetry(retryPolicy.nextRetryCount(state.retryCount()))
                                    .withMessage("OCR 服务暂时不可用，稍后重试"),
                            "OCR 服务暂时不可用");
                }
                return NodeOutcome.waitForInput(
                        state.withRetry(0).withMessage("OCR 多次重试仍然失败，请重新上传清晰文件"),
                        "OCR 多次失败");
            }
        });
    }

    public static AgentNode<CourseMaterialGraphState> saveText(
            CourseMaterialTextStore textStore) {
        return node(SAVE_TEXT, (context, state) -> {
            String textId = textStore.save(state.fileId(), state.courseId(), state.message());
            return NodeOutcome.continueWith(state.withTextId(textId), CHUNK_INDEXED);
        });
    }

    public static AgentNode<CourseMaterialGraphState> indexChunk(
            CourseMaterialIndexingService indexingService) {
        return node(INDEX_CHUNK, (context, state) -> {
            if (indexingService == null) {
                return NodeOutcome.fail(state, "课程资料索引服务未配置");
            }
            if (state.fileId().isBlank() || state.courseId().isBlank() || state.textId().isBlank()) {
                return NodeOutcome.fail(state, "课程资料索引状态不完整");
            }
            CourseMaterialIndexingResult result = indexingService.execute(
                    state.fileId(), state.courseId(), state.textId(), state.nextChunkIndex());
            if (result.completed()) {
                return NodeOutcome.complete(
                        state.withMessage(result.message()), result.message(),
                        estimateTokens(result.message()));
            }
            CourseMaterialIndexingState idxState = result.state();
            return NodeOutcome.continueWith(
                    state.withNextChunk(idxState.nextChunkIndex(), idxState.totalChunks()),
                    CHUNK_INDEXED);
        });
    }

    public static AgentNode<CourseMaterialGraphState> waitInput() {
        return node(WAIT_INPUT, (context, state) ->
                NodeOutcome.waitForInput(state, state.message()));
    }

    private static AgentNode<CourseMaterialGraphState> node(
            String id, NodeBehavior behavior) {
        return new AgentNode<>() {
            @Override
            public String id() {
                return id;
            }

            @Override
            public NodeOutcome<CourseMaterialGraphState> execute(
                    NodeContext context, CourseMaterialGraphState state) {
                return behavior.execute(context, state);
            }
        };
    }

    private static long estimateTokens(String text) {
        return text == null ? 0 : text.length() / 3;
    }

    @FunctionalInterface
    private interface NodeBehavior {
        NodeOutcome<CourseMaterialGraphState> execute(
                AgentNode.NodeContext context, CourseMaterialGraphState state);
    }
}
