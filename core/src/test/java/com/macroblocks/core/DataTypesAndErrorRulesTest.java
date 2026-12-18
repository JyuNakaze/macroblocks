package com.macroblocks.core;

import com.macroblocks.core.bridge.LogLevel;
import com.macroblocks.core.bridge.Vec3d;
import com.macroblocks.core.ir.IrParser;
import com.macroblocks.core.ir.ScriptIr;
import com.macroblocks.core.mock.MockMcBridge;
import com.macroblocks.core.runtime.ExecutionConfig;
import com.macroblocks.core.runtime.LifecycleConfig;
import com.macroblocks.core.runtime.ScriptScheduler;
import com.macroblocks.core.runtime.ThreadSnapshot;
import com.macroblocks.core.runtime.ThreadState;
import com.macroblocks.core.value.MacroList;
import com.macroblocks.core.value.MacroValue;
import com.macroblocks.core.value.ValueType;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

public class DataTypesAndErrorRulesTest {

    @Test
    void supportsAllFiveTypesAndVec3Arithmetic() {
        String json = "{\n"
                + "  \"schemaVersion\": 1,\n"
                + "  \"mcVersion\": \"1.21.10\",\n"
                + "  \"scriptName\": \"types_test\",\n"
                + "  \"variables\": [\n"
                + "    { \"name\": \"num\", \"type\": \"NUMBER\", \"initialValue\": 0 },\n"
                + "    { \"name\": \"flag\", \"type\": \"BOOLEAN\", \"initialValue\": false },\n"
                + "    { \"name\": \"txt\", \"type\": \"STRING\", \"initialValue\": \"\" },\n"
                + "    { \"name\": \"vec\", \"type\": \"VECTOR3\", \"initialValue\": [1, 2, 3] },\n"
                + "    { \"name\": \"lst\", \"type\": \"LIST\", \"initialValue\": [] }\n"
                + "  ],\n"
                + "  \"customBlocks\": [],\n"
                + "  \"threads\": [\n"
                + "    {\n"
                + "      \"id\": \"t1\",\n"
                + "      \"onStart\": { \"triggerType\": \"ON_SCRIPT_LOAD\", \"priority\": 5 },\n"
                + "      \"body\": [\n"
                + "        { \"id\": \"b1\", \"op\": \"SET_VAR\", \"name\": \"num\", \"value\": { \"op\": \"DIV\", \"left\": 10, \"right\": 0 } },\n"
                + "        { \"id\": \"b2\", \"op\": \"SET_VAR\", \"name\": \"flag\", \"value\": { \"op\": \"EQ\", \"left\": { \"op\": \"MOD\", \"left\": 7, \"right\": 0 }, \"right\": 0 } },\n"
                + "        { \"id\": \"b3\", \"op\": \"SET_VAR\", \"name\": \"txt\", \"value\": { \"op\": \"CONCAT\", \"left\": \"pos=\", \"right\": { \"op\": \"VEC3_Y\", \"value\": { \"op\": \"GET_VAR\", \"name\": \"vec\" } } } },\n"
                + "        { \"id\": \"b4\", \"op\": \"SET_VAR\", \"name\": \"vec\", \"value\": { \"op\": \"VEC3_ADD\", \"left\": { \"op\": \"GET_VAR\", \"name\": \"vec\" }, \"right\": { \"op\": \"CONST_VEC3\", \"x\": 3, \"y\": 4, \"z\": 5 } } },\n"
                + "        { \"id\": \"b5\", \"op\": \"LIST_APPEND\", \"name\": \"lst\", \"value\": \"ok\" }\n"
                + "      ]\n"
                + "    }\n"
                + "  ]\n"
                + "}";

        MockMcBridge bridge = new MockMcBridge();
        ScriptScheduler scheduler = new ScriptScheduler(
                bridge,
                ExecutionConfig.defaults(),
                LifecycleConfig.defaults(),
                () -> 0L
        );
        scheduler.loadScript(IrParser.parse(json));
        scheduler.tick();

        assertEquals(0.0, scheduler.getVariableStore().get("num").asNumber());
        assertTrue(scheduler.getVariableStore().get("flag").asBoolean());
        assertEquals("pos=2", scheduler.getVariableStore().get("txt").asString());
        assertEquals(new Vec3d(4.0, 6.0, 8.0), scheduler.getVariableStore().get("vec").asVector3());
        assertEquals(1, scheduler.getVariableStore().get("lst").asList().size());
        assertEquals("ok", scheduler.getVariableStore().get("lst").asList().get(0, null).asString());
    }

