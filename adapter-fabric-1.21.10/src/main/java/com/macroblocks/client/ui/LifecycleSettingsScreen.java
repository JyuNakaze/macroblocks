package com.macroblocks.client.ui;

import com.macroblocks.client.MacroBlocksClient;
import com.macroblocks.client.runtime.MacroBlocksRuntime;
import com.macroblocks.client.storage.MacroConfig;
import com.macroblocks.core.runtime.LifecycleConfig;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.ChatFormatting;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Full Chinese settings screen with lifecycle/guardrail options and built-in keybinding editor.
 * Safe to open from Mod Menu (title screen), MacroEditorScreen, or /macroblocks settings.
 */
public final class LifecycleSettingsScreen extends Screen {
    private enum Tab {
        GENERAL,
        KEYBINDS
    }

    private static final class KeybindEntry {
        final KeyMapping mapping;
        final String title;
        final String description;
        Button captureButton;
        Button resetButton;

        KeybindEntry(KeyMapping mapping, String title, String description) {
            this.mapping = mapping;
            this.title = title;
            this.description = description;
        }
    }

    private static final class SettingHint {
        final Button button;
        final String hint;

        SettingHint(Button button, String hint) {
            this.button = button;
            this.hint = hint;
        }
    }

    private final Screen parentScreen;
    private final MacroConfig workingCopy;
    private final Map<KeyMapping, InputConstants.Key> workingKeys = new LinkedHashMap<>();
    private final List<KeybindEntry> keybindEntries = new ArrayList<>();
    private final List<SettingHint> settingHints = new ArrayList<>();

    private Tab activeTab = Tab.GENERAL;
    private KeyMapping listeningTarget;

    private Button generalTabBtn;
    private Button keybindsTabBtn;

    private Button guiBehaviorBtn;
    private Button unfocusBehaviorBtn;
    private Button arbitrationPolicyBtn;
    private Button worldStopBtn;
    private Button gasBudgetBtn;
    private Button timeCutoffBtn;
    private Button hudToggleBtn;
    private Button securityToggleBtn;
    private Button clearTrustBtn;
    private Button resetAllKeysBtn;

    private int keybindListTop;
    private int keybindRowStep;
    private int keybindRowLeft;
    private int keybindRowWidth;
    private int bottomBarY;

    public LifecycleSettingsScreen(Screen parentScreen) {
        super(Component.literal("MacroBlocks 设置"));
        this.parentScreen = parentScreen;

        MacroConfig current = MacroBlocksRuntime.getInstance().getConfig();
        this.workingCopy = new MacroConfig();
        this.workingCopy.setGuiOpenBehavior(current.getGuiOpenBehavior());
        this.workingCopy.setUnfocusedBehavior(current.getUnfocusedBehavior());
        this.workingCopy.setInputArbitrationPolicy(current.getInputArbitrationPolicy());
        this.workingCopy.setStopOnWorldChangeOrDeath(current.isStopOnWorldChangeOrDeath());
        this.workingCopy.setGasBudgetPerTick(current.getGasBudgetPerTick());
        this.workingCopy.setMaxTickDurationMs(current.getMaxTickDurationMs());
        this.workingCopy.setHudVisible(current.isHudVisible());
        this.workingCopy.setPromptSecurityWarnings(current.isPromptSecurityWarnings());

        registerKeybind(
                MacroBlocksClient.getKillSwitchKey(),
                "紧急停止所有脚本",
                "任意界面下立即终止全部运行中线程并释放按键"
        );
        registerKeybind(
                MacroBlocksClient.getToggleHudKey(),
                "切换调试 HUD",
                "显示或隐藏左上角脚本状态与 display 面板"
        );
        registerKeybind(
                MacroBlocksClient.getOpenEditorKey(),
                "打开指令编辑器",
                "在游戏内打开可视化宏指令编程界面"
        );
    }

    private void registerKeybind(KeyMapping mapping, String title, String description) {
        if (mapping == null) {
            return;
        }
        workingKeys.put(mapping, InputConstants.getKey(mapping.saveString()));
        keybindEntries.add(new KeybindEntry(mapping, title, description));
    }

    public boolean isListeningForKey() {
        return listeningTarget != null;
    }

