package com.macroblocks.uicore;

import com.macroblocks.core.ir.BlockOp;
import com.macroblocks.core.ir.CustomBlockDef;
import com.macroblocks.core.ir.ExprOp;
import com.macroblocks.core.ir.IrParser;
import com.macroblocks.core.ir.IrSerializer;
import com.macroblocks.core.ir.ScriptIr;
import com.macroblocks.core.ir.TriggerType;
import com.macroblocks.core.ir.VariableDef;
import com.macroblocks.core.value.MacroValue;
import com.macroblocks.core.value.ValueType;
import com.macroblocks.uicore.canvas.BlockLayoutEngine;
import com.macroblocks.uicore.canvas.CanvasViewport;
import com.macroblocks.uicore.canvas.ParamSlot;
import com.macroblocks.uicore.canvas.Rect;
import com.macroblocks.uicore.canvas.SnapTarget;
import com.macroblocks.uicore.editor.BlockEditorController;
import com.macroblocks.uicore.editor.IEditorHost;
import com.macroblocks.uicore.editor.InlineTextEditor;
import com.macroblocks.uicore.editor.ToolboxPalette;
import com.macroblocks.uicore.editor.UiSoundEvent;
import com.macroblocks.uicore.input.UiKeyCodes;
import com.macroblocks.uicore.model.EditorBlock;
import com.macroblocks.uicore.model.EditorExpr;
import com.macroblocks.uicore.model.EditorThread;
import com.macroblocks.uicore.model.FloatingExpr;
import com.macroblocks.uicore.model.FloatingStack;
import com.macroblocks.uicore.render.BlockShapeRenderer;
import com.macroblocks.uicore.render.IRenderContext;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

public class BlockEditorControllerTest {

    private static final class MockEditorHost implements IEditorHost {
        final Map<String, String> savedJson = new LinkedHashMap<String, String>();
        final List<UiSoundEvent> playedSounds = new ArrayList<UiSoundEvent>();
        String activeFile;
        boolean closed;
        boolean baritoneAvailable;
        int saveCalls;
        boolean lastSaveActivate;
        java.util.function.BiFunction<String, Integer, com.macroblocks.uicore.editor.CommandAssistResult> commandInspector;

        @Override
        public List<String> listScripts() {
            return new ArrayList<String>(savedJson.keySet());
        }

        @Override
        public ScriptIr loadScript(String fileName) {
            String raw = savedJson.get(fileName);
            if (raw == null) {
                throw new IllegalArgumentException("Not found: " + fileName);
            }
            return IrParser.parse(raw);
        }

        @Override
        public void saveScript(String fileName, ScriptIr script, boolean activate) {
            saveCalls++;
            lastSaveActivate = activate;
            savedJson.put(fileName, IrSerializer.serialize(script));
            if (activate) {
                activeFile = fileName;
            }
        }

        @Override
        public com.macroblocks.uicore.editor.CommandAssistResult inspectCommand(String rawCommand, int cursorPos) {
            return commandInspector == null
                    ? com.macroblocks.uicore.editor.CommandAssistResult.EMPTY
                    : commandInspector.apply(rawCommand, cursorPos);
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
            closed = true;
        }

        @Override
        public void playUiSound(UiSoundEvent sound) {
            playedSounds.add(sound);
        }

        @Override
        public boolean isBaritoneAvailable() {
            return baritoneAvailable;
        }

        List<com.macroblocks.uicore.editor.GameIdSuggestion> mockSuggestions =
                new ArrayList<com.macroblocks.uicore.editor.GameIdSuggestion>();
        com.macroblocks.uicore.editor.GameIdCategory lastSuggestCategory;
        String lastSuggestQuery;

        @Override
        public List<com.macroblocks.uicore.editor.GameIdSuggestion> suggestGameIds(
                com.macroblocks.uicore.editor.GameIdCategory category,
                String query,
                int limit
        ) {
            lastSuggestCategory = category;
            lastSuggestQuery = query;
            if (category == com.macroblocks.uicore.editor.GameIdCategory.NONE) {
                return java.util.Collections.emptyList();
            }
            List<com.macroblocks.uicore.editor.GameIdSuggestion> out =
                    new ArrayList<com.macroblocks.uicore.editor.GameIdSuggestion>();
            String q = query == null ? "" : query.trim().toLowerCase();
            for (com.macroblocks.uicore.editor.GameIdSuggestion s : mockSuggestions) {
                boolean catOk = category == com.macroblocks.uicore.editor.GameIdCategory.ALL
                        || (category == com.macroblocks.uicore.editor.GameIdCategory.ITEM && "物品".equals(s.categoryTag))
                        || (category == com.macroblocks.uicore.editor.GameIdCategory.BLOCK && "方块".equals(s.categoryTag))
                        || (category == com.macroblocks.uicore.editor.GameIdCategory.EFFECT && "效果".equals(s.categoryTag))
                        || (category == com.macroblocks.uicore.editor.GameIdCategory.ENTITY && "实体".equals(s.categoryTag));
                if (!catOk) {
                    continue;
                }
                if (q.isEmpty() || s.displayName.toLowerCase().contains(q) || s.id.toLowerCase().contains(q)) {
                    out.add(s);
                    if (out.size() >= limit) {
                        break;
                    }
                }
            }
            return out;
        }
    }

    @Test
    void rendersHatStatementCBlockAndExpressionsWithBalancedScissorAndMatrix() {
        MockEditorHost host = new MockEditorHost();
        host.savedJson.put("demo.json", "{\n"
                + "  \"schemaVersion\": 1,\n"
                + "  \"mcVersion\": \"1.21.10\",\n"
                + "  \"scriptName\": \"demo\",\n"
                + "  \"variables\": [],\n"
                + "  \"customBlocks\": [],\n"
                + "  \"threads\": [\n"
                + "    {\n"
                + "      \"id\": \"t1\",\n"
                + "      \"name\": \"Walk\",\n"
                + "      \"onStart\": { \"triggerType\": \"HOTKEY\", \"hotkey\": \"key.keyboard.g\", \"reentryPolicy\": \"TOGGLE\", \"priority\": 5 },\n"
                + "      \"body\": [\n"
                + "        {\n"
                + "          \"id\": \"b1\",\n"
                + "          \"op\": \"IF\",\n"
                + "          \"condition\": { \"op\": \"LT\", \"left\": { \"op\": \"INFO_PLAYER\", \"prop\": \"HUNGER\" }, \"right\": 14 },\n"
                + "          \"do\": [ { \"id\": \"b2\", \"op\": \"KEY_HOLD\", \"key\": \"FORWARD\", \"ticks\": 1 } ],\n"
                + "          \"else\": []\n"
                + "        }\n"
                + "      ]\n"
                + "    }\n"
                + "  ]\n"
                + "}");
        host.activeFile = "demo.json";

        BlockEditorController controller = new BlockEditorController(host);
        MockRenderContext rc = new MockRenderContext();
        controller.render(rc, 1000, 600, 400, 200);

        assertEquals(0, rc.scissorDepth);
        assertEquals(0, rc.matrixDepth);
        assertTrue(rc.fillRectCount > 10);
        assertTrue(rc.drawnTexts.contains("if"));
        assertTrue(rc.drawnTexts.contains("hold key"));
        assertTrue(rc.drawnTexts.contains("player"));
        assertTrue(rc.drawnTexts.contains("饥饿值"));
        assertTrue(rc.drawnTexts.contains("<"));
        assertTrue(rc.drawnTexts.contains("14"));
    }

    @Test
    void viewportSupportsWideZoomRangeAndFitBounds() {
        CanvasViewport vp = new CanvasViewport();
        double wxBefore = vp.screenToWorldX(450.0, 206);
        double wyBefore = vp.screenToWorldY(250.0, 0);

        vp.zoomAtScreenPoint(450.0, 250.0, 206, 0, 1.0);
        assertTrue(vp.getZoom() > 1.0f);

        double wxAfter = vp.screenToWorldX(450.0, 206);
        double wyAfter = vp.screenToWorldY(250.0, 0);
        assertEquals(wxBefore, wxAfter, 1e-6);
        assertEquals(wyBefore, wyAfter, 1e-6);

        // Verify expanded zoom range [0.15f, 3.00f]
        vp.setZoom(0.10f);
        assertEquals(0.15f, vp.getZoom(), 1e-6);
        vp.setZoom(5.0f);
        assertEquals(3.00f, vp.getZoom(), 1e-6);

        vp.fitBounds(0, 0, 1000, 600, 600, 400);
        assertTrue(vp.getZoom() < 1.0f && vp.getZoom() >= 0.15f);

        vp.panByScreenDelta(40.0, -25.0);
        assertNotEquals(0.0, vp.getPanX());
        vp.reset();
        assertEquals(1.0f, vp.getZoom());
        assertEquals(0.0, vp.getPanX());
        assertEquals(0.0, vp.getPanY());
    }

    @Test
    void iconRailSupportsSevenCategoriesTogglesDrawerAndHoverShowsChineseTooltip() {
        MockEditorHost host = new MockEditorHost();
        BlockEditorController controller = new BlockEditorController(host);
        MockRenderContext rc = new MockRenderContext();
        controller.render(rc, 1000, 600, 0, 0);

        assertTrue(controller.isDrawerOpen());
        assertEquals(7, ToolboxPalette.Category.values().length);
        assertEquals(BlockEditorController.RailTab.FLOW, controller.getActiveRailTab());
        assertEquals(BlockEditorController.RAIL_WIDTH + BlockEditorController.DRAWER_WIDTH, controller.getCanvasLeft());

        // Switch to ACTIONS rail tab -> first entry ("hold key") renders Chinese tooltip
        Rect actionsRail = controller.getRailTabRect(BlockEditorController.RailTab.ACTIONS);
        assertNotNull(actionsRail);
        controller.mouseClicked(actionsRail.centerX(), actionsRail.centerY(), 0);
        controller.mouseReleased(actionsRail.centerX(), actionsRail.centerY(), 0);
        controller.render(rc, 1000, 600, 0, 0);

        Rect firstEntry = controller.getPaletteEntryRect(findPaletteEntryIndex(controller, "hold key"));
        assertNotNull(firstEntry);
        rc.resetCounts();
        controller.render(rc, 1000, 600, firstEntry.centerX(), firstEntry.centerY());
        assertNotNull(controller.getHoveredPaletteEntry());
        assertEquals("持续按住按键", controller.getHoveredTooltipTitle());
        assertTrue(controller.getHoveredTooltipDescription().contains("阻塞当前线程"));
        assertTrue(rc.drawnTexts.contains("持续按住按键"));

        // Verify WYSIWYG height differs between C-block (while) and simple action block
        controller.mouseClicked(controller.getRailTabRect(BlockEditorController.RailTab.FLOW).centerX(),
                controller.getRailTabRect(BlockEditorController.RailTab.FLOW).centerY(), 0);
        controller.mouseReleased(0, 0, 0);
        controller.render(rc, 1000, 600, 0, 0);
        Rect whileProto = controller.getPaletteEntryRect(1);
        Rect breakProto = controller.getPaletteEntryRect(findPaletteEntryIndex(controller, "break"));
        assertTrue(whileProto.h > breakProto.h);

        // Click active FLOW rail icon -> collapses drawer
        Rect flowRail = controller.getRailTabRect(BlockEditorController.RailTab.FLOW);
        controller.mouseClicked(flowRail.centerX(), flowRail.centerY(), 0);
        controller.mouseReleased(flowRail.centerX(), flowRail.centerY(), 0);
        assertFalse(controller.isDrawerOpen());
        assertEquals(BlockEditorController.RAIL_WIDTH, controller.getCanvasLeft());

        // Click MENU rail icon -> re-opens drawer on MENU tab (without SAVE & RUN or SETTINGS duplicate)
        Rect menuRail = controller.getRailTabRect(BlockEditorController.RailTab.MENU);
        controller.mouseClicked(menuRail.centerX(), menuRail.centerY(), 0);
        controller.mouseReleased(menuRail.centerX(), menuRail.centerY(), 0);
        assertTrue(controller.isDrawerOpen());
        assertEquals(BlockEditorController.RailTab.MENU, controller.getActiveRailTab());
        rc.resetCounts();
        controller.render(rc, 1000, 600, 0, 0);
        assertTrue(rc.drawnTexts.contains("保存脚本"));
        assertFalse(rc.drawnTexts.contains("SAVE & RUN"));
        assertFalse(rc.drawnTexts.contains("SETTINGS"));
    }

    @Test
    void dragAndSnapInsertsCBlockChildStatementAndNestedShapeMatchedExpressions() {
        MockEditorHost host = new MockEditorHost();
        BlockEditorController controller = new BlockEditorController(host);
        MockRenderContext rc = new MockRenderContext();
        controller.render(rc, 1000, 600, 0, 0);

        // 1. FLOW category: index 0 is unified "On ..." hat (amber 0xFFD97706), index 1 is "while < >"
        assertEquals(ToolboxPalette.Category.FLOW, controller.getPalette().getSelectedCategory());
        ToolboxPalette.PaletteEntry onEntry = controller.getPalette().getEntriesForSelectedCategory().get(0);
        assertEquals("On ...", onEntry.getLabel());
        assertEquals(ToolboxPalette.EntryKind.THREAD_HAT, onEntry.getKind());
        assertEquals(0xFFD97706, onEntry.getColor());

        int canvasLeft = controller.getCanvasLeft();
        SnapTarget threadBodySnap = controller.getLastLayout().statementSnapTargets.get(0);
        double dropX = canvasLeft + threadBodySnap.getHighlightRect().centerX();
        double dropY = threadBodySnap.getHighlightRect().centerY();

        Rect whileItem = controller.getPaletteEntryRect(1);
        controller.mouseClicked(whileItem.centerX(), whileItem.centerY(), 0);
        controller.mouseDragged(dropX, dropY, 0, dropX - whileItem.centerX(), dropY - whileItem.centerY());
        controller.mouseReleased(dropX, dropY, 0);

        EditorThread mainThread = controller.getDocument().getThreads().get(0);
        assertEquals(1, mainThread.getBody().size());
        EditorBlock whileBlock = mainThread.getBody().get(0);
        assertEquals(BlockOp.WHILE, whileBlock.getOp());
        assertTrue(host.playedSounds.contains(UiSoundEvent.PICKUP_BLOCK));
        assertTrue(host.playedSounds.contains(UiSoundEvent.SNAP_BLOCK));

        // 2. Switch to ACTIONS rail tab and drag "hold key" into WHILE's `do` body
        controller.render(rc, 1000, 600, 0, 0);
        Rect actionsRail = controller.getRailTabRect(BlockEditorController.RailTab.ACTIONS);
        controller.mouseClicked(actionsRail.centerX(), actionsRail.centerY(), 0);
        controller.mouseReleased(actionsRail.centerX(), actionsRail.centerY(), 0);
        assertEquals(ToolboxPalette.Category.ACTIONS, controller.getPalette().getSelectedCategory());
        controller.render(rc, 1000, 600, 0, 0);

        SnapTarget doSnap = null;
        for (SnapTarget st : controller.getLastLayout().statementSnapTargets) {
            if (st.getOwnerCBlock() == whileBlock) {
                doSnap = st;
                break;
            }
        }
        assertNotNull(doSnap);
        double doDropX = canvasLeft + doSnap.getHighlightRect().centerX();
        double doDropY = doSnap.getHighlightRect().centerY();

        Rect actionItem = controller.getPaletteEntryRect(findPaletteEntryIndex(controller, "hold key"));
        controller.mouseClicked(actionItem.centerX(), actionItem.centerY(), 0);
        controller.mouseDragged(doDropX, doDropY, 0, doDropX - actionItem.centerX(), doDropY - actionItem.centerY());
        controller.mouseReleased(doDropX, doDropY, 0);

        assertEquals(1, whileBlock.getDoBlocks().size());
        assertEquals(BlockOp.KEY_HOLD, whileBlock.getDoBlocks().get(0).getOp());

        // 3. Shape mismatch: dragging numeric capsule "(1)" onto WHILE's DIAMOND condition is rejected with ERROR_BEEP
        controller.render(rc, 1000, 600, 0, 0);
        Rect opRail = controller.getRailTabRect(BlockEditorController.RailTab.OPERATORS);
        controller.mouseClicked(opRail.centerX(), opRail.centerY(), 0);
        controller.mouseReleased(opRail.centerX(), opRail.centerY(), 0);
        controller.render(rc, 1000, 600, 0, 0);

        ParamSlot whileCondSlot = findBlockConditionSlot(controller.getLastLayout(), whileBlock);
        assertNotNull(whileCondSlot);
        assertEquals(ParamSlot.SlotShape.DIAMOND, whileCondSlot.getSlotShape());

        Rect numEntryRect = controller.getPaletteEntryRect(0); // "(1)" capsule
        double exprDropX = canvasLeft + whileCondSlot.getBounds().centerX();
        double exprDropY = whileCondSlot.getBounds().centerY();
        controller.mouseClicked(numEntryRect.centerX(), numEntryRect.centerY(), 0);
        controller.mouseDragged(exprDropX, exprDropY, 0, exprDropX - numEntryRect.centerX(), exprDropY - numEntryRect.centerY());
        controller.mouseReleased(exprDropX, exprDropY, 0);
        assertNull(whileBlock.getCondition());
        assertTrue(host.playedSounds.contains(UiSoundEvent.ERROR_BEEP));

        // 4. Drag DIAMOND "<( ) < ( )>" onto WHILE's DIAMOND condition -> accepted!
        int ltIdx = findPaletteEntryIndex(controller, "<( ) < ( )>");
        assertTrue(ltIdx >= 0);
        controller.render(rc, 1000, 600, 0, 0);
        Rect ltRect = controller.getPaletteEntryRect(ltIdx);
        controller.mouseClicked(ltRect.centerX(), ltRect.centerY(), 0);
        controller.mouseDragged(exprDropX, exprDropY, 0, exprDropX - ltRect.centerX(), exprDropY - ltRect.centerY());
        controller.mouseReleased(exprDropX, exprDropY, 0);
        assertNotNull(whileBlock.getCondition());
        assertEquals(ExprOp.LT, whileBlock.getCondition().getOp());

        // 5. Drag "player" capsule from INFORMATION onto LT.left nested inner capsule slot
        controller.render(rc, 1000, 600, 0, 0);
        Rect infoRail = controller.getRailTabRect(BlockEditorController.RailTab.INFORMATION);
        controller.mouseClicked(infoRail.centerX(), infoRail.centerY(), 0);
        controller.mouseReleased(infoRail.centerX(), infoRail.centerY(), 0);
        controller.render(rc, 1000, 600, 0, 0);

        ParamSlot ltLeftSlot = null;
        for (ParamSlot slot : controller.getLastLayout().allParamSlots) {
            if (slot.getOwnerBlock() == whileBlock
                    && slot.getKind() == ParamSlot.ParamKind.EXPR_SLOT
                    && slot.getSlotShape() == ParamSlot.SlotShape.CAPSULE
                    && slot.getExprValue() == null) {
                ltLeftSlot = slot;
                break;
            }
        }
        assertNotNull(ltLeftSlot);
        int playerIdx = findPaletteEntryIndex(controller, "player");
        assertTrue(playerIdx >= 0);
        Rect playerRect = controller.getPaletteEntryRect(playerIdx);
        double leftDropX = canvasLeft + ltLeftSlot.getBounds().centerX();
        double leftDropY = ltLeftSlot.getBounds().centerY();
        controller.mouseClicked(playerRect.centerX(), playerRect.centerY(), 0);
        controller.mouseDragged(leftDropX, leftDropY, 0, leftDropX - playerRect.centerX(), leftDropY - playerRect.centerY());
        controller.mouseReleased(leftDropX, leftDropY, 0);
        assertNotNull(whileBlock.getCondition().getLeft());
        assertEquals(ExprOp.INFO_PLAYER, whileBlock.getCondition().getLeft().getOp());
    }

    @Test
    void inlineParameterEditingAndUndoRedoAndSaveRoundTrip() {
        MockEditorHost host = new MockEditorHost();
        BlockEditorController controller = new BlockEditorController(host);
        MockRenderContext rc = new MockRenderContext();
        controller.render(rc, 1000, 600, 0, 0);

        int canvasLeft = controller.getCanvasLeft();
        EditorThread thread = controller.getDocument().getThreads().get(0);
        assertEquals(TriggerType.HOTKEY, thread.getTriggerType());
        assertEquals("G", thread.getHotkey());
        assertEquals(0, thread.getPriority());

        BlockLayoutEngine.ThreadLayout tl = controller.getLastLayout().threads.get(0);
        ParamSlot hotkeySlot = null;
        ParamSlot triggerDropdownSlot = null;
        ParamSlot reentryDropdownSlot = null;
        for (ParamSlot slot : tl.paramSlots) {
            if (slot.getKind() == ParamSlot.ParamKind.KEY_CAPTURE) {
                hotkeySlot = slot;
            } else if (slot.getKind() == ParamSlot.ParamKind.DROPDOWN) {
                if (triggerDropdownSlot == null) {
                    triggerDropdownSlot = slot;
                } else {
                    reentryDropdownSlot = slot;
                }
            }
        }
        assertNotNull(hotkeySlot);
        assertNotNull(triggerDropdownSlot);
        assertNotNull(reentryDropdownSlot);

        // Verify reentry dropdown has 3 Chinese options and no PARALLEL
        assertEquals(3, reentryDropdownSlot.getDropdownOptions().size());
        assertEquals("开关切换", reentryDropdownSlot.getDropdownOptions().get(0).label);
        assertEquals("重新开始", reentryDropdownSlot.getDropdownOptions().get(1).label);
        assertEquals("忽略重复", reentryDropdownSlot.getDropdownOptions().get(2).label);
        for (com.macroblocks.core.ir.InfoCatalog.Option opt : reentryDropdownSlot.getDropdownOptions()) {
            assertNotEquals("PARALLEL", opt.key);
            assertFalse(opt.zhDescription.isEmpty());
        }

        // Click-to-record hotkey slot
        Rect hkRect = hotkeySlot.getBounds();
        controller.mouseClicked(canvasLeft + hkRect.centerX(), hkRect.centerY(), 0);
        controller.mouseReleased(canvasLeft + hkRect.centerX(), hkRect.centerY(), 0);
        assertTrue(controller.isKeyCaptureActive());
        controller.keyPressed('H', 0);
        controller.keyReleased('H', 0);
        assertFalse(controller.isKeyCaptureActive());
        assertEquals("H", thread.getHotkey());

        controller.keyPressed(UiKeyCodes.KEY_Z, UiKeyCodes.MOD_CONTROL);
        assertEquals("G", controller.getDocument().getThreads().get(0).getHotkey());
        controller.keyPressed(UiKeyCodes.KEY_Y, UiKeyCodes.MOD_CONTROL);
        assertEquals("H", controller.getDocument().getThreads().get(0).getHotkey());

        controller.render(rc, 1000, 600, 0, 0);

        // Open trigger dropdown -> verify Chinese options & side tooltip -> select ON_SCRIPT_LOAD
        Rect trigRect = triggerDropdownSlot.getBounds();
        controller.mouseClicked(canvasLeft + trigRect.centerX(), trigRect.centerY(), 0);
        assertTrue(controller.isDropdownOpen());
        rc.resetCounts();
        controller.render(rc, 1000, 600, 0, 0);
        assertTrue(rc.drawnTexts.contains("按下热键"));
        assertTrue(rc.drawnTexts.contains("脚本加载时"));
        assertTrue(rc.drawnTexts.contains("收到广播"));
        assertTrue(rc.drawnTexts.contains("条件成立时"));
        Rect menuRect = controller.getDropdownMenuRect();
        controller.mouseClicked(menuRect.centerX(), menuRect.y + 16 + 8, 0);
        assertFalse(controller.isDropdownOpen());
        assertEquals(TriggerType.ON_SCRIPT_LOAD, controller.getDocument().getThreads().get(0).getTriggerType());

        controller.keyPressed(UiKeyCodes.KEY_S, UiKeyCodes.MOD_CONTROL);
        assertEquals(1, host.savedJson.size());
        ScriptIr loaded = host.loadScript("my_macro.json");
        assertEquals(TriggerType.ON_SCRIPT_LOAD, loaded.getThreads().get(0).getOnStart().getTriggerType());
        assertTrue(host.playedSounds.contains(UiSoundEvent.BUTTON_CLICK));
    }

    @Test
    void standaloneFloatingStacksPlaceWithoutHatCommentedAndRoundTrip() {
        MockEditorHost host = new MockEditorHost();
        BlockEditorController controller = new BlockEditorController(host);
        MockRenderContext rc = new MockRenderContext();
        controller.render(rc, 1000, 600, 0, 0);

        Rect actionsRail = controller.getRailTabRect(BlockEditorController.RailTab.ACTIONS);
        controller.mouseClicked(actionsRail.centerX(), actionsRail.centerY(), 0);
        controller.mouseReleased(actionsRail.centerX(), actionsRail.centerY(), 0);
        controller.render(rc, 1000, 600, 0, 0);

        // Drop "hold key" onto empty canvas far away from thread hat -> creates floating stack
        Rect actionItem = controller.getPaletteEntryRect(findPaletteEntryIndex(controller, "hold key"));
        double emptyX = 620.0;
        double emptyY = 320.0;
        controller.mouseClicked(actionItem.centerX(), actionItem.centerY(), 0);
        controller.mouseDragged(emptyX, emptyY, 0, emptyX - actionItem.centerX(), emptyY - actionItem.centerY());
        controller.mouseReleased(emptyX, emptyY, 0);

        assertEquals(1, controller.getDocument().getFloatingStacks().size());
        assertEquals(BlockOp.KEY_HOLD, controller.getDocument().getFloatingStacks().get(0).getBlocks().get(0).getOp());

        rc.resetCounts();
        controller.render(rc, 1000, 600, 0, 0);
        assertFalse(rc.drawnTexts.contains("//"));

        // Save and verify disabledStacks round-trip
        controller.keyPressed(UiKeyCodes.KEY_S, UiKeyCodes.MOD_CONTROL);
        ScriptIr saved = host.loadScript("my_macro.json");
        assertEquals(1, saved.getDisabledStacks().size());
        assertEquals(BlockOp.KEY_HOLD, saved.getDisabledStacks().get(0).getBlocks().get(0).getOp());
    }

