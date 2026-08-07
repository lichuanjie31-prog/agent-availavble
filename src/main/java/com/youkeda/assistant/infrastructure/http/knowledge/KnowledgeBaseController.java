package com.youkeda.assistant.infrastructure.http.knowledge;

import com.youkeda.assistant.infrastructure.http.knowledge.dto.CreateKnowledgeBaseRequest;
import com.youkeda.assistant.infrastructure.http.knowledge.dto.KnowledgeBaseResponse;
import com.youkeda.assistant.platform.knowledge.rag.model.KnowledgeDocumentResponse;
import com.youkeda.assistant.infrastructure.http.knowledge.dto.KnowledgeSearchRequest;
import com.youkeda.assistant.platform.knowledge.rag.model.KnowledgeBase;
import com.youkeda.assistant.infrastructure.persistence.rag.service.KnowledgeBaseService;
import com.youkeda.assistant.infrastructure.persistence.rag.service.KnowledgeDocumentService;
import com.youkeda.assistant.infrastructure.persistence.rag.service.RagRetrievalService;
import com.youkeda.assistant.infrastructure.persistence.rag.vector.RetrievedChunk;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

/**
 * 知识库管理 REST API。
 *
 * <p>提供知识库、文档和测试检索接口，业务异常统一映射为明确的 HTTP 状态。</p>
 */
@RestController
@RequestMapping("/api/knowledge-bases")
public class KnowledgeBaseController {
    private final KnowledgeBaseService baseService;
    private final KnowledgeDocumentService documentService;
    private final RagRetrievalService retrievalService;

    public KnowledgeBaseController(KnowledgeBaseService baseService,
                                   KnowledgeDocumentService documentService,
                                   RagRetrievalService retrievalService) {
        this.baseService = baseService;
        this.documentService = documentService;
        this.retrievalService = retrievalService;
    }

    /** 查询知识库，可通过账号 ID 过滤。 */
    @GetMapping
    public List<KnowledgeBaseResponse> list(
            @RequestParam(required = false) String accountId) {
        return baseService.list(accountId);
    }

    /** 创建知识库并绑定微信账号。 */
    @PostMapping
    public ResponseEntity<KnowledgeBaseResponse> create(
            @RequestBody CreateKnowledgeBaseRequest request) {
        try {
            return ResponseEntity.status(HttpStatus.CREATED)
                    .body(baseService.create(request.accountId(), request.name()));
        } catch (IllegalArgumentException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, e.getMessage(), e);
        }
    }

    /** 删除知识库及其全部文档和向量。 */
    @DeleteMapping("/{knowledgeBaseId}")
    public ResponseEntity<Void> delete(@PathVariable String knowledgeBaseId) {
        try {
            baseService.delete(knowledgeBaseId);
            return ResponseEntity.noContent().build();
        } catch (IllegalArgumentException e) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, e.getMessage(), e);
        } catch (IllegalStateException e) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, e.getMessage(), e);
        }
    }

    /** 查询知识库中的文档及后台处理状态。 */
    @GetMapping("/{knowledgeBaseId}/documents")
    public List<KnowledgeDocumentResponse> documents(@PathVariable String knowledgeBaseId) {
        try {
            return documentService.list(knowledgeBaseId);
        } catch (IllegalArgumentException e) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, e.getMessage(), e);
        }
    }

    /** 保存上传文件并异步建立向量索引。 */
    @PostMapping(value = "/{knowledgeBaseId}/documents",
            consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<KnowledgeDocumentResponse> upload(
            @PathVariable String knowledgeBaseId,
            @RequestPart("file") MultipartFile file) {
        try {
            return ResponseEntity.status(HttpStatus.CREATED)
                    .body(documentService.upload(knowledgeBaseId, file));
        } catch (IllegalArgumentException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, e.getMessage(), e);
        } catch (IllegalStateException e) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, e.getMessage(), e);
        }
    }

    /** 删除指定知识库中的单个文档。 */
    @DeleteMapping("/{knowledgeBaseId}/documents/{documentId}")
    public ResponseEntity<Void> deleteDocument(@PathVariable String knowledgeBaseId,
                                               @PathVariable String documentId) {
        try {
            KnowledgeDocumentResponse document = documentService.list(knowledgeBaseId).stream()
                    .filter(item -> item.id().equals(documentId)).findFirst()
                    .orElseThrow(() -> new IllegalArgumentException("文档不属于该知识库"));
            documentService.delete(document.id());
            return ResponseEntity.noContent().build();
        } catch (IllegalArgumentException e) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, e.getMessage(), e);
        } catch (IllegalStateException e) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, e.getMessage(), e);
        }
    }

    /** 在指定知识库中执行测试检索。 */
    @PostMapping("/{knowledgeBaseId}/search")
    public List<RetrievedChunk> search(@PathVariable String knowledgeBaseId,
                                       @RequestBody KnowledgeSearchRequest request) {
        try {
            KnowledgeBase base = baseService.require(knowledgeBaseId);
            return retrievalService.search(base.getAccountId(), base.getId(),
                    request.query(), request.limit());
        } catch (IllegalArgumentException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, e.getMessage(), e);
        } catch (IllegalStateException e) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, e.getMessage(), e);
        }
    }
}
