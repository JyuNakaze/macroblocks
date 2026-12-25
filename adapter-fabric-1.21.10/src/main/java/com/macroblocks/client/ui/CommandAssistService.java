package com.macroblocks.client.ui;

import com.macroblocks.uicore.editor.CommandAssistResult;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.ParseResults;
import com.mojang.brigadier.StringReader;
import com.mojang.brigadier.context.CommandContextBuilder;
import com.mojang.brigadier.context.ParsedCommandNode;
import com.mojang.brigadier.context.StringRange;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.suggestion.Suggestion;
import com.mojang.brigadier.suggestion.Suggestions;
import com.mojang.brigadier.tree.CommandNode;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandManager;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.multiplayer.ClientSuggestionProvider;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

/**
 * Native Minecraft Brigadier command autocomplete, usage hints, and syntax diagnostics
 * for chat [执行命令] blocks.
 */
public final class CommandAssistService {
    private static final int MAX_SUGGESTIONS = 30;
    private static final int MAX_USAGE_HINTS = 2;
    private static final long SUGGESTION_TIMEOUT_MS = 25L;

    private CommandAssistService() {
    }

    public static CommandAssistResult inspect(String rawCommand, int cursorPos) {
        Minecraft client = Minecraft.getInstance();
        ClientPacketListener connection = client != null ? client.getConnection() : null;
        if (connection == null) {
            return CommandAssistResult.EMPTY;
        }
        String raw = rawCommand == null ? "" : rawCommand;
        int clampedCursor = Math.max(0, Math.min(raw.length(), cursorPos));
        int offset = raw.startsWith("/") ? 1 : 0;
        String body = raw.substring(offset);
        int adjCursor = Math.max(0, Math.min(body.length(), clampedCursor - offset));

        CommandDispatcher<ClientSuggestionProvider> serverDisp = connection.getCommands();
        ClientSuggestionProvider source = connection.getSuggestionsProvider();
        if (serverDisp == null || source == null) {
            return CommandAssistResult.EMPTY;
        }

        CommandDispatcher<FabricClientCommandSource> clientDisp = getClientDispatcher();
        FabricClientCommandSource clientSource = (source instanceof FabricClientCommandSource)
                ? (FabricClientCommandSource) source
                : null;

        ParseResults<ClientSuggestionProvider> serverParse = parse(serverDisp, body, source);
        boolean useClientParse = false;
        ParseResults<FabricClientCommandSource> clientParse = null;
        if (clientDisp != null && clientSource != null && shouldTryClientDispatcher(serverParse, body)) {
            clientParse = parse(clientDisp, body, clientSource);
            if (isBetterClientParse(serverParse, clientParse)) {
                useClientParse = true;
            }
        }

        // Collect suggestions (merge root completions from both dispatchers)
        Map<String, CommandAssistResult.Suggestion> merged = new LinkedHashMap<>();
        String beforeCursor = body.substring(0, adjCursor);
        boolean completingRoot = !beforeCursor.contains(" ");
        if (completingRoot) {
            collectSuggestions(serverDisp, serverParse, adjCursor, offset, merged);
            if (clientDisp != null && clientSource != null) {
                ParseResults<FabricClientCommandSource> cp = clientParse != null
                        ? clientParse
                        : parse(clientDisp, body, clientSource);
                collectSuggestions(clientDisp, cp, adjCursor, offset, merged);
            }
        } else if (useClientParse) {
            collectSuggestions(clientDisp, clientParse, adjCursor, offset, merged);
        } else {
            collectSuggestions(serverDisp, serverParse, adjCursor, offset, merged);
        }

        List<CommandAssistResult.Suggestion> list = new ArrayList<>(merged.values());
        list.sort(Comparator.comparing(s -> s.text.toLowerCase()));
        if (list.size() > MAX_SUGGESTIONS) {
            list = new ArrayList<>(list.subList(0, MAX_SUGGESTIONS));
        }

        // Usage hint & syntax error
        String usageHint;
        String errorMsg;
        int errorStart;
        if (useClientParse) {
            usageHint = extractUsageHint(clientDisp, clientParse, clientSource);
            errorMsg = extractSyntaxError(clientParse, body);
            errorStart = extractErrorStart(clientParse, body, offset);
        } else {
            usageHint = extractUsageHint(serverDisp, serverParse, source);
            errorMsg = extractSyntaxError(serverParse, body);
            errorStart = extractErrorStart(serverParse, body, offset);
        }

        if (body.trim().isEmpty()) {
            errorMsg = "";
            errorStart = 0;
        }
        return new CommandAssistResult(list, usageHint, errorMsg, errorStart);
    }

    public static String validateSyntax(String rawCommand) {
        Minecraft client = Minecraft.getInstance();
        ClientPacketListener connection = client != null ? client.getConnection() : null;
        if (connection == null) {
            return null;
        }
        String raw = rawCommand == null ? "" : rawCommand;
        int offset = raw.startsWith("/") ? 1 : 0;
        String body = raw.substring(offset);
        if (body.trim().isEmpty()) {
            return null;
        }
        CommandDispatcher<ClientSuggestionProvider> serverDisp = connection.getCommands();
        ClientSuggestionProvider source = connection.getSuggestionsProvider();
        if (serverDisp == null || source == null) {
            return null;
        }
        ParseResults<ClientSuggestionProvider> serverParse = parse(serverDisp, body, source);
        String serverErr = extractSyntaxError(serverParse, body);
        if (serverErr.isEmpty()) {
            return null;
        }
        CommandDispatcher<FabricClientCommandSource> clientDisp = getClientDispatcher();
        if (clientDisp != null && source instanceof FabricClientCommandSource) {
            ParseResults<FabricClientCommandSource> clientParse = parse(clientDisp, body, (FabricClientCommandSource) source);
            String clientErr = extractSyntaxError(clientParse, body);
            if (clientErr.isEmpty()) {
                return null;
            }
            if (isBetterClientParse(serverParse, clientParse)) {
                return clientErr;
            }
        }
        return serverErr;
    }

