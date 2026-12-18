package com.macroblocks.uicore;

import com.macroblocks.core.ir.BlockNode;
import com.macroblocks.core.ir.BlockOp;
import com.macroblocks.core.ir.CustomBlockDef;
import com.macroblocks.core.ir.CustomBlockPackager;
import com.macroblocks.core.ir.CustomBlockParam;
import com.macroblocks.core.ir.IrParser;
import com.macroblocks.core.ir.IrSerializer;
import com.macroblocks.core.ir.ScriptIr;
import com.macroblocks.core.validation.IdSuggestionMatcher;
import com.macroblocks.core.validation.PreflightReport;
import com.macroblocks.core.validation.PreflightValidator;
import com.macroblocks.core.validation.ValidationIssue;
import com.macroblocks.core.bridge.IMcBridge;
import com.macroblocks.core.bridge.LogLevel;
import com.macroblocks.core.bridge.LogicalKey;
import com.macroblocks.core.bridge.Vec3d;
import com.macroblocks.uicore.canvas.BlockLayoutEngine;
import com.macroblocks.uicore.canvas.Rect;
import com.macroblocks.uicore.editor.BlockEditorController;
import com.macroblocks.uicore.editor.IEditorHost;
import com.macroblocks.uicore.model.EditorBlock;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

public class M3EditorFeaturesTest {

    private static final class StubBridge implements IMcBridge {
        private final List<String> validItems = Arrays.asList("minecraft:cooked_beef", "minecraft:diamond_sword");

        @Override public void setVirtualKeyState(LogicalKey key, boolean down) {}
        @Override public boolean isRealKeyDown(LogicalKey key) { return false; }
        @Override public void selectHotbarSlot(int slotIndex) {}
        @Override public void requestSmoothLook(float targetYaw, float targetPitch, int durationTicks) {}
        @Override public boolean wasPlayerMouseMovedThisTick() { return false; }
        @Override public Vec3d getPlayerPos() { return Vec3d.ZERO; }
        @Override public float getPlayerYaw() { return 0; }
        @Override public float getPlayerPitch() { return 0; }
        @Override public float getPlayerHealth() { return 20; }
        @Override public int getPlayerHunger() { return 20; }
        @Override public int findHotbarSlotByItemId(String itemId) { return -1; }
        @Override public int findInventorySlotByItemId(String itemId) { return -1; }
        @Override public boolean isValidItemId(String itemId) { return validItems.contains(itemId); }
        @Override public boolean isValidBlockId(String blockId) { return "minecraft:stone".equals(blockId); }
        @Override public String getTargetedBlockId(double maxDistance) { return ""; }
        @Override public boolean isGuiOpen() { return false; }
        @Override public boolean isWindowFocused() { return true; }
        @Override public void showClientLog(String message, LogLevel level) {}
        @Override public String getMinecraftVersion() { return "1.21.10"; }
        @Override public Path getVersionedConfigDir() { return Paths.get("mock"); }

        @Override
        public List<String> suggestItemIds(String query, int limit) {
            return IdSuggestionMatcher.suggest(query, validItems, limit);
        }
    }

    private static final class M3Host implements IEditorHost {
        final Map<String, String> scripts = new LinkedHashMap<String, String>();
        final Map<String, CustomBlockDef> customLibrary = new LinkedHashMap<String, CustomBlockDef>();
        final StubBridge bridge = new StubBridge();
        String activeFile;
        ScriptIr lastExported;
        boolean settingsOpened;

        @Override
        public List<String> listScripts() {
            return new ArrayList<String>(scripts.keySet());
        }

        @Override
        public ScriptIr loadScript(String fileName) {
            return IrParser.parse(scripts.get(fileName));
        }

        @Override
        public void saveScript(String fileName, ScriptIr script, boolean activate) {
            scripts.put(fileName, IrSerializer.serialize(script));
            if (activate) activeFile = fileName;
        }

        @Override
        public String getActiveScriptFile() {
            return activeFile;
        }

        @Override
        public String getMinecraftVersion() {
            return "1.21.10";
        }

        @Override
        public void closeEditor() {
        }

        @Override
        public List<String> listCustomBlocks() {
            return new ArrayList<String>(customLibrary.keySet());
        }

        @Override
        public CustomBlockDef loadCustomBlock(String name) {
            return customLibrary.get(name);
        }

        @Override
        public void saveCustomBlock(CustomBlockDef def) {
            customLibrary.put(def.getName(), def);
        }

        @Override
        public void exportScript(String fileName, ScriptIr inlinedScript) {
            this.lastExported = inlinedScript;
        }

        @Override
        public PreflightReport validateScript(ScriptIr script) {
            return PreflightValidator.validate(script, bridge, customLibrary::get);
        }

        @Override
        public void openSettings() {
            settingsOpened = true;
        }
    }

