package com.macroblocks.core.runtime;

import com.macroblocks.core.bridge.IMcBridge;
import com.macroblocks.core.bridge.LogicalKey;

import java.util.Collections;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.Map;
import java.util.Set;

/**
 * Arbitrates virtual key, hotbar, and camera requests across threads while guaranteeing Player Always Wins.
 */
public final class InputArbitrator {
    private static final class KeyRequest {
        final String threadId;
        final int priority;
        final boolean down;
        final long sequence;

        KeyRequest(String threadId, int priority, boolean down, long sequence) {
            this.threadId = threadId;
            this.priority = priority;
            this.down = down;
            this.sequence = sequence;
        }
    }

    private static final class HotbarRequest {
        final String threadId;
        final int priority;
        final int slotIndex;
        final long sequence;

        HotbarRequest(String threadId, int priority, int slotIndex, long sequence) {
            this.threadId = threadId;
            this.priority = priority;
            this.slotIndex = slotIndex;
            this.sequence = sequence;
        }
    }

    private static final class CameraRequest {
        final String threadId;
        final int priority;
        final float targetYaw;
        final float targetPitch;
        final int durationTicks;
        final long sequence;

        CameraRequest(
                String threadId,
                int priority,
                float targetYaw,
                float targetPitch,
                int durationTicks,
                long sequence
        ) {
            this.threadId = threadId;
            this.priority = priority;
            this.targetYaw = targetYaw;
            this.targetPitch = targetPitch;
            this.durationTicks = durationTicks;
            this.sequence = sequence;
        }
    }

    private final Map<LogicalKey, KeyRequest> pendingKeys = new EnumMap<LogicalKey, KeyRequest>(LogicalKey.class);
    private HotbarRequest pendingHotbar;
    private CameraRequest pendingCamera;
    private long sequenceCounter;

    private final Set<LogicalKey> activeVirtualKeys = EnumSet.noneOf(LogicalKey.class);
    private final Set<LogicalKey> lastPlayerOverriddenKeys = EnumSet.noneOf(LogicalKey.class);
    private boolean cameraOverriddenByPlayer;
    private String lastHotbarWinnerThreadId;
    private String lastCameraWinnerThreadId;

    public void beginTick() {
        pendingKeys.clear();
        pendingHotbar = null;
        pendingCamera = null;
        sequenceCounter = 0L;
        lastPlayerOverriddenKeys.clear();
        cameraOverriddenByPlayer = false;
        lastHotbarWinnerThreadId = null;
        lastCameraWinnerThreadId = null;
    }

    public void requestKey(String threadId, int priority, LogicalKey key, boolean down) {
        if (key == null) {
            return;
        }
        long seq = sequenceCounter++;
        KeyRequest existing = pendingKeys.get(key);
        if (existing == null || winsOver(priority, seq, existing.priority, existing.sequence)) {
            pendingKeys.put(key, new KeyRequest(threadId, priority, down, seq));
        }
    }

    public void requestKeyHold(String threadId, int priority, LogicalKey key) {
        requestKey(threadId, priority, key, true);
    }

    public void requestHotbarSlot(String threadId, int priority, int slotIndex) {
        if (slotIndex < 0 || slotIndex > 8) {
            return;
        }
        long seq = sequenceCounter++;
        if (pendingHotbar == null || winsOver(priority, seq, pendingHotbar.priority, pendingHotbar.sequence)) {
            pendingHotbar = new HotbarRequest(threadId, priority, slotIndex, seq);
        }
    }

    public void requestSmoothLook(
            String threadId,
            int priority,
            float targetYaw,
            float targetPitch,
            int durationTicks
    ) {
        long seq = sequenceCounter++;
        int clampedDuration = Math.max(1, durationTicks);
        if (pendingCamera == null || winsOver(priority, seq, pendingCamera.priority, pendingCamera.sequence)) {
            pendingCamera = new CameraRequest(threadId, priority, targetYaw, targetPitch, clampedDuration, seq);
        }
    }

