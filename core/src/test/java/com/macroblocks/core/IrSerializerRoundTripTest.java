package com.macroblocks.core;

import com.macroblocks.core.ir.BlockNode;
import com.macroblocks.core.ir.BlockOp;
import com.macroblocks.core.ir.ExprNode;
import com.macroblocks.core.ir.ExprOp;
import com.macroblocks.core.ir.FloatingExprDef;
import com.macroblocks.core.ir.FloatingStackDef;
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
import com.macroblocks.core.value.MacroValue;
import com.macroblocks.core.value.ValueType;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Collections;

import static org.junit.jupiter.api.Assertions.*;

public class IrSerializerRoundTripTest {

    @Test
    void roundTripsCanonicalAutoWalkAndEat() {
        ScriptIr original = IrParser.parse(JsonAndIrParserTest.AUTO_WALK_AND_EAT_JSON);
        String serialized = IrSerializer.serialize(original);
        ScriptIr reparsed = IrParser.parse(serialized);

        assertEquals(original.getSchemaVersion(), reparsed.getSchemaVersion());
        assertEquals(original.getMcVersion(), reparsed.getMcVersion());
        assertEquals(original.getScriptName(), reparsed.getScriptName());
        assertEquals(original.getVariables().size(), reparsed.getVariables().size());
        assertEquals(14.0, reparsed.getVariables().get(0).getInitialValue().asNumber());
        assertEquals(2, reparsed.getThreads().size());
        assertEquals("thread_walk", reparsed.getThreads().get(0).getId());
        assertEquals("thread_eat", reparsed.getThreads().get(1).getId());
        assertEquals(BlockOp.WHILE, reparsed.getThreads().get(0).getBody().get(0).getOp());
        assertEquals(3, reparsed.getThreads().get(1).getBody().get(0).getDoBlocks().size());
    }

    @Test
    void roundTripsAllVariableTypesCustomBlocksIfElseAndRepeat() {
        String richJson = "{\n"
                + "  \"schemaVersion\": 1,\n"
                + "  \"mcVersion\": \"1.21.10\",\n"
                + "  \"scriptName\": \"rich_roundtrip\",\n"
                + "  \"variables\": [\n"
                + "    { \"name\": \"n\", \"type\": \"NUMBER\", \"initialValue\": 3.5 },\n"
                + "    { \"name\": \"b\", \"type\": \"BOOLEAN\", \"initialValue\": true },\n"
                + "    { \"name\": \"s\", \"type\": \"STRING\", \"initialValue\": \"hi\\\"there\" },\n"
                + "    { \"name\": \"v\", \"type\": \"VECTOR3\", \"initialValue\": {\"x\": 1, \"y\": 2, \"z\": 3} },\n"
                + "    { \"name\": \"l\", \"type\": \"LIST\", \"maxCapacity\": 16, \"initialValue\": [10, \"abc\"] }\n"
                + "  ],\n"
                + "  \"customBlocks\": [\n"
                + "    {\n"
                + "      \"name\": \"helper\",\n"
                + "      \"params\": [{\"name\": \"x\", \"type\": \"NUMBER\"}],\n"
                + "      \"body\": [\n"
                + "        { \"id\": \"cb1\", \"op\": \"LOG\", \"message\": \"ok\", \"level\": \"WARN\" },\n"
                + "        { \"id\": \"cb2\", \"op\": \"RETURN\" }\n"
                + "      ]\n"
                + "    }\n"
                + "  ],\n"
                + "  \"threads\": [\n"
                + "    {\n"
                + "      \"id\": \"t1\",\n"
                + "      \"name\": \"Main\",\n"
                + "      \"onStart\": { \"triggerType\": \"ON_MESSAGE\", \"messageName\": \"ping\", \"reentryPolicy\": \"RESTART\", \"priority\": 7 },\n"
                + "      \"body\": [\n"
                + "        {\n"
                + "          \"id\": \"if1\",\n"
                + "          \"op\": \"IF\",\n"
                + "          \"condition\": { \"op\": \"NOT\", \"left\": { \"op\": \"CONST_BOOL\", \"value\": false } },\n"
                + "          \"do\": [ { \"id\": \"rep1\", \"op\": \"REPEAT\", \"count\": 3, \"autoYield\": false, \"do\": [ { \"id\": \"k1\", \"op\": \"KEY_PRESS\", \"key\": \"JUMP\" } ] } ],\n"
                + "          \"else\": [ { \"id\": \"c1\", \"op\": \"CALL_CUSTOM\", \"name\": \"helper\", \"args\": [42] } ]\n"
                + "        }\n"
                + "      ]\n"
                + "    }\n"
                + "  ]\n"
                + "}";

        ScriptIr original = IrParser.parse(richJson);
        String serialized = IrSerializer.serialize(original);
        ScriptIr reparsed = IrParser.parse(serialized);

        assertEquals(5, reparsed.getVariables().size());
        assertEquals(ValueType.VECTOR3, reparsed.getVariables().get(3).getType());
        assertEquals(2.0, reparsed.getVariables().get(3).getInitialValue().asVector3().y);
        assertEquals(16, reparsed.getVariables().get(4).getInitialValue().asList().getMaxCapacity());
        assertEquals(2, reparsed.getVariables().get(4).getInitialValue().asList().size());
        assertNotNull(reparsed.findCustomBlock("helper"));
        assertEquals(1, reparsed.getThreads().get(0).getBody().get(0).getElseBlocks().size());
        assertEquals(BlockOp.REPEAT, reparsed.getThreads().get(0).getBody().get(0).getDoBlocks().get(0).getOp());
        assertFalse(reparsed.getThreads().get(0).getBody().get(0).getDoBlocks().get(0).isAutoYield());
    }