    @Test
    void packageSelectionAsCustomBlockAndExportWithDependencyInlining() {
        M3Host host = new M3Host();
        CustomBlockDef helperLib = CustomBlockPackager.packageBlocks(
                "lib_helper",
                Collections.<CustomBlockParam>emptyList(),
                Collections.singletonList(BlockNode.builder("h1", BlockOp.YIELD).build())
        );
        host.customLibrary.put("lib_helper", helperLib);

        host.scripts.put("demo.json", "{\n"
                + "  \"schemaVersion\": 1,\n"
                + "  \"mcVersion\": \"1.21.10\",\n"
                + "  \"scriptName\": \"demo\",\n"
                + "  \"variables\": [],\n"
                + "  \"customBlocks\": [],\n"
                + "  \"threads\": [\n"
                + "    {\n"
                + "      \"id\": \"t1\",\n"
                + "      \"name\": \"Main\",\n"
                + "      \"onStart\": { \"triggerType\": \"ON_SCRIPT_LOAD\", \"priority\": 5 },\n"
                + "      \"body\": [\n"
                + "        { \"id\": \"b1\", \"op\": \"CALL_CUSTOM\", \"name\": \"lib_helper\", \"args\": [] },\n"
                + "        { \"id\": \"b2\", \"op\": \"KEY_PRESS\", \"key\": \"JUMP\" }\n"
                + "      ]\n"
                + "    }\n"
                + "  ]\n"
                + "}");
        host.activeFile = "demo.json";

        BlockEditorController controller = new BlockEditorController(host);
        MockRenderContext rc = new MockRenderContext();
        controller.render(rc, 1000, 600, 0, 0);

        // Select second block ("b2": KEY_PRESS) by clicking its header
        int canvasLeft = controller.getCanvasLeft();
        BlockLayoutEngine.BlockLayout b2Layout = controller.getLastLayout().threads.get(0).blocks.get(1);
        Rect hdr = b2Layout.headerBounds;
        controller.mouseClicked(
                canvasLeft + hdr.x + 12,
                hdr.centerY(),
                0
        );
        controller.mouseReleased(
                canvasLeft + hdr.x + 12,
                hdr.centerY(),
                0
        );

        CustomBlockDef packaged = controller.packageSelectionAsCustomBlock("jump_once");
        assertNotNull(packaged);
        assertTrue(host.customLibrary.containsKey("jump_once"));
        assertEquals(BlockOp.CALL_CUSTOM, controller.getDocument().getThreads().get(0).getBody().get(1).getOp());
        assertEquals("jump_once", controller.getDocument().getThreads().get(0).getBody().get(1).getCustomBlockName());

        // Export should inline both jump_once and external library dependency lib_helper
        ScriptIr exported = controller.exportCurrentScript();
        assertNotNull(host.lastExported);
        assertNotNull(exported.findCustomBlock("jump_once"));
        assertNotNull(exported.findCustomBlock("lib_helper"));
    }

    @Test
    void preflightHighlightsInvalidIdAndQuickReplaceFixesIt() {
        M3Host host = new M3Host();
        host.scripts.put("bad.json", "{\n"
                + "  \"schemaVersion\": 1,\n"
                + "  \"mcVersion\": \"1.21.10\",\n"
                + "  \"scriptName\": \"bad\",\n"
                + "  \"variables\": [],\n"
                + "  \"customBlocks\": [],\n"
                + "  \"threads\": [\n"
                + "    {\n"
                + "      \"id\": \"t1\",\n"
                + "      \"name\": \"Eat\",\n"
                + "      \"onStart\": { \"triggerType\": \"ON_SCRIPT_LOAD\", \"priority\": 5 },\n"
                + "      \"body\": [\n"
                + "        { \"id\": \"bad_item\", \"op\": \"SELECT_ITEM\", \"itemId\": \"minecraft:coked_bef\" }\n"
                + "      ]\n"
                + "    }\n"
                + "  ]\n"
                + "}");
        host.activeFile = "bad.json";

        BlockEditorController controller = new BlockEditorController(host);
        MockRenderContext rc = new MockRenderContext();
        controller.render(rc, 1000, 600, 0, 0);

        assertFalse(controller.getLastValidationReport().isValid());
        assertTrue(rc.drawnTexts.contains("!"));

        // Click the [!] badge next to the invalid block
        int canvasLeft = controller.getCanvasLeft();
        BlockLayoutEngine.BlockLayout badLayout = controller.getLastLayout().threads.get(0).blocks.get(0);
        int badgeClickX = canvasLeft + badLayout.headerBounds.right() + 10;
        int badgeClickY = badLayout.headerBounds.centerY();
        controller.mouseClicked(badgeClickX, badgeClickY, 0);

        ValidationIssue issue = controller.getActiveQuickFixIssue();
        assertNotNull(issue);
        assertEquals("minecraft:cooked_beef", issue.getSuggestions().get(0));

        // Apply quick-replace via controller
        EditorBlock blk = controller.getDocument().getThreads().get(0).getBody().get(0);
        controller.applyQuickReplace(issue, blk, issue.getSuggestions().get(0), false);
        assertTrue(controller.getLastValidationReport().isValid());
        assertEquals("minecraft:cooked_beef", blk.getItemIdExpr().getStringValue());
    }
}
