package com.youkeda.assistant.infrastructure.persistence.rag.service;

import com.youkeda.assistant.infrastructure.persistence.rag.config.RagProperties;
import com.youkeda.assistant.platform.knowledge.rag.document.DocumentChunker;
import com.youkeda.assistant.platform.knowledge.rag.model.KnowledgeDocumentResponse;
import com.youkeda.assistant.platform.model.EmbeddingModelPort;
import com.youkeda.assistant.platform.knowledge.rag.model.KnowledgeBase;
import com.youkeda.assistant.platform.knowledge.rag.model.KnowledgeDocument;
import com.youkeda.assistant.platform.knowledge.rag.model.KnowledgeDocumentStatus;
import com.youkeda.assistant.infrastructure.persistence.rag.repository.KnowledgeBaseRepository;
import com.youkeda.assistant.infrastructure.persistence.rag.repository.KnowledgeDocumentRepository;
import com.youkeda.assistant.infrastructure.persistence.rag.vector.VectorChunk;
import com.youkeda.assistant.infrastructure.persistence.rag.vector.VectorStore;
import com.youkeda.assistant.platform.knowledge.rag.DocumentParserPort;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.Executor;

/**
 * 负责文档保存、后台解析、向量化、状态恢复和删除清理。
 *
 * <p>上传请求只完成本地持久化并提交后台任务，耗时的解析和索引过程不会阻塞
 * 网页请求或微信消息回复。</p>
 */
@Service
public class KnowledgeDocumentService {
    private static final Logger log = LoggerFactory.getLogger(KnowledgeDocumentService.class);
    private static final Set<String> ALLOWED_EXTENSIONS = Set.of(
            "pdf", "docx", "xlsx", "pptx", "txt", "md", "csv",
            "mp3", "wav", "m4a", "aac", "png", "jpg", "jpeg");

    private final RagProperties properties;
    private final KnowledgeBaseRepository baseRepository;
    private final KnowledgeDocumentRepository documentRepository;
    private final DocumentParserPort fileParseService;
    private final DocumentChunker chunker;
    private final EmbeddingModelPort embeddingClient;
    private final VectorStore vectorStore;
    private final Executor indexingExecutor;

    public KnowledgeDocumentService(RagProperties properties,
                                    KnowledgeBaseRepository baseRepository,
                                    KnowledgeDocumentRepository documentRepository,
                                    DocumentParserPort fileParseService,
                                    DocumentChunker chunker,
                                    EmbeddingModelPort embeddingClient,
                                    VectorStore vectorStore,
                                    @Qualifier("ragIndexingExecutor") Executor indexingExecutor) {
        this.properties = properties;
        this.baseRepository = baseRepository;
        this.documentRepository = documentRepository;
        this.fileParseService = fileParseService;
        this.chunker = chunker;
        this.embeddingClient = embeddingClient;
        this.vectorStore = vectorStore;
        this.indexingExecutor = indexingExecutor;
    }

    /** 接收网页上传的 Multipart 文件并交给统一的字节数组入口。 */
    public KnowledgeDocumentResponse upload(String knowledgeBaseId, MultipartFile file) {
        properties.requireEnabled();
        validate(file);
        try {
            return upload(knowledgeBaseId, file.getOriginalFilename(), file.getBytes());
        } catch (Exception e) {
            if (e instanceof IllegalArgumentException illegalArgumentException) {
                throw illegalArgumentException;
            }
            if (e instanceof IllegalStateException illegalStateException) {
                throw illegalStateException;
            }
            throw new IllegalStateException("文档读取失败: " + e.getMessage(), e);
        }
    }

    /**
     * 保存课程资料，由可恢复工作流继续解析和索引。
     */
    public KnowledgeDocumentResponse storeCourseMaterial(
            String knowledgeBaseId,
            String courseId,
            MultipartFile file) {
        properties.requireEnabled();
        validate(file);
        try {
            KnowledgeDocument document = storeDocument(
                    knowledgeBaseId,
                    courseId,
                    file.getOriginalFilename(),
                    file.getBytes());
            return view(document);
        } catch (IllegalArgumentException | IllegalStateException error) {
            throw error;
        } catch (Exception error) {
            throw new IllegalStateException(
                    "课程资料读取失败: " + error.getMessage(), error);
        }
    }

    /** Infrastructure entry used by channel-neutral learning adapters. */
    public KnowledgeDocumentResponse storeCourseMaterial(
            String knowledgeBaseId,
            String courseId,
            String fileName,
            byte[] fileBytes) {
        properties.requireEnabled();
        try {
            return view(storeDocument(knowledgeBaseId, courseId, fileName, fileBytes));
        } catch (IllegalArgumentException | IllegalStateException error) {
            throw error;
        } catch (Exception error) {
            throw new IllegalStateException(
                    "Course material storage failed: " + error.getMessage(), error);
        }
    }

