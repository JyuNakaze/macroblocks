package com.macroblocks.core;

import com.macroblocks.core.bridge.Vec3d;
import com.macroblocks.core.ir.BlockNode;
import com.macroblocks.core.ir.BlockOp;
import com.macroblocks.core.ir.ExprNode;
import com.macroblocks.core.ir.ExprOp;
import com.macroblocks.core.ir.InfoCatalog;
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
import com.macroblocks.core.runtime.TickMetrics;
import com.macroblocks.core.validation.PreflightReport;
import com.macroblocks.core.validation.PreflightValidator;
import com.macroblocks.core.value.MacroList;
import com.macroblocks.core.value.MacroValue;
import com.macroblocks.core.value.ValueType;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Collections;

import static org.junit.jupiter.api.Assertions.*;

public class InfoModuleTest {

    @Test
    void all17AggregatedInfoOpsRoundTripThroughJsonIr() {
        ExprNode zeroVec = ExprNode.builder(ExprOp.CONST_VEC3)
                .xExpr(ExprNode.builder(ExprOp.CONST_NUMBER).numberValue(1).build())
                .yExpr(ExprNode.builder(ExprOp.CONST_NUMBER).numberValue(64).build())
                .zExpr(ExprNode.builder(ExprOp.CONST_NUMBER).numberValue(-5).build())
                .build();

        ExprNode[] exprs = new ExprNode[]{
                ExprNode.builder(ExprOp.INFO_PLAYER).infoProp("ATTACK_COOLDOWN").build(),
                ExprNode.builder(ExprOp.INFO_NAV).infoProp("EYE_POS").build(),
                ExprNode.builder(ExprOp.INFO_PLAYER_STATE).infoProp("SNEAKING").build(),
                ExprNode.builder(ExprOp.INFO_EFFECT).itemIdExpr(str("minecraft:speed")).infoProp("DURATION").build(),
                ExprNode.builder(ExprOp.INFO_HAS_EFFECT).itemIdExpr(str("minecraft:poison")).build(),
                ExprNode.builder(ExprOp.INFO_HAND).infoProp("MAIN_DURABILITY_PCT").build(),
                ExprNode.builder(ExprOp.INFO_ARMOR).infoTarget("CHEST").infoProp("DURABILITY").build(),
                ExprNode.builder(ExprOp.INFO_SLOT).infoTarget("PLAYER").indexExpr(ExprNode.builder(ExprOp.GET_VAR).name("idx").build()).infoProp("ITEM_ID").build(),
                ExprNode.builder(ExprOp.INFO_ITEM).itemIdExpr(ExprNode.builder(ExprOp.GET_VAR).name("itemVar").build()).infoProp("COOLDOWN").build(),
                ExprNode.builder(ExprOp.INFO_TARGET).infoProp("ENTITY_ID").maxDistanceExpr(num(-1)).build(),
                ExprNode.builder(ExprOp.INFO_BLOCK_AT).left(zeroVec).infoProp("BIOME_ID").build(),
                ExprNode.builder(ExprOp.INFO_BLOCK_STATE).left(zeroVec).infoProp("IS_HAZARD").build(),
                ExprNode.builder(ExprOp.INFO_FIND_BLOCK).itemIdExpr(str("minecraft:diamond_ore")).maxDistanceExpr(num(-1)).infoProp("POS_LIST").build(),
                ExprNode.builder(ExprOp.INFO_NEAREST_ENTITY).infoTarget("HOSTILE").maxDistanceExpr(num(-1)).infoProp("YAW").build(),
                ExprNode.builder(ExprOp.INFO_NEAREST_ENTITY_STATE).infoTarget("PLAYER").maxDistanceExpr(num(24)).infoProp("FACING_PLAYER").build(),
                ExprNode.builder(ExprOp.INFO_WORLD).infoProp("LAST_CHAT").build(),
                ExprNode.builder(ExprOp.INFO_CLIENT_STATE).infoProp("IS_RAINING").build()
        };

        BlockNode[] blocks = new BlockNode[exprs.length];
        for (int i = 0; i < exprs.length; i++) {
            blocks[i] = BlockNode.builder("b" + i, BlockOp.SET_VAR)
                    .varName("r" + i)
                    .valueExpr(exprs[i])
                    .build();
        }
        ThreadDef t = new ThreadDef("t1", "InfoRoundTrip",
                new OnStartConfig(TriggerType.ON_SCRIPT_LOAD, null, null, null, ReentryPolicy.RESTART, 5),
                Arrays.asList(blocks));
        ScriptIr original = new ScriptIr(1, "1.21.10", "info_test",
                Collections.<VariableDef>emptyList(),
                Collections.emptyList(),
                Collections.singletonList(t));

        String json = IrSerializer.serialize(original);
        ScriptIr parsed = IrParser.parse(json);
        assertEquals(17, parsed.getThreads().get(0).getBody().size());
        for (int i = 0; i < exprs.length; i++) {
            ExprNode p = parsed.getThreads().get(0).getBody().get(i).getValueExpr();
            assertEquals(exprs[i].getOp(), p.getOp());
            assertEquals(exprs[i].getInfoProp(), p.getInfoProp());
            assertEquals(exprs[i].getInfoTarget(), p.getInfoTarget());
        }
        assertEquals(ExprOp.GET_VAR, parsed.getThreads().get(0).getBody().get(7).getValueExpr().getIndexExpr().getOp());
        assertEquals(ExprOp.GET_VAR, parsed.getThreads().get(0).getBody().get(8).getValueExpr().getItemIdExpr().getOp());
        assertEquals(-1.0, parsed.getThreads().get(0).getBody().get(12).getValueExpr().getMaxDistanceExpr().getNumberValue());
    }

