package com.macroblocks.client.storage;

import com.macroblocks.MacroBlocks;
import com.macroblocks.core.json.JsonParser;
import com.macroblocks.core.json.JsonValue;
import com.macroblocks.core.json.JsonWriter;
import com.macroblocks.core.runtime.ExecutionConfig;
import com.macroblocks.core.runtime.LifecycleConfig;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Persistent lifecycle, performance guardrail, and security settings stored in settings.json.
 */
public final class MacroConfig {
    private static final String SETTINGS_FILE = "settings.json";

    private LifecycleConfig.GuiOpenBehavior guiOpenBehavior = LifecycleConfig.GuiOpenBehavior.PAUSE_WORLD_INPUTS;
    private LifecycleConfig.UnfocusedBehavior unfocusedBehavior = LifecycleConfig.UnfocusedBehavior.PAUSE;
    private LifecycleConfig.InputArbitrationPolicy inputArbitrationPolicy = LifecycleConfig.InputArbitrationPolicy.SCRIPT_FIRST;
    private boolean stopOnWorldChangeOrDeath = true;
    private int gasBudgetPerTick = ExecutionConfig.DEFAULT_GAS_BUDGET_PER_TICK;
    private double maxTickDurationMs = 1.5;
    private boolean hudVisible = true;
    private boolean promptSecurityWarnings = true;

    public static MacroConfig loadOrCreate(Path versionedConfigDir) {
        MacroConfig config = new MacroConfig();
        Path file = versionedConfigDir.resolve(SETTINGS_FILE);
        if (!Files.isRegularFile(file)) {
            config.save(versionedConfigDir);
            return config;
        }
        try {
            String raw = Files.readString(file, StandardCharsets.UTF_8);
            JsonValue root = JsonParser.parse(raw);
            if (root.isObject()) {
                if (root.has("guiOpenBehavior") && root.get("guiOpenBehavior").isString()) {
                    config.guiOpenBehavior = LifecycleConfig.GuiOpenBehavior.valueOf(
                            root.get("guiOpenBehavior").asString());
                }
                if (root.has("unfocusedBehavior") && root.get("unfocusedBehavior").isString()) {
                    config.unfocusedBehavior = LifecycleConfig.UnfocusedBehavior.valueOf(
                            root.get("unfocusedBehavior").asString());
                }
                if (root.has("inputArbitrationPolicy") && root.get("inputArbitrationPolicy").isString()) {
                    config.inputArbitrationPolicy = LifecycleConfig.InputArbitrationPolicy.valueOf(
                            root.get("inputArbitrationPolicy").asString());
                }
                if (root.has("stopOnWorldChangeOrDeath") && root.get("stopOnWorldChangeOrDeath").isBoolean()) {
                    config.stopOnWorldChangeOrDeath = root.get("stopOnWorldChangeOrDeath").asBoolean();
                }
                if (root.has("gasBudgetPerTick") && root.get("gasBudgetPerTick").isNumber()) {
                    config.setGasBudgetPerTick(root.get("gasBudgetPerTick").asInt());
                }
                if (root.has("maxTickDurationMs") && root.get("maxTickDurationMs").isNumber()) {
                    config.setMaxTickDurationMs(root.get("maxTickDurationMs").asDouble());
                }
                if (root.has("hudVisible") && root.get("hudVisible").isBoolean()) {
                    config.hudVisible = root.get("hudVisible").asBoolean();
                }
                if (root.has("promptSecurityWarnings") && root.get("promptSecurityWarnings").isBoolean()) {
                    config.promptSecurityWarnings = root.get("promptSecurityWarnings").asBoolean();
                }
            }
        } catch (Exception e) {
            MacroBlocks.LOGGER.warn("Failed to read {}, using defaults", file, e);
        }
        return config;
    }

