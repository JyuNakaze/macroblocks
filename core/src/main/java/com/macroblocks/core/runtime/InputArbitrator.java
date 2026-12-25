package com.macroblocks.core.runtime;

import com.macroblocks.core.bridge.IMcBridge;
import com.macroblocks.core.bridge.LogicalKey;
import com.macroblocks.core.bridge.Vec3d;

import java.util.Collections;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;

/**
 * Arbitrates virtual key, hotbar, and camera requests across threads.
 * Default policy SCRIPT_FIRST gives script actions priority over conflicting player inputs
 * while letting non-conflicting player inputs pass through untouched.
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

    private enum CameraKind {
        ABSOLUTE,
        RELATIVE,
        LOOK_AT
    }

    private static final class CameraRequest {
        final String threadId;
        final int priority;
        final CameraKind kind;
        final float targetYaw;
        final float targetPitch;
        final Vec3d lookAtPos;
        final int durationTicks;
        final long sequence;

        CameraRequest(
                String threadId,
                int priority,
                CameraKind kind,
                float targetYaw,
                float targetPitch,
                Vec3d lookAtPos,
                int durationTicks,
                long sequence
        ) {
            this.threadId = threadId;
            this.priority = priority;
            this.kind = kind;
            this.targetYaw = targetYaw;
            this.targetPitch = targetPitch;
            this.lookAtPos = lookAtPos;
            this.durationTicks = durationTicks;
            this.sequence = sequence;
        }
    }

    private final Map<LogicalKey, KeyRequest> pendingKeys = new EnumMap<LogicalKey, KeyRequest>(LogicalKey.class);
    private final Map<String, Map<LogicalKey, KeyRequest>> persistentKeys =
            new HashMap<String, Map<LogicalKey, KeyRequest>>();
    private HotbarRequest pendingHotbar;
    private CameraRequest pendingCamera;
    private long sequenceCounter;
    private long persistentSeqCounter;

    private final Set<LogicalKey> activeVirtualKeys = EnumSet.noneOf(LogicalKey.class);
    private final Set<LogicalKey> lastPlayerOverriddenKeys = EnumSet.noneOf(LogicalKey.class);
    private final Set<LogicalKey> lastSuppressedRealKeys = EnumSet.noneOf(LogicalKey.class);
    private boolean cameraOverriddenByPlayer;
    private String lastHotbarWinnerThreadId;
    private String lastCameraWinnerThreadId;

    public void beginTick() {
        pendingKeys.clear();
        pendingHotbar = null;
        pendingCamera = null;
        sequenceCounter = 0L;
        lastPlayerOverriddenKeys.clear();
        lastSuppressedRealKeys.clear();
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

    public void setPersistentKeyDown(String threadId, int priority, LogicalKey key, boolean down) {
        if (threadId == null || key == null) {
            return;
        }
        if (down) {
            Map<LogicalKey, KeyRequest> map = persistentKeys.get(threadId);
            if (map == null) {
                map = new EnumMap<LogicalKey, KeyRequest>(LogicalKey.class);
                persistentKeys.put(threadId, map);
            }
            map.put(key, new KeyRequest(threadId, priority, true, persistentSeqCounter++));
        } else {
            Map<LogicalKey, KeyRequest> map = persistentKeys.get(threadId);
            if (map != null) {
                map.remove(key);
                if (map.isEmpty()) {
                    persistentKeys.remove(threadId);
                }
            }
        }
    }

    public void releaseThreadPersistentKeys(String threadId) {
        if (threadId != null) {
            persistentKeys.remove(threadId);
        }
    }

    public void releasePersistentKeyGlobally(LogicalKey key) {
        if (key == null) {
            return;
        }
        java.util.Iterator<Map.Entry<String, Map<LogicalKey, KeyRequest>>> it = persistentKeys.entrySet().iterator();
        while (it.hasNext()) {
            Map<LogicalKey, KeyRequest> map = it.next().getValue();
            map.remove(key);
            if (map.isEmpty()) {
                it.remove();
            }
        }
    }

    public void releaseAllPersistentKeys() {
        persistentKeys.clear();
    }

    public boolean requestHotbarSlot(String threadId, int priority, int slotIndex) {
        if (slotIndex < 0 || slotIndex > 8) {
            return false;
        }
        long seq = sequenceCounter++;
        if (pendingHotbar == null || winsOver(priority, seq, pendingHotbar.priority, pendingHotbar.sequence)) {
            pendingHotbar = new HotbarRequest(threadId, priority, slotIndex, seq);
            return true;
        }
        return false;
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
            pendingCamera = new CameraRequest(
                    threadId, priority, CameraKind.ABSOLUTE, targetYaw, targetPitch, null, clampedDuration, seq);
        }
    }

    public void requestSmoothLookRelative(
            String threadId,
            int priority,
            float deltaYaw,
            float deltaPitch,
            int durationTicks
    ) {
        long seq = sequenceCounter++;
        int clampedDuration = Math.max(1, durationTicks);
        if (pendingCamera == null || winsOver(priority, seq, pendingCamera.priority, pendingCamera.sequence)) {
            pendingCamera = new CameraRequest(
                    threadId, priority, CameraKind.RELATIVE, deltaYaw, deltaPitch, null, clampedDuration, seq);
        }
    }

    public void requestLookAt(
            String threadId,
            int priority,
            Vec3d targetPos,
            int durationTicks
    ) {
        if (targetPos == null) {
            return;
        }
        long seq = sequenceCounter++;
        int clampedDuration = Math.max(1, durationTicks);
        if (pendingCamera == null || winsOver(priority, seq, pendingCamera.priority, pendingCamera.sequence)) {
            pendingCamera = new CameraRequest(
                    threadId, priority, CameraKind.LOOK_AT, 0.0f, 0.0f, targetPos, clampedDuration, seq);
        }
    }

    public void commitTick(IMcBridge bridge, boolean suppressWorldInputs) {
        commitTick(bridge, suppressWorldInputs, LifecycleConfig.InputArbitrationPolicy.SCRIPT_FIRST);
    }

    public void commitTick(
            IMcBridge bridge,
            boolean suppressWorldInputs,
            LifecycleConfig.InputArbitrationPolicy policy
    ) {
        LifecycleConfig.InputArbitrationPolicy effectivePolicy =
                policy == null ? LifecycleConfig.InputArbitrationPolicy.SCRIPT_FIRST : policy;
        activeVirtualKeys.clear();
        lastPlayerOverriddenKeys.clear();
        lastSuppressedRealKeys.clear();
        cameraOverriddenByPlayer = false;
        lastHotbarWinnerThreadId = null;
        lastCameraWinnerThreadId = null;

        if (suppressWorldInputs) {
            for (LogicalKey key : LogicalKey.values()) {
                bridge.setVirtualKeyState(key, false);
                bridge.setSuppressedRealKey(key, false);
            }
            bridge.setScriptCameraActive(false);
            return;
        }

        // Merge persistent non-blocking key holds with per-tick transient key requests.
        Map<LogicalKey, KeyRequest> merged = new EnumMap<LogicalKey, KeyRequest>(LogicalKey.class);
        for (Map<LogicalKey, KeyRequest> map : persistentKeys.values()) {
            for (Map.Entry<LogicalKey, KeyRequest> entry : map.entrySet()) {
                LogicalKey key = entry.getKey();
                KeyRequest req = entry.getValue();
                KeyRequest existing = merged.get(key);
                if (existing == null || winsOver(req.priority, req.sequence, existing.priority, existing.sequence)) {
                    merged.put(key, req);
                }
            }
        }
        for (Map.Entry<LogicalKey, KeyRequest> entry : pendingKeys.entrySet()) {
            LogicalKey key = entry.getKey();
            KeyRequest req = entry.getValue();
            KeyRequest existing = merged.get(key);
            if (existing == null || winsOver(req.priority, req.sequence, existing.priority, existing.sequence)) {
                merged.put(key, req);
            }
        }

        // 1. Resolve virtual vs virtual opposing key pairs (higher priority wins).
        Map<LogicalKey, KeyRequest> resolved = new EnumMap<LogicalKey, KeyRequest>(LogicalKey.class);
        for (Map.Entry<LogicalKey, KeyRequest> entry : merged.entrySet()) {
            LogicalKey key = entry.getKey();
            KeyRequest req = entry.getValue();
            if (!req.down) {
                continue;
            }
            LogicalKey opposite = key.getOpposite();
            if (opposite != null) {
                KeyRequest oppReq = merged.get(opposite);
                if (oppReq != null && oppReq.down && winsOver(oppReq.priority, oppReq.sequence, req.priority, req.sequence)) {
                    continue;
                }
            }
            resolved.put(key, req);
        }

        // 2. Apply policy: SCRIPT_FIRST blocks only conflicting opposing real keys; PLAYER_FIRST yields on conflict.
        boolean scriptFirst = (effectivePolicy == LifecycleConfig.InputArbitrationPolicy.SCRIPT_FIRST);
        for (LogicalKey key : LogicalKey.values()) {
            KeyRequest winner = resolved.get(key);
            boolean desiredDown = winner != null && winner.down;
            if (!scriptFirst && desiredDown) {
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
        if (scriptFirst) {
            for (LogicalKey key : activeVirtualKeys) {
                LogicalKey opposite = key.getOpposite();
                if (opposite != null && !activeVirtualKeys.contains(opposite)) {
                    lastSuppressedRealKeys.add(opposite);
                }
            }
        }
        for (LogicalKey key : LogicalKey.values()) {
            bridge.setSuppressedRealKey(key, lastSuppressedRealKeys.contains(key));
        }

        // 3. Hotbar arbitration (highest priority wins).
        if (pendingHotbar != null) {
            bridge.selectHotbarSlot(pendingHotbar.slotIndex);
            lastHotbarWinnerThreadId = pendingHotbar.threadId;
        }

        // 4. Camera arbitration.
        if (pendingCamera != null) {
            if (!scriptFirst && bridge.wasPlayerMouseMovedThisTick()) {
                cameraOverriddenByPlayer = true;
                bridge.setScriptCameraActive(false);
            } else {
                bridge.setScriptCameraActive(scriptFirst);
                switch (pendingCamera.kind) {
                    case RELATIVE:
                        bridge.requestSmoothLookRelative(
                                pendingCamera.targetYaw,
                                pendingCamera.targetPitch,
                                pendingCamera.durationTicks
                        );
                        break;
                    case LOOK_AT:
                        bridge.requestLookAt(pendingCamera.lookAtPos, pendingCamera.durationTicks);
                        break;
                    default:
                        bridge.requestSmoothLook(
                                pendingCamera.targetYaw,
                                pendingCamera.targetPitch,
                                pendingCamera.durationTicks
                        );
                        break;
                }
                lastCameraWinnerThreadId = pendingCamera.threadId;
            }
        } else {
            bridge.setScriptCameraActive(false);
        }
    }

    public void releaseAll(IMcBridge bridge) {
        pendingKeys.clear();
        persistentKeys.clear();
        pendingHotbar = null;
        pendingCamera = null;
        activeVirtualKeys.clear();
        lastPlayerOverriddenKeys.clear();
        lastSuppressedRealKeys.clear();
        cameraOverriddenByPlayer = false;
        lastHotbarWinnerThreadId = null;
        lastCameraWinnerThreadId = null;
        for (LogicalKey key : LogicalKey.values()) {
            bridge.setVirtualKeyState(key, false);
            bridge.setSuppressedRealKey(key, false);
        }
        bridge.setScriptCameraActive(false);
        bridge.releaseAllRawInputs();
        bridge.getExternalPathing().cancel();
    }

    public Set<LogicalKey> getActiveVirtualKeys() {
        return Collections.unmodifiableSet(EnumSet.copyOf(activeVirtualKeys));
    }

    public Set<LogicalKey> getLastPlayerOverriddenKeys() {
        return Collections.unmodifiableSet(EnumSet.copyOf(lastPlayerOverriddenKeys));
    }

    public Set<LogicalKey> getLastSuppressedRealKeys() {
        return Collections.unmodifiableSet(EnumSet.copyOf(lastSuppressedRealKeys));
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
