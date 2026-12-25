package com.macroblocks.core;

import com.macroblocks.core.bridge.LogLevel;
import com.macroblocks.core.bridge.LogicalKey;
import com.macroblocks.core.ir.IrParser;
import com.macroblocks.core.mock.MockMcBridge;
import com.macroblocks.core.runtime.ExecutionConfig;
import com.macroblocks.core.runtime.LifecycleConfig;
import com.macroblocks.core.runtime.ScriptScheduler;
import com.macroblocks.core.runtime.TickMetrics;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

public class ReentryAndLifecycleTest {

    @Test
    void reentryPoliciesToggleRestartIgnoreLegacyParallelAndPriorityDefault() {
        String json = "{\n"
                + "  \"schemaVersion\": 1,\n"
                + "  \"mcVersion\": \"1.21.10\",\n"
                + "  \"scriptName\": \"reentry\",\n"
                + "  \"variables\": [\n"
                + "    { \"name\": \"restart_runs\", \"type\": \"NUMBER\", \"initialValue\": 0 },\n"
                + "    { \"name\": \"ignore_runs\", \"type\": \"NUMBER\", \"initialValue\": 0 },\n"
                + "    { \"name\": \"legacy_parallel_runs\", \"type\": \"NUMBER\", \"initialValue\": 0 },\n"
                + "    { \"name\": \"chord_runs\", \"type\": \"NUMBER\", \"initialValue\": 0 }\n"
                + "  ],\n"
                + "  \"customBlocks\": [],\n"
                + "  \"threads\": [\n"
                + "    {\n"
                + "      \"id\": \"t_toggle\",\n"
                + "      \"onStart\": { \"triggerType\": \"HOTKEY\", \"hotkey\": \"key.keyboard.1\", \"reentryPolicy\": \"TOGGLE\" },\n"
                + "      \"body\": [ { \"id\": \"a1\", \"op\": \"WHILE\", \"autoYield\": true, \"condition\": true, \"do\": [ { \"id\": \"a2\", \"op\": \"KEY_HOLD\", \"key\": \"FORWARD\", \"ticks\": 1 } ] } ]\n"
                + "    },\n"
                + "    {\n"
                + "      \"id\": \"t_restart\",\n"
                + "      \"onStart\": { \"triggerType\": \"HOTKEY\", \"hotkey\": \"2\", \"reentryPolicy\": \"RESTART\" },\n"
                + "      \"body\": [\n"
                + "        { \"id\": \"b1\", \"op\": \"CHANGE_VAR\", \"name\": \"restart_runs\", \"value\": 1 },\n"
                + "        { \"id\": \"b2\", \"op\": \"WAIT_TICKS\", \"ticks\": 5 }\n"
                + "      ]\n"
                + "    },\n"
                + "    {\n"
                + "      \"id\": \"t_ignore\",\n"
                + "      \"onStart\": { \"triggerType\": \"HOTKEY\", \"hotkey\": \"key.keyboard.3\", \"reentryPolicy\": \"IGNORE\" },\n"
                + "      \"body\": [\n"
                + "        { \"id\": \"c1\", \"op\": \"CHANGE_VAR\", \"name\": \"ignore_runs\", \"value\": 1 },\n"
                + "        { \"id\": \"c2\", \"op\": \"WAIT_TICKS\", \"ticks\": 5 }\n"
                + "      ]\n"
                + "    },\n"
                + "    {\n"
                + "      \"id\": \"t_legacy_parallel\",\n"
                + "      \"onStart\": { \"triggerType\": \"HOTKEY\", \"hotkey\": \"key.keyboard.4\", \"reentryPolicy\": \"PARALLEL\" },\n"
                + "      \"body\": [\n"
                + "        { \"id\": \"d1\", \"op\": \"CHANGE_VAR\", \"name\": \"legacy_parallel_runs\", \"value\": 1 },\n"
                + "        { \"id\": \"d2\", \"op\": \"WAIT_TICKS\", \"ticks\": 5 }\n"
                + "      ]\n"
                + "    },\n"
                + "    {\n"
                + "      \"id\": \"t_chord\",\n"
                + "      \"onStart\": { \"triggerType\": \"HOTKEY\", \"hotkey\": \"LCTRL+G\", \"reentryPolicy\": \"IGNORE\" },\n"
                + "      \"body\": [\n"
                + "        { \"id\": \"e1\", \"op\": \"CHANGE_VAR\", \"name\": \"chord_runs\", \"value\": 1 }\n"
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
        com.macroblocks.core.ir.ScriptIr parsed = IrParser.parse(json);
        assertEquals(0, parsed.getThreads().get(0).getOnStart().getPriority());
        assertEquals(com.macroblocks.core.ir.ReentryPolicy.IGNORE, parsed.getThreads().get(3).getOnStart().getReentryPolicy());
        scheduler.loadScript(parsed);

        // TOGGLE with legacy key.keyboard.1 matched by physical token "1"
        scheduler.onHotkeyPressed("key.keyboard.1", "1");
        scheduler.tick();
        assertTrue(bridge.isVirtualKeyDown(LogicalKey.FORWARD));
        scheduler.onHotkeyPressed("key.keyboard.1", "1");
        scheduler.tick();
        assertFalse(bridge.isVirtualKeyDown(LogicalKey.FORWARD));

        // RESTART with physical token "2": increments again when re-triggered mid-wait
        scheduler.onHotkeyPressed("key.keyboard.2", "2");
        scheduler.tick();
        assertEquals(1.0, scheduler.getVariableStore().get("restart_runs").asNumber());
        scheduler.onHotkeyPressed("key.keyboard.2", "2");
        scheduler.tick();
        assertEquals(2.0, scheduler.getVariableStore().get("restart_runs").asNumber());

        // IGNORE: ignores re-trigger while active
        scheduler.onHotkeyPressed("key.keyboard.3", "3");
        scheduler.tick();
        scheduler.onHotkeyPressed("key.keyboard.3", "3");
        scheduler.tick();
        assertEquals(1.0, scheduler.getVariableStore().get("ignore_runs").asNumber());

        // Legacy PARALLEL falls back to IGNORE (single instance)
        scheduler.onHotkeyPressed("key.keyboard.4", "4");
        scheduler.onHotkeyPressed("key.keyboard.4", "4");
        scheduler.tick();
        assertEquals(1.0, scheduler.getVariableStore().get("legacy_parallel_runs").asNumber());

        // Chord hotkey LCTRL+G requires LCTRL held when G is pressed
        scheduler.onHotkeyPressed("key.keyboard.g", "G");
        scheduler.tick();
        assertEquals(0.0, scheduler.getVariableStore().get("chord_runs").asNumber());
        bridge.setPhysicalKeyDown("LCTRL", true);
        scheduler.onHotkeyPressed("key.keyboard.g", "G");
        scheduler.tick();
        assertEquals(1.0, scheduler.getVariableStore().get("chord_runs").asNumber());
    }

