package com.youkeda.assistant.channel.web.attachment;

import com.youkeda.assistant.channel.web.WebPrincipal;
import com.youkeda.assistant.channel.web.WebResourceAccessException;
import com.youkeda.assistant.channel.web.WebResourceAccessService;
import com.youkeda.assistant.channel.web.conversation.WebConversation;
import com.youkeda.assistant.infrastructure.persistence.repository.WebAttachmentRepository;
import com.youkeda.assistant.infrastructure.persistence.repository.WebConversationRepository;
import com.youkeda.assistant.infrastructure.qwen.service.ImageUnderstandingService;
import com.youkeda.assistant.platform.agent.model.AgentRequest;
import com.youkeda.assistant.platform.knowledge.rag.DocumentParserPort;
import jakarta.annotation.PreDestroy;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.unit.DataSize;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.Base64;
import java.util.List;
import java.util.Locale;
import java.util.Arrays;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.Executor;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

@Service
public class WebAttachmentService {

    private static final Set<String> DEFAULT_ALLOWED_TYPES = Set.of(
            "application/pdf",
            "application/msword",
            "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
            "text/plain",
            "text/markdown",
            "image/png",
            "image/jpeg",
            "image/webp");
    private static final Set<String> ALLOWED_EXTENSIONS = Set.of(
            "pdf", "doc", "docx", "txt", "md", "markdown",
            "png", "jpg", "jpeg", "webp");

    private final WebAttachmentRepository attachments;
    private final WebConversationRepository conversations;
    private final WebResourceAccessService accessService;
    private final DocumentParserPort parser;
    private final ImageUnderstandingService imageUnderstanding;
    private final Path storageRoot;
    private final long maxBytes;
    private final Set<String> allowedTypes;
    private final Executor executor;
    private final ExecutorService ownedExecutor;

    @Autowired
    public WebAttachmentService(WebAttachmentRepository attachments,
                                WebConversationRepository conversations,
                                WebResourceAccessService accessService,
                                DocumentParserPort parser,
                                ImageUnderstandingService imageUnderstanding,
                                @Value("${web.attachment.storage-directory:.data/web-attachments}")
                                String storageDirectory,
                                @Value("${web.attachment.max-size:20971520}")
                                String maxSizeBytes,
                                @Value("${web.attachment.allowed-types:application/pdf,application/msword,application/vnd.openxmlformats-officedocument.wordprocessingml.document,text/plain,text/markdown,image/png,image/jpeg,image/webp}")
                                String allowedTypes) {
        this(attachments, conversations, accessService, parser, imageUnderstanding,
                Path.of(storageDirectory), parseMaxSize(maxSizeBytes), parseAllowedTypes(allowedTypes),
                Executors.newVirtualThreadPerTaskExecutor());
    }

    WebAttachmentService(WebAttachmentRepository attachments,
                         WebConversationRepository conversations,
                         WebResourceAccessService accessService,
                         DocumentParserPort parser,
                         ImageUnderstandingService imageUnderstanding,
                         Path storageRoot,
                         long maxBytes,
                         Executor executor) {
        this(attachments, conversations, accessService, parser, imageUnderstanding, storageRoot,
                maxBytes, DEFAULT_ALLOWED_TYPES, executor);
    }

    private WebAttachmentService(WebAttachmentRepository attachments,
                                 WebConversationRepository conversations,
                                 WebResourceAccessService accessService,
                                 DocumentParserPort parser,
                                 ImageUnderstandingService imageUnderstanding,
                                 Path storageRoot,
                                 long maxBytes,
                                 Set<String> allowedTypes,
                                 Executor executor) {
        this.attachments = attachments;
        this.conversations = conversations;
        this.accessService = accessService;
        this.parser = parser;
        this.imageUnderstanding = imageUnderstanding;
        this.storageRoot = storageRoot.toAbsolutePath().normalize();
        this.maxBytes = maxBytes;
        this.allowedTypes = Set.copyOf(allowedTypes);
        this.executor = executor;
        this.ownedExecutor = executor instanceof ExecutorService service ? service : null;
    }

