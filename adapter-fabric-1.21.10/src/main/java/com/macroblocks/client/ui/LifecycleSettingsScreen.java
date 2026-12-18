package com.macroblocks.client.ui;

import com.macroblocks.client.runtime.MacroBlocksRuntime;
import com.macroblocks.client.storage.MacroConfig;
import com.macroblocks.core.runtime.LifecycleConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.Locale;

/**
 * Full lifecycle policies, execution guardrails, and security settings screen.
 */
public final class LifecycleSettingsScreen extends Screen {
    private final Screen parentScreen;
    private final MacroConfig workingCopy;

    private Button guiBehaviorBtn;
    private Button unfocusBehaviorBtn;
    private Button worldStopBtn;
    private Button gasBudgetBtn;
    private Button timeCutoffBtn;
    private Button hudToggleBtn;
    private Button securityToggleBtn;
    private Button clearTrustBtn;

    public LifecycleSettingsScreen(Screen parentScreen) {
        super(Component.literal("MacroBlocks Lifecycle & Guardrail Settings"));
        this.parentScreen = parentScreen;
        MacroConfig current = MacroBlocksRuntime.getInstance().getConfig();
        this.workingCopy = new MacroConfig();
        this.workingCopy.setGuiOpenBehavior(current.getGuiOpenBehavior());
        this.workingCopy.setUnfocusedBehavior(current.getUnfocusedBehavior());
        this.workingCopy.setStopOnWorldChangeOrDeath(current.isStopOnWorldChangeOrDeath());
        this.workingCopy.setGasBudgetPerTick(current.getGasBudgetPerTick());
        this.workingCopy.setMaxTickDurationMs(current.getMaxTickDurationMs());
        this.workingCopy.setHudVisible(current.isHudVisible());
        this.workingCopy.setPromptSecurityWarnings(current.isPromptSecurityWarnings());
    }

    @Override
    protected void init() {
        int centerX = this.width / 2;
        int w = 280;
        int x = centerX - w / 2;
        int y = Math.max(36, this.height / 2 - 108);
        int step = 24;

        guiBehaviorBtn = addRenderableWidget(Button.builder(Component.empty(), btn -> {
            LifecycleConfig.GuiOpenBehavior[] vals = LifecycleConfig.GuiOpenBehavior.values();
            workingCopy.setGuiOpenBehavior(vals[(workingCopy.getGuiOpenBehavior().ordinal() + 1) % vals.length]);
            refreshLabels();
        }).bounds(x, y, w, 20).build());

        unfocusBehaviorBtn = addRenderableWidget(Button.builder(Component.empty(), btn -> {
            LifecycleConfig.UnfocusedBehavior[] vals = LifecycleConfig.UnfocusedBehavior.values();
            workingCopy.setUnfocusedBehavior(vals[(workingCopy.getUnfocusedBehavior().ordinal() + 1) % vals.length]);
            refreshLabels();
        }).bounds(x, y + step, w, 20).build());

        worldStopBtn = addRenderableWidget(Button.builder(Component.empty(), btn -> {
            workingCopy.setStopOnWorldChangeOrDeath(!workingCopy.isStopOnWorldChangeOrDeath());
            refreshLabels();
        }).bounds(x, y + step * 2, w, 20).build());

        gasBudgetBtn = addRenderableWidget(Button.builder(Component.empty(), btn -> {
            int next = workingCopy.getGasBudgetPerTick() + 25;
            if (next > 500) {
                next = 50;
            }
            workingCopy.setGasBudgetPerTick(next);
            refreshLabels();
        }).bounds(x, y + step * 3, w, 20).build());

        timeCutoffBtn = addRenderableWidget(Button.builder(Component.empty(), btn -> {
            double next = workingCopy.getMaxTickDurationMs() + 0.25;
            if (next > 3.01) {
                next = 0.5;
            }
            workingCopy.setMaxTickDurationMs(next);
            refreshLabels();
        }).bounds(x, y + step * 4, w, 20).build());

        hudToggleBtn = addRenderableWidget(Button.builder(Component.empty(), btn -> {
            workingCopy.setHudVisible(!workingCopy.isHudVisible());
            refreshLabels();
        }).bounds(x, y + step * 5, w, 20).build());

        securityToggleBtn = addRenderableWidget(Button.builder(Component.empty(), btn -> {
            workingCopy.setPromptSecurityWarnings(!workingCopy.isPromptSecurityWarnings());
            refreshLabels();
        }).bounds(x, y + step * 6, w, 20).build());

        clearTrustBtn = addRenderableWidget(Button.builder(Component.empty(), btn -> {
            MacroBlocksRuntime.getInstance().getTrustedStore().clearAll();
            refreshLabels();
        }).bounds(x, y + step * 7, w, 20).build());

        addRenderableWidget(Button.builder(Component.literal("Cancel"), btn ->
                Minecraft.getInstance().setScreen(parentScreen)
        ).bounds(x, y + step * 8 + 6, 134, 20).build());

        addRenderableWidget(Button.builder(Component.literal("Save & Apply"), btn -> {
            MacroBlocksRuntime.getInstance().applyConfig(workingCopy);
            Minecraft.getInstance().setScreen(parentScreen);
        }).bounds(x + 146, y + step * 8 + 6, 134, 20).build());

        refreshLabels();
    }

    private void refreshLabels() {
        guiBehaviorBtn.setMessage(Component.literal("GUI / Chat Open: " + workingCopy.getGuiOpenBehavior().name()));
        unfocusBehaviorBtn.setMessage(Component.literal("Window Unfocused: " + workingCopy.getUnfocusedBehavior().name()));
        worldStopBtn.setMessage(Component.literal("Stop on World Leave / Death: " + (workingCopy.isStopOnWorldChangeOrDeath() ? "ON" : "OFF")));
        gasBudgetBtn.setMessage(Component.literal("Gas Budget / Tick: " + workingCopy.getGasBudgetPerTick()));
        timeCutoffBtn.setMessage(Component.literal(String.format(Locale.ROOT, "Time Cutoff / Tick: %.2f ms", workingCopy.getMaxTickDurationMs())));
        hudToggleBtn.setMessage(Component.literal("Debug HUD Visible: " + (workingCopy.isHudVisible() ? "ON" : "OFF")));
        securityToggleBtn.setMessage(Component.literal("External Script Warnings: " + (workingCopy.isPromptSecurityWarnings() ? "ON" : "OFF")));
        int trustedCount = MacroBlocksRuntime.getInstance().getTrustedStore().size();
        clearTrustBtn.setMessage(Component.literal("Clear Trusted Script Hashes (" + trustedCount + ")"));
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        graphics.fill(0, 0, this.width, this.height, 0xBB0B1120);
        graphics.drawCenteredString(this.font, this.title, this.width / 2, Math.max(14, this.height / 2 - 130), 0xFFF8FAFC);
        super.render(graphics, mouseX, mouseY, partialTick);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