    @Override
    protected void init() {
        settingHints.clear();
        for (KeybindEntry entry : keybindEntries) {
            entry.captureButton = null;
            entry.resetButton = null;
        }

        int centerX = this.width / 2;
        int tabY = Math.max(24, this.height / 2 - 108);
        int tabW = 108;
        int tabGap = 8;
        int tabTotal = tabW * 2 + tabGap;

        generalTabBtn = addRenderableWidget(Button.builder(Component.literal("常规与安全"), btn -> {
            if (activeTab != Tab.GENERAL) {
                listeningTarget = null;
                activeTab = Tab.GENERAL;
                rebuildWidgets();
            }
        }).bounds(centerX - tabTotal / 2, tabY, tabW, 20).build());

        keybindsTabBtn = addRenderableWidget(Button.builder(Component.literal("快捷键设置"), btn -> {
            if (activeTab != Tab.KEYBINDS) {
                activeTab = Tab.KEYBINDS;
                rebuildWidgets();
            }
        }).bounds(centerX - tabTotal / 2 + tabW + tabGap, tabY, tabW, 20).build());

        generalTabBtn.active = (activeTab != Tab.GENERAL);
        keybindsTabBtn.active = (activeTab != Tab.KEYBINDS);

        int contentTop = tabY + 28;
        if (activeTab == Tab.GENERAL) {
            initGeneralTab(centerX, contentTop);
        } else {
            initKeybindsTab(centerX, contentTop);
        }

        bottomBarY = Math.min(this.height - 28, Math.max(contentTop + 148, this.height / 2 + 82));
        int actionW = 128;
        int actionGap = 12;
        addRenderableWidget(Button.builder(Component.literal("取消"), btn -> onClose())
                .bounds(centerX - actionW - actionGap / 2, bottomBarY, actionW, 20).build());

        addRenderableWidget(Button.builder(Component.literal("保存并应用"), btn -> saveAndApply())
                .bounds(centerX + actionGap / 2, bottomBarY, actionW, 20).build());

        refreshLabels();
    }

