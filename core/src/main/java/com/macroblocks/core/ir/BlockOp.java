package com.macroblocks.core.ir;

/**
 * Statement block opcodes executed by the coroutine VM.
 */
public enum BlockOp {
    // Control flow
    IF,
    ELSE_IF,
    ELSE,
    WHILE,
    REPEAT,
    FOR,
    WAIT_TICKS,
    WAIT_UNTIL,
    BREAK,
    CONTINUE,
    STOP_THREAD,

    // Variables & Lists
    SET_VAR,
    CHANGE_VAR,
    LIST_APPEND,
    LIST_SET,
    LIST_REMOVE,
    LIST_CLEAR,

    // Custom blocks & Messaging
    CALL_CUSTOM,
    RETURN,
    BROADCAST,

    // Actions
    KEY_HOLD,
    SELECT_SLOT,
    LOG,
    DISPLAY,

    // Aggregated Actions
    KEY_ACTION,
    RAW_KEY,
    MOUSE_ACTION,
    MOUSE_MOVE,
    LOOK_ACTION,
    LOOK_AT,
    CAMERA_VIEW,
    MOVE_SLOT,
    QUICK_MOVE_SLOT,
    HAND_ACTION,
    INTERACT_BLOCK,
    INTERACT_ENTITY,
    CHAT_ACTION,
    SESSION_ACTION,
    NOTIFY_ACTION,
    PLAY_SOUND,
    CLIENT_ACTION,

    // Optional Baritone pathing integration (auto-unlocked when Baritone is installed)
    BARITONE_GOTO,
    BARITONE_MINE,
    BARITONE_TASK,
    BARITONE_FOLLOW
}
