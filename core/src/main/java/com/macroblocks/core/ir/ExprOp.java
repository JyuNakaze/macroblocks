package com.macroblocks.core.ir;

/**
 * Pure expression opcodes evaluated against the VM and IMcBridge.
 */
public enum ExprOp {
    // Constants
    CONST_NUMBER,
    CONST_BOOL,
    CONST_STRING,
    CONST_VEC3,

    // Variables & Lists
    GET_VAR,
    LIST_GET,
    LIST_LENGTH,

    // Math
    ADD,
    SUB,
    MUL,
    DIV,
    MOD,
    POW,
    NEG,
    ABS,
    FLOOR,
    CEIL,
    ROUND,
    SQRT,
    MIN,
    MAX,

    // String
    CONCAT,
    STR_LENGTH,

    // Vector3
    VEC3_X,
    VEC3_Y,
    VEC3_Z,
    VEC3_ADD,
    VEC3_SUB,
    VEC3_SCALE,
    VEC3_LENGTH,
    VEC3_DISTANCE,

    // Comparison & Logic
    EQ,
    NEQ,
    LT,
    LTE,
    GT,
    GTE,
    AND,
    OR,
    XOR,
    NOT,

    // Player & World queries
    GET_PLAYER_POS,
    GET_PLAYER_YAW,
    GET_PLAYER_PITCH,
    GET_PLAYER_HEALTH,
    GET_PLAYER_HUNGER,
    FIND_HOTBAR_SLOT,
    FIND_INVENTORY_SLOT,
    GET_TARGETED_BLOCK,
    IS_KEY_DOWN,
    IS_GUI_OPEN,
    IS_WINDOW_FOCUSED
}