    @Test
    void broadcastAndOnConditionTriggersWork() {
        String json = "{\n"
                + "  \"schemaVersion\": 1,\n"
                + "  \"mcVersion\": \"1.21.10\",\n"
                + "  \"scriptName\": \"triggers\",\n"
                + "  \"variables\": [\n"
                + "    { \"name\": \"msg_received\", \"type\": \"BOOLEAN\", \"initialValue\": false },\n"
                + "    { \"name\": \"low_hp_count\", \"type\": \"NUMBER\", \"initialValue\": 0 }\n"
                + "  ],\n"
                + "  \"customBlocks\": [],\n"
                + "  \"threads\": [\n"
                + "    {\n"
                + "      \"id\": \"sender\",\n"
                + "      \"onStart\": { \"triggerType\": \"ON_SCRIPT_LOAD\", \"priority\": 5 },\n"
                + "      \"body\": [ { \"id\": \"m1\", \"op\": \"BROADCAST\", \"message\": \"go_now\" } ]\n"
                + "    },\n"
                + "    {\n"
                + "      \"id\": \"receiver\",\n"
                + "      \"onStart\": { \"triggerType\": \"ON_MESSAGE\", \"messageName\": \"go_now\", \"reentryPolicy\": \"IGNORE\", \"priority\": 5 },\n"
                + "      \"body\": [ { \"id\": \"m2\", \"op\": \"SET_VAR\", \"name\": \"msg_received\", \"value\": true } ]\n"
                + "    },\n"
                + "    {\n"
                + "      \"id\": \"cond_guard\",\n"
                + "      \"onStart\": {\n"
                + "        \"triggerType\": \"ON_CONDITION\",\n"
                + "        \"condition\": { \"op\": \"LT\", \"left\": { \"op\": \"GET_PLAYER_HEALTH\" }, \"right\": 6 },\n"
                + "        \"reentryPolicy\": \"IGNORE\",\n"
                + "        \"priority\": 5\n"
                + "      },\n"
                + "      \"body\": [ { \"id\": \"c1\", \"op\": \"CHANGE_VAR\", \"name\": \"low_hp_count\", \"value\": 1 } ]\n"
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

        // Tick 1: sender broadcasts, receiver runs on next tick
        scheduler.tick();
        scheduler.tick();
        assertTrue(scheduler.getVariableStore().get("msg_received").asBoolean());
        assertEquals(0.0, scheduler.getVariableStore().get("low_hp_count").asNumber());

        // Rising edge on ON_CONDITION
        bridge.setPlayerHealth(4.0f);
        scheduler.tick();
        scheduler.tick();
        assertEquals(1.0, scheduler.getVariableStore().get("low_hp_count").asNumber());

        // Remains true: should not re-fire until condition resets to false and rises again
        scheduler.tick();
        assertEquals(1.0, scheduler.getVariableStore().get("low_hp_count").asNumber());
    }

