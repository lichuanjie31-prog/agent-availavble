package com.youkeda.assistant.feature.lark.approval;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;

/**
 * 通过 lark-cli 将用户姓名解析为飞书 user_id。
 * 仅在 lark.approval.lark-cli-path 配置时启用；否则所有调用返回 null。
 * search/v1/user 接口要求 user 身份调用，lark-cli 内部已处理授权。
 */
@Service
public class LarkUserResolverService {

    private static final Logger log = LoggerFactory.getLogger(LarkUserResolverService.class);
    private static final long CACHE_TTL_MILLIS = 5 * 60 * 1000L;
    private static final int PROCESS_TIMEOUT_SECONDS = 15;

    private final LarkApprovalProperties properties;
    private final ObjectMapper objectMapper;
    private final ConcurrentHashMap<String, CacheEntry> cache = new ConcurrentHashMap<>();

    public LarkUserResolverService(LarkApprovalProperties properties, ObjectMapper objectMapper) {
        this.properties = properties;
        this.objectMapper = objectMapper;
    }

    /**
     * 将姓名解析为飞书 user_id。
     * - 入参已形如 user_id（纯数字或 ou_/on_ 前缀）→ 原样返回，避免无谓调用
     * - 入参为中文姓名 → 调 lark-cli search-user 取第一个匹配的 user_id
     * - 解析失败或未配置 lark-cli → 返回 null（调用方 fallback 到默认 user_id）
     * 同名场景取第一个匹配项，由 LLM 与用户在前端消歧更自然，不在工具层交互。
     */
    public String resolveUserId(String nameOrId) {
        if (nameOrId == null || nameOrId.isBlank()) {
            return null;
        }
        String trimmed = nameOrId.trim();
        if (looksLikeUserId(trimmed)) {
            return trimmed;
        }
        if (properties.getLarkCliPath() == null || properties.getLarkCliPath().isBlank()) {
            log.info("lark-cli 未配置，跳过姓名解析: name={}", trimmed);
            return null;
        }
        String cached = lookupCache(trimmed);
        if (cached != null) {
            return cached;
        }
        String resolved = searchByLarkCli(trimmed);
        if (resolved != null) {
            cache.put(trimmed, new CacheEntry(resolved, System.currentTimeMillis()));
        }
        return resolved;
    }

    /**
     * 判断入参是否已形如 user_id（纯数字 / open_id / union_id 前缀）。
     * 直接返回原值，不调用 lark-cli，避免姓名解析误触发。
     */
    private static boolean looksLikeUserId(String value) {
        if (value.isEmpty()) return false;
        if (value.matches("\\d+")) return true;
        return value.startsWith("ou_") || value.startsWith("on_")
                || value.startsWith("u_");
    }

    private String lookupCache(String name) {
        CacheEntry entry = cache.get(name);
        if (entry == null) return null;
        if (System.currentTimeMillis() - entry.timestamp > CACHE_TTL_MILLIS) {
            cache.remove(name);
            return null;
        }
        return entry.userId;
    }

    private String searchByLarkCli(String name) {
        // lark-cli contact +search-user --query <name> --as user --format json
        // 返回 JSON 结构：{"code":0,"data":{"users":[{"open_id":"ou_xxx","user_id":"xxx",...}]}}
        ProcessBuilder pb = new ProcessBuilder(
                properties.getLarkCliPath(),
                "contact", "+search-user",
                "--query", name,
                "--as", "user",
                "--format", "json");
        pb.redirectErrorStream(true);
        Process process = null;
        try {
            process = pb.start();
            StringBuilder output = new StringBuilder();
            try (BufferedReader reader = new BufferedReader(
                    new InputStreamReader(process.getInputStream(), StandardCharsets.UTF_8))) {
                String line;
                while ((line = reader.readLine()) != null) {
                    output.append(line);
                }
            }
            if (!process.waitFor(PROCESS_TIMEOUT_SECONDS, TimeUnit.SECONDS)) {
                process.destroyForcibly();
                log.warn("lark-cli 超时: name={}", name);
                return null;
            }
            int exit = process.exitValue();
            if (exit != 0) {
                log.warn("lark-cli 失败 exit={} name={} output={}", exit, name, output);
                return null;
            }
            return parseUserId(output.toString(), name);
        } catch (Exception error) {
            log.warn("lark-cli 调用异常: name={}, error={}", name, error.getMessage());
            if (process != null) process.destroyForcibly();
            return null;
        }
    }

    private String parseUserId(String json, String name) {
        if (json == null || json.isBlank()) {
            log.warn("lark-cli 返回空输出: name={}", name);
            return null;
        }
        try {
            JsonNode root = objectMapper.readTree(json);
            JsonNode users = root.path("data").path("users");
            if (!users.isArray() || users.isEmpty()) {
                log.info("lark-cli 未命中用户: name={}", name);
                return null;
            }
            // 飞书 search/v1/user 响应同时包含 open_id 与 user_id 字段；
            // user_id 可能因应用权限不足为空字符串，此时回退到 open_id
            for (JsonNode user : users) {
                String userId = user.path("user_id").asText("");
                if (!userId.isBlank()) {
                    log.info("lark-cli 解析成功: name={} -> userId={}", name, userId);
                    return userId;
                }
            }
            JsonNode first = users.get(0);
            String openId = first.path("open_id").asText("");
            if (!openId.isBlank()) {
                log.info("lark-cli 命中但 user_id 为空，回退 open_id: name={} -> openId={}", name, openId);
                return openId;
            }
            log.warn("lark-cli 命中但 open_id/user_id 均为空: name={}", name);
            return null;
        } catch (Exception error) {
            log.warn("lark-cli 输出解析失败: name={}, error={}", name, error.getMessage());
            return null;
        }
    }

    private static final class CacheEntry {
        final String userId;
        final long timestamp;

        CacheEntry(String userId, long timestamp) {
            this.userId = userId;
            this.timestamp = timestamp;
        }
    }
}
