package com.macroblocks.core.runtime;

/**
 * Execution budget and safety limits for the 20Hz coroutine scheduler.
 */
public final class ExecutionConfig {
    public static final int DEFAULT_GAS_BUDGET_PER_TICK = 100;
    public static final long DEFAULT_MAX_TICK_DURATION_NANOS = 1_500_000L;
    public static final long MIN_TICK_DURATION_NANOS = 100_000L;
    public static final long MAX_TICK_DURATION_NANOS = 3_000_000L;
    public static final int DEFAULT_MAX_RECURSION_DEPTH = 64;
    public static final int DEFAULT_LIST_CAPACITY = 1024;
    public static final int DEFAULT_ITEM_POLL_INTERVAL_TICKS = 5;
    public static final int DEFAULT_MAX_PARALLEL_INSTANCES = 16;

    private final int gasBudgetPerTick;
    private final long maxTickDurationNanos;
    private final int maxRecursionDepth;
    private final int defaultListCapacity;
    private final int itemPollIntervalTicks;
    private final int maxParallelInstancesPerThread;

    private ExecutionConfig(Builder builder) {
        this.gasBudgetPerTick = builder.gasBudgetPerTick;
        this.maxTickDurationNanos = builder.maxTickDurationNanos;
        this.maxRecursionDepth = builder.maxRecursionDepth;
        this.defaultListCapacity = builder.defaultListCapacity;
        this.itemPollIntervalTicks = builder.itemPollIntervalTicks;
        this.maxParallelInstancesPerThread = builder.maxParallelInstancesPerThread;
    }

    public static ExecutionConfig defaults() {
        return builder().build();
    }

    public static Builder builder() {
        return new Builder();
    }

    public int getGasBudgetPerTick() {
        return gasBudgetPerTick;
    }

    public long getMaxTickDurationNanos() {
        return maxTickDurationNanos;
    }

    public int getMaxRecursionDepth() {
        return maxRecursionDepth;
    }

    public int getDefaultListCapacity() {
        return defaultListCapacity;
    }

    public int getItemPollIntervalTicks() {
        return itemPollIntervalTicks;
    }

    public int getMaxParallelInstancesPerThread() {
        return maxParallelInstancesPerThread;
    }

    public static final class Builder {
        private int gasBudgetPerTick = DEFAULT_GAS_BUDGET_PER_TICK;
        private long maxTickDurationNanos = DEFAULT_MAX_TICK_DURATION_NANOS;
        private int maxRecursionDepth = DEFAULT_MAX_RECURSION_DEPTH;
        private int defaultListCapacity = DEFAULT_LIST_CAPACITY;
        private int itemPollIntervalTicks = DEFAULT_ITEM_POLL_INTERVAL_TICKS;
        private int maxParallelInstancesPerThread = DEFAULT_MAX_PARALLEL_INSTANCES;

        private Builder() {
        }

        public Builder gasBudgetPerTick(int gasBudgetPerTick) {
            this.gasBudgetPerTick = Math.max(1, gasBudgetPerTick);
            return this;
        }

        public Builder maxTickDurationNanos(long maxTickDurationNanos) {
            if (maxTickDurationNanos < MIN_TICK_DURATION_NANOS) {
                this.maxTickDurationNanos = MIN_TICK_DURATION_NANOS;
            } else if (maxTickDurationNanos > MAX_TICK_DURATION_NANOS) {
                this.maxTickDurationNanos = MAX_TICK_DURATION_NANOS;
            } else {
                this.maxTickDurationNanos = maxTickDurationNanos;
            }
            return this;
        }

        public Builder maxRecursionDepth(int maxRecursionDepth) {
            this.maxRecursionDepth = Math.max(1, maxRecursionDepth);
            return this;
        }

        public Builder defaultListCapacity(int defaultListCapacity) {
            this.defaultListCapacity = Math.max(1, defaultListCapacity);
            return this;
        }

        public Builder itemPollIntervalTicks(int itemPollIntervalTicks) {
            this.itemPollIntervalTicks = Math.max(1, itemPollIntervalTicks);
            return this;
        }

        public Builder maxParallelInstancesPerThread(int maxParallelInstancesPerThread) {
            this.maxParallelInstancesPerThread = Math.max(1, maxParallelInstancesPerThread);
            return this;
        }

        public ExecutionConfig build() {
            return new ExecutionConfig(this);
        }
    }
}
