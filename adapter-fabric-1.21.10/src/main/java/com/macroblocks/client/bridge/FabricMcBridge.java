package com.macroblocks.client.bridge;

import com.macroblocks.MacroBlocks;
import com.macroblocks.client.camera.SmoothCameraController;
import com.macroblocks.client.input.VirtualInputState;
import com.macroblocks.core.bridge.IMcBridge;
import com.macroblocks.core.bridge.LogLevel;
import com.macroblocks.core.bridge.LogicalKey;
import com.macroblocks.core.bridge.Vec3d;
import com.macroblocks.core.validation.IdSuggestionMatcher;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.ChatFormatting;
import net.minecraft.SharedConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * Minecraft 1.21.10 Fabric implementation of the core IMcBridge interface.
 */
public final class FabricMcBridge implements IMcBridge {

    @Override
    public void setVirtualKeyState(LogicalKey key, boolean down) {
        VirtualInputState.getInstance().setVirtualKeyState(key, down);
    }

    @Override
    public boolean isRealKeyDown(LogicalKey key) {
        return VirtualInputState.getInstance().isRealKeyDown(key);
    }

    @Override
    public void selectHotbarSlot(int slotIndex) {
        if (slotIndex < 0 || slotIndex > 8) {
            return;
        }
        LocalPlayer player = getPlayer();
        if (player != null) {
            player.getInventory().setSelectedSlot(slotIndex);
        }
    }

    @Override
    public void requestSmoothLook(float targetYaw, float targetPitch, int durationTicks) {
        SmoothCameraController.getInstance().requestSmoothLook(targetYaw, targetPitch, durationTicks);
    }

    @Override
    public boolean wasPlayerMouseMovedThisTick() {
        return SmoothCameraController.getInstance().wasPlayerMouseMovedThisTick();
    }

    @Override
    public Vec3d getPlayerPos() {
        LocalPlayer player = getPlayer();
        if (player == null) {
            return Vec3d.ZERO;
        }
        Vec3 pos = player.position();
        return new Vec3d(pos.x, pos.y, pos.z);
    }

    @Override
    public float getPlayerYaw() {
        LocalPlayer player = getPlayer();
        return player != null ? player.getYRot() : 0.0f;
    }

    @Override
    public float getPlayerPitch() {
        LocalPlayer player = getPlayer();
        return player != null ? player.getXRot() : 0.0f;
    }

    @Override
    public float getPlayerHealth() {
        LocalPlayer player = getPlayer();
        return player != null ? player.getHealth() : 0.0f;
    }

    @Override
    public int getPlayerHunger() {
        LocalPlayer player = getPlayer();
        return player != null ? player.getFoodData().getFoodLevel() : 0;
    }

    @Override
    public int findHotbarSlotByItemId(String itemId) {
        LocalPlayer player = getPlayer();
        ResourceLocation targetId = parseId(itemId);
        if (player == null || targetId == null) {
            return -1;
        }
        Inventory inventory = player.getInventory();
        for (int slot = 0; slot < Inventory.getSelectionSize(); slot++) {
            ItemStack stack = inventory.getItem(slot);
            if (!stack.isEmpty() && targetId.equals(BuiltInRegistries.ITEM.getKey(stack.getItem()))) {
                return slot;
            }
        }
        return -1;
    }

    @Override
    public int findInventorySlotByItemId(String itemId) {
        LocalPlayer player = getPlayer();
        ResourceLocation targetId = parseId(itemId);
        if (player == null || targetId == null) {
            return -1;
        }
        Inventory inventory = player.getInventory();
        int mainSize = inventory.getNonEquipmentItems().size();
        for (int slot = 0; slot < mainSize; slot++) {
            ItemStack stack = inventory.getItem(slot);
            if (!stack.isEmpty() && targetId.equals(BuiltInRegistries.ITEM.getKey(stack.getItem()))) {
                return slot;
            }
        }
        return -1;
    }

    @Override
    public boolean isValidItemId(String itemId) {
        ResourceLocation id = parseId(itemId);
        return id != null && BuiltInRegistries.ITEM.containsKey(id);
    }

    @Override
    public boolean isValidBlockId(String blockId) {
        ResourceLocation id = parseId(blockId);
        return id != null && BuiltInRegistries.BLOCK.containsKey(id);
    }

