package com.youkeda.assistant.feature.chat.tool.datetime;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.DayOfWeek;
import java.time.temporal.TemporalAdjusters;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 中文自然语言日期解析器。
 * <p>
 * 支持的表达：
 * <ul>
 *   <li>相对天：明天、后天、大后天、昨天、前天</li>
 *   <li>相对周：下周三、上周五、这周六</li>
 *   <li>绝对日期：8月1日、2026年10月1号</li>
 *   <li>时间段：上午、下午、晚上、凌晨、中午</li>
 *   <li>具体时间：下午三点、晚上八点半、上午10:15</li>
 *   <li>组合：明天下午三点、下周三上午九点</li>
 * </ul>
 */
public final class NaturalDateParser {

    private NaturalDateParser() {
    }

    // ── 相对天映射 ──────────────────────────────────────────

    private static final Map<String, Integer> RELATIVE_DAYS = new HashMap<>();

    static {
        RELATIVE_DAYS.put("大前天", -3);
        RELATIVE_DAYS.put("前天", -2);
        RELATIVE_DAYS.put("昨天", -1);
        RELATIVE_DAYS.put("今天", 0);
        RELATIVE_DAYS.put("明天", 1);
        RELATIVE_DAYS.put("后天", 2);
        RELATIVE_DAYS.put("大后天", 3);
    }

    // ── 星期映射 ────────────────────────────────────────────

    private static final Map<String, Integer> WEEKDAY_MAP = new HashMap<>();

    static {
        WEEKDAY_MAP.put("一", 1);
        WEEKDAY_MAP.put("二", 2);
        WEEKDAY_MAP.put("三", 3);
        WEEKDAY_MAP.put("四", 4);
        WEEKDAY_MAP.put("五", 5);
        WEEKDAY_MAP.put("六", 6);
        WEEKDAY_MAP.put("日", 7);
        WEEKDAY_MAP.put("天", 7);
    }

    // ── 中文数字映射 ────────────────────────────────────────

    private static final Map<String, Integer> CN_NUMBERS = new HashMap<>();

    static {
        CN_NUMBERS.put("零", 0);
        CN_NUMBERS.put("一", 1);
        CN_NUMBERS.put("二", 2);
        CN_NUMBERS.put("两", 2);
        CN_NUMBERS.put("三", 3);
        CN_NUMBERS.put("四", 4);
        CN_NUMBERS.put("五", 5);
        CN_NUMBERS.put("六", 6);
        CN_NUMBERS.put("七", 7);
        CN_NUMBERS.put("八", 8);
        CN_NUMBERS.put("九", 9);
        CN_NUMBERS.put("十", 10);
    }

    // ── 正则表达式 ──────────────────────────────────────────

    // 相对天：明天、后天、昨天 等
    private static final Pattern RELATIVE_DAY_PATTERN =
            Pattern.compile("(大前天|前天|昨天|今天|明天|后天|大后天)");

    // 相对周：下周三、上周五、这周六
    private static final Pattern RELATIVE_WEEK_PATTERN =
            Pattern.compile("(下|上|这)(?:个)?(?:星期|周)([一二三四五六日天])");

    // 绝对日期：2026年8月1日、8月1日、8月1号
    private static final Pattern ABSOLUTE_DATE_PATTERN =
            Pattern.compile("(?:(\\d{4})年)?(\\d{1,2})月(\\d{1,2})[日号]");

    // 时间表达：下午3点、上午10点半、晚上八点十五分、凌晨2:30
    private static final Pattern TIME_PATTERN =
            Pattern.compile(
                    "(凌晨|早上|早晨|上午|中午|下午|傍晚|晚上|晚|夜里)?" +
                    "(\\d{1,2}|[零一二两三四五六七八九十]+)(?:[:：点时](\\d{1,2}|[零一二两三四五六七八九十]+半?)?)?" +
                    "(?:半|刻)?(?:整)?"
            );

    // 简单时间：15:30、10:15:30（纯数字格式）
    private static final Pattern SIMPLE_TIME_PATTERN =
            Pattern.compile("(\\d{1,2})[:：](\\d{2})(?:[:：](\\d{2}))?");

    // ── 解析入口 ────────────────────────────────────────────

    /**
     * 解析自然语言时间表达。
     *
     * @param expression 自然语言表达，如 "明天下午三点"
     * @param baseTime   基准时间，null 则使用当前时间
     * @param zoneId     时区，null 则使用 Asia/Shanghai
     * @return 解析结果，解析失败返回 null
     */
    public static LocalDateTime parse(String expression, LocalDateTime baseTime, String zoneId) {
        if (expression == null || expression.isBlank()) {
            return null;
        }

        LocalDateTime base = (baseTime != null) ? baseTime : LocalDateTime.now();
        String text = expression.trim();

        // 解析日期部分
        LocalDate date = parseDate(text, base.toLocalDate());

        // 解析时间部分
        LocalTime time = parseTime(text);

        if (date == null && time == null) {
            return null;
        }

        if (date == null) {
            date = base.toLocalDate();
        }
        if (time == null) {
            time = LocalTime.of(0, 0, 0);
        }

        return LocalDateTime.of(date, time);
    }

    // ── 日期解析 ────────────────────────────────────────────