    @Test
    void listFifoEvictionAndOutOfBoundsWarnings() {
        MacroList defaultCapList = new MacroList();
        assertEquals(1024, defaultCapList.getMaxCapacity());
        for (int i = 0; i < 1030; i++) {
            defaultCapList.append(MacroValue.ofNumber(i));
        }
        assertEquals(1024, defaultCapList.size());
        assertEquals(6.0, defaultCapList.get(0, null).asNumber());
        assertEquals(1029.0, defaultCapList.get(1023, null).asNumber());

        List<String> warnings = new ArrayList<String>();
        MacroValue oob = defaultCapList.get(-1, warnings::add);
        assertEquals(ValueType.NUMBER, oob.getType());
        assertEquals(0.0, oob.asNumber());
        assertEquals(1, warnings.size());

        assertFalse(defaultCapList.set(5000, MacroValue.ofNumber(99.0), warnings::add));
        assertEquals(2, warnings.size());

        // Test runtime OOB warning through IMcBridge
        String json = "{\n"
                + "  \"schemaVersion\": 1,\n"
                + "  \"mcVersion\": \"1.21.10\",\n"
                + "  \"scriptName\": \"list_oob\",\n"
                + "  \"variables\": [\n"
                + "    { \"name\": \"lst\", \"type\": \"LIST\", \"maxCapacity\": 3, \"initialValue\": [1, 2, 3, 4] },\n"
                + "    { \"name\": \"readVal\", \"type\": \"NUMBER\", \"initialValue\": 99 }\n"
                + "  ],\n"
                + "  \"customBlocks\": [],\n"
                + "  \"threads\": [\n"
                + "    {\n"
                + "      \"id\": \"t1\",\n"
                + "      \"onStart\": { \"triggerType\": \"ON_SCRIPT_LOAD\", \"priority\": 5 },\n"
                + "      \"body\": [\n"
                + "        { \"id\": \"b1\", \"op\": \"SET_VAR\", \"name\": \"readVal\", \"value\": { \"op\": \"LIST_GET\", \"name\": \"lst\", \"index\": 10 } },\n"
                + "        { \"id\": \"b2\", \"op\": \"LIST_SET\", \"name\": \"lst\", \"index\": 10, \"value\": 42 }\n"
                + "      ]\n"
                + "    }\n"
                + "  ]\n"
                + "}";
        MockMcBridge bridge = new MockMcBridge();
        ScriptScheduler scheduler = new ScriptScheduler(
                bridge,
                ExecutionConfig.defaults(),
                LifecycleConfig.defaults(),
                () -> 0L
        );
        scheduler.loadScript(IrParser.parse(json));
        scheduler.tick();

        MacroList runtimeList = scheduler.getVariableStore().get("lst").asList();
        assertEquals(3, runtimeList.size());
        assertEquals(2.0, runtimeList.get(0, null).asNumber());
        assertEquals(0.0, scheduler.getVariableStore().get("readVal").asNumber());
        assertTrue(bridge.hasLog(LogLevel.DEBUG, "out of bounds"));
    }

