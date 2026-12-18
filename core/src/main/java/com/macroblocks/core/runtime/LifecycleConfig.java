package com.macroblocks.core.runtime;

/**
 * User-configurable lifecycle policies for GUI open, focus loss, and world/death events.
 */
public final class LifecycleConfig {
    public enum GuiOpenBehavior {
        PAUSE_WORLD_INPUTS,
        PAUSE_ALL,
        CONTINUE
    }

    public enum UnfocusedBehavior {
        PAUSE,
        PAUSE_WORLD_INPUTS,
        CONTINUE
    }

    private final GuiOpenBehavior guiOpenBehavior;
    private final UnfocusedBehavior unfocusedBehavior;
    private final boolean stopOnWorldChangeOrDeath;

    private LifecycleConfig(Builder builder) {
        this.guiOpenBehavior = builder.guiOpenBehavior;
        this.unfocusedBehavior = builder.unfocusedBehavior;
        this.stopOnWorldChangeOrDeath = builder.stopOnWorldChangeOrDeath;
    }

    public static LifecycleConfig defaults() {
        return builder().build();
    }

    public static Builder builder() {
        return new Builder();
    }

    public GuiOpenBehavior getGuiOpenBehavior() {
        return guiOpenBehavior;
    }

    public UnfocusedBehavior getUnfocusedBehavior() {
        return unfocusedBehavior;
    }

    public boolean isStopOnWorldChangeOrDeath() {
        return stopOnWorldChangeOrDeath;
    }

    public static final class Builder {
        private GuiOpenBehavior guiOpenBehavior = GuiOpenBehavior.PAUSE_WORLD_INPUTS;
        private UnfocusedBehavior unfocusedBehavior = UnfocusedBehavior.PAUSE;
        private boolean stopOnWorldChangeOrDeath = true;

        private Builder() {
        }

        public Builder guiOpenBehavior(GuiOpenBehavior guiOpenBehavior) {
            this.guiOpenBehavior = guiOpenBehavior == null ? GuiOpenBehavior.PAUSE_WORLD_INPUTS : guiOpenBehavior;
            return this;
        }

        public Builder unfocusedBehavior(UnfocusedBehavior unfocusedBehavior) {
            this.unfocusedBehavior = unfocusedBehavior == null ? UnfocusedBehavior.PAUSE : unfocusedBehavior;
            return this;
        }

        public Builder stopOnWorldChangeOrDeath(boolean stopOnWorldChangeOrDeath) {
            this.stopOnWorldChangeOrDeath = stopOnWorldChangeOrDeath;
            return this;
        }

        public LifecycleConfig build() {
            return new LifecycleConfig(this);
        }
    }
}
