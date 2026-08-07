package com.youkeda.assistant.feature.learning.application;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.youkeda.assistant.platform.agent.workflow.contract.AgentLoopContext;
import com.youkeda.assistant.platform.agent.workflow.contract.AgentLoopResult;
import com.youkeda.assistant.feature.learning.domain.LearningModelRequest;
import com.youkeda.assistant.feature.learning.port.LearningModelPort;
import com.youkeda.assistant.feature.learning.port.LearningPlanRepository;
import com.youkeda.assistant.feature.learning.port.LearningPlanRepository.LearningPlanData;
import com.youkeda.assistant.feature.learning.port.LearningPlanRepository.MilestoneData;
import com.youkeda.assistant.feature.learning.port.LearningTaskRepository;
import com.youkeda.assistant.feature.learning.port.LearningTaskRepository.LearningTaskData;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.stream.Collectors;

@Service
public class StudyCoachService {
    private static final Logger log = LoggerFactory.getLogger(StudyCoachService.class);
    public static final String USER_MESSAGE = "USER_MESSAGE";
    public static final String DAILY_PROMPT = "DAILY_PROMPT";
    public static final String WEEKLY_REVIEW = "WEEKLY_REVIEW";
    private static final int MAX_DAYS = 180;
    private static final int MIN_MINUTES = 10;
    private static final int MAX_MINUTES = 480;
    private static final List<String> OPEN = List.of("DRAFT", "ACTIVE", "PAUSED");

    private final LearningPlanRepository plans;
    private final LearningTaskRepository tasks;
    private final LearningModelPort model;
    private final ObjectMapper objectMapper;
    private final Clock clock;

    @Autowired
    public StudyCoachService(LearningPlanRepository plans,
                             LearningTaskRepository tasks,
                             LearningModelPort model,
                             ObjectMapper objectMapper) {
        this(plans, tasks, model, objectMapper, Clock.systemUTC());
    }

    StudyCoachService(LearningPlanRepository plans,
                      LearningTaskRepository tasks,
                      LearningModelPort model,
                      ObjectMapper objectMapper,
                      Clock clock) {
        this.plans = plans;
        this.tasks = tasks;
        this.model = model;
        this.objectMapper = objectMapper;
        this.clock = clock;
    }

    public AgentLoopResult handle(AgentLoopContext context) {
        String userId = requiredAttribute(context, "conversationKey");
        String event = context.attribute("eventType", String.class).orElse(USER_MESSAGE);
        Long planId = context.attribute("planId", Long.class).orElse(null);
        if (DAILY_PROMPT.equals(event)) return AgentLoopResult.completed(dailyPrompt(planId));
        if (WEEKLY_REVIEW.equals(event)) return AgentLoopResult.completed(weeklyReview(planId));

        String input = context.input().trim();
        String requestedName = context.attribute("planName", String.class)
                .filter(s -> !s.isBlank()).orElse(null);
        try {
            LearningPlanData pending = resolvePendingDraft(userId, requestedName);
            if (pending != null) return continuePending(pending, input);

            Intent intent = understand(input, requestedName);
            return switch (intent.action) {
                case "CREATE" -> createOrContinue(userId, intent);
                case "CHECKIN" -> checkIn(userId, intent, input);
                case "QUERY" -> query(userId, intent.planName);
                case "PAUSE" -> changeStatus(userId, intent.planName, "PAUSED");
                case "RESUME" -> changeStatus(userId, intent.planName, "ACTIVE");
                case "CANCEL" -> changeStatus(userId, intent.planName, "CANCELLED");
                case "ADJUST" -> adjust(userId, intent);
                default -> AgentLoopResult.paused(
                        "请告诉我你要创建、打卡、查看、调整、暂停或取消哪个学习计划。",
                        Map.of());
            };
        } catch (IllegalArgumentException e) {
            return AgentLoopResult.paused(e.getMessage(), Map.of());
        } catch (Exception e) {
            log.error("学习督学处理失败: eventType={}, userId={}", event, userId, e);
            return AgentLoopResult.failed("学习督学暂时无法处理，请稍后重试。");
        }
    }

