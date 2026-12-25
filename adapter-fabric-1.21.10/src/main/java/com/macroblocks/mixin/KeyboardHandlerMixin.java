package com.macroblocks.mixin;

import com.macroblocks.client.MacroBlocksClient;
import com.macroblocks.client.input.RawInputController;
import com.macroblocks.client.runtime.MacroBlocksRuntime;
import com.macroblocks.client.ui.LifecycleSettingsScreen;
import com.macroblocks.client.ui.MacroEditorScreen;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyboardHandler;
import net.minecraft.client.Minecraft;
import net.minecraft.client.input.KeyEvent;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(KeyboardHandler.class)
public abstract class KeyboardHandlerMixin {
    @Shadow
    @Final
    private Minecraft minecraft;

    @Inject(method = "keyPress", at = @At("HEAD"))
    private void macroblocks$onKeyPress(long windowPointer, int action, KeyEvent keyEvent, CallbackInfo ci) {
        if (windowPointer != minecraft.getWindow().handle() || action != InputConstants.PRESS) {
            return;
        }
        // Allow binding a new key (including F8) in the settings screen without triggering emergency stop.
        if (minecraft.screen instanceof LifecycleSettingsScreen settingsScreen && settingsScreen.isListeningForKey()) {
            return;
        }
        // Real F8 kill switch ALWAYS fires even during synthetic input.
        if (!RawInputController.isSyntheticInput() && MacroBlocksClient.getKillSwitchKey().matches(keyEvent)) {
            MacroBlocksRuntime.getInstance().emergencyStop();
            return;
        }
        if (RawInputController.isSyntheticInput()) {
            return;
        }
        if (minecraft.screen == null && MacroBlocksClient.getToggleHudKey().matches(keyEvent)) {
            MacroBlocksRuntime.getInstance().toggleHud();
            return;
        }
        if (minecraft.screen == null && minecraft.player != null && MacroBlocksClient.getOpenEditorKey().matches(keyEvent)) {
            minecraft.setScreen(new MacroEditorScreen());
            return;
        }
        if (minecraft.screen == null && minecraft.player != null) {
            InputConstants.Key key = InputConstants.getKey(keyEvent);
            String legacyName = key.getName();
            String token = key.getType() == InputConstants.Type.KEYSYM
                    ? RawInputController.glfwKeyToToken(key.getValue())
                    : "";
            MacroBlocksRuntime.getInstance().onHotkeyPressed(legacyName, token);
        }
    }
}
