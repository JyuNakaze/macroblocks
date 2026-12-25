package com.macroblocks.core;

import com.macroblocks.core.bridge.LogicalKey;
import com.macroblocks.core.ir.IrParser;
import com.macroblocks.core.mock.MockMcBridge;
import com.macroblocks.core.runtime.ExecutionConfig;
import com.macroblocks.core.runtime.GasCosts;
import com.macroblocks.core.runtime.LifecycleConfig;
import com.macroblocks.core.runtime.ScriptScheduler;
import com.macroblocks.core.runtime.ThreadState;
import com.macroblocks.core.runtime.TickMetrics;
import org.junit.jupiter.api.Test;

import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.*;

public class SchedulerGuardrailsAndScenarioTest {

    @Test
    void idleWhileAutoYieldsAndFullSpeedLoopsAreBoundedByGasWithoutStarvingOthers() {
        String json = "{\n"
                + "  \"schemaVersion\": 1,\n"
                + "  \"mcVersion\": \"1.21.10\",\n"
                + "  \"scriptName\": \"loop_guardrails\",\n"
                + "  \"variables\": [\n"
                + "    { \"name\": \"repeat_count\", \"type\": \"NUMBER\", \"initialValue\": 0 },\n"
                + "    { \"name\": \"fast_count\", \"type\": \"NUMBER\", \"initialValue\": 0 },\n"
                + "    { \"name\": \"other_count\", \"type\": \"NUMBER\", \"initialValue\": 0 }\n"
                + "  ],\n"
                + "  \"customBlocks\": [],\n"
                + "  \"threads\": [\n"
                + "    {\n"
                + "      \"id\": \"t_idle_while\",\n"
                + "      \"onStart\": { \"triggerType\": \"ON_SCRIPT_LOAD\", \"priority\": 5 },\n"
                + "      \"body\": [\n"
                + "        {\n"
                + "          \"id\": \"w_idle\",\n"
                + "          \"op\": \"WHILE\",\n"
                + "          \"condition\": true,\n"
                + "          \"do\": [\n"
                + "            {\n"
                + "              \"id\": \"if_never\",\n"
                + "              \"op\": \"IF\",\n"
                + "              \"condition\": { \"op\": \"LT\", \"left\": { \"op\": \"GET_PLAYER_HUNGER\" }, \"right\": 5 },\n"
                + "              \"do\": [ { \"id\": \"c1\", \"op\": \"CHANGE_VAR\", \"name\": \"other_count\", \"value\": 1 } ]\n"
                + "            }\n"
                + "          ]\n"
                + "        }\n"
                + "      ]\n"
                + "    },\n"
                + "    {\n"
                + "      \"id\": \"t_repeat\",\n"
                + "      \"onStart\": { \"triggerType\": \"ON_SCRIPT_LOAD\", \"priority\": 6 },\n"
                + "      \"body\": [\n"
                + "        {\n"
                + "          \"id\": \"r1\",\n"
                + "          \"op\": \"REPEAT\",\n"
                + "          \"count\": 10,\n"
                + "          \"do\": [ { \"id\": \"cr\", \"op\": \"CHANGE_VAR\", \"name\": \"repeat_count\", \"value\": 1 } ]\n"
                + "        }\n"
                + "      ]\n"
                + "    },\n"
                + "    {\n"
                + "      \"id\": \"t_fast\",\n"
                + "      \"onStart\": { \"triggerType\": \"HOTKEY\", \"hotkey\": \"key.fast\", \"priority\": 10 },\n"
                + "      \"body\": [\n"
                + "        {\n"
                + "          \"id\": \"w_fast\",\n"
                + "          \"op\": \"WHILE\",\n"
                + "          \"condition\": true,\n"
                + "          \"do\": [ { \"id\": \"c2\", \"op\": \"CHANGE_VAR\", \"name\": \"fast_count\", \"value\": 1 } ]\n"
                + "        }\n"
                + "      ]\n"
                + "    },\n"
                + "    {\n"
                + "      \"id\": \"t_other\",\n"
                + "      \"onStart\": { \"triggerType\": \"HOTKEY\", \"hotkey\": \"key.fast\", \"priority\": 1 },\n"
                + "      \"body\": [\n"
                + "        { \"id\": \"c3\", \"op\": \"CHANGE_VAR\", \"name\": \"other_count\", \"value\": 1 }\n"
                + "      ]\n"
                + "    }\n"
                + "  ]\n"
                + "}";

        MockMcBridge bridge = new MockMcBridge();
        bridge.setPlayerHunger(20);
        ScriptScheduler scheduler = new ScriptScheduler(
                bridge,
                ExecutionConfig.defaults(),
                LifecycleConfig.defaults(),
                () -> 0L
        );
        scheduler.loadScript(IrParser.parse(json));

        // First tick: REPEAT finishes all 10 iterations at full speed; idle WHILE yields after 1 check without hitting Gas limit!
        TickMetrics m1 = scheduler.tick();
        assertFalse(m1.isHitGasLimit());
        assertEquals(10.0, scheduler.getVariableStore().get("repeat_count").asNumber());
        for (int i = 0; i < 3; i++) {
            TickMetrics m = scheduler.tick();
            assertFalse(m.isHitGasLimit());
            assertTrue(m.getGasUsed() < 10);
        }

        // Trigger high-priority infinite variable-mutating loop + low-priority sibling
        scheduler.onHotkeyPressed("key.fast");
        TickMetrics fastMetrics = scheduler.tick();
        assertTrue(fastMetrics.isHitGasLimit());
        assertEquals(100, fastMetrics.getGasUsed());
        assertTrue(scheduler.getVariableStore().get("fast_count").asNumber() > 10.0);
        // Low-priority sibling must NOT be starved!
        assertEquals(1.0, scheduler.getVariableStore().get("other_count").asNumber());
    }

