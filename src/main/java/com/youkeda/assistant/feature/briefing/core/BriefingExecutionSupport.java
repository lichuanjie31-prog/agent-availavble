package com.youkeda.assistant.feature.briefing.core;

import java.time.Duration;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

/**
 * 智能简报执行过程共用的超时、耗时和错误信息工具。
 */
public final class BriefingExecutionSupport {

    private BriefingExecutionSupport() {
    }

    public static String safe(String value) {
        return value == null || value.isBlank() ? "未返回错误信息" : value;
    }

    public static Duration requirePositive(Duration value, String name) {
        if (value == null || value.isZero() || value.isNegative()) {
            throw new IllegalArgumentException(name + "必须大于 0");
        }
        return value;
    }

    public static long elapsedMillis(long startedAt) {
        return TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startedAt);
    }

    public static boolean isTimeout(Throwable error) {
        return error instanceof IllegalStateException
                && error.getCause() instanceof TimeoutException;
    }

    public static <T> T withTimeout(String step, Duration timeout, Callable<T> task) {
        ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor();
        try {
            return executor.submit(task).get(timeout.toMillis(), TimeUnit.MILLISECONDS);
        } catch (TimeoutException error) {
            throw new IllegalStateException(step + "超过 " + formatTimeout(timeout), error);
        } catch (InterruptedException error) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(step + "被中断", error);
        } catch (ExecutionException error) {
            Throwable cause = error.getCause();
            if (cause instanceof RuntimeException runtimeException) {
                throw runtimeException;
            }
            throw new IllegalStateException(step + "执行失败", cause);
        } finally {
            executor.shutdownNow();
        }
    }

    private static String formatTimeout(Duration timeout) {
        if (timeout.toMillis() < 1_000) {
            return timeout.toMillis() + " 毫秒";
        }
        return timeout.toSeconds() + " 秒";
    }

}
