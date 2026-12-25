package com.macroblocks.core.bridge;

import com.macroblocks.core.value.MacroValue;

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

    default boolean isPhysicalKeyComboDown(String keyCombo) {
        return false;
    }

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

    default void setHudDisplay(String key, MacroValue value) {
    }

    default void clearHudDisplays() {
    }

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

    // Aggregated Information Queries (Java 8 defaults for adapter compatibility)
    default MacroValue queryPlayerInfo(String prop) {
        if ("HUNGER".equals(prop)) {
            return MacroValue.ofNumber(getPlayerHunger());
        }
        if ("HEALTH".equals(prop)) {
            return MacroValue.ofNumber(getPlayerHealth());
        }
        if ("GAME_MODE".equals(prop)) {
            return MacroValue.ofString("");
        }
        return MacroValue.ofNumber(0.0);
    }

    default MacroValue queryNavInfo(String prop) {
        if ("POS".equals(prop) || "EYE_POS".equals(prop)) {
            return MacroValue.ofVector3(getPlayerPos());
        }
        if ("LOOK_VEC".equals(prop) || "VELOCITY".equals(prop)) {
            return MacroValue.ofVector3(Vec3d.ZERO);
        }
        if ("YAW".equals(prop)) {
            return MacroValue.ofNumber(getPlayerYaw());
        }
        if ("PITCH".equals(prop)) {
            return MacroValue.ofNumber(getPlayerPitch());
        }
        return MacroValue.ofNumber(0.0);
    }

    default boolean queryPlayerState(String prop) {
        return false;
    }

    default double queryEffectInfo(String effectId, String prop) {
        return 0.0;
    }

    default boolean hasStatusEffect(String effectId) {
        return false;
    }

    default MacroValue queryHandInfo(String prop) {
        if ("MAIN_ITEM".equals(prop) || "OFF_ITEM".equals(prop) || "MAIN_NAME".equals(prop)) {
            return MacroValue.ofString("");
        }
        if ("CONTAINER_SLOTS".equals(prop)) {
            return MacroValue.ofNumber(getOpenContainerSlotCount());
        }
        return MacroValue.ofNumber(0.0);
    }

    default MacroValue queryArmorInfo(String armorSlot, String prop) {
        if ("ITEM_ID".equals(prop)) {
            return MacroValue.ofString("");
        }
        return MacroValue.ofNumber(0.0);
    }

    default MacroValue querySlotInfo(int slotIndex, String prop) {
        if ("ITEM_ID".equals(prop)) {
            return MacroValue.ofString("");
        }
        return MacroValue.ofNumber(0.0);
    }

    default MacroValue querySlotInfo(String region, int slotIndex, String prop) {
        if (region == null || region.isEmpty() || "PLAYER".equals(region)) {
            return querySlotInfo(slotIndex, prop);
        }
        if ("ITEM_ID".equals(prop)) {
            return MacroValue.ofString("");
        }
        return MacroValue.ofNumber(0.0);
    }

    default int getOpenContainerSlotCount() {
        return 0;
    }

    // Script-first arbitration, camera, raw input, slots, interaction & utility (Java 8 defaults)
    default void setSuppressedRealKey(LogicalKey key, boolean suppressed) {
    }

    default void setScriptCameraActive(boolean active) {
    }

    default void requestSmoothLookRelative(float deltaYaw, float deltaPitch, int durationTicks) {
        requestSmoothLook(getPlayerYaw() + deltaYaw, Math.max(-90.0f, Math.min(90.0f, getPlayerPitch() + deltaPitch)), durationTicks);
    }

    default void requestLookAt(Vec3d targetPos, int durationTicks) {
        if (targetPos == null) {
            return;
        }
        Vec3d eye = getPlayerPos();
        double dx = targetPos.x - eye.x;
        double dy = targetPos.y - eye.y;
        double dz = targetPos.z - eye.z;
        double horiz = Math.sqrt(dx * dx + dz * dz);
        float yaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
        float pitch = (float) Math.max(-90.0, Math.min(90.0, -Math.toDegrees(Math.atan2(dy, horiz))));
        requestSmoothLook(yaw, pitch, durationTicks);
    }

    default void setCameraPerspective(String perspective) {
    }

    default String validateCommandSyntax(String rawCommand) {
        return null;
    }

    default void sendRawKeyCombo(String combo, String mode) {
    }

    default void sendRawMouseAction(String button, String mode) {
    }

    default void sendRawMouseMove(double x, double y, String mode) {
    }

    default void releaseAllRawInputs() {
    }

    default void moveSlotItems(String fromRegion, int fromSlot, String toRegion, int toSlot, int count) {
    }

    default void quickMoveSlot(String region, int slotIndex) {
    }

    default void performHandAction(String mode) {
    }

    default void interactBlockAt(Vec3d pos, String face) {
    }

    /**
     * Performs a block action at the target position:
     * INTERACT, PLACE_MAIN, PLACE_OFF, BREAK, or PUNCH.
     * Returns true only when a multi-tick BREAK operation is still in progress.
     */
    default boolean performBlockAction(Vec3d pos, String face, String action) {
        if (action == null || action.isEmpty() || "INTERACT".equals(action)) {
            interactBlockAt(pos, face);
        }
        return false;
    }

    /**
     * Cancels any ongoing block-breaking operation owned by the script runner.
     */
    default void stopBreakingBlock() {
    }

    default void interactNearestEntity(String category, double radius, String action) {
    }

    default void performSessionAction(String mode) {
    }

    default void showLocalNotification(String mode, String text) {
    }

    default void playLocalSound(String soundKey, float volume, float pitch) {
    }

    default void performClientUtility(String mode) {
    }

    default IExternalPathingBridge getExternalPathing() {
        return IExternalPathingBridge.NOOP;
    }

    default double queryItemInfo(String itemId, String prop) {
        if ("HOTBAR_SLOT".equals(prop)) {
            return findHotbarSlotByItemId(itemId);
        }
        if ("INV_SLOT".equals(prop)) {
            return findInventorySlotByItemId(itemId);
        }
        return 0.0;
    }

    default MacroValue queryTargetInfo(String prop, double maxDistance) {
        if ("BLOCK_ID".equals(prop)) {
            String id = getTargetedBlockId(maxDistance < 0.0 ? 128.0 : maxDistance);
            return MacroValue.ofString(id == null ? "" : id);
        }
        if ("HIT_TYPE".equals(prop)) {
            String id = getTargetedBlockId(maxDistance < 0.0 ? 128.0 : maxDistance);
            return MacroValue.ofString((id == null || id.isEmpty() || "minecraft:air".equals(id)) ? "MISS" : "BLOCK");
        }
        if ("BLOCK_POS".equals(prop) || "ENTITY_POS".equals(prop)) {
            return MacroValue.ofVector3(Vec3d.ZERO);
        }
        if ("DISTANCE".equals(prop)) {
            return MacroValue.ofNumber(-1.0);
        }
        return MacroValue.ofString("");
    }

    default MacroValue queryBlockAtInfo(Vec3d pos, String prop) {
        if ("BLOCK_ID".equals(prop) || "BIOME_ID".equals(prop)) {
            return MacroValue.ofString("");
        }
        return MacroValue.ofNumber(0.0);
    }

    default boolean queryBlockStateAt(Vec3d pos, String prop) {
        return false;
    }

    default MacroValue queryFindBlock(String blockId, double radius, String prop) {
        if ("NEAREST_POS".equals(prop)) {
            return MacroValue.ofVector3(Vec3d.ZERO);
        }
        if ("POS_LIST".equals(prop)) {
            return MacroValue.ofList(new com.macroblocks.core.value.MacroList(256));
        }
        return MacroValue.ofNumber(0.0);
    }

    default MacroValue queryNearestEntity(String category, double radius, String prop) {
        if ("POS".equals(prop) || "VELOCITY".equals(prop)) {
            return MacroValue.ofVector3(Vec3d.ZERO);
        }
        if ("DISTANCE".equals(prop)) {
            return MacroValue.ofNumber(-1.0);
        }
        if ("COUNT".equals(prop) || "YAW".equals(prop) || "PITCH".equals(prop)) {
            return MacroValue.ofNumber(0.0);
        }
        return MacroValue.ofString("");
    }

    default boolean queryNearestEntityState(String category, double radius, String prop) {
        return false;
    }

    default MacroValue queryWorldInfo(String prop) {
        if ("MC_VERSION".equals(prop)) {
            return MacroValue.ofString(getMinecraftVersion());
        }
        if ("ONLINE_PLAYERS".equals(prop)) {
            return MacroValue.ofList(new com.macroblocks.core.value.MacroList(256));
        }
        if ("DIMENSION".equals(prop) || "SERVER_NAME".equals(prop)
                || "LAST_CHAT".equals(prop) || "ACTION_BAR".equals(prop) || "TITLE".equals(prop)) {
            return MacroValue.ofString("");
        }
        return MacroValue.ofNumber(0.0);
    }

    default boolean queryClientState(String prop) {
        if ("GUI_OPEN".equals(prop)) {
            return isGuiOpen();
        }
        if ("WINDOW_FOCUSED".equals(prop)) {
            return isWindowFocused();
        }
        if ("MOUSE_MOVED".equals(prop)) {
            return wasPlayerMouseMovedThisTick();
        }
        return false;
    }
}