    @Test
    void schedulerEvaluatesAllQueriesVariableArgsNegativeOneRangeCooldownAndGas() {
        MockMcBridge bridge = new MockMcBridge();
        bridge.setPlayerInfo("ATTACK_COOLDOWN", MacroValue.ofNumber(0.85));
        bridge.setNavInfo("EYE_POS", MacroValue.ofVector3(new Vec3d(10, 65.62, 20)));
        bridge.setPlayerState("SNEAKING", true);
        bridge.setEffectInfo("minecraft:speed", "DURATION", 120);
        bridge.addActiveEffect("minecraft:poison");
        bridge.setHandInfo("MAIN_ITEM", MacroValue.ofString("minecraft:diamond_pickaxe"));
        bridge.setArmorInfo("FEET", "DURABILITY_PCT", MacroValue.ofNumber(75.0));
        bridge.setSlotInfo(3, "ITEM_ID", MacroValue.ofString("minecraft:apple"));
        bridge.setItemCooldown("minecraft:ender_pearl", 0.42);
        bridge.setTargetInfo("HIT_TYPE", MacroValue.ofString("ENTITY"));
        bridge.setBlockAtInfo("SKY_LIGHT", MacroValue.ofNumber(15));
        bridge.setBlockState("IS_HAZARD", true);
        MacroList posList = new MacroList(16);
        posList.append(MacroValue.ofVector3(new Vec3d(2, 10, 3)));
        bridge.setFindBlockResult(new Vec3d(2, 10, 3), 1, posList);
        bridge.setNearestEntityInfo("HOSTILE", "DISTANCE", MacroValue.ofNumber(7.5));
        bridge.setNearestEntityState("HOSTILE", "FACING_PLAYER", true);
        bridge.setWorldInfo("LAST_CHAT", MacroValue.ofString("hello"));
        bridge.setClientState("IS_RAINING", true);

        ScriptScheduler scheduler = new ScriptScheduler(bridge, ExecutionConfig.defaults(), LifecycleConfig.defaults(), () -> 0L);
        ThreadDef t = new ThreadDef("t1", "Eval",
                new OnStartConfig(TriggerType.ON_SCRIPT_LOAD, null, null, null, ReentryPolicy.RESTART, 5),
                Arrays.asList(
                        set("slotVar", num(3)),
                        set("itemVar", str("minecraft:ender_pearl")),
                        set("v_cd", ExprNode.builder(ExprOp.INFO_PLAYER).infoProp("ATTACK_COOLDOWN").build()),
                        set("v_eye", ExprNode.builder(ExprOp.INFO_NAV).infoProp("EYE_POS").build()),
                        set("v_snk", ExprNode.builder(ExprOp.INFO_PLAYER_STATE).infoProp("SNEAKING").build()),
                        set("v_eff", ExprNode.builder(ExprOp.INFO_EFFECT).itemIdExpr(str("minecraft:speed")).infoProp("DURATION").build()),
                        set("v_has", ExprNode.builder(ExprOp.INFO_HAS_EFFECT).itemIdExpr(str("minecraft:poison")).build()),
                        set("v_main", ExprNode.builder(ExprOp.INFO_HAND).infoProp("MAIN_ITEM").build()),
                        set("v_arm", ExprNode.builder(ExprOp.INFO_ARMOR).infoTarget("FEET").infoProp("DURABILITY_PCT").build()),
                        set("v_slot", ExprNode.builder(ExprOp.INFO_SLOT).indexExpr(ExprNode.builder(ExprOp.GET_VAR).name("slotVar").build()).infoProp("ITEM_ID").build()),
                        set("v_item_cd", ExprNode.builder(ExprOp.INFO_ITEM).itemIdExpr(ExprNode.builder(ExprOp.GET_VAR).name("itemVar").build()).infoProp("COOLDOWN").build()),
                        set("v_tgt", ExprNode.builder(ExprOp.INFO_TARGET).infoProp("HIT_TYPE").maxDistanceExpr(num(-1)).build()),
                        set("v_sky", ExprNode.builder(ExprOp.INFO_BLOCK_AT).left(ExprNode.builder(ExprOp.CONST_VEC3).xExpr(num(0)).yExpr(num(64)).zExpr(num(0)).build()).infoProp("SKY_LIGHT").build()),
                        set("v_haz", ExprNode.builder(ExprOp.INFO_BLOCK_STATE).left(ExprNode.builder(ExprOp.CONST_VEC3).xExpr(num(0)).yExpr(num(64)).zExpr(num(0)).build()).infoProp("IS_HAZARD").build()),
                        set("v_find", ExprNode.builder(ExprOp.INFO_FIND_BLOCK).itemIdExpr(str("minecraft:diamond_ore")).maxDistanceExpr(num(-1)).infoProp("POS_LIST").build()),
                        set("v_ent", ExprNode.builder(ExprOp.INFO_NEAREST_ENTITY).infoTarget("HOSTILE").maxDistanceExpr(num(-1)).infoProp("DISTANCE").build()),
                        set("v_ents", ExprNode.builder(ExprOp.INFO_NEAREST_ENTITY_STATE).infoTarget("HOSTILE").maxDistanceExpr(num(-1)).infoProp("FACING_PLAYER").build()),
                        set("v_chat", ExprNode.builder(ExprOp.INFO_WORLD).infoProp("LAST_CHAT").build()),
                        set("v_rain", ExprNode.builder(ExprOp.INFO_CLIENT_STATE).infoProp("IS_RAINING").build())
                ));
        ScriptIr ir = new ScriptIr(1, "1.21.10", "eval",
                Collections.<VariableDef>emptyList(),
                Collections.emptyList(),
                Collections.singletonList(t));

        scheduler.loadScript(ir);
        TickMetrics metrics = scheduler.tick();
        assertTrue(metrics.getGasUsed() >= 50, "Expected WORLD_SCAN gas to be charged for INFO_FIND_BLOCK");

        assertEquals(0.85, scheduler.getVariableStore().get("v_cd").asNumber(), 1e-6);
        assertEquals(65.62, scheduler.getVariableStore().get("v_eye").asVector3().y, 1e-6);
        assertTrue(scheduler.getVariableStore().get("v_snk").asBoolean());
        assertEquals(120.0, scheduler.getVariableStore().get("v_eff").asNumber(), 1e-6);
        assertTrue(scheduler.getVariableStore().get("v_has").asBoolean());
        assertEquals("minecraft:diamond_pickaxe", scheduler.getVariableStore().get("v_main").asString());
        assertEquals(75.0, scheduler.getVariableStore().get("v_arm").asNumber(), 1e-6);
        assertEquals("minecraft:apple", scheduler.getVariableStore().get("v_slot").asString());
        assertEquals(0.42, scheduler.getVariableStore().get("v_item_cd").asNumber(), 1e-6);
        assertEquals("ENTITY", scheduler.getVariableStore().get("v_tgt").asString());
        assertEquals(15.0, scheduler.getVariableStore().get("v_sky").asNumber(), 1e-6);
        assertTrue(scheduler.getVariableStore().get("v_haz").asBoolean());
        assertEquals(ValueType.LIST, scheduler.getVariableStore().get("v_find").getType());
        assertEquals(1, scheduler.getVariableStore().get("v_find").asList().size());
        assertEquals(7.5, scheduler.getVariableStore().get("v_ent").asNumber(), 1e-6);
        assertTrue(scheduler.getVariableStore().get("v_ents").asBoolean());
        assertEquals("hello", scheduler.getVariableStore().get("v_chat").asString());
        assertTrue(scheduler.getVariableStore().get("v_rain").asBoolean());

        assertEquals(-1.0, bridge.getLastTargetMaxDistance(), 1e-6);
        assertEquals(-1.0, bridge.getLastFindBlockRadius(), 1e-6);
        assertEquals(-1.0, bridge.getLastNearestEntityRadius(), 1e-6);
    }

