package com.macroblocks.core;

import com.macroblocks.core.bridge.LogicalKey;
import com.macroblocks.core.bridge.Vec3d;
import com.macroblocks.core.ir.BlockNode;
import com.macroblocks.core.ir.BlockOp;
import com.macroblocks.core.ir.ExprNode;
import com.macroblocks.core.ir.ExprOp;
import com.macroblocks.core.ir.IrParser;
import com.macroblocks.core.ir.IrSerializer;
import com.macroblocks.core.ir.OnStartConfig;
import com.macroblocks.core.ir.ReentryPolicy;
import com.macroblocks.core.ir.ScriptIr;
import com.macroblocks.core.ir.ThreadDef;
import com.macroblocks.core.ir.TriggerType;
import com.macroblocks.core.ir.VariableDef;
import com.macroblocks.core.mock.MockMcBridge;
import com.macroblocks.core.runtime.ExecutionConfig;
import com.macroblocks.core.runtime.LifecycleConfig;
import com.macroblocks.core.runtime.ScriptScheduler;
import com.macroblocks.core.security.SecurityFinding;
import com.macroblocks.core.security.SecurityScanReport;
import com.macroblocks.core.security.SecurityScanner;
import com.macroblocks.core.value.MacroValue;
import com.macroblocks.core.value.ValueType;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

public class ActionModuleTest {

    private static ExprNode num(double v) {
        return ExprNode.builder(ExprOp.CONST_NUMBER).numberValue(v).build();
    }

    private static ExprNode str(String s) {
        return ExprNode.builder(ExprOp.CONST_STRING).stringValue(s).build();
    }

    private static ExprNode vec(double x, double y, double z) {
        return ExprNode.builder(ExprOp.CONST_VEC3).xExpr(num(x)).yExpr(num(y)).zExpr(num(z)).build();
    }

