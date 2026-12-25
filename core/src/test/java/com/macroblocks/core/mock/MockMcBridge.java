package com.macroblocks.core.mock;

import com.macroblocks.core.bridge.IMcBridge;
import com.macroblocks.core.bridge.LogLevel;
import com.macroblocks.core.bridge.LogicalKey;
import com.macroblocks.core.bridge.Vec3d;
import com.macroblocks.core.validation.IdSuggestionMatcher;
import com.macroblocks.core.value.MacroList;
import com.macroblocks.core.value.MacroValue;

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
    private final Set<String> pressedPhysicalKeys = new HashSet<String>();
    private final List<Set<LogicalKey>> virtualKeyHistory = new ArrayList<Set<LogicalKey>>();
    private final List<Integer> hotbarSlotHistory = new ArrayList<Integer>();
    private final List<LookRequestRecord> lookHistory = new ArrayList<LookRequestRecord>();
    private final List<LogEntry> logs = new ArrayList<LogEntry>();
    private final Map<String, MacroValue> hudDisplays = new java.util.LinkedHashMap<String, MacroValue>();
    private int hudClearCount = 0;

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

    // Programmable overrides for aggregated INFO_* queries
    private final Map<String, MacroValue> playerInfo = new HashMap<String, MacroValue>();
    private final Map<String, MacroValue> navInfo = new HashMap<String, MacroValue>();
    private final Map<String, Boolean> playerStates = new HashMap<String, Boolean>();
    private final Map<String, Double> effectInfo = new HashMap<String, Double>();
    private final Set<String> activeEffects = new HashSet<String>();
    private final Map<String, MacroValue> handInfo = new HashMap<String, MacroValue>();
    private final Map<String, MacroValue> armorInfo = new HashMap<String, MacroValue>();
    private final Map<String, MacroValue> slotInfo = new HashMap<String, MacroValue>();
    private final Map<String, Double> itemCooldowns = new HashMap<String, Double>();
    private final Map<String, Integer> itemCounts = new HashMap<String, Integer>();
    private final Map<String, MacroValue> targetInfo = new HashMap<String, MacroValue>();
    private final Map<String, MacroValue> blockAtInfo = new HashMap<String, MacroValue>();
    private final Map<String, Boolean> blockStates = new HashMap<String, Boolean>();
    private final Map<String, MacroValue> worldInfo = new HashMap<String, MacroValue>();
    private final Map<String, Boolean> clientStates = new HashMap<String, Boolean>();
    private double lastFindBlockRadius = Double.NaN;
    private double lastNearestEntityRadius = Double.NaN;
    private double lastTargetMaxDistance = Double.NaN;
    private Vec3d foundBlockPos = Vec3d.ZERO;
    private int foundBlockCount = 0;
    private MacroList foundBlockList = new MacroList(256);
    private final Map<String, MacroValue> nearestEntityInfo = new HashMap<String, MacroValue>();
    private final Map<String, Boolean> nearestEntityStates = new HashMap<String, Boolean>();
    private final Map<String, MacroValue> containerSlotInfo = new HashMap<String, MacroValue>();
    private int openContainerSlotCount = 0;

    private final Set<LogicalKey> suppressedRealKeys = EnumSet.noneOf(LogicalKey.class);
    private boolean scriptCameraActive = false;
    private final List<String> actionLog = new ArrayList<String>();
    private int rawReleaseAllCount = 0;
    private int pathingCancelCount = 0;
    private boolean baritoneAvailable = true;
    private boolean baritoneActive = false;
    private final com.macroblocks.core.bridge.IExternalPathingBridge mockPathing =
            new com.macroblocks.core.bridge.IExternalPathingBridge() {
                @Override public boolean isAvailable() { return baritoneAvailable; }
                @Override public boolean isActive() { return baritoneActive; }
                @Override public boolean executeCommand(String command) { actionLog.add("BARITONE:" + command); return true; }
                @Override public void cancel() { pathingCancelCount++; baritoneActive = false; }
            };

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
    public boolean isPhysicalKeyComboDown(String keyCombo) {
        if (keyCombo == null || keyCombo.trim().isEmpty()) {
            return false;
        }
        String[] parts = keyCombo.split("\\+");
        boolean any = false;
        for (String p : parts) {
            String tok = p.trim().toUpperCase();
            if (tok.isEmpty()) {
                continue;
            }
            any = true;
            if (!pressedPhysicalKeys.contains(tok)) {
                return false;
            }
        }
        return any;
    }

    public void setPhysicalKeyDown(String token, boolean down) {
        if (token == null || token.trim().isEmpty()) {
            return;
        }
        String tok = token.trim().toUpperCase();
        if (down) {
            pressedPhysicalKeys.add(tok);
        } else {
            pressedPhysicalKeys.remove(tok);
        }
    }

    private java.util.function.Function<String, String> commandSyntaxValidator;

    public void setCommandSyntaxValidator(java.util.function.Function<String, String> validator) {
        this.commandSyntaxValidator = validator;
    }

    @Override
    public String validateCommandSyntax(String rawCommand) {
        return commandSyntaxValidator == null ? null : commandSyntaxValidator.apply(rawCommand);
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
    public void setHudDisplay(String key, MacroValue value) {
        hudDisplays.put(key, value);
    }

    @Override
    public void clearHudDisplays() {
        hudDisplays.clear();
        hudClearCount++;
    }

    public Map<String, MacroValue> getHudDisplays() {
        return Collections.unmodifiableMap(hudDisplays);
    }

    public int getHudClearCount() {
        return hudClearCount;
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

    // --- Aggregated INFO_* test helpers & overrides ---

    public void setPlayerInfo(String prop, MacroValue val) { playerInfo.put(prop, val); }
    public void setNavInfo(String prop, MacroValue val) { navInfo.put(prop, val); }
    public void setPlayerState(String prop, boolean val) { playerStates.put(prop, Boolean.valueOf(val)); }
    public void setEffectInfo(String effectId, String prop, double val) { effectInfo.put(effectId + "|" + prop, Double.valueOf(val)); }
    public void addActiveEffect(String effectId) { activeEffects.add(effectId); }
    public void setHandInfo(String prop, MacroValue val) { handInfo.put(prop, val); }
    public void setArmorInfo(String slot, String prop, MacroValue val) { armorInfo.put(slot + "|" + prop, val); }
    public void setSlotInfo(int slot, String prop, MacroValue val) { slotInfo.put(slot + "|" + prop, val); }
    public void setItemCooldown(String itemId, double pct) { itemCooldowns.put(itemId, Double.valueOf(pct)); }
    public void setItemCount(String itemId, int count) { itemCounts.put(itemId, Integer.valueOf(count)); }
    public void setTargetInfo(String prop, MacroValue val) { targetInfo.put(prop, val); }
    public void setBlockAtInfo(String prop, MacroValue val) { blockAtInfo.put(prop, val); }
    public void setBlockState(String prop, boolean val) { blockStates.put(prop, Boolean.valueOf(val)); }
    public void setFindBlockResult(Vec3d nearest, int count, MacroList list) {
        this.foundBlockPos = nearest;
        this.foundBlockCount = count;
        this.foundBlockList = list == null ? new MacroList(256) : list;
    }
    public void setNearestEntityInfo(String category, String prop, MacroValue val) {
        nearestEntityInfo.put(category + "|" + prop, val);
    }
    public void setNearestEntityState(String category, String prop, boolean val) {
        nearestEntityStates.put(category + "|" + prop, Boolean.valueOf(val));
    }
    public void setWorldInfo(String prop, MacroValue val) { worldInfo.put(prop, val); }
    public void setClientState(String prop, boolean val) { clientStates.put(prop, Boolean.valueOf(val)); }
    public double getLastFindBlockRadius() { return lastFindBlockRadius; }
    public double getLastNearestEntityRadius() { return lastNearestEntityRadius; }
    public double getLastTargetMaxDistance() { return lastTargetMaxDistance; }

    @Override
    public MacroValue queryPlayerInfo(String prop) {
        MacroValue v = playerInfo.get(prop);
        return v != null ? v : IMcBridge.super.queryPlayerInfo(prop);
    }

    @Override
    public MacroValue queryNavInfo(String prop) {
        MacroValue v = navInfo.get(prop);
        return v != null ? v : IMcBridge.super.queryNavInfo(prop);
    }

    @Override
    public boolean queryPlayerState(String prop) {
        Boolean b = playerStates.get(prop);
        return b != null && b.booleanValue();
    }

    @Override
    public double queryEffectInfo(String effectId, String prop) {
        Double d = effectInfo.get(effectId + "|" + prop);
        return d == null ? 0.0 : d.doubleValue();
    }

    @Override
    public boolean hasStatusEffect(String effectId) {
        return activeEffects.contains(effectId);
    }

    @Override
    public MacroValue queryHandInfo(String prop) {
        MacroValue v = handInfo.get(prop);
        return v != null ? v : IMcBridge.super.queryHandInfo(prop);
    }

    @Override
    public MacroValue queryArmorInfo(String armorSlot, String prop) {
        MacroValue v = armorInfo.get(armorSlot + "|" + prop);
        return v != null ? v : IMcBridge.super.queryArmorInfo(armorSlot, prop);
    }

    @Override
    public MacroValue querySlotInfo(int slotIndex, String prop) {
        MacroValue v = slotInfo.get(slotIndex + "|" + prop);
        if (v != null) {
            return v;
        }
        if ("ITEM_ID".equals(prop)) {
            String item = inventoryItems.get(Integer.valueOf(slotIndex));
            if (item == null) {
                item = hotbarItems.get(Integer.valueOf(slotIndex));
            }
            return MacroValue.ofString(item == null ? "" : item);
        }
        return IMcBridge.super.querySlotInfo(slotIndex, prop);
    }

    @Override
    public double queryItemInfo(String itemId, String prop) {
        if ("COOLDOWN".equals(prop)) {
            Double c = itemCooldowns.get(itemId);
            return c == null ? 0.0 : c.doubleValue();
        }
        if ("TOTAL_COUNT".equals(prop)) {
            Integer n = itemCounts.get(itemId);
            return n == null ? 0.0 : n.doubleValue();
        }
        return IMcBridge.super.queryItemInfo(itemId, prop);
    }

    @Override
    public MacroValue queryTargetInfo(String prop, double maxDistance) {
        lastTargetMaxDistance = maxDistance;
        MacroValue v = targetInfo.get(prop);
        return v != null ? v : IMcBridge.super.queryTargetInfo(prop, maxDistance);
    }

    @Override
    public MacroValue queryBlockAtInfo(Vec3d pos, String prop) {
        MacroValue v = blockAtInfo.get(prop);
        return v != null ? v : IMcBridge.super.queryBlockAtInfo(pos, prop);
    }

    @Override
    public boolean queryBlockStateAt(Vec3d pos, String prop) {
        Boolean b = blockStates.get(prop);
        return b != null && b.booleanValue();
    }

    @Override
    public MacroValue queryFindBlock(String blockId, double radius, String prop) {
        lastFindBlockRadius = radius;
        if ("NEAREST_POS".equals(prop)) {
            return MacroValue.ofVector3(foundBlockPos);
        }
        if ("COUNT".equals(prop)) {
            return MacroValue.ofNumber(foundBlockCount);
        }
        if ("POS_LIST".equals(prop)) {
            return MacroValue.ofList(foundBlockList);
        }
        return MacroValue.ofNumber(0.0);
    }

    @Override
    public MacroValue queryNearestEntity(String category, double radius, String prop) {
        lastNearestEntityRadius = radius;
        MacroValue v = nearestEntityInfo.get(category + "|" + prop);
        return v != null ? v : IMcBridge.super.queryNearestEntity(category, radius, prop);
    }

    @Override
    public boolean queryNearestEntityState(String category, double radius, String prop) {
        lastNearestEntityRadius = radius;
        Boolean b = nearestEntityStates.get(category + "|" + prop);
        return b != null && b.booleanValue();
    }

    @Override
    public MacroValue queryWorldInfo(String prop) {
        MacroValue v = worldInfo.get(prop);
        return v != null ? v : IMcBridge.super.queryWorldInfo(prop);
    }

    @Override
    public boolean queryClientState(String prop) {
        Boolean b = clientStates.get(prop);
        return b != null ? b.booleanValue() : IMcBridge.super.queryClientState(prop);
    }

    @Override
    public MacroValue querySlotInfo(String region, int slotIndex, String prop) {
        if ("CONTAINER".equals(region)) {
            MacroValue v = containerSlotInfo.get(slotIndex + "|" + prop);
            if (v != null) {
                return v;
            }
            return "ITEM_ID".equals(prop) ? MacroValue.ofString("") : MacroValue.ofNumber(0.0);
        }
        return querySlotInfo(slotIndex, prop);
    }

    @Override
    public int getOpenContainerSlotCount() {
        return openContainerSlotCount;
    }

    @Override
    public void setSuppressedRealKey(LogicalKey key, boolean suppressed) {
        if (key == null) return;
        if (suppressed) {
            suppressedRealKeys.add(key);
        } else {
            suppressedRealKeys.remove(key);
        }
    }

    @Override
    public void setScriptCameraActive(boolean active) {
        this.scriptCameraActive = active;
    }

    @Override
    public void requestSmoothLookRelative(float deltaYaw, float deltaPitch, int durationTicks) {
        float nextYaw = playerYaw + deltaYaw;
        float nextPitch = Math.max(-90.0f, Math.min(90.0f, playerPitch + deltaPitch));
        this.playerYaw = nextYaw;
        this.playerPitch = nextPitch;
        this.lookHistory.add(new LookRequestRecord(nextYaw, nextPitch, durationTicks));
    }

    @Override
    public void requestLookAt(Vec3d targetPos, int durationTicks) {
        actionLog.add("LOOK_AT:" + targetPos.x + "," + targetPos.y + "," + targetPos.z);
        IMcBridge.super.requestLookAt(targetPos, durationTicks);
    }

    @Override
    public void setCameraPerspective(String perspective) {
        actionLog.add("CAMERA:" + perspective);
    }

    @Override
    public void sendRawKeyCombo(String combo, String mode) {
        actionLog.add("RAW_KEY:" + combo + ":" + mode);
    }

    @Override
    public void sendRawMouseAction(String button, String mode) {
        actionLog.add("MOUSE:" + button + ":" + mode);
    }

    @Override
    public void sendRawMouseMove(double x, double y, String mode) {
        actionLog.add("MOUSE_MOVE:" + x + "," + y + ":" + mode);
    }

    @Override
    public void releaseAllRawInputs() {
        rawReleaseAllCount++;
    }

    @Override
    public void moveSlotItems(String fromRegion, int fromSlot, String toRegion, int toSlot, int count) {
        actionLog.add("MOVE_SLOT:" + fromRegion + ":" + fromSlot + "->" + toRegion + ":" + toSlot + ":" + count);
    }

    @Override
    public void quickMoveSlot(String region, int slotIndex) {
        actionLog.add("QUICK_MOVE:" + region + ":" + slotIndex);
    }

    @Override
    public void performHandAction(String mode) {
        actionLog.add("HAND:" + mode);
    }

    private int simulatedBreakTicksRemaining = 0;
    private int stopBreakingCalls = 0;

    public void setSimulatedBreakTicksRemaining(int ticks) {
        this.simulatedBreakTicksRemaining = Math.max(0, ticks);
    }

    public int getStopBreakingCalls() {
        return stopBreakingCalls;
    }

    @Override
    public void interactBlockAt(Vec3d pos, String face) {
        actionLog.add("INTERACT_BLOCK:" + pos.x + "," + pos.y + "," + pos.z + ":" + face);
    }

    @Override
    public boolean performBlockAction(Vec3d pos, String face, String action) {
        String act = (action == null || action.isEmpty()) ? "INTERACT" : action;
        if ("INTERACT".equals(act)) {
            interactBlockAt(pos, face);
            return false;
        }
        actionLog.add("BLOCK_ACTION:" + act + ":" + pos.x + "," + pos.y + "," + pos.z + ":" + face);
        if ("BREAK".equals(act) && simulatedBreakTicksRemaining > 0) {
            simulatedBreakTicksRemaining--;
            return simulatedBreakTicksRemaining > 0;
        }
        return false;
    }

    @Override
    public void stopBreakingBlock() {
        stopBreakingCalls++;
        actionLog.add("STOP_BREAKING_BLOCK");
    }

    @Override
    public void interactNearestEntity(String category, double radius, String action) {
        actionLog.add("INTERACT_ENTITY:" + category + ":" + radius + ":" + action);
    }

    @Override
    public void performSessionAction(String mode) {
        actionLog.add("SESSION:" + mode);
    }

    @Override
    public void showLocalNotification(String mode, String text) {
        actionLog.add("NOTIFY:" + mode + ":" + text);
    }

    @Override
    public void playLocalSound(String soundKey, float volume, float pitch) {
        actionLog.add("SOUND:" + soundKey + ":" + volume + ":" + pitch);
    }

    @Override
    public void performClientUtility(String mode) {
        actionLog.add("CLIENT:" + mode);
    }

    @Override
    public com.macroblocks.core.bridge.IExternalPathingBridge getExternalPathing() {
        return mockPathing;
    }

    public void setContainerSlotInfo(int slotIndex, String prop, MacroValue value) {
        containerSlotInfo.put(slotIndex + "|" + prop, value);
    }

    public void setOpenContainerSlotCount(int count) {
        this.openContainerSlotCount = count;
    }

    public boolean isRealKeySuppressed(LogicalKey key) {
        return suppressedRealKeys.contains(key);
    }

    public boolean isScriptCameraActive() {
        return scriptCameraActive;
    }

    public List<String> getActionLog() {
        return Collections.unmodifiableList(actionLog);
    }

    public int getRawReleaseAllCount() {
        return rawReleaseAllCount;
    }

    public int getPathingCancelCount() {
        return pathingCancelCount;
    }

    public void setBaritoneAvailable(boolean available) {
        this.baritoneAvailable = available;
    }

    public void setBaritoneActive(boolean active) {
        this.baritoneActive = active;
    }
}
