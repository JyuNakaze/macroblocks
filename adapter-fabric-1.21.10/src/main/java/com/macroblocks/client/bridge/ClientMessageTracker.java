package com.macroblocks.client.bridge;

/**
 * Lightweight client-side cache for the latest chat, action-bar, and title messages.
 */
public final class ClientMessageTracker {
    private static volatile String lastChatMessage = "";
    private static volatile String lastActionBar = "";
    private static volatile String lastTitle = "";

    private ClientMessageTracker() {
    }

    public static String getLastChatMessage() {
        return lastChatMessage;
    }

    public static void setLastChatMessage(String msg) {
        lastChatMessage = msg == null ? "" : msg;
    }

    public static String getLastActionBar() {
        return lastActionBar;
    }

    public static void setLastActionBar(String msg) {
        lastActionBar = msg == null ? "" : msg;
    }

    public static String getLastTitle() {
        return lastTitle;
    }

    public static void setLastTitle(String msg) {
        lastTitle = msg == null ? "" : msg;
    }

    public static void clear() {
        lastChatMessage = "";
        lastActionBar = "";
        lastTitle = "";
    }
}