    @Test
    void allNewActionOpsAndContainerSlotInfoRoundTripAndExecute() {
        List<BlockNode> body = Arrays.asList(
                BlockNode.builder("a1", BlockOp.KEY_ACTION).logicalKey(LogicalKey.SPRINT).actionMode("DOWN").build(),
                BlockNode.builder("a2", BlockOp.RAW_KEY).keyCombo("LCTRL+LSHIFT+M").actionMode("TAP").build(),
                BlockNode.builder("a3", BlockOp.MOUSE_ACTION).actionTarget("RIGHT").actionMode("CLICK").build(),
                BlockNode.builder("a4", BlockOp.MOUSE_MOVE).yawExpr(num(12)).pitchExpr(num(-8)).actionMode("RELATIVE").build(),
                BlockNode.builder("a5", BlockOp.LOOK_ACTION).actionMode("RELATIVE").yawExpr(num(200)).pitchExpr(num(120)).durationTicksExpr(num(5)).build(),
                BlockNode.builder("y_cam", BlockOp.WAIT_TICKS).ticksExpr(num(1)).build(),
                BlockNode.builder("a6", BlockOp.LOOK_AT).targetPosExpr(vec(3, 4, 5)).durationTicksExpr(num(4)).build(),
                BlockNode.builder("a7", BlockOp.CAMERA_VIEW).actionMode("THIRD_PERSON_BACK").build(),
                BlockNode.builder("a8", BlockOp.MOVE_SLOT).actionTarget("CONTAINER").slotExpr(num(2)).secondaryTarget("PLAYER").toSlotExpr(num(9)).countExpr(num(-1)).build(),
                BlockNode.builder("a9", BlockOp.QUICK_MOVE_SLOT).actionTarget("CONTAINER").slotExpr(num(0)).build(),
                BlockNode.builder("a10", BlockOp.HAND_ACTION).actionMode("USE_OFF").build(),
                BlockNode.builder("a11", BlockOp.INTERACT_BLOCK).targetPosExpr(vec(1, 2, 3)).actionMode("UP").build(),
                BlockNode.builder("a12", BlockOp.INTERACT_ENTITY).actionTarget("HOSTILE").rangeExpr(num(-1)).actionMode("ATTACK").build(),
                BlockNode.builder("a13", BlockOp.CHAT_ACTION).actionMode("SEND_CHAT").valueExpr(str("hi")).build(),
                BlockNode.builder("a14", BlockOp.SESSION_ACTION).actionMode("DISCONNECT").build(),
                BlockNode.builder("a15", BlockOp.NOTIFY_ACTION).actionMode("ACTION_BAR").valueExpr(str("alert")).build(),
                BlockNode.builder("a16", BlockOp.PLAY_SOUND).actionMode("BELL").volumeExpr(num(1.5)).pitchExpr(num(1.2)).build(),
                BlockNode.builder("a17", BlockOp.CLIENT_ACTION).actionMode("SCREENSHOT").build(),
                BlockNode.builder("a18", BlockOp.SET_VAR).varName("chest_item").valueExpr(
                        ExprNode.builder(ExprOp.INFO_SLOT).infoTarget("CONTAINER").indexExpr(num(5)).infoProp("ITEM_ID").build()
                ).build(),
                BlockNode.builder("a19", BlockOp.SET_VAR).varName("chest_size").valueExpr(
                        ExprNode.builder(ExprOp.INFO_HAND).infoProp("CONTAINER_SLOTS").build()
                ).build(),
                BlockNode.builder("a20", BlockOp.KEY_ACTION).logicalKey(LogicalKey.SPRINT).actionMode("UP").build()
        );

        ScriptIr original = new ScriptIr(
                1,
                "1.21.10",
                "action_test",
                Arrays.asList(
                        new VariableDef("chest_item", ValueType.STRING, MacroValue.ofString("")),
                        new VariableDef("chest_size", ValueType.NUMBER, MacroValue.ofNumber(0))
                ),
                Collections.emptyList(),
                Collections.singletonList(new ThreadDef(
                        "t1",
                        "main",
                        new OnStartConfig(TriggerType.ON_SCRIPT_LOAD, null, null, null, ReentryPolicy.IGNORE, 5),
                        body
                )),
                Collections.emptyList(),
                Collections.emptyList()
        );

        String json = IrSerializer.serialize(original);
        ScriptIr parsed = IrParser.parse(json);
        assertEquals(21, parsed.getThreads().get(0).getBody().size());

        MockMcBridge bridge = new MockMcBridge();
        bridge.setPlayerYaw(170.0f);
        bridge.setPlayerPitch(20.0f);
        bridge.setOpenContainerSlotCount(54);
        bridge.setContainerSlotInfo(5, "ITEM_ID", MacroValue.ofString("minecraft:diamond"));

        ScriptScheduler scheduler = new ScriptScheduler(bridge, ExecutionConfig.defaults(), LifecycleConfig.defaults(), () -> 0L);
        scheduler.loadScript(parsed);
        for (int i = 0; i < 20; i++) {
            scheduler.tick();
        }

        assertEquals("minecraft:diamond", scheduler.getVariableStore().get("chest_item").asString());
        assertEquals(54.0, scheduler.getVariableStore().get("chest_size").asNumber());
        assertEquals(Collections.singletonList("hi"), bridge.getSentChats());
        assertFalse(bridge.isVirtualKeyDown(LogicalKey.SPRINT));
        assertTrue(bridge.getActionLog().contains("RAW_KEY:LCTRL+LSHIFT+M:TAP"));
        assertTrue(bridge.getActionLog().contains("MOUSE:RIGHT:CLICK"));
        assertTrue(bridge.getActionLog().contains("MOUSE_MOVE:12.0,-8.0:RELATIVE"));
        assertTrue(bridge.getActionLog().contains("CAMERA:THIRD_PERSON_BACK"));
        assertTrue(bridge.getActionLog().contains("MOVE_SLOT:CONTAINER:2->PLAYER:9:-1"));
        assertTrue(bridge.getActionLog().contains("QUICK_MOVE:CONTAINER:0"));
        assertTrue(bridge.getActionLog().contains("HAND:USE_OFF"));
        assertTrue(bridge.getActionLog().contains("INTERACT_BLOCK:1.0,2.0,3.0:UP"));
        assertTrue(bridge.getActionLog().contains("INTERACT_ENTITY:HOSTILE:-1.0:ATTACK"));
        assertTrue(bridge.getActionLog().contains("SESSION:DISCONNECT"));
        assertTrue(bridge.getActionLog().contains("NOTIFY:ACTION_BAR:alert"));
        assertTrue(bridge.getActionLog().contains("SOUND:BELL:1.5:1.2"));
        assertTrue(bridge.getActionLog().contains("CLIENT:SCREENSHOT"));
        // Verify relative yaw accumulated smoothly without wrapping (170 + 200 = 370) and pitch clamped (20 + 120 -> 90).
        assertEquals(370.0f, bridge.getLookHistory().get(0).targetYaw, 0.01f);
        assertEquals(90.0f, bridge.getLookHistory().get(0).targetPitch, 0.01f);
    }