    @Test
    void bottomPlusButtonCreatesVariableAndListAndCancelsOnEmptyOrEscape() {
        MockEditorHost host = new MockEditorHost();
        BlockEditorController controller = new BlockEditorController(host);
        MockRenderContext rc = new MockRenderContext();
        controller.render(rc, 1000, 600, 0, 0);

        // 1. VARIABLES tab: click '+' and type "speed"
        Rect varRail = controller.getRailTabRect(BlockEditorController.RailTab.VARIABLES);
        controller.mouseClicked(varRail.centerX(), varRail.centerY(), 0);
        controller.mouseReleased(varRail.centerX(), varRail.centerY(), 0);
        controller.render(rc, 1000, 600, 0, 0);

        Rect plusBtn = controller.getAddVariableButtonRect();
        assertTrue(plusBtn.w > 0);
        controller.mouseClicked(plusBtn.centerX(), plusBtn.centerY(), 0);
        controller.mouseReleased(plusBtn.centerX(), plusBtn.centerY(), 0);
        assertTrue(controller.isCreatingVariable());
        assertTrue(controller.getInlineEditor().isActive());

        // Press Escape immediately without typing -> temporary chip disappears and 0 vars created
        controller.keyPressed(UiKeyCodes.KEY_ESCAPE, 0);
        assertFalse(controller.isCreatingVariable());
        assertEquals(0, controller.getDocument().getVariables().size());

        // Click '+' again and commit "speed"
        controller.mouseClicked(plusBtn.centerX(), plusBtn.centerY(), 0);
        controller.mouseReleased(plusBtn.centerX(), plusBtn.centerY(), 0);
        for (char c : "speed".toCharArray()) {
            controller.charTyped(c);
        }
        controller.keyPressed(UiKeyCodes.KEY_ENTER, 0);
        assertFalse(controller.isCreatingVariable());
        assertEquals(1, controller.getDocument().getVariables().size());
        assertEquals("speed", controller.getDocument().getVariables().get(0).getName());
        assertEquals(ValueType.NUMBER, controller.getDocument().getVariables().get(0).getType());
        assertTrue(host.playedSounds.contains(UiSoundEvent.CREATE_ITEM));
        assertTrue(findPaletteEntryIndex(controller, "speed") >= 0);

        // 2. LISTS tab: click '+' and commit "waypoints"
        Rect listRail = controller.getRailTabRect(BlockEditorController.RailTab.LISTS);
        controller.mouseClicked(listRail.centerX(), listRail.centerY(), 0);
        controller.mouseReleased(listRail.centerX(), listRail.centerY(), 0);
        controller.render(rc, 1000, 600, 0, 0);

        Rect listPlusBtn = controller.getAddVariableButtonRect();
        controller.mouseClicked(listPlusBtn.centerX(), listPlusBtn.centerY(), 0);
        controller.mouseReleased(listPlusBtn.centerX(), listPlusBtn.centerY(), 0);
        for (char c : "waypoints".toCharArray()) {
            controller.charTyped(c);
        }
        controller.keyPressed(UiKeyCodes.KEY_ENTER, 0);
        assertEquals(2, controller.getDocument().getVariables().size());
        assertEquals(ValueType.LIST, controller.getDocument().getVariables().get(1).getType());
        assertTrue(findPaletteEntryIndex(controller, "waypoints") >= 0);

        // Verify "speed" variable pill is accepted into BOTH DIAMOND and CAPSULE slots
        assertTrue(new ParamSlot(
                new Rect(0, 0, 20, 15),
                ParamSlot.ParamKind.EXPR_SLOT,
                ParamSlot.SlotShape.DIAMOND,
                null, null, null, null, null, null, null
        ).acceptsExpr(EditorExpr.getVar("speed")));
    }

    @Test
    void straightDiamondEdgesAndOperatorDefaultsAndFullDragPreview() {
        // 1. Verify trapezoid diamond edge scanline insets step by at most 1px and have flat vertical sides
        for (int h : new int[]{15, 19, 23, 16, 20}) {
            int[] insets = BlockShapeRenderer.computeDiamondInsets(64, h);
            assertEquals(h, insets.length);
            int flatMiddleRows = 0;
            for (int ry = 0; ry < h; ry++) {
                if (insets[ry] == 0) {
                    flatMiddleRows++;
                }
                if (ry > 0) {
                    assertTrue(Math.abs(insets[ry] - insets[ry - 1]) <= 1,
                            "Expected smooth <=1px step at row " + ry + " for height " + h);
                }
            }
            assertTrue(flatMiddleRows >= 4, "Expected flat vertical trapezoid side for height " + h);
        }

        // 2. Verify Operators drawer starts with "( ) + ( )" (standalone constant literals removed),
        // numeric ops default to 0, logic/comparison ops have null operands
        MockEditorHost host = new MockEditorHost();
        BlockEditorController controller = new BlockEditorController(host);
        MockRenderContext rc = new MockRenderContext();
        controller.render(rc, 1000, 600, 0, 0);

        Rect opRail = controller.getRailTabRect(BlockEditorController.RailTab.OPERATORS);
        controller.mouseClicked(opRail.centerX(), opRail.centerY(), 0);
        controller.mouseReleased(opRail.centerX(), opRail.centerY(), 0);
        rc.resetCounts();
        controller.render(rc, 1000, 600, 0, 0);

        List<ToolboxPalette.PaletteEntry> ops = controller.getPalette().getEntriesForSelectedCategory();
        assertEquals("( ) + ( )", ops.get(0).getLabel());
        assertEquals(-1, findPaletteEntryIndex(controller, "(0)"));
        assertEquals(-1, findPaletteEntryIndex(controller, "(\"text\")"));
        assertEquals(-1, findPaletteEntryIndex(controller, "<true>"));
        for (ToolboxPalette.PaletteEntry entry : ops) {
            EditorExpr e = entry.getExprPrototype();
            if (e.getOp() == ExprOp.ADD || e.getOp() == ExprOp.SUB || e.getOp() == ExprOp.MUL
                    || e.getOp() == ExprOp.DIV || e.getOp() == ExprOp.MOD) {
                assertEquals(0.0, e.getLeft().getNumberValue(), 1e-9);
                assertEquals(0.0, e.getRight().getNumberValue(), 1e-9);
            } else if (e.getOp() == ExprOp.CONST_VEC3) {
                assertEquals(0.0, e.getXExpr().getNumberValue(), 1e-9);
                assertEquals(0.0, e.getYExpr().getNumberValue(), 1e-9);
                assertEquals(0.0, e.getZExpr().getNumberValue(), 1e-9);
            } else if (e.getOp() == ExprOp.EQ || e.getOp() == ExprOp.NEQ || e.getOp() == ExprOp.LT
                    || e.getOp() == ExprOp.GT || e.getOp() == ExprOp.AND || e.getOp() == ExprOp.OR) {
                assertNull(e.getLeft());
                assertNull(e.getRight());
            } else if (e.getOp() == ExprOp.NOT) {
                assertNull(e.getLeft());
            }
        }

        // 3. Full-element live drag rendering: dragging "while < >" from FLOW renders full block without yield toggle
        Rect flowRail = controller.getRailTabRect(BlockEditorController.RailTab.FLOW);
        controller.mouseClicked(flowRail.centerX(), flowRail.centerY(), 0);
        controller.mouseReleased(flowRail.centerX(), flowRail.centerY(), 0);
        controller.render(rc, 1000, 600, 0, 0);

        // Verify FLOW palette exposes no legacy standalone yield entry
        for (ToolboxPalette.PaletteEntry pe : controller.getPalette().getEntriesForSelectedCategory()) {
            if (pe.getKind() == ToolboxPalette.EntryKind.BLOCK) {
                assertNotEquals("yield", pe.getLabel());
            }
        }

        Rect whileProtoRect = controller.getPaletteEntryRect(1);
        controller.mouseClicked(whileProtoRect.centerX(), whileProtoRect.centerY(), 0);
        controller.mouseDragged(550, 260, 0, 550 - whileProtoRect.centerX(), 260 - whileProtoRect.centerY());
        rc.resetCounts();
        controller.render(rc, 1000, 600, 550, 260);
        // Drawer auto-collapsed upon dragging into canvas, so "while" comes exclusively from full C-block drag ghost
        assertFalse(controller.isDrawerOpen());
        assertTrue(rc.drawnTexts.contains("while"));
        assertFalse(rc.drawnTexts.contains("yield:ON"));
        assertFalse(rc.drawnTexts.contains("yield:OFF"));
        controller.mouseReleased(550, 260, 0);
    }

    @Test
    void standaloneCapsuleAndDiamondExpressionsPlaceEditNestSnapAndDelete() {
        MockEditorHost host = new MockEditorHost();
        BlockEditorController controller = new BlockEditorController(host);
        MockRenderContext rc = new MockRenderContext();
        controller.render(rc, 1000, 600, 0, 0);

        // 1. Place a standalone WHILE C-block onto empty canvas first
        Rect whileProto = controller.getPaletteEntryRect(1);
        controller.mouseClicked(whileProto.centerX(), whileProto.centerY(), 0);
        controller.mouseDragged(520, 120, 0, 520 - whileProto.centerX(), 120 - whileProto.centerY());
        controller.mouseReleased(520, 120, 0);
        assertEquals(1, controller.getDocument().getFloatingStacks().size());
        EditorBlock floatingWhile = controller.getDocument().getFloatingStacks().get(0).getBlocks().get(0);

        // 2. Switch to OPERATORS and drop "(0) + (0)" capsule onto empty canvas
        controller.render(rc, 1000, 600, 0, 0);
        Rect opRail = controller.getRailTabRect(BlockEditorController.RailTab.OPERATORS);
        controller.mouseClicked(opRail.centerX(), opRail.centerY(), 0);
        controller.mouseReleased(opRail.centerX(), opRail.centerY(), 0);
        controller.render(rc, 1000, 600, 0, 0);

        int addIdx = findPaletteEntryIndex(controller, "( ) + ( )");
        Rect addRect = controller.getPaletteEntryRect(addIdx);
        controller.mouseClicked(addRect.centerX(), addRect.centerY(), 0);
        controller.mouseDragged(560, 280, 0, 560 - addRect.centerX(), 280 - addRect.centerY());
        controller.mouseReleased(560, 280, 0);
        assertEquals(1, controller.getDocument().getFloatingExprs().size());
        assertEquals(ExprOp.ADD, controller.getDocument().getFloatingExprs().get(0).getExpr().getOp());

        // 3. Drop "<( ) < ( )>" diamond onto empty canvas
        int ltIdx = findPaletteEntryIndex(controller, "<( ) < ( )>");
        Rect ltRect = controller.getPaletteEntryRect(ltIdx);
        controller.mouseClicked(ltRect.centerX(), ltRect.centerY(), 0);
        controller.mouseDragged(560, 350, 0, 560 - ltRect.centerX(), 350 - ltRect.centerY());
        controller.mouseReleased(560, 350, 0);
        assertEquals(2, controller.getDocument().getFloatingExprs().size());
        assertEquals(ExprOp.LT, controller.getDocument().getFloatingExprs().get(1).getExpr().getOp());

        // 4. Drag "player" capsule from INFORMATION into the standalone LT diamond's empty left slot!
        controller.render(rc, 1000, 600, 0, 0);
        Rect infoRail = controller.getRailTabRect(BlockEditorController.RailTab.INFORMATION);
        controller.mouseClicked(infoRail.centerX(), infoRail.centerY(), 0);
        controller.mouseReleased(infoRail.centerX(), infoRail.centerY(), 0);
        controller.render(rc, 1000, 600, 0, 0);

        BlockLayoutEngine.FloatingExprLayout ltLayout = controller.getLastLayout().floatingExprs.get(1);
        Rect ltLeftHole = ltLayout.exprLayout.childExprs.get(0).bounds;
        int playerIdx = findPaletteEntryIndex(controller, "player");
        Rect playerRect = controller.getPaletteEntryRect(playerIdx);
        int canvasLeft = controller.getCanvasLeft();
        double holeScreenX = canvasLeft + ltLeftHole.centerX();
        double holeScreenY = ltLeftHole.centerY();
        controller.mouseClicked(playerRect.centerX(), playerRect.centerY(), 0);
        controller.mouseDragged(holeScreenX, holeScreenY, 0, holeScreenX - playerRect.centerX(), holeScreenY - playerRect.centerY());
        controller.mouseReleased(holeScreenX, holeScreenY, 0);

        EditorExpr ltExpr = controller.getDocument().getFloatingExprs().get(1).getExpr();
        assertNotNull(ltExpr.getLeft());
        assertEquals(ExprOp.INFO_PLAYER, ltExpr.getLeft().getOp());

        // 5. Drag the standalone LT diamond from canvas into the floating WHILE's diamond condition slot
        controller.render(rc, 1000, 600, 0, 0);
        BlockLayoutEngine.FloatingExprLayout updatedLtLayout = controller.getLastLayout().floatingExprs.get(1);
        // Grab the outer '<' operator label area (which is outside child EXPR_SLOTs)
        double ltGrabX = canvasLeft + updatedLtLayout.exprLayout.bounds.x + 6;
        double ltGrabY = updatedLtLayout.exprLayout.bounds.centerY();
        ParamSlot whileCond = findBlockConditionSlot(controller.getLastLayout(), floatingWhile);
        assertNotNull(whileCond);
        double whileDropX = canvasLeft + whileCond.getBounds().centerX();
        double whileDropY = whileCond.getBounds().centerY();

        controller.mouseClicked(ltGrabX, ltGrabY, 0);
        controller.mouseDragged(whileDropX, whileDropY, 0, whileDropX - ltGrabX, whileDropY - ltGrabY);
        controller.mouseReleased(whileDropX, whileDropY, 0);

        assertEquals(1, controller.getDocument().getFloatingExprs().size());
        assertNotNull(floatingWhile.getCondition());
        assertEquals(ExprOp.LT, floatingWhile.getCondition().getOp());

        // 6. Save and verify remaining standalone ADD expression round-trips in disabledExprs
        controller.keyPressed(UiKeyCodes.KEY_S, UiKeyCodes.MOD_CONTROL);
        ScriptIr saved = host.loadScript("my_macro.json");
        assertEquals(1, saved.getDisabledExprs().size());
        assertEquals(ExprOp.ADD, saved.getDisabledExprs().get(0).getExpr().getOp());

        // 7. Drag remaining standalone ADD expression to left drawer -> deletes it
        controller.render(rc, 1000, 600, 0, 0);
        BlockLayoutEngine.FloatingExprLayout addLayout = controller.getLastLayout().floatingExprs.get(0);
        double addGrabX = canvasLeft + addLayout.exprLayout.bounds.centerX();
        double addGrabY = addLayout.exprLayout.bounds.centerY();
        // Wait: center of ADD hits operator "+", let's grab right at the '+' label
        int plusLabelX = addLayout.exprLayout.labels.get(0).x + 2;
        addGrabX = canvasLeft + plusLabelX;
        controller.mouseClicked(addGrabX, addGrabY, 0);
        controller.mouseDragged(60, 200, 0, 60 - addGrabX, 200 - addGrabY);
        controller.mouseReleased(60, 200, 0);
        assertEquals(0, controller.getDocument().getFloatingExprs().size());
        assertTrue(host.playedSounds.contains(UiSoundEvent.DELETE_BLOCK));
    }

    @Test
    void tailStackDraggingMovesSuffixAndAltPeelsSingleBlock() {
        MockEditorHost host = new MockEditorHost();
        BlockEditorController controller = new BlockEditorController(host);
        MockRenderContext rc = new MockRenderContext();
        controller.render(rc, 1000, 600, 0, 0);

        EditorThread main = controller.getDocument().getThreads().get(0);
        EditorBlock b1 = new EditorBlock("s1", BlockOp.STOP_THREAD);
        EditorBlock b2 = new EditorBlock("s2", BlockOp.WAIT_TICKS);
        b2.setTicksExpr(EditorExpr.number(10));
        EditorBlock b3 = new EditorBlock("s3", BlockOp.KEY_ACTION);
        main.getBody().add(b1);
        main.getBody().add(b2);
        main.getBody().add(b3);
        controller.render(rc, 1000, 600, 0, 0);

        // 1. Default drag starting on middle block b2 -> pulls b2 + b3 together to empty canvas FloatingStack
        int canvasLeft = controller.getCanvasLeft();
        BlockLayoutEngine.BlockLayout b2Layout = controller.getLastLayout().threads.get(0).blocks.get(1);
        double grabX = canvasLeft + b2Layout.headerBounds.x + 8;
        double grabY = b2Layout.headerBounds.centerY();
        controller.mouseClicked(grabX, grabY, 0);
        controller.mouseDragged(620, 320, 0, 620 - grabX, 320 - grabY);
        controller.mouseReleased(620, 320, 0);

        assertEquals(1, main.getBody().size());
        assertSame(b1, main.getBody().get(0));
        assertEquals(1, controller.getDocument().getFloatingStacks().size());
        assertEquals(2, controller.getDocument().getFloatingStacks().get(0).getBlocks().size());
        assertSame(b2, controller.getDocument().getFloatingStacks().get(0).getBlocks().get(0));
        assertSame(b3, controller.getDocument().getFloatingStacks().get(0).getBlocks().get(1));

        // 2. With Alt held, drag b2 (top of 2-block FloatingStack) back to empty canvas -> peels ONLY b2, leaving b3!
        controller.render(rc, 1000, 600, 0, 0);
        BlockLayoutEngine.BlockLayout floatB2 = controller.getLastLayout().floatingStacks.get(0).blocks.get(0);
        double fGrabX = canvasLeft + floatB2.headerBounds.x + 8;
        double fGrabY = floatB2.headerBounds.centerY();
        controller.setAltHeld(true);
        controller.mouseClicked(fGrabX, fGrabY, 0);
        controller.mouseDragged(640, 420, 0, 640 - fGrabX, 420 - fGrabY);
        controller.mouseReleased(640, 420, 0);
        controller.setAltHeld(false);

        assertEquals(2, controller.getDocument().getFloatingStacks().size());
        assertEquals(1, controller.getDocument().getFloatingStacks().get(0).getBlocks().size());
        assertSame(b3, controller.getDocument().getFloatingStacks().get(0).getBlocks().get(0));
        assertEquals(1, controller.getDocument().getFloatingStacks().get(1).getBlocks().size());
        assertSame(b2, controller.getDocument().getFloatingStacks().get(1).getBlocks().get(0));
    }

    @Test
    void slotExprExtractAndNonDestructiveReplacePopOut() {
        MockEditorHost host = new MockEditorHost();
        BlockEditorController controller = new BlockEditorController(host);
        MockRenderContext rc = new MockRenderContext();

        EditorThread main = controller.getDocument().getThreads().get(0);
        EditorBlock waitUntil = new EditorBlock("wu1", BlockOp.WAIT_UNTIL);
        EditorExpr condLt = new EditorExpr(ExprOp.LT);
        EditorExpr hunger = new EditorExpr(ExprOp.INFO_PLAYER);
        hunger.setInfoProp("HUNGER");
        condLt.setLeft(hunger);
        condLt.setRight(EditorExpr.number(14));
        waitUntil.setCondition(condLt);
        main.getBody().add(waitUntil);
        controller.render(rc, 1000, 600, 0, 0);

        // 1. Replace filled non-literal condition with "<not < >>" from OPERATORS -> old LT pops out as FloatingExpr!
        Rect opRail = controller.getRailTabRect(BlockEditorController.RailTab.OPERATORS);
        controller.mouseClicked(opRail.centerX(), opRail.centerY(), 0);
        controller.mouseReleased(opRail.centerX(), opRail.centerY(), 0);
        controller.render(rc, 1000, 600, 0, 0);

        int notIdx = findPaletteEntryIndex(controller, "<not < >>");
        assertTrue(notIdx >= 0);
        Rect notRect = controller.getPaletteEntryRect(notIdx);
        ParamSlot wuSlot = findBlockConditionSlot(controller.getLastLayout(), waitUntil);
        assertNotNull(wuSlot);
        int canvasLeft = controller.getCanvasLeft();
        double dropX = canvasLeft + wuSlot.getBounds().x + 4;
        double dropY = wuSlot.getBounds().centerY();

        controller.mouseClicked(notRect.centerX(), notRect.centerY(), 0);
        controller.mouseDragged(dropX, dropY, 0, dropX - notRect.centerX(), dropY - notRect.centerY());
        controller.mouseReleased(dropX, dropY, 0);

        assertEquals(ExprOp.NOT, waitUntil.getCondition().getOp());
        assertEquals(1, controller.getDocument().getFloatingExprs().size());
        assertSame(condLt, controller.getDocument().getFloatingExprs().get(0).getExpr());

        // 2. Drag filled NOT directly OUT of waitUntil slot onto empty canvas -> slot becomes null, FloatingExpr added!
        controller.render(rc, 1000, 600, 0, 0);
        ParamSlot updatedWuSlot = findBlockConditionSlot(controller.getLastLayout(), waitUntil);
        double slotGrabX = canvasLeft + updatedWuSlot.getBounds().x + 12;
        double slotGrabY = updatedWuSlot.getBounds().centerY();
        controller.mouseClicked(slotGrabX, slotGrabY, 0);
        controller.mouseDragged(600, 320, 0, 600 - slotGrabX, 320 - slotGrabY);
        controller.mouseReleased(600, 320, 0);

        assertNull(waitUntil.getCondition());
        assertEquals(2, controller.getDocument().getFloatingExprs().size());
        assertEquals(ExprOp.NOT, controller.getDocument().getFloatingExprs().get(1).getExpr().getOp());
    }

    @Test
    void paletteDragAutoCollapsesDrawerAndLeftRailDeletes() {
        MockEditorHost host = new MockEditorHost();
        BlockEditorController controller = new BlockEditorController(host);
        MockRenderContext rc = new MockRenderContext();
        controller.render(rc, 1000, 600, 0, 0);

        assertTrue(controller.isDrawerOpen());
        int flowBreakIdx = findPaletteEntryIndex(controller, "break");
        assertTrue(flowBreakIdx >= 0);
        Rect breakProto = controller.getPaletteEntryRect(flowBreakIdx);

        // Dragging into canvas auto-collapses drawer while keeping screen viewport aligned
        controller.mouseClicked(breakProto.centerX(), breakProto.centerY(), 0);
        controller.mouseDragged(560, 260, 0, 560 - breakProto.centerX(), 260 - breakProto.centerY());
        assertFalse(controller.isDrawerOpen());
        assertTrue(controller.isDrawerAutoCollapsedByDrag());

        // Top-right Drag to Delete box is completely removed; single left delete zone remains
        rc.resetCounts();
        controller.render(rc, 1000, 600, 560, 260);
        assertFalse(rc.drawnTexts.contains("Drag to Delete"));

        // Release on empty canvas -> places standalone FloatingStack AND restores drawer
        controller.mouseReleased(560, 260, 0);
        assertTrue(controller.isDrawerOpen());
        assertFalse(controller.isDrawerAutoCollapsedByDrag());
        assertEquals(1, controller.getDocument().getFloatingStacks().size());

        // Drag the placed block onto the left rail while drawer is collapsed -> deletes it!
        controller.setDrawerOpen(false);
        controller.render(rc, 1000, 600, 0, 0);
        int canvasLeft = controller.getCanvasLeft();
        assertEquals(BlockEditorController.RAIL_WIDTH, canvasLeft);
        BlockLayoutEngine.BlockLayout placed = controller.getLastLayout().floatingStacks.get(0).blocks.get(0);
        double grabX = controller.getViewport().worldToScreenX(placed.headerBounds.x, canvasLeft) + 8;
        double grabY = controller.getViewport().worldToScreenY(placed.headerBounds.centerY(), 0);
        controller.mouseClicked(grabX, grabY, 0);
        controller.mouseDragged(12, 200, 0, 12 - grabX, 200 - grabY);
        controller.mouseReleased(12, 200, 0);

        assertEquals(0, controller.getDocument().getFloatingStacks().size());
        assertTrue(host.playedSounds.contains(UiSoundEvent.DELETE_BLOCK));
    }

    @Test
    void floatingDuplicateButtonsAndCtrlDAndDeleteShortcutsWork() {
        MockEditorHost host = new MockEditorHost();
        BlockEditorController controller = new BlockEditorController(host);
        MockRenderContext rc = new MockRenderContext();

        EditorThread main = controller.getDocument().getThreads().get(0);
        EditorBlock b1 = new EditorBlock("d1", BlockOp.CONTINUE);
        EditorBlock b2 = new EditorBlock("d2", BlockOp.KEY_ACTION);
        main.getBody().add(b1);
        main.getBody().add(b2);
        // Move thread right slightly so duplicate buttons render on the left of blocks without edge-clamping
        main.setX(120.0);
        controller.render(rc, 1000, 600, 0, 0);

        // Select top block b1
        int canvasLeft = controller.getCanvasLeft();
        BlockLayoutEngine.BlockLayout b1Layout = controller.getLastLayout().threads.get(0).blocks.get(0);
        controller.mouseClicked(canvasLeft + b1Layout.headerBounds.x + 8, b1Layout.headerBounds.centerY(), 0);
        controller.mouseReleased(canvasLeft + b1Layout.headerBounds.x + 8, b1Layout.headerBounds.centerY(), 0);
        controller.render(rc, 1000, 600, 0, 0);

        Rect singleBtn = controller.getDupSingleButtonRect();
        Rect stackBtn = controller.getDupStackButtonRect();
        assertTrue(singleBtn.w > 0 && stackBtn.w > 0);

        // 1. Click Single Duplicate -> 2 -> 3 blocks (copies only b1 below b1)
        controller.mouseClicked(singleBtn.centerX(), singleBtn.centerY(), 0);
        controller.mouseReleased(singleBtn.centerX(), singleBtn.centerY(), 0);
        assertEquals(3, main.getBody().size());
        assertEquals(BlockOp.CONTINUE, main.getBody().get(1).getOp());
        assertNotSame(b1, main.getBody().get(1));

        // 2. Click Stack Duplicate from index 1 (remaining 2 blocks: YIELD, KEY_PRESS) -> 3 + 2 = 5 blocks!
        controller.render(rc, 1000, 600, 0, 0);
        stackBtn = controller.getDupStackButtonRect();
        controller.mouseClicked(stackBtn.centerX(), stackBtn.centerY(), 0);
        controller.mouseReleased(stackBtn.centerX(), stackBtn.centerY(), 0);
        assertEquals(5, main.getBody().size());

        // 3. Ctrl+D duplicates current selection -> 6 blocks; Delete removes selected block -> 5 blocks
        controller.keyPressed(UiKeyCodes.KEY_D, UiKeyCodes.MOD_CONTROL);
        assertEquals(6, main.getBody().size());
        controller.keyPressed(UiKeyCodes.KEY_DELETE, 0);
        assertEquals(5, main.getBody().size());
    }

    @Test
    void drawSlotOutlineDoesNotFillInteriorAndSelectionUsesOutlineOnly() {
        final List<int[]> rects = new ArrayList<int[]>();
        IRenderContext spy = new IRenderContext() {
            @Override public void fillRect(int x, int y, int width, int height, int argb) {
                rects.add(new int[]{x, y, width, height, argb});
            }
            @Override public void drawBorder(int x, int y, int width, int height, int argb, int thickness) {}
            @Override public void drawLine(int x1, int y1, int x2, int y2, int argb) {}
            @Override public void drawText(String text, int x, int y, int argb, boolean shadow) {}
            @Override public int measureTextWidth(String text) { return text == null ? 0 : text.length() * 6; }
            @Override public int getFontHeight() { return 9; }
            @Override public void pushMatrix() {}
            @Override public void popMatrix() {}
            @Override public void translate(float x, float y) {}
            @Override public void scale(float sx, float sy) {}
            @Override public void enableScissor(int x, int y, int width, int height) {}
            @Override public void disableScissor() {}
        };

        BlockShapeRenderer.drawSlotOutline(spy, ParamSlot.SlotShape.CAPSULE, 100, 100, 60, 20, 0xFF00D4FF, 2);
        BlockShapeRenderer.drawSlotOutline(spy, ParamSlot.SlotShape.DIAMOND, 200, 100, 60, 20, 0xFF4ADE80, 2);

        assertFalse(rects.isEmpty());
        for (int[] rect : rects) {
            int rx = rect[0];
            int ry = rect[1];
            int rw = rect[2];
            // Middle scanline (y == 110) must never cover horizontal center of either outline
            if (ry >= 106 && ry <= 114) {
                assertFalse(rx <= 130 && rx + rw >= 130, "Capsule outline must not draw through interior");
                assertFalse(rx <= 230 && rx + rw >= 230, "Diamond outline must not draw through interior");
            }
        }
    }