    @Test
    void preflightValidatorChecksInfoItemAndInfoFindBlockConstantIds() {
        MockMcBridge bridge = new MockMcBridge();
        bridge.registerValidItemId("minecraft:torch");
        bridge.registerValidBlockId("minecraft:diamond_ore");

        ThreadDef t = new ThreadDef("t1", "Val",
                new OnStartConfig(TriggerType.ON_SCRIPT_LOAD, null, null, null, ReentryPolicy.RESTART, 5),
                Arrays.asList(
                        set("a", ExprNode.builder(ExprOp.INFO_ITEM).itemIdExpr(str("minecraft:bad_item")).infoProp("INV_SLOT").build()),
                        set("b", ExprNode.builder(ExprOp.INFO_FIND_BLOCK).itemIdExpr(str("minecraft:bad_block")).maxDistanceExpr(num(16)).infoProp("COUNT").build())
                ));
        ScriptIr ir = new ScriptIr(1, "1.21.10", "val",
                Collections.<VariableDef>emptyList(),
                Collections.emptyList(),
                Collections.singletonList(t));

        PreflightReport report = PreflightValidator.validate(ir, bridge);
        assertFalse(report.isValid());
        assertEquals(2, report.getIssues().size());
        assertTrue(InfoCatalog.getPrimaryOptions(ExprOp.INFO_PLAYER).size() == 14);
    }

