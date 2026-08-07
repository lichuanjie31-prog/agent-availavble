package com.youkeda.assistant.feature.briefing.graph;

import com.youkeda.assistant.platform.agent.workflow.contract.AgentLoop;
import com.youkeda.assistant.platform.agent.workflow.contract.AgentLoopContext;
import com.youkeda.assistant.platform.agent.workflow.contract.AgentLoopResult;
import com.youkeda.assistant.platform.agent.workflow.contract.AgentRunResult;
import com.youkeda.assistant.feature.briefing.collection.BriefingCollector;
import com.youkeda.assistant.feature.briefing.tool.BriefingDeliveryPort;
import com.youkeda.assistant.feature.briefing.core.BriefingExecutionSupport;
import com.youkeda.assistant.feature.briefing.core.BriefingGenerator;
import com.youkeda.assistant.feature.briefing.domain.BriefingState;
import com.youkeda.assistant.platform.agent.workflow.graph.AgentGraph;
import com.youkeda.assistant.platform.agent.workflow.engine.AgentGraphRunner;
import dev.langchain4j.model.chat.ChatLanguageModel;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 智能简报 AgentLoop — LLM 驱动多轮澄清 + Graph 执行 + 降级处理。
 *
 * <p>职责：
 * <ol>
 *   <li>补全：LLM 驱动多轮对话，收集主题和关注重点</li>
 *   <li>执行：运行 BriefingGraph（ReAct 搜索 → 生成 → 审核 → 发送）</li>
 *   <li>降级：执行失败时返回友好提示</li>
 * </ol>
 */
@Component
public final class SmartBriefingAgentLoop implements AgentLoop {

    public static final String ID = BriefingGraphDefinition.ID;
    public static final String CONVERSATION_KEY = "conversationKey";

    private static final Duration DEFAULT_SEARCH_TIMEOUT = Duration.ofSeconds(15);
    private static final Duration DEFAULT_MODEL_TIMEOUT = Duration.ofSeconds(60);
    private static final Logger log = LoggerFactory.getLogger(SmartBriefingAgentLoop.class);

    private final AgentGraph<BriefingState> graph;
    private final AgentGraphRunner runner;
    private final BriefingDeliveryPort delivery;
    private final ChatLanguageModel chatModel;

    /** 多轮对话状态缓存 key=conversationKey */
    private final ConcurrentHashMap<String, CachedRun> stateCache = new ConcurrentHashMap<>();

    @Autowired
    public SmartBriefingAgentLoop(
            BriefingCollector collector,
            BriefingGenerator generator,
            BriefingDeliveryPort delivery,
            AgentGraphRunner runner,
            ChatLanguageModel chatModel) {
        this.delivery = Objects.requireNonNull(delivery, "delivery must not be null");
        this.chatModel = Objects.requireNonNull(chatModel, "chatModel must not be null");
        graph = BriefingGraphDefinition.create(collector, generator, chatModel);
        this.runner = Objects.requireNonNull(runner, "runner must not be null");
    }

    // 测试用 — 无需 Spring Bean 注入
    public SmartBriefingAgentLoop(
            BriefingCollector.NewsQuery newsQuery,
            BriefingCollector.WebQuery webQuery,
            ChatLanguageModel model,
            BriefingDeliveryPort delivery) {
        this(newsQuery, webQuery, model, delivery,
                DEFAULT_SEARCH_TIMEOUT, DEFAULT_MODEL_TIMEOUT);
    }

    // 测试用 — 完整参数
    public SmartBriefingAgentLoop(
            BriefingCollector.NewsQuery newsQuery,
            BriefingCollector.WebQuery webQuery,
            ChatLanguageModel model,
            BriefingDeliveryPort delivery,
            Duration searchTimeout,
            Duration modelTimeout) {
        this(new BriefingCollector(newsQuery, webQuery, searchTimeout),
                new BriefingGenerator(model, modelTimeout),
                delivery,
                new AgentGraphRunner(),
                model);
    }

    @Override
    public String id() {
        return ID;
    }

    @Override
    public boolean hasPendingSession(String conversationKey) {
        return conversationKey != null && stateCache.containsKey(conversationKey);
    }

    @Override
    public boolean supports(String text) {
        if (text == null) return false;
        return containsAny(text, "简报", "今日新闻", "新闻摘要", "每日简报", "新闻汇总",
                "帮我做个简报", "帮我做个智能简报");
    }