    @Test
    void compactDiamondSocketNestableComparisonsNewOpsAndCleanZhTitles() {
        MockEditorHost host = new MockEditorHost();
        BlockEditorController controller = new BlockEditorController(host);
        MockRenderContext rc = new MockRenderContext();

        // 1. Compact empty diamond socket: w == max(22, h + 4) per BLOCK_DESIGN_SPEC and no "?" label rendered
        EditorThread main = controller.getDocument().getThreads().get(0);
        EditorBlock ifBlock = new EditorBlock("if_empty", BlockOp.IF);
        main.getBody().add(ifBlock);
        controller.render(rc, 1000, 600, 0, 0);
        ParamSlot condSlot = findBlockConditionSlot(controller.getLastLayout(), ifBlock);
        assertNotNull(condSlot);
        assertEquals(ParamSlot.SlotShape.DIAMOND, condSlot.getSlotShape());
        assertEquals(Math.max(22, condSlot.getBounds().h + 4), condSlot.getBounds().w);
        assertFalse(rc.drawnTexts.contains("?"));

        // 2. Nestable comparisons: LT diamond inside EQ left slot
        EditorExpr eq = new EditorExpr(ExprOp.EQ);
        eq.setRight(EditorExpr.number(0));
        EditorExpr lt = new EditorExpr(ExprOp.LT);
        lt.setLeft(EditorExpr.number(1));
        lt.setRight(EditorExpr.number(2));
        FloatingExpr fe = new FloatingExpr(240, 220, eq);
        controller.getDocument().getFloatingExprs().add(fe);
        controller.render(rc, 1000, 600, 0, 0);
        ParamSlot eqLeftSlot = controller.getLastLayout().floatingExprs.get(0).exprLayout.ownSlots.get(0);
        assertTrue(eqLeftSlot.acceptsExpr(lt));
        eqLeftSlot.setExprValue(lt);
        controller.render(rc, 1000, 600, 0, 0);
        assertTrue(rc.drawnTexts.contains("<"));
        assertTrue(rc.drawnTexts.contains("="));

        // 3. New operators in OPERATORS + clean zhTitle (no shape annotations)
        controller.getPalette().setSelectedCategory(ToolboxPalette.Category.OPERATORS);
        assertTrue(findPaletteEntryIndex(controller, "( ) ^ ( )") >= 0);
        assertTrue(findPaletteEntryIndex(controller, "<( ) <= ( )>") >= 0);
        assertTrue(findPaletteEntryIndex(controller, "<( ) >= ( )>") >= 0);
        assertTrue(findPaletteEntryIndex(controller, "<< > xor < >>") >= 0);

        for (ToolboxPalette.Category cat : ToolboxPalette.Category.values()) {
            controller.getPalette().setSelectedCategory(cat);
            for (ToolboxPalette.PaletteEntry e : controller.getPalette().getEntriesForSelectedCategory()) {
                String zh = e.getZhTitle();
                assertNotNull(zh);
                assertFalse(zh.isEmpty());
                assertFalse(zh.contains("（菱角）"), "Unexpected shape suffix in: " + zh);
                assertFalse(zh.contains("（圆角"), "Unexpected shape suffix in: " + zh);
                assertFalse(zh.contains("（终止底）"), "Unexpected shape suffix in: " + zh);
            }
        }
    }

    @Test
    void varSlotDragAndGlobalVariableRenameAndDeleteWork() {
        MockEditorHost host = new MockEditorHost();
        BlockEditorController controller = new BlockEditorController(host);
        MockRenderContext rc = new MockRenderContext();

        controller.selectRailTab(BlockEditorController.RailTab.VARIABLES);
        controller.setDrawerOpen(true);
        controller.render(rc, 1000, 600, 0, 0);
        Rect addBtn = controller.getAddVariableButtonRect();
        controller.mouseClicked(addBtn.centerX(), addBtn.centerY(), 0);
        controller.charTyped('h');
        controller.charTyped('p');
        controller.keyPressed(UiKeyCodes.KEY_ENTER, 0);
        assertTrue(controller.getDocument().hasVariable("hp"));

        EditorThread main = controller.getDocument().getThreads().get(0);
        EditorBlock setHp = new EditorBlock("s1", BlockOp.SET_VAR);
        setHp.setVarName("hp");
        setHp.setValueExpr(EditorExpr.getVar("hp"));
        main.getBody().add(setHp);
        FloatingExpr floatingVar = new FloatingExpr(360, 260, EditorExpr.getVar("hp"));
        controller.getDocument().getFloatingExprs().add(floatingVar);

        // Package a custom block copy referencing hp as well
        EditorBlock pkgSource = new EditorBlock("s_pkg", BlockOp.SET_VAR);
        pkgSource.setVarName("hp");
        pkgSource.setValueExpr(EditorExpr.number(10));
        CustomBlockDef pkgDef = new CustomBlockDef(
                "heal_hp",
                java.util.Collections.<com.macroblocks.core.ir.CustomBlockParam>emptyList(),
                java.util.Collections.singletonList(pkgSource.toBlockNode())
        );
        controller.getDocument().getCustomBlocks().add(pkgDef);

        controller.render(rc, 1000, 600, 0, 0);
        ParamSlot varSlot = null;
        for (ParamSlot s : controller.getLastLayout().allParamSlots) {
            if (s.getOwnerBlock() == setHp && s.getKind() == ParamSlot.ParamKind.VAR_SLOT) {
                varSlot = s;
                break;
            }
        }
        assertNotNull(varSlot);
        assertEquals(ParamSlot.SlotShape.CAPSULE, varSlot.getSlotShape());

        // Drag $hp out of VAR_SLOT onto empty canvas
        int canvasLeft = controller.getCanvasLeft();
        double sx = canvasLeft + varSlot.getBounds().centerX();
        double sy = varSlot.getBounds().centerY();
        controller.mouseClicked(sx, sy, 0);
        controller.mouseDragged(640, 320, 0, 640 - sx, 320 - sy);
        controller.mouseReleased(640, 320, 0);
        assertEquals("", setHp.getVarName());
        assertEquals(2, controller.getDocument().getFloatingExprs().size());

        // Drag extracted $hp back into SET_VAR VAR_SLOT
        controller.render(rc, 1000, 600, 0, 0);
        Rect extractedBounds = controller.getLastLayout().floatingExprs.get(1).exprLayout.bounds;
        double fx = canvasLeft + extractedBounds.centerX();
        double fy = extractedBounds.centerY();
        controller.mouseClicked(fx, fy, 0);
        controller.mouseDragged(sx, sy, 0, sx - fx, sy - fy);
        controller.mouseReleased(sx, sy, 0);
        assertEquals("hp", setHp.getVarName());

        // Open var manage dialog via "..." button
        controller.selectRailTab(BlockEditorController.RailTab.VARIABLES);
        controller.setDrawerOpen(true);
        controller.render(rc, 1000, 600, 0, 0);
        Rect manageBtn = controller.getVarManageButtonRect("hp");
        assertNotNull(manageBtn);
        controller.mouseClicked(manageBtn.centerX(), manageBtn.centerY(), 0);
        assertEquals("hp", controller.getActiveVarDialogName());

        // Global rename hp -> max_hp
        controller.renameVariableGlobally("hp", "max_hp");
        assertFalse(controller.getDocument().hasVariable("hp"));
        assertTrue(controller.getDocument().hasVariable("max_hp"));
        assertEquals("max_hp", setHp.getVarName());
        assertEquals("max_hp", setHp.getValueExpr().getName());
        assertEquals("max_hp", floatingVar.getExpr().getName());
        assertEquals("max_hp", controller.getDocument().getCustomBlocks().get(0).getBody().get(0).getVarName());

        // Global delete max_hp
        controller.deleteVariableGlobally("max_hp");
        assertFalse(controller.getDocument().hasVariable("max_hp"));
        assertEquals("", setHp.getVarName());
        assertNull(setHp.getValueExpr());
        assertEquals(0, controller.getDocument().getFloatingExprs().size());
        assertEquals("", controller.getDocument().getCustomBlocks().get(0).getBody().get(0).getVarName());
    }

    @Test
    void inlineEditorSelectAllReplacesTextAndRejectsInvalidNumberLive() {
        MockEditorHost host = new MockEditorHost();
        BlockEditorController controller = new BlockEditorController(host);
        MockRenderContext rc = new MockRenderContext();

        FloatingExpr numExpr = new FloatingExpr(260, 220, EditorExpr.number(14));
        controller.getDocument().getFloatingExprs().add(numExpr);
        controller.render(rc, 1000, 600, 0, 0);

        int canvasLeft = controller.getCanvasLeft();
        Rect numBounds = controller.getLastLayout().floatingExprs.get(0).exprLayout.bounds;
        controller.mouseClicked(canvasLeft + numBounds.centerX(), numBounds.centerY(), 0);
        controller.mouseReleased(canvasLeft + numBounds.centerX(), numBounds.centerY(), 0);

        InlineTextEditor editor = controller.getInlineEditor();
        assertTrue(editor.isActive());
        assertTrue(editor.isNumericOnly());
        assertFalse(editor.isSelectAllPending());
        assertFalse(editor.isInvalidInput());

        // Double-click within active editor selects all text
        controller.mouseClicked(canvasLeft + numBounds.centerX(), numBounds.centerY(), 0);
        controller.mouseReleased(canvasLeft + numBounds.centerX(), numBounds.centerY(), 0);
        assertTrue(editor.isSelectAllPending());

        // First typed character replaces entire "14" immediately
        controller.charTyped('9');
        assertFalse(editor.isSelectAllPending());
        assertEquals("9", editor.getText());
        assertFalse(editor.isInvalidInput());

        // Typing invalid character triggers red live validation and blocks Enter commit
        controller.charTyped('a');
        assertTrue(editor.isInvalidInput());
        assertEquals("请输入合法数字", editor.getValidationMessage());
        controller.keyPressed(UiKeyCodes.KEY_ENTER, 0);
        assertTrue(editor.isActive());
        assertTrue(host.playedSounds.contains(UiSoundEvent.ERROR_BEEP));
        assertEquals(14.0, numExpr.getExpr().getNumberValue(), 1e-6);

        // Fix invalid char via backspace -> commits 9 cleanly
        controller.keyPressed(UiKeyCodes.KEY_BACKSPACE, 0);
        assertFalse(editor.isInvalidInput());
        controller.keyPressed(UiKeyCodes.KEY_ENTER, 0);
        assertFalse(editor.isActive());
        assertEquals(9.0, numExpr.getExpr().getNumberValue(), 1e-6);
    }

    @Test
    void noScanlineLightLeakAndUnifiedEmptySlotGray() {
        final List<int[]> rects = new ArrayList<int[]>();
        IRenderContext spy = new IRenderContext() {
            @Override public void fillRect(int x, int y, int width, int height, int argb) {
                rects.add(new int[]{x, y, width, height, argb});
            }
            @Override public void drawBorder(int x, int y, int width, int height, int argb, int thickness) {}
            @Override public void drawLine(int x1, int y1, int x2, int y2, int argb) {}
            @Override public void drawText(String text, int x, int y, int argb, boolean shadow) {}
            @Override public int measureTextWidth(String text) { return text == null ? 0 : text.length() * 6; }
            @Override public int getFontHeight() { return 9; }
            @Override public void pushMatrix() {}
            @Override public void popMatrix() {}
            @Override public void translate(float x, float y) {}
            @Override public void scale(float sx, float sy) {}
            @Override public void enableScissor(int x, int y, int width, int height) {}
            @Override public void disableScissor() {}
        };

        BlockShapeRenderer.fillDiamond(spy, 100, 100, 60, 22, 0xFF1B8EA3, 0xFF0E1116);
        int multiRowInteriorSlabs = 0;
        for (int[] rect : rects) {
            if (rect[4] == 0xFF1B8EA3) {
                assertTrue(rect[3] > 1, "Opaque interior fill must use multi-row vertical slabs, not 1px scanlines");
                multiRowInteriorSlabs++;
            }
        }
        assertTrue(multiRowInteriorSlabs >= 1);

        // Verify empty diamond, empty capsule, and empty VAR_SLOT share identical dark gray fill & border
        MockEditorHost host = new MockEditorHost();
        BlockEditorController controller = new BlockEditorController(host);
        MockRenderContext rc = new MockRenderContext();

        EditorExpr andExpr = new EditorExpr(ExprOp.AND);
        EditorExpr eqExpr = new EditorExpr(ExprOp.EQ);
        EditorBlock setVar = new EditorBlock("sv_empty", BlockOp.SET_VAR);
        setVar.setVarName("");
        setVar.setValueExpr(EditorExpr.number(0));
        controller.getDocument().getThreads().get(0).getBody().add(setVar);
        controller.getDocument().getFloatingExprs().add(new FloatingExpr(220, 220, andExpr));
        controller.getDocument().getFloatingExprs().add(new FloatingExpr(220, 260, eqExpr));
        controller.render(rc, 1000, 600, 0, 0);

        BlockLayoutEngine.ExprLayout andLayout = controller.getLastLayout().floatingExprs.get(0).exprLayout;
        BlockLayoutEngine.ExprLayout eqLayout = controller.getLastLayout().floatingExprs.get(1).exprLayout;
        assertEquals(BlockLayoutEngine.EMPTY_SLOT_FILL, andLayout.childExprs.get(0).fillColor);
        assertEquals(BlockLayoutEngine.EMPTY_SLOT_BORDER, andLayout.childExprs.get(0).borderColor);
        assertEquals(BlockLayoutEngine.EMPTY_SLOT_FILL, eqLayout.childExprs.get(0).fillColor);
        assertEquals(BlockLayoutEngine.EMPTY_SLOT_BORDER, eqLayout.childExprs.get(0).borderColor);
    }

    @Test
    void inPlaceLiveEditingExpandsOwningExprWithoutFloatingOverlayBox() {
        MockEditorHost host = new MockEditorHost();
        BlockEditorController controller = new BlockEditorController(host);
        MockRenderContext rc = new MockRenderContext();

        EditorExpr add = new EditorExpr(ExprOp.ADD);
        add.setLeft(EditorExpr.number(1));
        add.setRight(EditorExpr.number(2));
        controller.getDocument().getFloatingExprs().add(new FloatingExpr(260, 220, add));
        controller.render(rc, 1000, 600, 0, 0);

        int canvasLeft = controller.getCanvasLeft();
        Rect initialAddBounds = controller.getLastLayout().floatingExprs.get(0).exprLayout.bounds;
        int initialW = initialAddBounds.w;
        Rect rightNumBounds = controller.getLastLayout().floatingExprs.get(0).exprLayout.childExprs.get(1).bounds;

        controller.mouseClicked(canvasLeft + rightNumBounds.centerX(), rightNumBounds.centerY(), 0);
        controller.mouseReleased(canvasLeft + rightNumBounds.centerX(), rightNumBounds.centerY(), 0);
        assertTrue(controller.getInlineEditor().isActive());
        controller.mouseClicked(canvasLeft + rightNumBounds.centerX(), rightNumBounds.centerY(), 0);
        controller.mouseReleased(canvasLeft + rightNumBounds.centerX(), rightNumBounds.centerY(), 0);
        assertTrue(controller.getInlineEditor().isSelectAllPending());

        // Typing a long number expands owning ADD capsule immediately before Enter
        for (char c : "123456789".toCharArray()) {
            controller.charTyped(c);
        }
        rc.resetCounts();
        controller.render(rc, 1000, 600, 0, 0);
        BlockLayoutEngine.ExprLayout expandedAdd = controller.getLastLayout().floatingExprs.get(0).exprLayout;
        assertTrue(expandedAdd.bounds.w > initialW + 25);
        assertTrue(expandedAdd.childExprs.get(1).editingLive);
        assertEquals("123456789", expandedAdd.childExprs.get(1).editText);
        assertTrue(rc.drawnTexts.contains("123456789"));

        // Invalid character sets editInvalid and draws warning banner in-place
        controller.charTyped('z');
        rc.resetCounts();
        controller.render(rc, 1000, 600, 0, 0);
        assertTrue(controller.getLastLayout().floatingExprs.get(0).exprLayout.childExprs.get(1).editInvalid);
        assertTrue(rc.drawnTexts.contains("请输入合法数字"));
    }

    @Test
    void variablesWithoutDollarSignEmptyDefaultsAndLeftPencilButton() {
        MockEditorHost host = new MockEditorHost();
        BlockEditorController controller = new BlockEditorController(host);
        MockRenderContext rc = new MockRenderContext();

        controller.selectRailTab(BlockEditorController.RailTab.VARIABLES);
        controller.setDrawerOpen(true);
        controller.render(rc, 1000, 600, 0, 0);

        Rect addBtn = controller.getAddVariableButtonRect();
        controller.mouseClicked(addBtn.centerX(), addBtn.centerY(), 0);
        controller.charTyped('h');
        controller.charTyped('p');
        controller.keyPressed(UiKeyCodes.KEY_ENTER, 0);

        rc.resetCounts();
        controller.render(rc, 1000, 600, 0, 0);

        // Verify SET_VAR & CHANGE_VAR palette defaults stay empty (not pre-filled with "hp" or "x")
        List<ToolboxPalette.PaletteEntry> varEntries = controller.getPalette().getEntriesForSelectedCategory();
        assertEquals("", varEntries.get(0).getBlockPrototype().getVarName());
        assertEquals("", varEntries.get(1).getBlockPrototype().getVarName());

        // Variable pill label has no "$", and pencil button is positioned on the LEFT of the pill
        int hpIdx = findPaletteEntryIndex(controller, "hp");
        assertTrue(hpIdx >= 0);
        assertEquals(-1, findPaletteEntryIndex(controller, "$hp"));
        Rect hpRect = controller.getPaletteEntryRect(hpIdx);
        Rect pencilRect = controller.getVarManageButtonRect("hp");
        assertNotNull(pencilRect);
        assertTrue(pencilRect.right() <= hpRect.x, "Pencil manage button must be to the left of the variable capsule");
        assertFalse(rc.drawnTexts.contains("..."));
        for (String text : rc.drawnTexts) {
            assertFalse(text.contains("$"), "Unexpected '$' prefix in drawn text: " + text);
        }
    }

    @Test
    void batchThreeFlushBlocksDynamicGapPreviewAdaptiveGridAndSounds() {
        assertEquals(0, BlockLayoutEngine.BLOCK_GAP);

        MockEditorHost host = new MockEditorHost();
        BlockEditorController controller = new BlockEditorController(host);
        MockRenderContext rc = new MockRenderContext();

        EditorThread main = controller.getDocument().getThreads().get(0);
        EditorBlock b1 = new EditorBlock("b1", BlockOp.WAIT_TICKS);
        b1.setTicksExpr(EditorExpr.number(5));
        EditorBlock b2 = new EditorBlock("b2", BlockOp.KEY_ACTION);
        main.getBody().add(b1);
        main.getBody().add(b2);
        controller.render(rc, 1000, 600, 0, 0);

        int b2YBefore = controller.getLastLayout().threads.get(0).blocks.get(1).headerBounds.y;

        // Drag WAIT_TICKS from FLOW between b1 and b2
        controller.selectRailTab(BlockEditorController.RailTab.FLOW);
        controller.setDrawerOpen(true);
        controller.render(rc, 1000, 600, 0, 0);
        int waitIdx = findPaletteEntryIndex(controller, "wait ( ) ticks");
        Rect waitRect = controller.getPaletteEntryRect(waitIdx);

        int canvasLeft = controller.getCanvasLeft();
        double insertScreenX = canvasLeft + controller.getLastLayout().threads.get(0).blocks.get(1).headerBounds.x + 24;
        double insertScreenY = b2YBefore;

        host.playedSounds.clear();
        controller.mouseClicked(waitRect.centerX(), waitRect.centerY(), 0);
        controller.mouseDragged(insertScreenX, insertScreenY, 0, insertScreenX - waitRect.centerX(), insertScreenY - waitRect.centerY());
        // Moving 1px inside same snap target must not double-trigger SNAP_HOVER
        controller.mouseDragged(insertScreenX + 1, insertScreenY, 0, 1, 0);

        int snapHoverCount = 0;
        for (UiSoundEvent s : host.playedSounds) {
            if (s == UiSoundEvent.SNAP_HOVER) {
                snapHoverCount++;
            }
        }
        assertEquals(1, snapHoverCount);

        // Render during hover -> lower block b2 shifts down dynamically to open insertion gap
        controller.render(rc, 1000, 600, (int) insertScreenX, (int) insertScreenY);
        int b2YDuringHover = controller.getLastLayout().threads.get(0).blocks.get(1).headerBounds.y;
        assertTrue(b2YDuringHover >= b2YBefore + BlockLayoutEngine.BLOCK_ROW_HEIGHT);

        // Release inserts WAIT_TICKS at index 1
        controller.mouseReleased(insertScreenX, insertScreenY, 0);
        assertEquals(3, main.getBody().size());
        assertEquals(BlockOp.WAIT_TICKS, main.getBody().get(1).getOp());

        // Ctrl+D duplicate fires DUPLICATE_BLOCK sound
        controller.render(rc, 1000, 600, 0, 0);
        BlockLayoutEngine.BlockLayout insertedLayout = controller.getLastLayout().threads.get(0).blocks.get(1);
        int curCanvasLeft = controller.getCanvasLeft();
        controller.mouseClicked(curCanvasLeft + insertedLayout.headerBounds.x + 8, insertedLayout.headerBounds.centerY(), 0);
        controller.mouseReleased(curCanvasLeft + insertedLayout.headerBounds.x + 8, insertedLayout.headerBounds.centerY(), 0);
        host.playedSounds.clear();
        controller.keyPressed(UiKeyCodes.KEY_D, UiKeyCodes.MOD_CONTROL);
        assertTrue(host.playedSounds.contains(UiSoundEvent.DUPLICATE_BLOCK));

        // Wider MIN_ZOOM = 0.15f and multi-level adaptive grid
        controller.getViewport().setZoom(CanvasViewport.MIN_ZOOM);
        assertEquals(0.15f, controller.getViewport().getZoom(), 1e-6f);
        rc.resetCounts();
        controller.render(rc, 1000, 600, 0, 0);
        assertTrue(rc.fillRectCount > 0);
    }

    private static ParamSlot findBlockConditionSlot(BlockLayoutEngine.LayoutSnapshot layout, EditorBlock block) {
        ParamSlot best = null;
        int bestArea = -1;
        for (ParamSlot slot : layout.allParamSlots) {
            if (slot.getOwnerBlock() == block && slot.getKind() == ParamSlot.ParamKind.EXPR_SLOT) {
                int area = slot.getBounds().w * slot.getBounds().h;
                if (best == null || area > bestArea) {
                    best = slot;
                    bestArea = area;
                }
            }
        }
        return best;
    }

    private static int findPaletteEntryIndex(BlockEditorController controller, String label) {
        List<ToolboxPalette.PaletteEntry> entries = controller.getPalette().getEntriesForSelectedCategory();
        for (int i = 0; i < entries.size(); i++) {
            if (label.equals(entries.get(i).getLabel())) {
                return i;
            }
        }
        return -1;
    }

    @Test
    void railTooltipsShowTitleOnlyWithoutDescriptionAndNoOldTerminology() {
        MockEditorHost host = new MockEditorHost();
        BlockEditorController controller = new BlockEditorController(host);
        MockRenderContext rc = new MockRenderContext();
        controller.render(rc, 1000, 600, 0, 0);

        for (BlockEditorController.RailTab tab : BlockEditorController.RailTab.values()) {
            Rect rect = controller.getRailTabRect(tab);
            assertNotNull(rect);
            rc.resetCounts();
            controller.render(rc, 1000, 600, rect.centerX(), rect.centerY());
            assertEquals(tab.zhTooltip, controller.getHoveredTooltipTitle());
            assertTrue(controller.getHoveredTooltipDescription() == null
                    || controller.getHoveredTooltipDescription().isEmpty());
        }

        // Bottom settings gear button also renders name only
        rc.resetCounts();
        controller.render(rc, 1000, 600, 15, 600 - 18);
        assertEquals("生命周期与熔断设置", controller.getHoveredTooltipTitle());
        assertTrue(controller.getHoveredTooltipDescription() == null
                || controller.getHoveredTooltipDescription().isEmpty());

        for (ToolboxPalette.Category category : ToolboxPalette.Category.values()) {
            controller.getPalette().setSelectedCategory(category);
            for (ToolboxPalette.PaletteEntry entry : controller.getPalette().getEntriesForSelectedCategory()) {
                assertFalse(entry.getZhTitle().contains("积木"));
                assertFalse(entry.getZhTitle().contains("抽屉"));
                assertFalse(entry.getZhDescription().contains("积木"));
                assertFalse(entry.getZhDescription().contains("抽屉"));
            }
        }
    }

    @Test
    void filledVarSlotUsesMutedBorderWithoutHighlightGlow() {
        MockEditorHost host = new MockEditorHost();
        BlockEditorController controller = new BlockEditorController(host);
        controller.getDocument().getVariables().add(
                new VariableDef("dd", ValueType.NUMBER, MacroValue.ofNumber(0.0)));
        EditorThread thread = new EditorThread(
                0,
                0,
                "t_var",
                "VarThread",
                TriggerType.ON_SCRIPT_LOAD);
        EditorBlock setVar = new EditorBlock("b_set", BlockOp.SET_VAR);
        setVar.setVarName("dd");
        setVar.setValueExpr(EditorExpr.number(1.0));
        thread.getBody().add(setVar);
        controller.getDocument().getThreads().add(thread);

        final List<int[]> rects = new ArrayList<int[]>();
        final float[] txStack = new float[16];
        final float[] tyStack = new float[16];
        final int[] depth = new int[]{0};
        IRenderContext spyRc = new IRenderContext() {
            @Override
            public void fillRect(int x, int y, int w, int h, int argb) {
                int gx = x + Math.round(txStack[depth[0]]);
                int gy = y + Math.round(tyStack[depth[0]]);
                rects.add(new int[]{gx, gy, w, h, argb});
            }

            @Override
            public void drawBorder(int x, int y, int w, int h, int argb, int thickness) {
            }

            @Override
            public void drawLine(int x1, int y1, int x2, int y2, int argb) {
            }

            @Override
            public void drawText(String text, int x, int y, int argb, boolean shadow) {
            }

            @Override
            public int measureTextWidth(String text) {
                return text == null ? 0 : text.length() * 6;
            }

            @Override
            public int getFontHeight() {
                return 9;
            }

            @Override
            public void enableScissor(int x, int y, int w, int h) {
            }

            @Override
            public void disableScissor() {
            }

            @Override
            public void pushMatrix() {
                int d = depth[0];
                txStack[d + 1] = txStack[d];
                tyStack[d + 1] = tyStack[d];
                depth[0] = d + 1;
            }

            @Override
            public void popMatrix() {
                depth[0] = Math.max(0, depth[0] - 1);
            }

            @Override
            public void translate(float x, float y) {
                txStack[depth[0]] += x;
                tyStack[depth[0]] += y;
            }

            @Override
            public void scale(float sx, float sy) {
            }
        };

        controller.render(spyRc, 1000, 600, 900, 500);

        ParamSlot varSlot = null;
        for (ParamSlot slot : controller.getLastLayout().allParamSlots) {
            if (slot.getOwnerBlock() == setVar && slot.getKind() == ParamSlot.ParamKind.VAR_SLOT) {
                varSlot = slot;
                break;
            }
        }
        assertNotNull(varSlot);

        int sx = controller.getCanvasLeft() + varSlot.getBounds().x;
        int sy = varSlot.getBounds().y;
        int sw = varSlot.getBounds().w;
        int sh = varSlot.getBounds().h;
        int varFill = 0xFF3E8E46;
        int expectedMutedBorder = BlockShapeRenderer.darken(varFill, 0.35f);

        boolean sawFill = false;
        boolean sawMutedBorder = false;
        boolean sawBrightGlow = false;
        for (int[] r : rects) {
            int rx = r[0], ry = r[1], rw = r[2], rh = r[3], color = r[4];
            if (rx + rw >= sx && rx <= sx + sw && ry + rh >= sy && ry <= sy + sh) {
                if (color == varFill) {
                    sawFill = true;
                }
                if (color == expectedMutedBorder) {
                    sawMutedBorder = true;
                }
                if (color == 0xFF6EE77A || color == 0xFFFFFFFF || color == 0xFFF8FAFC) {
                    sawBrightGlow = true;
                }
            }
        }
        assertTrue(sawFill);
        assertTrue(sawMutedBorder);
        assertFalse(sawBrightGlow);
    }