    @Test
    void roundTripsDisabledFloatingStacksAndSchedulerIgnoresThem() {
        FloatingStackDef stack = new FloatingStackDef(
                140.5,
                82.0,
                Collections.singletonList(
                        BlockNode.builder("flt1", BlockOp.CHANGE_VAR)
                                .varName("counter")
                                .valueExpr(ExprNode.builder(ExprOp.CONST_NUMBER).numberValue(9.0).build())
                                .build()
                )
        );
        String baseJson = "{\n"
                + "  \"schemaVersion\": 1,\n"
                + "  \"mcVersion\": \"1.21.10\",\n"
                + "  \"scriptName\": \"floating_test\",\n"
                + "  \"variables\": [ { \"name\": \"counter\", \"type\": \"NUMBER\", \"initialValue\": 0 } ],\n"
                + "  \"customBlocks\": [],\n"
                + "  \"threads\": []\n"
                + "}";
        ScriptIr base = IrParser.parse(baseJson);
        ScriptIr withFloating = new ScriptIr(
                base.getSchemaVersion(),
                base.getMcVersion(),
                base.getScriptName(),
                base.getVariables(),
                base.getCustomBlocks(),
                base.getThreads(),
                Collections.singletonList(stack)
        );

        String serialized = IrSerializer.serialize(withFloating);
        assertTrue(serialized.contains("\"disabledStacks\""));
        ScriptIr reparsed = IrParser.parse(serialized);
        assertEquals(1, reparsed.getDisabledStacks().size());
        assertEquals(140.5, reparsed.getDisabledStacks().get(0).getX(), 1e-6);
        assertEquals(82.0, reparsed.getDisabledStacks().get(0).getY(), 1e-6);
        assertEquals(BlockOp.CHANGE_VAR, reparsed.getDisabledStacks().get(0).getBlocks().get(0).getOp());

        MockMcBridge bridge = new MockMcBridge();
        ScriptScheduler scheduler = new ScriptScheduler(
                bridge,
                ExecutionConfig.defaults(),
                LifecycleConfig.defaults(),
                () -> 0L
        );
        scheduler.loadScript(reparsed);
        scheduler.tick();
        assertEquals(0.0, scheduler.getVariableStore().get("counter").asNumber(), 1e-9);
    }

