package com.macroblocks.client.input;

import com.macroblocks.client.camera.SmoothCameraController;
import com.macroblocks.mixin.KeyboardHandlerInvoker;
import com.macroblocks.mixin.MouseHandlerInvoker;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonInfo;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * In-process AHK-style keyboard and mouse input simulator scoped strictly to Minecraft's window.
 * Priority is always LOWER than logical script actions and the real F8 kill switch.
 */
public final class RawInputController {
    private static final ThreadLocal<Boolean> SYNTHETIC_INPUT = ThreadLocal.withInitial(() -> Boolean.FALSE);
    private static final Set<Integer> HELD_KEYS = new LinkedHashSet<>();
    private static final Set<Integer> HELD_MOUSE_BUTTONS = new LinkedHashSet<>();

    private RawInputController() {
    }

    public static boolean isSyntheticInput() {
        return Boolean.TRUE.equals(SYNTHETIC_INPUT.get());
    }

    public static boolean isPhysicalKeyComboDown(String combo) {
        Minecraft client = Minecraft.getInstance();
        if (client == null || client.getWindow() == null) {
            return false;
        }
        List<Integer> codes = parseCombo(combo);
        if (codes.isEmpty()) {
            return false;
        }
        long window = client.getWindow().handle();
        for (int code : codes) {
            if (GLFW.glfwGetKey(window, code) != GLFW.GLFW_PRESS) {
                return false;
            }
        }
        return true;
    }

    public static void sendRawKeyCombo(String combo, String mode) {
        Minecraft client = Minecraft.getInstance();
        if (client == null || client.keyboardHandler == null || client.getWindow() == null) {
            return;
        }
        if ("RELEASE_ALL".equals(mode)) {
            releaseAll();
            return;
        }
        List<Integer> codes = parseCombo(combo);
        if (codes.isEmpty()) {
            return;
        }
        // Respect priority: logical script actions > AHK raw keys.
        List<Integer> allowed = new ArrayList<>(codes.size());
        for (int code : codes) {
            if (!VirtualInputState.getInstance().isPhysicalKeyBlockedByLogicalAction(code)) {
                allowed.add(code);
            }
        }
        if (allowed.isEmpty()) {
            return;
        }

        long window = client.getWindow().handle();
        KeyboardHandlerInvoker invoker = (KeyboardHandlerInvoker) client.keyboardHandler;
        int modifiers = computeModifiers(allowed);

        runSynthetic(() -> {
            if ("DOWN".equals(mode)) {
                for (int code : allowed) {
                    int scancode = safeScancode(code);
                    invoker.macroblocks$invokeKeyPress(window, InputConstants.PRESS, new KeyEvent(code, scancode, modifiers));
                    HELD_KEYS.add(code);
                }
            } else if ("UP".equals(mode)) {
                for (int i = allowed.size() - 1; i >= 0; i--) {
                    int code = allowed.get(i);
                    int scancode = safeScancode(code);
                    invoker.macroblocks$invokeKeyPress(window, InputConstants.RELEASE, new KeyEvent(code, scancode, modifiers));
                    HELD_KEYS.remove(code);
                }
            } else {
                // TAP: press in order, release in reverse order.
                for (int code : allowed) {
                    int scancode = safeScancode(code);
                    invoker.macroblocks$invokeKeyPress(window, InputConstants.PRESS, new KeyEvent(code, scancode, modifiers));
                }
                for (int i = allowed.size() - 1; i >= 0; i--) {
                    int code = allowed.get(i);
                    int scancode = safeScancode(code);
                    invoker.macroblocks$invokeKeyPress(window, InputConstants.RELEASE, new KeyEvent(code, scancode, modifiers));
                }
            }
        });
    }