    @Test
    void splitIfElseIfElseSnapRulesAndLegacyUnfold() {
        MockEditorHost host = new MockEditorHost();
        host.savedJson.put("legacy.json", "{\n"
                + "  \"schemaVersion\": 1,\n"
                + "  \"mcVersion\": \"1.21.10\",\n"
                + "  \"scriptName\": \"legacy\",\n"
                + "  \"variables\": [],\n"
                + "  \"customBlocks\": [],\n"
                + "  \"threads\": [\n"
                + "    {\n"
                + "      \"id\": \"t1\",\n"
                + "      \"name\": \"Main\",\n"
                + "      \"onStart\": { \"triggerType\": \"ON_SCRIPT_LOAD\", \"reentryPolicy\": \"IGNORE\", \"priority\": 5 },\n"
                + "      \"body\": [\n"
                + "        {\n"
                + "          \"id\": \"b_first\",\n"
                + "          \"op\": \"CONTINUE\"\n"
                + "        },\n"
                + "        {\n"
                + "          \"id\": \"b_if\",\n"
                + "          \"op\": \"IF\",\n"
                + "          \"condition\": true,\n"
                + "          \"do\": [ { \"id\": \"d1\", \"op\": \"CONTINUE\" } ],\n"
                + "          \"else\": [ { \"id\": \"e1\", \"op\": \"WAIT_TICKS\", \"ticks\": 1 } ]\n"
                + "        }\n"
                + "      ]\n"
                + "    }\n"
                + "  ]\n"
                + "}");
        host.activeFile = "legacy.json";

        BlockEditorController controller = new BlockEditorController(host);
        MockRenderContext rc = new MockRenderContext();
        controller.render(rc, 1000, 600, 0, 0);

        List<EditorBlock> body = controller.getDocument().getThreads().get(0).getBody();
        assertEquals(3, body.size());
        assertEquals(BlockOp.CONTINUE, body.get(0).getOp());
        assertEquals(BlockOp.IF, body.get(1).getOp());
        assertEquals(BlockOp.ELSE, body.get(2).getOp());
        assertEquals(BlockOp.WAIT_TICKS, body.get(2).getDoBlocks().get(0).getOp());

        // FLOW palette exposes split if, else if, else
        controller.getPalette().setSelectedCategory(ToolboxPalette.Category.FLOW);
        controller.render(rc, 1000, 600, 0, 0);
        int ifIdx = findPaletteEntryIndex(controller, "if < >");
        int elseIfIdx = findPaletteEntryIndex(controller, "else if < >");
        int elseIdx = findPaletteEntryIndex(controller, "else");
        assertTrue(ifIdx >= 0);
        assertTrue(elseIfIdx >= 0);
        assertTrue(elseIdx >= 0);

        // Drag "else if < >" onto YIELD (index 0, invalid parent) -> rejected, falls back to floating stack
        Rect elseIfPalette = controller.getPaletteEntryRect(elseIfIdx);
        assertNotNull(elseIfPalette);
        BlockLayoutEngine.ThreadLayout tl = controller.getLastLayout().threads.get(0);
        Rect yieldHeader = tl.blocks.get(0).headerBounds;
        int canvasLeft = controller.getCanvasLeft();
        int yieldDropX = canvasLeft + yieldHeader.centerX();
        int yieldDropY = yieldHeader.y + yieldHeader.h;
        controller.mouseClicked(elseIfPalette.centerX(), elseIfPalette.centerY(), 0);
        controller.mouseDragged(yieldDropX, yieldDropY, 0, yieldDropX - elseIfPalette.centerX(), yieldDropY - elseIfPalette.centerY());
        controller.mouseReleased(yieldDropX, yieldDropY, 0);
        assertEquals(3, body.size());

        // Drag "else if < >" after ELSE (index 2, terminated chain) -> rejected as chain snap
        controller.getDocument().getFloatingStacks().clear();
        controller.render(rc, 1000, 600, 0, 0);
        elseIfPalette = controller.getPaletteEntryRect(elseIfIdx);
        tl = controller.getLastLayout().threads.get(0);
        Rect elseBounds = findBlockLayout(tl, body.get(2)).totalBounds;
        int afterElseX = canvasLeft + elseBounds.x + 20;
        int afterElseY = elseBounds.y + elseBounds.h + 12;
        controller.mouseClicked(elseIfPalette.centerX(), elseIfPalette.centerY(), 0);
        controller.mouseDragged(afterElseX, afterElseY, 0, afterElseX - elseIfPalette.centerX(), afterElseY - elseIfPalette.centerY());
        controller.mouseReleased(afterElseX, afterElseY, 0);
        assertEquals(3, body.size());

        // Drag "else if < >" directly after IF (before ELSE) -> splits IF->ELSE into IF->ELSE_IF->ELSE
        controller.getDocument().getFloatingStacks().clear();
        controller.render(rc, 1000, 600, 0, 0);
        elseIfPalette = controller.getPaletteEntryRect(elseIfIdx);
        tl = controller.getLastLayout().threads.get(0);
        Rect ifBounds = findBlockLayout(tl, body.get(1)).totalBounds;
        int afterIfX = canvasLeft + ifBounds.x + 20;
        int afterIfY = ifBounds.y + ifBounds.h;
        controller.mouseClicked(elseIfPalette.centerX(), elseIfPalette.centerY(), 0);
        controller.mouseDragged(afterIfX, afterIfY, 0, afterIfX - elseIfPalette.centerX(), afterIfY - elseIfPalette.centerY());
        controller.mouseReleased(afterIfX, afterIfY, 0);
        assertEquals(4, body.size());
        assertEquals(BlockOp.ELSE_IF, body.get(2).getOp());
        assertEquals(BlockOp.ELSE, body.get(3).getOp());
    }

    @Test
    void forLoopLocalVariableRenameAndDragCopyOutWithoutOverwritingLoopVar() {
        MockEditorHost host = new MockEditorHost();
        BlockEditorController controller = new BlockEditorController(host);
        MockRenderContext rc = new MockRenderContext();

        controller.getPalette().setSelectedCategory(ToolboxPalette.Category.FLOW);
        controller.render(rc, 1000, 600, 0, 0);
        int forIdx = findPaletteEntryIndex(controller, "for (i) from 1 to 10 by 1");
        assertTrue(forIdx >= 0);

        Rect forPalette = controller.getPaletteEntryRect(forIdx);
        assertNotNull(forPalette);
        controller.mouseClicked(forPalette.centerX(), forPalette.centerY(), 0);
        controller.mouseDragged(480, 180, 0, 480 - forPalette.centerX(), 180 - forPalette.centerY());
        controller.mouseReleased(480, 180, 0);

        assertEquals(1, controller.getDocument().getFloatingStacks().size());
        EditorBlock forBlock = controller.getDocument().getFloatingStacks().get(0).getBlocks().get(0);
        assertEquals(BlockOp.FOR, forBlock.getOp());
        assertEquals("i", forBlock.getVarName());

        controller.render(rc, 1000, 600, 0, 0);
        ParamSlot localSlot = null;
        for (ParamSlot slot : controller.getLastLayout().allParamSlots) {
            if (slot.getOwnerBlock() == forBlock && slot.getKind() == ParamSlot.ParamKind.LOCAL_VAR_SOURCE) {
                localSlot = slot;
                break;
            }
        }
        assertNotNull(localSlot);

        int canvasLeft = controller.getCanvasLeft();
        int slotScreenX = canvasLeft + localSlot.getBounds().centerX();
        int slotScreenY = localSlot.getBounds().centerY();

        // Dragging local var pill copies out a GET_VAR("i") capsule without clearing FOR.varName
        controller.mouseClicked(slotScreenX, slotScreenY, 0);
        controller.mouseDragged(680, 360, 0, 680 - slotScreenX, 360 - slotScreenY);
        controller.mouseReleased(680, 360, 0);
        assertEquals("i", forBlock.getVarName());
        assertEquals(1, controller.getDocument().getFloatingExprs().size());
        FloatingExpr copiedVar = controller.getDocument().getFloatingExprs().get(0);
        assertEquals(ExprOp.GET_VAR, copiedVar.getExpr().getOp());
        assertEquals("i", copiedVar.getExpr().getName());
        assertTrue(copiedVar.getExpr().isLocalLoopVar());
        assertEquals(0xFFD97706, copiedVar.getExpr().getCategoryColor());

        // Inside FOR body, GET_VAR("i") renders amber-yellow (0xFFD97706) even without localLoopVar flag (e.g. after JSON reload)
        EditorExpr reloadedLoopVar = EditorExpr.getVar("i");
        assertFalse(reloadedLoopVar.isLocalLoopVar());
        EditorBlock selectSlot = new EditorBlock("ss1", BlockOp.SELECT_SLOT);
        selectSlot.setSlotExpr(reloadedLoopVar);
        forBlock.getDoBlocks().add(selectSlot);
        controller.render(rc, 1000, 600, 0, 0);
        BlockLayoutEngine.BlockLayout ssLayout = null;
        for (BlockLayoutEngine.BlockLayout bl : controller.getLastLayout().floatingStacks.get(0).blocks) {
            if (bl.block == selectSlot) {
                ssLayout = bl;
                break;
            }
        }
        assertNotNull(ssLayout);
        assertEquals(0xFFD97706, ssLayout.exprLayouts.get(0).fillColor);

        // Clicking local var pill directly opens inline edit and renames FOR.varName without mutating copiedExpr or global vars
        controller.render(rc, 1000, 600, 0, 0);
        for (ParamSlot slot : controller.getLastLayout().allParamSlots) {
            if (slot.getOwnerBlock() == forBlock && slot.getKind() == ParamSlot.ParamKind.LOCAL_VAR_SOURCE) {
                localSlot = slot;
                break;
            }
        }
        slotScreenX = controller.getCanvasLeft() + localSlot.getBounds().centerX();
        slotScreenY = localSlot.getBounds().centerY();
        controller.mouseClicked(slotScreenX, slotScreenY, 0);
        controller.mouseReleased(slotScreenX, slotScreenY, 0);
        assertTrue(controller.getInlineEditor().isActive());
        controller.mouseClicked(slotScreenX, slotScreenY, 0);
        controller.mouseReleased(slotScreenX, slotScreenY, 0);
        assertTrue(controller.getInlineEditor().isSelectAllPending());
        controller.charTyped('i');
        controller.charTyped('d');
        controller.charTyped('x');
        controller.keyPressed(UiKeyCodes.KEY_ENTER, 0);
        assertEquals("idx", forBlock.getVarName());
        assertEquals("i", copiedVar.getExpr().getName());
        assertTrue(controller.getDocument().getVariables().isEmpty());
    }

    @Test
    void draggingOnThreadNeverOccludedByDeleteZoneAndFollowsRenderZOrderPriority() {
        MockEditorHost host = new MockEditorHost();
        BlockEditorController controller = new BlockEditorController(host);

        EditorThread tUnsel = new EditorThread(
                40,
                40,
                "t_unsel",
                "UnselThread",
                TriggerType.ON_SCRIPT_LOAD);
        EditorBlock chatUnsel = new EditorBlock("b_unsel", BlockOp.CHAT_ACTION);
        chatUnsel.setActionMode("SEND_CHAT");
        chatUnsel.setValueExpr(EditorExpr.string("CHAT_UNSEL"));
        tUnsel.getBody().add(chatUnsel);

        EditorThread tSel = new EditorThread(
                40,
                220,
                "t_sel",
                "SelThread",
                TriggerType.HOTKEY);
        tSel.setHotkey("key.keyboard.h");
        tSel.setReentryPolicy(com.macroblocks.core.ir.ReentryPolicy.TOGGLE);
        tSel.setPriority(6);
        EditorBlock chatSel = new EditorBlock("b_sel", BlockOp.CHAT_ACTION);
        chatSel.setActionMode("SEND_CHAT");
        chatSel.setValueExpr(EditorExpr.string("CHAT_SEL"));
        tSel.getBody().add(chatSel);

        FloatingStack fsOther = new FloatingStack(360, 40);
        EditorBlock chatFloat = new EditorBlock("b_float", BlockOp.CHAT_ACTION);
        chatFloat.setActionMode("SEND_CHAT");
        chatFloat.setValueExpr(EditorExpr.string("FLOAT_OTHER"));
        fsOther.getBlocks().add(chatFloat);

        controller.getDocument().getThreads().clear();
        controller.getDocument().getThreads().add(tUnsel);
        controller.getDocument().getThreads().add(tSel);
        controller.getDocument().getFloatingStacks().add(fsOther);

        MockRenderContext rc = new MockRenderContext();
        controller.render(rc, 1000, 600, 0, 0);

        // Select tUnsel (thread index 0) by clicking "on" prefix outside param slots -> lifts tUnsel above tSel
        Rect unselHat = controller.getLastLayout().threads.get(0).hatHeaderBounds;
        Rect selHat = controller.getLastLayout().threads.get(1).hatHeaderBounds;
        int canvasLeft = controller.getCanvasLeft();
        controller.mouseClicked(canvasLeft + unselHat.x + 8, unselHat.centerY(), 0);
        controller.mouseReleased(canvasLeft + unselHat.x + 8, unselHat.centerY(), 0);

        // Verify strict z-order: unselected floating < unselected On thread (tSel) < selected On thread (tUnsel)
        rc.resetCounts();
        controller.render(rc, 1000, 600, 0, 0);
        int idxFloat = indexOfTextContaining(rc.drawnTexts, "FLOAT_OTHER");
        int idxUnsel = indexOfTextContaining(rc.drawnTexts, "CHAT_SEL");
        int idxSel = indexOfTextContaining(rc.drawnTexts, "CHAT_UNSEL");
        assertTrue(idxFloat >= 0 && idxUnsel >= 0 && idxSel >= 0);
        assertTrue(idxFloat < idxUnsel);
        assertTrue(idxUnsel < idxSel);

        // Drag tSel hat header ("on" prefix) over left drawer delete overlay -> dragged On thread renders AFTER "拖到此处删除"
        int dragStartX = canvasLeft + selHat.x + 8;
        int dragStartY = selHat.centerY();
        controller.mouseClicked(dragStartX, dragStartY, 0);
        controller.mouseDragged(90, 260, 0, 90 - dragStartX, 260 - dragStartY);

        rc.resetCounts();
        controller.render(rc, 1000, 600, 90, 260);
        int deleteTextIdx = rc.drawnTexts.lastIndexOf("拖到此处删除");
        int draggedHotkeyIdx = lastIndexOfTextContaining(rc.drawnTexts, "按下热键");
        int draggedSelTextIdx = lastIndexOfTextContaining(rc.drawnTexts, "CHAT_SEL");
        assertTrue(deleteTextIdx >= 0);
        assertTrue(draggedHotkeyIdx > deleteTextIdx);
        assertTrue(draggedSelTextIdx > deleteTextIdx);

        // Dropping inside delete overlay deletes the thread cleanly
        controller.mouseReleased(90, 260, 0);
        assertEquals(1, controller.getDocument().getThreads().size());
    }

    private static BlockLayoutEngine.BlockLayout findBlockLayout(BlockLayoutEngine.ThreadLayout tl, EditorBlock target) {
        for (BlockLayoutEngine.BlockLayout bl : tl.blocks) {
            if (bl.block == target) {
                return bl;
            }
        }
        throw new AssertionError("Missing layout for block " + target.getId());
    }

    private static int indexOfTextContaining(List<String> texts, String needle) {
        for (int i = 0; i < texts.size(); i++) {
            if (texts.get(i) != null && texts.get(i).contains(needle)) {
                return i;
            }
        }
        return -1;
    }

    private static int lastIndexOfTextContaining(List<String> texts, String needle) {
        for (int i = texts.size() - 1; i >= 0; i--) {
            if (texts.get(i) != null && texts.get(i).contains(needle)) {
                return i;
            }
        }
        return -1;
    }

    @Test
    void normalizedDesignSpecHeightsPaddingAndForPaletteWidth() {
        MockEditorHost host = new MockEditorHost();
        BlockEditorController controller = new BlockEditorController(host);
        MockRenderContext rc = new MockRenderContext();
        BlockLayoutEngine engine = new BlockLayoutEngine();

        // Atomic capsule and diamond share equal initial height 15 (Scheme A base)
        BlockLayoutEngine.ExprLayout numLayout = engine.layoutPrototypeExpr(EditorExpr.number(1.0), 0, 0, rc);
        BlockLayoutEngine.ExprLayout boolLayout = engine.layoutPrototypeExpr(EditorExpr.bool(true), 0, 0, rc);
        assertEquals(15, numLayout.bounds.h);
        assertEquals(15, boolLayout.bounds.h);

        // 1-level composite capsule (len, 0 + 0) and diamond (key down) equal 19 (15 + 2*2) with 2px top/bottom margin
        EditorExpr lenExpr = new EditorExpr(ExprOp.LIST_LENGTH);
        lenExpr.setName("items");
        BlockLayoutEngine.ExprLayout lenLayout = engine.layoutPrototypeExpr(lenExpr, 0, 0, rc);
        assertEquals(19, lenLayout.bounds.h);
        assertEquals(1, lenLayout.ownSlots.size());
        assertEquals(15, lenLayout.ownSlots.get(0).getBounds().h);
        assertEquals(lenLayout.bounds.y + 2, lenLayout.ownSlots.get(0).getBounds().y);

        EditorExpr keyDownExpr = new EditorExpr(ExprOp.IS_KEY_DOWN);
        BlockLayoutEngine.ExprLayout keyDownLayout = engine.layoutPrototypeExpr(keyDownExpr, 0, 0, rc);
        assertEquals(19, keyDownLayout.bounds.h);
        assertEquals(1, keyDownLayout.ownSlots.size());
        assertEquals(15, keyDownLayout.ownSlots.get(0).getBounds().h);
        assertEquals(keyDownLayout.bounds.y + 2, keyDownLayout.ownSlots.get(0).getBounds().y);

        EditorExpr addExpr = new EditorExpr(ExprOp.ADD);
        addExpr.setLeft(EditorExpr.number(1.0));
        addExpr.setRight(EditorExpr.number(2.0));
        BlockLayoutEngine.ExprLayout addLayout = engine.layoutPrototypeExpr(addExpr, 0, 0, rc);
        assertEquals(19, addLayout.bounds.h);
        assertEquals(addLayout.bounds.y + 2, addLayout.childExprs.get(0).bounds.y);

        // Nested 2-level expression grows cleanly by +4 per nesting level (19 -> 23)
        EditorExpr nestedAdd = new EditorExpr(ExprOp.ADD);
        nestedAdd.setLeft(addExpr);
        nestedAdd.setRight(EditorExpr.number(3.0));
        assertEquals(23, engine.layoutPrototypeExpr(nestedAdd, 0, 0, rc).bounds.h);

        // Square block and On hat header follow Scheme B (21px single row, 3px top/bottom margin around 15px chips)
        EditorBlock setVar = new EditorBlock("b_set", BlockOp.SET_VAR);
        setVar.setVarName("x");
        setVar.setValueExpr(EditorExpr.number(0.0));
        controller.getDocument().getThreads().get(0).getBody().add(setVar);
        controller.render(rc, 1000, 600, 900, 500);

        BlockLayoutEngine.ThreadLayout tl = controller.getLastLayout().threads.get(0);
        assertEquals(21, tl.hatHeaderBounds.h);
        for (ParamSlot slot : tl.paramSlots) {
            assertEquals(15, slot.getBounds().h);
            assertEquals(tl.hatHeaderBounds.y + 3, slot.getBounds().y);
        }
        BlockLayoutEngine.BlockLayout setLayout = tl.blocks.get(0);
        assertEquals(21, setLayout.headerBounds.h);
        for (ParamSlot slot : setLayout.paramSlots) {
            assertEquals(15, slot.getBounds().h);
            assertEquals(setLayout.headerBounds.y + 3, slot.getBounds().y);
        }

        // Visual text centering uses MC 7px glyph height (4px / 6px / 7px symmetric margins)
        assertEquals(4, BlockShapeRenderer.centerTextY(0, 15, rc));
        assertEquals(6, BlockShapeRenderer.centerTextY(0, 19, rc));
        assertEquals(7, BlockShapeRenderer.centerTextY(0, 21, rc));
        assertEquals(numLayout.bounds.y + 4, numLayout.labels.get(0).y);
        assertEquals(addLayout.bounds.y + 6, addLayout.labels.get(0).y);

        // Adaptive widths with symmetric 8px horizontal padding (no oversized 104/148 uniform boxes)
        BlockLayoutEngine.BlockLayout yieldLayout = engine.layoutPrototypeBlock(new EditorBlock("p_break", BlockOp.BREAK), 0, 0, rc).get(0);
        BlockLayoutEngine.BlockLayout stopLayout = engine.layoutPrototypeBlock(new EditorBlock("p_stop", BlockOp.STOP_THREAD), 0, 0, rc).get(0);
        EditorBlock waitBlock = new EditorBlock("p_wait", BlockOp.WAIT_TICKS);
        waitBlock.setTicksExpr(EditorExpr.number(20.0));
        BlockLayoutEngine.BlockLayout waitLayout = engine.layoutPrototypeBlock(waitBlock, 0, 0, rc).get(0);
        BlockLayoutEngine.BlockLayout elseLayout = engine.layoutPrototypeBlock(new EditorBlock("p_else", BlockOp.ELSE), 0, 0, rc).get(0);
        BlockLayoutEngine.BlockLayout elseIfLayout = engine.layoutPrototypeBlock(new EditorBlock("p_elif", BlockOp.ELSE_IF), 0, 0, rc).get(0);

        assertEquals(BlockLayoutEngine.MIN_BLOCK_WIDTH, yieldLayout.headerBounds.w);
        assertTrue(yieldLayout.headerBounds.w < stopLayout.headerBounds.w);
        assertTrue(stopLayout.headerBounds.w < waitLayout.headerBounds.w);
        assertEquals(BlockLayoutEngine.MIN_C_BLOCK_WIDTH, elseLayout.headerBounds.w);
        assertTrue(elseLayout.headerBounds.w < elseIfLayout.headerBounds.w);
        assertEquals(stopLayout.headerBounds.x + BlockLayoutEngine.BLOCK_PAD_X, stopLayout.labels.get(0).x);
        assertEquals(rc.measureTextWidth("stop thread") + BlockLayoutEngine.BLOCK_PAD_X * 2, stopLayout.headerBounds.w);

        // FOR palette entry fits inside widened FLOW drawer without overflow
        int forIdx = findPaletteEntryIndex(controller, "for (i) from 1 to 10 by 1");
        assertTrue(forIdx >= 0);
        Rect forRect = controller.getPaletteEntryRect(forIdx);
        assertNotNull(forRect);
        assertTrue(forRect.right() <= BlockEditorController.RAIL_WIDTH + BlockEditorController.DRAWER_WIDTH - 6);
    }

    @Test
    void pullingEightBlockStackDownDetachesAfterOneBlockHeightWithoutOscillating() {
        MockEditorHost host = new MockEditorHost();
        BlockEditorController controller = new BlockEditorController(host);
        EditorThread main = controller.getDocument().getThreads().get(0);
        for (int i = 0; i < 8; i++) {
            EditorBlock b = new EditorBlock("b_" + i, BlockOp.SET_VAR);
            b.setVarName("bbbc");
            b.setValueExpr(EditorExpr.number(0.0));
            main.getBody().add(b);
        }

        MockRenderContext rc = new MockRenderContext();
        controller.render(rc, 1000, 600, 900, 500);
        int canvasLeft = controller.getCanvasLeft();
        Rect firstHdr = controller.getLastLayout().threads.get(0).blocks.get(0).headerBounds;
        int startX = canvasLeft + firstHdr.x + 12;
        int startY = firstHdr.centerY();

        host.playedSounds.clear();
        controller.mouseClicked(startX, startY, 0);
        // Pulling 16px stays snapped within exit hysteresis
        controller.mouseDragged(startX, startY + 16, 0, 0, 16);
        controller.render(rc, 1000, 600, startX, startY + 16);
        // Minor jitter near seam boundary must not re-fire SNAP_HOVER
        controller.mouseDragged(startX, startY + 18, 0, 0, 2);
        controller.mouseDragged(startX, startY + 17, 0, 0, -1);

        int snapHoverCount = 0;
        for (UiSoundEvent s : host.playedSounds) {
            if (s == UiSoundEvent.SNAP_HOVER) {
                snapHoverCount++;
            }
        }
        assertTrue(snapHoverCount <= 1);

        // Pulling 32px (> 24px exit radius, far less than 168px stack height) detaches cleanly
        controller.mouseDragged(startX, startY + 32, 0, 0, 15);
        controller.mouseReleased(startX, startY + 32, 0);

        assertEquals(0, main.getBody().size());
        assertEquals(1, controller.getDocument().getFloatingStacks().size());
        assertEquals(8, controller.getDocument().getFloatingStacks().get(0).getBlocks().size());
    }

    @Test
    void emptyOnThreadDraggedOverFloatingStackTopAttachesAndMerges() {
        MockEditorHost host = new MockEditorHost();
        BlockEditorController controller = new BlockEditorController(host);
        EditorThread emptyHat = controller.getDocument().getThreads().get(0);
        emptyHat.setX(100);
        emptyHat.setY(40);
        assertTrue(emptyHat.getBody().isEmpty());

        FloatingStack fs = new FloatingStack(100, 200);
        EditorBlock b1 = new EditorBlock("fs1", BlockOp.WAIT_TICKS);
        b1.setTicksExpr(EditorExpr.number(10.0));
        EditorBlock b2 = new EditorBlock("fs2", BlockOp.CONTINUE);
        fs.getBlocks().add(b1);
        fs.getBlocks().add(b2);
        controller.getDocument().getFloatingStacks().add(fs);

        MockRenderContext rc = new MockRenderContext();
        controller.render(rc, 1000, 600, 900, 500);
        int canvasLeft = controller.getCanvasLeft();
        Rect hatHdr = controller.getLastLayout().threads.get(0).hatHeaderBounds;
        int dragStartX = canvasLeft + hatHdr.x + 8;
        int dragStartY = hatHdr.centerY();

        // Hat bottom is initially at y = 40 + 6 + 21 = 67; target stack top is y = 200 -> dy = 133
        int dy = 200 - (40 + BlockLayoutEngine.HAT_CAP_HEIGHT + BlockLayoutEngine.HAT_HEADER_HEIGHT);
        controller.mouseClicked(dragStartX, dragStartY, 0);
        controller.mouseDragged(dragStartX, dragStartY + dy, 0, 0, dy);
        controller.render(rc, 1000, 600, dragStartX, dragStartY + dy);
        controller.mouseReleased(dragStartX, dragStartY + dy, 0);

        assertEquals(2, emptyHat.getBody().size());
        assertEquals(BlockOp.WAIT_TICKS, emptyHat.getBody().get(0).getOp());
        assertEquals(BlockOp.CONTINUE, emptyHat.getBody().get(1).getOp());
        assertTrue(controller.getDocument().getFloatingStacks().isEmpty());
    }

