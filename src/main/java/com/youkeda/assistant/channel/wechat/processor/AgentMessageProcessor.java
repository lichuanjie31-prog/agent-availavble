package com.youkeda.assistant.channel.wechat.processor;

import com.youkeda.assistant.platform.agent.workflow.contract.MultimodalPart;
import com.youkeda.assistant.platform.agent.workflow.contract.ProcessedInput;
import com.youkeda.assistant.channel.wechat.message.model.InboundMessage;
import com.youkeda.assistant.infrastructure.persistence.rag.service.KnowledgeBaseService;
import com.youkeda.assistant.infrastructure.persistence.rag.service.KnowledgeDocumentService;
import com.youkeda.assistant.infrastructure.persistence.rag.service.RecentKnowledgeDocumentContext;
import com.youkeda.assistant.infrastructure.qwen.service.QwenTtsService;
import com.youkeda.assistant.infrastructure.qwen.service.ImageUnderstandingService;
import com.youkeda.assistant.infrastructure.persistence.memory.AgentMemoryManager;
import com.youkeda.assistant.channel.wechat.client.WeChatClientRouter;
import com.youkeda.assistant.channel.wechat.inbound.WeChatRequestMapper;
import com.youkeda.assistant.platform.agent.model.AgentRequest;
import com.youkeda.assistant.platform.agent.model.AgentResult;
import com.youkeda.assistant.platform.agent.runtime.AgentGateway;
import com.youkeda.assistant.platform.knowledge.rag.DocumentParserPort;
import java.util.Base64;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/** 微信渠道预处理和中立 AgentGateway 调用入口。 */
@Component
public class AgentMessageProcessor {

    private static final Logger log = LoggerFactory.getLogger(AgentMessageProcessor.class);
    private static final int MAX_IMAGE_BYTES = 8 * 1024 * 1024;
    private static final int MAX_FILE_BYTES = 10 * 1024 * 1024;

    private final AgentGateway agentGateway;
    private final WeChatRequestMapper requestMapper;
    private final WeChatClientRouter clientRouter;
    private final QwenTtsService ttsService;
    private final KnowledgeBaseService knowledgeBaseService;
    private final KnowledgeDocumentService knowledgeDocumentService;
    private final RecentKnowledgeDocumentContext recentDocumentContext;
    private final VoiceReplyIntentResolver voiceReplyIntentResolver;
    private final ImageUnderstandingService imageUnderstandingService;
    private final AgentMemoryManager memoryManager;
    private final DocumentParserPort documentParser;
    private final boolean liepinMatchingEnabled;

    public AgentMessageProcessor(
            AgentGateway agentGateway,
            WeChatRequestMapper requestMapper,
            WeChatClientRouter clientRouter,
            QwenTtsService ttsService,
            KnowledgeBaseService knowledgeBaseService,
            KnowledgeDocumentService knowledgeDocumentService,
            RecentKnowledgeDocumentContext recentDocumentContext,
            VoiceReplyIntentResolver voiceReplyIntentResolver,
            ImageUnderstandingService imageUnderstandingService,
            AgentMemoryManager memoryManager,
            DocumentParserPort documentParser,
            @Value("${agent.recruitment.liepin.enabled:false}") boolean liepinMatchingEnabled) {
        this.agentGateway = agentGateway;
        this.requestMapper = requestMapper;
        this.clientRouter = clientRouter;
        this.ttsService = ttsService;
        this.knowledgeBaseService = knowledgeBaseService;
        this.knowledgeDocumentService = knowledgeDocumentService;
        this.recentDocumentContext = recentDocumentContext;
        this.voiceReplyIntentResolver = voiceReplyIntentResolver;
        this.imageUnderstandingService = imageUnderstandingService;
        this.memoryManager = memoryManager;
        this.documentParser = documentParser;
        this.liepinMatchingEnabled = liepinMatchingEnabled;
    }

    public AgentResult process(InboundMessage message) {
        if (message.getType() == 4) return uploadFile(message);
        try {
            ProcessedInput input = preprocess(message);
            AgentRequest request = requestMapper.map(message, input);
            if (message.getType() == 2 && isBlank(message.getText())) {
                AgentRequest.ImageContent image = (AgentRequest.ImageContent) request.content();
                String analysis = imageUnderstandingService.understand(image.reference());
                persistImageAnalysis(request, message, analysis);
                request = requestWithImageAnalysis(request, analysis);
            }
            AgentResult result = agentGateway.execute(request);
            return postprocess(message, input.text(), result);
        } catch (IllegalArgumentException error) {
            log.warn("Invalid WeChat input: requestMessageId={}", message.getMessageId(), error);
            return new AgentResult.ErrorResult(AgentResult.ErrorCode.INVALID_INPUT,
                    "消息内容无法处理，请检查后重试。", false);
        } catch (Exception error) {
            log.error("WeChat inbound processing failed: requestMessageId={}",
                    message.getMessageId(), error);
            return new AgentResult.ErrorResult(AgentResult.ErrorCode.INTERNAL_ERROR,
                    "请求处理失败，请稍后重试。", true);
        }
    }

    private static AgentRequest requestWithImageAnalysis(AgentRequest request, String analysis) {
        String text = "图片解析结果：\n" + analysis + "\n\n用户请求：\n" + request.text();
        var attributes = new java.util.LinkedHashMap<>(request.attributes());
        attributes.put("skipLegacyImageRouter", true);
        return new AgentRequest(request.requestId(), request.conversationId(), request.userId(),
                new AgentRequest.TextContent(text), attributes, request.context());
    }