    @Test
    void roundTripsDisabledFloatingExprsAndIncompleteBooleanSlotsSafely() {
        FloatingExprDef capsule = new FloatingExprDef(
                90.0,
                55.0,
                ExprNode.builder(ExprOp.ADD)
                        .left(ExprNode.builder(ExprOp.CONST_NUMBER).numberValue(0.0).build())
                        .right(ExprNode.builder(ExprOp.CONST_NUMBER).numberValue(0.0).build())
                        .build()
        );
        FloatingExprDef incompleteDiamond = new FloatingExprDef(
                210.0,
                75.0,
                ExprNode.builder(ExprOp.AND).build()
        );
        String baseJson = "{\n"
                + "  \"schemaVersion\": 1,\n"
                + "  \"mcVersion\": \"1.21.10\",\n"
                + "  \"scriptName\": \"floating_expr_test\",\n"
                + "  \"variables\": [],\n"
                + "  \"customBlocks\": [],\n"
                + "  \"threads\": []\n"
                + "}";
        ScriptIr base = IrParser.parse(baseJson);
        ScriptIr withFloating = new ScriptIr(
                base.getSchemaVersion(),
                base.getMcVersion(),
                base.getScriptName(),
                base.getVariables(),
                base.getCustomBlocks(),
                base.getThreads(),
                Collections.<FloatingStackDef>emptyList(),
                java.util.Arrays.asList(capsule, incompleteDiamond)
        );

        String serialized = IrSerializer.serialize(withFloating);
        assertTrue(serialized.contains("\"disabledExprs\""));
        ScriptIr reparsed = IrParser.parse(serialized);
        assertEquals(2, reparsed.getDisabledExprs().size());
        assertEquals(90.0, reparsed.getDisabledExprs().get(0).getX(), 1e-6);
        assertEquals(ExprOp.ADD, reparsed.getDisabledExprs().get(0).getExpr().getOp());
        assertEquals(ExprOp.AND, reparsed.getDisabledExprs().get(1).getExpr().getOp());
        assertEquals(ExprOp.CONST_BOOL, reparsed.getDisabledExprs().get(1).getExpr().getLeft().getOp());
        assertFalse(reparsed.getDisabledExprs().get(1).getExpr().getLeft().getBooleanValue());

        MockMcBridge bridge = new MockMcBridge();
        ScriptScheduler scheduler = new ScriptScheduler(
                bridge,
                ExecutionConfig.defaults(),
                LifecycleConfig.defaults(),
                () -> 0L
        );
        scheduler.loadScript(reparsed);
        scheduler.tick();
    }

    private static ExprNode num(double v) {
        return ExprNode.builder(ExprOp.CONST_NUMBER).numberValue(v).build();
    }

    private static ExprNode boolLit(boolean b) {
        return ExprNode.builder(ExprOp.CONST_BOOL).booleanValue(b).build();
    }

    private static ExprNode bin(ExprOp op, ExprNode left, ExprNode right) {
        return ExprNode.builder(op).left(left).right(right).build();
    }