    @Test
    void duplicateButtonsSitLeftOfSelectedBlock() {
        MockEditorHost host = new MockEditorHost();
        BlockEditorController controller = new BlockEditorController(host);
        controller.getDocument().getThreads().get(0).setX(80);
        EditorBlock whileBlock = new EditorBlock("w1", BlockOp.WHILE);
        whileBlock.setCondition(EditorExpr.bool(true));
        controller.getDocument().getThreads().get(0).getBody().add(whileBlock);

        MockRenderContext rc = new MockRenderContext();
        controller.render(rc, 1000, 600, 900, 500);
        int canvasLeft = controller.getCanvasLeft();
        Rect whileHdr = controller.getLastLayout().threads.get(0).blocks.get(0).headerBounds;

        controller.mouseClicked(canvasLeft + whileHdr.x + 12, whileHdr.centerY(), 0);
        controller.mouseReleased(canvasLeft + whileHdr.x + 12, whileHdr.centerY(), 0);
        controller.render(rc, 1000, 600, 900, 500);

        Rect singleBtn = controller.getDupSingleButtonRect();
        Rect stackBtn = controller.getDupStackButtonRect();
        assertTrue(singleBtn.w > 0 && stackBtn.w > 0);
        assertTrue(singleBtn.right() <= canvasLeft + whileHdr.x);
        assertTrue(stackBtn.right() <= canvasLeft + whileHdr.x);
        assertTrue(singleBtn.x < stackBtn.x);
    }

    @Test
    void stringLiteralRendersWithoutSurroundingDoubleQuotes() {
        MockEditorHost host = new MockEditorHost();
        BlockEditorController controller = new BlockEditorController(host);
        FloatingExpr strFe = new FloatingExpr(240, 180, EditorExpr.string("i am a man of human"));
        controller.getDocument().getFloatingExprs().add(strFe);

        MockRenderContext rc = new MockRenderContext();
        controller.render(rc, 1000, 600, 900, 500);

        assertTrue(rc.drawnTexts.contains("i am a man of human"));
        assertFalse(rc.drawnTexts.contains("\"i am a man of human\""));
    }

    @Test
    void singleClickPlacesCursorByClickPositionAndDoubleClickSelectsAll() {
        MockEditorHost host = new MockEditorHost();
        BlockEditorController controller = new BlockEditorController(host);
        FloatingExpr strFe = new FloatingExpr(240, 180, EditorExpr.string("abcd"));
        controller.getDocument().getFloatingExprs().add(strFe);

        MockRenderContext rc = new MockRenderContext();
        controller.render(rc, 1000, 600, 900, 500);
        int canvasLeft = controller.getCanvasLeft();
        Rect bounds = controller.getLastLayout().floatingExprs.get(0).exprLayout.bounds;

        // Click near left side of "abcd" -> cursor placed at 0, typing 'X' produces "Xabcd"
        int leftClickX = canvasLeft + bounds.x + 2;
        controller.mouseClicked(leftClickX, bounds.centerY(), 0);
        controller.mouseReleased(leftClickX, bounds.centerY(), 0);
        assertTrue(controller.getInlineEditor().isActive());
        assertFalse(controller.getInlineEditor().isSelectAllPending());
        assertEquals(0, controller.getInlineEditor().getCursor());
        controller.charTyped('X');
        assertEquals("Xabcd", controller.getInlineEditor().getText());
        controller.keyPressed(UiKeyCodes.KEY_ENTER, 0);
        assertEquals("Xabcd", strFe.getExpr().getStringValue());
    }

    @Test
    void lowZoomScalesSnapRadiusAndTrashOverlayOnlyAppearsNearLeftEdge() {
        MockEditorHost host = new MockEditorHost();
        BlockEditorController controller = new BlockEditorController(host);
        EditorThread main = controller.getDocument().getThreads().get(0);
        main.setX(200);
        main.setY(80);
        EditorBlock first = new EditorBlock("b1", BlockOp.WAIT_TICKS);
        first.setTicksExpr(EditorExpr.number(5));
        main.getBody().add(first);

        FloatingStack floating = new FloatingStack(200, 260);
        EditorBlock b2 = new EditorBlock("b2", BlockOp.WAIT_TICKS);
        b2.setTicksExpr(EditorExpr.number(5.0));
        floating.getBlocks().add(b2);
        controller.getDocument().getFloatingStacks().add(floating);

        controller.getViewport().setZoom(0.40f);
        MockRenderContext rc = new MockRenderContext();
        controller.render(rc, 1000, 600, 900, 500);

        int canvasLeft = controller.getCanvasLeft();
        Rect b2Hdr = controller.getLastLayout().floatingStacks.get(0).blocks.get(0).headerBounds;
        int startScreenX = (int) Math.round(controller.getViewport().worldToScreenX(b2Hdr.x + 10, canvasLeft));
        int startScreenY = (int) Math.round(controller.getViewport().worldToScreenY(b2Hdr.centerY(), 0));

        // 1. Dragging in middle of canvas does NOT pop out red trash overlay
        controller.mouseClicked(startScreenX, startScreenY, 0);
        controller.mouseDragged(700, 300, 0, 700 - startScreenX, 300 - startScreenY);
        rc.resetCounts();
        controller.render(rc, 1000, 600, 700, 300);
        assertFalse(rc.drawnTexts.contains("拖到此处删除"));

        // 2. Dragging near left edge shows trash overlay
        controller.mouseDragged(canvasLeft + 30, 300, 0, canvasLeft + 30 - 700, 0);
        rc.resetCounts();
        controller.render(rc, 1000, 600, canvasLeft + 30, 300);
        assertTrue(rc.drawnTexts.contains("拖到此处删除"));

        // 3. At 0.40x zoom, dropping 35px world below first block's bottom snaps into main thread
        Rect firstHdr = controller.getLastLayout().threads.get(0).blocks.get(0).headerBounds;
        int dropWorldY = firstHdr.bottom() + 35;
        double dropScreenX = controller.getViewport().worldToScreenX(firstHdr.x + 20, canvasLeft);
        double dropScreenY = controller.getViewport().worldToScreenY(dropWorldY, 0);
        controller.mouseDragged(dropScreenX, dropScreenY, 0, dropScreenX - (canvasLeft + 30), dropScreenY - 300);
        controller.mouseReleased(dropScreenX, dropScreenY, 0);

        assertEquals(2, main.getBody().size());
        assertEquals(BlockOp.WAIT_TICKS, main.getBody().get(1).getOp());
    }

    @Test
    void validationBannerCentersAcrossFullScreenWidth() {
        MockEditorHost host = new MockEditorHost();
        BlockEditorController controller = new BlockEditorController(host);
        FloatingExpr numFe = new FloatingExpr(240, 180, EditorExpr.number(14));
        controller.getDocument().getFloatingExprs().add(numFe);

        final List<int[]> bannerRects = new ArrayList<int[]>();
        final int[] warnTextX = new int[]{-1};
        IRenderContext spyRc = new IRenderContext() {
            @Override
            public void fillRect(int x, int y, int w, int h, int argb) {
                if (argb == 0xE6DC2626) {
                    bannerRects.add(new int[]{x, y, w, h});
                }
            }

            @Override public void drawBorder(int x, int y, int w, int h, int argb, int thickness) {}
            @Override public void drawLine(int x1, int y1, int x2, int y2, int argb) {}
            @Override
            public void drawText(String text, int x, int y, int argb, boolean shadow) {
                if ("请输入合法数字".equals(text)) {
                    warnTextX[0] = x;
                }
            }
            @Override public int measureTextWidth(String text) { return text == null ? 0 : text.length() * 6; }
            @Override public int getFontHeight() { return 9; }
            @Override public void enableScissor(int x, int y, int w, int h) {}
            @Override public void disableScissor() {}
            @Override public void pushMatrix() {}
            @Override public void popMatrix() {}
            @Override public void translate(float x, float y) {}
            @Override public void scale(float sx, float sy) {}
        };

        controller.render(spyRc, 1000, 600, 900, 500);
        int canvasLeft = controller.getCanvasLeft();
        Rect bounds = controller.getLastLayout().floatingExprs.get(0).exprLayout.bounds;
        controller.mouseClicked(canvasLeft + bounds.centerX(), bounds.centerY(), 0);
        controller.mouseReleased(canvasLeft + bounds.centerX(), bounds.centerY(), 0);
        controller.charTyped('a'); // invalid number
        controller.render(spyRc, 1000, 600, 900, 500);

        assertFalse(bannerRects.isEmpty());
        int[] br = bannerRects.get(bannerRects.size() - 1);
        int expectedX = (1000 - br[2]) / 2;
        assertEquals(expectedX, br[0]);
        assertEquals(expectedX + 9, warnTextX[0]);
    }

    @Test
    void clickingOnPriorityAndShortInlineSlotsPreservesChipWidth() {
        MockEditorHost host = new MockEditorHost();
        BlockEditorController controller = new BlockEditorController(host);
        EditorThread main = controller.getDocument().getThreads().get(0);
        main.setX(220);
        main.setY(60);

        FloatingExpr strFe = new FloatingExpr(220, 140, EditorExpr.string("s"));
        FloatingExpr varFe = new FloatingExpr(220, 190, EditorExpr.getVar("x"));
        EditorExpr addExpr = new EditorExpr(ExprOp.ADD);
        addExpr.setRight(EditorExpr.number(1));
        FloatingExpr addFe = new FloatingExpr(220, 240, addExpr);
        controller.getDocument().getFloatingExprs().add(strFe);
        controller.getDocument().getFloatingExprs().add(varFe);
        controller.getDocument().getFloatingExprs().add(addFe);

        MockRenderContext rc = new MockRenderContext();
        controller.render(rc, 1000, 600, 900, 500);
        int canvasLeft = controller.getCanvasLeft();

        // 1. Thread On priority slot ("0") keeps exact chip and header width on click
        BlockLayoutEngine.ThreadLayout tlIdle = controller.getLastLayout().threads.get(0);
        ParamSlot priorityIdle = null;
        for (ParamSlot s : tlIdle.paramSlots) {
            if (s.getKind() == ParamSlot.ParamKind.NUMBER) {
                priorityIdle = s;
                break;
            }
        }
        assertNotNull(priorityIdle);
        assertEquals("0", priorityIdle.getTextValue());
        int idlePriorityW = priorityIdle.getBounds().w;
        int idleHeaderW = tlIdle.hatHeaderBounds.w;
        assertEquals(26, idlePriorityW);

        controller.mouseClicked(canvasLeft + priorityIdle.getBounds().centerX(),
                priorityIdle.getBounds().centerY(), 0);
        controller.mouseReleased(canvasLeft + priorityIdle.getBounds().centerX(),
                priorityIdle.getBounds().centerY(), 0);
        controller.render(rc, 1000, 600, 900, 500);

        assertTrue(controller.getInlineEditor().isActive());
        BlockLayoutEngine.ThreadLayout tlEditing = controller.getLastLayout().threads.get(0);
        assertEquals(idlePriorityW, controller.getLastLayout().liveEditBounds.w);
        assertEquals(idleHeaderW, tlEditing.hatHeaderBounds.w);

        controller.charTyped('9');
        controller.charTyped('9');
        controller.render(rc, 1000, 600, 900, 500);
        assertTrue(controller.getLastLayout().liveEditBounds.w >= idlePriorityW);
        controller.keyPressed(UiKeyCodes.KEY_ENTER, 0);

        // 2. Short CONST_STRING ("s") preserves width on click
        controller.render(rc, 1000, 600, 900, 500);
        Rect strIdleBounds = controller.getLastLayout().floatingExprs.get(0).exprLayout.bounds;
        controller.mouseClicked(canvasLeft + strIdleBounds.centerX(), strIdleBounds.centerY(), 0);
        controller.mouseReleased(canvasLeft + strIdleBounds.centerX(), strIdleBounds.centerY(), 0);
        controller.render(rc, 1000, 600, 900, 500);
        assertEquals(strIdleBounds.w, controller.getLastLayout().liveEditBounds.w);
        controller.keyPressed(UiKeyCodes.KEY_ENTER, 0);

        // 3. Short GET_VAR ("x") preserves width on click
        controller.render(rc, 1000, 600, 900, 500);
        Rect varIdleBounds = controller.getLastLayout().floatingExprs.get(1).exprLayout.bounds;
        controller.mouseClicked(canvasLeft + varIdleBounds.centerX(), varIdleBounds.centerY(), 0);
        controller.mouseReleased(canvasLeft + varIdleBounds.centerX(), varIdleBounds.centerY(), 0);
        controller.render(rc, 1000, 600, 900, 500);
        assertEquals(varIdleBounds.w, controller.getLastLayout().liveEditBounds.w);
        controller.keyPressed(UiKeyCodes.KEY_ENTER, 0);

        // 4. Empty capsule socket in ADD preserves width on click
        controller.render(rc, 1000, 600, 900, 500);
        Rect emptySocketIdle = controller.getLastLayout().floatingExprs.get(2)
                .exprLayout.childExprs.get(0).bounds;
        controller.mouseClicked(canvasLeft + emptySocketIdle.centerX(), emptySocketIdle.centerY(), 0);
        controller.mouseReleased(canvasLeft + emptySocketIdle.centerX(), emptySocketIdle.centerY(), 0);
        controller.render(rc, 1000, 600, 900, 500);
        assertEquals(emptySocketIdle.w, controller.getLastLayout().liveEditBounds.w);
        controller.keyPressed(UiKeyCodes.KEY_ESCAPE, 0);
    }

    @Test
    void tooltipCardAdvancesLayerAndInsetsBackdropInsideBorder() {
        MockEditorHost host = new MockEditorHost();
        BlockEditorController controller = new BlockEditorController(host);

        final List<String> ops = new ArrayList<String>();
        final int[] backdropRect = new int[4];
        final int[] borderRect = new int[4];
        final int[] backdropLayer = new int[]{-1};
        final int[] borderLayer = new int[]{-1};
        final boolean[] sawDivTitle = new boolean[]{false};
        final int[] currentLayer = new int[]{0};

        IRenderContext spyRc = new IRenderContext() {
            @Override
            public void fillRect(int x, int y, int w, int h, int argb) {
                if (argb == 0xF210141A) {
                    backdropRect[0] = x;
                    backdropRect[1] = y;
                    backdropRect[2] = w;
                    backdropRect[3] = h;
                    backdropLayer[0] = currentLayer[0];
                    ops.add("backdrop");
                }
            }

            @Override
            public void drawBorder(int x, int y, int w, int h, int argb, int thickness) {
                if (argb == 0xFF00A8E8 && thickness == 1) {
                    borderRect[0] = x;
                    borderRect[1] = y;
                    borderRect[2] = w;
                    borderRect[3] = h;
                    borderLayer[0] = currentLayer[0];
                    ops.add("border");
                }
            }

            @Override
            public void drawLine(int x1, int y1, int x2, int y2, int argb) {}

            @Override
            public void drawText(String text, int x, int y, int argb, boolean shadow) {
                if ("除法运算".equals(text)) {
                    sawDivTitle[0] = true;
                }
            }

            @Override public int measureTextWidth(String text) { return text == null ? 0 : text.length() * 6; }
            @Override public int getFontHeight() { return 9; }
            @Override public void enableScissor(int x, int y, int w, int h) {}
            @Override public void disableScissor() {}
            @Override public void pushMatrix() {}
            @Override public void popMatrix() {}
            @Override public void translate(float x, float y) {}
            @Override public void scale(float sx, float sy) {}

            @Override
            public void nextLayer() {
                currentLayer[0]++;
                ops.add("nextLayer");
            }
        };

        // Click OPERATORS rail tab (index 2: ry = 4 + 26 * 2 = 56)
        controller.render(spyRc, 1000, 600, 900, 500);
        Rect opRect = controller.getRailTabRect(BlockEditorController.RailTab.OPERATORS);
        controller.mouseClicked(opRect.centerX(), opRect.centerY(), 0);
        controller.mouseReleased(opRect.centerX(), opRect.centerY(), 0);

        // Scan down the drawer to hover over "除法运算"
        int probeX = BlockEditorController.RAIL_WIDTH + 24;
        for (int probeY = 40; probeY < 400; probeY += 6) {
            ops.clear();
            currentLayer[0] = 0;
            backdropLayer[0] = -1;
            borderLayer[0] = -1;
            sawDivTitle[0] = false;
            controller.render(spyRc, 1000, 600, probeX, probeY);
            if (sawDivTitle[0]) {
                break;
            }
        }

        assertTrue(sawDivTitle[0]);
        assertTrue(backdropLayer[0] >= 1);
        assertTrue(borderLayer[0] > backdropLayer[0]);
        assertEquals(borderRect[0] + 1, backdropRect[0]);
        assertEquals(borderRect[1] + 1, backdropRect[1]);
        assertEquals(borderRect[2] - 2, backdropRect[2]);
        assertEquals(borderRect[3] - 2, backdropRect[3]);
    }

    @Test
    void aggregatedInformationEntriesUseDropdownsAndSpecHeights() {
        ToolboxPalette palette = new ToolboxPalette();
        palette.setSelectedCategory(ToolboxPalette.Category.INFORMATION);
        List<ToolboxPalette.PaletteEntry> info = palette.getEntriesForSelectedCategory();
        assertEquals(19, info.size());

        BlockLayoutEngine engine = new BlockLayoutEngine();
        MockRenderContext rc = new MockRenderContext();
        for (ToolboxPalette.PaletteEntry entry : info) {
            EditorExpr proto = entry.instantiateExpr();
            assertNotNull(proto);
            BlockLayoutEngine.ExprLayout el = engine.layoutPrototypeExpr(proto, 0, 0, rc);
            int expectedH = (proto.getOp() == ExprOp.INFO_BLOCK_AT || proto.getOp() == ExprOp.INFO_BLOCK_STATE)
                    ? 23
                    : (proto.getOp() == ExprOp.INFO_BARITONE_RUNNING ? 15 : 19);
            assertEquals(expectedH, el.bounds.h, "Entry " + entry.getLabel() + " should follow Scheme A height");
            if (proto.getOp() == ExprOp.INFO_HAS_EFFECT || proto.getOp() == ExprOp.INFO_BARITONE_RUNNING) {
                assertEquals(ParamSlot.SlotShape.DIAMOND, el.shape);
            } else if (proto.getOp() == ExprOp.IS_KEY_DOWN) {
                assertEquals(ParamSlot.SlotShape.DIAMOND, el.shape);
                boolean hasKeyCapture = false;
                for (ParamSlot s : el.ownSlots) {
                    if (s.getKind() == ParamSlot.ParamKind.KEY_CAPTURE) {
                        hasKeyCapture = true;
                        assertEquals(15, s.getBounds().h);
                        assertEquals(el.bounds.y + (el.bounds.h - 15) / 2, s.getBounds().y);
                    }
                }
                assertTrue(hasKeyCapture, "Expected KEY_CAPTURE slot in " + entry.getLabel());
            } else {
                boolean hasDropdown = false;
                for (ParamSlot s : el.ownSlots) {
                    if (s.getKind() == ParamSlot.ParamKind.DROPDOWN) {
                        hasDropdown = true;
                        assertEquals(15, s.getBounds().h);
                        assertEquals(el.bounds.y + (el.bounds.h - 15) / 2, s.getBounds().y);
                    }
                }
                assertTrue(hasDropdown, "Expected DROPDOWN slot in " + entry.getLabel());
            }
        }
    }

    @Test
    void dropdownPopupScrollKeyboardUndoAndLayeringWorkCleanly() {
        MockEditorHost host = new MockEditorHost();
        BlockEditorController controller = new BlockEditorController(host);

        EditorExpr playerExpr = new EditorExpr(ExprOp.INFO_PLAYER);
        playerExpr.setInfoProp("HEALTH");
        controller.getDocument().getFloatingExprs().add(new FloatingExpr(240, 120, playerExpr));

        final int[] menuBackdropLayer = new int[]{-1};
        final int[] menuBorderLayer = new int[]{-1};
        final int[] menuBackdropRect = new int[4];
        final int[] menuBorderRect = new int[4];
        final int[] layer = new int[]{0};

        IRenderContext spyRc = new IRenderContext() {
            @Override
            public void fillRect(int x, int y, int w, int h, int argb) {
                if (argb == 0xFF1E2228 && w >= 30 && h >= 40) {
                    menuBackdropLayer[0] = layer[0];
                    menuBackdropRect[0] = x;
                    menuBackdropRect[1] = y;
                    menuBackdropRect[2] = w;
                    menuBackdropRect[3] = h;
                }
            }
            @Override
            public void drawBorder(int x, int y, int w, int h, int argb, int thickness) {
                if (argb == 0xFF3B424D && thickness == 1 && w >= 30 && h >= 40) {
                    menuBorderLayer[0] = layer[0];
                    menuBorderRect[0] = x;
                    menuBorderRect[1] = y;
                    menuBorderRect[2] = w;
                    menuBorderRect[3] = h;
                }
            }
            @Override public void drawLine(int x1, int y1, int x2, int y2, int argb) {}
            @Override public void drawText(String text, int x, int y, int argb, boolean shadow) {}
            @Override public int measureTextWidth(String text) { return text == null ? 0 : text.length() * 6; }
            @Override public int getFontHeight() { return 9; }
            @Override public void enableScissor(int x, int y, int w, int h) {}
            @Override public void disableScissor() {}
            @Override public void pushMatrix() {}
            @Override public void popMatrix() {}
            @Override public void translate(float x, float y) {}
            @Override public void scale(float sx, float sy) {}
            @Override public void nextLayer() { layer[0]++; }
        };

        controller.render(spyRc, 1000, 600, 900, 500);
        int canvasLeft = controller.getCanvasLeft();
        ParamSlot trigger = controller.getLastLayout().floatingExprs.get(0).exprLayout.ownSlots.get(0);
        assertEquals(ParamSlot.ParamKind.DROPDOWN, trigger.getKind());

        // 1. Click trigger opens dropdown popup
        host.playedSounds.clear();
        controller.mouseClicked(canvasLeft + trigger.getBounds().centerX(), trigger.getBounds().centerY(), 0);
        controller.mouseReleased(canvasLeft + trigger.getBounds().centerX(), trigger.getBounds().centerY(), 0);
        assertTrue(controller.isDropdownOpen());
        assertTrue(host.playedSounds.contains(UiSoundEvent.BUTTON_CLICK));

        // 2. Render popup and verify nextLayer + 1px inset backdrop + max 6 visible rows (96px)
        layer[0] = 0;
        menuBackdropLayer[0] = -1;
        menuBorderLayer[0] = -1;
        controller.render(spyRc, 1000, 600, 900, 500);
        Rect mr = controller.getDropdownMenuRect();
        assertEquals(96, mr.h);
        assertTrue(menuBackdropLayer[0] >= 1);
        assertTrue(menuBorderLayer[0] > menuBackdropLayer[0]);
        assertEquals(menuBorderRect[0] + 1, menuBackdropRect[0]);
        assertEquals(menuBorderRect[1] + 1, menuBackdropRect[1]);
        assertEquals(menuBorderRect[2] - 2, menuBackdropRect[2]);
        assertEquals(menuBorderRect[3] - 2, menuBackdropRect[3]);

        // 3. Scrolling inside dropdown updates scroll without zooming canvas
        float zoomBefore = controller.getViewport().getZoom();
        controller.mouseScrolled(mr.centerX(), mr.centerY(), -1.0);
        assertEquals(1, controller.getActiveDropdownScroll());
        assertEquals(zoomBefore, controller.getViewport().getZoom(), 1e-5f);

        // 4. Keyboard Down + Enter selects MAX_HEALTH and pushes Undo snapshot
        controller.keyPressed(UiKeyCodes.KEY_DOWN, 0);
        controller.keyPressed(UiKeyCodes.KEY_ENTER, 0);
        assertFalse(controller.isDropdownOpen());
        assertEquals("MAX_HEALTH", playerExpr.getInfoProp());
        controller.performUndo();
        assertEquals("HEALTH", controller.getDocument().getFloatingExprs().get(0).getExpr().getInfoProp());

        // 5. Clicking outside closes dropdown without panning canvas
        controller.render(spyRc, 1000, 600, 900, 500);
        trigger = controller.getLastLayout().floatingExprs.get(0).exprLayout.ownSlots.get(0);
        controller.mouseClicked(canvasLeft + trigger.getBounds().centerX(), trigger.getBounds().centerY(), 0);
        assertTrue(controller.isDropdownOpen());
        double panXBefore = controller.getViewport().getPanX();
        controller.mouseClicked(950, 550, 0);
        controller.mouseDragged(900, 550, 0, -50, 0);
        assertFalse(controller.isDropdownOpen());
        assertEquals(panXBefore, controller.getViewport().getPanX(), 1e-5);
    }