    private LearningPlanData resolvePendingDraft(String userId, String requestedName) {
        List<LearningPlanData> drafts = plans.findByUserIdAndStatusIn(userId, OPEN).stream()
                .filter(p -> !"NONE".equals(p.pendingAction()))
                .toList();
        if (requestedName != null) {
            return drafts.stream().filter(p -> p.name().equalsIgnoreCase(requestedName))
                    .findFirst().orElse(null);
        }
        return drafts.size() == 1 ? drafts.get(0) : null;
    }

    private AgentLoopResult continuePending(LearningPlanData plan, String input) {
        return switch (plan.pendingAction()) {
            case "GOAL", "LEVEL", "DEADLINE", "DAILY_MINUTES" -> {
                Intent supplied = understand("这是对问题" + plan.pendingQuestion()
                        + "的回答：" + input, plan.name());
                plan = merge(plan, supplied);
                yield finishDraftOrAsk(plan);
            }
            case "CONFIRM_PLAN" -> confirmPlan(plan, input);
            case "REMINDER_CONSENT" -> reminderConsent(plan, input);
            case "REMINDER_TIME" -> reminderTime(plan, input);
            case "NONE" -> createOrContinue(plan.userId(), understand(input, plan.name()));
            default -> AgentLoopResult.paused("未知的待处理状态，请重新描述你的需求。", Map.of());
        };
    }

    private AgentLoopResult createOrContinue(String userId, Intent intent) {
        LearningPlanData plan = findOpen(userId, intent.planName).orElseGet(() -> newPlan(userId, intent));
        plan = merge(plan, intent);
        return finishDraftOrAsk(plan);
    }

    private AgentLoopResult finishDraftOrAsk(LearningPlanData plan) {
        LocalDate today = today(plan);
        if (blank(plan.goal())) return ask(plan, "GOAL",
                "你具体想学会什么？请尽量描述最终目标。");
        if (blank(plan.currentLevel())) return ask(plan, "LEVEL",
                "你目前对" + plan.goal() + "掌握到什么程度？");
        if (plan.deadline() == null) return ask(plan, "DEADLINE",
                "希望什么时候完成？可以回答30天后或具体日期。");
        long days = Duration.between(today.atStartOfDay(),
                plan.deadline().plusDays(1).atStartOfDay()).toDays();
        if (days < 1 || days > MAX_DAYS) return ask(plan, "DEADLINE",
                "学习期限必须在1到180天内，请重新给出完成日期。");
        if (plan.dailyMinutes() == null) return ask(plan, "DAILY_MINUTES",
                "你每天预计能投入多少分钟？");
        if (plan.dailyMinutes() < MIN_MINUTES || plan.dailyMinutes() > MAX_MINUTES) {
            plan = plans.save(new LearningPlanData(plan.id(), plan.userId(), plan.name(),
                    plan.goal(), plan.currentLevel(), plan.startDate(), plan.deadline(),
                    null, plan.status(), plan.pendingAction(), plan.pendingQuestion(),
                    plan.reminderEnabled(), plan.reminderTime(), plan.zoneId(),
                    plan.nextReminderAt(), plan.nextWeeklyReviewDate(), plan.lastReminderDate(),
                    plan.lastWeeklyReviewDate(), plan.lastCheckInDate(), plan.createdAt(),
                    LocalDateTime.now(clock)));
            return ask(plan, "DAILY_MINUTES",
                    "每天学习时间需要在10到480分钟之间，请重新说明。");
        }

        generatePlan(plan, today);
        plan = plans.save(plan.withPending("CONFIRM_PLAN", "是否确认这个学习计划？"));
        return AgentLoopResult.paused(planSummary(plan)
                + "\n\n回复确认后启用计划，回复取消则放弃。", Map.of("planId", plan.id()));
    }

