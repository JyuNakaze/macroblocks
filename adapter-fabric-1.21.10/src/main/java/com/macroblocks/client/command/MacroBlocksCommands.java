package com.macroblocks.client.command;

import com.macroblocks.client.runtime.MacroBlocksRuntime;
import com.macroblocks.client.ui.LifecycleSettingsScreen;
import com.macroblocks.client.ui.MacroEditorScreen;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandManager;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

import java.nio.file.Paths;
import java.util.List;

/**
 * Client-side commands (/macroblocks ...) for loading, reloading, listing, and stopping scripts in M1.
 */
public final class MacroBlocksCommands {
    private static final SuggestionProvider<FabricClientCommandSource> SCRIPT_SUGGESTIONS = (ctx, builder) -> {
        for (String name : MacroBlocksRuntime.getInstance().getRepository().listScriptNames()) {
            builder.suggest(name);
        }
        return builder.buildFuture();
    };

    private MacroBlocksCommands() {
    }

    public static void register() {
        ClientCommandRegistrationCallback.EVENT.register((dispatcher, registryAccess) ->
                dispatcher.register(ClientCommandManager.literal("macroblocks")
                        .then(ClientCommandManager.literal("list").executes(ctx -> {
                            List<String> scripts = MacroBlocksRuntime.getInstance().getRepository().listScriptNames();
                            if (scripts.isEmpty()) {
                                ctx.getSource().sendFeedback(Component.literal("[MacroBlocks] No scripts found.")
                                        .withStyle(ChatFormatting.YELLOW));
                            } else {
                                ctx.getSource().sendFeedback(Component.literal(
                                        "[MacroBlocks] Scripts: " + String.join(", ", scripts))
                                        .withStyle(ChatFormatting.AQUA));
                            }
                            return 1;
                        }))
                        .then(ClientCommandManager.literal("load")
                                .then(ClientCommandManager.argument("name", StringArgumentType.greedyString())
                                        .suggests(SCRIPT_SUGGESTIONS)
                                        .executes(ctx -> {
                                            String name = StringArgumentType.getString(ctx, "name");
                                            try {
                                                MacroBlocksRuntime.getInstance().requestLoadScript(name, true);
                                                return 1;
                                            } catch (Exception e) {
                                                ctx.getSource().sendError(Component.literal(
                                                        "[MacroBlocks] Failed to load '" + name + "': " + e.getMessage()));
                                                return 0;
                                            }
                                        })))
                        .then(ClientCommandManager.literal("import")
                                .then(ClientCommandManager.argument("path", StringArgumentType.greedyString())
                                        .executes(ctx -> {
                                            String rawPath = StringArgumentType.getString(ctx, "path");
                                            try {
                                                String imported = MacroBlocksRuntime.getInstance()
                                                        .getRepository()
                                                        .importExternalScript(Paths.get(rawPath));
                                                MacroBlocksRuntime.getInstance().requestLoadScript(imported, true);
                                                return 1;
                                            } catch (Exception e) {
                                                ctx.getSource().sendError(Component.literal(
                                                        "[MacroBlocks] Import failed: " + e.getMessage()));
                                                return 0;
                                            }
                                        })))
                        .then(ClientCommandManager.literal("reload").executes(ctx -> {
                            try {
                                boolean reloaded = MacroBlocksRuntime.getInstance().reloadActiveScript();
                                if (!reloaded) {
                                    ctx.getSource().sendError(Component.literal("[MacroBlocks] No script available to reload."));
                                    return 0;
                                }
                                return 1;
                            } catch (Exception e) {
                                ctx.getSource().sendError(Component.literal(
                                        "[MacroBlocks] Reload failed: " + e.getMessage()));
                                return 0;
                            }
                        }))
                        .then(ClientCommandManager.literal("stop").executes(ctx -> {
                            MacroBlocksRuntime.getInstance().emergencyStop();
                            return 1;
                        }))
                        .then(ClientCommandManager.literal("hud").executes(ctx -> {
                            boolean visible = MacroBlocksRuntime.getInstance().toggleHud();
                            ctx.getSource().sendFeedback(Component.literal(
                                    "[MacroBlocks] Debug HUD " + (visible ? "shown" : "hidden"))
                                    .withStyle(ChatFormatting.AQUA));
                            return 1;
                        }))
                        .then(ClientCommandManager.literal("edit").executes(ctx -> {
                            Minecraft client = ctx.getSource().getClient();
                            client.execute(() -> client.setScreen(new MacroEditorScreen()));
                            return 1;
                        }))
                        .then(ClientCommandManager.literal("settings").executes(ctx -> {
                            Minecraft client = ctx.getSource().getClient();
                            client.execute(() -> client.setScreen(new LifecycleSettingsScreen(null)));
                            return 1;
                        }))
                )
        );
    }
}
