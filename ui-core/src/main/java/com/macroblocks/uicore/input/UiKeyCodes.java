package com.macroblocks.uicore.input;

/**
 * Pure Java 8 keyboard constants matching GLFW keycodes without any LWJGL dependency.
 */
public final class UiKeyCodes {
    public static final int KEY_ESCAPE = 256;
    public static final int KEY_ENTER = 257;
    public static final int KEY_TAB = 258;
    public static final int KEY_BACKSPACE = 259;
    public static final int KEY_DELETE = 261;
    public static final int KEY_RIGHT = 262;
    public static final int KEY_LEFT = 263;
    public static final int KEY_HOME = 268;
    public static final int KEY_END = 269;
    public static final int KEY_KP_ENTER = 335;

    public static final int KEY_D = 68;
    public static final int KEY_S = 83;
    public static final int KEY_Y = 89;
    public static final int KEY_Z = 90;
    public static final int KEY_LEFT_ALT = 342;
    public static final int KEY_RIGHT_ALT = 346;

    public static final int MOD_SHIFT = 1;
    public static final int MOD_CONTROL = 2;
    public static final int MOD_ALT = 4;

    private UiKeyCodes() {
    }
}