    /**
     * 保存来自网页或微信的文件，并把索引任务提交到有界线程池。
     *
     * @return 状态为 {@link KnowledgeDocumentStatus#PROCESSING} 的文档信息
     */
    public KnowledgeDocumentResponse upload(String knowledgeBaseId,
                                            String fileName,
                                            byte[] fileBytes) {
        properties.requireEnabled();
        validate(fileName, fileBytes);
        try {
            KnowledgeDocument document = storeDocument(
                    knowledgeBaseId, null, fileName, fileBytes);
            indexingExecutor.execute(() -> buildIndex(document.getId()));
            return view(document);
        } catch (Exception error) {
            throw new IllegalStateException(
                    "文档保存失败: " + error.getMessage(), error);
        }
    }

    private KnowledgeDocument storeDocument(
            String knowledgeBaseId,
            String courseId,
            String fileName,
            byte[] fileBytes) throws Exception {
        validate(fileName, fileBytes);
        KnowledgeBase base = requireBase(knowledgeBaseId);
        String documentId = UUID.randomUUID().toString();
        String originalName = safeOriginalName(fileName);
        Path storedPath = resolveStorage(base, documentId, originalName);
        KnowledgeDocument document = new KnowledgeDocument();
        Instant now = Instant.now();
        document.setId(documentId);
        document.setKnowledgeBaseId(knowledgeBaseId);
        document.setCourseId(courseId);
        document.setOriginalFileName(originalName);
        document.setStoredPath(storedPath.toString());
        document.setSizeBytes(fileBytes.length);
        document.setStatus(KnowledgeDocumentStatus.PROCESSING);
        document.setProcessingStep(
                courseId == null ? null : "PARSING_DOCUMENT");
        document.setCreatedAt(now);
        document.setUpdatedAt(now);

        try {
            Files.createDirectories(storedPath.getParent());
            Files.write(storedPath, fileBytes);
            return documentRepository.save(document);
        } catch (Exception error) {
            document.setStatus(KnowledgeDocumentStatus.FAILED);
            document.setErrorMessage(limitError(error.getMessage()));
            document.setUpdatedAt(Instant.now());
            documentRepository.save(document);
            throw error;
        }
    }

    /** 执行文件解析、文本切分、批量向量化和 Qdrant 写入。 */
    private void buildIndex(String documentId) {
        KnowledgeDocument document = documentRepository.findById(documentId).orElse(null);
        if (document == null) return;
        try {
            KnowledgeBase base = requireBase(document.getKnowledgeBaseId());
            vectorStore.deleteDocument(documentId);
            byte[] bytes = Files.readAllBytes(Path.of(document.getStoredPath()));
            document.setProcessingStep(isAudio(document.getOriginalFileName())
                    ? "TRANSCRIBING_AUDIO" : "PARSING_DOCUMENT");
            document.setUpdatedAt(Instant.now());
            documentRepository.save(document);
            String text = fileParseService.extractText(document.getOriginalFileName(), bytes);
            document.setExtractedText(text);
            document.setProcessingStep("EMBEDDING");
            document.setUpdatedAt(Instant.now());
            documentRepository.save(document);
            List<String> chunks = chunker.chunk(text);
            if (chunks.isEmpty()) throw new IllegalArgumentException("文档没有提取到有效文本");
            List<List<Double>> vectors = embeddingClient.embedDocuments(chunks);
            List<VectorChunk> vectorChunks = new ArrayList<>(chunks.size());
            for (int index = 0; index < chunks.size(); index++) {
                vectorChunks.add(new VectorChunk(UUID.randomUUID().toString(),
                        base.getAccountId(), base.getId(), documentId,
                        document.getOriginalFileName(), index, chunks.get(index), vectors.get(index)));
            }
            vectorStore.upsert(vectorChunks);
            document.setChunkCount(chunks.size());
            document.setStatus(KnowledgeDocumentStatus.READY);
            document.setProcessingStep(null);
            document.setErrorMessage(null);
            document.setUpdatedAt(Instant.now());
            documentRepository.save(document);
            log.info("Document indexing completed: documentId={}, fileName={}, chunks={}",
                    documentId, document.getOriginalFileName(), chunks.size());
        } catch (Exception e) {
            try { vectorStore.deleteDocument(documentId); } catch (Exception ignored) { }
            document.setStatus(KnowledgeDocumentStatus.FAILED);
            document.setProcessingStep(null);
            document.setErrorMessage(limitError(e.getMessage()));
            document.setUpdatedAt(Instant.now());
            documentRepository.save(document);
            log.error("Document indexing failed: documentId={}, fileName={}",
                    documentId, document.getOriginalFileName(), e);
        }
    }

    private static boolean isAudio(String fileName) {
        if (fileName == null) return false;
        String lowerCaseName = fileName.toLowerCase(Locale.ROOT);
        return lowerCaseName.endsWith(".mp3") || lowerCaseName.endsWith(".wav")
                || lowerCaseName.endsWith(".m4a") || lowerCaseName.endsWith(".aac");
    }