    @Test
    void slotAndItemInformationExprsAcceptNestedVariableExprs() {
        MockEditorHost host = new MockEditorHost();
        BlockEditorController controller = new BlockEditorController(host);

        EditorExpr slotExpr = new EditorExpr(ExprOp.INFO_SLOT);
        slotExpr.setIndexExpr(EditorExpr.number(0));
        slotExpr.setInfoProp("ITEM_ID");

        EditorExpr itemExpr = new EditorExpr(ExprOp.INFO_ITEM);
        itemExpr.setItemIdExpr(EditorExpr.string("minecraft:torch"));
        itemExpr.setInfoProp("COOLDOWN");

        FloatingExpr slotFe = new FloatingExpr(240, 120, slotExpr);
        FloatingExpr itemFe = new FloatingExpr(240, 180, itemExpr);
        FloatingExpr varIFe = new FloatingExpr(420, 120, EditorExpr.getVar("i"));
        FloatingExpr varItemFe = new FloatingExpr(420, 180, EditorExpr.getVar("itemName"));
        controller.getDocument().getFloatingExprs().add(slotFe);
        controller.getDocument().getFloatingExprs().add(itemFe);
        controller.getDocument().getFloatingExprs().add(varIFe);
        controller.getDocument().getFloatingExprs().add(varItemFe);

        MockRenderContext rc = new MockRenderContext();
        controller.render(rc, 1000, 600, 900, 500);
        int canvasLeft = controller.getCanvasLeft();

        // Drag GET_VAR("i") into INFO_SLOT.indexExpr
        Rect varIBounds = controller.getLastLayout().floatingExprs.get(2).exprLayout.bounds;
        Rect slotChildBounds = controller.getLastLayout().floatingExprs.get(0).exprLayout.childExprs.get(0).bounds;
        controller.mouseClicked(canvasLeft + varIBounds.centerX(), varIBounds.centerY(), 0);
        controller.mouseDragged(canvasLeft + slotChildBounds.centerX(), slotChildBounds.centerY(), 0,
                slotChildBounds.centerX() - varIBounds.centerX(), slotChildBounds.centerY() - varIBounds.centerY());
        controller.mouseReleased(canvasLeft + slotChildBounds.centerX(), slotChildBounds.centerY(), 0);
        assertEquals(ExprOp.GET_VAR, slotExpr.getIndexExpr().getOp());
        assertEquals("i", slotExpr.getIndexExpr().getName());

        // Drag GET_VAR("itemName") into INFO_ITEM.itemIdExpr
        controller.render(rc, 1000, 600, 900, 500);
        Rect varItemBounds = controller.getLastLayout().floatingExprs.get(2).exprLayout.bounds;
        Rect itemChildBounds = controller.getLastLayout().floatingExprs.get(1).exprLayout.childExprs.get(0).bounds;
        controller.mouseClicked(canvasLeft + varItemBounds.centerX(), varItemBounds.centerY(), 0);
        controller.mouseDragged(canvasLeft + itemChildBounds.centerX(), itemChildBounds.centerY(), 0,
                itemChildBounds.centerX() - varItemBounds.centerX(), itemChildBounds.centerY() - varItemBounds.centerY());
        controller.mouseReleased(canvasLeft + itemChildBounds.centerX(), itemChildBounds.centerY(), 0);
        assertEquals(ExprOp.GET_VAR, itemExpr.getItemIdExpr().getOp());
        assertEquals("itemName", itemExpr.getItemIdExpr().getName());

        // Clean layout & IR round-trip
        controller.render(rc, 1000, 600, 900, 500);
        EditorBlock b1 = new EditorBlock("b_slot", BlockOp.SET_VAR);
        b1.setVarName("s");
        b1.setValueExpr(slotExpr.deepCopy());
        EditorBlock b2 = new EditorBlock("b_item", BlockOp.SET_VAR);
        b2.setVarName("cd");
        b2.setValueExpr(itemExpr.deepCopy());
        controller.getDocument().getThreads().get(0).getBody().add(b1);
        controller.getDocument().getThreads().get(0).getBody().add(b2);

        String json = IrSerializer.serialize(controller.getDocument().toScriptIr());
        ScriptIr roundTripped = IrParser.parse(json);
        assertEquals(ExprOp.GET_VAR, roundTripped.getThreads().get(0).getBody().get(0).getValueExpr().getIndexExpr().getOp());
        assertEquals("i", roundTripped.getThreads().get(0).getBody().get(0).getValueExpr().getIndexExpr().getName());
        assertEquals(ExprOp.GET_VAR, roundTripped.getThreads().get(0).getBody().get(1).getValueExpr().getItemIdExpr().getOp());
        assertEquals("itemName", roundTripped.getThreads().get(0).getBody().get(1).getValueExpr().getItemIdExpr().getName());
    }

    @Test
    void capsuleEndingWithDropdownGetsSchemeBRightPaddingAndPopupMatchesCanvasZoom() {
        BlockLayoutEngine engine = new BlockLayoutEngine();
        MockRenderContext rc = new MockRenderContext();

        EditorExpr playerExpr = new EditorExpr(ExprOp.INFO_PLAYER);
        playerExpr.setInfoProp("HEALTH");
        BlockLayoutEngine.ExprLayout playerLayout = engine.layoutPrototypeExpr(playerExpr, 0, 0, rc);
        assertEquals(19, playerLayout.bounds.h);
        ParamSlot playerDd = playerLayout.ownSlots.get(0);
        assertEquals(10, playerLayout.bounds.right() - playerDd.getBounds().right());

        EditorExpr blockAtExpr = new EditorExpr(ExprOp.INFO_BLOCK_AT);
        EditorExpr vec = new EditorExpr(ExprOp.CONST_VEC3);
        vec.setXExpr(EditorExpr.number(0));
        vec.setYExpr(EditorExpr.number(0));
        vec.setZExpr(EditorExpr.number(0));
        blockAtExpr.setLeft(vec);
        blockAtExpr.setInfoProp("BLOCK_ID");
        BlockLayoutEngine.ExprLayout blockAtLayout = engine.layoutPrototypeExpr(blockAtExpr, 0, 0, rc);
        assertEquals(23, blockAtLayout.bounds.h);
        ParamSlot blockAtDd = null;
        for (ParamSlot s : blockAtLayout.ownSlots) {
            if (s.getKind() == ParamSlot.ParamKind.DROPDOWN) {
                blockAtDd = s;
                break;
            }
        }
        assertNotNull(blockAtDd);
        assertEquals(12, blockAtLayout.bounds.right() - blockAtDd.getBounds().right());

        // INFO_TARGET ends with a round distance capsule, not a dropdown -> keeps standard 7px padding
        EditorExpr targetExpr = new EditorExpr(ExprOp.INFO_TARGET);
        targetExpr.setInfoProp("BLOCK_ID");
        targetExpr.setMaxDistanceExpr(EditorExpr.number(5));
        BlockLayoutEngine.ExprLayout targetLayout = engine.layoutPrototypeExpr(targetExpr, 0, 0, rc);
        BlockLayoutEngine.ExprLayout distChild = targetLayout.childExprs.get(0);
        assertEquals(7, targetLayout.bounds.right() - distChild.bounds.right());

        // Popup scales 1:1 with viewport zoom (2.0x) and widths to longest option + scrollbar
        MockEditorHost host = new MockEditorHost();
        BlockEditorController controller = new BlockEditorController(host);
        controller.getDocument().getFloatingExprs().add(new FloatingExpr(100, 80, playerExpr));
        controller.getViewport().setZoom(2.0f);

        final List<Float> recordedScales = new ArrayList<Float>();
        final int[] popupLayer = new int[]{0};
        final int[] popupBackdropLayer = new int[]{-1};
        final int[] popupBorderLayer = new int[]{-1};
        final float[] popupScaleUsed = new float[]{-1f};
        final float[] activeScale = new float[]{1.0f};
        IRenderContext spyRc = new IRenderContext() {
            @Override
            public void fillRect(int x, int y, int w, int h, int argb) {
                if (argb == 0xFF1E2228 && w >= 20 && h >= 40) {
                    popupBackdropLayer[0] = popupLayer[0];
                    popupScaleUsed[0] = activeScale[0];
                }
            }
            @Override
            public void drawBorder(int x, int y, int w, int h, int argb, int thickness) {
                if (argb == 0xFF3B424D && thickness == 1 && w >= 20 && h >= 40) {
                    popupBorderLayer[0] = popupLayer[0];
                }
            }
            @Override public void drawLine(int x1, int y1, int x2, int y2, int argb) {}
            @Override public void drawText(String text, int x, int y, int argb, boolean shadow) {}
            @Override public int measureTextWidth(String text) { return text == null ? 0 : text.length() * 6; }
            @Override public int getFontHeight() { return 9; }
            @Override public void enableScissor(int x, int y, int w, int h) {}
            @Override public void disableScissor() {}
            @Override public void pushMatrix() {}
            @Override public void popMatrix() { activeScale[0] = 1.0f; }
            @Override public void translate(float x, float y) {}
            @Override
            public void scale(float sx, float sy) {
                recordedScales.add(sx);
                activeScale[0] = sx;
            }
            @Override public void nextLayer() { popupLayer[0]++; }
        };

        controller.render(spyRc, 1000, 700, 900, 500);
        int canvasLeft = controller.getCanvasLeft();
        ParamSlot trigger = controller.getLastLayout().floatingExprs.get(0).exprLayout.ownSlots.get(0);
        double sx = controller.getViewport().worldToScreenX(trigger.getBounds().centerX(), canvasLeft);
        double sy = controller.getViewport().worldToScreenY(trigger.getBounds().centerY(), 0);
        controller.mouseClicked(sx, sy, 0);
        controller.mouseReleased(sx, sy, 0);
        assertTrue(controller.isDropdownOpen());

        popupLayer[0] = 0;
        popupBackdropLayer[0] = -1;
        popupBorderLayer[0] = -1;
        popupScaleUsed[0] = -1f;
        recordedScales.clear();
        controller.render(spyRc, 1000, 700, 900, 500);

        assertEquals(2.0f, popupScaleUsed[0], 1e-4f);
        assertTrue(popupBackdropLayer[0] >= 1);
        assertTrue(popupBorderLayer[0] > popupBackdropLayer[0]);

        Rect mr = controller.getDropdownMenuRect();
        assertEquals(192, mr.h); // 6 rows * 16px * 2.0x zoom
        int expectedLongestLogicalW = 3 + 13 + spyRc.measureTextWidth("最大生命") + 8 + 6;
        // INFO_PLAYER options have max 4 CJK chars ("最大生命" / "吸收护盾" / "经验等级" etc.), so widest row = max(trigger.w, expectedLongestLogicalW)
        int expectedScreenW = (int) Math.round(Math.max(trigger.getBounds().w, expectedLongestLogicalW) * 2.0f);
        assertEquals(expectedScreenW, mr.w);
        assertTrue(mr.w > (int) Math.round(trigger.getBounds().w * 2.0f));

        // Click row index 2 ("ABSORPTION") at 2.0x zoom
        int clickY = mr.y + (int) Math.round((2 * 16 + 8) * 2.0f);
        controller.mouseClicked(mr.centerX(), clickY, 0);
        assertFalse(controller.isDropdownOpen());
        assertEquals("ABSORPTION", playerExpr.getInfoProp());
    }

    @Test
    void actionsPaletteHas19EntriesFollowingSchemeBAndSquareDropdownsWork() {
        MockEditorHost host = new MockEditorHost();
        BlockEditorController controller = new BlockEditorController(host);
        ToolboxPalette palette = controller.getPalette();
        palette.setSelectedCategory(ToolboxPalette.Category.ACTIONS);
        List<ToolboxPalette.PaletteEntry> entries = palette.getEntriesForSelectedCategory();
        assertEquals(23, entries.size());

        // Verify every action block obeys Scheme B (21px row height, 15px inner dropdown/key_capture controls)
        BlockLayoutEngine engine = new BlockLayoutEngine();
        MockRenderContext rc = new MockRenderContext();
        for (ToolboxPalette.PaletteEntry e : entries) {
            EditorBlock b = e.instantiateBlock();
            assertNotNull(b);
            BlockLayoutEngine.BlockLayout bl = engine.layoutPrototypeBlock(b, 0, 0, rc).get(0);
            int expectedH = (b.getOp() == BlockOp.LOOK_AT
                    || b.getOp() == BlockOp.INTERACT_BLOCK
                    || b.getOp() == BlockOp.BARITONE_GOTO) ? 25 : 21;
            assertEquals(expectedH, bl.headerBounds.h, "Action block height mismatch for: " + e.getLabel());
            for (ParamSlot s : bl.paramSlots) {
                if (s.getKind() == ParamSlot.ParamKind.DROPDOWN || s.getKind() == ParamSlot.ParamKind.KEY_CAPTURE) {
                    assertEquals(15, s.getBounds().h, "Control must be 15px tall: " + e.getLabel());
                }
            }
        }

        // Test opening and changing a square block dropdown via keyboard + undo/redo
        EditorBlock chatBlk = new EditorBlock("chat1", BlockOp.CHAT_ACTION);
        chatBlk.setActionMode("SEND_CHAT");
        chatBlk.setValueExpr(EditorExpr.string("hi"));
        controller.getDocument().getThreads().get(0).getBody().add(chatBlk);
        controller.render(rc, 1000, 600, 900, 500);

        ParamSlot chatModeDd = null;
        for (ParamSlot s : controller.getLastLayout().allParamSlots) {
            if (s.getOwnerBlock() == chatBlk && s.getKind() == ParamSlot.ParamKind.DROPDOWN) {
                chatModeDd = s;
                break;
            }
        }
        assertNotNull(chatModeDd);
        int cl = controller.getCanvasLeft();
        double sx = controller.getViewport().worldToScreenX(chatModeDd.getBounds().centerX(), cl);
        double sy = controller.getViewport().worldToScreenY(chatModeDd.getBounds().centerY(), 0);
        controller.mouseClicked(sx, sy, 0);
        controller.mouseReleased(sx, sy, 0);
        assertTrue(controller.isDropdownOpen());
        controller.keyPressed(UiKeyCodes.KEY_DOWN, 0);
        controller.keyPressed(UiKeyCodes.KEY_ENTER, 0);
        assertFalse(controller.isDropdownOpen());
        assertEquals("RUN_COMMAND", chatBlk.getActionMode());

        // Undo reverts dropdown change
        controller.performUndo();
        EditorBlock afterUndo = controller.getDocument().getThreads().get(0).getBody().get(
                controller.getDocument().getThreads().get(0).getBody().size() - 1);
        assertEquals("SEND_CHAT", afterUndo.getActionMode());
    }

    @Test
    void rawKeyCaptureRecordsChordComboEscAndCancelsOnOutsideClick() {
        MockEditorHost host = new MockEditorHost();
        BlockEditorController controller = new BlockEditorController(host);
        MockRenderContext rc = new MockRenderContext();

        EditorBlock rawBlk = new EditorBlock("rk1", BlockOp.RAW_KEY);
        rawBlk.setKeyCombo("W");
        rawBlk.setActionMode("TAP");
        controller.getDocument().getThreads().get(0).getBody().add(rawBlk);
        controller.render(rc, 1000, 600, 900, 500);

        ParamSlot capSlot = null;
        for (ParamSlot s : controller.getLastLayout().allParamSlots) {
            if (s.getOwnerBlock() == rawBlk && s.getKind() == ParamSlot.ParamKind.KEY_CAPTURE) {
                capSlot = s;
                break;
            }
        }
        assertNotNull(capSlot);
        int cl = controller.getCanvasLeft();
        double sx = controller.getViewport().worldToScreenX(capSlot.getBounds().centerX(), cl);
        double sy = controller.getViewport().worldToScreenY(capSlot.getBounds().centerY(), 0);

        // 1. Record Ctrl+M chord
        controller.mouseClicked(sx, sy, 0);
        controller.mouseReleased(sx, sy, 0);
        assertTrue(controller.isKeyCaptureActive());
        controller.keyPressed(UiKeyCodes.KEY_LEFT_CONTROL, 0);
        controller.keyPressed('M', 0);
        controller.keyReleased('M', 0);
        assertFalse(controller.isKeyCaptureActive());
        assertEquals("LCTRL+M", rawBlk.getKeyCombo());

        // 2. Capture Escape directly without closing editor
        controller.render(rc, 1000, 600, 900, 500);
        capSlot = null;
        for (ParamSlot s : controller.getLastLayout().allParamSlots) {
            if (s.getOwnerBlock() == rawBlk && s.getKind() == ParamSlot.ParamKind.KEY_CAPTURE) {
                capSlot = s;
                break;
            }
        }
        sx = controller.getViewport().worldToScreenX(capSlot.getBounds().centerX(), cl);
        sy = controller.getViewport().worldToScreenY(capSlot.getBounds().centerY(), 0);
        controller.mouseClicked(sx, sy, 0);
        controller.mouseReleased(sx, sy, 0);
        assertTrue(controller.isKeyCaptureActive());
        controller.keyPressed(UiKeyCodes.KEY_ESCAPE, 0);
        controller.keyReleased(UiKeyCodes.KEY_ESCAPE, 0);
        assertEquals("ESC", rawBlk.getKeyCombo());

        // 3. Click outside cancels without overwriting
        controller.mouseClicked(sx, sy, 0);
        controller.mouseReleased(sx, sy, 0);
        assertTrue(controller.isKeyCaptureActive());
        controller.mouseClicked(950, 550, 0);
        assertFalse(controller.isKeyCaptureActive());
        assertEquals("ESC", rawBlk.getKeyCombo());
    }

    @Test
    void baritonePaletteEntriesAreLockedGrayedOutWhenUnavailableAndUnlockWhenAvailable() {
        MockEditorHost host = new MockEditorHost();
        host.baritoneAvailable = false;
        BlockEditorController controller = new BlockEditorController(host);
        MockRenderContext rc = new MockRenderContext();
        controller.render(rc, 1000, 700, 0, 0);

        // Switch to ACTIONS tab and scroll to bottom where Baritone entries live
        Rect actionsRail = controller.getRailTabRect(BlockEditorController.RailTab.ACTIONS);
        controller.mouseClicked(actionsRail.centerX(), actionsRail.centerY(), 0);
        controller.mouseReleased(actionsRail.centerX(), actionsRail.centerY(), 0);
        controller.render(rc, 1000, 700, 0, 0);
        controller.mouseScrolled(120, 300, -30);
        controller.render(rc, 1000, 700, 0, 0);

        int bTaskIdx = findPaletteEntryIndex(controller, "baritone task");
        assertTrue(bTaskIdx >= 0);
        Rect bTaskRect = controller.getPaletteEntryRect(bTaskIdx);
        assertNotNull(bTaskRect);

        // Hover shows unlock requirement in tooltip
        controller.render(rc, 1000, 700, bTaskRect.centerX(), bTaskRect.centerY());
        assertTrue(controller.getHoveredTooltipDescription().contains("Baritone"));

        // Drag attempt while unavailable is blocked with ERROR_BEEP
        int stacksBefore = controller.getDocument().getFloatingStacks().size();
        host.playedSounds.clear();
        controller.mouseClicked(bTaskRect.centerX(), bTaskRect.centerY(), 0);
        controller.mouseDragged(650, 350, 0, 650 - bTaskRect.centerX(), 350 - bTaskRect.centerY());
        controller.mouseReleased(650, 350, 0);
        assertEquals(stacksBefore, controller.getDocument().getFloatingStacks().size());
        assertTrue(host.playedSounds.contains(UiSoundEvent.ERROR_BEEP));

        // When Baritone becomes available, dragging succeeds
        host.baritoneAvailable = true;
        controller.render(rc, 1000, 700, 0, 0);
        bTaskRect = controller.getPaletteEntryRect(bTaskIdx);
        controller.mouseClicked(bTaskRect.centerX(), bTaskRect.centerY(), 0);
        controller.mouseDragged(650, 350, 0, 650 - bTaskRect.centerX(), 350 - bTaskRect.centerY());
        controller.mouseReleased(650, 350, 0);
        assertEquals(stacksBefore + 1, controller.getDocument().getFloatingStacks().size());
        assertEquals(BlockOp.BARITONE_TASK, controller.getDocument().getFloatingStacks().get(stacksBefore).getBlocks().get(0).getOp());
    }

    @Test
    void escOpensExitConfirmDialogWithSaveDiscardCancelOptions() {
        MockEditorHost host = new MockEditorHost();
        BlockEditorController controller = new BlockEditorController(host);
        MockRenderContext rc = new MockRenderContext();
        controller.render(rc, 1000, 600, 500, 300);

        // 0. Unmodified document closes directly on ESC without prompting
        assertFalse(controller.hasUnsavedChanges());
        controller.keyPressed(UiKeyCodes.KEY_ESCAPE, 0);
        assertTrue(host.closed);
        assertFalse(controller.isExitConfirmDialogOpen());

        // Make a modification so the document becomes dirty
        host.closed = false;
        controller.getUndoRedo().pushSnapshot(controller.getDocument());
        controller.getDocument().getThreads().get(0).setPriority(3);
        assertTrue(controller.hasUnsavedChanges());
        controller.render(rc, 1000, 600, 500, 300);

        // 1. Pressing ESC when dirty and no popup is open opens the exit confirm dialog
        controller.keyPressed(UiKeyCodes.KEY_ESCAPE, 0);
        assertFalse(host.closed);
        assertTrue(controller.isExitConfirmDialogOpen());
        rc.resetCounts();
        controller.render(rc, 1000, 600, 500, 300);
        assertTrue(rc.drawnTexts.contains("保存"));
        assertTrue(rc.drawnTexts.contains("不保存"));
        assertTrue(rc.drawnTexts.contains("取消"));

        // 2. Pressing ESC again dismisses the dialog without closing editor
        controller.keyPressed(UiKeyCodes.KEY_ESCAPE, 0);
        assertFalse(controller.isExitConfirmDialogOpen());
        assertFalse(host.closed);

        // 3. Clicking "取消" dismisses without saving or closing
        controller.keyPressed(UiKeyCodes.KEY_ESCAPE, 0);
        controller.render(rc, 1000, 600, 500, 300);
        Rect cancelRect = controller.getExitDialogCancelRect();
        controller.mouseClicked(cancelRect.centerX(), cancelRect.centerY(), 0);
        assertFalse(controller.isExitConfirmDialogOpen());
        assertFalse(host.closed);
        assertTrue(host.savedJson.isEmpty());

        // 4. Clicking "不保存" closes editor without saving
        controller.keyPressed(UiKeyCodes.KEY_ESCAPE, 0);
        controller.render(rc, 1000, 600, 500, 300);
        Rect discardRect = controller.getExitDialogDiscardRect();
        controller.mouseClicked(discardRect.centerX(), discardRect.centerY(), 0);
        assertFalse(controller.isExitConfirmDialogOpen());
        assertTrue(host.closed);
        assertTrue(host.savedJson.isEmpty());

        // 5. Clicking "保存" saves+activates script and closes editor (clearing dirty state)
        host.closed = false;
        controller.keyPressed(UiKeyCodes.KEY_ESCAPE, 0);
        controller.render(rc, 1000, 600, 500, 300);
        Rect saveRect = controller.getExitDialogSaveRect();
        controller.mouseClicked(saveRect.centerX(), saveRect.centerY(), 0);
        assertFalse(controller.isExitConfirmDialogOpen());
        assertTrue(host.closed);
        assertFalse(host.savedJson.isEmpty());
        assertEquals("my_macro.json", host.activeFile);
        assertFalse(controller.hasUnsavedChanges());

        // 5b. Editing and then undoing back to clean state closes directly without dialog
        host.closed = false;
        controller.getUndoRedo().pushSnapshot(controller.getDocument());
        controller.getDocument().getThreads().get(0).setPriority(9);
        assertTrue(controller.hasUnsavedChanges());
        controller.keyPressed(UiKeyCodes.KEY_Z, UiKeyCodes.MOD_CONTROL);
        assertFalse(controller.hasUnsavedChanges());
        controller.keyPressed(UiKeyCodes.KEY_ESCAPE, 0);
        assertTrue(host.closed);
        assertFalse(controller.isExitConfirmDialogOpen());

        // 6. ESC inside dropdown closes dropdown first without opening exit confirm dialog
        host.closed = false;
        EditorExpr playerExpr = new EditorExpr(ExprOp.INFO_PLAYER);
        playerExpr.setInfoProp("HEALTH");
        controller.getDocument().getFloatingExprs().add(new FloatingExpr(240, 120, playerExpr));
        controller.render(rc, 1000, 600, 500, 300);
        int cl = controller.getCanvasLeft();
        ParamSlot dd = controller.getLastLayout().floatingExprs.get(0).exprLayout.ownSlots.get(0);
        controller.mouseClicked(cl + dd.getBounds().centerX(), dd.getBounds().centerY(), 0);
        assertTrue(controller.isDropdownOpen());
        controller.keyPressed(UiKeyCodes.KEY_ESCAPE, 0);
        assertFalse(controller.isDropdownOpen());
        assertFalse(controller.isExitConfirmDialogOpen());
        assertFalse(host.closed);
    }

    @Test
    void isKeyDownUsesPhysicalKeyCaptureForSingleKeyChordAndEsc() {
        MockEditorHost host = new MockEditorHost();
        BlockEditorController controller = new BlockEditorController(host);
        MockRenderContext rc = new MockRenderContext();

        EditorExpr kd = new EditorExpr(ExprOp.IS_KEY_DOWN);
        kd.setKeyCombo("W");
        controller.getDocument().getFloatingExprs().add(new FloatingExpr(220, 140, kd));
        controller.render(rc, 1000, 600, 900, 500);

        int cl = controller.getCanvasLeft();
        ParamSlot capSlot = controller.getLastLayout().floatingExprs.get(0).exprLayout.ownSlots.get(0);
        assertEquals(ParamSlot.ParamKind.KEY_CAPTURE, capSlot.getKind());

        // Record Ctrl+M chord
        double sx = cl + capSlot.getBounds().centerX();
        double sy = capSlot.getBounds().centerY();
        controller.mouseClicked(sx, sy, 0);
        controller.mouseReleased(sx, sy, 0);
        assertTrue(controller.isKeyCaptureActive());
        controller.keyPressed(UiKeyCodes.KEY_LEFT_CONTROL, 0);
        controller.keyPressed('M', 0);
        controller.keyReleased('M', 0);
        assertFalse(controller.isKeyCaptureActive());
        assertEquals("LCTRL+M", kd.getKeyCombo());

        // Record ESC directly without opening exit confirm dialog
        controller.render(rc, 1000, 600, 900, 500);
        capSlot = controller.getLastLayout().floatingExprs.get(0).exprLayout.ownSlots.get(0);
        sx = cl + capSlot.getBounds().centerX();
        sy = capSlot.getBounds().centerY();
        controller.mouseClicked(sx, sy, 0);
        controller.mouseReleased(sx, sy, 0);
        assertTrue(controller.isKeyCaptureActive());
        controller.keyPressed(UiKeyCodes.KEY_ESCAPE, 0);
        controller.keyReleased(UiKeyCodes.KEY_ESCAPE, 0);
        assertEquals("ESC", kd.getKeyCombo());
        assertFalse(controller.isExitConfirmDialogOpen());

        // Outside click cancels without overwriting
        controller.mouseClicked(sx, sy, 0);
        controller.mouseReleased(sx, sy, 0);
        assertTrue(controller.isKeyCaptureActive());
        controller.mouseClicked(950, 550, 0);
        assertFalse(controller.isKeyCaptureActive());
        assertEquals("ESC", kd.getKeyCombo());

        // IR round-trip emits "combo"
        EditorBlock b = new EditorBlock("b_if", BlockOp.IF);
        b.setCondition(kd.deepCopy());
        controller.getDocument().getThreads().get(0).getBody().add(b);
        String json = IrSerializer.serialize(controller.getDocument().toScriptIr());
        assertTrue(json.contains("\"combo\": \"ESC\""));
        ScriptIr parsed = IrParser.parse(json);
        assertEquals("ESC", parsed.getThreads().get(0).getBody().get(0).getCondition().getKeyCombo());
    }

