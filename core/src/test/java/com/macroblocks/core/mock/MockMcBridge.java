package com.macroblocks.core.mock;

import com.macroblocks.core.bridge.IMcBridge;
import com.macroblocks.core.bridge.LogLevel;
import com.macroblocks.core.bridge.LogicalKey;
import com.macroblocks.core.bridge.Vec3d;
import com.macroblocks.core.validation.IdSuggestionMatcher;

import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Programmable mock IMcBridge for deterministic M0 unit testing.
 */
public final class MockMcBridge implements IMcBridge {
    public static final class LookRequestRecord {
        public final float targetYaw;
        public final float targetPitch;
        public final int durationTicks;

        public LookRequestRecord(float targetYaw, float targetPitch, int durationTicks) {
            this.targetYaw = targetYaw;
            this.targetPitch = targetPitch;
            this.durationTicks = durationTicks;
        }
    }

    public static final class LogEntry {
        public final LogLevel level;
        public final String message;

        public LogEntry(LogLevel level, String message) {
            this.level = level;
            this.message = message;
        }
    }

    private final Map<LogicalKey, Boolean> virtualKeys = new EnumMap<LogicalKey, Boolean>(LogicalKey.class);
    private final Map<LogicalKey, Boolean> realKeys = new EnumMap<LogicalKey, Boolean>(LogicalKey.class);
    private final List<Set<LogicalKey>> virtualKeyHistory = new ArrayList<Set<LogicalKey>>();
    private final List<Integer> hotbarSlotHistory = new ArrayList<Integer>();
    private final List<LookRequestRecord> lookHistory = new ArrayList<LookRequestRecord>();
    private final List<LogEntry> logs = new ArrayList<LogEntry>();

    private final Map<Integer, String> hotbarItems = new HashMap<Integer, String>();
    private final Map<Integer, String> inventoryItems = new HashMap<Integer, String>();
    private final Set<String> validItems = new HashSet<String>();
    private final Set<String> validBlocks = new HashSet<String>();
    private final List<String> sentChats = new ArrayList<String>();
    private final List<String> ranCommands = new ArrayList<String>();

    private int selectedHotbarSlot = 0;
    private boolean playerMouseMovedThisTick = false;
    private Vec3d playerPos = Vec3d.ZERO;
    private float playerYaw = 0.0f;
    private float playerPitch = 0.0f;
    private float playerHealth = 20.0f;
    private int playerHunger = 20;
    private String targetedBlockId = "minecraft:air";
    private boolean guiOpen = false;
    private boolean windowFocused = true;
    private String minecraftVersion = "1.21.10";
    private Path versionedConfigDir = Paths.get("mock-config", "1.21.10");

    public MockMcBridge() {
        for (LogicalKey key : LogicalKey.values()) {
            virtualKeys.put(key, Boolean.FALSE);
            realKeys.put(key, Boolean.FALSE);
        }
    }

    /**
     * Captures the current active virtual key set for assertions across ticks.
     */
    public void recordTickSnapshot() {
        EnumSet<LogicalKey> active = EnumSet.noneOf(LogicalKey.class);
        for (Map.Entry<LogicalKey, Boolean> entry : virtualKeys.entrySet()) {
            if (Boolean.TRUE.equals(entry.getValue())) {
                active.add(entry.getKey());
            }
        }
        virtualKeyHistory.add(Collections.unmodifiableSet(active));
    }

    @Override
    public void setVirtualKeyState(LogicalKey key, boolean down) {
        virtualKeys.put(key, Boolean.valueOf(down));
    }

    @Override
    public boolean isRealKeyDown(LogicalKey key) {
        return Boolean.TRUE.equals(realKeys.get(key));
    }

    @Override
    public void selectHotbarSlot(int slotIndex) {
        this.selectedHotbarSlot = slotIndex;
        this.hotbarSlotHistory.add(Integer.valueOf(slotIndex));
    }

    @Override
    public void requestSmoothLook(float targetYaw, float targetPitch, int durationTicks) {
        this.lookHistory.add(new LookRequestRecord(targetYaw, targetPitch, durationTicks));
    }

    @Override
    public boolean wasPlayerMouseMovedThisTick() {
        return playerMouseMovedThisTick;
    }

    @Override
    public Vec3d getPlayerPos() {
        return playerPos;
    }

    @Override
    public float getPlayerYaw() {
        return playerYaw;
    }

    @Override
    public float getPlayerPitch() {
        return playerPitch;
    }

    @Override
    public float getPlayerHealth() {
        return playerHealth;
    }

    @Override
    public int getPlayerHunger() {
        return playerHunger;
    }

    @Override
    public int findHotbarSlotByItemId(String itemId) {
        for (int i = 0; i < 9; i++) {
            String found = hotbarItems.get(Integer.valueOf(i));
            if (itemId != null && itemId.equals(found)) {
                return i;
            }
        }
        return -1;
    }

