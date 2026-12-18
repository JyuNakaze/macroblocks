package com.macroblocks.core.bridge;

import java.util.Locale;

/**
 * Logical player action keys independent of Minecraft keybind internals.
 */
public enum LogicalKey {
    FORWARD,
    BACK,
    LEFT,
    RIGHT,
    JUMP,
    SNEAK,
    SPRINT,
    ATTACK,
    USE,
    DROP,
    SWAP_OFFHAND,
    PICK_ITEM;

    public static LogicalKey fromString(String raw) {
        if (raw == null) {
            throw new IllegalArgumentException("LogicalKey cannot be null");
        }
        String normalized = raw.trim().toUpperCase(Locale.ROOT);
        for (LogicalKey key : values()) {
            if (key.name().equals(normalized)) {
                return key;
            }
        }
        throw new IllegalArgumentException("Unknown LogicalKey: " + raw);
    }

    /**
     * Returns the directly opposing key (e.g. FORWARD <-> BACK), or null if none.
     */
    public LogicalKey getOpposite() {
        switch (this) {
            case FORWARD:
                return BACK;
            case BACK:
                return FORWARD;
            case LEFT:
                return RIGHT;
            case RIGHT:
                return LEFT;
            case ATTACK:
                return USE;
            case USE:
                return ATTACK;
            default:
                return null;
        }
    }
}
