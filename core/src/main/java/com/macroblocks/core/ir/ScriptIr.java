package com.macroblocks.core.ir;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Parsed Script IR v1 document.
 */
public final class ScriptIr {
    public static final int CURRENT_SCHEMA_VERSION = 1;

    private final int schemaVersion;
    private final String mcVersion;
    private final String scriptName;
    private final List<VariableDef> variables;
    private final List<CustomBlockDef> customBlocks;
    private final Map<String, CustomBlockDef> customBlockByName;
    private final List<ThreadDef> threads;
    private final List<FloatingStackDef> disabledStacks;
    private final List<FloatingExprDef> disabledExprs;

    public ScriptIr(
            int schemaVersion,
            String mcVersion,
            String scriptName,
            List<VariableDef> variables,
            List<CustomBlockDef> customBlocks,
            List<ThreadDef> threads
    ) {
        this(
                schemaVersion,
                mcVersion,
                scriptName,
                variables,
                customBlocks,
                threads,
                Collections.<FloatingStackDef>emptyList(),
                Collections.<FloatingExprDef>emptyList()
        );
    }

    public ScriptIr(
            int schemaVersion,
            String mcVersion,
            String scriptName,
            List<VariableDef> variables,
            List<CustomBlockDef> customBlocks,
            List<ThreadDef> threads,
            List<FloatingStackDef> disabledStacks
    ) {
        this(
                schemaVersion,
                mcVersion,
                scriptName,
                variables,
                customBlocks,
                threads,
                disabledStacks,
                Collections.<FloatingExprDef>emptyList()
        );
    }

    public ScriptIr(
            int schemaVersion,
            String mcVersion,
            String scriptName,
            List<VariableDef> variables,
            List<CustomBlockDef> customBlocks,
            List<ThreadDef> threads,
            List<FloatingStackDef> disabledStacks,
            List<FloatingExprDef> disabledExprs
    ) {
        this.schemaVersion = schemaVersion;
        this.mcVersion = mcVersion;
        this.scriptName = scriptName;
        this.variables = Collections.unmodifiableList(new ArrayList<VariableDef>(variables));
        this.customBlocks = Collections.unmodifiableList(new ArrayList<CustomBlockDef>(customBlocks));
        Map<String, CustomBlockDef> map = new LinkedHashMap<String, CustomBlockDef>();
        for (CustomBlockDef def : customBlocks) {
            map.put(def.getName(), def);
        }
        this.customBlockByName = Collections.unmodifiableMap(map);
        this.threads = Collections.unmodifiableList(new ArrayList<ThreadDef>(threads));
        this.disabledStacks = disabledStacks == null
                ? Collections.<FloatingStackDef>emptyList()
                : Collections.unmodifiableList(new ArrayList<FloatingStackDef>(disabledStacks));
        this.disabledExprs = disabledExprs == null
                ? Collections.<FloatingExprDef>emptyList()
                : Collections.unmodifiableList(new ArrayList<FloatingExprDef>(disabledExprs));
    }

    public int getSchemaVersion() {
        return schemaVersion;
    }

    public String getMcVersion() {
        return mcVersion;
    }

    public String getScriptName() {
        return scriptName;
    }

    public List<VariableDef> getVariables() {
        return variables;
    }

    public List<CustomBlockDef> getCustomBlocks() {
        return customBlocks;
    }

    public CustomBlockDef findCustomBlock(String name) {
        return customBlockByName.get(name);
    }

    public List<ThreadDef> getThreads() {
        return threads;
    }

    public List<FloatingStackDef> getDisabledStacks() {
        return disabledStacks;
    }

    public List<FloatingExprDef> getDisabledExprs() {
        return disabledExprs;
    }
}