    @Test
    void lookWaitsDurationTicksPerTickActionsYieldAndSelectSlotSyncsImmediately() {
        List<BlockNode> body = Arrays.asList(
                BlockNode.builder("s0", BlockOp.SELECT_SLOT).slotExpr(num(4)).build(),
                BlockNode.builder("h0", BlockOp.HAND_ACTION).actionMode("USE_MAIN").build(),
                BlockNode.builder("m1", BlockOp.SET_VAR).varName("step").valueExpr(num(1)).build(),
                BlockNode.builder("l1", BlockOp.LOOK_ACTION).actionMode("ABSOLUTE").yawExpr(num(90)).pitchExpr(num(0)).durationTicksExpr(num(3)).build(),
                BlockNode.builder("m2", BlockOp.SET_VAR).varName("step").valueExpr(num(2)).build(),
                BlockNode.builder("l0", BlockOp.LOOK_ACTION).actionMode("ABSOLUTE").yawExpr(num(0)).pitchExpr(num(0)).durationTicksExpr(num(0)).build(),
                BlockNode.builder("m3", BlockOp.SET_VAR).varName("step").valueExpr(num(3)).build(),
                BlockNode.builder("ib", BlockOp.INTERACT_BLOCK).targetPosExpr(vec(0, 64, 0)).actionMode("AUTO").build(),
                BlockNode.builder("m4", BlockOp.SET_VAR).varName("step").valueExpr(num(4)).build(),
                BlockNode.builder("rk", BlockOp.RAW_KEY).keyCombo("Q").actionMode("TAP").build(),
                BlockNode.builder("m5", BlockOp.SET_VAR).varName("step").valueExpr(num(5)).build(),
                BlockNode.builder("mc", BlockOp.MOUSE_ACTION).actionTarget("LEFT").actionMode("CLICK").build(),
                BlockNode.builder("m6", BlockOp.SET_VAR).varName("step").valueExpr(num(6)).build(),
                BlockNode.builder("ms", BlockOp.MOVE_SLOT).actionTarget("PLAYER").slotExpr(num(0)).secondaryTarget("PLAYER").toSlotExpr(num(1)).countExpr(num(-1)).build(),
                BlockNode.builder("qm", BlockOp.QUICK_MOVE_SLOT).actionTarget("PLAYER").slotExpr(num(2)).build(),
                BlockNode.builder("m7", BlockOp.SET_VAR).varName("step").valueExpr(num(7)).build()
        );
        ScriptIr ir = new ScriptIr(
                1, "1.21.10", "auto_wait",
                Collections.singletonList(new VariableDef("step", ValueType.NUMBER, MacroValue.ofNumber(0))),
                Collections.emptyList(),
                Collections.singletonList(new ThreadDef(
                        "t1", "auto_wait",
                        new OnStartConfig(TriggerType.ON_SCRIPT_LOAD, null, null, null, ReentryPolicy.IGNORE, 0),
                        body
                )),
                Collections.emptyList(), Collections.emptyList()
        );
        MockMcBridge bridge = new MockMcBridge();
        ScriptScheduler scheduler = new ScriptScheduler(bridge, ExecutionConfig.defaults(), LifecycleConfig.defaults(), () -> 0L);
        scheduler.loadScript(ir);

        // Tick 1: SELECT_SLOT immediately syncs slot 4, HAND_ACTION(USE_MAIN) yields 1 tick before step=1
        scheduler.tick();
        assertEquals(4, bridge.getSelectedHotbarSlot());
        assertEquals(0.0, scheduler.getVariableStore().get("step").asNumber());

        // Tick 2: step=1, LOOK_ACTION(duration=3) starts waiting (tick 1 of 3)
        scheduler.tick();
        assertEquals(1.0, scheduler.getVariableStore().get("step").asNumber());

        // Ticks 3 & 4: still waiting for LOOK_ACTION to finish
        scheduler.tick();
        assertEquals(1.0, scheduler.getVariableStore().get("step").asNumber());
        scheduler.tick();
        assertEquals(1.0, scheduler.getVariableStore().get("step").asNumber());

        // Tick 5: LOOK_ACTION finished -> step=2, instant LOOK_ACTION(0) -> step=3, INTERACT_BLOCK yields 1 tick
        scheduler.tick();
        assertEquals(3.0, scheduler.getVariableStore().get("step").asNumber());

        // Tick 6: step=4, RAW_KEY(TAP) yields 1 tick
        scheduler.tick();
        assertEquals(4.0, scheduler.getVariableStore().get("step").asNumber());

        // Tick 7: step=5, MOUSE_ACTION(CLICK) yields 1 tick
        scheduler.tick();
        assertEquals(5.0, scheduler.getVariableStore().get("step").asNumber());

        // Tick 8: step=6, MOVE_SLOT & QUICK_MOVE_SLOT run full-speed -> step=7 in same tick
        scheduler.tick();
        assertEquals(7.0, scheduler.getVariableStore().get("step").asNumber());
    }