    private AgentLoopResult confirmPlan(LearningPlanData plan, String input) {
        if (isNegative(input)) {
            plan = plans.save(plan.withStatus("CANCELLED").withPending("NONE", null));
            return AgentLoopResult.completed("已取消学习计划" + plan.name() + "。");
        }
        if (!isPositive(input)) return AgentLoopResult.paused("请回复确认或取消。",
                Map.of("planId", plan.id()));

        LocalDate today = today(plan);
        plan = plans.save(new LearningPlanData(plan.id(), plan.userId(), plan.name(),
                plan.goal(), plan.currentLevel(), today, plan.deadline(),
                plan.dailyMinutes(), "ACTIVE", "REMINDER_CONSENT",
                "是否启用每日微信督学提醒？", plan.reminderEnabled(), plan.reminderTime(),
                plan.zoneId(), plan.nextReminderAt(), plan.nextWeeklyReviewDate(),
                plan.lastReminderDate(), plan.lastWeeklyReviewDate(),
                plan.lastCheckInDate(), plan.createdAt(), LocalDateTime.now(clock)));
        return AgentLoopResult.paused("计划" + plan.name()
                + "已启用。是否需要每天微信提醒？", Map.of("planId", plan.id()));
    }

    private AgentLoopResult reminderConsent(LearningPlanData plan, String input) {
        if (isNegative(input)) {
            plan = plans.save(plan.withReminder(false, null, null, null)
                    .withPending("NONE", null));
            return AgentLoopResult.completed("已启用计划" + plan.name() + "，不会主动发送每日提醒。");
        }
        if (!isPositive(input) && extractTime(input) == null) {
            return AgentLoopResult.paused("请回复是否需要提醒；也可以直接说每天20:00提醒。",
                    Map.of("planId", plan.id()));
        }
        LocalTime time = extractTime(input);
        if (time == null) return ask(plan, "REMINDER_TIME", "希望每天几点提醒？例如20:00。");
        return enableReminder(plan, time);
    }

    private AgentLoopResult reminderTime(LearningPlanData plan, String input) {
        LocalTime time = extractTime(input);
        if (time == null) return AgentLoopResult.paused("没有识别到时间，请使用20:00这样的格式。",
                Map.of("planId", plan.id()));
        return enableReminder(plan, time);
    }

    private AgentLoopResult enableReminder(LearningPlanData plan, LocalTime time) {
        LocalDate today = today(plan);
        plan = plans.save(plan.withReminder(true, time,
                nextOccurrence(plan, time), today.plusDays(7))
                .withPending("NONE", null));
        return AgentLoopResult.completed("已启用" + plan.name() + "每日督学，提醒时间："
                + time.format(DateTimeFormatter.ofPattern("HH:mm")) + "。");
    }

    private AgentLoopResult checkIn(String userId, Intent intent, String rawInput) {
        LearningPlanData plan = resolveActivePlan(userId, intent.planName, true);
        LocalDate today = today(plan);
        List<LearningTaskData> todayTasks = tasks.findByPlanAndDate(plan.id(), today);
        if (todayTasks.isEmpty()) {
            generateFutureTasks(plan, today);
            todayTasks = tasks.findByPlanAndDate(plan.id(), today);
        }
        Integer percent = intent.completionPercent;
        if (percent == null) percent = completionFromText(rawInput);
        if (percent == null) {
            return AgentLoopResult.paused("今天完成了多少？可以说全部完成、完成一半或今天没学。",
                    Map.of("planId", plan.id()));
        }
        percent = Math.max(0, Math.min(100, percent));
        String newStatus = percent == 100 ? "COMPLETED" : percent == 0 ? "MISSED" : "PARTIAL";
        List<LearningTaskData> updated = new ArrayList<>();
        for (LearningTaskData task : todayTasks) {
            updated.add(task.withStatus(newStatus, percent, rawInput));
        }
        tasks.saveAll(updated);
        plan = plans.save(new LearningPlanData(plan.id(), plan.userId(), plan.name(),
                plan.goal(), plan.currentLevel(), plan.startDate(), plan.deadline(),
                plan.dailyMinutes(), plan.status(), plan.pendingAction(),
                plan.pendingQuestion(), plan.reminderEnabled(), plan.reminderTime(),
                plan.zoneId(), plan.nextReminderAt(), plan.nextWeeklyReviewDate(),
                plan.lastReminderDate(), plan.lastWeeklyReviewDate(), today,
                plan.createdAt(), LocalDateTime.now(clock)));
        if (percent < 100) generateFutureTasks(plan, today.plusDays(1));
        return AgentLoopResult.completed("已记录" + plan.name() + "今日完成度 "
                + percent + "%。" + (percent < 100 ? "未完成内容已纳入后续七天调整。" : "继续保持！"));
    }

