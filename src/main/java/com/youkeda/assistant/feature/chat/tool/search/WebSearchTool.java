package com.youkeda.assistant.feature.chat.tool.search;

import com.youkeda.assistant.platform.agent.workflow.contract.ToolBean;
import com.youkeda.assistant.platform.agent.runtime.concurrency.ToolRateLimiter;
import dev.langchain4j.agent.tool.P;
import dev.langchain4j.agent.tool.Tool;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;

/**
 * 网页搜索工具 —— 基于 SerpAPI 的 Google 搜索。
 *
 * <p>免费额度 500 次，通过每日配额 + 每分钟限流保护消耗。</p>
 */
@Component
@ToolBean
public final class WebSearchTool {

    private static final Logger log = LoggerFactory.getLogger(WebSearchTool.class);

    /** 每日调用上限 */
    private static final int DAILY_LIMIT = 30;

    /** 默认返回结果数 */
    private static final int DEFAULT_MAX_RESULTS = 5;

    private final SerpApiClient serpApiClient;
    private final ToolRateLimiter rateLimiter;

    private final AtomicLong dailyUsed = new AtomicLong(0);
    private final AtomicLong totalRemaining;
    private volatile LocalDate lastResetDate;
    private final Path quotaFile;

    public WebSearchTool(SerpApiClient serpApiClient,
                         ToolRateLimiter rateLimiter,
                         @Value("${serpapi.quota-file:.data/web-search-quota.properties}") String quotaFilePath) {
        this.serpApiClient = serpApiClient;
        this.rateLimiter = rateLimiter;
        this.quotaFile = Path.of(quotaFilePath);

        // 加载持久化的配额
        long[] quota = loadQuota();
        this.totalRemaining = new AtomicLong(quota[0]);
        this.dailyUsed.set(quota[1]);
        this.lastResetDate = LocalDate.now();

        log.info("WebSearchTool 初始化完成，剩余总配额：{}，今日已用：{}", totalRemaining.get(), dailyUsed.get());
    }

    @Tool("搜索互联网获取实时信息。当用户询问最新资讯、实时数据、模型训练截止后发生的事件、"
            + "或需要联网查询的问题时使用此工具。返回搜索结果的标题、摘要、来源和链接。")
    public String searchWeb(
            @P("搜索关键词，例如 今日科技新闻、2024年高考时间") String query,
            @P(value = "时间范围：day=最近一天, week=最近一周, month=最近一月, year=最近一年；不传则不限时间", required = false) String timeRange,
            @P(value = "返回结果数量，1 到 10；不传默认 5", required = false) Integer maxResults) {

        // ① 限流检查（每分钟 2 次）
        if (!rateLimiter.tryAcquire("webSearch")) {
            return rateLimiter.limitExceededMessage("webSearch");
        }

        // ② 参数校验
        if (query == null || query.isBlank()) {
            return "错误：请提供搜索关键词";
        }
        if (query.length() > 200) {
            return "错误：搜索关键词不超过 200 个字符";
        }
        int limit = maxResults == null ? DEFAULT_MAX_RESULTS : Math.max(1, Math.min(maxResults, 10));

        // ③ 配额检查
        checkDailyReset();

        if (totalRemaining.get() <= 0) {
            return "搜索配额已用完，暂时无法搜索互联网";
        }
        if (dailyUsed.get() >= DAILY_LIMIT) {
            return "今日搜索次数已达上限（" + DAILY_LIMIT + " 次），请明天再试";
        }

        // ④ 执行搜索
        List<WebSearchResult> results = serpApiClient.search(query, timeRange, limit);

        if (results.isEmpty()) {
            return "未找到与\"" + query.trim() + "\"相关的搜索结果，请尝试换个关键词";
        }

        // ⑤ 更新配额
        dailyUsed.incrementAndGet();
        totalRemaining.decrementAndGet();
        saveQuota();

        log.info("搜索成功：query={}, 结果数={}, 今日已用={}, 总剩余={}",
                query, results.size(), dailyUsed.get(), totalRemaining.get());

        // ⑥ 格式化为纯文本返回
        return formatResults(results);
    }

    /**
     * 检查是否跨天，跨天则重置每日计数。
     */
    private void checkDailyReset() {
        LocalDate today = LocalDate.now();
        if (!today.equals(lastResetDate)) {
            dailyUsed.set(0);
            lastResetDate = today;
            log.info("每日配额已重置");
        }
    }

    /**
     * 格式化搜索结果为纯文本。
     */
    private String formatResults(List<WebSearchResult> results) {
        StringBuilder sb = new StringBuilder();
        sb.append("搜索结果（共").append(results.size()).append("条）：\n");

        for (int i = 0; i < results.size(); i++) {
            WebSearchResult r = results.get(i);
            sb.append("\n").append(i + 1).append(". ").append(r.title())
              .append("\n   ").append(r.snippet())
              .append("\n   来源：").append(r.source())
              .append("\n   链接：").append(r.url());
        }

        return sb.toString();
    }

    // ==================== 配额持久化 ====================

    private long[] loadQuota() {
        long total = 500;
        long daily = 0;

        if (!Files.exists(quotaFile)) {
            return new long[]{total, daily};
        }

        try {
            List<String> lines = Files.readAllLines(quotaFile);
            for (String line : lines) {
                line = line.trim();
                if (line.startsWith("total.remaining=")) {
                    total = Long.parseLong(line.substring("total.remaining=".length()));
                } else if (line.startsWith("daily.used=")) {
                    daily = Long.parseLong(line.substring("daily.used=".length()));
                } else if (line.startsWith("daily.date=")) {
                    String dateStr = line.substring("daily.date=".length());
                    LocalDate savedDate = LocalDate.parse(dateStr);
                    // 如果不是今天，重置每日计数
                    if (!savedDate.equals(LocalDate.now())) {
                        daily = 0;
                    }
                }
            }
        } catch (Exception e) {
            log.warn("读取搜索配额文件失败，使用默认值：{}", e.getMessage());
        }

        return new long[]{total, daily};
    }

    private void saveQuota() {
        try {
            Files.createDirectories(quotaFile.getParent());
            String content = "total.remaining=%d\ndaily.used=%d\ndaily.date=%s\n"
                    .formatted(totalRemaining.get(), dailyUsed.get(), LocalDate.now());
            Files.writeString(quotaFile, content);
        } catch (IOException e) {
            log.warn("保存搜索配额失败：{}", e.getMessage());
        }
    }
}