    @Transactional
    public WebAttachmentResponse upload(String ownerId, long conversationId,
                                        MultipartFile file) {
        requireRegisteredUser();
        requireConversation(ownerId, conversationId);
        validate(file);
        String fileName = safeFileName(file.getOriginalFilename());
        String storageKey = UUID.randomUUID().toString();
        Path target = resolveStoragePath(storageKey);
        WebAttachment attachment = new WebAttachment();
        attachment.setConversationId(conversationId);
        attachment.setOwnerId(ownerId);
        attachment.setFileName(fileName);
        attachment.setStorageKey(storageKey);
        attachment.setContentType(normalizeContentType(file.getContentType()));
        attachment.setSize(file.getSize());
        attachment.setStatus(WebAttachment.Status.UPLOADING);
        attachment.setCreatedAt(Instant.now());
        WebAttachment saved = attachments.save(attachment);
        try {
            Files.createDirectories(storageRoot);
            file.transferTo(target);
        } catch (IOException error) {
            saved.setStatus(WebAttachment.Status.FAILED);
            saved.setErrorMessage("文件保存失败");
            attachments.save(saved);
            throw new IllegalStateException("文件保存失败", error);
        }
        saved.setStatus(WebAttachment.Status.PROCESSING);
        attachments.save(saved);
        WebAttachmentResponse processing = WebAttachmentResponse.from(saved);
        executor.execute(() -> parse(saved));
        return processing;
    }

    @Transactional(readOnly = true)
    public List<WebAttachmentResponse> list(String ownerId, long conversationId) {
        requireRegisteredUser();
        requireConversation(ownerId, conversationId);
        return attachments.findByConversationIdAndStatusNotOrderByCreatedAtAsc(
                        conversationId, WebAttachment.Status.DELETED).stream()
                .peek(value -> accessService.requireOwner(value.getOwnerId()))
                .map(WebAttachmentResponse::from)
                .toList();
    }

    @Transactional
    public void delete(String ownerId, long conversationId, long attachmentId) {
        requireRegisteredUser();
        requireConversation(ownerId, conversationId);
        WebAttachment attachment = attachments.findByIdAndConversationId(
                        attachmentId, conversationId)
                .orElseThrow(() -> new IllegalArgumentException("文件不存在"));
        accessService.requireOwner(attachment.getOwnerId());
        attachment.setStatus(WebAttachment.Status.DELETED);
        attachment.setExtractedText(null);
        attachments.save(attachment);
    }

    @Transactional(readOnly = true)
    public List<AgentRequest.DocumentContent> contextParts(
            String ownerId, long conversationId, List<String> attachmentIds) {
        if (attachmentIds == null || attachmentIds.isEmpty()) return List.of();
        requireRegisteredUser();
        requireConversation(ownerId, conversationId);
        return attachmentIds.stream().map(id -> requireReady(conversationId, id))
                .map(value -> new AgentRequest.DocumentContent(
                        value.getExtractedText(), "attachment:" + value.getId(),
                        value.getFileName(), value.getContentType()))
                .toList();
    }

    /**
     * 返回图片附件的 data URI 列表（一阶段多模态处理直接使用）。
     *
     * <p>只处理 READY 状态的图片附件；非图片附件会被跳过，未 READY 或归属不符的附件直接报错。</p>
     */
    @Transactional(readOnly = true)
    public List<String> imageDataUris(String ownerId, long conversationId,
                                      List<String> attachmentIds) {
        if (attachmentIds == null || attachmentIds.isEmpty()) return List.of();
        requireRegisteredUser();
        requireConversation(ownerId, conversationId);
        return attachmentIds.stream()
                .map(id -> requireReady(conversationId, id))
                .filter(value -> isImage(value.getContentType()))
                .map(this::readDataUri)
                .toList();
    }

    /** 判断一个附件是否为图片类型。 */
    public static boolean isImage(String contentType) {
        String normalized = normalizeContentType(contentType);
        return "image/png".equals(normalized)
                || "image/jpeg".equals(normalized)
                || "image/webp".equals(normalized);
    }

    /**
     * 返回指定附件 ID 中非图片（文档）部分的 ID 列表，用于注入文档上下文。
     * 图片由 {@link #imageDataUris} 走视觉模型通道，避免重复进入文本上下文。
     */
    @Transactional(readOnly = true)
    public List<String> nonImageAttachmentIds(String ownerId, long conversationId,
                                              List<String> attachmentIds) {
        if (attachmentIds == null || attachmentIds.isEmpty()) return List.of();
        requireRegisteredUser();
        requireConversation(ownerId, conversationId);
        return attachmentIds.stream()
                .map(id -> requireReady(conversationId, id))
                .filter(value -> !isImage(value.getContentType()))
                .map(value -> String.valueOf(value.getId()))
                .toList();
    }

    private WebAttachment requireReady(long conversationId, String id) {
        long attachmentId;
        try {
            attachmentId = Long.parseLong(id);
        } catch (NumberFormatException error) {
            throw new IllegalArgumentException("文件标识无效");
        }
        WebAttachment attachment = attachments.findByIdAndConversationId(
                        attachmentId, conversationId)
                .filter(value -> value.getStatus() == WebAttachment.Status.READY)
                .orElseThrow(() -> new IllegalArgumentException("文件不可用"));
        accessService.requireOwner(attachment.getOwnerId());
        return attachment;
    }