    @Test
    void securityScannerFlagsChatCommandAndDisconnectButNotRawInput() {
        List<BlockNode> body = Arrays.asList(
                BlockNode.builder("r1", BlockOp.RAW_KEY).keyCombo("M").actionMode("TAP").build(),
                BlockNode.builder("r2", BlockOp.MOUSE_ACTION).actionTarget("LEFT").actionMode("CLICK").build(),
                BlockNode.builder("r3", BlockOp.MOUSE_MOVE).yawExpr(num(1)).pitchExpr(num(1)).actionMode("RELATIVE").build(),
                BlockNode.builder("s1", BlockOp.CHAT_ACTION).actionMode("SEND_CHAT").valueExpr(str("hi")).build(),
                BlockNode.builder("s2", BlockOp.CHAT_ACTION).actionMode("RUN_COMMAND").valueExpr(str("/op me")).build(),
                BlockNode.builder("s3", BlockOp.SESSION_ACTION).actionMode("DISCONNECT").build(),
                BlockNode.builder("s4", BlockOp.KEY_ACTION).logicalKey(LogicalKey.DROP).actionMode("PRESS").build()
        );
        ScriptIr ir = new ScriptIr(
                1, "1.21.10", "sec",
                Collections.emptyList(), Collections.emptyList(),
                Collections.singletonList(new ThreadDef(
                        "t1", "sec",
                        new OnStartConfig(TriggerType.ON_SCRIPT_LOAD, null, null, null, ReentryPolicy.IGNORE, 5),
                        body
                )),
                Collections.emptyList(), Collections.emptyList()
        );
        SecurityScanReport report = SecurityScanner.scan(ir, "1.21.10");
        assertEquals(4, report.getFindings().size());
        assertTrue(report.getFindings().stream().anyMatch(f -> f.getKind() == SecurityFinding.FindingKind.SEND_CHAT));
        assertTrue(report.getFindings().stream().anyMatch(f -> f.getKind() == SecurityFinding.FindingKind.RUN_COMMAND));
        assertTrue(report.getFindings().stream().anyMatch(f -> f.getKind() == SecurityFinding.FindingKind.SESSION_DISCONNECT));
        assertTrue(report.getFindings().stream().anyMatch(f -> f.getKind() == SecurityFinding.FindingKind.KEY_DROP));
    }