    public static void sendRawMouseAction(String button, String mode) {
        Minecraft client = Minecraft.getInstance();
        if (client == null || client.mouseHandler == null || client.getWindow() == null) {
            return;
        }
        long window = client.getWindow().handle();
        MouseHandlerInvoker invoker = (MouseHandlerInvoker) client.mouseHandler;

        if ("SCROLL_UP".equals(button)) {
            runSynthetic(() -> invoker.macroblocks$invokeOnScroll(window, 0.0, 1.0));
            return;
        }
        if ("SCROLL_DOWN".equals(button)) {
            runSynthetic(() -> invoker.macroblocks$invokeOnScroll(window, 0.0, -1.0));
            return;
        }

        int glfwBtn = switch (button == null ? "LEFT" : button.toUpperCase(Locale.ROOT)) {
            case "RIGHT" -> GLFW.GLFW_MOUSE_BUTTON_RIGHT;
            case "MIDDLE" -> GLFW.GLFW_MOUSE_BUTTON_MIDDLE;
            default -> GLFW.GLFW_MOUSE_BUTTON_LEFT;
        };

        runSynthetic(() -> {
            if ("DOWN".equals(mode)) {
                invoker.macroblocks$invokeOnButton(window, new MouseButtonInfo(glfwBtn, 0), InputConstants.PRESS);
                HELD_MOUSE_BUTTONS.add(glfwBtn);
            } else if ("UP".equals(mode)) {
                invoker.macroblocks$invokeOnButton(window, new MouseButtonInfo(glfwBtn, 0), InputConstants.RELEASE);
                HELD_MOUSE_BUTTONS.remove(glfwBtn);
            } else {
                invoker.macroblocks$invokeOnButton(window, new MouseButtonInfo(glfwBtn, 0), InputConstants.PRESS);
                invoker.macroblocks$invokeOnButton(window, new MouseButtonInfo(glfwBtn, 0), InputConstants.RELEASE);
            }
        });
    }

    public static void sendRawMouseMove(double x, double y, String mode) {
        Minecraft client = Minecraft.getInstance();
        if (client == null || client.mouseHandler == null || client.getWindow() == null) {
            return;
        }
        if ("RELATIVE".equals(mode) && SmoothCameraController.getInstance().shouldSuppressPlayerMouse()) {
            // Smooth camera animations take priority over low-priority relative mouse nudges.
            return;
        }
        long window = client.getWindow().handle();
        MouseHandlerInvoker invoker = (MouseHandlerInvoker) client.mouseHandler;
        double targetX = "ABSOLUTE".equals(mode) ? x : (client.mouseHandler.xpos() + x);
        double targetY = "ABSOLUTE".equals(mode) ? y : (client.mouseHandler.ypos() + y);
        runSynthetic(() -> invoker.macroblocks$invokeOnMove(window, targetX, targetY));
    }

    public static void releaseAll() {
        Minecraft client = Minecraft.getInstance();
        if (client == null || client.getWindow() == null) {
            HELD_KEYS.clear();
            HELD_MOUSE_BUTTONS.clear();
            return;
        }
        long window = client.getWindow().handle();
        List<Integer> keysToRelease = new ArrayList<>(HELD_KEYS);
        List<Integer> buttonsToRelease = new ArrayList<>(HELD_MOUSE_BUTTONS);
        HELD_KEYS.clear();
        HELD_MOUSE_BUTTONS.clear();

        runSynthetic(() -> {
            if (client.keyboardHandler != null) {
                KeyboardHandlerInvoker keyInv = (KeyboardHandlerInvoker) client.keyboardHandler;
                for (int i = keysToRelease.size() - 1; i >= 0; i--) {
                    int code = keysToRelease.get(i);
                    keyInv.macroblocks$invokeKeyPress(window, InputConstants.RELEASE, new KeyEvent(code, safeScancode(code), 0));
                }
            }
            if (client.mouseHandler != null) {
                MouseHandlerInvoker mouseInv = (MouseHandlerInvoker) client.mouseHandler;
                for (int btn : buttonsToRelease) {
                    mouseInv.macroblocks$invokeOnButton(window, new MouseButtonInfo(btn, 0), InputConstants.RELEASE);
                }
            }
        });
    }

    private static void runSynthetic(Runnable action) {
        boolean prev = Boolean.TRUE.equals(SYNTHETIC_INPUT.get());
        SYNTHETIC_INPUT.set(Boolean.TRUE);
        try {
            action.run();
        } finally {
            SYNTHETIC_INPUT.set(Boolean.valueOf(prev));
        }
    }

    private static int safeScancode(int glfwKey) {
        try {
            return GLFW.glfwGetKeyScancode(glfwKey);
        } catch (Throwable ignored) {
            return 0;
        }
    }

