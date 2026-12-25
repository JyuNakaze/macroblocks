package com.macroblocks.client.bridge;

import com.macroblocks.MacroBlocks;
import com.macroblocks.client.camera.SmoothCameraController;
import com.macroblocks.client.input.RawInputController;
import com.macroblocks.client.input.VirtualInputState;
import com.macroblocks.core.bridge.IExternalPathingBridge;
import com.macroblocks.core.bridge.IMcBridge;
import com.macroblocks.core.bridge.LogLevel;
import com.macroblocks.core.bridge.LogicalKey;
import com.macroblocks.core.bridge.Vec3d;
import com.macroblocks.core.validation.IdSuggestionMatcher;
import com.macroblocks.core.value.MacroList;
import com.macroblocks.core.value.MacroValue;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.ChatFormatting;
import net.minecraft.SharedConstants;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ambient.AmbientCreature;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.animal.WaterAnimal;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.npc.AbstractVillager;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.border.WorldBorder;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/**
 * Minecraft 1.21.10 Fabric implementation of the core IMcBridge interface.
 */
public final class FabricMcBridge implements IMcBridge {
    private BlockPos activeBreakingPos = null;

    @Override
    public void setVirtualKeyState(LogicalKey key, boolean down) {
        VirtualInputState.getInstance().setVirtualKeyState(key, down);
    }

    @Override
    public boolean isRealKeyDown(LogicalKey key) {
        return VirtualInputState.getInstance().isRealKeyDown(key);
    }

