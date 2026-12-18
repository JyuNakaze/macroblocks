package com.macroblocks.mixin;

import com.macroblocks.client.MacroBlocksClient;
import com.macroblocks.client.runtime.MacroBlocksRuntime;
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
        if (MacroBlocksClient.getKillSwitchKey().matches(keyEvent)) {
            MacroBlocksRuntime.getInstance().emergencyStop();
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
            String keyName = InputConstants.getKey(keyEvent).getName();
            MacroBlocksRuntime.getInstance().onHotkeyPressed(keyName);
        }
    }
}