    @Test
    void wallClockCutoffStopsTickAt1Point5MillisDeterministicallyAndRealTime() {
        String json = "{\n"
                + "  \"schemaVersion\": 1,\n"
                + "  \"mcVersion\": \"1.21.10\",\n"
                + "  \"scriptName\": \"time_cutoff\",\n"
                + "  \"variables\": [ { \"name\": \"iters\", \"type\": \"NUMBER\", \"initialValue\": 0 } ],\n"
                + "  \"customBlocks\": [],\n"
                + "  \"threads\": [\n"
                + "    {\n"
                + "      \"id\": \"t_spin\",\n"
                + "      \"onStart\": { \"triggerType\": \"ON_SCRIPT_LOAD\", \"priority\": 5 },\n"
                + "      \"body\": [\n"
                + "        {\n"
                + "          \"id\": \"w1\",\n"
                + "          \"op\": \"WHILE\",\n"
                + "          \"autoYield\": false,\n"
                + "          \"condition\": true,\n"
                + "          \"do\": [ { \"id\": \"c1\", \"op\": \"CHANGE_VAR\", \"name\": \"iters\", \"value\": 1 } ]\n"
                + "        }\n"
                + "      ]\n"
                + "    }\n"
                + "  ]\n"
                + "}";

        // 1. Deterministic fake clock test: each clock read advances 400_000 ns (0.4ms)
        AtomicLong fakeTime = new AtomicLong(1_000_000L);
        MockMcBridge bridge = new MockMcBridge();
        ScriptScheduler fakeClockScheduler = new ScriptScheduler(
                bridge,
                ExecutionConfig.builder().gasBudgetPerTick(100_000).maxTickDurationNanos(1_500_000L).build(),
                LifecycleConfig.defaults(),
                () -> fakeTime.addAndGet(400_000L)
        );
        fakeClockScheduler.loadScript(IrParser.parse(json));
        TickMetrics m = fakeClockScheduler.tick();
        assertTrue(m.isHitTimeLimit());
        assertFalse(m.isHitGasLimit());
        assertTrue(m.getDurationNanos() >= 1_500_000L);

        // 2. Real System.nanoTime() cutoff test with huge gas budget
        ScriptScheduler realClockScheduler = new ScriptScheduler(
                bridge,
                ExecutionConfig.builder().gasBudgetPerTick(10_000_000).maxTickDurationNanos(1_500_000L).build(),
                LifecycleConfig.defaults()
        );
        realClockScheduler.loadScript(IrParser.parse(json));
        realClockScheduler.tick();
        TickMetrics realMetrics = realClockScheduler.tick();
        assertTrue(realMetrics.isHitTimeLimit());
        assertTrue(realMetrics.getDurationNanos() < 50_000_000L);
    }