    private void initGeneralTab(int centerX, int startY) {
        int gap = 12;
        int colW = Math.min(210, Math.max(140, (this.width - 36) / 2));
        int leftX = centerX - colW - gap / 2;
        int rightX = centerX + gap / 2;
        int step = 24;

        guiBehaviorBtn = addRenderableWidget(Button.builder(Component.empty(), btn -> {
            LifecycleConfig.GuiOpenBehavior[] vals = LifecycleConfig.GuiOpenBehavior.values();
            workingCopy.setGuiOpenBehavior(vals[(workingCopy.getGuiOpenBehavior().ordinal() + 1) % vals.length]);
            refreshLabels();
        }).bounds(leftX, startY, colW, 20).build());
        settingHints.add(new SettingHint(guiBehaviorBtn, "控制打开背包、聊天框或菜单时脚本的运行策略"));

        unfocusBehaviorBtn = addRenderableWidget(Button.builder(Component.empty(), btn -> {
            LifecycleConfig.UnfocusedBehavior[] vals = LifecycleConfig.UnfocusedBehavior.values();
            workingCopy.setUnfocusedBehavior(vals[(workingCopy.getUnfocusedBehavior().ordinal() + 1) % vals.length]);
            refreshLabels();
        }).bounds(rightX, startY, colW, 20).build());
        settingHints.add(new SettingHint(unfocusBehaviorBtn, "控制切换窗口或最小化游戏时脚本的运行策略"));

        arbitrationPolicyBtn = addRenderableWidget(Button.builder(Component.empty(), btn -> {
            LifecycleConfig.InputArbitrationPolicy cur = workingCopy.getInputArbitrationPolicy();
            workingCopy.setInputArbitrationPolicy(
                    cur == LifecycleConfig.InputArbitrationPolicy.SCRIPT_FIRST
                            ? LifecycleConfig.InputArbitrationPolicy.PLAYER_FIRST
                            : LifecycleConfig.InputArbitrationPolicy.SCRIPT_FIRST);
            refreshLabels();
        }).bounds(leftX, startY + step, colW, 20).build());
        settingHints.add(new SettingHint(arbitrationPolicyBtn, "脚本优先：拦截冲突的手动输入；玩家优先：手动操作可覆盖脚本"));

        worldStopBtn = addRenderableWidget(Button.builder(Component.empty(), btn -> {
            workingCopy.setStopOnWorldChangeOrDeath(!workingCopy.isStopOnWorldChangeOrDeath());
            refreshLabels();
        }).bounds(rightX, startY + step, colW, 20).build());
        settingHints.add(new SettingHint(worldStopBtn, "切换维度、退出服务器或玩家死亡时自动停止全部脚本"));

        gasBudgetBtn = addRenderableWidget(Button.builder(Component.empty(), btn -> {
            int next = workingCopy.getGasBudgetPerTick() + 25;
            if (next > 500) {
                next = 50;
            }
            workingCopy.setGasBudgetPerTick(next);
            refreshLabels();
        }).bounds(leftX, startY + step * 2, colW, 20).build());
        settingHints.add(new SettingHint(gasBudgetBtn, "单个游戏刻内允许协程执行的最大加权指令配额（50~500）"));

        timeCutoffBtn = addRenderableWidget(Button.builder(Component.empty(), btn -> {
            double next = workingCopy.getMaxTickDurationMs() + 0.25;
            if (next > 3.01) {
                next = 0.5;
            }
            workingCopy.setMaxTickDurationMs(next);
            refreshLabels();
        }).bounds(rightX, startY + step * 2, colW, 20).build());
        settingHints.add(new SettingHint(timeCutoffBtn, "单个游戏刻内脚本耗时超过上限时触发熔断并顺延到下一刻"));

        hudToggleBtn = addRenderableWidget(Button.builder(Component.empty(), btn -> {
            workingCopy.setHudVisible(!workingCopy.isHudVisible());
            refreshLabels();
        }).bounds(leftX, startY + step * 3, colW, 20).build());
        settingHints.add(new SettingHint(hudToggleBtn, "控制左上角脚本性能、线程状态与 display 调试面板是否显示"));

        securityToggleBtn = addRenderableWidget(Button.builder(Component.empty(), btn -> {
            workingCopy.setPromptSecurityWarnings(!workingCopy.isPromptSecurityWarnings());
            refreshLabels();
        }).bounds(rightX, startY + step * 3, colW, 20).build());
        settingHints.add(new SettingHint(securityToggleBtn, "加载包含敏感操作或跨版本的外部脚本时弹出安全确认对话框"));

        int fullW = colW * 2 + gap;
        clearTrustBtn = addRenderableWidget(Button.builder(Component.empty(), btn -> {
            MacroBlocksRuntime.getInstance().getTrustedStore().clearAll();
            refreshLabels();
        }).bounds(leftX, startY + step * 4 + 2, fullW, 20).build());
        settingHints.add(new SettingHint(clearTrustBtn, "立即清除已记录的受信任外部脚本 SHA-256 指纹（即时生效）"));
    }

    private void initKeybindsTab(int centerX, int startY) {
        keybindRowWidth = Math.min(432, this.width - 28);
        keybindRowLeft = centerX - keybindRowWidth / 2;
        keybindListTop = startY + 2;
        keybindRowStep = 34;

        int resetW = 48;
        int captureW = 104;
        int btnGap = 6;
        int resetX = keybindRowLeft + keybindRowWidth - resetW;
        int captureX = resetX - btnGap - captureW;

        for (int i = 0; i < keybindEntries.size(); i++) {
            KeybindEntry entry = keybindEntries.get(i);
            int rowY = keybindListTop + i * keybindRowStep;
            entry.captureButton = addRenderableWidget(Button.builder(Component.empty(), btn -> {
                if (listeningTarget == entry.mapping) {
                    listeningTarget = null;
                } else {
                    listeningTarget = entry.mapping;
                }
                refreshLabels();
            }).bounds(captureX, rowY + 4, captureW, 20).build());

            entry.resetButton = addRenderableWidget(Button.builder(Component.literal("重置"), btn -> {
                workingKeys.put(entry.mapping, entry.mapping.getDefaultKey());
                if (listeningTarget == entry.mapping) {
                    listeningTarget = null;
                }
                refreshLabels();
            }).bounds(resetX, rowY + 4, resetW, 20).build());
        }

        int resetAllY = keybindListTop + keybindEntries.size() * keybindRowStep + 6;
        resetAllKeysBtn = addRenderableWidget(Button.builder(Component.literal("全部恢复默认"), btn -> {
            for (KeybindEntry entry : keybindEntries) {
                workingKeys.put(entry.mapping, entry.mapping.getDefaultKey());
            }
            listeningTarget = null;
            refreshLabels();
        }).bounds(centerX - 64, resetAllY, 128, 20).build());
    }

