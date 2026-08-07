package com.youkeda.assistant.infrastructure.persistence.rag.service;

import com.youkeda.assistant.infrastructure.http.knowledge.dto.KnowledgeBaseResponse;
import com.youkeda.assistant.platform.knowledge.rag.model.KnowledgeBase;
import com.youkeda.assistant.infrastructure.persistence.rag.repository.KnowledgeBaseRepository;
import com.youkeda.assistant.infrastructure.persistence.rag.repository.KnowledgeDocumentRepository;
import com.youkeda.assistant.infrastructure.persistence.repository.WeChatAccountRepository;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** 管理知识库元数据以及知识库与微信账号的绑定关系。 */
@Service
public class KnowledgeBaseService {
    private final KnowledgeBaseRepository repository;
    private final KnowledgeDocumentRepository documentRepository;
    private final WeChatAccountRepository accountRepository;
    private final KnowledgeDocumentService documentService;

    public KnowledgeBaseService(KnowledgeBaseRepository repository,
                                KnowledgeDocumentRepository documentRepository,
                                WeChatAccountRepository accountRepository,
                                KnowledgeDocumentService documentService) {
        this.repository = repository;
        this.documentRepository = documentRepository;
        this.accountRepository = accountRepository;
        this.documentService = documentService;
    }

    /** 创建一个绑定到指定微信账号的知识库。 */
    public KnowledgeBaseResponse create(String accountId, String name) {
        if (accountId == null || accountId.isBlank()) throw new IllegalArgumentException("请选择微信账号");
        if (!accountRepository.existsById(accountId)) throw new IllegalArgumentException("微信账号不存在");
        String normalizedName = name == null ? "" : name.trim();
        if (normalizedName.isBlank()) throw new IllegalArgumentException("知识库名称不能为空");
        if (normalizedName.length() > 128) normalizedName = normalizedName.substring(0, 128);
        KnowledgeBase base = new KnowledgeBase();
        Instant now = Instant.now();
        base.setId(UUID.randomUUID().toString());
        base.setAccountId(accountId);
        base.setName(normalizedName);
        base.setCreatedAt(now);
        base.setUpdatedAt(now);
        return view(repository.save(base));
    }

    /** 查询全部知识库，传入账号 ID 时只查询该账号的数据。 */
    public List<KnowledgeBaseResponse> list(String accountId) {
        List<KnowledgeBase> values = accountId == null || accountId.isBlank()
                ? repository.findAll() : repository.findByAccountIdOrderByCreatedAtAsc(accountId);
        return values.stream().map(this::view).toList();
    }

    /** 查询知识库，找不到时抛出明确的业务异常。 */
    public KnowledgeBase require(String id) {
        return repository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("知识库不存在: " + id));
    }

    /**
     * 确定微信文件自动入库的目标知识库。
     *
     * <p>优先使用账号最早创建的知识库。账号尚无知识库时自动创建默认知识库。
     * 同步锁用于避免多个文件同时到达时重复创建默认知识库。</p>
     */
    public synchronized KnowledgeBase resolveWechatUploadBase(String accountId) {
        List<KnowledgeBase> bases = repository.findByAccountIdOrderByCreatedAtAsc(accountId);
        if (!bases.isEmpty()) return bases.getFirst();
        KnowledgeBaseResponse created = create(accountId, "微信文件知识库");
        return require(created.id());
    }

    /** 删除知识库，同时清理文件元数据、本地文件和向量。 */
    public void delete(String id) {
        KnowledgeBase base = require(id);
        documentService.deleteAll(id);
        repository.delete(base);
    }

    private KnowledgeBaseResponse view(KnowledgeBase base) {
        return new KnowledgeBaseResponse(base.getId(), base.getAccountId(), base.getName(),
                documentRepository.findByKnowledgeBaseIdOrderByCreatedAtDesc(base.getId()).size(),
                base.getCreatedAt(), base.getUpdatedAt());
    }
}