    @Test
    void persistentKeyIsReleasedWhenThreadStopsAndKillSwitchCancelsPathing() {
        ScriptIr ir = new ScriptIr(
                1, "1.21.10", "persist",
                Collections.emptyList(), Collections.emptyList(),
                Collections.singletonList(new ThreadDef(
                        "t1", "hold_forever",
                        new OnStartConfig(TriggerType.ON_SCRIPT_LOAD, null, null, null, ReentryPolicy.IGNORE, 5),
                        Arrays.asList(
                                BlockNode.builder("k1", BlockOp.KEY_ACTION).logicalKey(LogicalKey.FORWARD).actionMode("DOWN").build(),
                                BlockNode.builder("w1", BlockOp.WAIT_TICKS).ticksExpr(num(5)).build()
                        )
                )),
                Collections.emptyList(), Collections.emptyList()
        );
        MockMcBridge bridge = new MockMcBridge();
        ScriptScheduler scheduler = new ScriptScheduler(bridge, ExecutionConfig.defaults(), LifecycleConfig.defaults(), () -> 0L);
        scheduler.loadScript(ir);
        scheduler.tick();
        assertTrue(bridge.isVirtualKeyDown(LogicalKey.FORWARD));
        assertTrue(bridge.isRealKeySuppressed(LogicalKey.BACK));

        scheduler.emergencyStop();
        assertFalse(bridge.isVirtualKeyDown(LogicalKey.FORWARD));
        assertFalse(bridge.isRealKeySuppressed(LogicalKey.BACK));
        assertTrue(bridge.getPathingCancelCount() >= 1);
    }

    @Test
    void persistentKeySurvivesNaturalThreadExitAndReleasesAcrossThreads() {
        ScriptIr ir = new ScriptIr(
                1, "1.21.10", "persist_cross_thread",
                Collections.emptyList(), Collections.emptyList(),
                Arrays.asList(
                        new ThreadDef(
                                "t_down", "down",
                                new OnStartConfig(TriggerType.HOTKEY, "1", null, null, ReentryPolicy.IGNORE, 0),
                                Collections.singletonList(
                                        BlockNode.builder("k_down", BlockOp.KEY_ACTION).logicalKey(LogicalKey.SPRINT).actionMode("DOWN").build()
                                )
                        ),
                        new ThreadDef(
                                "t_up", "up",
                                new OnStartConfig(TriggerType.HOTKEY, "2", null, null, ReentryPolicy.IGNORE, 0),
                                Collections.singletonList(
                                        BlockNode.builder("k_up", BlockOp.KEY_ACTION).logicalKey(LogicalKey.SPRINT).actionMode("UP").build()
                                )
                        ),
                        new ThreadDef(
                                "t_rel_all", "rel_all",
                                new OnStartConfig(TriggerType.HOTKEY, "3", null, null, ReentryPolicy.IGNORE, 0),
                                Collections.singletonList(
                                        BlockNode.builder("k_rel", BlockOp.KEY_ACTION).logicalKey(LogicalKey.SPRINT).actionMode("RELEASE_ALL").build()
                                )
                        )
                ),
                Collections.emptyList(), Collections.emptyList()
        );
        MockMcBridge bridge = new MockMcBridge();
        ScriptScheduler scheduler = new ScriptScheduler(bridge, ExecutionConfig.defaults(), LifecycleConfig.defaults(), () -> 0L);
        scheduler.loadScript(ir);

        // Thread t_down finishes naturally in 1 tick; SPRINT MUST remain held across subsequent ticks!
        scheduler.onHotkeyPressed("1", "1");
        scheduler.tick();
        assertTrue(bridge.isVirtualKeyDown(LogicalKey.SPRINT));
        scheduler.tick();
        assertTrue(bridge.isVirtualKeyDown(LogicalKey.SPRINT));
        scheduler.tick();
        assertTrue(bridge.isVirtualKeyDown(LogicalKey.SPRINT));

        // Different thread t_up releases SPRINT cleanly
        scheduler.onHotkeyPressed("2", "2");
        scheduler.tick();
        assertFalse(bridge.isVirtualKeyDown(LogicalKey.SPRINT));

        // Hold again and release via t_rel_all
        scheduler.onHotkeyPressed("1", "1");
        scheduler.tick();
        assertTrue(bridge.isVirtualKeyDown(LogicalKey.SPRINT));
        scheduler.onHotkeyPressed("3", "3");
        scheduler.tick();
        assertFalse(bridge.isVirtualKeyDown(LogicalKey.SPRINT));

        // Hold again and verify emergencyStop (F8) releases it
        scheduler.onHotkeyPressed("1", "1");
        scheduler.tick();
        assertTrue(bridge.isVirtualKeyDown(LogicalKey.SPRINT));
        scheduler.emergencyStop();
        assertFalse(bridge.isVirtualKeyDown(LogicalKey.SPRINT));
    }

