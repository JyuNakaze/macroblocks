package com.macroblocks.core.ir;

/**
 * Hat block trigger configuration for a thread.
 */
public final class OnStartConfig {
    private final TriggerType triggerType;
    private final String hotkey;
    private final String messageName;
    private final ExprNode condition;
    private final ReentryPolicy reentryPolicy;
    private final int priority;

    public OnStartConfig(
            TriggerType triggerType,
            String hotkey,
            String messageName,
            ExprNode condition,
            ReentryPolicy reentryPolicy,
            int priority
    ) {
        this.triggerType = triggerType;
        this.hotkey = hotkey;
        this.messageName = messageName;
        this.condition = condition;
        this.reentryPolicy = reentryPolicy == null ? ReentryPolicy.IGNORE : reentryPolicy;
        this.priority = priority;
    }

    public TriggerType getTriggerType() {
        return triggerType;
    }

    public String getHotkey() {
        return hotkey;
    }

    public String getMessageName() {
        return messageName;
    }

    public ExprNode getCondition() {
        return condition;
    }

    public ReentryPolicy getReentryPolicy() {
        return reentryPolicy;
    }

    public int getPriority() {
        return priority;
    }
}