    @Test
    void evaluatesAndRoundTripsPowLteGteAndXor() {
        ExprNode cond = bin(
                ExprOp.XOR,
                bin(ExprOp.GTE, bin(ExprOp.POW, num(2.0), num(3.0)), num(8.0)),
                bin(ExprOp.LTE, num(5.0), num(4.0))
        );
        BlockNode setResult = BlockNode.builder("set_res", BlockOp.SET_VAR)
                .varName("ok")
                .valueExpr(cond)
                .build();
        OnStartConfig onStart = new OnStartConfig(TriggerType.ON_SCRIPT_LOAD, null, null, null, ReentryPolicy.IGNORE, 10);
        ThreadDef thread = new ThreadDef(
                "t_math",
                "MathOps",
                onStart,
                Collections.singletonList(setResult)
        );
        ScriptIr ir = new ScriptIr(
                1,
                "1.21.10",
                "math_ops_test",
                Collections.singletonList(new com.macroblocks.core.ir.VariableDef("ok", ValueType.BOOLEAN, com.macroblocks.core.value.MacroValue.ofBoolean(false))),
                Collections.<com.macroblocks.core.ir.CustomBlockDef>emptyList(),
                Collections.singletonList(thread)
        );

        String serialized = IrSerializer.serialize(ir);
        assertTrue(serialized.contains("\"POW\""));
        assertTrue(serialized.contains("\"XOR\""));
        assertTrue(serialized.contains("\"GTE\""));
        assertTrue(serialized.contains("\"LTE\""));

        ScriptIr reparsed = IrParser.parse(serialized);
        MockMcBridge bridge = new MockMcBridge();
        ScriptScheduler scheduler = new ScriptScheduler(
                bridge,
                ExecutionConfig.defaults(),
                LifecycleConfig.defaults(),
                () -> 0L
        );
        scheduler.loadScript(reparsed);
        scheduler.tick();

        assertTrue(scheduler.getVariableStore().get("ok").asBoolean());

        // Verify true XOR true evaluates to false
        ExprNode xorTrueTrue = bin(ExprOp.XOR, boolLit(true), boolLit(true));
        BlockNode setBothTrue = BlockNode.builder("set_res2", BlockOp.SET_VAR)
                .varName("ok")
                .valueExpr(xorTrueTrue)
                .build();
        ScriptIr ir2 = new ScriptIr(
                1,
                "1.21.10",
                "xor_false_test",
                ir.getVariables(),
                Collections.<com.macroblocks.core.ir.CustomBlockDef>emptyList(),
                Collections.singletonList(new ThreadDef(
                        "t2", "XorFalse", onStart, Collections.singletonList(setBothTrue)))
        );
        ScriptScheduler scheduler2 = new ScriptScheduler(bridge, ExecutionConfig.defaults(), LifecycleConfig.defaults(), () -> 0L);
        scheduler2.loadScript(ir2);
        scheduler2.tick();
        assertFalse(scheduler2.getVariableStore().get("ok").asBoolean());
    }

