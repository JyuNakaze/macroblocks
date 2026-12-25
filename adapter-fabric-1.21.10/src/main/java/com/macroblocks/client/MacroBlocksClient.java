package com.macroblocks.client;

import com.macroblocks.MacroBlocks;
import com.macroblocks.client.bridge.ClientMessageTracker;
import com.macroblocks.client.command.MacroBlocksCommands;
import com.macroblocks.client.hud.MacroDebugHud;
import com.macroblocks.client.runtime.MacroBlocksRuntime;
import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.KeyMapping;

/**
 * Fabric 1.21.10 client entrypoint wiring keybindings, tick scheduler, lifecycle hooks, HUD, and commands.
 */
public final class MacroBlocksClient implements ClientModInitializer {
    private static KeyMapping killSwitchKey;
    private static KeyMapping toggleHudKey;
    private static KeyMapping openEditorKey;

    @Override
    public void onInitializeClient() {
        KeyMapping.Category category = KeyMapping.Category.register(MacroBlocks.id("main"));
        killSwitchKey = KeyBindingHelper.registerKeyBinding(new KeyMapping(
                "key.macroblocks.kill_switch",
                InputConstants.Type.KEYSYM,
                InputConstants.KEY_F8,
                category
        ));
        toggleHudKey = KeyBindingHelper.registerKeyBinding(new KeyMapping(
                "key.macroblocks.toggle_hud",
                InputConstants.Type.KEYSYM,
                InputConstants.KEY_F9,
                category
        ));
        openEditorKey = KeyBindingHelper.registerKeyBinding(new KeyMapping(
                "key.macroblocks.open_editor",
                InputConstants.Type.KEYSYM,
                InputConstants.KEY_K,
                category
        ));

        MacroBlocksRuntime runtime = MacroBlocksRuntime.getInstance();
        runtime.initialize();

        ClientTickEvents.START_CLIENT_TICK.register(runtime::onClientTick);
        ClientReceiveMessageEvents.CHAT.register((message, signedMessage, sender, params, receptionTimestamp) ->
                ClientMessageTracker.setLastChatMessage(message == null ? "" : message.getString()));
        ClientReceiveMessageEvents.GAME.register((message, overlay) -> {
            String text = message == null ? "" : message.getString();
            if (overlay) {
                ClientMessageTracker.setLastActionBar(text);
            } else {
                ClientMessageTracker.setLastChatMessage(text);
            }
        });
        ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> runtime.onJoinWorld());
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> runtime.onDisconnect());
        HudElementRegistry.addLast(MacroBlocks.id("debug_hud"), MacroDebugHud::render);
        MacroBlocksCommands.register();
    }

    public static KeyMapping getKillSwitchKey() {
        return killSwitchKey;
    }

    public static KeyMapping getToggleHudKey() {
        return toggleHudKey;
    }

    public static KeyMapping getOpenEditorKey() {
        return openEditorKey;
    }
}