    @Test
    void chineseGameIdAutocompletePopupMatchesSelectsAndRespectsCategories() {
        MockEditorHost host = new MockEditorHost();
        host.mockSuggestions.add(new com.macroblocks.uicore.editor.GameIdSuggestion("minecraft:poison", "中毒", "效果"));
        host.mockSuggestions.add(new com.macroblocks.uicore.editor.GameIdSuggestion("minecraft:speed", "迅捷", "效果"));
        host.mockSuggestions.add(new com.macroblocks.uicore.editor.GameIdSuggestion("minecraft:diamond_ore", "钻石矿石", "方块"));
        host.mockSuggestions.add(new com.macroblocks.uicore.editor.GameIdSuggestion("minecraft:deepslate_diamond_ore", "深层钻石矿石", "方块"));
        host.mockSuggestions.add(new com.macroblocks.uicore.editor.GameIdSuggestion("minecraft:torch", "火把", "物品"));
        host.mockSuggestions.add(new com.macroblocks.uicore.editor.GameIdSuggestion("minecraft:zombie", "僵尸", "实体"));

        BlockEditorController controller = new BlockEditorController(host);
        MockRenderContext rc = new MockRenderContext();

        EditorExpr hasEffect = new EditorExpr(ExprOp.INFO_HAS_EFFECT);
        hasEffect.setItemIdExpr(EditorExpr.string("minecraft:speed"));
        EditorExpr findBlock = new EditorExpr(ExprOp.INFO_FIND_BLOCK);
        findBlock.setItemIdExpr(EditorExpr.string("minecraft:stone"));
        findBlock.setMaxDistanceExpr(EditorExpr.number(16));
        EditorExpr eqMain = new EditorExpr(ExprOp.EQ);
        EditorExpr hand = new EditorExpr(ExprOp.INFO_HAND);
        hand.setInfoProp("MAIN_ITEM");
        eqMain.setLeft(hand);
        eqMain.setRight(null); // empty slot beside INFO_HAND(MAIN_ITEM) -> ITEM autocomplete

        controller.getDocument().getFloatingExprs().add(new FloatingExpr(240, 100, hasEffect));
        controller.getDocument().getFloatingExprs().add(new FloatingExpr(240, 160, findBlock));
        controller.getDocument().getFloatingExprs().add(new FloatingExpr(240, 220, eqMain));
        controller.render(rc, 1000, 600, 900, 500);
        int cl = controller.getCanvasLeft();

        // 1. INFO_HAS_EFFECT: click string slot, type Chinese "中毒", Enter selects "minecraft:poison"
        Rect effSlotBounds = controller.getLastLayout().floatingExprs.get(0).exprLayout.ownSlots.get(0).getBounds();
        controller.mouseClicked(cl + effSlotBounds.centerX(), effSlotBounds.centerY(), 0);
        controller.mouseReleased(cl + effSlotBounds.centerX(), effSlotBounds.centerY(), 0);
        assertEquals(com.macroblocks.uicore.editor.GameIdCategory.EFFECT, host.lastSuggestCategory);
        controller.getInlineEditor().replaceAllText("中毒");
        controller.charTyped(' '); // trigger refresh or backspace
        controller.keyPressed(UiKeyCodes.KEY_BACKSPACE, 0);
        assertTrue(controller.isSuggestPopupOpen());
        assertEquals(1, controller.getActiveSuggestions().size());
        assertEquals("minecraft:poison", controller.getActiveSuggestions().get(0).id);
        controller.render(rc, 1000, 600, 900, 500);
        assertTrue(controller.getSuggestMenuRect().h > 0);
        controller.keyPressed(UiKeyCodes.KEY_ENTER, 0);
        assertFalse(controller.isSuggestPopupOpen());
        assertFalse(controller.getInlineEditor().isActive());
        assertEquals("minecraft:poison", hasEffect.getItemIdExpr().getStringValue());

        // Undo reverts back to minecraft:speed
        controller.performUndo();
        assertEquals("minecraft:speed", controller.getDocument().getFloatingExprs().get(0).getExpr().getItemIdExpr().getStringValue());

        // 2. INFO_FIND_BLOCK: type "钻石", Down navigates to 2nd option, Tab selects it
        controller.render(rc, 1000, 600, 900, 500);
        Rect blockSlotBounds = controller.getLastLayout().floatingExprs.get(1).exprLayout.ownSlots.get(0).getBounds();
        controller.mouseClicked(cl + blockSlotBounds.centerX(), blockSlotBounds.centerY(), 0);
        controller.mouseReleased(cl + blockSlotBounds.centerX(), blockSlotBounds.centerY(), 0);
        assertEquals(com.macroblocks.uicore.editor.GameIdCategory.BLOCK, host.lastSuggestCategory);
        controller.getInlineEditor().replaceAllText("");
        controller.charTyped('钻');
        controller.charTyped('石');
        assertEquals(2, controller.getActiveSuggestions().size());
        controller.keyPressed(UiKeyCodes.KEY_DOWN, 0);
        assertEquals(1, controller.getActiveSuggestHighlight());
        controller.keyPressed(UiKeyCodes.KEY_TAB, 0);
        assertEquals("minecraft:deepslate_diamond_ore",
                controller.getDocument().getFloatingExprs().get(1).getExpr().getItemIdExpr().getStringValue());

        // 3. Empty right slot of INFO_HAND(MAIN_ITEM) = [ ] opens ITEM autocomplete and click commits
        controller.render(rc, 1000, 600, 900, 500);
        ParamSlot eqRightSlot = controller.getLastLayout().floatingExprs.get(2).exprLayout.ownSlots.get(1);
        assertEquals(com.macroblocks.uicore.editor.GameIdCategory.ITEM, eqRightSlot.getGameIdCategory());
        controller.mouseClicked(cl + eqRightSlot.getBounds().centerX(), eqRightSlot.getBounds().centerY(), 0);
        controller.mouseReleased(cl + eqRightSlot.getBounds().centerX(), eqRightSlot.getBounds().centerY(), 0);
        assertTrue(controller.isSuggestPopupOpen());
        controller.render(rc, 1000, 600, 900, 500);
        Rect mr = controller.getSuggestMenuRect();
        controller.mouseClicked(mr.centerX(), mr.y + 8, 0);
        assertFalse(controller.isSuggestPopupOpen());
        assertEquals("minecraft:torch",
                controller.getDocument().getFloatingExprs().get(2).getExpr().getRight().getStringValue());

        // 4. LOG block does NOT trigger Game ID autocomplete
        EditorBlock logBlk = new EditorBlock("log1", BlockOp.LOG);
        logBlk.setValueExpr(EditorExpr.string("hello"));
        controller.getDocument().getThreads().get(0).getBody().add(logBlk);
        controller.render(rc, 1000, 600, 900, 500);
        ParamSlot logSlot = null;
        for (ParamSlot s : controller.getLastLayout().allParamSlots) {
            if (s.getOwnerBlock() == logBlk && s.getKind() == ParamSlot.ParamKind.EXPR_SLOT) {
                logSlot = s;
                break;
            }
        }
        assertNotNull(logSlot);
        assertEquals(com.macroblocks.uicore.editor.GameIdCategory.NONE, logSlot.getGameIdCategory());
        controller.mouseClicked(cl + logSlot.getBounds().centerX(), logSlot.getBounds().centerY(), 0);
        assertFalse(controller.isSuggestPopupOpen());
    }

    @Test
    void displayBlockQuickMoveFromLabelAndExpandableTextExprWork() {
        MockEditorHost host = new MockEditorHost();
        BlockEditorController controller = new BlockEditorController(host);
        MockRenderContext rc = new MockRenderContext();

        // 1. FLOW contains "display ( )"
        controller.getPalette().setSelectedCategory(ToolboxPalette.Category.FLOW);
        controller.render(rc, 1000, 600, 0, 0);
        assertTrue(findPaletteEntryIndex(controller, "display ( )") >= 0);

        // 2. ACTIONS quick move block renders "quick move from"
        controller.getPalette().setSelectedCategory(ToolboxPalette.Category.ACTIONS);
        int qmIdx = findPaletteEntryIndex(controller, "quick move from");
        assertTrue(qmIdx >= 0);
        controller.getDocument().getThreads().get(0).getBody().add(
                controller.getPalette().getEntriesForSelectedCategory().get(qmIdx).instantiateBlock());
        rc.resetCounts();
        controller.render(rc, 1000, 600, 900, 500);
        assertTrue(rc.drawnTexts.contains("quick move from"));

        // 3. OPERATORS has "text ( ) ( ) (+)" and clicking (+) expands 2 -> 3 parts, (-) shrinks 3 -> 2 parts
        controller.getPalette().setSelectedCategory(ToolboxPalette.Category.OPERATORS);
        int textIdx = findPaletteEntryIndex(controller, "text ( ) ( ) (+)");
        assertTrue(textIdx >= 0);
        EditorExpr textExpr = controller.getPalette().getEntriesForSelectedCategory().get(textIdx).instantiateExpr();
        assertEquals(2, textExpr.getParts().size());
        controller.getDocument().getFloatingExprs().add(new FloatingExpr(240, 200, textExpr));
        controller.render(rc, 1000, 600, 900, 500);
        int cl = controller.getCanvasLeft();

        ParamSlot plusSlot = null;
        for (ParamSlot s : controller.getLastLayout().floatingExprs.get(0).exprLayout.ownSlots) {
            if (s.getKind() == ParamSlot.ParamKind.COMPACT_ACTION && "+".equals(s.getTextValue())) {
                plusSlot = s;
                break;
            }
        }
        assertNotNull(plusSlot);
        assertEquals(ParamSlot.SlotShape.RECT, plusSlot.getSlotShape());
        controller.mouseClicked(cl + plusSlot.getBounds().centerX(), plusSlot.getBounds().centerY(), 0);
        controller.mouseReleased(cl + plusSlot.getBounds().centerX(), plusSlot.getBounds().centerY(), 0);
        assertEquals(3, textExpr.getParts().size());

        // IR round-trip preserves 3 parts
        EditorBlock dispBlk = new EditorBlock("d_txt", BlockOp.DISPLAY);
        dispBlk.setValueExpr(textExpr.deepCopy());
        controller.getDocument().getThreads().get(0).getBody().add(dispBlk);
        String json = IrSerializer.serialize(controller.getDocument().toScriptIr());
        ScriptIr parsed = IrParser.parse(json);
        assertEquals(3, parsed.getThreads().get(0).getBody().get(1).getValueExpr().getParts().size());

        // Clicking (-) removes back down to 2
        controller.render(rc, 1000, 600, 900, 500);
        ParamSlot minusSlot = null;
        for (ParamSlot s : controller.getLastLayout().floatingExprs.get(0).exprLayout.ownSlots) {
            if (s.getKind() == ParamSlot.ParamKind.COMPACT_ACTION && "-".equals(s.getTextValue())) {
                minusSlot = s;
                break;
            }
        }
        assertNotNull(minusSlot);
        assertEquals(ParamSlot.SlotShape.RECT, minusSlot.getSlotShape());
        controller.mouseClicked(cl + minusSlot.getBounds().centerX(), minusSlot.getBounds().centerY(), 0);
        controller.mouseReleased(cl + minusSlot.getBounds().centerX(), minusSlot.getBounds().centerY(), 0);
        assertEquals(2, textExpr.getParts().size());
    }

    @Test
    void multiSelectionCtrlToggleRightDragMarqueeAndUnifiedGroupDragWork() {
        MockEditorHost host = new MockEditorHost();
        BlockEditorController controller = new BlockEditorController(host);
        MockRenderContext rc = new MockRenderContext();

        // Place a FloatingStack at (100, 120) and a FloatingExpr at (120, 180) and another FloatingExpr far away at (420, 320)
        FloatingStack fs = new FloatingStack(100, 120);
        EditorBlock b1 = new EditorBlock("ms_b1", BlockOp.CONTINUE);
        fs.getBlocks().add(b1);
        controller.getDocument().getFloatingStacks().add(fs);

        FloatingExpr fe1 = new FloatingExpr(120, 180, EditorExpr.number(7));
        FloatingExpr fe2 = new FloatingExpr(420, 320, EditorExpr.number(9));
        controller.getDocument().getFloatingExprs().add(fe1);
        controller.getDocument().getFloatingExprs().add(fe2);

        controller.render(rc, 1000, 600, 900, 500);
        int cl = controller.getCanvasLeft();

        // 1. Right-drag marquee that only partially touches fs and fe1 selects BOTH without needing full enclosure
        double x1 = cl + 80;
        double y1 = 128;
        double x2 = cl + 130; // cuts right across middle of fs (w>=52) and fe1 (x=120)
        double y2 = 188;
        controller.mouseClicked(x1, y1, 1);
        controller.mouseDragged(x2, y2, 1, x2 - x1, y2 - y1);
        assertTrue(controller.isMarqueeActive());
        assertEquals(2, controller.getTotalSelectedCount());
        assertTrue(controller.getSelectedBlocks().contains(b1));
        assertTrue(controller.getSelectedFloatingExprs().contains(fe1));
        assertFalse(controller.getSelectedFloatingExprs().contains(fe2));
        controller.mouseReleased(x2, y2, 1);

        // 2. Ctrl+Left-click adds fe2 to existing selection
        Rect fe2Bounds = controller.getLastLayout().floatingExprs.get(1).exprLayout.bounds;
        controller.setCtrlHeld(true);
        controller.mouseClicked(cl + fe2Bounds.centerX(), fe2Bounds.centerY(), 0);
        controller.mouseReleased(cl + fe2Bounds.centerX(), fe2Bounds.centerY(), 0);
        assertEquals(3, controller.getTotalSelectedCount());
        assertTrue(controller.getSelectedFloatingExprs().contains(fe2));

        // 3. Ctrl+Left-click on fe2 again toggles it OFF
        controller.mouseClicked(cl + fe2Bounds.centerX(), fe2Bounds.centerY(), 0);
        controller.mouseReleased(cl + fe2Bounds.centerX(), fe2Bounds.centerY(), 0);
        assertEquals(2, controller.getTotalSelectedCount());
        assertFalse(controller.getSelectedFloatingExprs().contains(fe2));

        // 4. Ctrl+Right-drag marquee adds fe2 back without clearing fs & fe1
        double fx1 = cl + 410;
        double fy1 = 310;
        double fx2 = cl + 430;
        double fy2 = 330;
        controller.mouseClicked(fx1, fy1, 1);
        controller.mouseDragged(fx2, fy2, 1, fx2 - fx1, fy2 - fy1);
        controller.mouseReleased(fx2, fy2, 1);
        controller.setCtrlHeld(false);
        assertEquals(3, controller.getTotalSelectedCount());

        // 5. Left-drag on selected fe1 moves ALL 3 items rigidly by (+50, +40)
        double origFsX = fs.getX(), origFsY = fs.getY();
        double origFe1X = fe1.getX(), origFe1Y = fe1.getY();
        double origFe2X = fe2.getX(), origFe2Y = fe2.getY();
        Rect fe1Bounds = controller.getLastLayout().floatingExprs.get(0).exprLayout.bounds;
        double dragStartX = cl + fe1Bounds.centerX();
        double dragStartY = fe1Bounds.centerY();
        controller.mouseClicked(dragStartX, dragStartY, 0);
        controller.mouseDragged(dragStartX + 50, dragStartY + 40, 0, 50, 40);
        controller.mouseReleased(dragStartX + 50, dragStartY + 40, 0);
        assertEquals(origFsX + 50, fs.getX(), 1e-4);
        assertEquals(origFsY + 40, fs.getY(), 1e-4);
        assertEquals(origFe1X + 50, fe1.getX(), 1e-4);
        assertEquals(origFe1Y + 40, fe1.getY(), 1e-4);
        assertEquals(origFe2X + 50, fe2.getX(), 1e-4);
        assertEquals(origFe2Y + 40, fe2.getY(), 1e-4);

        // 6. Ctrl+D duplicates all 3 selected items, Delete removes the duplicates, Undo restores
        controller.render(rc, 1000, 600, 900, 500);
        controller.keyPressed(UiKeyCodes.KEY_D, UiKeyCodes.MOD_CONTROL);
        assertEquals(2, controller.getDocument().getFloatingStacks().size());
        assertEquals(4, controller.getDocument().getFloatingExprs().size());
        controller.keyPressed(UiKeyCodes.KEY_DELETE, 0);
        assertEquals(1, controller.getDocument().getFloatingStacks().size());
        assertEquals(2, controller.getDocument().getFloatingExprs().size());

        // 7. Re-select fs + fe1 via right-drag marquee and drag into left trash zone -> deletes both in one Undo step
        controller.render(rc, 1000, 600, 900, 500);
        double tx1 = cl + 140, ty1 = 155, tx2 = cl + 185, ty2 = 230;
        controller.mouseClicked(tx1, ty1, 1);
        controller.mouseDragged(tx2, ty2, 1, tx2 - tx1, ty2 - ty1);
        controller.mouseReleased(tx2, ty2, 1);
        assertEquals(2, controller.getTotalSelectedCount());
        double gsX = cl + fs.getX() + 10;
        double gsY = fs.getY() + 10;
        controller.mouseClicked(gsX, gsY, 0);
        controller.mouseDragged(40, 200, 0, 40 - gsX, 200 - gsY);
        controller.mouseReleased(40, 200, 0);
        assertEquals(0, controller.getDocument().getFloatingStacks().size());
        assertEquals(1, controller.getDocument().getFloatingExprs().size());
        controller.performUndo();
        assertEquals(1, controller.getDocument().getFloatingStacks().size());
        assertEquals(2, controller.getDocument().getFloatingExprs().size());
    }

    @Test
    void operatorPaletteExposesMathAndVectorDropdownsWithCapClearance() {
        MockEditorHost host = new MockEditorHost();
        BlockEditorController controller = new BlockEditorController(host);
        MockRenderContext rc = new MockRenderContext();
        controller.getPalette().setSelectedCategory(ToolboxPalette.Category.OPERATORS);

        assertTrue(findPaletteEntryIndex(controller, "random (0) to (0)") >= 0);
        assertTrue(findPaletteEntryIndex(controller, "min of (0) and (0)") >= 0);
        assertTrue(findPaletteEntryIndex(controller, "max of (0) and (0)") >= 0);
        int mathIdx = findPaletteEntryIndex(controller, "[abs v] of (0)");
        int vecUIdx = findPaletteEntryIndex(controller, "( ) [length v]");
        int vecBIdx = findPaletteEntryIndex(controller, "( ) [dot v] ( )");
        assertTrue(mathIdx >= 0 && vecUIdx >= 0 && vecBIdx >= 0);

        List<ToolboxPalette.PaletteEntry> entries = controller.getPalette().getEntriesForSelectedCategory();
        EditorExpr mathExpr = entries.get(mathIdx).instantiateExpr();
        EditorExpr vecUExpr = entries.get(vecUIdx).instantiateExpr();
        EditorExpr vecBExpr = entries.get(vecBIdx).instantiateExpr();

        controller.getDocument().getFloatingExprs().add(new FloatingExpr(200, 100, mathExpr));
        controller.getDocument().getFloatingExprs().add(new FloatingExpr(200, 150, vecUExpr));
        controller.getDocument().getFloatingExprs().add(new FloatingExpr(200, 200, vecBExpr));
        controller.render(rc, 1000, 600, 900, 500);

        BlockLayoutEngine.ExprLayout mathLayout = controller.getLastLayout().floatingExprs.get(0).exprLayout;
        BlockLayoutEngine.ExprLayout vecULayout = controller.getLastLayout().floatingExprs.get(1).exprLayout;
        BlockLayoutEngine.ExprLayout vecBLayout = controller.getLastLayout().floatingExprs.get(2).exprLayout;

        ParamSlot mathDd = mathLayout.ownSlots.get(0);
        ParamSlot vecUDd = vecULayout.ownSlots.get(1);
        ParamSlot vecBDd = vecBLayout.ownSlots.get(1);
        assertEquals(15, mathDd.getDropdownOptions().size());
        assertEquals(5, vecUDd.getDropdownOptions().size());
        assertEquals(9, vecBDd.getDropdownOptions().size());

        // Left-cap clearance for MATH_UNARY and right-cap clearance for VEC3_UNARY
        int expectedCapPad = Math.max(7, (19 / 2) + 1);
        assertTrue(mathDd.getBounds().x - mathLayout.bounds.x >= expectedCapPad);
        assertTrue(vecULayout.bounds.right() - vecUDd.getBounds().right() >= expectedCapPad);
        // Operator dropdowns retain Operator teal color
        assertEquals(0xFF1B8EA3, mathLayout.fillColor);
        assertEquals(0xFF1B8EA3, vecULayout.fillColor);
        assertEquals(0xFF1B8EA3, vecBLayout.fillColor);
    }

    private static void typeText(BlockEditorController controller, String text) {
        for (int i = 0; i < text.length(); i++) {
            controller.charTyped(text.charAt(i));
        }
    }

    private static void clickRectCenter(BlockEditorController controller, Rect r) {
        controller.mouseClicked(r.x + r.w / 2.0, r.y + r.h / 2.0, 0);
        controller.mouseReleased(r.x + r.w / 2.0, r.y + r.h / 2.0, 0);
    }

    @Test
    void customInstructionWizardCreatesPurpleHatAndWysiwygCallBlock() {
        MockEditorHost host = new MockEditorHost();
        BlockEditorController controller = new BlockEditorController(host);
        MockRenderContext rc = new MockRenderContext();

        // 1. Switch to CUSTOM tab and click bottom "创建自定义指令" button
        controller.selectRailTab(BlockEditorController.RailTab.CUSTOM);
        controller.render(rc, 1000, 600, 900, 500);
        Rect createBtn = controller.getCreateCustomButtonRect();
        assertTrue(createBtn.w > 0 && createBtn.h > 0);
        clickRectCenter(controller, createBtn);
        assertTrue(controller.isCustomWizardOpen());
        assertEquals(BlockEditorController.CustomWizardMode.ENTER_NAME, controller.getCustomWizardMode());

        // 2. Step 1: Enter name "abc" -> BUILDER (verify no "例如:" hint text)
        rc.drawnTexts.clear();
        controller.render(rc, 1000, 600, 900, 500);
        for (String drawn : rc.drawnTexts) {
            assertFalse(drawn.contains("例如:"), "ENTER_NAME modal should not show example hint: " + drawn);
        }
        typeText(controller, "abc");
        clickRectCenter(controller, controller.getWizBtnConfirmRect());
        assertEquals(BlockEditorController.CustomWizardMode.BUILDER, controller.getCustomWizardMode());

        // 3. Add param "j", text "to", param "k", param "dd", reject duplicate "j", add "j2"
        controller.render(rc, 1000, 600, 900, 500);
        clickRectCenter(controller, controller.getWizBtnAddParamRect());
        assertEquals(BlockEditorController.CustomWizardMode.ADD_PARAM, controller.getCustomWizardMode());
        rc.drawnTexts.clear();
        controller.render(rc, 1000, 600, 900, 500);
        for (String drawn : rc.drawnTexts) {
            assertFalse(drawn.contains("例如:"), "ADD_PARAM modal should not show example hint: " + drawn);
        }
        typeText(controller, "j");
        controller.keyPressed(UiKeyCodes.KEY_ENTER, 0);
        assertEquals(BlockEditorController.CustomWizardMode.BUILDER, controller.getCustomWizardMode());

        controller.render(rc, 1000, 600, 900, 500);
        clickRectCenter(controller, controller.getWizBtnAddTextRect());
        assertEquals(BlockEditorController.CustomWizardMode.ADD_TEXT, controller.getCustomWizardMode());
        rc.drawnTexts.clear();
        controller.render(rc, 1000, 600, 900, 500);
        for (String drawn : rc.drawnTexts) {
            assertFalse(drawn.contains("例如:"), "ADD_TEXT modal should not show example hint: " + drawn);
        }
        typeText(controller, "to");
        controller.keyPressed(UiKeyCodes.KEY_ENTER, 0);

        controller.render(rc, 1000, 600, 900, 500);
        clickRectCenter(controller, controller.getWizBtnAddParamRect());
        typeText(controller, "k");
        controller.keyPressed(UiKeyCodes.KEY_ENTER, 0);

        controller.render(rc, 1000, 600, 900, 500);
        clickRectCenter(controller, controller.getWizBtnAddParamRect());
        typeText(controller, "dd");
        controller.keyPressed(UiKeyCodes.KEY_ENTER, 0);

        // Duplicate param "j" should be rejected
        controller.render(rc, 1000, 600, 900, 500);
        clickRectCenter(controller, controller.getWizBtnAddParamRect());
        typeText(controller, "j");
        controller.keyPressed(UiKeyCodes.KEY_ENTER, 0);
        assertEquals(BlockEditorController.CustomWizardMode.ADD_PARAM, controller.getCustomWizardMode());
        assertFalse(controller.getCustomWizardError().isEmpty());
        // Replace with "j2"
        controller.keyPressed(UiKeyCodes.KEY_BACKSPACE, 0);
        typeText(controller, "j2");
        controller.keyPressed(UiKeyCodes.KEY_ENTER, 0);
        assertEquals(BlockEditorController.CustomWizardMode.BUILDER, controller.getCustomWizardMode());

        // 4. Click "创建" -> places purple hat on canvas & adds WYSIWYG CALL_CUSTOM in CUSTOM palette
        controller.render(rc, 1000, 600, 900, 500);
        clickRectCenter(controller, controller.getWizBtnConfirmRect());
        assertFalse(controller.isCustomWizardOpen());
        assertEquals(1, controller.getDocument().getCustomDefs().size());

        controller.render(rc, 1000, 600, 900, 500);
        BlockLayoutEngine.CustomDefLayout defLayout = controller.getLastLayout().customDefs.get(0);
        assertEquals("abc", defLayout.customDef.getName());
        assertEquals(6, defLayout.customDef.getSignatureParts().size());
        assertEquals(4, defLayout.paramSlots.size());
        for (ParamSlot ps : defLayout.paramSlots) {
            assertEquals(ParamSlot.ParamKind.LOCAL_VAR_SOURCE, ps.getKind());
        }

        // 5. Drag "(j)" param pill out from purple hat -> copies as amber GET_VAR("j") without clearing hat
        ParamSlot jSlot = defLayout.paramSlots.get(0);
        assertEquals("j", jSlot.getTextValue());
        double jx = controller.getCanvasLeft() + jSlot.getBounds().x + jSlot.getBounds().w / 2.0;
        double jy = jSlot.getBounds().y + jSlot.getBounds().h / 2.0;
        int exprBefore = controller.getDocument().getFloatingExprs().size();
        controller.mouseClicked(jx, jy, 0);
        controller.mouseDragged(jx + 60, jy + 80, 0, 60, 80);
        controller.mouseReleased(jx + 60, jy + 80, 0);
        assertEquals(exprBefore + 1, controller.getDocument().getFloatingExprs().size());
        EditorExpr draggedJ = controller.getDocument().getFloatingExprs().get(exprBefore).getExpr();
        assertEquals(ExprOp.GET_VAR, draggedJ.getOp());
        assertEquals("j", draggedJ.getName());
        assertTrue(draggedJ.isLocalLoopVar());
        assertEquals("j", controller.getDocument().getCustomDefs().get(0).getParamNames().get(0));

        // 6. Verify CUSTOM palette CALL_CUSTOM("abc") has 4 default "0" argument slots
        ToolboxPalette.PaletteEntry callEntry = null;
        for (ToolboxPalette.PaletteEntry entry : controller.getPalette().getEntriesForSelectedCategory()) {
            if (entry.getKind() == ToolboxPalette.EntryKind.BLOCK && "call abc".equals(entry.getLabel())) {
                callEntry = entry;
                break;
            }
        }
        assertNotNull(callEntry, "Expected WYSIWYG CALL_CUSTOM('abc') entry in CUSTOM palette");
        EditorBlock callInst = callEntry.instantiateBlock();
        assertEquals(BlockOp.CALL_CUSTOM, callInst.getOp());
        assertEquals("abc", callInst.getCustomBlockName());
        assertEquals(4, callInst.getArgs().size());
        for (EditorExpr arg : callInst.getArgs()) {
            assertEquals(ExprOp.CONST_NUMBER, arg.getOp());
            assertEquals(0.0, arg.getNumberValue(), 1e-9);
        }

        // 7. Attach a body block under the purple hat, save/reload IR round-trip
        controller.getDocument().getCustomDefs().get(0).getBody().add(new EditorBlock("ret_1", BlockOp.RETURN));
        String json = IrSerializer.serialize(controller.getDocument().toScriptIr());
        ScriptIr reloaded = IrParser.parse(json);
        assertEquals(1, reloaded.getCustomBlocks().size());
        CustomBlockDef rDef = reloaded.getCustomBlocks().get(0);
        assertEquals("abc", rDef.getName());
        assertEquals(6, rDef.getSignatureParts().size());
        assertEquals(4, rDef.getParams().size());
        assertEquals(1, rDef.getBody().size());
        assertEquals(BlockOp.RETURN, rDef.getBody().get(0).getOp());
        assertTrue(rDef.hasCanvasPos());

        // 8. Select purple hat header, delete with Delete key (unused -> immediate delete & removes palette entry), Undo restores both
        controller.render(rc, 1000, 600, 900, 500);
        Rect hatRect = controller.getLastLayout().customDefs.get(0).hatHeaderBounds;
        double hx = controller.getCanvasLeft() + hatRect.x + 8;
        double hy = hatRect.y + 8;
        controller.mouseClicked(hx, hy, 0);
        controller.mouseReleased(hx, hy, 0);
        controller.keyPressed(UiKeyCodes.KEY_DELETE, 0);
        assertFalse(controller.isCustomDeleteConfirmOpen());
        assertEquals(0, controller.getDocument().getCustomDefs().size());
        assertTrue(findPaletteEntryIndex(controller, "call abc") < 0);
        controller.performUndo();
        assertEquals(1, controller.getDocument().getCustomDefs().size());
        assertEquals("abc", controller.getDocument().getCustomDefs().get(0).getName());
        assertTrue(findPaletteEntryIndex(controller, "call abc") >= 0);
    }

