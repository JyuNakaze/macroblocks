package com.macroblocks.core.ir;

/**
 * Policy when an already-active thread's trigger fires again.
 */
public enum ReentryPolicy {
    TOGGLE,
    RESTART,
    IGNORE,
    PARALLEL
}