    public void commitTick(IMcBridge bridge, boolean suppressWorldInputs) {
        activeVirtualKeys.clear();
        lastPlayerOverriddenKeys.clear();
        cameraOverriddenByPlayer = false;
        lastHotbarWinnerThreadId = null;
        lastCameraWinnerThreadId = null;

        if (suppressWorldInputs) {
            for (LogicalKey key : LogicalKey.values()) {
                bridge.setVirtualKeyState(key, false);
            }
            return;
        }

        // 1. Resolve virtual vs virtual opposing key pairs (higher priority wins).
        Map<LogicalKey, KeyRequest> resolved = new EnumMap<LogicalKey, KeyRequest>(LogicalKey.class);
        for (Map.Entry<LogicalKey, KeyRequest> entry : pendingKeys.entrySet()) {
            LogicalKey key = entry.getKey();
            KeyRequest req = entry.getValue();
            if (!req.down) {
                continue;
            }
            LogicalKey opposite = key.getOpposite();
            if (opposite != null) {
                KeyRequest oppReq = pendingKeys.get(opposite);
                if (oppReq != null && oppReq.down && winsOver(oppReq.priority, oppReq.sequence, req.priority, req.sequence)) {
                    // Opposing virtual request has strictly higher priority; suppress this key.
                    continue;
                }
            }
            resolved.put(key, req);
        }

        // 2. Player Always Wins: real player input overrides same key and opposing key.
        for (LogicalKey key : LogicalKey.values()) {
            KeyRequest winner = resolved.get(key);
            boolean desiredDown = winner != null && winner.down;
            if (desiredDown) {
                LogicalKey opposite = key.getOpposite();
                boolean playerConflict = bridge.isRealKeyDown(key)
                        || (opposite != null && bridge.isRealKeyDown(opposite));
                if (playerConflict) {
                    desiredDown = false;
                    lastPlayerOverriddenKeys.add(key);
                }
            }
            bridge.setVirtualKeyState(key, desiredDown);
            if (desiredDown) {
                activeVirtualKeys.add(key);
            }
        }

        // 3. Hotbar arbitration (highest priority wins).
        if (pendingHotbar != null) {
            bridge.selectHotbarSlot(pendingHotbar.slotIndex);
            lastHotbarWinnerThreadId = pendingHotbar.threadId;
        }

        // 4. Camera arbitration (player mouse movement always yields camera).
        if (pendingCamera != null) {
            if (bridge.wasPlayerMouseMovedThisTick()) {
                cameraOverriddenByPlayer = true;
            } else {
                bridge.requestSmoothLook(
                        pendingCamera.targetYaw,
                        pendingCamera.targetPitch,
                        pendingCamera.durationTicks
                );
                lastCameraWinnerThreadId = pendingCamera.threadId;
            }
        }
    }

    public void releaseAll(IMcBridge bridge) {
        pendingKeys.clear();
        pendingHotbar = null;
        pendingCamera = null;
        activeVirtualKeys.clear();
        lastPlayerOverriddenKeys.clear();
        cameraOverriddenByPlayer = false;
        lastHotbarWinnerThreadId = null;
        lastCameraWinnerThreadId = null;
        for (LogicalKey key : LogicalKey.values()) {
            bridge.setVirtualKeyState(key, false);
        }
    }

    public Set<LogicalKey> getActiveVirtualKeys() {
        return Collections.unmodifiableSet(EnumSet.copyOf(activeVirtualKeys));
    }

    public Set<LogicalKey> getLastPlayerOverriddenKeys() {
        return Collections.unmodifiableSet(EnumSet.copyOf(lastPlayerOverriddenKeys));
    }

    public boolean wasCameraOverriddenByPlayer() {
        return cameraOverriddenByPlayer;
    }

    public String getLastHotbarWinnerThreadId() {
        return lastHotbarWinnerThreadId;
    }

    public String getLastCameraWinnerThreadId() {
        return lastCameraWinnerThreadId;
    }

    private static boolean winsOver(int newPriority, long newSeq, int oldPriority, long oldSeq) {
        if (newPriority != oldPriority) {
            return newPriority > oldPriority;
        }
        return newSeq > oldSeq;
    }
}
