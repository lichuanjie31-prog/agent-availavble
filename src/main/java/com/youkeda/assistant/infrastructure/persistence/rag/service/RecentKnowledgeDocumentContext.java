package com.youkeda.assistant.infrastructure.persistence.rag.service;

import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/** Keeps the most recently uploaded document for a single chat session. */
@Component
public final class RecentKnowledgeDocumentContext {
    private final ConcurrentHashMap<String, Entry> entries = new ConcurrentHashMap<>();
    private final Duration ttl;

    public RecentKnowledgeDocumentContext(
            @Value("${agent.rag.recent-document-ttl-minutes:30}") long ttlMinutes) {
        ttl = Duration.ofMinutes(Math.max(1, ttlMinutes));
    }

    public void record(String conversationId, String accountId, String knowledgeBaseId,
                       String documentId, String fileName) {
        if (conversationId == null || conversationId.isBlank()) return;
        entries.put(conversationId, new Entry(accountId, knowledgeBaseId, documentId,
                fileName, Instant.now().plus(ttl)));
    }

    public Optional<Entry> find(String conversationId, String accountId) {
        Entry entry = entries.get(conversationId);
        if (entry == null || !entry.accountId().equals(accountId) || entry.expiresAt().isBefore(Instant.now())) {
            if (entry != null) entries.remove(conversationId, entry);
            return Optional.empty();
        }
        return Optional.of(entry);
    }

    public record Entry(String accountId, String knowledgeBaseId, String documentId,
                        String fileName, Instant expiresAt) { }
}