    @Test
    void recursionDepth64SucceedsAndExceedingHaltsOnlyOffendingThread() {
        String json = "{\n"
                + "  \"schemaVersion\": 1,\n"
                + "  \"mcVersion\": \"1.21.10\",\n"
                + "  \"scriptName\": \"recursion_test\",\n"
                + "  \"variables\": [\n"
                + "    { \"name\": \"limit\", \"type\": \"NUMBER\", \"initialValue\": 64 },\n"
                + "    { \"name\": \"sibling_ticks\", \"type\": \"NUMBER\", \"initialValue\": 0 }\n"
                + "  ],\n"
                + "  \"customBlocks\": [\n"
                + "    {\n"
                + "      \"name\": \"recurse\",\n"
                + "      \"params\": [{\"name\": \"depth\", \"type\": \"NUMBER\"}],\n"
                + "      \"body\": [\n"
                + "        {\n"
                + "          \"id\": \"r1\",\n"
                + "          \"op\": \"IF\",\n"
                + "          \"condition\": { \"op\": \"LT\", \"left\": { \"op\": \"GET_VAR\", \"name\": \"depth\" }, \"right\": { \"op\": \"GET_VAR\", \"name\": \"limit\" } },\n"
                + "          \"do\": [\n"
                + "            { \"id\": \"r2\", \"op\": \"CALL_CUSTOM\", \"name\": \"recurse\", \"args\": [ { \"op\": \"ADD\", \"left\": { \"op\": \"GET_VAR\", \"name\": \"depth\" }, \"right\": 1 } ] }\n"
                + "          ]\n"
                + "        }\n"
                + "      ]\n"
                + "    }\n"
                + "  ],\n"
                + "  \"threads\": [\n"
                + "    {\n"
                + "      \"id\": \"t_rec\",\n"
                + "      \"onStart\": { \"triggerType\": \"HOTKEY\", \"hotkey\": \"key.keyboard.r\", \"reentryPolicy\": \"RESTART\", \"priority\": 5 },\n"
                + "      \"body\": [\n"
                + "        { \"id\": \"c0\", \"op\": \"CALL_CUSTOM\", \"name\": \"recurse\", \"args\": [1] }\n"
                + "      ]\n"
                + "    },\n"
                + "    {\n"
                + "      \"id\": \"t_sib\",\n"
                + "      \"onStart\": { \"triggerType\": \"ON_SCRIPT_LOAD\", \"priority\": 5 },\n"
                + "      \"body\": [\n"
                + "        {\n"
                + "          \"id\": \"s1\",\n"
                + "          \"op\": \"WHILE\",\n"
                + "          \"autoYield\": true,\n"
                + "          \"condition\": true,\n"
                + "          \"do\": [\n"
                + "            { \"id\": \"s2\", \"op\": \"CHANGE_VAR\", \"name\": \"sibling_ticks\", \"value\": 1 }\n"
                + "          ]\n"
                + "        }\n"
                + "      ]\n"
                + "    }\n"
                + "  ]\n"
                + "}";

        ScriptIr ir = IrParser.parse(json);
        MockMcBridge bridge = new MockMcBridge();
        ScriptScheduler scheduler = new ScriptScheduler(
                bridge,
                ExecutionConfig.builder().gasBudgetPerTick(500).build(),
                LifecycleConfig.defaults(),
                () -> 0L
        );
        scheduler.loadScript(ir);

        // Depth 64 must succeed cleanly without error.
        scheduler.onHotkeyPressed("key.keyboard.r");
        scheduler.tick();
        for (ThreadSnapshot snap : scheduler.getThreadSnapshots()) {
            assertNotEquals(ThreadState.ERROR, snap.getState());
        }

        // Depth 65 must fail ONLY t_rec with ERROR, while sibling t_sib keeps running.
        scheduler.getVariableStore().set("limit", MacroValue.ofNumber(65));
        double beforeSibling = scheduler.getVariableStore().get("sibling_ticks").asNumber();
        scheduler.onHotkeyPressed("key.keyboard.r");
        scheduler.tick();
        scheduler.tick();

        ThreadSnapshot recSnap = null;
        ThreadSnapshot sibSnap = null;
        for (ThreadSnapshot snap : scheduler.getThreadSnapshots()) {
            if ("t_rec".equals(snap.getThreadDefId())) {
                recSnap = snap;
            } else if ("t_sib".equals(snap.getThreadDefId())) {
                sibSnap = snap;
            }
        }
        assertNotNull(recSnap);
        assertEquals(ThreadState.ERROR, recSnap.getState());
        assertTrue(bridge.hasLog(LogLevel.ERROR, "Max recursion depth"));
        assertNotNull(sibSnap);
        assertNotEquals(ThreadState.ERROR, sibSnap.getState());
        assertTrue(scheduler.getVariableStore().get("sibling_ticks").asNumber() > beforeSibling);
    }

    @Test
    void selectItemEntersWaitingItemUntilItemAppearsInHotbar() {
        String json = "{\n"
                + "  \"schemaVersion\": 1,\n"
                + "  \"mcVersion\": \"1.21.10\",\n"
                + "  \"scriptName\": \"wait_item\",\n"
                + "  \"variables\": [\n"
                + "    { \"name\": \"done\", \"type\": \"BOOLEAN\", \"initialValue\": false }\n"
                + "  ],\n"
                + "  \"customBlocks\": [],\n"
                + "  \"threads\": [\n"
                + "    {\n"
                + "      \"id\": \"t_item\",\n"
                + "      \"onStart\": { \"triggerType\": \"ON_SCRIPT_LOAD\", \"priority\": 5 },\n"
                + "      \"body\": [\n"
                + "        { \"id\": \"i1\", \"op\": \"SELECT_ITEM\", \"itemId\": \"minecraft:cooked_beef\" },\n"
                + "        { \"id\": \"i2\", \"op\": \"SET_VAR\", \"name\": \"done\", \"value\": true }\n"
                + "      ]\n"
                + "    }\n"
                + "  ]\n"
                + "}";

        MockMcBridge bridge = new MockMcBridge();
        ScriptScheduler scheduler = new ScriptScheduler(
                bridge,
                ExecutionConfig.builder().itemPollIntervalTicks(2).build(),
                LifecycleConfig.defaults(),
                () -> 0L
        );
        scheduler.loadScript(IrParser.parse(json));

        scheduler.tick();
        assertFalse(scheduler.getVariableStore().get("done").asBoolean());
        assertEquals(1, scheduler.getThreadSnapshots().size());
        assertEquals(ThreadState.WAITING_ITEM, scheduler.getThreadSnapshots().get(0).getState());
        assertEquals("minecraft:cooked_beef", scheduler.getThreadSnapshots().get(0).getWaitingItemId());

        // Still missing on poll cooldown
        scheduler.tick();
        assertFalse(scheduler.getVariableStore().get("done").asBoolean());

        // Put beef in hotbar slot 4 and advance past poll cooldown
        bridge.setHotbarItem(4, "minecraft:cooked_beef");
        scheduler.tick();
        scheduler.tick();

        assertEquals(4, bridge.getSelectedHotbarSlot());
        assertTrue(scheduler.getVariableStore().get("done").asBoolean());
        assertTrue(scheduler.getThreadSnapshots().isEmpty());
    }
}
