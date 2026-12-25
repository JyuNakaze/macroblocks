package com.macroblocks.core;

import com.macroblocks.core.bridge.LogicalKey;
import com.macroblocks.core.ir.IrParser;
import com.macroblocks.core.mock.MockMcBridge;
import com.macroblocks.core.runtime.ExecutionConfig;
import com.macroblocks.core.runtime.InputArbitrator;
import com.macroblocks.core.runtime.LifecycleConfig;
import com.macroblocks.core.runtime.ScriptScheduler;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

public class InputArbitratorAndPriorityTest {

    @Test
    void playerAlwaysWinsOnSameKeyOpposingKeyAndCamera() {
        MockMcBridge bridge = new MockMcBridge();
        InputArbitrator arbitrator = new InputArbitrator();

        // Same key conflict: player holds FORWARD while script requests FORWARD
        arbitrator.beginTick();
        arbitrator.requestKeyHold("t1", 10, LogicalKey.FORWARD);
        arbitrator.requestKeyHold("t1", 10, LogicalKey.JUMP);
        arbitrator.requestSmoothLook("t1", 10, 90.0f, 0.0f, 5);
        bridge.setRealKeyDown(LogicalKey.FORWARD, true);
        bridge.setPlayerMouseMovedThisTick(true);
        arbitrator.commitTick(bridge, false, LifecycleConfig.InputArbitrationPolicy.PLAYER_FIRST);

        assertFalse(bridge.isVirtualKeyDown(LogicalKey.FORWARD));
        assertTrue(bridge.isVirtualKeyDown(LogicalKey.JUMP));
        assertTrue(arbitrator.getLastPlayerOverriddenKeys().contains(LogicalKey.FORWARD));
        assertTrue(arbitrator.wasCameraOverriddenByPlayer());
        assertTrue(bridge.getLookHistory().isEmpty());

        // Opposing key conflict: player holds BACK while script requests FORWARD
        bridge.setRealKeyDown(LogicalKey.FORWARD, false);
        bridge.setRealKeyDown(LogicalKey.BACK, true);
        bridge.setPlayerMouseMovedThisTick(false);
        arbitrator.beginTick();
        arbitrator.requestKeyHold("t1", 10, LogicalKey.FORWARD);
        arbitrator.requestSmoothLook("t1", 10, 45.0f, 10.0f, 4);
        arbitrator.commitTick(bridge, false, LifecycleConfig.InputArbitrationPolicy.PLAYER_FIRST);

        assertFalse(bridge.isVirtualKeyDown(LogicalKey.FORWARD));
        assertTrue(arbitrator.getLastPlayerOverriddenKeys().contains(LogicalKey.FORWARD));
        assertEquals(1, bridge.getLookHistory().size());
        assertEquals(45.0f, bridge.getLookHistory().get(0).targetYaw);
    }

    @Test
    void virtualThreadContinuesRunningDuringPlayerOverride() {
        String json = "{\n"
                + "  \"schemaVersion\": 1,\n"
                + "  \"mcVersion\": \"1.21.10\",\n"
                + "  \"scriptName\": \"override_continue\",\n"
                + "  \"variables\": [\n"
                + "    { \"name\": \"after_hold\", \"type\": \"BOOLEAN\", \"initialValue\": false }\n"
                + "  ],\n"
                + "  \"customBlocks\": [],\n"
                + "  \"threads\": [\n"
                + "    {\n"
                + "      \"id\": \"t1\",\n"
                + "      \"onStart\": { \"triggerType\": \"ON_SCRIPT_LOAD\", \"priority\": 5 },\n"
                + "      \"body\": [\n"
                + "        { \"id\": \"k1\", \"op\": \"KEY_HOLD\", \"key\": \"FORWARD\", \"ticks\": 2 },\n"
                + "        { \"id\": \"k2\", \"op\": \"SET_VAR\", \"name\": \"after_hold\", \"value\": true }\n"
                + "      ]\n"
                + "    }\n"
                + "  ]\n"
                + "}";

        MockMcBridge bridge = new MockMcBridge();
        bridge.setRealKeyDown(LogicalKey.FORWARD, true);
        ScriptScheduler scheduler = new ScriptScheduler(
                bridge,
                ExecutionConfig.defaults(),
                LifecycleConfig.builder().inputArbitrationPolicy(LifecycleConfig.InputArbitrationPolicy.PLAYER_FIRST).build(),
                () -> 0L
        );
        scheduler.loadScript(IrParser.parse(json));

        scheduler.tick();
        assertFalse(bridge.isVirtualKeyDown(LogicalKey.FORWARD));
        assertFalse(scheduler.getVariableStore().get("after_hold").asBoolean());

        scheduler.tick();
        assertFalse(bridge.isVirtualKeyDown(LogicalKey.FORWARD));

        // After 2 ticks of KEY_HOLD, thread advances to SET_VAR even though player held FORWARD
        scheduler.tick();
        assertTrue(scheduler.getVariableStore().get("after_hold").asBoolean());
        assertFalse(bridge.isVirtualKeyDown(LogicalKey.FORWARD));
    }