    private static boolean containsAny(String text, String... keywords) {
        for (String kw : keywords) {
            if (text.contains(kw)) return true;
        }
        return false;
    }

    @Override
    public AgentLoopResult execute(AgentLoopContext context) {
        String input = context.input();
        String convKey = context.attribute(CONVERSATION_KEY, String.class).orElse("");

        if (convKey.isBlank()) {
            return AgentLoopResult.failed("智能简报暂时不可用：缺少会话标识。");
        }

        try {
            CachedRun cached = stateCache.get(convKey);
            AgentRunResult<BriefingState> result;

            if (cached != null) {
                // 多轮恢复 — 用缓存的状态继续
                log.info("简报多轮恢复: convKey={}, node={}", convKey, cached.nodeId());
                BriefingState restored = cached.state();
                result = runner.resume(
                        graph, cached.taskId(),
                        com.youkeda.assistant.platform.agent.workflow.contract.AgentEvent.userMessage(
                                convKey, input, context.attributes()),
                        restored, cached.nodeId(),
                        cached.steps(), cached.tokens());
            } else {
                // 首次执行 — 从 context 中提取 topics（测试或预分类场景）
                log.info("简报首次执行: convKey={}", convKey);
                List<String> topics = extractTopics(context);
                String focus = context.attribute("focus", String.class).orElse("");
                int maxNewsPerTopic = context.attribute("maxNewsPerTopic", Integer.class).orElse(5);
                BriefingState initial = new BriefingState(
                        input, convKey, topics, maxNewsPerTopic,
                        Map.of(), java.util.List.of(), "", 0, 0,
                        input, "", focus);
                result = runner.run(
                        graph,
                        UUID.randomUUID().toString(),
                        com.youkeda.assistant.platform.agent.workflow.contract.AgentEvent.userMessage(
                                convKey, input, context.attributes()),
                        initial);
            }

            return switch (result.directive()) {
                case COMPLETE -> {
                    stateCache.remove(convKey);
                    String output = result.output();
                    if (output != null && !output.isBlank()) {
                        try {
                            delivery.deliver(convKey, output);
                            // 已通过 router 发送，路由层不用再回复
                            yield AgentLoopResult.completedNoReply(output);
                        } catch (Exception e) {
                            String reason = BriefingExecutionSupport.safe(e.getMessage());
                            log.error("简报发送失败: {}", reason);
                            yield AgentLoopResult.failed("智能简报执行失败：" + reason);
                        }
                    }
                    yield AgentLoopResult.completed(output);
                }
                case WAIT_INPUT -> {
                    stateCache.put(convKey, new CachedRun(
                            result.state(), result.currentNode(),
                            result.executedSteps(), result.usedTokens(),
                            cached != null ? cached.taskId() : UUID.randomUUID().toString()));
                    yield AgentLoopResult.paused(result.output(), Map.of());
                }
                case FAIL -> {
                    stateCache.remove(convKey);
                    String msg = cleanRuntimeFailure(result.output());
                    yield AgentLoopResult.failed("智能简报执行失败：" + msg);
                }
                default -> {
                    stateCache.remove(convKey);
                    yield AgentLoopResult.failed("智能简报执行异常");
                }
            };
        } catch (Exception error) {
            stateCache.remove(convKey);
            String reason = BriefingExecutionSupport.safe(error.getMessage());
            log.error("智能简报执行失败: reason={}", reason, error);
            return AgentLoopResult.failed("智能简报执行失败：" + reason);
        }
    }

    /** 从 context 中提取 topics，与 BriefingRequest.topics() 保持一致的解析格式。 */
    @SuppressWarnings("unchecked")
    private static List<String> extractTopics(AgentLoopContext context) {
        Object raw = context.attribute("topics", Object.class).orElse(null);
        if (raw instanceof String text) {
            return java.util.Arrays.stream(text.split("[,，、;；]|和|与|及"))
                    .map(String::trim).filter(s -> !s.isEmpty()).toList();
        }
        if (raw instanceof List<?> list) {
            return list.stream()
                    .filter(String.class::isInstance).map(String.class::cast)
                    .toList();
        }
        return List.of();
    }

    private static String cleanRuntimeFailure(String value) {
        String safe = BriefingExecutionSupport.safe(value);
        String prefix = "node execution failed: ";
        return safe.startsWith(prefix) ? safe.substring(prefix.length()) : safe;
    }

    /** 多轮恢复所需的状态快照 */
    private record CachedRun(
            BriefingState state,
            String nodeId,
            int steps,
            long tokens,
            String taskId) {}
}