    private void refreshLabels() {
        if (activeTab == Tab.GENERAL) {
            guiBehaviorBtn.setMessage(Component.literal("打开界面时：" + formatGuiBehavior(workingCopy.getGuiOpenBehavior())));
            unfocusBehaviorBtn.setMessage(Component.literal("窗口失焦时：" + formatUnfocusedBehavior(workingCopy.getUnfocusedBehavior())));
            arbitrationPolicyBtn.setMessage(Component.literal("输入仲裁：" + formatArbitration(workingCopy.getInputArbitrationPolicy())));
            worldStopBtn.setMessage(Component.literal("切世界/死亡急停：" + (workingCopy.isStopOnWorldChangeOrDeath() ? "开启" : "关闭")));
            gasBudgetBtn.setMessage(Component.literal("每刻 Gas 配额：" + workingCopy.getGasBudgetPerTick()));
            timeCutoffBtn.setMessage(Component.literal(String.format(Locale.ROOT, "每刻熔断上限：%.2f ms", workingCopy.getMaxTickDurationMs())));
            hudToggleBtn.setMessage(Component.literal("调试 HUD 显示：" + (workingCopy.isHudVisible() ? "开启" : "关闭")));
            securityToggleBtn.setMessage(Component.literal("外部脚本警告：" + (workingCopy.isPromptSecurityWarnings() ? "开启" : "关闭")));
            int trustedCount = MacroBlocksRuntime.getInstance().getTrustedStore().size();
            clearTrustBtn.setMessage(Component.literal("清空已信任脚本 (" + trustedCount + ")"));
            return;
        }

        boolean anyNonDefault = false;
        for (KeybindEntry entry : keybindEntries) {
            InputConstants.Key key = workingKeys.getOrDefault(entry.mapping, entry.mapping.getDefaultKey());
            boolean isDefault = key.equals(entry.mapping.getDefaultKey());
            if (!isDefault) {
                anyNonDefault = true;
            }

            if (listeningTarget == entry.mapping) {
                entry.captureButton.setMessage(Component.literal("> 请按下按键... <").withStyle(ChatFormatting.YELLOW));
            } else if (key.equals(InputConstants.UNKNOWN)) {
                entry.captureButton.setMessage(Component.literal("未绑定").withStyle(ChatFormatting.GRAY));
            } else {
                boolean conflict = hasConflict(entry.mapping, key);
                Component name = key.getDisplayName().copy();
                if (conflict) {
                    entry.captureButton.setMessage(name.copy().withStyle(ChatFormatting.RED));
                } else {
                    entry.captureButton.setMessage(name);
                }
            }
            entry.resetButton.active = !isDefault;
        }
        if (resetAllKeysBtn != null) {
            resetAllKeysBtn.active = anyNonDefault;
        }
    }

    private boolean hasConflict(KeyMapping target, InputConstants.Key targetKey) {
        if (targetKey == null || targetKey.equals(InputConstants.UNKNOWN)) {
            return false;
        }
        for (Map.Entry<KeyMapping, InputConstants.Key> other : workingKeys.entrySet()) {
            if (other.getKey() != target && targetKey.equals(other.getValue())) {
                return true;
            }
        }
        Minecraft client = Minecraft.getInstance();
        if (client != null && client.options != null && client.options.keyMappings != null) {
            for (KeyMapping other : client.options.keyMappings) {
                if (other == target || workingKeys.containsKey(other)) {
                    continue;
                }
                if (other.isUnbound()) {
                    continue;
                }
                InputConstants.Key otherKey = InputConstants.getKey(other.saveString());
                if (targetKey.equals(otherKey)) {
                    return true;
                }
            }
        }
        return false;
    }