    @Test
    void isKeyDownSupportsPhysicalComboRoundTripAndLegacyLogicalKey() {
        MockMcBridge bridge = new MockMcBridge();
        bridge.setPhysicalKeyDown("W", true);
        bridge.setPhysicalKeyDown("LCTRL", true);
        bridge.setPhysicalKeyDown("M", false);
        bridge.setRealKeyDown(com.macroblocks.core.bridge.LogicalKey.FORWARD, true);

        ExprNode singleW = ExprNode.builder(ExprOp.IS_KEY_DOWN).keyCombo("W").build();
        ExprNode chordCtrlM = ExprNode.builder(ExprOp.IS_KEY_DOWN).keyCombo("LCTRL+M").build();
        ExprNode legacyForward = ExprNode.builder(ExprOp.IS_KEY_DOWN)
                .logicalKey(com.macroblocks.core.bridge.LogicalKey.FORWARD).build();

        ThreadDef t = new ThreadDef("t1", "PhysKeys",
                new OnStartConfig(TriggerType.ON_SCRIPT_LOAD, null, null, null, ReentryPolicy.RESTART, 5),
                Arrays.asList(
                        set("w_down", singleW),
                        set("cm_down", chordCtrlM),
                        set("fwd_legacy", legacyForward)
                ));
        ScriptIr original = new ScriptIr(1, "1.21.10", "phys_keys",
                Collections.<VariableDef>emptyList(),
                Collections.emptyList(),
                Collections.singletonList(t));

        String json = IrSerializer.serialize(original);
        assertTrue(json.contains("\"combo\": \"W\""));
        assertTrue(json.contains("\"combo\": \"LCTRL+M\""));
        assertTrue(json.contains("\"key\": \"FORWARD\""));

        ScriptIr parsed = IrParser.parse(json);
        ScriptScheduler scheduler = new ScriptScheduler(bridge, ExecutionConfig.defaults(), LifecycleConfig.defaults(), () -> 0L);
        scheduler.loadScript(parsed);
        scheduler.tick();
        assertTrue(scheduler.getVariableStore().get("w_down").asBoolean());
        assertFalse(scheduler.getVariableStore().get("cm_down").asBoolean());
        assertTrue(scheduler.getVariableStore().get("fwd_legacy").asBoolean());

        bridge.setPhysicalKeyDown("M", true);
        scheduler.loadScript(parsed);
        scheduler.tick();
        assertTrue(scheduler.getVariableStore().get("cm_down").asBoolean());
    }

