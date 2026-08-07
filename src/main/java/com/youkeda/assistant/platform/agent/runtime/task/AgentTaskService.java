package com.youkeda.assistant.platform.agent.runtime.task;

import com.youkeda.assistant.platform.agent.trace.AgentTraceService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * 管理 Agent 任务生命周期、检查点和终止边界。
 */
@Service
public class AgentTaskService {

    private static final Set<AgentTask.Status> ACTIVE_STATUSES = Set.of(
            AgentTask.Status.RUNNING,
            AgentTask.Status.PAUSED,
            AgentTask.Status.WAITING_HUMAN);

    private final AgentTaskRepository repository;
    private final AgentTraceService traceService;
    private final Clock clock;

    @Autowired
    AgentTaskService(AgentTaskRepository repository, AgentTraceService traceService) {
        this(repository, traceService, Clock.systemUTC());
    }

    AgentTaskService(
            AgentTaskRepository repository,
            AgentTraceService traceService,
            Clock clock) {
        this.repository = repository;
        this.traceService = traceService;
        this.clock = clock;
    }

    @Transactional
    public AgentTask create(
            String loopId,
            String goal,
            AgentTaskPolicy policy,
            String checkpoint) {
        return create(loopId, goal, null, policy, checkpoint);
    }

    @Transactional
    public AgentTask createGraphTask(
            String graphId,
            String goal,
            String correlationKey,
            AgentTaskPolicy policy,
            String startNode,
            String checkpoint) {
        Instant now = clock.instant();
        AgentTask task = AgentTask.create(
                requireText(graphId, "graphId 不能为空", 80),
                requireText(goal, "任务目标不能为空", 1000),
                optionalText(correlationKey, 300),
                Objects.requireNonNull(policy, "任务策略不能为空"),
                requireText(startNode, "startNode 不能为空", 100),
                checkpoint,
                now);
        AgentTask saved = repository.save(task);
        traceService.append(saved.getId(), 0, AgentTraceService.EventType.STARTED,
                "状态图任务已创建", "开始执行", "进入节点 " + startNode, "任务运行中");
        return saved;
    }

    @Transactional
    public AgentTask create(
            String loopId,
            String goal,
            String correlationKey,
            AgentTaskPolicy policy,
            String checkpoint) {
        Instant now = clock.instant();
        AgentTask task = AgentTask.create(
                requireText(loopId, "loopId 不能为空", 80),
                requireText(goal, "任务目标不能为空", 1000),
                optionalText(correlationKey, 300),
                Objects.requireNonNull(policy, "任务策略不能为空"),
                checkpoint,
                now);
        AgentTask saved = repository.save(task);
        traceService.append(saved.getId(), 0, AgentTraceService.EventType.STARTED,
                "任务已创建", "开始执行", "初始化任务边界与检查点", "任务运行中");
        return saved;
    }

    @Transactional(readOnly = true)
    public Optional<AgentTask> find(String taskId) {
        if (taskId == null || taskId.isBlank()) {
            return Optional.empty();
        }
        return repository.findById(taskId.trim());
    }

    @Transactional(readOnly = true)
    public Optional<AgentTask> findActive(String loopId, String correlationKey) {
        String normalizedLoopId = requireText(loopId, "loopId 不能为空", 80);
        String normalizedCorrelationKey = requireText(
                correlationKey, "correlationKey 不能为空", 300);
        return repository.findFirstByLoopIdAndCorrelationKeyAndStatusInOrderByUpdatedAtDesc(
                normalizedLoopId, normalizedCorrelationKey, ACTIVE_STATUSES);
    }

    @Transactional
    public AgentTask advance(String taskId, long tokenCost, String checkpoint) {
        AgentTask task = requireTask(taskId);
        return advance(task, tokenCost, task.getCurrentNode(), checkpoint);
    }

    @Transactional
    public AgentTask advanceGraph(
            String taskId,
            long tokenCost,
            String currentNode,
            String checkpoint) {
        AgentTask task = requireTask(taskId);
        if (tokenCost < 0) {
            throw new IllegalArgumentException("Token 消耗不能为负数");
        }
        requireRunning(task);
        task.advance(tokenCost,
                requireText(currentNode, "currentNode 不能为空", 100),
                checkpoint,
                clock.instant());
        AgentTask saved = repository.save(task);
        traceService.append(saved.getId(), saved.getCurrentStep(),
                AgentTraceService.EventType.STEP,
                "图节点执行完成，消耗 Token " + tokenCost,
                "沿条件边继续执行",
                "保存节点 " + currentNode + " 的检查点",
                "累计步骤 " + saved.getCurrentStep());
        return saved;
    }

    private AgentTask advance(
            AgentTask task,
            long tokenCost,
            String currentNode,
            String checkpoint) {
        if (tokenCost < 0) {
            throw new IllegalArgumentException("Token 消耗不能为负数");
        }
        requireRunning(task);
        Instant now = clock.instant();
        if (!now.isBefore(task.getDeadline())) {
            return stop(task, "任务执行超时", checkpoint, now);
        }

        task.advance(tokenCost, currentNode, checkpoint, now);
        AgentTask saved = repository.save(task);
        traceService.append(saved.getId(), saved.getCurrentStep(),
                AgentTraceService.EventType.STEP,
                "步骤执行完成，消耗 Token " + tokenCost,
                "检查任务终止条件",
                "保存最新检查点",
                "累计步骤 " + saved.getCurrentStep() + "，累计 Token " + saved.getUsedTokens());
        return evaluateLimits(saved, now);
    }

