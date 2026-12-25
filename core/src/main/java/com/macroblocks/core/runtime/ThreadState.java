package com.macroblocks.core.runtime;

/**
 * Execution lifecycle states of a coroutine thread.
 */
public enum ThreadState {
    RUNNING,
    YIELDED,
    WAITING_TICKS,
    WAITING_CONDITION,
    HOLDING_KEY,
    STOPPED,
    ERROR
}
