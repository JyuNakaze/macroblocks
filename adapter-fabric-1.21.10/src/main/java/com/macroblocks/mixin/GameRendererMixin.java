package com.macroblocks.mixin;

import com.macroblocks.client.camera.SmoothCameraController;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(GameRenderer.class)
public abstract class GameRendererMixin {
    @Shadow
    @Final
    private Minecraft minecraft;

    @Inject(method = "render", at = @At("HEAD"))
    private void macroblocks$onRenderFrame(DeltaTracker deltaTracker, boolean renderLevel, CallbackInfo ci) {
        SmoothCameraController.getInstance().onRenderFrame(this.minecraft, deltaTracker);
    }
}
