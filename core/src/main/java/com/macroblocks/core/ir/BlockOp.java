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
    YIELD,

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
    KEY_PRESS,
    SELECT_ITEM,
    SELECT_SLOT,
    SMOOTH_LOOK,
    LOG,
    SEND_CHAT,
    RUN_COMMAND,
    DROP_ITEM
}