    @Test
    void killSwitchGuiPauseUnfocusPauseAndWorldLeave() {
        String json = "{\n"
                + "  \"schemaVersion\": 1,\n"
                + "  \"mcVersion\": \"1.21.10\",\n"
                + "  \"scriptName\": \"lifecycle\",\n"
                + "  \"variables\": [ { \"name\": \"ticks\", \"type\": \"NUMBER\", \"initialValue\": 0 } ],\n"
                + "  \"customBlocks\": [],\n"
                + "  \"threads\": [\n"
                + "    {\n"
                + "      \"id\": \"runner\",\n"
                + "      \"onStart\": { \"triggerType\": \"ON_SCRIPT_LOAD\", \"priority\": 5 },\n"
                + "      \"body\": [\n"
                + "        {\n"
                + "          \"id\": \"w1\",\n"
                + "          \"op\": \"WHILE\",\n"
                + "          \"autoYield\": true,\n"
                + "          \"condition\": true,\n"
                + "          \"do\": [\n"
                + "            { \"id\": \"c1\", \"op\": \"CHANGE_VAR\", \"name\": \"ticks\", \"value\": 1 },\n"
                + "            { \"id\": \"k1\", \"op\": \"KEY_HOLD\", \"key\": \"FORWARD\", \"ticks\": 1 }\n"
                + "          ]\n"
                + "        }\n"
                + "      ]\n"
                + "    }\n"
                + "  ]\n"
                + "}";

        MockMcBridge bridge = new MockMcBridge();
        ScriptScheduler scheduler = new ScriptScheduler(bridge, ExecutionConfig.defaults(), LifecycleConfig.defaults(), () -> 0L);
        scheduler.loadScript(IrParser.parse(json));

        scheduler.tick();
        assertTrue(bridge.isVirtualKeyDown(LogicalKey.FORWARD));
        assertEquals(1.0, scheduler.getVariableStore().get("ticks").asNumber());

        // GUI open suppresses world key outputs while keeping thread alive
        bridge.setGuiOpen(true);
        scheduler.tick();
        assertFalse(bridge.isVirtualKeyDown(LogicalKey.FORWARD));
        assertEquals(2.0, scheduler.getVariableStore().get("ticks").asNumber());

        // Window unfocused pauses execution completely (default PAUSE)
        bridge.setGuiOpen(false);
        bridge.setWindowFocused(false);
        TickMetrics pausedMetrics = scheduler.tick();
        assertTrue(pausedMetrics.isPausedByLifecycle());
        assertEquals(2.0, scheduler.getVariableStore().get("ticks").asNumber());

        // Refocus resumes
        bridge.setWindowFocused(true);
        scheduler.tick();
        assertTrue(bridge.isVirtualKeyDown(LogicalKey.FORWARD));
        assertEquals(3.0, scheduler.getVariableStore().get("ticks").asNumber());

        // Kill switch (F8) immediately halts all threads & releases keys
        scheduler.emergencyStop();
        assertFalse(bridge.isVirtualKeyDown(LogicalKey.FORWARD));
        assertTrue(scheduler.getThreadSnapshots().isEmpty());
        assertTrue(bridge.hasLog(LogLevel.WARN, "Kill Switch"));

        // World leave / death stops threads
        scheduler.loadScript(IrParser.parse(json));
        scheduler.tick();
        assertTrue(bridge.isVirtualKeyDown(LogicalKey.FORWARD));
        scheduler.onWorldLeaveOrDeath();
        assertFalse(bridge.isVirtualKeyDown(LogicalKey.FORWARD));
        assertTrue(scheduler.getThreadSnapshots().isEmpty());
    }
}