    @Override
    public boolean isPhysicalKeyComboDown(String keyCombo) {
        return RawInputController.isPhysicalKeyComboDown(keyCombo);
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
    public void setHudDisplay(String key, MacroValue value) {
        com.macroblocks.client.hud.MacroDebugHud.setDisplayValue(key, value);
    }

    @Override
    public void clearHudDisplays() {
        com.macroblocks.client.hud.MacroDebugHud.clearDisplayValues();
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

    private static double resolveRange(Minecraft client, double requested) {
        if (requested < 0.0) {
            int rd = (client != null && client.options != null) ? client.options.getEffectiveRenderDistance() : 8;
            return Math.max(16.0, rd * 16.0);
        }
        return Math.max(0.0, requested);
    }

    private static double remainingDurability(ItemStack stack) {
        if (stack.isEmpty() || !stack.isDamageableItem()) {
            return 0.0;
        }
        return Math.max(0, stack.getMaxDamage() - stack.getDamageValue());
    }

    private static double durabilityPercent(ItemStack stack) {
        if (stack.isEmpty() || !stack.isDamageableItem() || stack.getMaxDamage() <= 0) {
            return 0.0;
        }
        return Math.max(0.0, Math.min(100.0, remainingDurability(stack) * 100.0 / stack.getMaxDamage()));
    }

    private static String itemIdOf(ItemStack stack) {
        if (stack.isEmpty()) {
            return "";
        }
        return BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
    }

    @Override
    public MacroValue queryPlayerInfo(String prop) {
        Minecraft client = Minecraft.getInstance();
        LocalPlayer player = client != null ? client.player : null;
        if (player == null) {
            return IMcBridge.super.queryPlayerInfo(prop);
        }
        return switch (prop) {
            case "HEALTH" -> MacroValue.ofNumber(player.getHealth());
            case "MAX_HEALTH" -> MacroValue.ofNumber(player.getMaxHealth());
            case "ABSORPTION" -> MacroValue.ofNumber(player.getAbsorptionAmount());
            case "HUNGER" -> MacroValue.ofNumber(player.getFoodData().getFoodLevel());
            case "SATURATION" -> MacroValue.ofNumber(player.getFoodData().getSaturationLevel());
            case "AIR" -> MacroValue.ofNumber(player.getAirSupply());
            case "ARMOR" -> MacroValue.ofNumber(player.getArmorValue());
            case "ARMOR_TOUGHNESS" -> MacroValue.ofNumber(player.getAttributeValue(
                    net.minecraft.world.entity.ai.attributes.Attributes.ARMOR_TOUGHNESS));
            case "XP_LEVEL" -> MacroValue.ofNumber(player.experienceLevel);
            case "XP_PROGRESS" -> MacroValue.ofNumber(player.experienceProgress);
            case "ATTACK_COOLDOWN" -> MacroValue.ofNumber(player.getAttackStrengthScale(0.0f));
            case "USE_REMAINING" -> MacroValue.ofNumber(player.getUseItemRemainingTicks());
            case "FALL_DISTANCE" -> MacroValue.ofNumber(player.fallDistance);
            case "GAME_MODE" -> {
                if (client.gameMode != null && client.gameMode.getPlayerMode() != null) {
                    yield MacroValue.ofString(client.gameMode.getPlayerMode().name());
                }
                yield MacroValue.ofString("");
            }
            default -> MacroValue.ofNumber(0.0);
        };
    }

    @Override
    public MacroValue queryNavInfo(String prop) {
        LocalPlayer player = getPlayer();
        if (player == null) {
            return IMcBridge.super.queryNavInfo(prop);
        }
        return switch (prop) {
            case "POS" -> {
                Vec3 p = player.position();
                yield MacroValue.ofVector3(new Vec3d(p.x, p.y, p.z));
            }
            case "EYE_POS" -> {
                Vec3 p = player.getEyePosition();
                yield MacroValue.ofVector3(new Vec3d(p.x, p.y, p.z));
            }
            case "LOOK_VEC" -> {
                Vec3 v = player.getLookAngle();
                yield MacroValue.ofVector3(new Vec3d(v.x, v.y, v.z));
            }
            case "VELOCITY" -> MacroValue.ofVector3(actualTickVelocity(player));
            case "YAW" -> MacroValue.ofNumber(player.getYRot());
            case "PITCH" -> MacroValue.ofNumber(player.getXRot());
            case "SPEED_XZ" -> {
                Vec3d v = actualTickVelocity(player);
                yield MacroValue.ofNumber(Math.hypot(v.x, v.z));
            }
            case "SPEED_3D" -> {
                Vec3d v = actualTickVelocity(player);
                yield MacroValue.ofNumber(Math.sqrt(v.x * v.x + v.y * v.y + v.z * v.z));
            }
            default -> MacroValue.ofNumber(0.0);
        };
    }

    private static Vec3d actualTickVelocity(Entity entity) {
        double dx = entity.getX() - entity.xo;
        double dy = entity.getY() - entity.yo;
        double dz = entity.getZ() - entity.zo;
        if (Math.abs(dx) < 1e-9) dx = 0.0;
        if (Math.abs(dy) < 1e-9) dy = 0.0;
        if (Math.abs(dz) < 1e-9) dz = 0.0;
        return new Vec3d(dx, dy, dz);
    }

    @Override
    public boolean queryPlayerState(String prop) {
        LocalPlayer player = getPlayer();
        if (player == null) {
            return false;
        }
        return switch (prop) {
            case "ON_GROUND" -> player.onGround();
            case "SNEAKING" -> player.isShiftKeyDown();
            case "SPRINTING" -> player.isSprinting();
            case "SWIMMING" -> player.isSwimming();
            case "IN_WATER" -> player.isInWater();
            case "IN_LAVA" -> player.isInLava();
            case "ON_CLIMBABLE" -> player.onClimbable();
            case "FALL_FLYING" -> player.isFallFlying();
            case "USING_ITEM" -> player.isUsingItem();
            case "PASSENGER" -> player.isPassenger();
            case "ON_FIRE" -> player.isOnFire();
            case "HURT_INVULN" -> player.invulnerableTime > 0;
            case "SLEEPING" -> player.isSleeping();
            default -> false;
        };
    }

    @Override
    public double queryEffectInfo(String effectId, String prop) {
        LocalPlayer player = getPlayer();
        ResourceLocation id = parseId(effectId);
        if (player == null || id == null) {
            return 0.0;
        }
        Optional<Holder.Reference<MobEffect>> holder = BuiltInRegistries.MOB_EFFECT.get(id);
        if (holder.isEmpty()) {
            return 0.0;
        }
        MobEffectInstance inst = player.getEffect(holder.get());
        if (inst == null) {
            return 0.0;
        }
        return "AMPLIFIER".equals(prop) ? (inst.getAmplifier() + 1) : inst.getDuration();
    }

    @Override
    public boolean hasStatusEffect(String effectId) {
        LocalPlayer player = getPlayer();
        ResourceLocation id = parseId(effectId);
        if (player == null || id == null) {
            return false;
        }
        Optional<Holder.Reference<MobEffect>> holder = BuiltInRegistries.MOB_EFFECT.get(id);
        return holder.isPresent() && player.hasEffect(holder.get());
    }

    @Override
    public MacroValue queryHandInfo(String prop) {
        LocalPlayer player = getPlayer();
        if (player == null) {
            return IMcBridge.super.queryHandInfo(prop);
        }
        Inventory inv = player.getInventory();
        ItemStack main = player.getMainHandItem();
        ItemStack off = player.getOffhandItem();
        return switch (prop) {
            case "MAIN_ITEM" -> MacroValue.ofString(itemIdOf(main));
            case "OFF_ITEM" -> MacroValue.ofString(itemIdOf(off));
            case "MAIN_NAME" -> MacroValue.ofString(main.isEmpty() ? "" : main.getHoverName().getString());
            case "SELECTED_SLOT" -> MacroValue.ofNumber(inv.getSelectedSlot());
            case "MAIN_COUNT" -> MacroValue.ofNumber(main.isEmpty() ? 0 : main.getCount());
            case "OFF_COUNT" -> MacroValue.ofNumber(off.isEmpty() ? 0 : off.getCount());
            case "MAIN_DURABILITY" -> MacroValue.ofNumber(remainingDurability(main));
            case "MAIN_MAX_DURABILITY" -> MacroValue.ofNumber(main.isDamageableItem() ? main.getMaxDamage() : 0);
            case "MAIN_DURABILITY_PCT" -> MacroValue.ofNumber(durabilityPercent(main));
            case "EMPTY_SLOTS" -> {
                int empty = 0;
                int size = Math.min(36, inv.getNonEquipmentItems().size());
                for (int i = 0; i < size; i++) {
                    if (inv.getItem(i).isEmpty()) {
                        empty++;
                    }
                }
                yield MacroValue.ofNumber(empty);
            }
            case "CONTAINER_SLOTS" -> MacroValue.ofNumber(getOpenContainerSlotCount());
            default -> MacroValue.ofNumber(0.0);
        };
    }

    @Override
    public MacroValue queryArmorInfo(String armorSlot, String prop) {
        LocalPlayer player = getPlayer();
        if (player == null) {
            return IMcBridge.super.queryArmorInfo(armorSlot, prop);
        }
        EquipmentSlot eq = switch (armorSlot == null ? "HEAD" : armorSlot) {
            case "CHEST" -> EquipmentSlot.CHEST;
            case "LEGS" -> EquipmentSlot.LEGS;
            case "FEET" -> EquipmentSlot.FEET;
            default -> EquipmentSlot.HEAD;
        };
        ItemStack stack = player.getItemBySlot(eq);
        return switch (prop) {
            case "ITEM_ID" -> MacroValue.ofString(itemIdOf(stack));
            case "DURABILITY" -> MacroValue.ofNumber(remainingDurability(stack));
            case "MAX_DURABILITY" -> MacroValue.ofNumber(stack.isDamageableItem() ? stack.getMaxDamage() : 0);
            case "DURABILITY_PCT" -> MacroValue.ofNumber(durabilityPercent(stack));
            default -> MacroValue.ofNumber(0.0);
        };
    }

    @Override
    public MacroValue querySlotInfo(int slotIndex, String prop) {
        LocalPlayer player = getPlayer();
        if (player == null || slotIndex < 0 || slotIndex > 40) {
            return IMcBridge.super.querySlotInfo(slotIndex, prop);
        }
        ItemStack stack = player.getInventory().getItem(slotIndex);
        return switch (prop) {
            case "ITEM_ID" -> MacroValue.ofString(itemIdOf(stack));
            case "COUNT" -> MacroValue.ofNumber(stack.isEmpty() ? 0 : stack.getCount());
            case "DURABILITY" -> MacroValue.ofNumber(remainingDurability(stack));
            case "DURABILITY_PCT" -> MacroValue.ofNumber(durabilityPercent(stack));
            default -> MacroValue.ofNumber(0.0);
        };
    }

    @Override
    public double queryItemInfo(String itemId, String prop) {
        LocalPlayer player = getPlayer();
        ResourceLocation targetId = parseId(itemId);
        if (player == null || targetId == null) {
            return "HOTBAR_SLOT".equals(prop) || "INV_SLOT".equals(prop) ? -1.0 : 0.0;
        }
        return switch (prop) {
            case "HOTBAR_SLOT" -> findHotbarSlotByItemId(itemId);
            case "INV_SLOT" -> findInventorySlotByItemId(itemId);
            case "TOTAL_COUNT" -> {
                Inventory inv = player.getInventory();
                int total = 0;
                int size = inv.getNonEquipmentItems().size();
                for (int i = 0; i < size; i++) {
                    ItemStack st = inv.getItem(i);
                    if (!st.isEmpty() && targetId.equals(BuiltInRegistries.ITEM.getKey(st.getItem()))) {
                        total += st.getCount();
                    }
                }
                ItemStack off = player.getOffhandItem();
                if (!off.isEmpty() && targetId.equals(BuiltInRegistries.ITEM.getKey(off.getItem()))) {
                    total += off.getCount();
                }
                yield total;
            }
            case "COOLDOWN" -> {
                Optional<Holder.Reference<Item>> holder = BuiltInRegistries.ITEM.get(targetId);
                if (holder.isEmpty()) {
                    yield 0.0;
                }
                ItemStack probe = new ItemStack(holder.get().value());
                yield player.getCooldowns().getCooldownPercent(probe, 0.0f);
            }
            default -> 0.0;
        };
    }

    @Override
    public MacroValue queryTargetInfo(String prop, double maxDistance) {
        Minecraft client = Minecraft.getInstance();
        LocalPlayer player = client != null ? client.player : null;
        ClientLevel level = client != null ? client.level : null;
        if (client == null || player == null || level == null) {
            return IMcBridge.super.queryTargetInfo(prop, maxDistance);
        }
        double dist = resolveRange(client, maxDistance);
        Vec3 eye = player.getEyePosition(1.0f);
        Vec3 look = player.getViewVector(1.0f);
        Vec3 end = eye.add(look.scale(dist));

        BlockHitResult blockHit = level.clip(new ClipContext(eye, end, ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, player));
        double blockDistSq = blockHit.getType() == HitResult.Type.BLOCK
                ? eye.distanceToSqr(blockHit.getLocation())
                : (dist * dist);

        AABB searchBox = player.getBoundingBox().expandTowards(look.scale(dist)).inflate(1.0);
        EntityHitResult entityHit = ProjectileUtil.getEntityHitResult(
                player, eye, end, searchBox, e -> !e.isSpectator() && e.isPickable(), blockDistSq);
        double entityDistSq = entityHit != null ? eye.distanceToSqr(entityHit.getLocation()) : Double.MAX_VALUE;

        boolean hitEntity = entityHit != null && entityDistSq < blockDistSq;
        boolean hitBlock = !hitEntity && blockHit.getType() == HitResult.Type.BLOCK;

        return switch (prop) {
            case "HIT_TYPE" -> MacroValue.ofString(hitEntity ? "ENTITY" : (hitBlock ? "BLOCK" : "MISS"));
            case "BLOCK_ID" -> {
                if (!hitBlock) {
                    yield MacroValue.ofString("");
                }
                BlockState st = level.getBlockState(blockHit.getBlockPos());
                yield MacroValue.ofString(BuiltInRegistries.BLOCK.getKey(st.getBlock()).toString());
            }
            case "BLOCK_POS" -> {
                if (!hitBlock) {
                    yield MacroValue.ofVector3(Vec3d.ZERO);
                }
                BlockPos bp = blockHit.getBlockPos();
                yield MacroValue.ofVector3(new Vec3d(bp.getX(), bp.getY(), bp.getZ()));
            }
            case "BLOCK_FACE" -> MacroValue.ofString(hitBlock ? blockHit.getDirection().name() : "");
            case "ENTITY_ID" -> MacroValue.ofString(hitEntity
                    ? BuiltInRegistries.ENTITY_TYPE.getKey(entityHit.getEntity().getType()).toString() : "");
            case "ENTITY_NAME" -> MacroValue.ofString(hitEntity ? entityHit.getEntity().getName().getString() : "");
            case "ENTITY_POS" -> {
                if (!hitEntity) {
                    yield MacroValue.ofVector3(Vec3d.ZERO);
                }
                Vec3 ep = entityHit.getEntity().position();
                yield MacroValue.ofVector3(new Vec3d(ep.x, ep.y, ep.z));
            }
            case "DISTANCE" -> {
                if (hitEntity) {
                    yield MacroValue.ofNumber(Math.sqrt(entityDistSq));
                }
                if (hitBlock) {
                    yield MacroValue.ofNumber(Math.sqrt(blockDistSq));
                }
                yield MacroValue.ofNumber(-1.0);
            }
            default -> MacroValue.ofString("");
        };
    }

    @Override
    public MacroValue queryBlockAtInfo(Vec3d pos, String prop) {
        Minecraft client = Minecraft.getInstance();
        ClientLevel level = client != null ? client.level : null;
        if (level == null || pos == null) {
            return IMcBridge.super.queryBlockAtInfo(pos, prop);
        }
        BlockPos bp = BlockPos.containing(pos.x, pos.y, pos.z);
        return switch (prop) {
            case "BLOCK_ID" -> {
                BlockState st = level.getBlockState(bp);
                yield MacroValue.ofString(BuiltInRegistries.BLOCK.getKey(st.getBlock()).toString());
            }
            case "BIOME_ID" -> MacroValue.ofString(
                    level.getBiome(bp).unwrapKey().map(k -> k.location().toString()).orElse(""));
            case "SKY_LIGHT" -> MacroValue.ofNumber(level.getBrightness(LightLayer.SKY, bp));
            case "BLOCK_LIGHT" -> MacroValue.ofNumber(level.getBrightness(LightLayer.BLOCK, bp));
            case "SURFACE_Y" -> MacroValue.ofNumber(
                    level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, bp.getX(), bp.getZ()));
            default -> MacroValue.ofNumber(0.0);
        };
    }

    @Override
    public boolean queryBlockStateAt(Vec3d pos, String prop) {
        Minecraft client = Minecraft.getInstance();
        ClientLevel level = client != null ? client.level : null;
        if (level == null || pos == null) {
            return false;
        }
        BlockPos bp = BlockPos.containing(pos.x, pos.y, pos.z);
        boolean loaded = level.hasChunkAt(bp);
        if ("IS_CHUNK_LOADED".equals(prop)) {
            return loaded;
        }
        if (!loaded) {
            return false;
        }
        BlockState st = level.getBlockState(bp);
        Block b = st.getBlock();
        return switch (prop) {
            case "IS_AIR" -> st.isAir();
            case "IS_SOLID" -> st.blocksMotion();
            case "IS_FLUID" -> !st.getFluidState().isEmpty();
            case "IS_REPLACEABLE" -> st.canBeReplaced();
            case "IS_HAZARD" -> b == Blocks.LAVA || b == Blocks.FIRE || b == Blocks.SOUL_FIRE
                    || b == Blocks.MAGMA_BLOCK || b == Blocks.CACTUS || b == Blocks.SWEET_BERRY_BUSH
                    || b == Blocks.WITHER_ROSE || b == Blocks.CAMPFIRE || b == Blocks.SOUL_CAMPFIRE;
            default -> false;
        };
    }

    @Override
    public MacroValue queryFindBlock(String blockId, double radius, String prop) {
        Minecraft client = Minecraft.getInstance();
        LocalPlayer player = client != null ? client.player : null;
        ClientLevel level = client != null ? client.level : null;
        ResourceLocation id = parseId(blockId);
        if (client == null || player == null || level == null || id == null || !BuiltInRegistries.BLOCK.containsKey(id)) {
            return IMcBridge.super.queryFindBlock(blockId, radius, prop);
        }
        Block targetBlock = BuiltInRegistries.BLOCK.getValue(id);
        double range = resolveRange(client, radius);
        double rangeSq = range * range;
        Vec3 origin = player.position();
        int pChunkX = player.blockPosition().getX() >> 4;
        int pChunkZ = player.blockPosition().getZ() >> 4;
        int chunkRadius = Math.max(1, (int) Math.ceil(range / 16.0));

        List<long[]> chunkCoords = new ArrayList<>();
        for (int dx = -chunkRadius; dx <= chunkRadius; dx++) {
            for (int dz = -chunkRadius; dz <= chunkRadius; dz++) {
                int distSq = dx * dx + dz * dz;
                if (distSq <= (chunkRadius + 1) * (chunkRadius + 1)) {
                    chunkCoords.add(new long[]{pChunkX + dx, pChunkZ + dz, distSq});
                }
            }
        }
        chunkCoords.sort(Comparator.comparingLong(a -> a[2]));

        long deadlineNs = System.nanoTime() + 1_200_000L; // 1.2ms client frame guard
        int count = 0;
        double bestDistSq = Double.MAX_VALUE;
        BlockPos bestPos = null;
        List<double[]> foundForList = "POS_LIST".equals(prop) ? new ArrayList<>() : null;

        int minY = level.getMinY();
        outer:
        for (long[] entry : chunkCoords) {
            if (System.nanoTime() > deadlineNs) {
                break;
            }
            int cx = (int) entry[0];
            int cz = (int) entry[1];
            LevelChunk chunk = level.getChunkSource().getChunkNow(cx, cz);
            if (chunk == null) {
                continue;
            }
            LevelChunkSection[] sections = chunk.getSections();
            for (int si = 0; si < sections.length; si++) {
                if (System.nanoTime() > deadlineNs) {
                    break outer;
                }
                LevelChunkSection sec = sections[si];
                if (sec == null || sec.hasOnlyAir() || !sec.maybeHas(s -> s.is(targetBlock))) {
                    continue;
                }
                int baseY = minY + si * 16;
                int baseX = cx << 4;
                int baseZ = cz << 4;
                for (int y = 0; y < 16; y++) {
                    int wy = baseY + y;
                    double dy = (wy + 0.5) - origin.y;
                    if (dy * dy > rangeSq) {
                        continue;
                    }
                    for (int z = 0; z < 16; z++) {
                        int wz = baseZ + z;
                        double dz = (wz + 0.5) - origin.z;
                        double dyz = dy * dy + dz * dz;
                        if (dyz > rangeSq) {
                            continue;
                        }
                        for (int x = 0; x < 16; x++) {
                            if (!sec.getBlockState(x, y, z).is(targetBlock)) {
                                continue;
                            }
                            int wx = baseX + x;
                            double dx = (wx + 0.5) - origin.x;
                            double d2 = dyz + dx * dx;
                            if (d2 > rangeSq) {
                                continue;
                            }
                            count++;
                            if (d2 < bestDistSq) {
                                bestDistSq = d2;
                                bestPos = new BlockPos(wx, wy, wz);
                            }
                            if (foundForList != null && foundForList.size() < 256) {
                                foundForList.add(new double[]{wx, wy, wz, d2});
                            }
                        }
                    }
                }
            }
        }

        if ("COUNT".equals(prop)) {
            return MacroValue.ofNumber(count);
        }
        if ("POS_LIST".equals(prop)) {
            MacroList list = new MacroList(256);
            if (foundForList != null) {
                foundForList.sort(Comparator.comparingDouble(a -> a[3]));
                for (double[] p : foundForList) {
                    list.append(MacroValue.ofVector3(new Vec3d(p[0], p[1], p[2])));
                }
            }
            return MacroValue.ofList(list);
        }
        return MacroValue.ofVector3(bestPos == null
                ? Vec3d.ZERO
                : new Vec3d(bestPos.getX(), bestPos.getY(), bestPos.getZ()));
    }

    private Entity findNearestMatchingEntity(ClientLevel level, LocalPlayer self, String category, double maxDist, int[] outCount) {
        double maxDistSq = maxDist * maxDist;
        Vec3 origin = self.position();
        Entity best = null;
        double bestDistSq = Double.MAX_VALUE;
        int count = 0;
        String cat = category == null ? "HOSTILE" : category.toUpperCase(Locale.ROOT);
        for (Entity e : level.entitiesForRendering()) {
            if (e == self || !e.isAlive()) {
                continue;
            }
            boolean match = switch (cat) {
                case "HOSTILE" -> e instanceof Enemy;
                case "PASSIVE" -> e instanceof Animal || e instanceof AmbientCreature
                        || e instanceof WaterAnimal || e instanceof AbstractVillager;
                case "PLAYER" -> e instanceof Player;
                case "ITEM" -> e instanceof ItemEntity;
                case "PROJECTILE" -> e instanceof Projectile;
                default -> true;
            };
            if (!match) {
                continue;
            }
            double d2 = e.position().distanceToSqr(origin);
            if (d2 <= maxDistSq) {
                count++;
                if (d2 < bestDistSq) {
                    bestDistSq = d2;
                    best = e;
                }
            }
        }
        if (outCount != null) {
            outCount[0] = count;
        }
        return best;
    }

    @Override
    public MacroValue queryNearestEntity(String category, double radius, String prop) {
        Minecraft client = Minecraft.getInstance();
        LocalPlayer player = client != null ? client.player : null;
        ClientLevel level = client != null ? client.level : null;
        if (client == null || player == null || level == null) {
            return IMcBridge.super.queryNearestEntity(category, radius, prop);
        }
        double range = resolveRange(client, radius);
        int[] count = new int[1];
        Entity nearest = findNearestMatchingEntity(level, player, category, range, count);
        if ("COUNT".equals(prop)) {
            return MacroValue.ofNumber(count[0]);
        }
        if (nearest == null) {
            return IMcBridge.super.queryNearestEntity(category, radius, prop);
        }
        return switch (prop) {
            case "POS" -> {
                Vec3 p = nearest.position();
                yield MacroValue.ofVector3(new Vec3d(p.x, p.y, p.z));
            }
            case "VELOCITY" -> MacroValue.ofVector3(actualTickVelocity(nearest));
            case "DISTANCE" -> MacroValue.ofNumber(nearest.position().distanceTo(player.position()));
            case "YAW" -> MacroValue.ofNumber(nearest.getYRot());
            case "PITCH" -> MacroValue.ofNumber(nearest.getXRot());
            case "TYPE_ID" -> MacroValue.ofString(BuiltInRegistries.ENTITY_TYPE.getKey(nearest.getType()).toString());
            case "NAME" -> MacroValue.ofString(nearest.getName().getString());
            default -> MacroValue.ofString("");
        };
    }

    @Override
    public boolean queryNearestEntityState(String category, double radius, String prop) {
        Minecraft client = Minecraft.getInstance();
        LocalPlayer player = client != null ? client.player : null;
        ClientLevel level = client != null ? client.level : null;
        if (client == null || player == null || level == null) {
            return false;
        }
        double range = resolveRange(client, radius);
        Entity nearest = findNearestMatchingEntity(level, player, category, range, null);
        if (nearest == null) {
            return false;
        }
        return switch (prop) {
            case "EXISTS" -> true;
            case "ON_FIRE" -> nearest.isOnFire();
            case "FACING_PLAYER" -> {
                Vec3 look = nearest.getLookAngle().normalize();
                Vec3 toPlayer = player.getEyePosition().subtract(nearest.getEyePosition()).normalize();
                yield look.dot(toPlayer) > 0.7;
            }
            case "LINE_OF_SIGHT" -> {
                HitResult hr = level.clip(new ClipContext(
                        player.getEyePosition(),
                        nearest.getEyePosition(),
                        ClipContext.Block.COLLIDER,
                        ClipContext.Fluid.NONE,
                        player));
                yield hr.getType() == HitResult.Type.MISS;
            }
            default -> false;
        };
    }

    @Override
    public MacroValue queryWorldInfo(String prop) {
        Minecraft client = Minecraft.getInstance();
        ClientLevel level = client != null ? client.level : null;
        LocalPlayer player = client != null ? client.player : null;
        ClientPacketListener conn = client != null ? client.getConnection() : null;
        return switch (prop) {
            case "DAY_TIME" -> MacroValue.ofNumber(level != null ? (level.getDayTime() % 24000L) : 0);
            case "GAME_TIME" -> MacroValue.ofNumber(level != null ? level.getGameTime() : 0);
            case "DAY_COUNT" -> MacroValue.ofNumber(level != null ? (level.getDayTime() / 24000L) : 0);
            case "ONLINE_COUNT" -> MacroValue.ofNumber(conn != null ? conn.getOnlinePlayers().size() : 0);
            case "PING" -> {
                if (conn != null && player != null) {
                    PlayerInfo info = conn.getPlayerInfo(player.getUUID());
                    yield MacroValue.ofNumber(info != null ? info.getLatency() : 0);
                }
                yield MacroValue.ofNumber(0);
            }
            case "FPS" -> MacroValue.ofNumber(client != null ? client.getFps() : 0);
            case "BORDER_DIST" -> {
                if (level != null && player != null) {
                    WorldBorder wb = level.getWorldBorder();
                    yield MacroValue.ofNumber(wb.getDistanceToBorder(player));
                }
                yield MacroValue.ofNumber(0);
            }
            case "DIMENSION" -> MacroValue.ofString(level != null ? level.dimension().location().toString() : "");
            case "SERVER_NAME" -> {
                ServerData sd = client != null ? client.getCurrentServer() : null;
                yield MacroValue.ofString(sd != null ? sd.name : (client != null && client.isLocalServer() ? "local" : ""));
            }
            case "MC_VERSION" -> MacroValue.ofString(getMinecraftVersion());
            case "LAST_CHAT" -> MacroValue.ofString(ClientMessageTracker.getLastChatMessage());
            case "ACTION_BAR" -> MacroValue.ofString(ClientMessageTracker.getLastActionBar());
            case "TITLE" -> MacroValue.ofString(ClientMessageTracker.getLastTitle());
            case "ONLINE_PLAYERS" -> {
                MacroList list = new MacroList(256);
                if (conn != null) {
                    for (PlayerInfo pi : conn.getOnlinePlayers()) {
                        if (pi.getProfile() != null && pi.getProfile().name() != null) {
                            list.append(MacroValue.ofString(pi.getProfile().name()));
                        }
                    }
                }
                yield MacroValue.ofList(list);
            }
            default -> MacroValue.ofNumber(0.0);
        };
    }

    @Override
    public boolean queryClientState(String prop) {
        Minecraft client = Minecraft.getInstance();
        ClientLevel level = client != null ? client.level : null;
        return switch (prop) {
            case "GUI_OPEN" -> isGuiOpen();
            case "WINDOW_FOCUSED" -> isWindowFocused();
            case "IS_DAY" -> level != null && level.isBrightOutside();
            case "IS_RAINING" -> level != null && level.isRaining();
            case "IS_THUNDERING" -> level != null && level.isThundering();
            case "IS_SINGLEPLAYER" -> client != null && client.isLocalServer();
            case "MOUSE_MOVED" -> wasPlayerMouseMovedThisTick();
            default -> false;
        };
    }

    @Override
    public void setSuppressedRealKey(LogicalKey key, boolean suppressed) {
        VirtualInputState.getInstance().setSuppressedRealKey(key, suppressed);
    }

    @Override
    public void setScriptCameraActive(boolean active) {
        SmoothCameraController.getInstance().setScriptCameraActive(active);
    }

    @Override
    public void requestSmoothLookRelative(float deltaYaw, float deltaPitch, int durationTicks) {
        SmoothCameraController.getInstance().requestSmoothLookRelative(deltaYaw, deltaPitch, durationTicks);
    }

    @Override
    public void requestLookAt(Vec3d targetPos, int durationTicks) {
        SmoothCameraController.getInstance().requestLookAt(targetPos, durationTicks);
    }

    @Override
    public void setCameraPerspective(String perspective) {
        Minecraft client = Minecraft.getInstance();
        if (client == null || client.options == null) {
            return;
        }
        CameraType type = switch (perspective == null ? "FIRST_PERSON" : perspective) {
            case "THIRD_PERSON_BACK" -> CameraType.THIRD_PERSON_BACK;
            case "THIRD_PERSON_FRONT" -> CameraType.THIRD_PERSON_FRONT;
            default -> CameraType.FIRST_PERSON;
        };
        client.options.setCameraType(type);
    }

    @Override
    public void sendRawKeyCombo(String combo, String mode) {
        RawInputController.sendRawKeyCombo(combo, mode);
    }

    @Override
    public void sendRawMouseAction(String button, String mode) {
        RawInputController.sendRawMouseAction(button, mode);
    }

    @Override
    public void sendRawMouseMove(double x, double y, String mode) {
        RawInputController.sendRawMouseMove(x, y, mode);
    }

    @Override
    public void releaseAllRawInputs() {
        RawInputController.releaseAll();
    }

    @Override
    public int getOpenContainerSlotCount() {
        LocalPlayer player = getPlayer();
        if (player == null || player.containerMenu == null || player.containerMenu == player.inventoryMenu) {
            return 0;
        }
        int count = 0;
        Inventory playerInv = player.getInventory();
        for (Slot slot : player.containerMenu.slots) {
            if (slot.container != playerInv) {
                count++;
            }
        }
        return count;
    }

    @Override
    public MacroValue querySlotInfo(String region, int slotIndex, String prop) {
        if (region == null || region.isEmpty() || "PLAYER".equals(region)) {
            return querySlotInfo(slotIndex, prop);
        }
        LocalPlayer player = getPlayer();
        if (player == null || slotIndex < 0) {
            return "ITEM_ID".equals(prop) ? MacroValue.ofString("") : MacroValue.ofNumber(0.0);
        }
        Slot target = resolveMenuSlot(player, "CONTAINER", slotIndex);
        if (target == null) {
            return "ITEM_ID".equals(prop) ? MacroValue.ofString("") : MacroValue.ofNumber(0.0);
        }
        ItemStack stack = target.getItem();
        return switch (prop) {
            case "ITEM_ID" -> MacroValue.ofString(itemIdOf(stack));
            case "COUNT" -> MacroValue.ofNumber(stack.isEmpty() ? 0 : stack.getCount());
            case "DURABILITY" -> MacroValue.ofNumber(remainingDurability(stack));
            case "DURABILITY_PCT" -> MacroValue.ofNumber(durabilityPercent(stack));
            default -> MacroValue.ofNumber(0.0);
        };
    }

    @Override
    public void moveSlotItems(String fromRegion, int fromSlot, String toRegion, int toSlot, int count) {
        Minecraft client = Minecraft.getInstance();
        LocalPlayer player = client != null ? client.player : null;
        MultiPlayerGameMode gameMode = client != null ? client.gameMode : null;
        if (player == null || gameMode == null || player.containerMenu == null) {
            return;
        }
        if (count == 0) {
            return;
        }
        String srcReg = (fromRegion == null || fromRegion.isEmpty()) ? "PLAYER" : fromRegion;
        String dstReg = (toRegion == null || toRegion.isEmpty()) ? "PLAYER" : toRegion;
        if (srcReg.equals(dstReg) && fromSlot == toSlot) {
            return;
        }
        AbstractContainerMenu menu = player.containerMenu;
        if ("CONTAINER".equals(srcReg) || "CONTAINER".equals(dstReg)) {
            if (menu == player.inventoryMenu) {
                showClientLog("move slot 跳过：当前未打开任何容器界面。", LogLevel.WARN);
                return;
            }
        }
        Slot src = resolveMenuSlot(player, srcReg, fromSlot);
        Slot dst = resolveMenuSlot(player, dstReg, toSlot);
        if (src == null || dst == null) {
            showClientLog("move slot 跳过：槽位越界或当前界面不可达 (" + srcReg + ":" + fromSlot + " -> " + dstReg + ":" + toSlot + ")。", LogLevel.WARN);
            return;
        }
        if (src.index == dst.index) {
            return;
        }
        ItemStack srcStack = src.getItem();
        if (srcStack.isEmpty()) {
            return;
        }
        if (!clearCarriedIfNeeded(menu, gameMode, player)) {
            showClientLog("move slot 拒绝执行：光标已持有物品且无空格可归位。", LogLevel.WARN);
            return;
        }
        ItemStack dstStack = dst.getItem();
        boolean sameItem = !dstStack.isEmpty() && ItemStack.isSameItemSameComponents(srcStack, dstStack);
        if (count > 0 && !dstStack.isEmpty() && !sameItem) {
            showClientLog("move slot 取消：目标格物品不同，不支持部分数量搬运。", LogLevel.WARN);
            return;
        }
        if (!dst.mayPlace(srcStack)) {
            showClientLog("move slot 取消：目标格不接受该物品类型。", LogLevel.WARN);
            return;
        }
        if (count < 0) {
            // Transfer all, merge stacks, or swap different items.
            if (!dstStack.isEmpty() && !sameItem && !src.mayPlace(dstStack)) {
                showClientLog("move slot 取消：无法与目标格物品互换。", LogLevel.WARN);
                return;
            }
            gameMode.handleInventoryMouseClick(menu.containerId, src.index, 0, ClickType.PICKUP, player);
            gameMode.handleInventoryMouseClick(menu.containerId, dst.index, 0, ClickType.PICKUP, player);
            if (!menu.getCarried().isEmpty()) {
                gameMode.handleInventoryMouseClick(menu.containerId, src.index, 0, ClickType.PICKUP, player);
            }
        } else {
            int maxStack = dst.getMaxStackSize(srcStack);
            int dstRoom = dstStack.isEmpty() ? maxStack : Math.max(0, maxStack - dstStack.getCount());
            int toMove = Math.min(Math.min(count, srcStack.getCount()), dstRoom);
            if (toMove <= 0) {
                return;
            }
            gameMode.handleInventoryMouseClick(menu.containerId, src.index, 0, ClickType.PICKUP, player);
            if (toMove >= srcStack.getCount()) {
                gameMode.handleInventoryMouseClick(menu.containerId, dst.index, 0, ClickType.PICKUP, player);
            } else {
                for (int i = 0; i < toMove; i++) {
                    gameMode.handleInventoryMouseClick(menu.containerId, dst.index, 1, ClickType.PICKUP, player);
                }
            }
            if (!menu.getCarried().isEmpty()) {
                gameMode.handleInventoryMouseClick(menu.containerId, src.index, 0, ClickType.PICKUP, player);
            }
        }
        if (!menu.getCarried().isEmpty()) {
            clearCarriedIfNeeded(menu, gameMode, player);
        }
    }

    @Override
    public void quickMoveSlot(String region, int slotIndex) {
        Minecraft client = Minecraft.getInstance();
        LocalPlayer player = client != null ? client.player : null;
        MultiPlayerGameMode gameMode = client != null ? client.gameMode : null;
        if (player == null || gameMode == null || player.containerMenu == null) {
            return;
        }
        String reg = (region == null || region.isEmpty()) ? "CONTAINER" : region;
        if ("CONTAINER".equals(reg) && player.containerMenu == player.inventoryMenu) {
            showClientLog("quick move 跳过：当前未打开任何容器界面。", LogLevel.WARN);
            return;
        }
        Slot slot = resolveMenuSlot(player, reg, slotIndex);
        if (slot == null) {
            showClientLog("quick move 跳过：槽位越界或不可达 (" + reg + ":" + slotIndex + ")。", LogLevel.WARN);
            return;
        }
        if (!slot.hasItem()) {
            return;
        }
        gameMode.handleInventoryMouseClick(player.containerMenu.containerId, slot.index, 0, ClickType.QUICK_MOVE, player);
    }

    @Override
    public String validateCommandSyntax(String rawCommand) {
        return com.macroblocks.client.ui.CommandAssistService.validateSyntax(rawCommand);
    }

    private static Slot resolveMenuSlot(LocalPlayer player, String region, int slotIndex) {
        if (slotIndex < 0 || player == null || player.containerMenu == null) {
            return null;
        }
        AbstractContainerMenu menu = player.containerMenu;
        Inventory playerInv = player.getInventory();
        if ("CONTAINER".equals(region)) {
            if (menu == player.inventoryMenu) {
                return null;
            }
            int idx = 0;
            for (Slot s : menu.slots) {
                if (s.container != playerInv) {
                    if (idx == slotIndex) {
                        return s;
                    }
                    idx++;
                }
            }
            return null;
        }
        // PLAYER region: slot.getContainerSlot() matches Inventory index (0..8 hotbar, 9..35 main, 36..39 armor, 40 offhand)
        for (Slot s : menu.slots) {
            if (s.container == playerInv && s.getContainerSlot() == slotIndex) {
                return s;
            }
        }
        return null;
    }

    private static boolean clearCarriedIfNeeded(AbstractContainerMenu menu, MultiPlayerGameMode gameMode, LocalPlayer player) {
        if (menu.getCarried().isEmpty()) {
            return true;
        }
        Inventory playerInv = player.getInventory();
        for (Slot s : menu.slots) {
            if (s.container == playerInv && !s.hasItem() && s.mayPlace(menu.getCarried())) {
                gameMode.handleInventoryMouseClick(menu.containerId, s.index, 0, ClickType.PICKUP, player);
                if (menu.getCarried().isEmpty()) {
                    return true;
                }
            }
        }
        return menu.getCarried().isEmpty();
    }

    @Override
    public void performHandAction(String mode) {
        Minecraft client = Minecraft.getInstance();
        LocalPlayer player = client != null ? client.player : null;
        MultiPlayerGameMode gameMode = client != null ? client.gameMode : null;
        if (player == null || gameMode == null) {
            return;
        }
        if ("STOP_USE".equals(mode)) {
            gameMode.releaseUsingItem(player);
        } else if ("USE_OFF".equals(mode)) {
            gameMode.useItem(player, InteractionHand.OFF_HAND);
            player.swing(InteractionHand.OFF_HAND);
        } else {
            gameMode.useItem(player, InteractionHand.MAIN_HAND);
            player.swing(InteractionHand.MAIN_HAND);
        }
    }

    @Override
    public void interactBlockAt(Vec3d pos, String face) {
        Minecraft client = Minecraft.getInstance();
        LocalPlayer player = client != null ? client.player : null;
        MultiPlayerGameMode gameMode = client != null ? client.gameMode : null;
        if (player == null || gameMode == null || pos == null) {
            return;
        }
        BlockPos bp = BlockPos.containing(pos.x, pos.y, pos.z);
        Vec3 center = Vec3.atCenterOf(bp);
        double reach = player.blockInteractionRange();
        if (player.getEyePosition().distanceToSqr(center) > (reach + 1.0) * (reach + 1.0)) {
            showClientLog("interact block 跳过：目标超出可触及距离。", LogLevel.WARN);
            return;
        }
        Direction dir = switch (face == null ? "AUTO" : face) {
            case "UP" -> Direction.UP;
            case "DOWN" -> Direction.DOWN;
            case "NORTH" -> Direction.NORTH;
            case "SOUTH" -> Direction.SOUTH;
            case "EAST" -> Direction.EAST;
            case "WEST" -> Direction.WEST;
            default -> Direction.getApproximateNearest(player.getEyePosition().subtract(center));
        };
        Vec3 hitVec = center.add(dir.getStepX() * 0.5, dir.getStepY() * 0.5, dir.getStepZ() * 0.5);
        BlockHitResult bhr = new BlockHitResult(hitVec, dir, bp, false);
        gameMode.useItemOn(player, InteractionHand.MAIN_HAND, bhr);
        player.swing(InteractionHand.MAIN_HAND);
    }

    @Override
    public boolean performBlockAction(Vec3d pos, String face, String action) {
        String act = (action == null || action.isEmpty()) ? "INTERACT" : action;
        if ("INTERACT".equals(act)) {
            interactBlockAt(pos, face);
            return false;
        }
        Minecraft client = Minecraft.getInstance();
        LocalPlayer player = client != null ? client.player : null;
        ClientLevel level = client != null ? client.level : null;
        MultiPlayerGameMode gameMode = client != null ? client.gameMode : null;
        if (player == null || level == null || gameMode == null || pos == null) {
            return false;
        }
        BlockPos bp = BlockPos.containing(pos.x, pos.y, pos.z);
        Vec3 center = Vec3.atCenterOf(bp);
        double reach = player.blockInteractionRange();
        if (player.getEyePosition().distanceToSqr(center) > (reach + 1.0) * (reach + 1.0)) {
            if ("BREAK".equals(act)) {
                stopBreakingBlock();
            }
            showClientLog("block " + act + " 跳过：目标超出可触及距离。", LogLevel.WARN);
            return false;
        }
        boolean explicitFace = face != null && !face.isEmpty() && !"AUTO".equals(face);
        Direction dir = switch (face == null ? "AUTO" : face) {
            case "UP" -> Direction.UP;
            case "DOWN" -> Direction.DOWN;
            case "NORTH" -> Direction.NORTH;
            case "SOUTH" -> Direction.SOUTH;
            case "EAST" -> Direction.EAST;
            case "WEST" -> Direction.WEST;
            default -> Direction.getApproximateNearest(player.getEyePosition().subtract(center));
        };

        if ("PLACE_MAIN".equals(act) || "PLACE_OFF".equals(act)) {
            InteractionHand hand = "PLACE_OFF".equals(act) ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND;
            BlockState targetState = level.getBlockState(bp);
            if (targetState.canBeReplaced()) {
                Direction[] candidates = explicitFace
                        ? new Direction[]{dir.getOpposite(), Direction.DOWN, Direction.NORTH, Direction.SOUTH, Direction.EAST, Direction.WEST, Direction.UP}
                        : new Direction[]{Direction.DOWN, Direction.NORTH, Direction.SOUTH, Direction.EAST, Direction.WEST, Direction.UP};
                for (Direction offset : candidates) {
                    BlockPos supportPos = bp.relative(offset);
                    if (!level.getBlockState(supportPos).canBeReplaced()) {
                        Direction hitFace = offset.getOpposite();
                        Vec3 supportCenter = Vec3.atCenterOf(supportPos);
                        Vec3 hitVec = supportCenter.add(hitFace.getStepX() * 0.5, hitFace.getStepY() * 0.5, hitFace.getStepZ() * 0.5);
                        BlockHitResult bhr = new BlockHitResult(hitVec, hitFace, supportPos, false);
                        gameMode.useItemOn(player, hand, bhr);
                        player.swing(hand);
                        return false;
                    }
                }
            }
            Vec3 hitVec = center.add(dir.getStepX() * 0.5, dir.getStepY() * 0.5, dir.getStepZ() * 0.5);
            BlockHitResult bhr = new BlockHitResult(hitVec, dir, bp, false);
            gameMode.useItemOn(player, hand, bhr);
            player.swing(hand);
            return false;
        }

        if ("PUNCH".equals(act)) {
            if (!level.getBlockState(bp).isAir()) {
                gameMode.startDestroyBlock(bp, dir);
                player.swing(InteractionHand.MAIN_HAND);
            }
            return false;
        }

        if ("BREAK".equals(act)) {
            BlockState state = level.getBlockState(bp);
            if (state.isAir()) {
                if (bp.equals(activeBreakingPos)) {
                    stopBreakingBlock();
                }
                return false;
            }
            if (!player.isCreative() && state.getDestroySpeed(level, bp) < 0.0f) {
                stopBreakingBlock();
                showClientLog("block BREAK 跳过：目标方块不可破坏。", LogLevel.WARN);
                return false;
            }
            if (!bp.equals(activeBreakingPos) || !gameMode.isDestroying()) {
                activeBreakingPos = bp;
                gameMode.startDestroyBlock(bp, dir);
            } else {
                gameMode.continueDestroyBlock(bp, dir);
            }
            player.swing(InteractionHand.MAIN_HAND);
            if (level.getBlockState(bp).isAir()) {
                activeBreakingPos = null;
                return false;
            }
            return true;
        }
        return false;
    }

    @Override
    public void stopBreakingBlock() {
        Minecraft client = Minecraft.getInstance();
        MultiPlayerGameMode gameMode = client != null ? client.gameMode : null;
        if (gameMode != null && (activeBreakingPos != null || gameMode.isDestroying())) {
            gameMode.stopDestroyBlock();
        }
        activeBreakingPos = null;
    }

    @Override
    public void interactNearestEntity(String category, double radius, String action) {
        Minecraft client = Minecraft.getInstance();
        LocalPlayer player = client != null ? client.player : null;
        ClientLevel level = client != null ? client.level : null;
        MultiPlayerGameMode gameMode = client != null ? client.gameMode : null;
        if (player == null || level == null || gameMode == null) {
            return;
        }
        double reach = player.entityInteractionRange();
        double effectiveRadius = radius < 0.0 ? reach : Math.min(radius, reach + 0.5);
        Entity nearest = findNearestMatchingEntity(level, player, category, effectiveRadius, null);
        if (nearest == null) {
            return;
        }
        if ("INTERACT_MAIN".equals(action)) {
            gameMode.interact(player, nearest, InteractionHand.MAIN_HAND);
            player.swing(InteractionHand.MAIN_HAND);
        } else if ("INTERACT_OFF".equals(action)) {
            gameMode.interact(player, nearest, InteractionHand.OFF_HAND);
            player.swing(InteractionHand.OFF_HAND);
        } else {
            gameMode.attack(player, nearest);
            player.swing(InteractionHand.MAIN_HAND);
        }
    }

    @Override
    public void performSessionAction(String mode) {
        Minecraft client = Minecraft.getInstance();
        if (client == null) {
            return;
        }
        client.execute(() -> {
            if ("RESPAWN".equals(mode)) {
                if (client.player != null && client.player.isDeadOrDying()) {
                    client.player.respawn();
                }
            } else {
                client.disconnectFromWorld(Component.literal("Disconnected by MacroBlocks script"));
            }
        });
    }

    @Override
    public void showLocalNotification(String mode, String text) {
        Minecraft client = Minecraft.getInstance();
        if (client == null) {
            return;
        }
        String safe = text == null ? "" : text;
        client.execute(() -> {
            if ("CLIPBOARD".equals(mode)) {
                if (client.keyboardHandler != null) {
                    client.keyboardHandler.setClipboard(safe);
                }
            } else if ("TITLE".equals(mode)) {
                if (client.gui != null) {
                    client.gui.setTitle(Component.literal(safe));
                }
            } else if ("SUBTITLE".equals(mode)) {
                if (client.gui != null) {
                    client.gui.setSubtitle(Component.literal(safe));
                }
            } else if (client.player != null) {
                client.player.displayClientMessage(Component.literal(safe), true);
            }
        });
    }

    @Override
    public void playLocalSound(String soundKey, float volume, float pitch) {
        Minecraft client = Minecraft.getInstance();
        if (client == null || client.getSoundManager() == null) {
            return;
        }
        SoundEvent event = switch (soundKey == null ? "XP_ORB" : soundKey) {
            case "LEVEL_UP" -> SoundEvents.PLAYER_LEVELUP;
            case "UI_CLICK" -> SoundEvents.UI_BUTTON_CLICK.value();
            case "ANVIL" -> SoundEvents.ANVIL_LAND;
            case "ARROW_HIT" -> SoundEvents.ARROW_HIT_PLAYER;
            case "SHIELD_BLOCK" -> SoundEvents.SHIELD_BLOCK.value();
            case "BELL" -> SoundEvents.BELL_BLOCK;
            default -> SoundEvents.EXPERIENCE_ORB_PICKUP;
        };
        float v = Mth.clamp(volume, 0.0f, 4.0f);
        float p = Mth.clamp(pitch, 0.5f, 2.0f);
        client.execute(() -> client.getSoundManager().play(SimpleSoundInstance.forUI(event, p, v)));
    }

    @Override
    public void performClientUtility(String mode) {
        Minecraft client = Minecraft.getInstance();
        if (client == null) {
            return;
        }
        client.execute(() -> {
            if ("CLOSE_SCREEN".equals(mode)) {
                if (client.player != null) {
                    client.player.closeContainer();
                }
                client.setScreen(null);
            } else if ("CLEAR_TITLES".equals(mode)) {
                if (client.gui != null) {
                    client.gui.clearTitles();
                }
            } else {
                Screenshot.grab(client.gameDirectory, client.getMainRenderTarget(), msg -> {
                    if (client.player != null && msg != null) {
                        client.player.displayClientMessage(msg, false);
                    }
                });
            }
        });
    }

    @Override
    public IExternalPathingBridge getExternalPathing() {
        return BaritonePathingBridge.getInstance();
    }
}