    private static int computeModifiers(List<Integer> codes) {
        int mod = 0;
        for (int c : codes) {
            if (c == GLFW.GLFW_KEY_LEFT_SHIFT || c == GLFW.GLFW_KEY_RIGHT_SHIFT) mod |= GLFW.GLFW_MOD_SHIFT;
            if (c == GLFW.GLFW_KEY_LEFT_CONTROL || c == GLFW.GLFW_KEY_RIGHT_CONTROL) mod |= GLFW.GLFW_MOD_CONTROL;
            if (c == GLFW.GLFW_KEY_LEFT_ALT || c == GLFW.GLFW_KEY_RIGHT_ALT) mod |= GLFW.GLFW_MOD_ALT;
            if (c == GLFW.GLFW_KEY_LEFT_SUPER || c == GLFW.GLFW_KEY_RIGHT_SUPER) mod |= GLFW.GLFW_MOD_SUPER;
        }
        return mod;
    }

    private static List<Integer> parseCombo(String rawCombo) {
        List<Integer> out = new ArrayList<>();
        if (rawCombo == null || rawCombo.trim().isEmpty()) {
            return out;
        }
        String[] parts = rawCombo.split("\\+");
        for (String p : parts) {
            int code = tokenToGlfwKey(p.trim());
            if (code >= 0 && !out.contains(code)) {
                out.add(code);
            }
        }
        return out;
    }

    public static String glfwKeyToToken(int glfwKey) {
        if (glfwKey >= 'A' && glfwKey <= 'Z') {
            return String.valueOf((char) glfwKey);
        }
        if (glfwKey >= '0' && glfwKey <= '9') {
            return String.valueOf((char) glfwKey);
        }
        if (glfwKey >= GLFW.GLFW_KEY_F1 && glfwKey <= GLFW.GLFW_KEY_F24) {
            return "F" + (glfwKey - GLFW.GLFW_KEY_F1 + 1);
        }
        if (glfwKey >= GLFW.GLFW_KEY_KP_0 && glfwKey <= GLFW.GLFW_KEY_KP_9) {
            return "NUM" + (glfwKey - GLFW.GLFW_KEY_KP_0);
        }
        return switch (glfwKey) {
            case GLFW.GLFW_KEY_SPACE -> "SPACE";
            case GLFW.GLFW_KEY_APOSTROPHE -> "'";
            case GLFW.GLFW_KEY_COMMA -> ",";
            case GLFW.GLFW_KEY_MINUS -> "-";
            case GLFW.GLFW_KEY_PERIOD -> ".";
            case GLFW.GLFW_KEY_SLASH -> "/";
            case GLFW.GLFW_KEY_SEMICOLON -> ";";
            case GLFW.GLFW_KEY_EQUAL -> "=";
            case GLFW.GLFW_KEY_LEFT_BRACKET -> "[";
            case GLFW.GLFW_KEY_BACKSLASH -> "\\";
            case GLFW.GLFW_KEY_RIGHT_BRACKET -> "]";
            case GLFW.GLFW_KEY_GRAVE_ACCENT -> "`";
            case GLFW.GLFW_KEY_ESCAPE -> "ESC";
            case GLFW.GLFW_KEY_ENTER -> "ENTER";
            case GLFW.GLFW_KEY_TAB -> "TAB";
            case GLFW.GLFW_KEY_BACKSPACE -> "BACKSPACE";
            case GLFW.GLFW_KEY_INSERT -> "INSERT";
            case GLFW.GLFW_KEY_DELETE -> "DELETE";
            case GLFW.GLFW_KEY_RIGHT -> "RIGHT";
            case GLFW.GLFW_KEY_LEFT -> "LEFT";
            case GLFW.GLFW_KEY_DOWN -> "DOWN";
            case GLFW.GLFW_KEY_UP -> "UP";
            case GLFW.GLFW_KEY_PAGE_UP -> "PGUP";
            case GLFW.GLFW_KEY_PAGE_DOWN -> "PGDN";
            case GLFW.GLFW_KEY_HOME -> "HOME";
            case GLFW.GLFW_KEY_END -> "END";
            case GLFW.GLFW_KEY_CAPS_LOCK -> "CAPS";
            case GLFW.GLFW_KEY_KP_ENTER -> "NUM_ENTER";
            case GLFW.GLFW_KEY_LEFT_SHIFT -> "LSHIFT";
            case GLFW.GLFW_KEY_LEFT_CONTROL -> "LCTRL";
            case GLFW.GLFW_KEY_LEFT_ALT -> "LALT";
            case GLFW.GLFW_KEY_LEFT_SUPER -> "LSUPER";
            case GLFW.GLFW_KEY_RIGHT_SHIFT -> "RSHIFT";
            case GLFW.GLFW_KEY_RIGHT_CONTROL -> "RCTRL";
            case GLFW.GLFW_KEY_RIGHT_ALT -> "RALT";
            case GLFW.GLFW_KEY_RIGHT_SUPER -> "RSUPER";
            default -> "KEY_" + glfwKey;
        };
    }

