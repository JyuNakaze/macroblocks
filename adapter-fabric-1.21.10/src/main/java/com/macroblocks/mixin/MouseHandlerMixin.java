package com.macroblocks.mixin;

import com.macroblocks.client.camera.SmoothCameraController;
import com.macroblocks.client.input.RawInputController;
import net.minecraft.client.Minecraft;
import net.minecraft.client.MouseHandler;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(MouseHandler.class)
public abstract class MouseHandlerMixin {
    @Shadow
    @Final
    private Minecraft minecraft;

    @Shadow
    private double accumulatedDX;

    @Shadow
    private double accumulatedDY;

    @Inject(method = "turnPlayer", at = @At("HEAD"), cancellable = true)
    private void macroblocks$detectPlayerMouseMove(double movementTime, CallbackInfo ci) {
        if (RawInputController.isSyntheticInput()) {
            return;
        }
        SmoothCameraController cam = SmoothCameraController.getInstance();
        if (minecraft.player != null && minecraft.screen == null && cam.shouldSuppressPlayerMouse()) {
            this.accumulatedDX = 0.0;
            this.accumulatedDY = 0.0;
            ci.cancel();
            return;
        }
        if (minecraft.player != null
                && minecraft.screen == null
                && Math.hypot(accumulatedDX, accumulatedDY) > SmoothCameraController.MOUSE_DEADZONE) {
            cam.onPlayerMouseMoved();
        }
    }
}
