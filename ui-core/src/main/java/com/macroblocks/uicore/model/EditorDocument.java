package com.macroblocks.uicore.model;

import com.macroblocks.core.ir.CustomBlockDef;
import com.macroblocks.core.ir.FloatingExprDef;
import com.macroblocks.core.ir.FloatingStackDef;
import com.macroblocks.core.ir.ScriptIr;
import com.macroblocks.core.ir.ThreadDef;
import com.macroblocks.core.ir.TriggerType;
import com.macroblocks.core.ir.VariableDef;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/**
 * Mutable script document edited in the visual block GUI.
 */
public final class EditorDocument {
    private int schemaVersion = ScriptIr.CURRENT_SCHEMA_VERSION;
    private String mcVersion;
    private String scriptName;
    private final List<VariableDef> variables = new ArrayList<VariableDef>();
    private final List<CustomBlockDef> customBlocks = new ArrayList<CustomBlockDef>();
    private final List<EditorCustomDef> customDefs = new ArrayList<EditorCustomDef>();
    private final List<EditorThread> threads = new ArrayList<EditorThread>();
    private final List<FloatingStack> floatingStacks = new ArrayList<FloatingStack>();
    private final List<FloatingExpr> floatingExprs = new ArrayList<FloatingExpr>();

    public EditorDocument(String scriptName, String mcVersion) {
        this.scriptName = (scriptName == null || scriptName.trim().isEmpty()) ? "new_script" : scriptName;
        this.mcVersion = mcVersion == null ? "1.21.10" : mcVersion;
    }

    public static EditorDocument createBlank(String scriptName, String mcVersion) {
        EditorDocument doc = new EditorDocument(scriptName, mcVersion);
        doc.threads.add(new EditorThread(32.0, 28.0, "thread_main", "Main Thread", TriggerType.HOTKEY));
        return doc;
    }

    public static EditorDocument fromScriptIr(ScriptIr ir) {
        if (ir == null) {
            return createBlank("new_script", "1.21.10");
        }
        EditorDocument doc = new EditorDocument(ir.getScriptName(), ir.getMcVersion());
        doc.schemaVersion = ir.getSchemaVersion();
        doc.variables.addAll(ir.getVariables());
        List<CustomBlockDef> rawCustoms = ir.getCustomBlocks();
        for (int i = 0; i < rawCustoms.size(); i++) {
            CustomBlockDef def = rawCustoms.get(i);
            doc.customDefs.add(EditorCustomDef.fromCustomBlockDef(def, 32.0 + i * 340.0, 320.0));
        }

        double x = 32.0;
        double y = 28.0;
        List<ThreadDef> defs = ir.getThreads();
        for (int i = 0; i < defs.size(); i++) {
            doc.threads.add(EditorThread.fromThreadDef(defs.get(i), x, y));
            x += 340.0;
            if ((i + 1) % 2 == 0) {
                x = 32.0;
                y += 280.0;
            }
        }
        for (FloatingStackDef fs : ir.getDisabledStacks()) {
            doc.floatingStacks.add(FloatingStack.fromFloatingStackDef(fs));
        }
        for (FloatingExprDef fe : ir.getDisabledExprs()) {
            doc.floatingExprs.add(FloatingExpr.fromFloatingExprDef(fe));
        }
        return doc;
    }

    public ScriptIr toScriptIr() {
        List<ThreadDef> threadDefs = new ArrayList<ThreadDef>(threads.size());
        for (EditorThread t : threads) {
            threadDefs.add(t.toThreadDef());
        }
        List<FloatingStackDef> disabledDefs = new ArrayList<FloatingStackDef>(floatingStacks.size());
        for (FloatingStack fs : floatingStacks) {
            if (!fs.getBlocks().isEmpty()) {
                disabledDefs.add(fs.toFloatingStackDef());
            }
        }
        List<FloatingExprDef> disabledExprDefs = new ArrayList<FloatingExprDef>(floatingExprs.size());
        for (FloatingExpr fe : floatingExprs) {
            if (fe.getExpr() != null) {
                disabledExprDefs.add(fe.toFloatingExprDef());
            }
        }
        List<CustomBlockDef> mergedCustoms = new ArrayList<CustomBlockDef>();
        for (EditorCustomDef ed : customDefs) {
            mergedCustoms.add(ed.toCustomBlockDef());
        }
        for (CustomBlockDef legacy : customBlocks) {
            if (findCustomDef(legacy.getName()) == null) {
                mergedCustoms.add(legacy);
            }
        }
        return new ScriptIr(
                schemaVersion,
                mcVersion,
                (scriptName == null || scriptName.trim().isEmpty()) ? "untitled" : scriptName.trim(),
                variables,
                mergedCustoms,
                threadDefs,
                disabledDefs,
                disabledExprDefs
        );
    }

    public EditorDocument deepCopy() {
        EditorDocument copy = new EditorDocument(scriptName, mcVersion);
        copy.schemaVersion = schemaVersion;
        copy.variables.addAll(variables);
        copy.customBlocks.addAll(customBlocks);
        for (EditorCustomDef ed : customDefs) {
            copy.customDefs.add(ed.deepCopy(false));
        }
        for (EditorThread t : threads) {
            copy.threads.add(t.deepCopy(false));
        }
        for (FloatingStack fs : floatingStacks) {
            copy.floatingStacks.add(fs.deepCopy(false));
        }
        for (FloatingExpr fe : floatingExprs) {
            copy.floatingExprs.add(fe.deepCopy(false));
        }
        return copy;
    }

    public int getSchemaVersion() {
        return schemaVersion;
    }

    public String getMcVersion() {
        return mcVersion;
    }

    public void setMcVersion(String mcVersion) {
        this.mcVersion = mcVersion;
    }

    public String getScriptName() {
        return scriptName;
    }

    public void setScriptName(String scriptName) {
        this.scriptName = scriptName;
    }

    public List<VariableDef> getVariables() {
        return variables;
    }

    public List<CustomBlockDef> getCustomBlocks() {
        return customBlocks;
    }

    public List<EditorCustomDef> getCustomDefs() {
        return customDefs;
    }

    public EditorCustomDef findCustomDef(String name) {
        if (name == null) {
            return null;
        }
        for (EditorCustomDef def : customDefs) {
            if (name.equals(def.getName())) {
                return def;
            }
        }
        return null;
    }

    public CustomBlockDef findCustomBlockDef(String name) {
        EditorCustomDef ed = findCustomDef(name);
        if (ed != null) {
            return ed.toCustomBlockDef();
        }
        if (name != null) {
            for (CustomBlockDef def : customBlocks) {
                if (name.equals(def.getName())) {
                    return def;
                }
            }
        }
        return null;
    }

    public List<EditorThread> getThreads() {
        return threads;
    }

    public List<FloatingStack> getFloatingStacks() {
        return floatingStacks;
    }

    public List<FloatingExpr> getFloatingExprs() {
        return floatingExprs;
    }

    public boolean hasVariable(String name) {
        if (name == null) {
            return false;
        }
        for (VariableDef v : variables) {
            if (name.equals(v.getName())) {
                return true;
            }
        }
        return false;
    }

    public boolean addVariable(VariableDef def) {
        if (def == null || hasVariable(def.getName())) {
            return false;
        }
        variables.add(def);
        return true;
    }

    public boolean removeVariable(String name) {
        if (name == null) {
            return false;
        }
        for (Iterator<VariableDef> it = variables.iterator(); it.hasNext(); ) {
            if (name.equals(it.next().getName())) {
                it.remove();
                return true;
            }
        }
        return false;
    }
}