    @Test
    void evaluatesAndRoundTripsIfElseIfElseShortCircuitAndForLoopLocalVar() {
        ExprNode getX = ExprNode.builder(ExprOp.GET_VAR).name("x").build();
        ExprNode getI = ExprNode.builder(ExprOp.GET_VAR).name("i").build();
        ExprNode getJ = ExprNode.builder(ExprOp.GET_VAR).name("j").build();
        ExprNode getB = ExprNode.builder(ExprOp.GET_VAR).name("b").build();
        ExprNode getSum = ExprNode.builder(ExprOp.GET_VAR).name("sum").build();
        ExprNode getCount = ExprNode.builder(ExprOp.GET_VAR).name("count").build();

        BlockNode branchIf = BlockNode.builder("b_if", BlockOp.IF)
                .condition(bin(ExprOp.EQ, getX, num(1.0)))
                .doBlocks(Collections.singletonList(
                        BlockNode.builder("set_if", BlockOp.SET_VAR).varName("res").valueExpr(num(10.0)).build()
                ))
                .build();
        BlockNode branchElseIf1 = BlockNode.builder("b_elif1", BlockOp.ELSE_IF)
                .condition(bin(ExprOp.EQ, getX, num(2.0)))
                .doBlocks(Collections.singletonList(
                        BlockNode.builder("set_elif1", BlockOp.SET_VAR).varName("res").valueExpr(num(20.0)).build()
                ))
                .build();
        BlockNode branchElseIf2 = BlockNode.builder("b_elif2", BlockOp.ELSE_IF)
                .condition(bin(ExprOp.EQ, getX, num(2.0)))
                .doBlocks(Collections.singletonList(
                        BlockNode.builder("set_elif2", BlockOp.SET_VAR).varName("res").valueExpr(num(99.0)).build()
                ))
                .build();
        BlockNode branchElse = BlockNode.builder("b_else", BlockOp.ELSE)
                .doBlocks(Collections.singletonList(
                        BlockNode.builder("set_else", BlockOp.SET_VAR).varName("res").valueExpr(num(30.0)).build()
                ))
                .build();

        BlockNode yieldIf = BlockNode.builder("y_if", BlockOp.IF)
                .condition(boolLit(true))
                .doBlocks(Arrays.asList(
                        BlockNode.builder("y_wait", BlockOp.WAIT_TICKS).ticksExpr(num(1.0)).build(),
                        BlockNode.builder("y_set", BlockOp.SET_VAR).varName("yieldRes").valueExpr(num(40.0)).build()
                ))
                .build();
        BlockNode yieldElseIf = BlockNode.builder("y_elif", BlockOp.ELSE_IF)
                .condition(boolLit(true))
                .doBlocks(Collections.singletonList(
                        BlockNode.builder("y_set2", BlockOp.SET_VAR).varName("yieldRes").valueExpr(num(99.0)).build()
                ))
                .build();
        BlockNode yieldElse = BlockNode.builder("y_else", BlockOp.ELSE)
                .doBlocks(Collections.singletonList(
                        BlockNode.builder("y_set3", BlockOp.SET_VAR).varName("yieldRes").valueExpr(num(99.0)).build()
                ))
                .build();

        BlockNode forForward = BlockNode.builder("for_fwd", BlockOp.FOR)
                .varName("i")
                .fromExpr(num(1.0))
                .toExpr(num(5.0))
                .stepExpr(num(1.0))
                .autoYield(false)
                .doBlocks(Collections.singletonList(
                        BlockNode.builder("add_i", BlockOp.SET_VAR)
                                .varName("sum")
                                .valueExpr(bin(ExprOp.ADD, getSum, getI))
                                .build()
                ))
                .build();

        BlockNode forReverseWithContinue = BlockNode.builder("for_rev", BlockOp.FOR)
                .varName("j")
                .fromExpr(num(4.0))
                .toExpr(num(0.0))
                .stepExpr(num(-2.0))
                .autoYield(false)
                .doBlocks(Arrays.asList(
                        BlockNode.builder("skip_2", BlockOp.IF)
                                .condition(bin(ExprOp.EQ, getJ, num(2.0)))
                                .doBlocks(Collections.singletonList(BlockNode.builder("do_cont", BlockOp.CONTINUE).build()))
                                .build(),
                        BlockNode.builder("add_j", BlockOp.SET_VAR)
                                .varName("sum")
                                .valueExpr(bin(ExprOp.ADD, getSum, getJ))
                                .build()
                ))
                .build();

        BlockNode forZeroStep = BlockNode.builder("for_zero", BlockOp.FOR)
                .varName("z")
                .fromExpr(num(1.0))
                .toExpr(num(5.0))
                .stepExpr(num(0.0))
                .autoYield(false)
                .doBlocks(Collections.singletonList(
                        BlockNode.builder("never_run", BlockOp.SET_VAR).varName("sum").valueExpr(num(999.0)).build()
                ))
                .build();

        BlockNode forBreak = BlockNode.builder("for_brk", BlockOp.FOR)
                .varName("b")
                .fromExpr(num(1.0))
                .toExpr(num(10.0))
                .stepExpr(num(1.0))
                .autoYield(false)
                .doBlocks(Arrays.asList(
                        BlockNode.builder("brk_at_3", BlockOp.IF)
                                .condition(bin(ExprOp.EQ, getB, num(3.0)))
                                .doBlocks(Collections.singletonList(BlockNode.builder("do_brk", BlockOp.BREAK).build()))
                                .build(),
                        BlockNode.builder("inc_count", BlockOp.SET_VAR)
                                .varName("count")
                                .valueExpr(bin(ExprOp.ADD, getCount, num(1.0)))
                                .build()
                ))
                .build();

        OnStartConfig onStart = new OnStartConfig(TriggerType.ON_SCRIPT_LOAD, null, null, null, ReentryPolicy.IGNORE, 10);
        ThreadDef thread = new ThreadDef(
                "t_flow",
                "FlowOps",
                onStart,
                Arrays.asList(
                        branchIf, branchElseIf1, branchElseIf2, branchElse,
                        forForward, forReverseWithContinue, forZeroStep, forBreak,
                        yieldIf, yieldElseIf, yieldElse
                )
        );

        ScriptIr ir = new ScriptIr(
                1,
                "1.21.10",
                "if_elseif_else_for_test",
                Arrays.asList(
                        new VariableDef("x", ValueType.NUMBER, MacroValue.ofNumber(2.0)),
                        new VariableDef("res", ValueType.NUMBER, MacroValue.ofNumber(0.0)),
                        new VariableDef("yieldRes", ValueType.NUMBER, MacroValue.ofNumber(0.0)),
                        new VariableDef("sum", ValueType.NUMBER, MacroValue.ofNumber(0.0)),
                        new VariableDef("count", ValueType.NUMBER, MacroValue.ofNumber(0.0)),
                        new VariableDef("i", ValueType.NUMBER, MacroValue.ofNumber(777.0))
                ),
                Collections.<com.macroblocks.core.ir.CustomBlockDef>emptyList(),
                Collections.singletonList(thread)
        );

        String serialized = IrSerializer.serialize(ir);
        assertTrue(serialized.contains("\"ELSE_IF\""));
        assertTrue(serialized.contains("\"ELSE\""));
        assertTrue(serialized.contains("\"FOR\""));

        ScriptIr reparsed = IrParser.parse(serialized);
        MockMcBridge bridge = new MockMcBridge();
        ScriptScheduler scheduler = new ScriptScheduler(bridge, ExecutionConfig.defaults(), LifecycleConfig.defaults(), () -> 0L);
        scheduler.loadScript(reparsed);
        scheduler.tick();

        // Short-circuit hit else-if 1 (20), skipped else-if 2 and else; yieldIf yielded on WAIT_TICKS
        assertEquals(20.0, scheduler.getVariableStore().get("res").asNumber(), 1e-9);
        assertEquals(0.0, scheduler.getVariableStore().get("yieldRes").asNumber(), 1e-9);
        // sum = (1+2+3+4+5) + (4+0) = 19, count = 2
        assertEquals(19.0, scheduler.getVariableStore().get("sum").asNumber(), 1e-9);
        assertEquals(2.0, scheduler.getVariableStore().get("count").asNumber(), 1e-9);
        // Loop-local "i" shadowed global "i" without overwriting it, and "j"/"z"/"b" were not leaked globally
        assertEquals(777.0, scheduler.getVariableStore().get("i").asNumber(), 1e-9);
        assertFalse(scheduler.getVariableStore().has("j"));
        assertFalse(scheduler.getVariableStore().has("z"));
        assertFalse(scheduler.getVariableStore().has("b"));

        // Second tick completes yieldIf and must skip yieldElseIf / yieldElse
        scheduler.tick();
        assertEquals(40.0, scheduler.getVariableStore().get("yieldRes").asNumber(), 1e-9);

        // Verify fallthrough to ELSE when x = 99
        ScriptIr elseIr = new ScriptIr(
                1,
                "1.21.10",
                "else_fallthrough_test",
                Arrays.asList(
                        new VariableDef("x", ValueType.NUMBER, MacroValue.ofNumber(99.0)),
                        new VariableDef("res", ValueType.NUMBER, MacroValue.ofNumber(0.0))
                ),
                Collections.<com.macroblocks.core.ir.CustomBlockDef>emptyList(),
                Collections.singletonList(new ThreadDef(
                        "t_else", "ElseFallthrough", onStart,
                        Arrays.asList(branchIf, branchElseIf1, branchElse)
                ))
        );
        ScriptScheduler elseScheduler = new ScriptScheduler(bridge, ExecutionConfig.defaults(), LifecycleConfig.defaults(), () -> 0L);
        elseScheduler.loadScript(elseIr);
        elseScheduler.tick();
        assertEquals(30.0, elseScheduler.getVariableStore().get("res").asNumber(), 1e-9);
    }
}