    @Transactional
    public AgentTask complete(String taskId, String outcome, String checkpoint) {
        AgentTask task = requireTask(taskId);
        requireActive(task);
        task.changeStatus(AgentTask.Status.COMPLETED, "目标达成", checkpoint, clock.instant());
        AgentTask saved = repository.save(task);
        traceService.append(saved.getId(), saved.getCurrentStep(),
                AgentTraceService.EventType.COMPLETED,
                "目标已达成", "结束任务", "保存最终检查点", outcome);
        return saved;
    }

    @Transactional
    public AgentTask fail(String taskId, String reason, String checkpoint) {
        AgentTask task = requireTask(taskId);
        requireActive(task);
        return stop(task, requireText(reason, "失败原因不能为空", 1000),
                checkpoint, clock.instant());
    }

    @Transactional
    public AgentTask pause(String taskId, String reason, String checkpoint) {
        return transition(taskId, AgentTask.Status.PAUSED,
                AgentTraceService.EventType.PAUSED, reason, checkpoint, "等待用户恢复");
    }

    @Transactional
    public AgentTask requireHuman(String taskId, String reason, String checkpoint) {
        return transition(taskId, AgentTask.Status.WAITING_HUMAN,
                AgentTraceService.EventType.HUMAN_REQUIRED, reason, checkpoint, "等待人工处理");
    }

    @Transactional
    public AgentTask resume(String taskId) {
        AgentTask task = requireTask(taskId);
        if (task.getStatus() != AgentTask.Status.PAUSED
                && task.getStatus() != AgentTask.Status.WAITING_HUMAN) {
            throw new IllegalStateException("只有暂停或等待人工处理的任务可以恢复");
        }
        Instant now = clock.instant();
        if (!now.isBefore(task.getDeadline())) {
            return stop(task, "恢复时任务已经超时", task.getCheckpoint(), now);
        }
        task.changeStatus(AgentTask.Status.RUNNING, null, task.getCheckpoint(), now);
        AgentTask saved = repository.save(task);
        traceService.append(saved.getId(), saved.getCurrentStep(),
                AgentTraceService.EventType.RESUMED,
                "收到恢复请求", "继续执行", "从检查点恢复", "任务运行中");
        return saved;
    }

    @Transactional
    public AgentTask discard(String taskId, String reason) {
        AgentTask task = requireTask(taskId);
        if (task.getStatus() == AgentTask.Status.DELETED) {
            return task;
        }
        task.changeStatus(AgentTask.Status.DELETED,
                requireText(reason, "删除原因不能为空", 1000), null, clock.instant());
        AgentTask saved = repository.save(task);
        traceService.append(saved.getId(), saved.getCurrentStep(),
                AgentTraceService.EventType.DELETED,
                "收到删除请求", "删除任务检查点", "清空任务状态", saved.getStopReason());
        return saved;
    }

    private AgentTask evaluateLimits(AgentTask task, Instant now) {
        if (task.getCurrentStep() >= task.getMaxSteps()) {
            return stop(task, "达到最大步数", task.getCheckpoint(), now);
        }
        if (task.getUsedTokens() >= task.getTokenBudget()) {
            return stop(task, "Token 预算耗尽", task.getCheckpoint(), now);
        }
        if (!now.isBefore(task.getDeadline())) {
            return stop(task, "任务执行超时", task.getCheckpoint(), now);
        }
        return task;
    }

    private AgentTask transition(
            String taskId,
            AgentTask.Status status,
            AgentTraceService.EventType eventType,
            String reason,
            String checkpoint,
            String outcome) {
        AgentTask task = requireTask(taskId);
        requireRunning(task);
        task.changeStatus(status, requireText(reason, "暂停原因不能为空", 1000),
                checkpoint, clock.instant());
        AgentTask saved = repository.save(task);
        traceService.append(saved.getId(), saved.getCurrentStep(), eventType,
                saved.getStopReason(), "暂停自动执行", "保存当前检查点", outcome);
        return saved;
    }

    private AgentTask stop(AgentTask task, String reason, String checkpoint, Instant now) {
        task.changeStatus(AgentTask.Status.STOPPED, reason, checkpoint, now);
        AgentTask saved = repository.save(task);
        traceService.append(saved.getId(), saved.getCurrentStep(),
                AgentTraceService.EventType.TERMINATED,
                reason, "触发终止条件", "停止后续步骤并保留检查点", reason);
        return saved;
    }

    private AgentTask requireTask(String taskId) {
        String normalizedId = requireText(taskId, "taskId 不能为空", 36);
        return repository.findById(normalizedId)
                .orElseThrow(() -> new IllegalArgumentException("Agent 任务不存在：" + normalizedId));
    }

    private static void requireRunning(AgentTask task) {
        if (task.getStatus() != AgentTask.Status.RUNNING) {
            throw new IllegalStateException("任务当前状态不允许执行下一步：" + task.getStatus());
        }
    }

    private static void requireActive(AgentTask task) {
        if (task.getStatus().isTerminal()) {
            throw new IllegalStateException("任务已经终止：" + task.getStatus());
        }
    }

    private static String requireText(String value, String message, int maxLength) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(message);
        }
        String normalized = value.trim();
        if (normalized.length() > maxLength) {
            throw new IllegalArgumentException(message.replace("不能为空", "长度不能超过 " + maxLength));
        }
        return normalized;
    }

    private static String optionalText(String value, int maxLength) {
        if (value == null || value.isBlank()) {
            return null;
        }
        String normalized = value.trim();
        if (normalized.length() > maxLength) {
            throw new IllegalArgumentException("关联键长度不能超过 " + maxLength);
        }
        return normalized;
    }
}
