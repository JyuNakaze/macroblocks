package com.macroblocks.client.camera;

import com.macroblocks.core.bridge.Vec3d;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/**
 * Interpolates smooth camera look requests per render frame.
 * Under SCRIPT_FIRST policy, suppresses real mouse deltas only while a camera animation is active.
 */
public final class SmoothCameraController {
    public static final double MOUSE_DEADZONE = 0.5;

    private static final SmoothCameraController INSTANCE = new SmoothCameraController();

    private boolean active;
    private boolean scriptCameraFlag;
    private boolean scriptFirstPolicy = true;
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

    public void setScriptFirstPolicy(boolean scriptFirst) {
        this.scriptFirstPolicy = scriptFirst;
    }

    public void setScriptCameraActive(boolean scriptCameraActive) {
        this.scriptCameraFlag = scriptCameraActive;
    }

    public boolean isActive() {
        return active;
    }

    public boolean shouldSuppressPlayerMouse() {
        return scriptFirstPolicy && (active || scriptCameraFlag);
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

    public void requestSmoothLookRelative(float deltaYaw, float deltaPitch, int durationTicks) {
        Minecraft client = Minecraft.getInstance();
        LocalPlayer player = client != null ? client.player : null;
        if (player == null) {
            return;
        }
        this.startYaw = player.getYRot();
        this.startPitch = player.getXRot();
        // Continuous yaw delta without wrapDegrees so full 360+ turns work cleanly.
        this.yawDelta = deltaYaw;
        float clampedTargetPitch = Mth.clamp(this.startPitch + deltaPitch, -90.0f, 90.0f);
        this.pitchDelta = clampedTargetPitch - this.startPitch;
        this.durationTicks = Math.max(1, durationTicks);
        this.elapsedTicks = 0;
        this.active = true;
    }

    public void requestLookAt(Vec3d targetPos, int durationTicks) {
        Minecraft client = Minecraft.getInstance();
        LocalPlayer player = client != null ? client.player : null;
        if (player == null || targetPos == null) {
            return;
        }
        Vec3 eye = player.getEyePosition();
        double dx = targetPos.x - eye.x;
        double dy = targetPos.y - eye.y;
        double dz = targetPos.z - eye.z;
        double horiz = Math.sqrt(dx * dx + dz * dz);
        float yaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
        float pitch = (float) Mth.clamp(-Math.toDegrees(Math.atan2(dy, horiz)), -90.0, 90.0);
        requestSmoothLook(yaw, pitch, durationTicks);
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
        if (!scriptFirstPolicy) {
            cancel();
        }
    }

    public boolean wasPlayerMouseMovedThisTick() {
        return mouseMovedThisTick;
    }

    public void resetMouseMovedThisTick() {
        mouseMovedThisTick = false;
    }

    public void cancel() {
        active = false;
        scriptCameraFlag = false;
    }
}