    @Override
    public String getTargetedBlockId(double maxDistance) {
        Minecraft client = Minecraft.getInstance();
        LocalPlayer player = getPlayer();
        if (client == null || client.level == null || player == null) {
            return "";
        }
        HitResult hit = player.pick(Math.max(0.0, maxDistance), 0.0f, false);
        if (hit instanceof BlockHitResult blockHit && hit.getType() == HitResult.Type.BLOCK) {
            BlockState state = client.level.getBlockState(blockHit.getBlockPos());
            return BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString();
        }
        return "";
    }

    @Override
    public boolean isGuiOpen() {
        Minecraft client = Minecraft.getInstance();
        return client != null && client.screen != null;
    }

    @Override
    public boolean isWindowFocused() {
        Minecraft client = Minecraft.getInstance();
        return client != null && client.isWindowActive();
    }

    @Override
    public void showClientLog(String message, LogLevel level) {
        String text = message == null ? "" : message;
        LogLevel resolved = level == null ? LogLevel.INFO : level;
        switch (resolved) {
            case DEBUG -> MacroBlocks.LOGGER.debug("[Script] {}", text);
            case INFO -> MacroBlocks.LOGGER.info("[Script] {}", text);
            case WARN -> MacroBlocks.LOGGER.warn("[Script] {}", text);
            case ERROR -> MacroBlocks.LOGGER.error("[Script] {}", text);
        }
        if (resolved == LogLevel.DEBUG) {
            return;
        }
        Minecraft client = Minecraft.getInstance();
        if (client != null && client.player != null) {
            ChatFormatting color = switch (resolved) {
                case INFO -> ChatFormatting.AQUA;
                case WARN -> ChatFormatting.YELLOW;
                case ERROR -> ChatFormatting.RED;
                default -> ChatFormatting.GRAY;
            };
            Component chatMsg = Component.literal("[MacroBlocks] ")
                    .withStyle(ChatFormatting.GOLD)
                    .append(Component.literal(text).withStyle(color));
            client.execute(() -> {
                if (client.player != null) {
                    client.player.displayClientMessage(chatMsg, false);
                }
            });
        }
    }

    @Override
    public String getMinecraftVersion() {
        return SharedConstants.getCurrentVersion().name();
    }

    @Override
    public Path getVersionedConfigDir() {
        return FabricLoader.getInstance()
                .getConfigDir()
                .resolve(MacroBlocks.MOD_ID)
                .resolve(getMinecraftVersion());
    }

    @Override
    public void sendChatMessage(String message) {
        if (message == null || message.isEmpty()) {
            return;
        }
        Minecraft client = Minecraft.getInstance();
        ClientPacketListener conn = client != null ? client.getConnection() : null;
        if (conn != null) {
            conn.sendChat(message);
        }
    }

    @Override
    public void runCommand(String command) {
        if (command == null || command.trim().isEmpty()) {
            return;
        }
        String normalized = command.trim();
        if (normalized.startsWith("/")) {
            normalized = normalized.substring(1);
        }
        if (normalized.isEmpty()) {
            return;
        }
        Minecraft client = Minecraft.getInstance();
        ClientPacketListener conn = client != null ? client.getConnection() : null;
        if (conn != null) {
            conn.sendCommand(normalized);
        }
    }

    @Override
    public List<String> suggestItemIds(String query, int limit) {
        List<String> all = new ArrayList<>();
        for (ResourceLocation id : BuiltInRegistries.ITEM.keySet()) {
            all.add(id.toString());
        }
        return IdSuggestionMatcher.suggest(query, all, limit);
    }

    @Override
    public List<String> suggestBlockIds(String query, int limit) {
        List<String> all = new ArrayList<>();
        for (ResourceLocation id : BuiltInRegistries.BLOCK.keySet()) {
            all.add(id.toString());
        }
        return IdSuggestionMatcher.suggest(query, all, limit);
    }

    private static LocalPlayer getPlayer() {
        Minecraft client = Minecraft.getInstance();
        return client != null ? client.player : null;
    }

    private static ResourceLocation parseId(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        return ResourceLocation.tryParse(raw.trim());
    }
}
