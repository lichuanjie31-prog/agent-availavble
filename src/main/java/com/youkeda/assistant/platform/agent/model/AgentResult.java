package com.youkeda.assistant.platform.agent.model;

import java.util.Map;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/** 渠道无关的类型化 Agent 结果。 */
public sealed interface AgentResult permits AgentResult.TextResult,
        AgentResult.ImageResult, AgentResult.VoiceResult, AgentResult.FileResult,
        AgentResult.MissingInformationResult, AgentResult.PendingApprovalResult,
        AgentResult.ErrorResult, AgentResult.NoReplyResult, AgentResult.CompositeResult {

    record TextResult(String text) implements AgentResult {
        public TextResult { text = Objects.requireNonNullElse(text, ""); }
    }

    record ImageResult(byte[] bytes, String mediaType, String fileName) implements AgentResult {
        public ImageResult {
            bytes = bytes == null ? new byte[0] : bytes.clone();
            mediaType = Objects.requireNonNullElse(mediaType, "image/png");
            fileName = Objects.requireNonNullElse(fileName, "image.png");
        }
        @Override public byte[] bytes() { return bytes.clone(); }
    }

    record VoiceResult(byte[] bytes, String mediaType, String fileName) implements AgentResult {
        public VoiceResult {
            bytes = bytes == null ? new byte[0] : bytes.clone();
            mediaType = Objects.requireNonNullElse(mediaType, "audio/wav");
            fileName = Objects.requireNonNullElse(fileName, "reply.wav");
        }
        @Override public byte[] bytes() { return bytes.clone(); }
    }

    record FileResult(byte[] bytes, String mediaType, String fileName) implements AgentResult {
        public FileResult {
            bytes = bytes == null ? new byte[0] : bytes.clone();
            mediaType = Objects.requireNonNullElse(mediaType, "application/octet-stream");
            fileName = Objects.requireNonNullElse(fileName, "file.bin");
        }
        @Override public byte[] bytes() { return bytes.clone(); }
    }

    record CompositeResult(List<AgentResult> results) implements AgentResult {
        public CompositeResult {
            results = results == null ? List.of() : results.stream()
                    .filter(Objects::nonNull)
                    .filter(result -> !(result instanceof NoReplyResult))
                    .toList();
        }
    }

    record MissingInformationResult(String prompt, Set<String> missingFields,
                                    String checkpointId)
            implements AgentResult {
        public MissingInformationResult {
            prompt = Objects.requireNonNullElse(prompt, "请补充必要信息。");
            missingFields = missingFields == null ? Set.of() : Set.copyOf(missingFields);
            checkpointId = Objects.requireNonNullElse(checkpointId, "");
        }
        public MissingInformationResult(String prompt, Set<String> missingFields) {
            this(prompt, missingFields, "");
        }
    }

    record PendingApprovalResult(String prompt, String approvalId,
                                 Map<String, Object> details,
                                 String checkpointId) implements AgentResult {
        public PendingApprovalResult {
            prompt = Objects.requireNonNullElse(prompt, "请确认是否继续。");
            approvalId = Objects.requireNonNullElse(approvalId, "");
            details = details == null ? Map.of() : Map.copyOf(details);
            checkpointId = Objects.requireNonNullElse(checkpointId, "");
        }
        public PendingApprovalResult(String prompt, String approvalId,
                                     Map<String, Object> details) {
            this(prompt, approvalId, details, "");
        }
    }

    record ErrorResult(ErrorCode code, String safeMessage, boolean retryable)
            implements AgentResult {
        public ErrorResult {
            code = Objects.requireNonNull(code, "code must not be null");
            safeMessage = Objects.requireNonNullElse(safeMessage, "请求处理失败。");
        }
    }

    record NoReplyResult() implements AgentResult {}

    enum ErrorCode {
        INVALID_INPUT, UNSUPPORTED_CONTENT, TIMEOUT, TOOL_FAILURE,
        MODEL_FAILURE, APPROVAL_REQUIRED, INTERNAL_ERROR
    }

    static AgentResult text(String value) { return new TextResult(value); }
    static AgentResult error(ErrorCode code, String safeMessage, boolean retryable) {
        return new ErrorResult(code, safeMessage, retryable);
    }
}
