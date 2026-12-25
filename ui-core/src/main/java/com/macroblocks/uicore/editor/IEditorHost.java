package com.macroblocks.uicore.editor;

import com.macroblocks.core.ir.CustomBlockDef;
import com.macroblocks.core.ir.ScriptIr;
import com.macroblocks.core.validation.PreflightReport;

import java.util.Collections;
import java.util.List;

/**
 * Adapter callback bridge allowing the pure Java 8 editor controller to list, load, save,
 * validate, package custom blocks, export inlined scripts, and open settings.
 */
public interface IEditorHost {
    List<String> listScripts();

    ScriptIr loadScript(String fileName) throws Exception;

    void saveScript(String fileName, ScriptIr script, boolean activate) throws Exception;

    String getActiveScriptFile();

    String getMinecraftVersion();

    void closeEditor();

    default List<String> listCustomBlocks() {
        return Collections.emptyList();
    }

    default CustomBlockDef loadCustomBlock(String name) throws Exception {
        return null;
    }

    default void saveCustomBlock(CustomBlockDef def) throws Exception {
    }

    default void exportScript(String fileName, ScriptIr inlinedScript) throws Exception {
    }

    default PreflightReport validateScript(ScriptIr script) {
        return PreflightReport.empty();
    }

    default void openSettings() {
    }

    default void playUiSound(UiSoundEvent sound) {
    }

    default boolean isBaritoneAvailable() {
        return false;
    }

    default List<GameIdSuggestion> suggestGameIds(GameIdCategory category, String query, int limit) {
        return Collections.emptyList();
    }
}