    private AgentLoopResult query(String userId, String name) {
        LearningPlanData plan = resolveActivePlan(userId, name, false);
        return AgentLoopResult.completed(planSummary(plan));
    }

    private AgentLoopResult adjust(String userId, Intent intent) {
        LearningPlanData plan = resolveActivePlan(userId, intent.planName, false);
        plan = merge(plan, intent);
        validatePlan(plan);
        generateFutureTasks(plan, today(plan));
        return AgentLoopResult.completed("已调整" + plan.name() + "。\n" + planSummary(plan));
    }

    private AgentLoopResult changeStatus(String userId, String name, String status) {
        LearningPlanData plan = resolveActivePlan(userId, name, false);
        Instant nextReminder = "ACTIVE".equals(status)
                && plan.reminderEnabled() && plan.reminderTime() != null
                ? nextOccurrence(plan, plan.reminderTime()) : plan.nextReminderAt();
        plan = plans.save(new LearningPlanData(plan.id(), plan.userId(), plan.name(),
                plan.goal(), plan.currentLevel(), plan.startDate(), plan.deadline(),
                plan.dailyMinutes(), status, plan.pendingAction(), plan.pendingQuestion(),
                plan.reminderEnabled(), plan.reminderTime(), plan.zoneId(),
                nextReminder, plan.nextWeeklyReviewDate(), plan.lastReminderDate(),
                plan.lastWeeklyReviewDate(), plan.lastCheckInDate(), plan.createdAt(),
                LocalDateTime.now(clock)));
        String label = switch (status) {
            case "PAUSED" -> "暂停"; case "ACTIVE" -> "恢复";
            case "CANCELLED" -> "取消"; default -> "更新";
        };
        return AgentLoopResult.completed("学习计划" + plan.name() + "已" + label + "。");
    }

    public String dailyPrompt(Long planId) {
        LearningPlanData plan = plans.findById(planId).orElseThrow();
        if (!"ACTIVE".equals(plan.status()) || !plan.reminderEnabled()) return "";
        LocalDate today = today(plan);
        LocalDate yesterday = today.minusDays(1);
        if (plan.lastCheckInDate() == null || plan.lastCheckInDate().isBefore(yesterday)) {
            List<LearningTaskData> missed = tasks.findByPlanAndDate(plan.id(), yesterday);
            List<LearningTaskData> updated = new ArrayList<>();
            for (LearningTaskData t : missed) {
                if ("PENDING".equals(t.status())) {
                    updated.add(t.withStatus("MISSED", 0, "未打卡"));
                }
            }
            if (!updated.isEmpty()) {
                tasks.saveAll(updated);
                generateFutureTasks(plan, today);
            }
        }
        List<LearningTaskData> todayTasks = tasks.findByPlanAndDate(plan.id(), today);
        if (todayTasks.isEmpty()) {
            generateFutureTasks(plan, today);
            todayTasks = tasks.findByPlanAndDate(plan.id(), today);
        }
        plans.save(new LearningPlanData(plan.id(), plan.userId(), plan.name(),
                plan.goal(), plan.currentLevel(), plan.startDate(), plan.deadline(),
                plan.dailyMinutes(), plan.status(), plan.pendingAction(),
                plan.pendingQuestion(), plan.reminderEnabled(), plan.reminderTime(),
                plan.zoneId(), nextOccurrence(plan, plan.reminderTime()),
                plan.nextWeeklyReviewDate(), today, plan.lastWeeklyReviewDate(),
                plan.lastCheckInDate(), plan.createdAt(), LocalDateTime.now(clock)));
        return " " + plan.name() + "今日学习任务：\n" + formatTasks(todayTasks)
                + "\n完成后直接回复，例如：" + plan.name() + "完成了一半。";
    }