    @Test
    void weightedGasChargesHigherCostsForInventoryAndRaycast() {
        String json = "{\n"
                + "  \"schemaVersion\": 1,\n"
                + "  \"mcVersion\": \"1.21.10\",\n"
                + "  \"scriptName\": \"weighted_gas\",\n"
                + "  \"variables\": [\n"
                + "    { \"name\": \"slot\", \"type\": \"NUMBER\", \"initialValue\": -1 },\n"
                + "    { \"name\": \"blk\", \"type\": \"STRING\", \"initialValue\": \"\" }\n"
                + "  ],\n"
                + "  \"customBlocks\": [],\n"
                + "  \"threads\": [\n"
                + "    {\n"
                + "      \"id\": \"t_scan\",\n"
                + "      \"onStart\": { \"triggerType\": \"ON_SCRIPT_LOAD\", \"priority\": 5 },\n"
                + "      \"body\": [\n"
                + "        { \"id\": \"s1\", \"op\": \"SET_VAR\", \"name\": \"slot\", \"value\": { \"op\": \"FIND_INVENTORY_SLOT\", \"itemId\": \"minecraft:diamond\" } },\n"
                + "        { \"id\": \"s2\", \"op\": \"SET_VAR\", \"name\": \"blk\", \"value\": { \"op\": \"GET_TARGETED_BLOCK\", \"maxDistance\": 4.5 } }\n"
                + "      ]\n"
                + "    }\n"
                + "  ]\n"
                + "}";

        MockMcBridge bridge = new MockMcBridge();
        bridge.setInventoryItem(18, "minecraft:diamond");
        bridge.setTargetedBlockId("minecraft:stone");
        ScriptScheduler scheduler = new ScriptScheduler(
                bridge,
                ExecutionConfig.defaults(),
                LifecycleConfig.defaults(),
                () -> 0L
        );
        scheduler.loadScript(IrParser.parse(json));

        TickMetrics metrics = scheduler.tick();
        assertEquals(GasCosts.DEEP_INVENTORY_SCAN + GasCosts.RAYCAST, metrics.getGasUsed());
        assertEquals(18.0, scheduler.getVariableStore().get("slot").asNumber());
        assertEquals("minecraft:stone", scheduler.getVariableStore().get("blk").asString());
    }

    @Test
    void endToEndAutoWalkAndEatFromIrSchema() {
        MockMcBridge bridge = new MockMcBridge();
        bridge.setPlayerHunger(20);
        ScriptScheduler scheduler = new ScriptScheduler(
                bridge,
                ExecutionConfig.builder().itemPollIntervalTicks(1).build(),
                LifecycleConfig.defaults(),
                () -> 0L
        );
        scheduler.loadScript(IrParser.parse(JsonAndIrParserTest.AUTO_WALK_AND_EAT_JSON));

        // Start walking via hotkey G
        scheduler.onHotkeyPressed("key.keyboard.g");
        for (int t = 0; t < 5; t++) {
            scheduler.tick();
            bridge.recordTickSnapshot();
            // Zero 1-tick gaps in continuous FORWARD hold!
            assertTrue(bridge.isVirtualKeyDown(LogicalKey.FORWARD), "FORWARD dropped on tick " + t);
            assertFalse(bridge.isVirtualKeyDown(LogicalKey.USE));
        }

        // Hunger drops below 14, but cooked_beef is not yet in hotbar -> WAITING_ITEM
        bridge.setPlayerHunger(10);
        scheduler.tick();
        assertEquals(ThreadState.WAITING_ITEM, scheduler.getThreadSnapshots().stream()
                .filter(s -> "thread_eat".equals(s.getThreadDefId()))
                .findFirst()
                .orElseThrow(AssertionError::new)
                .getState());

        // Beef appears in hotbar slot 3 -> selects slot 3 and holds USE for 36 ticks
        bridge.setHotbarItem(3, "minecraft:cooked_beef");
        scheduler.tick();
        scheduler.tick();
        assertEquals(3, bridge.getSelectedHotbarSlot());
        assertTrue(bridge.isVirtualKeyDown(LogicalKey.USE));
        assertTrue(bridge.isVirtualKeyDown(LogicalKey.FORWARD));

        // Restore hunger after eating finishes (35 more ticks)
        bridge.setPlayerHunger(20);
        for (int i = 0; i < 35; i++) {
            scheduler.tick();
            assertTrue(bridge.isVirtualKeyDown(LogicalKey.USE), "USE dropped early at tick " + i);
        }
        scheduler.tick();
        assertFalse(bridge.isVirtualKeyDown(LogicalKey.USE));

        // Toggle walk off via hotkey G
        scheduler.onHotkeyPressed("key.keyboard.g");
        scheduler.tick();
        assertFalse(bridge.isVirtualKeyDown(LogicalKey.FORWARD));
    }
}