    private static LocalDate parseDate(String text, LocalDate base) {
        // 1. 相对天：明天、后天、昨天
        Matcher m = RELATIVE_DAY_PATTERN.matcher(text);
        if (m.find()) {
            int offset = RELATIVE_DAYS.get(m.group(1));
            return base.plusDays(offset);
        }

        // 2. 相对周：下周三、上周五
        m = RELATIVE_WEEK_PATTERN.matcher(text);
        if (m.find()) {
            String direction = m.group(1); // 上/下/这
            String day = m.group(2);       // 一~日
            int targetWeekday = WEEKDAY_MAP.get(day);
            // “上/下周”按自然周（周一到周日）计算，不能等同于上/下一个同星期日期。
            LocalDate currentMonday = base.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
            int weekOffset = switch (direction) {
                case "下" -> 1;
                case "上" -> -1;
                default -> 0;
            };
            return currentMonday.plusWeeks(weekOffset).plusDays(targetWeekday - 1L);
        }

        // 3. 绝对日期：8月1日、2026年10月1号
        m = ABSOLUTE_DATE_PATTERN.matcher(text);
        if (m.find()) {
            int year = (m.group(1) != null) ? Integer.parseInt(m.group(1)) : base.getYear();
            int month = Integer.parseInt(m.group(2));
            int day = Integer.parseInt(m.group(3));

            if (month < 1 || month > 12 || day < 1 || day > 31) {
                return null;
            }

            try {
                LocalDate result = LocalDate.of(year, month, day);
                // 如果只给了月日且结果在过去，推到明年
                if (m.group(1) == null && result.isBefore(base)) {
                    result = result.plusYears(1);
                }
                return result;
            } catch (Exception e) {
                return null;
            }
        }

        return null;
    }

    // ── 时间解析 ────────────────────────────────────────────

    private static LocalTime parseTime(String text) {
        // 1. 简单格式：15:30、10:15:30
        Matcher m = SIMPLE_TIME_PATTERN.matcher(text);
        if (m.find()) {
            int hour = Integer.parseInt(m.group(1));
            int minute = Integer.parseInt(m.group(2));
            int second = (m.group(3) != null) ? Integer.parseInt(m.group(3)) : 0;

            if (hour >= 0 && hour <= 23 && minute >= 0 && minute <= 59 && second >= 0 && second <= 59) {
                return LocalTime.of(hour, minute, second);
            }
        }

        // 2. 中文时间表达：下午三点、上午十点半
        m = TIME_PATTERN.matcher(text);
        while (m.find()) {
            String period = m.group(1);   // 上午/下午/晚上 等
            String hourStr = m.group(2);  // 小时
            String minuteStr = m.group(3); // 分钟

            // 正则允许“下午三”这样的省略表达，但不能把“周五”“8月1日”
            // 中的中文/阿拉伯数字误判为 05:00 或 08:00。
            String matched = m.group();
            if (period == null && !matched.contains("点") && !matched.contains("时")) {
                continue;
            }

            int hour = parseNumber(hourStr);
            if (hour < 0 || hour > 23) {
                return null;
            }

            int minute = 0;
            if (minuteStr != null) {
                if (minuteStr.endsWith("半")) {
                    minute = 30;
                } else if (minuteStr.equals("刻")) {
                    minute = 15;
                } else {
                    minute = parseNumber(minuteStr);
                }
            }

            if (minute < 0 || minute > 59) {
                return null;
            }

            // 处理上午/下午
            hour = applyPeriod(period, hour);

            return LocalTime.of(hour, minute, 0);
        }

        return null;
    }

    /**
     * 处理上午/下午对小时的影响。
     */
    private static int applyPeriod(String period, int hour) {
        if (period == null) {
            return hour;
        }

        return switch (period) {
            case "下午", "傍晚" -> {
                if (hour < 12) yield hour + 12;
                yield hour;
            }
            case "晚上", "晚", "夜里" -> {
                if (hour < 12) yield hour + 12;
                yield hour;
            }
            case "凌晨" -> hour; // 凌晨就是 0-5 点
            case "中午" -> {
                if (hour == 12) yield 12;
                if (hour < 12) yield hour + 12;
                yield hour;
            }
            default -> hour; // 上午、早上、早晨
        };
    }

    /**
     * 解析中文数字或阿拉伯数字字符串。
     */
    private static int parseNumber(String text) {
        if (text == null || text.isBlank()) {
            return 0;
        }

        text = text.trim();

        // 纯阿拉伯数字
        try {
            return Integer.parseInt(text);
        } catch (NumberFormatException ignored) {
        }

        // 纯中文数字（1-99）
        if (text.length() == 1) {
            return CN_NUMBERS.getOrDefault(text, -1);
        }

        if (text.length() == 2) {
            int tens = CN_NUMBERS.getOrDefault(String.valueOf(text.charAt(0)), -1);
            int ones = CN_NUMBERS.getOrDefault(String.valueOf(text.charAt(1)), -1);
            if (tens >= 0 && ones >= 0) {
                if (tens == 10) {
                    return 10 + ones; // 十一、十二
                }
                return tens * 10 + ones; // 二十、二十一
            }
        }

        if (text.length() == 3) {
            // 十五、二十半 等
            int tens = CN_NUMBERS.getOrDefault(String.valueOf(text.charAt(0)), -1);
            int ones = CN_NUMBERS.getOrDefault(String.valueOf(text.charAt(2)), -1);
            if (tens >= 0 && ones >= 0) {
                return tens * 10 + ones;
            }
        }

        return -1;
    }
}
