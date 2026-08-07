package com.youkeda.assistant.platform.agent.checkpoint;

/**
 * 将业务状态转换为可持久化检查点。
 */
public interface AgentCheckpointCodec<S> {

    String encode(S state);

    S decode(String checkpoint);
}
