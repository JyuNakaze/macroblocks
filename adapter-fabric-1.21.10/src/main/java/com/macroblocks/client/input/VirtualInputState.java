package com.macroblocks.client.input;

import com.macroblocks.core.bridge.LogicalKey;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;

import java.util.Collections;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.Map;
import java.util.Set;

/**
 * Tracks virtual key states and suppressed conflicting real keys produced by the core scheduler.
 */
public final class VirtualInputState {
    private static final VirtualInputState INSTANCE = new VirtualInputState();

    private final EnumMap<LogicalKey, Boolean> virtualKeyStates = new EnumMap<>(LogicalKey.class);
    private final EnumSet<LogicalKey> suppressedRealKeys = EnumSet.noneOf(LogicalKey.class);

    private VirtualInputState() {
        for (LogicalKey key : LogicalKey.values()) {
            virtualKeyStates.put(key, Boolean.FALSE);
        }
    }

    public static VirtualInputState getInstance() {
        return INSTANCE;
    }

    public void setVirtualKeyState(LogicalKey key, boolean down) {
        if (key == null) {
            return;
        }
        boolean wasDown = Boolean.TRUE.equals(virtualKeyStates.get(key));
        virtualKeyStates.put(key, Boolean.valueOf(down));

        if (!wasDown && down && isClickDrivenKey(key) && !isRealKeySuppressed(key)) {
            KeyMapping mapping = resolveMapping(key);
            if (mapping instanceof KeyMappingAccess access) {
                access.macroblocks$queueVirtualClick();
            }
        }
    }

    public void setSuppressedRealKey(LogicalKey key, boolean suppressed) {
        if (key == null) {
            return;
        }
        if (suppressed) {
            suppressedRealKeys.add(key);
        } else {
            suppressedRealKeys.remove(key);
        }
    }

    public boolean isRealKeySuppressed(LogicalKey key) {
        return key != null && suppressedRealKeys.contains(key);
    }

    public boolean isMappingSuppressed(KeyMapping mapping) {
        LogicalKey key = resolveLogicalKey(mapping);
        return key != null && suppressedRealKeys.contains(key);
    }

    public boolean isRealKeyDown(LogicalKey key) {
        KeyMapping mapping = resolveMapping(key);
        if (mapping instanceof KeyMappingAccess access) {
            return access.macroblocks$isRealDown();
        }
        return false;
    }

    public boolean isVirtualKeyEffective(KeyMapping mapping) {
        LogicalKey key = resolveLogicalKey(mapping);
        if (key == null) {
            return false;
        }
        return Boolean.TRUE.equals(virtualKeyStates.get(key));
    }

    /**
     * Returns true when a physical GLFW key corresponds to a logical action key currently controlled
     * (or opposed/suppressed) by a higher-priority logical script action.
     */
    public boolean isPhysicalKeyBlockedByLogicalAction(int glfwKeyCode) {
        for (LogicalKey key : LogicalKey.values()) {
            boolean controlled = Boolean.TRUE.equals(virtualKeyStates.get(key)) || suppressedRealKeys.contains(key);
            if (!controlled) {
                continue;
            }
            KeyMapping mapping = resolveMapping(key);
            if (mapping != null) {
                String saved = mapping.saveString();
                InputConstants.Key bound = InputConstants.getKey(saved);
                if (bound != null && bound.getType() == InputConstants.Type.KEYSYM && bound.getValue() == glfwKeyCode) {
                    return true;
                }
            }
        }
        return false;
    }

    public void releaseAll() {
        for (LogicalKey key : LogicalKey.values()) {
            virtualKeyStates.put(key, Boolean.FALSE);
        }
        suppressedRealKeys.clear();
    }

    public Set<LogicalKey> getActiveVirtualKeys() {
        EnumSet<LogicalKey> active = EnumSet.noneOf(LogicalKey.class);
        for (Map.Entry<LogicalKey, Boolean> entry : virtualKeyStates.entrySet()) {
            if (Boolean.TRUE.equals(entry.getValue())) {
                active.add(entry.getKey());
            }
        }
        return Collections.unmodifiableSet(active);
    }

    private static boolean isClickDrivenKey(LogicalKey key) {
        return switch (key) {
            case USE, ATTACK, DROP, SWAP_OFFHAND, PICK_ITEM -> true;
            default -> false;
        };
    }

    private static KeyMapping resolveMapping(LogicalKey key) {
        if (key == null) {
            return null;
        }
        Minecraft client = Minecraft.getInstance();
        if (client == null || client.options == null) {
            return null;
        }
        Options options = client.options;
        return switch (key) {
            case FORWARD -> options.keyUp;
            case BACK -> options.keyDown;
            case LEFT -> options.keyLeft;
            case RIGHT -> options.keyRight;
            case JUMP -> options.keyJump;
            case SNEAK -> options.keyShift;
            case SPRINT -> options.keySprint;
            case ATTACK -> options.keyAttack;
            case USE -> options.keyUse;
            case DROP -> options.keyDrop;
            case SWAP_OFFHAND -> options.keySwapOffhand;
            case PICK_ITEM -> options.keyPickItem;
        };
    }

    private static LogicalKey resolveLogicalKey(KeyMapping mapping) {
        if (mapping == null) {
            return null;
        }
        Minecraft client = Minecraft.getInstance();
        if (client == null || client.options == null) {
            return null;
        }
        Options options = client.options;
        if (mapping == options.keyUp) return LogicalKey.FORWARD;
        if (mapping == options.keyDown) return LogicalKey.BACK;
        if (mapping == options.keyLeft) return LogicalKey.LEFT;
        if (mapping == options.keyRight) return LogicalKey.RIGHT;
        if (mapping == options.keyJump) return LogicalKey.JUMP;
        if (mapping == options.keyShift) return LogicalKey.SNEAK;
        if (mapping == options.keySprint) return LogicalKey.SPRINT;
        if (mapping == options.keyAttack) return LogicalKey.ATTACK;
        if (mapping == options.keyUse) return LogicalKey.USE;
        if (mapping == options.keyDrop) return LogicalKey.DROP;
        if (mapping == options.keySwapOffhand) return LogicalKey.SWAP_OFFHAND;
        if (mapping == options.keyPickItem) return LogicalKey.PICK_ITEM;
        return null;
    }
}
