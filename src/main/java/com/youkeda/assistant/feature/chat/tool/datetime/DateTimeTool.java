package com.youkeda.assistant.feature.chat.tool.datetime;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.youkeda.assistant.platform.agent.workflow.contract.ToolBean;
import dev.langchain4j.agent.tool.P;
import dev.langchain4j.agent.tool.Tool;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.TextStyle;
import java.util.Locale;

/**
 * 日期时间工具。
 * <p>
 * 提供当前时间查询、自然语言时间解析、时间间隔计算等能力。
 * 模型不应自己猜测时间，应通过此工具获取准确时间信息。
 */
@Component
@ToolBean
public final class DateTimeTool {

    private static final Logger log = LoggerFactory.getLogger(DateTimeTool.class);

    private static final DateTimeFormatter FORMATTER = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private static final String DEFAULT_ZONE = "Asia/Shanghai";

    private final ObjectMapper objectMapper;

    public DateTimeTool(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    // ── 方法 1：获取当前时间 ────────────────────────────────

    @Tool("获取当前日期和时间。"
        + "返回当前的日期、时间、星期几和时间戳。"
        + "当用户询问'现在几点'、'今天几号'、'今天星期几'时调用此工具。"
        + "也可作为其他时间计算的基准。")
    public String getCurrentDateTime(
            @P(value = "时区，例如 Asia/Shanghai、America/New_York。不传默认北京时间",
               required = false) String zoneId) {

        String zone = (zoneId != null && !zoneId.isBlank()) ? zoneId : DEFAULT_ZONE;

        try {
            ZoneId zid = ZoneId.of(zone);
            ZonedDateTime now = ZonedDateTime.now(zid);

            ObjectNode result = objectMapper.createObjectNode();
            result.put("dateTime", now.format(FORMATTER));
            result.put("date", now.toLocalDate().toString());
            result.put("time", now.toLocalTime().format(DateTimeFormatter.ofPattern("HH:mm:ss")));
            result.put("dayOfWeek", now.getDayOfWeek().getDisplayName(TextStyle.FULL, Locale.CHINESE));
            result.put("dayOfWeekValue", now.getDayOfWeek().getValue());
            result.put("timestamp", now.toEpochSecond());
            result.put("zoneId", zone);

            log.info("获取当前时间，zone={}", zone);
            return result.toString();

        } catch (Exception e) {
            log.error("获取当前时间失败，zone={}", zone, e);
            return "错误：时区 \"" + zone + "\" 无效，请使用标准时区名称，例如 Asia/Shanghai";
        }
    }

    // ── 方法 2：解析自然语言时间 ─────────────────────────────

    @Tool("将自然语言时间表达解析为具体的日期时间。"
        + "支持的表达：明天、后天、昨天、下周三、上周五、8月1日、明天下午三点、晚上八点半 等。"
        + "当用户说'明天'、'下周三上午'、'8月1号'等相对或模糊时间时，"
        + "应调用此工具获取精确的日期时间，而不是自行猜测。")
    public String parseNaturalDateTime(
            @P("自然语言时间表达，例如：明天、后天、下周三、8月1日、明天下午三点、晚上八点半") String expression,
            @P(value = "基准时间，格式 yyyy-MM-dd HH:mm:ss。不传默认当前时间",
               required = false) String baseTime,
            @P(value = "时区，例如 Asia/Shanghai。不传默认北京时间",
               required = false) String zoneId) {

        // 参数校验
        if (expression == null || expression.isBlank()) {
            return "错误：时间表达不能为空";
        }

        if (expression.length() > 100) {
            return "错误：时间表达过长，请简化描述";
        }

        String zone = (zoneId != null && !zoneId.isBlank()) ? zoneId : DEFAULT_ZONE;

        try {
            ZoneId zid = ZoneId.of(zone);

            // 解析基准时间
            LocalDateTime base;
            if (baseTime != null && !baseTime.isBlank()) {
                try {
                    base = LocalDateTime.parse(baseTime, FORMATTER);
                } catch (Exception e) {
                    return "错误：基准时间格式错误，请使用 yyyy-MM-dd HH:mm:ss 格式";
                }
            } else {
                base = LocalDateTime.now(zid);
            }

            // 调用解析器
            LocalDateTime parsed = NaturalDateParser.parse(expression, base, zone);

            if (parsed == null) {
                return "错误：无法解析时间表达 \"" + expression + "\"，"
                     + "请使用更明确的描述，如'明天下午三点'、'8月1日上午9点'";
            }

            ObjectNode result = objectMapper.createObjectNode();
            result.put("original", expression);
            result.put("parsed", parsed.format(FORMATTER));
            result.put("date", parsed.toLocalDate().toString());
            result.put("time", parsed.toLocalTime().format(DateTimeFormatter.ofPattern("HH:mm:ss")));
            result.put("dayOfWeek", parsed.getDayOfWeek().getDisplayName(TextStyle.FULL, Locale.CHINESE));
            result.put("timestamp", parsed.atZone(zid).toEpochSecond());
            result.put("zoneId", zone);

            log.info("解析时间表达，expression={}, result={}", expression, parsed.format(FORMATTER));
            return result.toString();

        } catch (Exception e) {
            log.error("解析时间表达失败，expression={}", expression, e);
            return "错误：解析时间表达失败 - " + e.getMessage();
        }
    }

    // ── 方法 3：计算时间间隔 ─────────────────────────────────

    @Tool("计算两个时间之间的间隔。"
        + "支持计算天数、小时数、分钟数。"
        + "当用户询问'距离XX还有多少天'、'从A到B过了多久'时调用此工具。")
    public String calculateDuration(
            @P("起始时间，格式 yyyy-MM-dd HH:mm:ss") String start,
            @P("结束时间，格式 yyyy-MM-dd HH:mm:ss") String end,
            @P(value = "返回单位：days（天）、hours（小时）、minutes（分钟）。不传自动选择合适单位",
               required = false) String unit) {

        // 参数校验
        if (start == null || start.isBlank()) {
            return "错误：起始时间不能为空";
        }
        if (end == null || end.isBlank()) {
            return "错误：结束时间不能为空";
        }

        try {
            LocalDateTime startTime = LocalDateTime.parse(start, FORMATTER);
            LocalDateTime endTime = LocalDateTime.parse(end, FORMATTER);

            Duration duration = Duration.between(startTime, endTime);
            long seconds = duration.getSeconds();
            boolean negative = seconds < 0;
            seconds = Math.abs(seconds);

            ObjectNode result = objectMapper.createObjectNode();
            result.put("start", start);
            result.put("end", end);
            result.put("negative", negative);

            String resolvedUnit = (unit != null && !unit.isBlank()) ? unit.toLowerCase() : "auto";

            switch (resolvedUnit) {
                case "days" -> {
                    long days = seconds / 86400;
                    result.put("duration", days);
                    result.put("unit", "days");
                    result.put("description", (negative ? "-" : "") + days + "天");
                }
                case "hours" -> {
                    long hours = seconds / 3600;
                    result.put("duration", hours);
                    result.put("unit", "hours");
                    result.put("description", (negative ? "-" : "") + hours + "小时");
                }
                case "minutes" -> {
                    long minutes = seconds / 60;
                    result.put("duration", minutes);
                    result.put("unit", "minutes");
                    result.put("description", (negative ? "-" : "") + minutes + "分钟");
                }
                default -> { // auto
                    if (seconds >= 86400) {
                        long days = seconds / 86400;
                        result.put("duration", days);
                        result.put("unit", "days");
                        result.put("description", (negative ? "-" : "") + days + "天");
                    } else if (seconds >= 3600) {
                        long hours = seconds / 3600;
                        result.put("duration", hours);
                        result.put("unit", "hours");
                        result.put("description", (negative ? "-" : "") + hours + "小时");
                    } else {
                        long minutes = seconds / 60;
                        result.put("duration", minutes);
                        result.put("unit", "minutes");
                        result.put("description", (negative ? "-" : "") + minutes + "分钟");
                    }
                }
            }

            result.put("totalSeconds", seconds);

            log.info("计算时间间隔，start={}, end={}, unit={}", start, end, resolvedUnit);
            return result.toString();

        } catch (Exception e) {
            log.error("计算时间间隔失败，start={}, end={}", start, end, e);
            return "错误：时间格式错误，请使用 yyyy-MM-dd HH:mm:ss 格式，例如 2026-07-23 15:00:00";
        }
    }
}