    @Test
    void baritoneActionsAndRunningStatusWorkSkipWhenMissingAndStayNonSensitive() {
        List<BlockNode> body = Arrays.asList(
                BlockNode.builder("bg1", BlockOp.BARITONE_GOTO).actionMode("GOTO_XYZ").targetPosExpr(vec(10, 64, -20)).build(),
                BlockNode.builder("bg2", BlockOp.BARITONE_GOTO).actionMode("ELYTRA_XYZ").targetPosExpr(vec(100, 80, -200)).build(),
                BlockNode.builder("bg3", BlockOp.BARITONE_GOTO).actionMode("ELYTRA_XZ").targetPosExpr(vec(500, 0, 600)).build(),
                BlockNode.builder("bm1", BlockOp.BARITONE_MINE).actionMode("MINE").itemIdExpr(str("minecraft:diamond_ore")).countExpr(num(5)).build(),
                BlockNode.builder("bf1", BlockOp.BARITONE_FOLLOW).actionMode("PLAYER").valueExpr(str("Alex")).build(),
                BlockNode.builder("bt1", BlockOp.BARITONE_TASK).actionMode("PAUSE").build(),
                BlockNode.builder("bs1", BlockOp.SET_VAR).varName("is_run").valueExpr(
                        ExprNode.builder(ExprOp.INFO_BARITONE_RUNNING).build()
                ).build(),
                BlockNode.builder("bt2", BlockOp.BARITONE_TASK).actionMode("STOP").build()
        );
        ScriptIr ir = new ScriptIr(
                1, "1.21.10", "baritone_test",
                Collections.singletonList(new VariableDef("is_run", ValueType.BOOLEAN, MacroValue.ofBoolean(false))),
                Collections.emptyList(),
                Collections.singletonList(new ThreadDef(
                        "t1", "b",
                        new OnStartConfig(TriggerType.ON_SCRIPT_LOAD, null, null, null, ReentryPolicy.IGNORE, 5),
                        body
                )),
                Collections.emptyList(), Collections.emptyList()
        );

        String json = IrSerializer.serialize(ir);
        ScriptIr parsed = IrParser.parse(json);
        assertEquals(8, parsed.getThreads().get(0).getBody().size());
        assertFalse(com.macroblocks.core.ir.ActionCatalog.getPrimaryOptions(BlockOp.BARITONE_TASK)
                .stream().anyMatch(o -> "ELYTRA".equals(o.key)));

        // Not flagged by SecurityScanner
        assertEquals(0, SecurityScanner.scan(parsed, "1.21.10").getFindings().size());

        // Available & active (setBaritoneActive after loadScript because loadScript calls releaseAll -> cancel())
        MockMcBridge bridge = new MockMcBridge();
        bridge.setBaritoneAvailable(true);
        ScriptScheduler scheduler = new ScriptScheduler(bridge, ExecutionConfig.defaults(), LifecycleConfig.defaults(), () -> 0L);
        scheduler.loadScript(parsed);
        bridge.setBaritoneActive(true);
        scheduler.tick();

        assertTrue(bridge.getActionLog().contains("BARITONE:goto 10 64 -20"));
        assertTrue(bridge.getActionLog().contains("BARITONE:goal 100 80 -200"));
        assertTrue(bridge.getActionLog().contains("BARITONE:goal 500 600"));
        assertTrue(bridge.getActionLog().contains("BARITONE:elytra"));
        assertTrue(bridge.getActionLog().contains("BARITONE:mine 5 minecraft:diamond_ore"));
        assertTrue(bridge.getActionLog().contains("BARITONE:follow player Alex"));
        assertTrue(bridge.getActionLog().contains("BARITONE:pause"));
        assertTrue(scheduler.getVariableStore().get("is_run").asBoolean());
        assertTrue(bridge.getPathingCancelCount() >= 1);

        // Unavailable: skips cleanly with WARN log and INFO_BARITONE_RUNNING returns false
        MockMcBridge missing = new MockMcBridge();
        missing.setBaritoneAvailable(false);
        missing.setBaritoneActive(true);
        ScriptScheduler schedMissing = new ScriptScheduler(missing, ExecutionConfig.defaults(), LifecycleConfig.defaults(), () -> 0L);
        schedMissing.loadScript(parsed);
        schedMissing.tick();
        assertFalse(schedMissing.getVariableStore().get("is_run").asBoolean());
        assertTrue(missing.getActionLog().isEmpty());
        assertTrue(missing.getLogs().stream().anyMatch(l -> l.message.contains("Baritone")));
    }

