package com.youkeda.assistant.feature.learning.domain.material;

public final class CourseMaterialRetryPolicy {
    private final int maxRetries;

    public CourseMaterialRetryPolicy(int maxRetries) {
        if (maxRetries < 1) throw new IllegalArgumentException("maxRetries must be at least 1");
        this.maxRetries = maxRetries;
    }

    public boolean canRetry(int retryCount) {
        if (retryCount < 0) throw new IllegalArgumentException("retryCount must not be negative");
        return retryCount < maxRetries;
    }

    public int nextRetryCount(int retryCount) {
        if (!canRetry(retryCount)) throw new IllegalStateException("retry limit has been reached");
        return retryCount + 1;
    }
}