    private static CommandDispatcher<FabricClientCommandSource> getClientDispatcher() {
        try {
            return ClientCommandManager.getActiveDispatcher();
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static <S> ParseResults<S> parse(CommandDispatcher<S> dispatcher, String body, S source) {
        StringReader reader = new StringReader(body);
        if (reader.canRead() && reader.peek() == '/') {
            reader.skip();
        }
        return dispatcher.parse(reader, source);
    }

    private static boolean shouldTryClientDispatcher(ParseResults<ClientSuggestionProvider> serverParse, String body) {
        if (body.trim().isEmpty()) {
            return true;
        }
        return !serverParse.getExceptions().isEmpty()
                || serverParse.getContext().getNodes().isEmpty()
                || serverParse.getReader().canRead();
    }

    private static boolean isBetterClientParse(
            ParseResults<ClientSuggestionProvider> serverParse,
            ParseResults<FabricClientCommandSource> clientParse
    ) {
        int sNodes = serverParse.getContext().getNodes().size();
        int cNodes = clientParse.getContext().getNodes().size();
        if (cNodes > sNodes) {
            return true;
        }
        if (cNodes == sNodes && !serverParse.getExceptions().isEmpty() && clientParse.getExceptions().isEmpty()) {
            return true;
        }
        return false;
    }

    private static <S> void collectSuggestions(
            CommandDispatcher<S> dispatcher,
            ParseResults<S> parse,
            int adjCursor,
            int offset,
            Map<String, CommandAssistResult.Suggestion> out
    ) {
        try {
            CompletableFuture<Suggestions> future = dispatcher.getCompletionSuggestions(parse, adjCursor);
            Suggestions suggestions = future.getNow(null);
            if (suggestions == null) {
                suggestions = future.get(SUGGESTION_TIMEOUT_MS, TimeUnit.MILLISECONDS);
            }
            if (suggestions == null || suggestions.isEmpty()) {
                return;
            }
            StringRange range = suggestions.getRange();
            int start = Math.max(0, range.getStart() + offset);
            int end = Math.max(start, range.getEnd() + offset);
            for (Suggestion s : suggestions.getList()) {
                String text = s.getText();
                if (text == null || out.containsKey(text)) {
                    continue;
                }
                String tip = s.getTooltip() != null ? s.getTooltip().getString() : "";
                out.put(text, new CommandAssistResult.Suggestion(text, tip, start, end));
            }
        } catch (Throwable ignored) {
            // Never stall the render thread if server suggestions take too long.
        }
    }

    private static <S> String extractUsageHint(CommandDispatcher<S> dispatcher, ParseResults<S> parse, S source) {
        try {
            CommandContextBuilder<S> ctx = parse.getContext().getLastChild();
            List<ParsedCommandNode<S>> nodes = ctx.getNodes();
            if (nodes.isEmpty()) {
                return "";
            }
            CommandNode<S> deepest = nodes.get(nodes.size() - 1).getNode();
            Map<CommandNode<S>, String> usages = dispatcher.getSmartUsage(deepest, source);
            if (usages == null || usages.isEmpty()) {
                return "";
            }
            String prefix = deepest.getName();
            StringBuilder sb = new StringBuilder();
            int count = 0;
            for (String u : usages.values()) {
                if (count >= MAX_USAGE_HINTS) {
                    break;
                }
                if (count > 0) {
                    sb.append(" | ");
                }
                sb.append('/').append(prefix).append(' ').append(u);
                count++;
            }
            return sb.toString();
        } catch (Throwable ignored) {
            return "";
        }
    }

    private static <S> String extractSyntaxError(ParseResults<S> parse, String body) {
        if (body.trim().isEmpty()) {
            return "";
        }
        Map<CommandNode<S>, CommandSyntaxException> exceptions = parse.getExceptions();
        if (!exceptions.isEmpty()) {
            CommandSyntaxException first = exceptions.values().iterator().next();
            return first.getRawMessage() != null ? first.getRawMessage().getString() : first.getMessage();
        }
        if (parse.getContext().getNodes().isEmpty()) {
            return "未知命令";
        }
        if (parse.getReader().canRead()) {
            String rem = parse.getReader().getRemaining().trim();
            return rem.isEmpty() ? "" : ("多余或无效参数: " + rem);
        }
        CommandContextBuilder<S> last = parse.getContext().getLastChild();
        if (last.getCommand() == null) {
            return "命令不完整，请继续输入参数";
        }
        return "";
    }

    private static <S> int extractErrorStart(ParseResults<S> parse, String body, int offset) {
        if (!parse.getExceptions().isEmpty()) {
            return Math.max(0, parse.getExceptions().values().iterator().next().getCursor() + offset);
        }
        if (parse.getReader().canRead()) {
            return Math.max(0, parse.getReader().getCursor() + offset);
        }
        return Math.max(0, body.length() + offset);
    }
}