    @Test
    void multiBlockBaritoneMineRoundTripsExecutesAndPreflightsEachId() {
        com.macroblocks.core.value.MacroList listInit = new com.macroblocks.core.value.MacroList();
        listInit.append(MacroValue.ofString("minecraft:gold_ore"));
        listInit.append(MacroValue.ofString("minecraft:iron_ore"));

        List<BlockNode> body = Arrays.asList(
                BlockNode.builder("m1", BlockOp.BARITONE_MINE)
                        .actionMode("MINE")
                        .args(Arrays.asList(str("minecraft:diamond_ore"), str("minecraft:deepslate_diamond_ore")))
                        .countExpr(num(32))
                        .build(),
                BlockNode.builder("m2", BlockOp.BARITONE_MINE)
                        .actionMode("MINE")
                        .args(Collections.singletonList(ExprNode.builder(ExprOp.GET_VAR).name("ores").build()))
                        .countExpr(num(-1))
                        .build(),
                BlockNode.builder("m3", BlockOp.BARITONE_MINE)
                        .actionMode("MINE")
                        .args(Arrays.asList(str("minecraft:diamond_ore minecraft:emerald_ore"), str("minecraft:bad_ore")))
                        .countExpr(num(1))
                        .build()
        );
        ScriptIr original = new ScriptIr(
                1, "1.21.10", "multi_mine",
                Collections.singletonList(new VariableDef("ores", ValueType.LIST, MacroValue.ofList(listInit))),
                Collections.emptyList(),
                Collections.singletonList(new ThreadDef(
                        "t1", "Main",
                        new OnStartConfig(TriggerType.ON_SCRIPT_LOAD, null, null, null, ReentryPolicy.IGNORE, 0),
                        body
                )),
                Collections.emptyList(), Collections.emptyList()
        );

        String json = IrSerializer.serialize(original);
        assertTrue(json.contains("\"blockIds\""));
        ScriptIr parsed = IrParser.parse(json);
        assertEquals(2, parsed.getThreads().get(0).getBody().get(0).getArgs().size());

        MockMcBridge bridge = new MockMcBridge();
        bridge.setBaritoneAvailable(true);
        bridge.registerValidBlockId("minecraft:diamond_ore");
        bridge.registerValidBlockId("minecraft:deepslate_diamond_ore");
        bridge.registerValidBlockId("minecraft:emerald_ore");

        com.macroblocks.core.validation.PreflightReport report =
                com.macroblocks.core.validation.PreflightValidator.validate(parsed, bridge);
        assertFalse(report.isValid());
        assertEquals(1, report.getIssues().size());
        assertEquals("minecraft:bad_ore", report.getIssues().get(0).getInvalidValue());
        assertEquals("m3", report.getIssues().get(0).getBlockId());

        ScriptScheduler scheduler = new ScriptScheduler(bridge, ExecutionConfig.defaults(), LifecycleConfig.defaults(), () -> 0L);
        scheduler.loadScript(parsed);
        scheduler.tick();

        assertTrue(bridge.getActionLog().contains("BARITONE:mine 32 minecraft:diamond_ore minecraft:deepslate_diamond_ore"));
        assertTrue(bridge.getActionLog().contains("BARITONE:mine minecraft:gold_ore minecraft:iron_ore"));
    }