    public static int tokenToGlfwKey(String raw) {
        if (raw == null || raw.isEmpty()) {
            return -1;
        }
        String normalized = com.macroblocks.core.runtime.ScriptScheduler.normalizeLegacyMcKey(raw);
        String t = normalized.toUpperCase(Locale.ROOT);
        if (t.length() == 1) {
            char c = t.charAt(0);
            if (c >= 'A' && c <= 'Z') return c;
            if (c >= '0' && c <= '9') return c;
            return switch (c) {
                case '\'' -> GLFW.GLFW_KEY_APOSTROPHE;
                case ',' -> GLFW.GLFW_KEY_COMMA;
                case '-' -> GLFW.GLFW_KEY_MINUS;
                case '.' -> GLFW.GLFW_KEY_PERIOD;
                case '/' -> GLFW.GLFW_KEY_SLASH;
                case ';' -> GLFW.GLFW_KEY_SEMICOLON;
                case '=' -> GLFW.GLFW_KEY_EQUAL;
                case '[' -> GLFW.GLFW_KEY_LEFT_BRACKET;
                case '\\' -> GLFW.GLFW_KEY_BACKSLASH;
                case ']' -> GLFW.GLFW_KEY_RIGHT_BRACKET;
                case '`' -> GLFW.GLFW_KEY_GRAVE_ACCENT;
                default -> -1;
            };
        }
        if (t.startsWith("F") && t.length() <= 3) {
            try {
                int f = Integer.parseInt(t.substring(1));
                if (f >= 1 && f <= 25) {
                    return GLFW.GLFW_KEY_F1 + (f - 1);
                }
            } catch (NumberFormatException ignored) {
            }
        }
        if (t.startsWith("NUM") && t.length() == 4) {
            try {
                int n = Integer.parseInt(t.substring(3));
                if (n >= 0 && n <= 9) {
                    return GLFW.GLFW_KEY_KP_0 + n;
                }
            } catch (NumberFormatException ignored) {
            }
        }
        if (t.startsWith("KEY_")) {
            try {
                return Integer.parseInt(t.substring(4));
            } catch (NumberFormatException ignored) {
            }
        }
        return switch (t) {
            case "SPACE" -> GLFW.GLFW_KEY_SPACE;
            case "ESC", "ESCAPE" -> GLFW.GLFW_KEY_ESCAPE;
            case "ENTER" -> GLFW.GLFW_KEY_ENTER;
            case "NUM_ENTER" -> GLFW.GLFW_KEY_KP_ENTER;
            case "TAB" -> GLFW.GLFW_KEY_TAB;
            case "BACKSPACE" -> GLFW.GLFW_KEY_BACKSPACE;
            case "INSERT" -> GLFW.GLFW_KEY_INSERT;
            case "DELETE" -> GLFW.GLFW_KEY_DELETE;
            case "RIGHT" -> GLFW.GLFW_KEY_RIGHT;
            case "LEFT" -> GLFW.GLFW_KEY_LEFT;
            case "DOWN" -> GLFW.GLFW_KEY_DOWN;
            case "UP" -> GLFW.GLFW_KEY_UP;
            case "PGUP" -> GLFW.GLFW_KEY_PAGE_UP;
            case "PGDN" -> GLFW.GLFW_KEY_PAGE_DOWN;
            case "HOME" -> GLFW.GLFW_KEY_HOME;
            case "END" -> GLFW.GLFW_KEY_END;
            case "CAPS" -> GLFW.GLFW_KEY_CAPS_LOCK;
            case "LSHIFT", "SHIFT" -> GLFW.GLFW_KEY_LEFT_SHIFT;
            case "RSHIFT" -> GLFW.GLFW_KEY_RIGHT_SHIFT;
            case "LCTRL", "CTRL" -> GLFW.GLFW_KEY_LEFT_CONTROL;
            case "RCTRL" -> GLFW.GLFW_KEY_RIGHT_CONTROL;
            case "LALT", "ALT" -> GLFW.GLFW_KEY_LEFT_ALT;
            case "RALT" -> GLFW.GLFW_KEY_RIGHT_ALT;
            case "LSUPER", "SUPER" -> GLFW.GLFW_KEY_LEFT_SUPER;
            case "RSUPER" -> GLFW.GLFW_KEY_RIGHT_SUPER;
            default -> -1;
        };
    }
}
