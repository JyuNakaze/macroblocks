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
    RANDOM_RANGE,
    MATH_UNARY,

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
    VEC3_UNARY,
    VEC3_BINARY,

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

    // Legacy Player & World queries (retained for backward compatibility)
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
    IS_WINDOW_FOCUSED,

    // Aggregated Information queries
    INFO_PLAYER,
    INFO_NAV,
    INFO_PLAYER_STATE,
    INFO_EFFECT,
    INFO_HAS_EFFECT,
    INFO_HAND,
    INFO_ARMOR,
    INFO_SLOT,
    INFO_ITEM,
    INFO_TARGET,
    INFO_BLOCK_AT,
    INFO_BLOCK_STATE,
    INFO_FIND_BLOCK,
    INFO_NEAREST_ENTITY,
    INFO_NEAREST_ENTITY_STATE,
    INFO_WORLD,
    INFO_CLIENT_STATE,

    // Optional Baritone pathing status query
    INFO_BARITONE_RUNNING
}
