package com.youkeda.assistant.platform.agent.workflow.contract;

/**
 * 一个可独立开发和注册的 Agent Loop。
 *
 * <p>每个实现应放在 {@code agentloop.<loop_name>} 子包中，并注册为 Spring Bean。
 * 注册表会自动发现实现，无需维护集中式分支代码。</p>
 */
@Deprecated
public interface AgentLoop {

    /**
     * 全局唯一标识，建议使用小写下划线格式，例如 {@code daily_briefing}。
     */
    String id();

    /**
     * 判断本 Loop 是否能处理给定的用户消息。
     *
     * <p>默认返回 {@code false}。需要被消息路由的 Loop 应覆写此方法，
     * 基于关键词或正则做快速判断。</p>
     */
    default boolean supports(String text) {
        return false;
    }

    /**
     * 执行一次 Agent Loop。
     */
    AgentLoopResult execute(AgentLoopContext context);

    /**
     * 是否有未完成的会话（多轮等待用户回复）。
     * 路由层用这个方法在匹配不到 supports 时把消息发给正确的 loop。
     */
    default boolean hasPendingSession(String conversationKey) {
        return false;
    }
}