    public String weeklyReview(Long planId) {
        LearningPlanData plan = plans.findById(planId).orElseThrow();
        LocalDate today = today(plan);
        LocalDate from = today.minusDays(7);
        List<LearningTaskData> week = tasks.findByPlanIdAndTaskDateBetween(
                plan.id(), from, today.minusDays(1));
        int completion = week.isEmpty() ? 0 :
                (int) Math.round(week.stream().mapToInt(LearningTaskData::completionPercent)
                        .average().orElse(0));
        generateFutureTasks(plan, today);
        plans.save(new LearningPlanData(plan.id(), plan.userId(), plan.name(),
                plan.goal(), plan.currentLevel(), plan.startDate(), plan.deadline(),
                plan.dailyMinutes(), plan.status(), plan.pendingAction(),
                plan.pendingQuestion(), plan.reminderEnabled(), plan.reminderTime(),
                plan.zoneId(), plan.nextReminderAt(), today.plusDays(7),
                plan.lastReminderDate(), today, plan.lastCheckInDate(),
                plan.createdAt(), LocalDateTime.now(clock)));
        return " " + plan.name() + "学习周报：过去7天平均完成度 "
                + completion + "%。\n下周重点已根据进度重新安排。\n\n"
                + formatTasks(tasks.findByPlanAndDate(plan.id(), today));
    }

    private void generatePlan(LearningPlanData plan, LocalDate today) {
        JsonNode root = callJson(planPrompt(plan, today, true),
                LearningModelRequest.Purpose.PLAN_GENERATION);
        saveMilestones(plan, root.path("milestones"));
        saveTasks(plan, root.path("tasks"), today);
    }

    private void generateFutureTasks(LearningPlanData plan, LocalDate from) {
        JsonNode root = callJson(planPrompt(plan, from, false),
                LearningModelRequest.Purpose.PLAN_GENERATION);
        saveTasks(plan, root.path("tasks"), from);
    }

    private void saveMilestones(LearningPlanData plan, JsonNode array) {
        if (!array.isArray() || array.isEmpty()) throw new IllegalStateException("模型未生成学习里程碑");
        List<MilestoneData> values = new ArrayList<>();
        for (JsonNode node : array) {
            values.add(new MilestoneData(
                    Math.max(1, node.path("weekNumber").asInt(values.size() + 1)),
                    text(node, "objective", "完成本周学习任务"),
                    text(node, "acceptanceCriteria", "能够复述并完成练习")));
        }
        plans.replaceMilestones(plan.id(), values);
    }

    private void saveTasks(LearningPlanData plan, JsonNode array, LocalDate from) {
        if (!array.isArray() || array.isEmpty()) throw new IllegalStateException("模型未生成每日任务");
        tasks.deleteByPlanIdAndTaskDateGreaterThanEqual(plan.id(), from);
        List<LearningTaskData> values = new ArrayList<>();
        Map<LocalDate, Integer> minutesByDate = new HashMap<>();
        for (JsonNode node : array) {
            LocalDate date;
            try { date = LocalDate.parse(node.path("date").asText()); }
            catch (DateTimeException e) { continue; }
            if (date.isBefore(from) || date.isAfter(from.plusDays(6))
                    || date.isAfter(plan.deadline())) continue;
            int requestedMinutes = Math.min(plan.dailyMinutes(),
                    Math.max(MIN_MINUTES, node.path("minutes").asInt(plan.dailyMinutes())));
            int usedMinutes = minutesByDate.getOrDefault(date, 0);
            if (usedMinutes >= plan.dailyMinutes()) continue;
            int acceptedMinutes = Math.min(requestedMinutes, plan.dailyMinutes() - usedMinutes);
            values.add(new LearningTaskData(0, plan.id(), date,
                    text(node, "title", "完成今日学习"),
                    text(node, "details", ""), acceptedMinutes,
                    Math.max(1, Math.min(3, node.path("priority").asInt(2))),
                    "PENDING", 0, ""));
            minutesByDate.put(date, usedMinutes + acceptedMinutes);
        }
        if (values.isEmpty()) throw new IllegalStateException("模型生成的任务日期无效");
        tasks.saveAll(values);
    }

