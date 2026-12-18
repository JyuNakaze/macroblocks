package com.macroblocks.core.runtime;

/**
 * Immutable thread status snapshot for HUD and diagnostics.
 */
public final class ThreadSnapshot {
    private final String instanceId;
    private final String threadDefId;
    private final String threadName;
    private final int priority;
    private final ThreadState state;
    private final String currentBlockId;
    private final String waitingItemId;
    private final String errorMessage;
    private final int callDepth;

    public ThreadSnapshot(
            String instanceId,
            String threadDefId,
            String threadName,
            int priority,
            ThreadState state,
            String currentBlockId,
            String waitingItemId,
            String errorMessage,
            int callDepth
    ) {
        this.instanceId = instanceId;
        this.threadDefId = threadDefId;
        this.threadName = threadName;
        this.priority = priority;
        this.state = state;
        this.currentBlockId = currentBlockId;
        this.waitingItemId = waitingItemId;
        this.errorMessage = errorMessage;
        this.callDepth = callDepth;
    }

    public String getInstanceId() {
        return instanceId;
    }

    public String getThreadDefId() {
        return threadDefId;
    }

    public String getThreadName() {
        return threadName;
    }

    public int getPriority() {
        return priority;
    }

    public ThreadState getState() {
        return state;
    }

    public String getCurrentBlockId() {
        return currentBlockId;
    }

    public String getWaitingItemId() {
        return waitingItemId;
    }

    public String getErrorMessage() {
        return errorMessage;
    }

    public int getCallDepth() {
        return callDepth;
    }
}
