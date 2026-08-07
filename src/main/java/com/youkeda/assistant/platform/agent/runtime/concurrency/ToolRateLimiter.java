package com.youkeda.assistant.platform.agent.runtime.concurrency;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * ============================================================
 *  工具调用限流器 (ToolRateLimiter)
 * ============================================================
 *
 * 设计思路:
 * ┌─────────────────────────────────────────────────┐
 * │  LLM 可能在循环中反复调用同一工具，每次调用都     │
 * │  消耗 token（工具定义 + 工具结果都会送入 LLM）。  │
 * │  如果不加限制，一次对话可能烧掉大量 token。       │
 * │                                                  │
 * │  限流器使用【滑动时间窗口】:                      │
 * │  - 每 60 秒内，每个工具最多调用 N 次              │
 * │  - 超出限制后返回友好提示，LLM 会转向其他方式回答 │
 * │  - 计数器自动过期，无需手动重置                   │
 * └─────────────────────────────────────────────────┘
 *
 * 调用上限设定逻辑:
 * - 搜索工具(3次): 搜索一次可返回多条结果，3 次足够覆盖多种关键词
 * - 汇率工具(5次): 用户可能一次问多种货币，给足额度
 * - 卡路里工具(5次): 用户可能问多种食物，但内置 100+ 数据，单次可覆盖
 * - 公交换乘(3次): 用户通常只问 1-2 条路线
 *
 * @author youkeda
 */
@Component
public class ToolRateLimiter {

    private static final Logger log = LoggerFactory.getLogger(ToolRateLimiter.class);

    /** 时间窗口：60 秒 */
    private static final long WINDOW_MS = 60_000;

    /** 每个工具的调用上限（60秒窗口内） */
    private static final Map<String, Integer> LIMITS = Map.of(
            "exchangeRate", 5,
            "calorieEstimate", 5,
            "transitRoute", 3,
            "weather", 5,
            "imageSearch", 3,
            "webSearch", 2
    );

    /** 默认上限（未配置的工具） */
    private static final int DEFAULT_LIMIT = 5;

    /**
     * 存储每个工具的调用时间戳队列。
     * key = 工具名, value = 最近 N 次调用的时间戳(毫秒)
     */
    private final ConcurrentHashMap<String, Deque<Long>> callTimestamps = new ConcurrentHashMap<>();

    /**
     * 尝试获取一次调用许可。
     *
     * @param toolName 工具名称（建议用简洁的英文标识）
     * @return true=允许调用, false=已达上限
     */
    public boolean tryAcquire(String toolName) {
        int limit = LIMITS.getOrDefault(toolName, DEFAULT_LIMIT);

        Deque<Long> timestamps = callTimestamps.computeIfAbsent(toolName, k -> new ArrayDeque<>());

        synchronized (timestamps) {
            long now = System.currentTimeMillis();
            long cutoff = now - WINDOW_MS;

            // 清理过期的调用记录
            while (!timestamps.isEmpty() && timestamps.peekFirst() < cutoff) {
                timestamps.pollFirst();
            }

            if (timestamps.size() >= limit) {
                log.warn("工具 [{}] 已达调用上限 ({}/{})，拒绝调用", toolName, timestamps.size(), limit);
                return false;
            }

            timestamps.addLast(now);
            log.debug("工具 [{}] 调用许可: {}/{}", toolName, timestamps.size(), limit);
            return true;
        }
    }

    /**
     * 获取当前已使用的调用次数（用于返回给用户的提示信息）。
     */
    public int getUsedCount(String toolName) {
        Deque<Long> timestamps = callTimestamps.get(toolName);
        if (timestamps == null) return 0;
        synchronized (timestamps) {
            long cutoff = System.currentTimeMillis() - WINDOW_MS;
            while (!timestamps.isEmpty() && timestamps.peekFirst() < cutoff) {
                timestamps.pollFirst();
            }
            return timestamps.size();
        }
    }

    /**
     * 获取工具的上限值。
     */
    public int getLimit(String toolName) {
        return LIMITS.getOrDefault(toolName, DEFAULT_LIMIT);
    }

    /**
     * 生成达上限时的友好提示。
     */
    public String limitExceededMessage(String toolName) {
        int limit = getLimit(toolName);
        String message = "工具调用达到短时上限，请基于已有信息完成当前任务";
        return "{\"success\":false,\"status\":\"RATE_LIMIT\",\"terminal\":true,"
                + "\"tool\":\"" + toolName + "\",\"used\":" + getUsedCount(toolName)
                + ",\"limit\":" + limit + ",\"message\":\"" + message + "\"}";
    }
}