    @Test
    void deletingCustomDefCascadesCallsAndConfirmsWhenUsed() {
        MockEditorHost host = new MockEditorHost();
        BlockEditorController controller = new BlockEditorController(host);
        MockRenderContext rc = new MockRenderContext();

        // Create custom instruction "sd" via wizard
        controller.selectRailTab(BlockEditorController.RailTab.CUSTOM);
        controller.render(rc, 1000, 600, 900, 500);
        clickRectCenter(controller, controller.getCreateCustomButtonRect());
        controller.render(rc, 1000, 600, 900, 500);
        typeText(controller, "sd");
        controller.keyPressed(UiKeyCodes.KEY_ENTER, 0);
        controller.render(rc, 1000, 600, 900, 500);
        clickRectCenter(controller, controller.getWizBtnConfirmRect());
        assertEquals(1, controller.getDocument().getCustomDefs().size());
        assertTrue(findPaletteEntryIndex(controller, "call sd") >= 0);

        // Place 2 CALL_CUSTOM("sd") usages: one inside an On thread's IF block, one in a floating stack
        EditorBlock callInIf = new EditorBlock("c_if", BlockOp.CALL_CUSTOM);
        callInIf.setCustomBlockName("sd");
        EditorBlock ifBlk = new EditorBlock("if_wrap", BlockOp.IF);
        ifBlk.setCondition(EditorExpr.bool(true));
        ifBlk.getDoBlocks().add(callInIf);
        EditorThread thread = new EditorThread(100, 260, "t_call", "Main", TriggerType.ON_SCRIPT_LOAD);
        thread.getBody().add(ifBlk);
        controller.getDocument().getThreads().add(thread);

        EditorBlock floatingCall = new EditorBlock("c_float", BlockOp.CALL_CUSTOM);
        floatingCall.setCustomBlockName("sd");
        FloatingStack fs = new FloatingStack(420, 260);
        fs.getBlocks().add(floatingCall);
        controller.getDocument().getFloatingStacks().add(fs);

        // 1. Delete via Delete key -> opens confirmation modal with count=2, Cancel keeps everything
        controller.render(rc, 1000, 600, 900, 500);
        Rect hatRect = controller.getLastLayout().customDefs.get(0).hatHeaderBounds;
        double origX = controller.getDocument().getCustomDefs().get(0).getX();
        double origY = controller.getDocument().getCustomDefs().get(0).getY();
        double hx = controller.getCanvasLeft() + hatRect.x + 8;
        double hy = hatRect.y + 8;
        controller.mouseClicked(hx, hy, 0);
        controller.mouseReleased(hx, hy, 0);
        controller.keyPressed(UiKeyCodes.KEY_DELETE, 0);

        assertTrue(controller.isCustomDeleteConfirmOpen());
        assertEquals(2, controller.getPendingDeleteCustomDefUsages());
        controller.render(rc, 1000, 600, 900, 500);
        clickRectCenter(controller, controller.getCustomDeleteCancelRect());
        assertFalse(controller.isCustomDeleteConfirmOpen());
        assertEquals(1, controller.getDocument().getCustomDefs().size());
        assertTrue(findPaletteEntryIndex(controller, "call sd") >= 0);
        assertEquals(1, thread.getBody().get(0).getDoBlocks().size());
        assertEquals(1, controller.getDocument().getFloatingStacks().size());

        // 2. Drag hat into left trash zone -> opens confirmation modal, Cancel restores hat position
        controller.render(rc, 1000, 600, 900, 500);
        hatRect = controller.getLastLayout().customDefs.get(0).hatHeaderBounds;
        hx = controller.getCanvasLeft() + hatRect.x + 8;
        hy = hatRect.y + 8;
        controller.mouseClicked(hx, hy, 0);
        controller.mouseDragged(40, 200, 0, 40 - hx, 200 - hy);
        controller.mouseReleased(40, 200, 0);
        assertTrue(controller.isCustomDeleteConfirmOpen());
        assertEquals(2, controller.getPendingDeleteCustomDefUsages());
        assertEquals(origX, controller.getDocument().getCustomDefs().get(0).getX(), 1e-6);
        assertEquals(origY, controller.getDocument().getCustomDefs().get(0).getY(), 1e-6);
        controller.render(rc, 1000, 600, 900, 500);
        clickRectCenter(controller, controller.getCustomDeleteCancelRect());
        assertFalse(controller.isCustomDeleteConfirmOpen());
        assertEquals(1, controller.getDocument().getCustomDefs().size());

        // 3. Delete again and click Confirm -> cascades both calls, removes palette entry, prunes empty floating stack
        controller.render(rc, 1000, 600, 900, 500);
        hatRect = controller.getLastLayout().customDefs.get(0).hatHeaderBounds;
        hx = controller.getCanvasLeft() + hatRect.x + 8;
        hy = hatRect.y + 8;
        controller.mouseClicked(hx, hy, 0);
        controller.mouseReleased(hx, hy, 0);
        controller.keyPressed(UiKeyCodes.KEY_DELETE, 0);
        assertTrue(controller.isCustomDeleteConfirmOpen());
        controller.render(rc, 1000, 600, 900, 500);
        clickRectCenter(controller, controller.getCustomDeleteConfirmRect());

        assertFalse(controller.isCustomDeleteConfirmOpen());
        assertEquals(0, controller.getDocument().getCustomDefs().size());
        assertTrue(findPaletteEntryIndex(controller, "call sd") < 0);
        assertEquals(0, thread.getBody().get(0).getDoBlocks().size());
        assertEquals(0, controller.getDocument().getFloatingStacks().size());

        // 4. Single Undo restores purple hat, palette entry, and both CALL_CUSTOM usages
        controller.performUndo();
        assertEquals(1, controller.getDocument().getCustomDefs().size());
        assertTrue(findPaletteEntryIndex(controller, "call sd") >= 0);
        int lastThreadIdx = controller.getDocument().getThreads().size() - 1;
        assertEquals(1, controller.getDocument().getThreads().get(lastThreadIdx).getBody().get(0).getDoBlocks().size());
        assertEquals(1, controller.getDocument().getFloatingStacks().size());
        assertEquals("sd", controller.getDocument().getFloatingStacks().get(0).getBlocks().get(0).getCustomBlockName());
    }

    @Test
    void baritoneMinePlusMinusButtonsAndBlockActionDropdownsWork() {
        MockEditorHost host = new MockEditorHost();
        host.baritoneAvailable = true;
        BlockEditorController controller = new BlockEditorController(host);
        MockRenderContext rc = new MockRenderContext();

        // 1. Place BARITONE_MINE on canvas and verify (+)/(-) buttons add/remove block-ID autocomplete slots
        EditorBlock bMine = new EditorBlock("bm1", BlockOp.BARITONE_MINE);
        bMine.setActionMode("MINE");
        EditorExpr firstOre = EditorExpr.string("minecraft:diamond_ore");
        bMine.setItemIdExpr(firstOre);
        bMine.getArgs().add(firstOre);
        bMine.setCountExpr(EditorExpr.number(-1));
        controller.getDocument().getThreads().get(0).getBody().add(bMine);

        controller.render(rc, 1200, 600, 900, 500);
        ParamSlot plusBtn = null;
        for (ParamSlot s : controller.getLastLayout().allParamSlots) {
            if (s.getOwnerBlock() == bMine && s.getKind() == ParamSlot.ParamKind.COMPACT_ACTION && "+".equals(s.getTextValue())) {
                plusBtn = s;
                break;
            }
        }
        assertNotNull(plusBtn);
        double px = controller.getViewport().worldToScreenX(plusBtn.getBounds().centerX(), controller.getCanvasLeft());
        double py = controller.getViewport().worldToScreenY(plusBtn.getBounds().centerY(), 0);
        controller.mouseClicked(px, py, 0);
        controller.mouseReleased(px, py, 0);
        assertEquals(2, bMine.getArgs().size());

        controller.render(rc, 1200, 600, 900, 500);
        int blockSuggestSlots = 0;
        ParamSlot minusBtn = null;
        for (ParamSlot s : controller.getLastLayout().allParamSlots) {
            if (s.getOwnerBlock() == bMine) {
                if (s.getGameIdCategory() == com.macroblocks.uicore.editor.GameIdCategory.BLOCK) {
                    blockSuggestSlots++;
                }
                if (s.getKind() == ParamSlot.ParamKind.COMPACT_ACTION && "-".equals(s.getTextValue())) {
                    minusBtn = s;
                }
            }
        }
        assertEquals(2, blockSuggestSlots);
        assertNotNull(minusBtn);

        double mx = controller.getViewport().worldToScreenX(minusBtn.getBounds().centerX(), controller.getCanvasLeft());
        double my = controller.getViewport().worldToScreenY(minusBtn.getBounds().centerY(), 0);
        controller.mouseClicked(mx, my, 0);
        controller.mouseReleased(mx, my, 0);
        assertEquals(1, bMine.getArgs().size());

        // 2. Verify INTERACT_BLOCK ("block") exposes both action (5 options) and face (7 options) dropdowns at 15px height
        EditorBlock blk = new EditorBlock("blk1", BlockOp.INTERACT_BLOCK);
        blk.setActionTarget("BREAK");
        blk.setActionMode("AUTO");
        EditorExpr pos = new EditorExpr(ExprOp.CONST_VEC3);
        pos.setXExpr(EditorExpr.number(0));
        pos.setYExpr(EditorExpr.number(0));
        pos.setZExpr(EditorExpr.number(0));
        blk.setTargetPosExpr(pos);
        controller.getDocument().getThreads().get(0).getBody().add(blk);
        controller.render(rc, 1200, 600, 900, 500);
        int ddCount = 0;
        for (ParamSlot s : controller.getLastLayout().allParamSlots) {
            if (s.getOwnerBlock() == blk && s.getKind() == ParamSlot.ParamKind.DROPDOWN) {
                assertEquals(15, s.getBounds().h);
                ddCount++;
            }
        }
        assertEquals(2, ddCount);
    }

    @Test
    void collapsingDrawerKeepsCanvasBlocksStationaryAndLoadedCleanScriptExitsOnEsc() {
        MockEditorHost host = new MockEditorHost();
        host.savedJson.put("existing.json", IrSerializer.serialize(
                com.macroblocks.uicore.model.EditorDocument.createBlank("existing", "1.21.10").toScriptIr()));
        host.activeFile = "existing.json";

        BlockEditorController controller = new BlockEditorController(host);
        MockRenderContext rc = new MockRenderContext();
        controller.render(rc, 1000, 600, 500, 300);

        // 1. Existing active script opened cleanly exits immediately on ESC without confirm dialog
        assertFalse(controller.hasUnsavedChanges());
        controller.keyPressed(UiKeyCodes.KEY_ESCAPE, 0);
        assertTrue(host.closed);
        assertFalse(controller.isExitConfirmDialogOpen());

        // 2. Collapsing/reopening side drawer keeps block screen X unchanged
        double worldX = controller.getLastLayout().threads.get(0).hatHeaderBounds.x;
        double screenXOpen = controller.getViewport().worldToScreenX(worldX, controller.getCanvasLeft());
        Rect flowRail = controller.getRailTabRect(BlockEditorController.RailTab.FLOW);
        controller.mouseClicked(flowRail.centerX(), flowRail.centerY(), 0);
        controller.mouseReleased(flowRail.centerX(), flowRail.centerY(), 0);
        assertFalse(controller.isDrawerOpen());
        double screenXCollapsed = controller.getViewport().worldToScreenX(worldX, controller.getCanvasLeft());
        assertEquals(screenXOpen, screenXCollapsed, 1e-6);

        controller.mouseClicked(flowRail.centerX(), flowRail.centerY(), 0);
        controller.mouseReleased(flowRail.centerX(), flowRail.centerY(), 0);
        assertTrue(controller.isDrawerOpen());
        double screenXReopened = controller.getViewport().worldToScreenX(worldX, controller.getCanvasLeft());
        assertEquals(screenXOpen, screenXReopened, 1e-6);

        controller.setDrawerOpen(false);
        assertFalse(controller.isDrawerOpen());
        double screenXSetClosed = controller.getViewport().worldToScreenX(worldX, controller.getCanvasLeft());
        assertEquals(screenXOpen, screenXSetClosed, 1e-6);
    }

    @Test
    void draggingOutArgFromBaritoneMineOrCustomCallDoesNotCrash() {
        MockEditorHost host = new MockEditorHost();
        host.baritoneAvailable = true;
        BlockEditorController controller = new BlockEditorController(host);
        MockRenderContext rc = new MockRenderContext();

        // Prepare BARITONE_MINE with a GET_VAR in slot 0
        EditorBlock bMine = new EditorBlock("bm_npe", BlockOp.BARITONE_MINE);
        bMine.setActionMode("MINE");
        EditorExpr mineVar = EditorExpr.getVar("target_ore");
        bMine.setItemIdExpr(mineVar);
        bMine.getArgs().add(mineVar);
        bMine.setCountExpr(EditorExpr.number(-1));
        controller.getDocument().getThreads().get(0).getBody().add(bMine);

        // Register custom instruction definition "my_fn (arg)" and place CALL_CUSTOM with a GET_VAR in arg 0
        controller.getDocument().getCustomDefs().add(new com.macroblocks.uicore.model.EditorCustomDef(
                380, 120, "my_fn",
                java.util.Arrays.asList(
                        com.macroblocks.core.ir.CustomBlockPart.text("my_fn"),
                        com.macroblocks.core.ir.CustomBlockPart.param("arg")
                )
        ));
        EditorBlock callBlk = new EditorBlock("cc_npe", BlockOp.CALL_CUSTOM);
        callBlk.setCustomBlockName("my_fn");
        callBlk.getArgs().add(EditorExpr.getVar("arg_val"));
        controller.getDocument().getThreads().get(0).getBody().add(callBlk);

        // 1. Drag GET_VAR out of BARITONE_MINE slot 0 onto empty canvas -> leaves args[0] == null without crashing
        controller.render(rc, 1200, 600, 900, 500);
        ParamSlot mineSlot = null;
        for (ParamSlot s : controller.getLastLayout().allParamSlots) {
            if (s.getOwnerBlock() == bMine && s.getExprValue() == mineVar) {
                mineSlot = s;
                break;
            }
        }
        assertNotNull(mineSlot);
        double sx = controller.getViewport().worldToScreenX(mineSlot.getBounds().centerX(), controller.getCanvasLeft());
        double sy = controller.getViewport().worldToScreenY(mineSlot.getBounds().centerY(), 0);
        controller.mouseClicked(sx, sy, 0);
        controller.mouseDragged(sx + 240, sy + 160, 0, 240, 160);
        assertDoesNotThrow(() -> controller.mouseReleased(sx + 240, sy + 160, 0));
        assertNull(bMine.getArgs().get(0));
        assertDoesNotThrow(() -> controller.getDocument().toScriptIr());
        assertDoesNotThrow(() -> bMine.deepCopy(true));
        assertEquals("", controller.getDocument().toScriptIr().getThreads().get(0).getBody().get(0).getArgs().get(0).getStringValue());

        // 2. Drag GET_VAR out of CALL_CUSTOM arg 0 onto empty canvas -> leaves args[0] == null without crashing
        controller.render(rc, 1200, 600, 900, 500);
        ParamSlot callSlot = null;
        for (ParamSlot s : controller.getLastLayout().allParamSlots) {
            if (s.getOwnerBlock() == callBlk && s.getExprValue() != null && s.getExprValue().getOp() == ExprOp.GET_VAR) {
                callSlot = s;
                break;
            }
        }
        assertNotNull(callSlot);
        double cx = controller.getViewport().worldToScreenX(callSlot.getBounds().centerX(), controller.getCanvasLeft());
        double cy = controller.getViewport().worldToScreenY(callSlot.getBounds().centerY(), 0);
        controller.mouseClicked(cx, cy, 0);
        controller.mouseDragged(cx + 240, cy + 200, 0, 240, 200);
        assertDoesNotThrow(() -> controller.mouseReleased(cx + 240, cy + 200, 0));
        assertNull(callBlk.getArgs().get(0));
        assertDoesNotThrow(() -> controller.getDocument().toScriptIr());
        assertDoesNotThrow(() -> callBlk.deepCopy(true));
        assertEquals(0.0, controller.getDocument().toScriptIr().getThreads().get(0).getBody().get(1).getArgs().get(0).getNumberValue(), 1e-9);

        // 3. Undo both drags cleanly without NPE
        assertDoesNotThrow(controller::performUndo);
        assertDoesNotThrow(controller::performUndo);
        assertNotNull(controller.getDocument().getThreads().get(0).getBody().get(0).getArgs().get(0));
        assertNotNull(controller.getDocument().getThreads().get(0).getBody().get(1).getArgs().get(0));
    }

    @Test
    void renamingVariablePreservesCustomBlockSignatureAndCanvasPosition() {
        MockEditorHost host = new MockEditorHost();
        BlockEditorController controller = new BlockEditorController(host);
        controller.getDocument().getVariables().add(
                new com.macroblocks.core.ir.VariableDef("speed", com.macroblocks.core.value.ValueType.NUMBER, com.macroblocks.core.value.MacroValue.ofNumber(1.0)));

        com.macroblocks.core.ir.BlockNode bodyNode = com.macroblocks.core.ir.BlockNode.builder("cb_set", BlockOp.SET_VAR)
                .varName("speed")
                .valueExpr(com.macroblocks.core.ir.ExprNode.builder(ExprOp.CONST_NUMBER).numberValue(2.0).build())
                .build();
        List<com.macroblocks.core.ir.CustomBlockPart> sig = java.util.Arrays.asList(
                com.macroblocks.core.ir.CustomBlockPart.text("dash"),
                com.macroblocks.core.ir.CustomBlockPart.param("n")
        );
        com.macroblocks.core.ir.CustomBlockDef def = new com.macroblocks.core.ir.CustomBlockDef(
                "dash",
                java.util.Collections.singletonList(new com.macroblocks.core.ir.CustomBlockParam("n", com.macroblocks.core.value.ValueType.NUMBER)),
                sig,
                java.util.Collections.singletonList(bodyNode),
                320.0,
                180.0,
                true
        );
        controller.getDocument().getCustomBlocks().add(def);

        controller.renameVariableGlobally("speed", "boost");
        com.macroblocks.core.ir.CustomBlockDef updated = controller.getDocument().getCustomBlocks().get(0);
        assertEquals("boost", updated.getBody().get(0).getVarName());
        assertEquals(2, updated.getSignatureParts().size());
        assertEquals("dash", updated.getSignatureParts().get(0).getText());
        assertEquals("n", updated.getSignatureParts().get(1).getText());
        assertTrue(updated.hasCanvasPos());
        assertEquals(320.0, updated.getCanvasX(), 1e-6);
        assertEquals(180.0, updated.getCanvasY(), 1e-6);
    }

    @Test
    void ctrlSSavesAndActivatesConsistentlyWithMenuAndEscSave() {
        MockEditorHost host = new MockEditorHost();
        BlockEditorController controller = new BlockEditorController(host);
        MockRenderContext rc = new MockRenderContext();
        controller.render(rc, 1000, 600, 0, 0);

        controller.keyPressed(UiKeyCodes.KEY_S, UiKeyCodes.MOD_CONTROL);
        assertEquals(1, host.saveCalls);
        assertTrue(host.lastSaveActivate);
    }

    @Test
    void chatRunCommandSupportsTokenCompletionWithoutClosingAndShowsSyntaxError() {
        final java.util.concurrent.atomic.AtomicInteger inspectCalls = new java.util.concurrent.atomic.AtomicInteger();
        MockEditorHost host = new MockEditorHost();
        host.commandInspector = (rawCommand, cursorPos) -> {
            inspectCalls.incrementAndGet();
            if ("/gi".equals(rawCommand)) {
                return new com.macroblocks.uicore.editor.CommandAssistResult(
                        java.util.Collections.singletonList(
                                new com.macroblocks.uicore.editor.CommandAssistResult.Suggestion("give", "", 1, 3)
                        ),
                        "/give <targets> <item>",
                        "命令不完整，请继续输入参数",
                        3
                );
            }
            if ("/give".equals(rawCommand)) {
                return new com.macroblocks.uicore.editor.CommandAssistResult(
                        java.util.Collections.singletonList(
                                new com.macroblocks.uicore.editor.CommandAssistResult.Suggestion("@s", "", 6, 6)
                        ),
                        "/give <targets> <item>",
                        "命令不完整，请继续输入参数",
                        5
                );
            }
            return com.macroblocks.uicore.editor.CommandAssistResult.EMPTY;
        };
        BlockEditorController controller = new BlockEditorController(host);
        EditorBlock chat = new EditorBlock("chat_cmd", BlockOp.CHAT_ACTION);
        chat.setActionMode("RUN_COMMAND");
        chat.setValueExpr(EditorExpr.string("/gi"));
        controller.getDocument().getThreads().get(0).getBody().add(chat);

        MockRenderContext rc = new MockRenderContext();
        controller.render(rc, 1000, 600, 0, 0);

        ParamSlot cmdSlot = null;
        for (ParamSlot s : controller.getLastLayout().allParamSlots) {
            if (s.getOwnerBlock() == chat && s.getGameIdCategory() == com.macroblocks.uicore.editor.GameIdCategory.COMMAND) {
                cmdSlot = s;
                break;
            }
        }
        assertNotNull(cmdSlot);
        double sx = controller.getViewport().worldToScreenX(cmdSlot.getBounds().centerX(), controller.getCanvasLeft());
        double sy = controller.getViewport().worldToScreenY(cmdSlot.getBounds().centerY(), 0);
        controller.mouseClicked(sx, sy, 0);
        controller.mouseReleased(sx, sy, 0);

        assertTrue(controller.isSuggestPopupOpen());
        assertTrue(controller.getActiveCommandAssist().hasError());
        assertTrue(inspectCalls.get() >= 1);

        // Tab applies token-range completion ("/gi" -> "/give") WITHOUT closing inline editor
        controller.keyPressed(UiKeyCodes.KEY_TAB, 0);
        assertEquals("/give", controller.getInlineEditor().getText());
        assertEquals("@s", controller.getActiveSuggestions().get(0).id);

        // Render ensures command assist bar & red outline execute without errors
        assertDoesNotThrow(() -> controller.render(rc, 1000, 600, 0, 0));

        // Enter without navigating suggestions commits the command and closes inline editor
        controller.keyPressed(UiKeyCodes.KEY_ENTER, 0);
        assertEquals("/give", chat.getValueExpr().getStringValue());
        assertFalse(controller.isSuggestPopupOpen());
    }

    @Test
    void searchTabCtrlFFindsBaseAndPreselectedSubOptionsAndEscClearsThenExits() {
        MockEditorHost host = new MockEditorHost();
        BlockEditorController controller = new BlockEditorController(host);
        MockRenderContext rc = new MockRenderContext();
        controller.render(rc, 1000, 600, 0, 0);

        // Highlight 1: Ctrl+F opens SEARCH drawer & focuses input
        controller.keyPressed(UiKeyCodes.KEY_F, UiKeyCodes.MOD_CONTROL);
        assertEquals(BlockEditorController.RailTab.SEARCH, controller.getActiveRailTab());
        assertTrue(controller.isSearchInputFocused());

        // Search English base entry "for"
        for (char c : "for".toCharArray()) {
            controller.charTyped(c);
        }
        assertTrue(controller.getSearchResultCount() >= 1);
        controller.render(rc, 1000, 600, 0, 0);

        // Esc clears non-empty query first
        controller.keyPressed(UiKeyCodes.KEY_ESCAPE, 0);
        assertEquals("", controller.getSearchQuery());
        assertEquals(BlockEditorController.RailTab.SEARCH, controller.getActiveRailTab());

        // Highlight 2: Chinese sub-option search "饥饿" returns pre-selected INFO_PLAYER("HUNGER")
        for (char c : "饥饿".toCharArray()) {
            controller.charTyped(c);
        }
        List<ToolboxPalette.PaletteEntry> hungerResults = controller.getPalette().searchEntries("饥饿");
        boolean foundHunger = false;
        for (ToolboxPalette.PaletteEntry pe : hungerResults) {
            if (pe.getKind() == ToolboxPalette.EntryKind.EXPR
                    && pe.getExprPrototype().getOp() == ExprOp.INFO_PLAYER
                    && "HUNGER".equals(pe.getExprPrototype().getInfoProp())) {
                foundHunger = true;
                break;
            }
        }
        assertTrue(foundHunger);

        // Highlight 2: Chinese sub-option search "破坏" returns pre-selected INTERACT_BLOCK(actionTarget="BREAK")
        List<ToolboxPalette.PaletteEntry> breakResults = controller.getPalette().searchEntries("破坏");
        boolean foundBreak = false;
        for (ToolboxPalette.PaletteEntry pe : breakResults) {
            if (pe.getKind() == ToolboxPalette.EntryKind.BLOCK
                    && pe.getBlockPrototype().getOp() == BlockOp.INTERACT_BLOCK
                    && "BREAK".equals(pe.getBlockPrototype().getActionTarget())) {
                foundBreak = true;
                break;
            }
        }
        assertTrue(foundBreak);

        // Esc clears query, second Esc returns cleanly to previous FLOW tab (no exit dialog)
        controller.keyPressed(UiKeyCodes.KEY_ESCAPE, 0);
        assertEquals("", controller.getSearchQuery());
        controller.keyPressed(UiKeyCodes.KEY_ESCAPE, 0);
        assertEquals(BlockEditorController.RailTab.FLOW, controller.getActiveRailTab());
        assertFalse(controller.isExitConfirmDialogOpen());
    }
}
