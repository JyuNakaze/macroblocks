package com.macroblocks.mixin;

import com.macroblocks.client.bridge.ClientMessageTracker;
import net.minecraft.client.gui.Gui;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Captures the latest action-bar overlay message and screen title for Information queries.
 */
@Mixin(Gui.class)
public abstract class GuiMixin {
    @Inject(method = "setOverlayMessage", at = @At("HEAD"))
    private void macroblocks$onOverlayMessage(Component message, boolean animateColor, CallbackInfo ci) {
        ClientMessageTracker.setLastActionBar(message == null ? "" : message.getString());
    }

    @Inject(method = "setTitle", at = @At("HEAD"))
    private void macroblocks$onTitle(Component title, CallbackInfo ci) {
        ClientMessageTracker.setLastTitle(title == null ? "" : title.getString());
    }
}
