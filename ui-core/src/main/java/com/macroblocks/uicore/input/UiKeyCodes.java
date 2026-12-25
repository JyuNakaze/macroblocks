package com.macroblocks.uicore.input;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

/**
 * Pure Java 8 keyboard constants and token helpers matching GLFW keycodes without any LWJGL dependency.
 */
public final class UiKeyCodes {
    public static final int KEY_SPACE = 32;
    public static final int KEY_APOSTROPHE = 39;
    public static final int KEY_COMMA = 44;
    public static final int KEY_MINUS = 45;
    public static final int KEY_PERIOD = 46;
    public static final int KEY_SLASH = 47;
    public static final int KEY_SEMICOLON = 59;
    public static final int KEY_EQUAL = 61;
    public static final int KEY_LEFT_BRACKET = 91;
    public static final int KEY_BACKSLASH = 92;
    public static final int KEY_RIGHT_BRACKET = 93;
    public static final int KEY_GRAVE_ACCENT = 96;

    public static final int KEY_ESCAPE = 256;
    public static final int KEY_ENTER = 257;
    public static final int KEY_TAB = 258;
    public static final int KEY_BACKSPACE = 259;
    public static final int KEY_INSERT = 260;
    public static final int KEY_DELETE = 261;
    public static final int KEY_RIGHT = 262;
    public static final int KEY_LEFT = 263;
    public static final int KEY_DOWN = 264;
    public static final int KEY_UP = 265;
    public static final int KEY_PAGE_UP = 266;
    public static final int KEY_PAGE_DOWN = 267;
    public static final int KEY_HOME = 268;
    public static final int KEY_END = 269;
    public static final int KEY_CAPS_LOCK = 280;
    public static final int KEY_KP_ENTER = 335;

    public static final int KEY_D = 68;
    public static final int KEY_F = 70;
    public static final int KEY_S = 83;
    public static final int KEY_Y = 89;
    public static final int KEY_Z = 90;
    public static final int KEY_LEFT_SHIFT = 340;
    public static final int KEY_LEFT_CONTROL = 341;
    public static final int KEY_LEFT_ALT = 342;
    public static final int KEY_LEFT_SUPER = 343;
    public static final int KEY_RIGHT_SHIFT = 344;
    public static final int KEY_RIGHT_CONTROL = 345;
    public static final int KEY_RIGHT_ALT = 346;
    public static final int KEY_RIGHT_SUPER = 347;

    public static final int MOD_SHIFT = 1;
    public static final int MOD_CONTROL = 2;
    public static final int MOD_ALT = 4;

    private UiKeyCodes() {
    }

    public static String keyCodeToToken(int keyCode) {
        if (keyCode >= 'A' && keyCode <= 'Z') {
            return String.valueOf((char) keyCode);
        }
        if (keyCode >= '0' && keyCode <= '9') {
            return String.valueOf((char) keyCode);
        }
        if (keyCode >= 290 && keyCode <= 313) {
            return "F" + (keyCode - 289);
        }
        if (keyCode >= 320 && keyCode <= 329) {
            return "NUM" + (keyCode - 320);
        }
        switch (keyCode) {
            case KEY_SPACE: return "SPACE";
            case KEY_APOSTROPHE: return "'";
            case KEY_COMMA: return ",";
            case KEY_MINUS: return "-";
            case KEY_PERIOD: return ".";
            case KEY_SLASH: return "/";
            case KEY_SEMICOLON: return ";";
            case KEY_EQUAL: return "=";
            case KEY_LEFT_BRACKET: return "[";
            case KEY_BACKSLASH: return "\\";
            case KEY_RIGHT_BRACKET: return "]";
            case KEY_GRAVE_ACCENT: return "`";
            case KEY_ESCAPE: return "ESC";
            case KEY_ENTER: return "ENTER";
            case KEY_TAB: return "TAB";
            case KEY_BACKSPACE: return "BACKSPACE";
            case KEY_INSERT: return "INSERT";
            case KEY_DELETE: return "DELETE";
            case KEY_RIGHT: return "RIGHT";
            case KEY_LEFT: return "LEFT";
            case KEY_DOWN: return "DOWN";
            case KEY_UP: return "UP";
            case KEY_PAGE_UP: return "PGUP";
            case KEY_PAGE_DOWN: return "PGDN";
            case KEY_HOME: return "HOME";
            case KEY_END: return "END";
            case KEY_CAPS_LOCK: return "CAPS";
            case KEY_KP_ENTER: return "NUM_ENTER";
            case KEY_LEFT_SHIFT: return "LSHIFT";
            case KEY_LEFT_CONTROL: return "LCTRL";
            case KEY_LEFT_ALT: return "LALT";
            case KEY_LEFT_SUPER: return "LSUPER";
            case KEY_RIGHT_SHIFT: return "RSHIFT";
            case KEY_RIGHT_CONTROL: return "RCTRL";
            case KEY_RIGHT_ALT: return "RALT";
            case KEY_RIGHT_SUPER: return "RSUPER";
            default: return "KEY_" + keyCode;
        }
    }

    public static boolean isModifierToken(String token) {
        return "LCTRL".equals(token) || "RCTRL".equals(token)
                || "LSHIFT".equals(token) || "RSHIFT".equals(token)
                || "LALT".equals(token) || "RALT".equals(token)
                || "LSUPER".equals(token) || "RSUPER".equals(token);
    }

    public static int modifierOrder(String token) {
        if ("LCTRL".equals(token) || "RCTRL".equals(token)) return 0;
        if ("LSHIFT".equals(token) || "RSHIFT".equals(token)) return 1;
        if ("LALT".equals(token) || "RALT".equals(token)) return 2;
        if ("LSUPER".equals(token) || "RSUPER".equals(token)) return 3;
        return 10;
    }

    public static String normalizeCombo(Collection<String> tokens) {
        if (tokens == null || tokens.isEmpty()) {
            return "";
        }
        List<String> list = new ArrayList<String>();
        for (String t : tokens) {
            if (t != null && !t.isEmpty() && !list.contains(t)) {
                list.add(t);
            }
        }
        Collections.sort(list, new Comparator<String>() {
            @Override
            public int compare(String a, String b) {
                int oa = modifierOrder(a);
                int ob = modifierOrder(b);
                if (oa != ob) {
                    return Integer.compare(oa, ob);
                }
                return a.compareTo(b);
            }
        });
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < list.size(); i++) {
            if (i > 0) {
                sb.append('+');
            }
            sb.append(list.get(i));
        }
        return sb.toString();
    }
}