    private void saveAndApply() {
        listeningTarget = null;
        MacroBlocksRuntime.getInstance().applyConfig(workingCopy);
        for (Map.Entry<KeyMapping, InputConstants.Key> entry : workingKeys.entrySet()) {
            entry.getKey().setKey(entry.getValue());
        }
        KeyMapping.resetMapping();
        Minecraft client = Minecraft.getInstance();
        if (client != null && client.options != null) {
            client.options.save();
        }
        onClose();
    }

    private static String formatGuiBehavior(LifecycleConfig.GuiOpenBehavior behavior) {
        return switch (behavior) {
            case PAUSE_WORLD_INPUTS -> "仅暂停世界操作";
            case PAUSE_ALL -> "暂停全部脚本";
            case CONTINUE -> "保持继续运行";
        };
    }

    private static String formatUnfocusedBehavior(LifecycleConfig.UnfocusedBehavior behavior) {
        return switch (behavior) {
            case PAUSE -> "暂停全部脚本";
            case PAUSE_WORLD_INPUTS -> "仅暂停世界操作";
            case CONTINUE -> "保持继续运行";
        };
    }

    private static String formatArbitration(LifecycleConfig.InputArbitrationPolicy policy) {
        return policy == LifecycleConfig.InputArbitrationPolicy.SCRIPT_FIRST ? "脚本优先" : "玩家优先";
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (listeningTarget != null) {
            int keyCode = event.key();
            if (keyCode == InputConstants.KEY_ESCAPE) {
                listeningTarget = null;
            } else if (keyCode == InputConstants.KEY_BACKSPACE) {
                workingKeys.put(listeningTarget, InputConstants.UNKNOWN);
                listeningTarget = null;
            } else {
                workingKeys.put(listeningTarget, InputConstants.getKey(event));
                listeningTarget = null;
            }
            refreshLabels();
            return true;
        }
        return super.keyPressed(event);
    }

    @Override
    public void onClose() {
        listeningTarget = null;
        Minecraft client = Minecraft.getInstance();
        if (client != null) {
            client.setScreen(parentScreen);
        }
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        graphics.fill(0, 0, this.width, this.height, 0xCC0B1120);
        int titleY = Math.max(8, (generalTabBtn != null ? generalTabBtn.getY() - 15 : 10));
        graphics.drawCenteredString(this.font, this.title, this.width / 2, titleY, 0xFFF8FAFC);

        if (activeTab == Tab.KEYBINDS) {
            renderKeybindRows(graphics);
        }

        super.render(graphics, mouseX, mouseY, partialTick);

        if (activeTab == Tab.GENERAL) {
            String hint = findHoveredSettingHint();
            if (hint != null) {
                graphics.drawCenteredString(this.font, hint, this.width / 2, bottomBarY - 14, 0xFFCBD5E1);
            }
        }
    }

    private void renderKeybindRows(GuiGraphics graphics) {
        for (int i = 0; i < keybindEntries.size(); i++) {
            KeybindEntry entry = keybindEntries.get(i);
            int rowY = keybindListTop + i * keybindRowStep;
            int rowH = 28;
            graphics.fill(keybindRowLeft, rowY, keybindRowLeft + keybindRowWidth, rowY + rowH, 0x881E293B);
            graphics.submitOutline(keybindRowLeft, rowY, keybindRowWidth, rowH, 0xFF334155);

            graphics.drawString(this.font, entry.title, keybindRowLeft + 8, rowY + 5, 0xFFF1F5F9, false);
            int maxDescW = Math.max(60, keybindRowWidth - 178);
            String desc = this.font.plainSubstrByWidth(entry.description, maxDescW);
            graphics.drawString(this.font, desc, keybindRowLeft + 8, rowY + 16, 0xFF94A3B8, false);
        }

        int hintY = keybindListTop + keybindEntries.size() * keybindRowStep + 31;
        graphics.drawCenteredString(
                this.font,
                "点击按键后按下新键即可修改；Esc 取消录入，Backspace 解除绑定",
                this.width / 2,
                Math.min(bottomBarY - 12, hintY),
                0xFF94A3B8
        );
    }

    private String findHoveredSettingHint() {
        for (SettingHint entry : settingHints) {
            if (entry.button.isHovered()) {
                return entry.hint;
            }
        }
        return null;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
