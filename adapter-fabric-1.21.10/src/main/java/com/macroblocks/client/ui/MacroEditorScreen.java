package com.macroblocks.client.ui;

import com.macroblocks.client.runtime.MacroBlocksRuntime;
import com.macroblocks.core.ir.CustomBlockDef;
import com.macroblocks.core.ir.ScriptIr;
import com.macroblocks.core.validation.PreflightReport;
import com.macroblocks.uicore.editor.BlockEditorController;
import com.macroblocks.uicore.editor.GameIdCategory;
import com.macroblocks.uicore.editor.GameIdSuggestion;
import com.macroblocks.uicore.editor.IEditorHost;
import com.macroblocks.uicore.editor.UiSoundEvent;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;

import java.util.List;

/**
 * Minecraft 1.21.10 Screen hosting the pure Java 8 BlockEditorController with virtual HiDPI scaling.
 */
public final class MacroEditorScreen extends Screen {
    private final BlockEditorController controller;

    public MacroEditorScreen() {
        super(Component.literal("MacroBlocks Visual Editor"));
        final MacroBlocksRuntime runtime = MacroBlocksRuntime.getInstance();
        this.controller = new BlockEditorController(new IEditorHost() {
            @Override
            public List<String> listScripts() {
                return runtime.getRepository().listScriptNames();
            }

            @Override
            public ScriptIr loadScript(String fileName) throws Exception {
                return runtime.getRepository().loadScript(fileName);
            }

            @Override
            public void saveScript(String fileName, ScriptIr script, boolean activate) throws Exception {
                runtime.getRepository().saveScript(fileName, script);
                if (activate) {
                    runtime.requestLoadScript(fileName, true);
                }
            }

            @Override
            public String getActiveScriptFile() {
                return runtime.getActiveScriptFile();
            }

            @Override
            public String getMinecraftVersion() {
                return runtime.getRepository().getScriptsDir().getParent().getFileName().toString();
            }

            @Override
            public void closeEditor() {
                Minecraft client = Minecraft.getInstance();
                if (client != null) {
                    client.setScreen(null);
                }
            }

            @Override
            public List<String> listCustomBlocks() {
                return runtime.getRepository().listCustomBlockNames();
            }

            @Override
            public CustomBlockDef loadCustomBlock(String name) throws Exception {
                return runtime.getRepository().loadCustomBlock(name);
            }

            @Override
            public void saveCustomBlock(CustomBlockDef def) throws Exception {
                runtime.getRepository().saveCustomBlock(def);
            }

            @Override
            public void exportScript(String fileName, ScriptIr inlinedScript) throws Exception {
                runtime.getRepository().exportScript(fileName, inlinedScript);
            }

            @Override
            public PreflightReport validateScript(ScriptIr script) {
                return runtime.validateScript(script);
            }

            @Override
            public void openSettings() {
                Minecraft client = Minecraft.getInstance();
                if (client != null) {
                    client.setScreen(new LifecycleSettingsScreen(MacroEditorScreen.this));
                }
            }

            @Override
            public void playUiSound(UiSoundEvent sound) {
                Minecraft client = Minecraft.getInstance();
                if (client == null || client.getSoundManager() == null || sound == null) {
                    return;
                }
                switch (sound) {
                    case SNAP_BLOCK:
                        client.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.WOODEN_BUTTON_CLICK_ON, 1.35f, 0.7f));
                        break;
                    case SNAP_HOVER:
                        client.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.WOODEN_BUTTON_CLICK_ON, 1.85f, 0.22f));
                        break;
                    case PICKUP_BLOCK:
                        client.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.ITEM_PICKUP, 1.15f, 0.45f));
                        break;
                    case DUPLICATE_BLOCK:
                        client.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.ITEM_PICKUP, 1.45f, 0.55f));
                        break;
                    case DELETE_BLOCK:
                        client.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.BUNDLE_DROP_CONTENTS, 0.9f, 0.6f));
                        break;
                    case BUTTON_CLICK:
                        client.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0f));
                        break;
                    case CREATE_ITEM:
                        client.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.LEVER_CLICK, 1.3f, 0.6f));
                        break;
                    case ERROR_BEEP:
                        client.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.NOTE_BLOCK_BASS, 0.65f));
                        break;
                    default:
                        break;
                }
            }

            @Override
            public boolean isBaritoneAvailable() {
                return com.macroblocks.client.bridge.BaritonePathingBridge.getInstance().isAvailable();
            }

            @Override
            public List<GameIdSuggestion> suggestGameIds(GameIdCategory category, String query, int limit) {
                return GameIdRegistryIndex.suggest(category, query, limit);
            }
        });
    }

    /**
     * Computes a sub-1.0 virtual scale factor when MC's guiScale is coarse so the editor
     * gets clean HiDPI resolution independent of Minecraft's HUD scale.
     */
    private float computeUiScale() {
        Minecraft client = Minecraft.getInstance();
        if (client == null || client.getWindow() == null) {
            return 1.0f;
        }
        int fbW = client.getWindow().getWidth();
        int mcScale = Math.max(1, client.getWindow().getGuiScale());
        float targetEffectiveScale = fbW >= 2400 ? 2.0f : (fbW >= 1600 ? 1.75f : 1.5f);
        return Math.max(0.45f, Math.min(1.0f, targetEffectiveScale / (float) mcScale));
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        float uiScale = computeUiScale();
        int vW = Math.max(480, Math.round(this.width / uiScale));
        int vH = Math.max(270, Math.round(this.height / uiScale));
        int vMouseX = Math.round(mouseX / uiScale);
        int vMouseY = Math.round(mouseY / uiScale);

        graphics.pose().pushMatrix();
        graphics.pose().scale(uiScale, uiScale);
        GuiGraphicsRenderContext rc = new GuiGraphicsRenderContext(graphics, this.font);
        controller.render(rc, vW, vH, vMouseX, vMouseY);
        graphics.pose().popMatrix();
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean isDoubleClick) {
        controller.setCtrlHeld(event.hasControlDown());
        controller.setAltHeld(event.hasAltDown());
        float s = computeUiScale();
        if (controller.mouseClicked(event.x() / s, event.y() / s, event.button())) {
            return true;
        }
        return super.mouseClicked(event, isDoubleClick);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        controller.setCtrlHeld(event.hasControlDown());
        controller.setAltHeld(event.hasAltDown());
        float s = computeUiScale();
        if (controller.mouseReleased(event.x() / s, event.y() / s, event.button())) {
            return true;
        }
        return super.mouseReleased(event);
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dragX, double dragY) {
        controller.setCtrlHeld(event.hasControlDown());
        controller.setAltHeld(event.hasAltDown());
        float s = computeUiScale();
        if (controller.mouseDragged(event.x() / s, event.y() / s, event.button(), dragX / s, dragY / s)) {
            return true;
        }
        return super.mouseDragged(event, dragX, dragY);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        float s = computeUiScale();
        if (controller.mouseScrolled(mouseX / s, mouseY / s, scrollY)) {
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (controller.keyPressed(event.key(), event.modifiers())) {
            return true;
        }
        return super.keyPressed(event);
    }

    @Override
    public boolean keyReleased(KeyEvent event) {
        if (controller.keyReleased(event.key(), event.modifiers())) {
            return true;
        }
        return super.keyReleased(event);
    }

    @Override
    public boolean charTyped(CharacterEvent event) {
        if (event.isAllowedChatCharacter()) {
            String chars = event.codepointAsString();
            boolean handled = false;
            for (int i = 0; i < chars.length(); i++) {
                if (controller.charTyped(chars.charAt(i))) {
                    handled = true;
                }
            }
            if (handled) {
                return true;
            }
        }
        return super.charTyped(event);
    }

    @Override
    public boolean shouldCloseOnEsc() {
        return false;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
