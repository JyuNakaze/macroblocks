package com.macroblocks.core.bridge;

import java.nio.file.Path;
import java.util.Collections;
import java.util.List;

/**
 * Thin version-agnostic bridge between the pure Java 8 core engine and a Minecraft adapter.
 */
public interface IMcBridge {
    // Input & Camera
    void setVirtualKeyState(LogicalKey key, boolean down);

    boolean isRealKeyDown(LogicalKey key);

    void selectHotbarSlot(int slotIndex);

    void requestSmoothLook(float targetYaw, float targetPitch, int durationTicks);

    boolean wasPlayerMouseMovedThisTick();

    // Player & World Read
    Vec3d getPlayerPos();

    float getPlayerYaw();

    float getPlayerPitch();

    float getPlayerHealth();

    int getPlayerHunger();

    int findHotbarSlotByItemId(String itemId);

    int findInventorySlotByItemId(String itemId);

    boolean isValidItemId(String itemId);

    boolean isValidBlockId(String blockId);

    String getTargetedBlockId(double maxDistance);

    // System & Observability
    boolean isGuiOpen();

    boolean isWindowFocused();

    void showClientLog(String message, LogLevel level);

    String getMinecraftVersion();

    Path getVersionedConfigDir();

    // Sensitive Actions & Preflight Suggestions (Java 8 defaults)
    default void sendChatMessage(String message) {
    }

    default void runCommand(String command) {
    }

    default List<String> suggestItemIds(String query, int limit) {
        return Collections.emptyList();
    }

    default List<String> suggestBlockIds(String query, int limit) {
        return Collections.emptyList();
    }
}