    @Test
    void blockPlaceBreakPunchActionsAndMultiTickBreakWithEmergencyStop() {
        List<BlockNode> body = Arrays.asList(
                BlockNode.builder("b1", BlockOp.INTERACT_BLOCK).actionTarget("PLACE_MAIN").targetPosExpr(vec(1, 64, 2)).actionMode("UP").build(),
                BlockNode.builder("b2", BlockOp.INTERACT_BLOCK).actionTarget("PLACE_OFF").targetPosExpr(vec(2, 64, 2)).actionMode("AUTO").build(),
                BlockNode.builder("b3", BlockOp.INTERACT_BLOCK).actionTarget("PUNCH").targetPosExpr(vec(3, 64, 2)).actionMode("NORTH").build(),
                BlockNode.builder("b4", BlockOp.INTERACT_BLOCK).actionTarget("BREAK").targetPosExpr(vec(4, 64, 2)).actionMode("AUTO").build(),
                BlockNode.builder("done", BlockOp.SET_VAR).varName("finished").valueExpr(num(1)).build()
        );
        ScriptIr original = new ScriptIr(
                1, "1.21.10", "block_actions",
                Collections.singletonList(new VariableDef("finished", ValueType.NUMBER, MacroValue.ofNumber(0))),
                Collections.emptyList(),
                Collections.singletonList(new ThreadDef(
                        "t1", "Main",
                        new OnStartConfig(TriggerType.ON_SCRIPT_LOAD, null, null, null, ReentryPolicy.IGNORE, 0),
                        body
                )),
                Collections.emptyList(), Collections.emptyList()
        );
        ScriptIr parsed = IrParser.parse(IrSerializer.serialize(original));
        assertEquals("PLACE_MAIN", parsed.getThreads().get(0).getBody().get(0).getActionTarget());
        assertEquals("BREAK", parsed.getThreads().get(0).getBody().get(3).getActionTarget());

        MockMcBridge bridge = new MockMcBridge();
        bridge.setSimulatedBreakTicksRemaining(3);
        ScriptScheduler scheduler = new ScriptScheduler(bridge, ExecutionConfig.defaults(), LifecycleConfig.defaults(), () -> 0L);
        scheduler.loadScript(parsed);

        scheduler.tick(); // PLACE_MAIN
        scheduler.tick(); // PLACE_OFF
        scheduler.tick(); // PUNCH
        scheduler.tick(); // BREAK 1/3
        assertEquals(0.0, scheduler.getVariableStore().get("finished").asNumber());
        scheduler.tick(); // BREAK 2/3
        assertEquals(0.0, scheduler.getVariableStore().get("finished").asNumber());
        scheduler.tick(); // BREAK 3/3 finishes -> advances pc
        scheduler.tick(); // finished = 1
        assertEquals(1.0, scheduler.getVariableStore().get("finished").asNumber());

        assertTrue(bridge.getActionLog().contains("BLOCK_ACTION:PLACE_MAIN:1.0,64.0,2.0:UP"));
        assertTrue(bridge.getActionLog().contains("BLOCK_ACTION:PLACE_OFF:2.0,64.0,2.0:AUTO"));
        assertTrue(bridge.getActionLog().contains("BLOCK_ACTION:PUNCH:3.0,64.0,2.0:NORTH"));
        assertTrue(bridge.getActionLog().contains("BLOCK_ACTION:BREAK:4.0,64.0,2.0:AUTO"));

        int stopsBefore = bridge.getStopBreakingCalls();
        scheduler.emergencyStop();
        assertEquals(stopsBefore + 1, bridge.getStopBreakingCalls());
    }
}