    @Override
    public int findInventorySlotByItemId(String itemId) {
        int hotbar = findHotbarSlotByItemId(itemId);
        if (hotbar >= 0) {
            return hotbar;
        }
        for (Map.Entry<Integer, String> entry : inventoryItems.entrySet()) {
            if (itemId != null && itemId.equals(entry.getValue())) {
                return entry.getKey().intValue();
            }
        }
        return -1;
    }

    @Override
    public boolean isValidItemId(String itemId) {
        return validItems.contains(itemId);
    }

    @Override
    public boolean isValidBlockId(String blockId) {
        return validBlocks.contains(blockId);
    }

    @Override
    public String getTargetedBlockId(double maxDistance) {
        return targetedBlockId;
    }

    @Override
    public boolean isGuiOpen() {
        return guiOpen;
    }

    @Override
    public boolean isWindowFocused() {
        return windowFocused;
    }

    @Override
    public void showClientLog(String message, LogLevel level) {
        logs.add(new LogEntry(level, message));
    }

    @Override
    public String getMinecraftVersion() {
        return minecraftVersion;
    }

    @Override
    public Path getVersionedConfigDir() {
        return versionedConfigDir;
    }

    @Override
    public void sendChatMessage(String message) {
        sentChats.add(message);
    }

    @Override
    public void runCommand(String command) {
        ranCommands.add(command);
    }

    @Override
    public List<String> suggestItemIds(String query, int limit) {
        return IdSuggestionMatcher.suggest(query, validItems, limit);
    }

    @Override
    public List<String> suggestBlockIds(String query, int limit) {
        return IdSuggestionMatcher.suggest(query, validBlocks, limit);
    }

    // Test configuration & inspection helpers

    public void registerValidItemId(String itemId) {
        validItems.add(itemId);
    }

    public void registerValidBlockId(String blockId) {
        validBlocks.add(blockId);
    }

    public List<String> getSentChats() {
        return Collections.unmodifiableList(sentChats);
    }

    public List<String> getRanCommands() {
        return Collections.unmodifiableList(ranCommands);
    }

    public boolean isVirtualKeyDown(LogicalKey key) {
        return Boolean.TRUE.equals(virtualKeys.get(key));
    }

    public void setRealKeyDown(LogicalKey key, boolean down) {
        realKeys.put(key, Boolean.valueOf(down));
    }

    public void setHotbarItem(int slot, String itemId) {
        if (itemId == null) {
            hotbarItems.remove(Integer.valueOf(slot));
        } else {
            hotbarItems.put(Integer.valueOf(slot), itemId);
            validItems.add(itemId);
        }
    }

    public void setInventoryItem(int slot, String itemId) {
        if (itemId == null) {
            inventoryItems.remove(Integer.valueOf(slot));
        } else {
            inventoryItems.put(Integer.valueOf(slot), itemId);
            validItems.add(itemId);
        }
    }

    public int getSelectedHotbarSlot() {
        return selectedHotbarSlot;
    }

    public void setPlayerMouseMovedThisTick(boolean moved) {
        this.playerMouseMovedThisTick = moved;
    }

    public void setPlayerPos(Vec3d playerPos) {
        this.playerPos = playerPos;
    }

    public void setPlayerYaw(float playerYaw) {
        this.playerYaw = playerYaw;
    }

    public void setPlayerPitch(float playerPitch) {
        this.playerPitch = playerPitch;
    }

    public void setPlayerHealth(float playerHealth) {
        this.playerHealth = playerHealth;
    }

    public void setPlayerHunger(int playerHunger) {
        this.playerHunger = playerHunger;
    }

    public void setTargetedBlockId(String targetedBlockId) {
        this.targetedBlockId = targetedBlockId;
        if (targetedBlockId != null) {
            validBlocks.add(targetedBlockId);
        }
    }

    public void setGuiOpen(boolean guiOpen) {
        this.guiOpen = guiOpen;
    }

    public void setWindowFocused(boolean windowFocused) {
        this.windowFocused = windowFocused;
    }

    public List<Set<LogicalKey>> getVirtualKeyHistory() {
        return Collections.unmodifiableList(virtualKeyHistory);
    }

    public List<Integer> getHotbarSlotHistory() {
        return Collections.unmodifiableList(hotbarSlotHistory);
    }

    public List<LookRequestRecord> getLookHistory() {
        return Collections.unmodifiableList(lookHistory);
    }

    public List<LogEntry> getLogs() {
        return Collections.unmodifiableList(logs);
    }

    public boolean hasLog(LogLevel level, String substring) {
        for (LogEntry entry : logs) {
            if (entry.level == level && entry.message != null && entry.message.contains(substring)) {
                return true;
            }
        }
        return false;
    }
}
