package com.macroblocks.core.runtime;

/**
 * Observability metrics returned by each 20Hz scheduler tick.
 */
public final class TickMetrics {
    private final long tickNumber;
    private final int gasUsed;
    private final long durationNanos;
    private final boolean hitGasLimit;
    private final boolean hitTimeLimit;
    private final int activeThreadCount;
    private final int waitingItemCount;
    private final int errorThreadCount;
    private final boolean pausedByLifecycle;

    public TickMetrics(
            long tickNumber,
            int gasUsed,
            long durationNanos,
            boolean hitGasLimit,
            boolean hitTimeLimit,
            int activeThreadCount,
            int waitingItemCount,
            int errorThreadCount,
            boolean pausedByLifecycle
    ) {
        this.tickNumber = tickNumber;
        this.gasUsed = gasUsed;
        this.durationNanos = durationNanos;
        this.hitGasLimit = hitGasLimit;
        this.hitTimeLimit = hitTimeLimit;
        this.activeThreadCount = activeThreadCount;
        this.waitingItemCount = waitingItemCount;
        this.errorThreadCount = errorThreadCount;
        this.pausedByLifecycle = pausedByLifecycle;
    }

    public long getTickNumber() {
        return tickNumber;
    }

    public int getGasUsed() {
        return gasUsed;
    }

    public long getDurationNanos() {
        return durationNanos;
    }

    public double getDurationMillis() {
        return durationNanos / 1_000_000.0;
    }

    public boolean isHitGasLimit() {
        return hitGasLimit;
    }

    public boolean isHitTimeLimit() {
        return hitTimeLimit;
    }

    public int getActiveThreadCount() {
        return activeThreadCount;
    }

    public int getWaitingItemCount() {
        return waitingItemCount;
    }

    public int getErrorThreadCount() {
        return errorThreadCount;
    }

    public boolean isPausedByLifecycle() {
        return pausedByLifecycle;
    }
}