    public void save(Path versionedConfigDir) {
        try {
            Files.createDirectories(versionedConfigDir);
            Path file = versionedConfigDir.resolve(SETTINGS_FILE);
            JsonWriter w = new JsonWriter();
            w.beginObject();
            w.key("guiOpenBehavior", true).writeString(guiOpenBehavior.name());
            w.key("unfocusedBehavior", false).writeString(unfocusedBehavior.name());
            w.key("inputArbitrationPolicy", false).writeString(inputArbitrationPolicy.name());
            w.key("stopOnWorldChangeOrDeath", false).writeBoolean(stopOnWorldChangeOrDeath);
            w.key("gasBudgetPerTick", false).writeInt(gasBudgetPerTick);
            w.key("maxTickDurationMs", false).writeNumber(maxTickDurationMs);
            w.key("hudVisible", false).writeBoolean(hudVisible);
            w.key("promptSecurityWarnings", false).writeBoolean(promptSecurityWarnings);
            w.endObject(true);
            Files.writeString(file, w.toString() + "\n", StandardCharsets.UTF_8);
        } catch (IOException e) {
            MacroBlocks.LOGGER.error("Failed to save MacroBlocks settings", e);
        }
    }

    public ExecutionConfig toExecutionConfig() {
        return ExecutionConfig.builder()
                .gasBudgetPerTick(gasBudgetPerTick)
                .maxTickDurationNanos(Math.round(maxTickDurationMs * 1_000_000.0))
                .build();
    }

    public LifecycleConfig toLifecycleConfig() {
        return LifecycleConfig.builder()
                .guiOpenBehavior(guiOpenBehavior)
                .unfocusedBehavior(unfocusedBehavior)
                .inputArbitrationPolicy(inputArbitrationPolicy)
                .stopOnWorldChangeOrDeath(stopOnWorldChangeOrDeath)
                .build();
    }

    public LifecycleConfig.GuiOpenBehavior getGuiOpenBehavior() {
        return guiOpenBehavior;
    }

    public void setGuiOpenBehavior(LifecycleConfig.GuiOpenBehavior guiOpenBehavior) {
        if (guiOpenBehavior != null) {
            this.guiOpenBehavior = guiOpenBehavior;
        }
    }

    public LifecycleConfig.UnfocusedBehavior getUnfocusedBehavior() {
        return unfocusedBehavior;
    }

    public void setUnfocusedBehavior(LifecycleConfig.UnfocusedBehavior unfocusedBehavior) {
        if (unfocusedBehavior != null) {
            this.unfocusedBehavior = unfocusedBehavior;
        }
    }

    public boolean isStopOnWorldChangeOrDeath() {
        return stopOnWorldChangeOrDeath;
    }

    public void setStopOnWorldChangeOrDeath(boolean stopOnWorldChangeOrDeath) {
        this.stopOnWorldChangeOrDeath = stopOnWorldChangeOrDeath;
    }

    public int getGasBudgetPerTick() {
        return gasBudgetPerTick;
    }

    public void setGasBudgetPerTick(int gasBudgetPerTick) {
        this.gasBudgetPerTick = Math.max(20, Math.min(1000, gasBudgetPerTick));
    }

    public double getMaxTickDurationMs() {
        return maxTickDurationMs;
    }

    public void setMaxTickDurationMs(double maxTickDurationMs) {
        this.maxTickDurationMs = Math.max(0.5, Math.min(3.0, maxTickDurationMs));
    }

    public boolean isHudVisible() {
        return hudVisible;
    }

    public void setHudVisible(boolean hudVisible) {
        this.hudVisible = hudVisible;
    }

    public boolean isPromptSecurityWarnings() {
        return promptSecurityWarnings;
    }

    public void setPromptSecurityWarnings(boolean promptSecurityWarnings) {
        this.promptSecurityWarnings = promptSecurityWarnings;
    }

    public LifecycleConfig.InputArbitrationPolicy getInputArbitrationPolicy() {
        return inputArbitrationPolicy;
    }

    public void setInputArbitrationPolicy(LifecycleConfig.InputArbitrationPolicy inputArbitrationPolicy) {
        if (inputArbitrationPolicy != null) {
            this.inputArbitrationPolicy = inputArbitrationPolicy;
        }
    }
}
