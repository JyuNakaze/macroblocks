package com.macroblocks.core.ir;

import com.macroblocks.core.json.JsonParseException;
import com.macroblocks.core.json.JsonParser;
import com.macroblocks.core.json.JsonValue;
import com.macroblocks.core.json.JsonWriter;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;

/**
 * Packages block selections into reusable CustomBlockDef entries, persists standalone custom block JSON,
 * and recursively inlines all referenced custom block dependencies on script export.
 */
public final class CustomBlockPackager {
    private CustomBlockPackager() {
    }

    public static CustomBlockDef packageBlocks(
            String name,
            List<CustomBlockParam> params,
            List<BlockNode> body
    ) {
        if (name == null || name.trim().isEmpty()) {
            throw new IllegalArgumentException("Custom block name cannot be empty");
        }
        List<CustomBlockParam> safeParams = params == null
                ? Collections.<CustomBlockParam>emptyList()
                : params;
        List<BlockNode> safeBody = body == null
                ? Collections.<BlockNode>emptyList()
                : body;
        return new CustomBlockDef(name.trim(), safeParams, safeBody);
    }

    public static String serializeCustomBlock(CustomBlockDef def) {
        if (def == null) {
            throw new IllegalArgumentException("CustomBlockDef cannot be null");
        }
        JsonWriter w = new JsonWriter();
        IrSerializer.writeCustomBlockDef(w, def);
        return w.toString() + "\n";
    }

    public static CustomBlockDef parseCustomBlock(String json) {
        try {
            JsonValue root = JsonParser.parse(json);
            return IrParser.parseCustomBlockDef(root);
        } catch (JsonParseException e) {
            throw new IrParseException("Invalid JSON in custom block: " + e.getMessage(), e);
        }
    }

    /**
     * Collects all CALL_CUSTOM dependencies transitively from threads and nested custom blocks,
     * returning a self-contained ScriptIr with those dependencies inlined into customBlocks.
     */
    public static ScriptIr inlineDependencies(
            ScriptIr script,
            Function<String, CustomBlockDef> libraryResolver
    ) {
        if (script == null) {
            throw new IllegalArgumentException("ScriptIr cannot be null");
        }
        Map<String, CustomBlockDef> resolved = new LinkedHashMap<String, CustomBlockDef>();
        Set<String> visited = new HashSet<String>();

        for (ThreadDef thread : script.getThreads()) {
            collectFromBlocks(thread.getBody(), script, libraryResolver, resolved, visited);
        }

        // Preserve any custom blocks already declared directly on the script even if unreferenced
        for (CustomBlockDef existing : script.getCustomBlocks()) {
            if (!resolved.containsKey(existing.getName())) {
                resolved.put(existing.getName(), existing);
            }
        }

        return new ScriptIr(
                script.getSchemaVersion(),
                script.getMcVersion(),
                script.getScriptName(),
                script.getVariables(),
                new ArrayList<CustomBlockDef>(resolved.values()),
                script.getThreads(),
                script.getDisabledStacks(),
                script.getDisabledExprs()
        );
    }

    private static void collectFromBlocks(
            List<BlockNode> blocks,
            ScriptIr script,
            Function<String, CustomBlockDef> libraryResolver,
            Map<String, CustomBlockDef> resolved,
            Set<String> visited
    ) {
        if (blocks == null) {
            return;
        }
        for (BlockNode block : blocks) {
            if (block.getOp() == BlockOp.CALL_CUSTOM) {
                String targetName = block.getCustomBlockName();
                if (targetName != null && !targetName.isEmpty() && visited.add(targetName)) {
                    CustomBlockDef def = script.findCustomBlock(targetName);
                    if (def == null && libraryResolver != null) {
                        def = libraryResolver.apply(targetName);
                    }
                    if (def != null) {
                        resolved.put(targetName, def);
                        collectFromBlocks(def.getBody(), script, libraryResolver, resolved, visited);
                    }
                }
            }
            collectFromBlocks(block.getDoBlocks(), script, libraryResolver, resolved, visited);
            collectFromBlocks(block.getElseBlocks(), script, libraryResolver, resolved, visited);
        }
    }
}