    /** 应用启动后重新提交上次关闭时尚未完成的索引任务。 */
    @EventListener(ApplicationReadyEvent.class)
    public void resumePendingIndexes() {
        if (!properties.isEnabled()) return;
        documentRepository.findByStatus(KnowledgeDocumentStatus.PROCESSING)
                .stream()
                .filter(document -> document.getCourseId() == null)
                .forEach(document -> indexingExecutor.execute(() -> buildIndex(document.getId())));
    }

    /** 查询知识库中的全部文档及其当前处理状态。 */
    public List<KnowledgeDocumentResponse> list(String knowledgeBaseId) {
        requireBase(knowledgeBaseId);
        return documentRepository.findByKnowledgeBaseIdOrderByCreatedAtDesc(knowledgeBaseId)
                .stream().map(this::view).toList();
    }

    /** 删除单个文档的向量、本地原文件和数据库记录。 */
    public void delete(String documentId) {
        KnowledgeDocument document = documentRepository.findById(documentId)
                .orElseThrow(() -> new IllegalArgumentException("文档不存在: " + documentId));
        if (properties.isEnabled()) vectorStore.deleteDocument(documentId);
        deleteStoredFile(document);
        documentRepository.delete(document);
    }

    /** 删除知识库下的全部文档资源，供删除知识库时调用。 */
    public void deleteAll(String knowledgeBaseId) {
        List<KnowledgeDocument> documents =
                documentRepository.findByKnowledgeBaseIdOrderByCreatedAtDesc(knowledgeBaseId);
        if (properties.isEnabled()) vectorStore.deleteKnowledgeBase(knowledgeBaseId);
        documents.forEach(this::deleteStoredFile);
        documentRepository.deleteAll(documents);
    }

    private KnowledgeBase requireBase(String id) {
        return baseRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("知识库不存在: " + id));
    }

    private void validate(MultipartFile file) {
        if (file == null || file.isEmpty()) throw new IllegalArgumentException("请选择文档");
        if (file.getSize() > properties.getMaxFileSize()) {
            throw new IllegalArgumentException("文件超过最大限制 "
                    + properties.getMaxFileSize() / 1024 / 1024 + " MB");
        }
        validateFileName(file.getOriginalFilename());
    }

    private void validate(String fileName, byte[] fileBytes) {
        if (fileBytes == null || fileBytes.length == 0) {
            throw new IllegalArgumentException("文件内容为空");
        }
        if (fileBytes.length > properties.getMaxFileSize()) {
            throw new IllegalArgumentException("文件超过最大限制 "
                    + properties.getMaxFileSize() / 1024 / 1024 + " MB");
        }
        validateFileName(fileName);
    }

    private void validateFileName(String fileName) {
        String name = safeOriginalName(fileName);
        int dot = name.lastIndexOf('.');
        String extension = dot < 0 ? "" : name.substring(dot + 1).toLowerCase(Locale.ROOT);
        if (!ALLOWED_EXTENSIONS.contains(extension)) {
            throw new IllegalArgumentException("暂不支持该文件类型: " + extension);
        }
    }

    /** 生成受存储根目录约束的文件路径，防止路径穿越。 */
    private Path resolveStorage(KnowledgeBase base, String documentId, String fileName) {
        Path root = Path.of(properties.getStorageDir()).toAbsolutePath().normalize();
        Path path = root.resolve(base.getAccountId()).resolve(base.getId())
                .resolve(documentId + "_" + fileName).normalize();
        if (!path.startsWith(root)) throw new IllegalArgumentException("文件路径不安全");
        return path;
    }

    private String safeOriginalName(String value) {
        String name = value == null ? "document" : value.replace('\\', '/');
        int separator = name.lastIndexOf('/');
        if (separator >= 0) name = name.substring(separator + 1);
        name = name.replaceAll("[\\\\/:*?\"<>|\\p{Cntrl}]", "_").trim();
        if (name.isBlank()) name = "document";
        return name.length() <= 200 ? name : name.substring(name.length() - 200);
    }

    private void deleteStoredFile(KnowledgeDocument document) {
        try { Files.deleteIfExists(Path.of(document.getStoredPath())); }
        catch (Exception e) { throw new IllegalStateException("本地文档删除失败: " + e.getMessage(), e); }
    }

    private String limitError(String value) {
        if (value == null) return "未知错误";
        return value.length() <= 2000 ? value : value.substring(0, 2000);
    }

    private KnowledgeDocumentResponse view(KnowledgeDocument value) {
        return new KnowledgeDocumentResponse(value.getId(), value.getKnowledgeBaseId(),
                value.getOriginalFileName(), value.getSizeBytes(), value.getChunkCount(),
                value.getStatus(), value.getErrorMessage(), value.getCreatedAt(), value.getUpdatedAt());
    }
}