    @Test
    void displayBlockSupportsScalarsAndListsAndMultiPartTextConcatRoundTrips() {
        MockMcBridge bridge = new MockMcBridge();
        MacroList sampleList = new MacroList(16);
        sampleList.append(MacroValue.ofString("alpha"));
        sampleList.append(MacroValue.ofNumber(42));
        VariableDef listVar = new VariableDef("items", ValueType.LIST, MacroValue.ofList(sampleList));

        ExprNode multiText = ExprNode.builder(ExprOp.CONCAT)
                .parts(Arrays.asList(str("hi "), num(3), str("x "), ExprNode.builder(ExprOp.GET_VAR).name("items").build()))
                .build();
        BlockNode dText = BlockNode.builder("disp1", BlockOp.DISPLAY).valueExpr(multiText).build();
        BlockNode dList = BlockNode.builder("disp2", BlockOp.DISPLAY)
                .valueExpr(ExprNode.builder(ExprOp.GET_VAR).name("items").build()).build();

        ThreadDef t = new ThreadDef("t1", "HudDisp",
                new OnStartConfig(TriggerType.ON_SCRIPT_LOAD, null, null, null, ReentryPolicy.RESTART, 5),
                Arrays.asList(dText, dList));
        ScriptIr ir = new ScriptIr(1, "1.21.10", "disp_test",
                Collections.singletonList(listVar),
                Collections.emptyList(),
                Collections.singletonList(t));

        String json = IrSerializer.serialize(ir);
        assertTrue(json.contains("\"parts\""));
        ScriptIr parsed = IrParser.parse(json);
        assertEquals(4, parsed.getThreads().get(0).getBody().get(0).getValueExpr().getParts().size());

        ScriptScheduler scheduler = new ScriptScheduler(bridge, ExecutionConfig.defaults(), LifecycleConfig.defaults(), () -> 0L);
        scheduler.loadScript(parsed);
        scheduler.tick();
        assertEquals(2, bridge.getHudDisplays().size());
        assertEquals("hi 3x [alpha, 42]", bridge.getHudDisplays().get("t1:disp1").asString());
        assertEquals(ValueType.LIST, bridge.getHudDisplays().get("t1:disp2").getType());

        scheduler.emergencyStop();
        assertTrue(bridge.getHudDisplays().isEmpty());
        assertTrue(bridge.getHudClearCount() >= 2);
    }

    private static BlockNode set(String name, ExprNode expr) {
        return BlockNode.builder("b_" + name, BlockOp.SET_VAR).varName(name).valueExpr(expr).build();
    }

    private static ExprNode num(double v) {
        return ExprNode.builder(ExprOp.CONST_NUMBER).numberValue(v).build();
    }

    private static ExprNode str(String s) {
        return ExprNode.builder(ExprOp.CONST_STRING).stringValue(s).build();
    }
}