    private Intent understand(String input, String requestedName) {
        String prompt = """
                你是学习督学的意图解析器。今天是 %s。
                只输出一个JSON对象，不要Markdown：
                {"action":"CREATE|CHECKIN|QUERY|ADJUST|PAUSE|RESUME|CANCEL|UNKNOWN",
                 "planName":null,"goal":null,"currentLevel":null,"deadline":null,
                 "dailyMinutes":null,"completionPercent":null}
                把30天后、两个月内等转换为不超过180天的绝对deadline（yyyy-MM-dd）。
                只有用户明确表达完成比例时才填写completionPercent。
                用户消息：%s
                已指定计划名：%s
                """.formatted(LocalDate.now(clock), input,
                requestedName == null ? "无" : requestedName);
        JsonNode node = callJson(prompt, LearningModelRequest.Purpose.INTENT_ANALYSIS);
        return new Intent(
                node.path("action").asText("UNKNOWN").toUpperCase(Locale.ROOT),
                nullableText(node, "planName", requestedName),
                nullableText(node, "goal", null),
                nullableText(node, "currentLevel", null),
                nullableDate(node, "deadline"),
                nullableInt(node, "dailyMinutes"),
                nullableInt(node, "completionPercent"));
    }

    private String planPrompt(LearningPlanData plan, LocalDate from, boolean includeMilestones) {
        List<LearningTaskData> unfinished = plan.id() == 0 ? List.of()
                : tasks.findByPlanIdAndStatusIn(plan.id(),
                List.of("PENDING", "PARTIAL", "MISSED"));
        String backlog = unfinished.stream().limit(10)
                .map(t -> t.title() + "(" + t.completionPercent() + "%)")
                .collect(Collectors.joining("；"));
        return """
                你是学习计划编排器。只输出JSON，不要Markdown。
                目标：%s
                当前基础：%s
                截止日期：%s
                每日最多：%d分钟
                本次详细任务日期范围：%s 到 %s
                未完成内容：%s
                输出：
                {"milestones":[{"weekNumber":1,"objective":"...","acceptanceCriteria":"..."}],
                 "tasks":[{"date":"yyyy-MM-dd","title":"...","details":"可验证的完成标准",
                           "minutes":30,"priority":1}]}
                规则：每天总分钟不得超过上限；priority为1到3，1最高；
                只生成日期范围内且不晚于截止日期的任务；保留重要未完成内容；
                %s
                """.formatted(plan.goal(), plan.currentLevel(), plan.deadline(),
                plan.dailyMinutes(), from, from.plusDays(6),
                backlog.isBlank() ? "无" : backlog,
                includeMilestones ? "生成覆盖整个期限的每周里程碑。" : "milestones返回空数组。");
    }

    private JsonNode callJson(String prompt, LearningModelRequest.Purpose purpose) {
        String response = model.generate(new LearningModelRequest(purpose, prompt)).content();
        if (response == null) throw new IllegalStateException("模型返回为空");
        String json = response.trim().replaceFirst("^```(?:json)?\\s*", "")
                .replaceFirst("\\s*```$", "");
        try {
            return objectMapper.readTree(json);
        } catch (Exception ignored) {
            return parseEmbeddedJson(json);
        }
    }

    private JsonNode parseEmbeddedJson(String response) {
        for (int start = response.indexOf('{'); start >= 0;
             start = response.indexOf('{', start + 1)) {
            int end = matchingObjectEnd(response, start);
            if (end < 0) continue;
            try {
                return objectMapper.readTree(response.substring(start, end + 1));
            } catch (Exception ignored) {
                // Continue searching when an earlier brace belongs to prose rather than JSON.
            }
        }
        throw new IllegalStateException("模型返回格式无效");
    }

    private static int matchingObjectEnd(String text, int start) {
        boolean quoted = false;
        boolean escaped = false;
        int depth = 0;
        for (int index = start; index < text.length(); index++) {
            char current = text.charAt(index);
            if (quoted) {
                if (escaped) escaped = false;
                else if (current == '\\') escaped = true;
                else if (current == '"') quoted = false;
                continue;
            }
            if (current == '"') quoted = true;
            else if (current == '{') depth++;
            else if (current == '}' && --depth == 0) return index;
        }
        return -1;
    }

