package com.youkeda.assistant.platform.agent.runtime.concurrency;

import org.springframework.stereotype.Component;

import java.util.concurrent.locks.ReentrantLock;

/**
 * 用户级并发隔离
 *
 * 同一用户的消息串行执行，防止对话历史交错和 ChatMemory 状态不一致。
 */
@Component
public class UserConcurrencyGuard {

    private static final int STRIPE_COUNT = 256;
    private final ReentrantLock[] locks = new ReentrantLock[STRIPE_COUNT];

    public UserConcurrencyGuard() {
        for (int i = 0; i < locks.length; i++) locks[i] = new ReentrantLock();
    }

    /**
     * 按 userId 串行执行任务
     */
    public void runSerialized(String userId, Runnable task) {
        ReentrantLock lock = locks[(userId.hashCode() & Integer.MAX_VALUE) % locks.length];
        lock.lock();
        try {
            task.run();
        } finally {
            lock.unlock();
        }
    }
}