    @Test
    void higherPriorityVirtualThreadWinsOpposingKeyHotbarAndCamera() {
        String json = "{\n"
                + "  \"schemaVersion\": 1,\n"
                + "  \"mcVersion\": \"1.21.10\",\n"
                + "  \"scriptName\": \"priority_conflict\",\n"
                + "  \"variables\": [],\n"
                + "  \"customBlocks\": [],\n"
                + "  \"threads\": [\n"
                + "    {\n"
                + "      \"id\": \"low_prio\",\n"
                + "      \"onStart\": { \"triggerType\": \"ON_SCRIPT_LOAD\", \"priority\": 2 },\n"
                + "      \"body\": [\n"
                + "        { \"id\": \"l1\", \"op\": \"SELECT_SLOT\", \"slot\": 1 },\n"
                + "        { \"id\": \"l2\", \"op\": \"LOOK_ACTION\", \"mode\": \"ABSOLUTE\", \"yaw\": 10, \"pitch\": 5, \"durationTicks\": 2 },\n"
                + "        { \"id\": \"l3\", \"op\": \"KEY_HOLD\", \"key\": \"BACK\", \"ticks\": 1 }\n"
                + "      ]\n"
                + "    },\n"
                + "    {\n"
                + "      \"id\": \"high_prio\",\n"
                + "      \"onStart\": { \"triggerType\": \"ON_SCRIPT_LOAD\", \"priority\": 10 },\n"
                + "      \"body\": [\n"
                + "        { \"id\": \"h1\", \"op\": \"SELECT_SLOT\", \"slot\": 7 },\n"
                + "        { \"id\": \"h2\", \"op\": \"LOOK_ACTION\", \"mode\": \"ABSOLUTE\", \"yaw\": 180, \"pitch\": -10, \"durationTicks\": 3 },\n"
                + "        { \"id\": \"h3\", \"op\": \"KEY_HOLD\", \"key\": \"FORWARD\", \"ticks\": 1 }\n"
                + "      ]\n"
                + "    }\n"
                + "  ]\n"
                + "}";

        MockMcBridge bridge = new MockMcBridge();
        ScriptScheduler scheduler = new ScriptScheduler(
                bridge,
                ExecutionConfig.defaults(),
                LifecycleConfig.builder().inputArbitrationPolicy(LifecycleConfig.InputArbitrationPolicy.PLAYER_FIRST).build(),
                () -> 0L
        );
        scheduler.loadScript(IrParser.parse(json));

        scheduler.tick();
        assertEquals(7, bridge.getSelectedHotbarSlot());
        assertEquals("high_prio", scheduler.getInputArbitrator().getLastHotbarWinnerThreadId());
        assertEquals("high_prio", scheduler.getInputArbitrator().getLastCameraWinnerThreadId());
        assertEquals(180.0f, bridge.getLookHistory().get(0).targetYaw);

        // LOOK_ACTION auto-waits its duration (low=2 ticks, high=3 ticks) before running KEY_HOLD
        scheduler.tick();
        assertFalse(bridge.isVirtualKeyDown(LogicalKey.FORWARD));
        scheduler.tick();
        assertTrue(bridge.isVirtualKeyDown(LogicalKey.BACK));
        assertFalse(bridge.isVirtualKeyDown(LogicalKey.FORWARD));

        // On tick 4 high_prio finishes LOOK_ACTION(3) and wins opposing FORWARD over low_prio
        scheduler.tick();
        assertTrue(bridge.isVirtualKeyDown(LogicalKey.FORWARD));
        assertFalse(bridge.isVirtualKeyDown(LogicalKey.BACK));

        // Next tick releases virtual keys cleanly when KEY_HOLD completes
        scheduler.tick();
        assertFalse(bridge.isVirtualKeyDown(LogicalKey.FORWARD));
        assertFalse(bridge.isVirtualKeyDown(LogicalKey.BACK));
    }

    @Test
    void defaultScriptFirstPolicySuppressesOnlyConflictingPlayerInputs() {
        MockMcBridge bridge = new MockMcBridge();
        InputArbitrator arbitrator = new InputArbitrator();

        arbitrator.beginTick();
        arbitrator.requestKeyHold("t1", 10, LogicalKey.FORWARD);
        arbitrator.requestSmoothLook("t1", 10, 90.0f, 0.0f, 5);
        bridge.setRealKeyDown(LogicalKey.BACK, true);
        bridge.setRealKeyDown(LogicalKey.JUMP, true);
        bridge.setPlayerMouseMovedThisTick(true);

        arbitrator.commitTick(bridge, false);

        assertTrue(bridge.isVirtualKeyDown(LogicalKey.FORWARD));
        assertTrue(bridge.isRealKeySuppressed(LogicalKey.BACK));
        assertFalse(bridge.isRealKeySuppressed(LogicalKey.JUMP));
        assertTrue(bridge.isScriptCameraActive());
        assertFalse(arbitrator.wasCameraOverriddenByPlayer());
        assertEquals(1, bridge.getLookHistory().size());

        arbitrator.releaseAll(bridge);
        assertFalse(bridge.isVirtualKeyDown(LogicalKey.FORWARD));
        assertFalse(bridge.isRealKeySuppressed(LogicalKey.BACK));
        assertFalse(bridge.isScriptCameraActive());
        assertEquals(1, bridge.getRawReleaseAllCount());
        assertEquals(1, bridge.getPathingCancelCount());
    }
}