    private LearningPlanData newPlan(String userId, Intent intent) {
        String name = uniqueName(userId, firstNonBlank(intent.planName, intent.goal, "学习计划"));
        LocalDateTime now = LocalDateTime.now(clock);
        return plans.save(new LearningPlanData(0, userId, name, null, null,
                null, null, null, "DRAFT", "NONE", null,
                false, null, "Asia/Shanghai", null, null,
                null, null, null, now, now));
    }

    private Optional<LearningPlanData> findOpen(String userId, String name) {
        if (blank(name)) return Optional.empty();
        return plans.findFirstByUserIdAndNameIgnoreCaseAndStatusIn(userId, name, OPEN);
    }

    private LearningPlanData resolveActivePlan(String userId, String name, boolean todayOnly) {
        List<LearningPlanData> candidates = plans.findByUserIdAndStatusIn(
                userId, List.of("ACTIVE", "PAUSED"));
        if (!blank(name)) {
            return candidates.stream().filter(p -> p.name().equalsIgnoreCase(name))
                    .findFirst()
                    .orElseThrow(() -> new IllegalArgumentException("没有找到计划" + name + "。"));
        }
        if (todayOnly) {
            LocalDate today = LocalDate.now(clock);
            List<LearningPlanData> due = candidates.stream()
                    .filter(p -> !tasks.findByPlanAndDate(p.id(), today).isEmpty())
                    .toList();
            if (due.size() == 1) return due.get(0);
            if (!due.isEmpty()) candidates = due;
        }
        if (candidates.size() == 1) return candidates.get(0);
        if (candidates.isEmpty()) throw new IllegalArgumentException("当前没有进行中的学习计划。");
        throw new IllegalArgumentException("请说明计划名称：" + candidates.stream()
                .map(LearningPlanData::name).collect(Collectors.joining("、")));
    }

    private AgentLoopResult ask(LearningPlanData plan, String action, String question) {
        plan = plans.save(plan.withPending(action, question));
        return AgentLoopResult.paused(question,
                plan.id() == 0 ? Map.of() : Map.of("planId", plan.id()));
    }

    private LearningPlanData merge(LearningPlanData plan, Intent intent) {
        String goal = !blank(intent.goal) ? intent.goal.trim() : plan.goal();
        String level = !blank(intent.currentLevel) ? intent.currentLevel.trim() : plan.currentLevel();
        LocalDate deadline = intent.deadline != null ? intent.deadline : plan.deadline();
        Integer dailyMinutes = intent.dailyMinutes != null ? intent.dailyMinutes : plan.dailyMinutes();
        String name = !blank(intent.planName) && plan.id() == 0
                ? intent.planName.trim() : plan.name();
        LocalDateTime now = LocalDateTime.now(clock);
        return plans.save(new LearningPlanData(plan.id(), plan.userId(), name,
                goal, level, plan.startDate(), deadline, dailyMinutes,
                plan.status(), plan.pendingAction(), plan.pendingQuestion(),
                plan.reminderEnabled(), plan.reminderTime(), plan.zoneId(),
                plan.nextReminderAt(), plan.nextWeeklyReviewDate(),
                plan.lastReminderDate(), plan.lastWeeklyReviewDate(),
                plan.lastCheckInDate(), plan.createdAt(), now));
    }

    private void validatePlan(LearningPlanData plan) {
        LocalDate today = today(plan);
        if (plan.deadline() == null || plan.deadline().isBefore(today)
                || plan.deadline().isAfter(today.plusDays(MAX_DAYS))) {
            throw new IllegalArgumentException("截止日期必须在未来180天内。");
        }
        if (plan.dailyMinutes() == null || plan.dailyMinutes() < MIN_MINUTES
                || plan.dailyMinutes() > MAX_MINUTES) {
            throw new IllegalArgumentException("每日学习时间必须在10到480分钟之间。");
        }
    }

