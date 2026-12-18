package com.macroblocks.client.camera;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;

/**
 * Interpolates smooth camera look requests per render frame while immediately yielding to real mouse movement.
 */
public final class SmoothCameraController {
    public static final double MOUSE_DEADZONE = 0.5;

    private static final SmoothCameraController INSTANCE = new SmoothCameraController();

    private boolean active;
    private float startYaw;
    private float startPitch;
    private float yawDelta;
    private float pitchDelta;
    private int durationTicks;
    private int elapsedTicks;
    private boolean mouseMovedThisTick;

    private SmoothCameraController() {
    }

    public static SmoothCameraController getInstance() {
        return INSTANCE;
    }

    public void requestSmoothLook(float targetYaw, float targetPitch, int durationTicks) {
        Minecraft client = Minecraft.getInstance();
        LocalPlayer player = client != null ? client.player : null;
        if (player == null) {
            return;
        }
        this.startYaw = player.getYRot();
        this.startPitch = player.getXRot();
        this.yawDelta = Mth.wrapDegrees(targetYaw - this.startYaw);
        float clampedTargetPitch = Mth.clamp(targetPitch, -90.0f, 90.0f);
        this.pitchDelta = clampedTargetPitch - this.startPitch;
        this.durationTicks = Math.max(1, durationTicks);
        this.elapsedTicks = 0;
        this.active = true;
    }

    public void onClientTick() {
        if (!active) {
            return;
        }
        elapsedTicks++;
        if (elapsedTicks >= durationTicks) {
            active = false;
        }
    }

    public void onRenderFrame(Minecraft client, DeltaTracker deltaTracker) {
        if (!active || client == null || client.player == null) {
            return;
        }
        if (client.screen != null || !client.isWindowActive()) {
            return;
        }
        float partialTick = deltaTracker != null ? deltaTracker.getGameTimeDeltaPartialTick(false) : 0.0f;
        float progress = Mth.clamp((elapsedTicks + partialTick) / (float) durationTicks, 0.0f, 1.0f);
        float eased = progress * progress * (3.0f - 2.0f * progress);

        float yaw = startYaw + yawDelta * eased;
        float pitch = Mth.clamp(startPitch + pitchDelta * eased, -90.0f, 90.0f);

        LocalPlayer player = client.player;
        player.setYRot(yaw);
        player.yRotO = yaw;
        player.setXRot(pitch);
        player.xRotO = pitch;

        if (progress >= 1.0f) {
            active = false;
        }
    }

    public void onPlayerMouseMoved() {
        this.mouseMovedThisTick = true;
        cancel();
    }

    public boolean wasPlayerMouseMovedThisTick() {
        return mouseMovedThisTick;
    }

    public void resetMouseMovedThisTick() {
        mouseMovedThisTick = false;
    }

    public void cancel() {
        active = false;
    }
}