    private void parse(WebAttachment attachment) {
        try {
            byte[] bytes = Files.readAllBytes(resolveStoragePath(attachment.getStorageKey()));
            String text;
            if (isImage(attachment.getContentType())) {
                text = imageUnderstanding.understand(toDataUri(
                        attachment.getContentType(), bytes));
            } else {
                text = parser.extractText(attachment.getFileName(), bytes);
            }
            if (text == null || text.isBlank()) {
                throw new IllegalArgumentException("文件中没有可读取的内容");
            }
            attachment.setExtractedText(text);
            attachment.setStatus(WebAttachment.Status.READY);
            attachment.setErrorMessage(null);
        } catch (Exception error) {
            attachment.setStatus(WebAttachment.Status.FAILED);
            attachment.setErrorMessage("文件无法解析，请检查内容");
            attachment.setExtractedText(null);
        }
        attachments.save(attachment);
    }

    private String readDataUri(WebAttachment attachment) {
        try {
            byte[] bytes = Files.readAllBytes(resolveStoragePath(attachment.getStorageKey()));
            return toDataUri(attachment.getContentType(), bytes);
        } catch (IOException error) {
            throw new IllegalArgumentException("文件读取失败", error);
        }
    }

    private static String toDataUri(String contentType, byte[] bytes) {
        return "data:" + normalizeContentType(contentType) + ";base64,"
                + Base64.getEncoder().encodeToString(bytes);
    }

    private WebConversation requireConversation(String ownerId, long conversationId) {
        WebConversation conversation = conversations.findById(conversationId)
                .filter(value -> value.getStatus() != WebConversation.Status.DELETED)
                .orElseThrow(() -> new IllegalArgumentException("会话不存在"));
        accessService.requireOwner(conversation.getOwnerId());
        if (!conversation.getOwnerId().equals(ownerId)) {
            throw new IllegalArgumentException("会话归属参数无效");
        }
        return conversation;
    }

    private void requireRegisteredUser() {
        if (!WebPrincipal.USER.equals(WebPrincipal.current().type())) {
            throw new WebResourceAccessException(
                    WebResourceAccessService.WEB_AUTH_REQUIRED, "登录后可以使用文件功能");
        }
    }

    private void validate(MultipartFile file) {
        if (file == null || file.isEmpty()) throw new IllegalArgumentException("文件不能为空");
        if (file.getSize() > maxBytes) throw new IllegalArgumentException("文件超过大小限制");
        String fileName = safeFileName(file.getOriginalFilename());
        String extension = extension(fileName);
        String contentType = normalizeContentType(file.getContentType());
        if (!ALLOWED_EXTENSIONS.contains(extension) || !allowedTypes.contains(contentType)) {
            throw new IllegalArgumentException("暂不支持此文件格式");
        }
    }

    private Path resolveStoragePath(String storageKey) {
        Path resolved = storageRoot.resolve(storageKey).normalize();
        if (!resolved.startsWith(storageRoot)) throw new IllegalArgumentException("文件路径无效");
        return resolved;
    }

    private static String safeFileName(String original) {
        if (original == null || original.isBlank()) return "document.txt";
        String normalized = original.replace('\\', '/');
        return normalized.substring(normalized.lastIndexOf('/') + 1);
    }

    private static String extension(String fileName) {
        int dot = fileName.lastIndexOf('.');
        return dot < 0 ? "" : fileName.substring(dot + 1).toLowerCase(Locale.ROOT);
    }

    private static String normalizeContentType(String contentType) {
        return contentType == null ? "application/octet-stream"
                : contentType.toLowerCase(Locale.ROOT).split(";", 2)[0].trim();
    }

    private static Set<String> parseAllowedTypes(String value) {
        if (value == null || value.isBlank()) return DEFAULT_ALLOWED_TYPES;
        return Arrays.stream(value.split(","))
                .map(WebAttachmentService::normalizeContentType)
                .filter(type -> !type.isBlank())
                .collect(java.util.stream.Collectors.toUnmodifiableSet());
    }

    private static long parseMaxSize(String value) {
        if (value == null || value.isBlank()) return 20 * 1024 * 1024;
        try {
            return Long.parseLong(value);
        } catch (NumberFormatException ignored) {
            // 尝试解析 DataSize 格式（如 "20MB"）
            return DataSize.parse(value).toBytes();
        }
    }

    @PreDestroy
    void close() {
        if (ownedExecutor != null) ownedExecutor.close();
    }
}