    private String planSummary(LearningPlanData plan) {
        List<LearningTaskData> next = tasks.findByPlanIdAndTaskDateBetween(
                plan.id(), today(plan), today(plan).plusDays(6));
        return "  学习计划：" + plan.name() + "\n目标：" + plan.goal()
                + "\n截止：" + plan.deadline() + "\n每天：" + plan.dailyMinutes()
                + "分钟\n未来七天：\n" + formatTasks(next);
    }

    private String formatTasks(List<LearningTaskData> values) {
        if (values.isEmpty()) return "暂无任务";
        return values.stream().map(t -> t.date() + "｜" + t.title()
                        + "（" + t.estimatedMinutes() + "分钟）")
                .collect(Collectors.joining("\n"));
    }

    private String uniqueName(String userId, String candidate) {
        String base = candidate.trim().replaceAll("[\\r\\n]", " ");
        if (base.length() > 30) base = base.substring(0, 30);
        String name = base;
        int suffix = 2;
        while (findOpen(userId, name).isPresent()) name = base + "-" + suffix++;
        return name;
    }

    private Instant nextOccurrence(LearningPlanData plan, LocalTime time) {
        ZoneId zone = ZoneId.of(plan.zoneId());
        ZonedDateTime now = ZonedDateTime.now(clock).withZoneSameInstant(zone);
        ZonedDateTime next = now.toLocalDate().atTime(time).atZone(zone);
        if (!next.isAfter(now)) next = next.plusDays(1);
        return next.toInstant();
    }

    private LocalDate today(LearningPlanData plan) {
        return LocalDate.now(clock.withZone(ZoneId.of(plan.zoneId())));
    }

    private static Integer completionFromText(String text) {
        if (text.matches(".*(全部|都).*(完成|学完).*")
                || text.matches(".*(完成|学完).*(全部|所有).*")) return 100;
        if (text.matches(".*(一半|半).*")) return 50;
        if (text.matches(".*(没学|没有学|未完成|没完成|加班).*")) return 0;
        if (text.matches(".*(完成了|学完了|已完成).*")) return 100;
        return null;
    }

    private static LocalTime extractTime(String text) {
        var matcher = java.util.regex.Pattern.compile(
                "(?<!\\d)([01]?\\d|2[0-3])[:：点时]([0-5]?\\d)?").matcher(text);
        if (!matcher.find()) return null;
        int hour = Integer.parseInt(matcher.group(1));
        int minute = matcher.group(2) == null ? 0 : Integer.parseInt(matcher.group(2));
        return LocalTime.of(hour, minute);
    }

    private static boolean isPositive(String input) {
        return input.matches(".*(确认|同意|可以|好的|好|需要|开启|是的).*");
    }

    private static boolean isNegative(String input) {
        return input.matches(".*(取消|不同意|不要|不需要|不用|否).*");
    }

    private static String requiredAttribute(AgentLoopContext context, String name) {
        return context.attribute(name, String.class).filter(s -> !s.isBlank())
                .orElseThrow(() -> new IllegalArgumentException("缺少可信会话标识"));
    }

    private static boolean blank(String value) { return value == null || value.isBlank(); }

    private static String firstNonBlank(String... values) {
        for (String value : values) if (!blank(value)) return value;
        return "学习计划";
    }

    private static String text(JsonNode node, String field, String fallback) {
        String value = node.path(field).asText(fallback);
        return value == null ? fallback : value.trim();
    }

    private static String nullableText(JsonNode node, String field, String fallback) {
        JsonNode value = node.get(field);
        return value == null || value.isNull() || value.asText().isBlank()
                ? fallback : value.asText().trim();
    }

    private static Integer nullableInt(JsonNode node, String field) {
        JsonNode value = node.get(field);
        return value == null || value.isNull() || !value.canConvertToInt()
                ? null : value.asInt();
    }

    private static LocalDate nullableDate(JsonNode node, String field) {
        String value = nullableText(node, field, null);
        if (value == null) return null;
        try { return LocalDate.parse(value); }
        catch (DateTimeException e) { return null; }
    }

    private record Intent(String action, String planName, String goal, String currentLevel,
                          LocalDate deadline, Integer dailyMinutes, Integer completionPercent) {}
}