    private void persistImageAnalysis(AgentRequest request, InboundMessage message, String analysis) {
        String key = request.userId() + ":" + request.conversationId();
        var started = memoryManager.startTurn(key, message.getMessageId(),
                dev.langchain4j.data.message.UserMessage.from("用户发送了一张图片。"));
        if (started.duplicate()) return;
        memoryManager.add(key, started.turnId(), dev.langchain4j.data.message.AiMessage.from(
                "图片解析结果：\n" + analysis));
        memoryManager.completeTurn(started.turnId());
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    private ProcessedInput preprocess(InboundMessage message) {
        return switch (message.getType()) {
            case 1 -> new ProcessedInput(message.getText(), List.of());
            case 2 -> image(message);
            case 3 -> voice(message);
            default -> throw new IllegalArgumentException(
                    "Unsupported message type: " + message.getType());
        };
    }

    private ProcessedInput image(InboundMessage message) {
        try {
            byte[] bytes = clientRouter.downloadMedia(
                    message.getAccountId(), message.getImageItem().getMedia());
            if (bytes.length > MAX_IMAGE_BYTES) {
                throw new IllegalArgumentException("Image exceeds 8 MB");
            }
            String reference = "data:" + imageMime(bytes) + ";base64,"
                    + Base64.getEncoder().encodeToString(bytes);
            String text = message.getText() == null || message.getText().isBlank()
                    ? "请描述这张图片" : message.getText();
            return new ProcessedInput(text, List.of(new MultimodalPart("image_url", reference)));
        } catch (Exception error) {
            throw new IllegalArgumentException("Image download failed", error);
        }
    }

    private ProcessedInput voice(InboundMessage message) {
        String text = message.getVoiceItem().getText();
        if (text == null || text.isBlank()) {
            try {
                byte[] bytes = clientRouter.downloadMedia(
                        message.getAccountId(), message.getVoiceItem().getMedia());
                text = ttsService.asr(bytes, "wav");
            } catch (Exception error) {
                throw new IllegalArgumentException("Voice recognition failed", error);
            }
        }
        if (text == null || text.isBlank()) {
            throw new IllegalArgumentException("Voice recognition returned empty text");
        }
        return new ProcessedInput(text, List.of());
    }

    private AgentResult uploadFile(InboundMessage message) {
        try {
            byte[] bytes = clientRouter.downloadMedia(
                    message.getAccountId(), message.getFileItem().getMedia());
            if (bytes.length > MAX_FILE_BYTES) {
                return new AgentResult.ErrorResult(AgentResult.ErrorCode.INVALID_INPUT,
                        "文件过大，最大支持 10 MB。", false);
            }
            if (liepinMatchingEnabled && isResumeFile(message.getFileItem().getFile_name())) {
                return matchResumeFile(message, bytes);
            }
            var base = knowledgeBaseService.resolveWechatUploadBase(message.getAccountId());
            var document = knowledgeDocumentService.upload(
                    base.getId(), message.getFileItem().getFile_name(), bytes);
            recentDocumentContext.record(message.getConversationKey(), message.getAccountId(),
                    document.knowledgeBaseId(), document.id(), document.fileName());
            return new AgentResult.TextResult("文件《" + document.fileName()
                    + "》已加入知识库，正在建立索引。");
        } catch (Exception error) {
            log.error("WeChat document upload failed: requestMessageId={}",
                    message.getMessageId(), error);
            return new AgentResult.ErrorResult(AgentResult.ErrorCode.INTERNAL_ERROR,
                    "文件处理失败，请稍后重试。", true);
        }
    }

    private AgentResult matchResumeFile(InboundMessage message, byte[] bytes) {
        String fileName = message.getFileItem().getFile_name();
        String resumeText = documentParser.extractText(fileName, bytes);
        if (resumeText == null || resumeText.trim().length() < 50) {
            return new AgentResult.ErrorResult(AgentResult.ErrorCode.INVALID_INPUT,
                    "简历中没有识别到足够文字，请发送可复制文字的 PDF 或直接粘贴简历。", false);
        }
        String limitedText = resumeText.length() <= 50_000
                ? resumeText : resumeText.substring(0, 50_000);
        String prompt = "用户上传了一份简历《" + fileName + "》。请分析简历并搜索猎聘中合适的岗位，"
                + "返回匹配理由、差距和岗位链接，由用户自行决定是否投递。\n\n简历内容：\n"
                + limitedText;
        AgentRequest request = requestMapper.map(
                message, new ProcessedInput(prompt, List.of()));
        return agentGateway.execute(request);
    }

    private static boolean isResumeFile(String fileName) {
        if (fileName == null) return false;
        String lower = fileName.toLowerCase(java.util.Locale.ROOT);
        return lower.endsWith(".pdf") || lower.endsWith(".txt");
    }


    private AgentResult postprocess(
            InboundMessage message, String userText, AgentResult result) {
        if (!(result instanceof AgentResult.TextResult textResult)) return result;
        String cleaned = voiceReplyIntentResolver.removeVoiceMarker(textResult.text());
        var mode = voiceReplyIntentResolver.resolve(message, userText, textResult.text());
        if (mode == VoiceReplyIntentResolver.ReplyMode.VOICE && !cleaned.isBlank()) {
            try {
                return new AgentResult.VoiceResult(
                        ttsService.synthesize(cleaned), "audio/wav", "tts_reply.wav");
            } catch (Exception error) {
                log.warn("TTS failed, using text result", error);
            }
        }
        return new AgentResult.TextResult(cleaned);
    }

    private static String imageMime(byte[] bytes) {
        if (bytes.length >= 4) {
            if (bytes[0] == (byte) 0x89 && bytes[1] == 0x50) return "image/png";
            if (bytes[0] == 0x47 && bytes[1] == 0x49) return "image/gif";
            if (bytes[0] == 0x52 && bytes[1] == 0x49) return "image/webp";
        }
        return "image/jpeg";
    }
}
