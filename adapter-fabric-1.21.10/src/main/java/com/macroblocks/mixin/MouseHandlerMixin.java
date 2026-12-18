package com.macroblocks.mixin;

import com.macroblocks.client.camera.SmoothCameraController;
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

    @Inject(method = "turnPlayer", at = @At("HEAD"))
    private void macroblocks$detectPlayerMouseMove(double movementTime, CallbackInfo ci) {
        if (minecraft.player != null
                && minecraft.screen == null
                && Math.hypot(accumulatedDX, accumulatedDY) > SmoothCameraController.MOUSE_DEADZONE) {
            SmoothCameraController.getInstance().onPlayerMouseMoved();
        }
    }
}
