package com.youkeda.assistant.infrastructure.persistence.memory.longterm;

import com.youkeda.assistant.platform.memory.conversation.model.LongTermMemory;
import com.youkeda.assistant.infrastructure.persistence.repository.LongTermMemoryRepository;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.*;
import java.util.regex.Pattern;

@Service
public class MemoryService {
    private static final Pattern KEY_PATTERN = Pattern.compile("[a-z][a-z0-9_]{1,63}");
    private static final Pattern SENSITIVE = Pattern.compile(
            ".*(password|passwd|pwd|secret|token|api_key|apikey|验证码|密码|密钥|令牌).*",
            Pattern.CASE_INSENSITIVE);
    private final LongTermMemoryRepository repository;

    public MemoryService(LongTermMemoryRepository repository) {
        this.repository = repository;
    }

    @Transactional
    public LongTermMemory save(String userId, String turnId, MemoryCategory category,
                               String key, String value) {
        String normalizedKey = normalizeKey(key);
        String normalizedValue = requireValue(value);
        if (SENSITIVE.matcher(normalizedKey).matches() || SENSITIVE.matcher(normalizedValue).matches()) {
            throw new IllegalArgumentException("禁止保存密码、验证码、密钥或令牌等敏感信息");
        }
        LocalDateTime now = LocalDateTime.now();
        LongTermMemory memory = repository
                .findFirstByUserIdAndCategoryAndMemoryKeyAndActiveTrueOrderByUpdatedAtDesc(
                        userId, category.name(), normalizedKey)
                .orElseGet(LongTermMemory::new);
        if (memory.getId() == null) {
            memory.setUserId(userId);
            memory.setCategory(category.name());
            memory.setMemoryKey(normalizedKey);
            memory.setActive(true);
            memory.setCreatedAt(now);
        }
        memory.setMemoryValue(normalizedValue);
        memory.setSourceTurnId(turnId);
        memory.setConfidence(1.0);
        memory.setUpdatedAt(now);
        memory.setExpiresAt(null);
        return repository.save(memory);
    }

    @Transactional
    public List<LongTermMemory> search(String userId, String query, MemoryCategory category, int limit) {
        if (query == null || query.isBlank()) throw new IllegalArgumentException("搜索内容不能为空");
        Set<String> terms = terms(query);
        List<LongTermMemory> result = repository.findActiveForUser(
                        userId, LocalDateTime.now(), PageRequest.of(0, 50)).stream()
                .filter(m -> category == null || category.name().equals(m.getCategory()))
                .map(m -> Map.entry(m, score(m, query, terms)))
                .filter(e -> e.getValue() > 0)
                .sorted(Map.Entry.<LongTermMemory, Integer>comparingByValue().reversed())
                .limit(Math.max(1, Math.min(limit, 10)))
                .map(Map.Entry::getKey).toList();
        LocalDateTime now = LocalDateTime.now();
        result.forEach(m -> m.setLastAccessedAt(now));
        repository.saveAll(result);
        return result;
    }

    public List<LongTermMemory> list(String userId, MemoryCategory category, int limit) {
        return repository.findActiveForUser(userId, LocalDateTime.now(),
                        PageRequest.of(0, Math.max(1, Math.min(limit, 50)))).stream()
                .filter(m -> category == null || category.name().equals(m.getCategory())).toList();
    }

    @Transactional
    public boolean delete(String userId, long id) {
        LongTermMemory memory = repository.findById(id).orElse(null);
        if (memory == null || !userId.equals(memory.getUserId()) || !Boolean.TRUE.equals(memory.getActive())) {
            return false;
        }
        memory.setActive(false);
        memory.setUpdatedAt(LocalDateTime.now());
        return true;
    }

    private String normalizeKey(String key) {
        if (key == null) throw new IllegalArgumentException("记忆键不能为空");
        String result = key.trim().toLowerCase(Locale.ROOT).replace('-', '_').replace(' ', '_');
        if (!KEY_PATTERN.matcher(result).matches()) {
            throw new IllegalArgumentException("记忆键必须是2到64位英文小写、数字或下划线，并以字母开头");
        }
        return result;
    }

    private String requireValue(String value) {
        if (value == null || value.isBlank()) throw new IllegalArgumentException("记忆内容不能为空");
        String result = value.trim();
        if (result.length() > 1000) throw new IllegalArgumentException("记忆内容不能超过1000个字符");
        return result;
    }

    private int score(LongTermMemory memory, String query, Set<String> terms) {
        String key = Objects.toString(memory.getMemoryKey(), "").toLowerCase(Locale.ROOT);
        String value = Objects.toString(memory.getMemoryValue(), "").toLowerCase(Locale.ROOT);
        String q = query.toLowerCase(Locale.ROOT);
        int score = value.contains(q) || key.contains(q) ? 10 : 0;
        for (String term : terms) {
            if (key.contains(term)) score += 4;
            if (value.contains(term)) score += 2;
            if ((key.contains("poet") && term.contains("诗"))
                    || (key.contains("name") && (term.contains("名字") || term.contains("称呼")))
                    || (key.contains("city") && (term.contains("城市") || term.contains("住")))
                    || (key.contains("language") && term.contains("语言"))) score += 3;
        }
        return score;
    }

    private Set<String> terms(String query) {
        Set<String> result = new LinkedHashSet<>();
        for (String part : query.toLowerCase(Locale.ROOT).split("[\\s，。！？、,.!?]+")) {
            if (!part.isBlank()) result.add(part);
        }
        return result;
    }
}
