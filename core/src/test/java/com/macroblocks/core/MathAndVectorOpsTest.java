package com.macroblocks.core;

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
import com.macroblocks.core.mock.MockMcBridge;
import com.macroblocks.core.runtime.ExecutionConfig;
import com.macroblocks.core.runtime.LifecycleConfig;
import com.macroblocks.core.runtime.ScriptScheduler;
import com.macroblocks.core.value.MacroValue;
import com.macroblocks.core.value.ValueType;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

public class MathAndVectorOpsTest {

    private static ExprNode num(double v) {
        return ExprNode.builder(ExprOp.CONST_NUMBER).numberValue(v).build();
    }

    private static ExprNode vec(double x, double y, double z) {
        return ExprNode.builder(ExprOp.CONST_VEC3).xExpr(num(x)).yExpr(num(y)).zExpr(num(z)).build();
    }

    private static BlockNode set(String id, String var, ExprNode expr) {
        return BlockNode.builder(id, BlockOp.SET_VAR).varName(var).valueExpr(expr).build();
    }

    @Test
    void polymorphicArithmeticSupportsVectorsAndScalars() {
        List<BlockNode> body = Arrays.asList(
                set("1", "v_add", ExprNode.builder(ExprOp.ADD).left(vec(1, 2, 3)).right(vec(4, 5, 6)).build()),
                set("2", "v_sub", ExprNode.builder(ExprOp.SUB).left(vec(5, 7, 9)).right(vec(1, 2, 3)).build()),
                set("3", "v_mul_s", ExprNode.builder(ExprOp.MUL).left(vec(1, 2, 3)).right(num(2)).build()),
                set("4", "s_mul_v", ExprNode.builder(ExprOp.MUL).left(num(3)).right(vec(1, 2, 3)).build()),
                set("5", "v_mul_v", ExprNode.builder(ExprOp.MUL).left(vec(2, 3, 4)).right(vec(5, 6, 7)).build()),
                set("6", "v_div_s", ExprNode.builder(ExprOp.DIV).left(vec(4, 6, 8)).right(num(2)).build()),
                set("7", "v_div_0", ExprNode.builder(ExprOp.DIV).left(vec(4, 6, 8)).right(num(0)).build()),
                set("8", "v_div_v", ExprNode.builder(ExprOp.DIV).left(vec(10, 12, 5)).right(vec(2, 3, 0)).build()),
                set("9", "n_add", ExprNode.builder(ExprOp.ADD).left(num(3)).right(num(4)).build())
        );
        ScriptIr ir = new ScriptIr(
                1, "1.21.10", "poly_math",
                Collections.emptyList(), Collections.emptyList(),
                Collections.singletonList(new ThreadDef(
                        "t1", "poly",
                        new OnStartConfig(TriggerType.ON_SCRIPT_LOAD, null, null, null, ReentryPolicy.IGNORE, 0),
                        body
                ))
        );
        MockMcBridge bridge = new MockMcBridge();
        ScriptScheduler scheduler = new ScriptScheduler(bridge, ExecutionConfig.defaults(), LifecycleConfig.defaults(), () -> 0L);
        scheduler.loadScript(ir);
        scheduler.tick();

        assertEquals(new Vec3d(5, 7, 9), scheduler.getVariableStore().get("v_add").asVector3());
        assertEquals(new Vec3d(4, 5, 6), scheduler.getVariableStore().get("v_sub").asVector3());
        assertEquals(new Vec3d(2, 4, 6), scheduler.getVariableStore().get("v_mul_s").asVector3());
        assertEquals(new Vec3d(3, 6, 9), scheduler.getVariableStore().get("s_mul_v").asVector3());
        assertEquals(new Vec3d(10, 18, 28), scheduler.getVariableStore().get("v_mul_v").asVector3());
        assertEquals(new Vec3d(2, 3, 4), scheduler.getVariableStore().get("v_div_s").asVector3());
        assertEquals(Vec3d.ZERO, scheduler.getVariableStore().get("v_div_0").asVector3());
        assertEquals(new Vec3d(5, 4, 0), scheduler.getVariableStore().get("v_div_v").asVector3());
        assertEquals(ValueType.NUMBER, scheduler.getVariableStore().get("n_add").getType());
        assertEquals(7.0, scheduler.getVariableStore().get("n_add").asNumber(), 1e-9);
    }

    @Test
    void numberAndVectorFunctionsEvaluateAndRoundTripThroughIr() {
        List<BlockNode> body = Arrays.asList(
                set("r1", "rnd", ExprNode.builder(ExprOp.RANDOM_RANGE).left(num(10)).right(num(5)).build()),
                set("m1", "m_min", ExprNode.builder(ExprOp.MIN).left(num(8)).right(num(3)).build()),
                set("m2", "m_max", ExprNode.builder(ExprOp.MAX).left(num(8)).right(num(3)).build()),
                set("u1", "u_abs", ExprNode.builder(ExprOp.MATH_UNARY).infoProp("ABS").left(num(-4.5)).build()),
                set("u2", "u_floor", ExprNode.builder(ExprOp.MATH_UNARY).infoProp("FLOOR").left(num(3.9)).build()),
                set("u3", "u_ceil", ExprNode.builder(ExprOp.MATH_UNARY).infoProp("CEIL").left(num(3.1)).build()),
                set("u4", "u_round", ExprNode.builder(ExprOp.MATH_UNARY).infoProp("ROUND").left(num(3.5)).build()),
                set("u5", "u_sqrt", ExprNode.builder(ExprOp.MATH_UNARY).infoProp("SQRT").left(num(9)).build()),
                set("u6", "u_sin", ExprNode.builder(ExprOp.MATH_UNARY).infoProp("SIN").left(num(Math.PI / 2.0)).build()),
                set("u7", "u_cos", ExprNode.builder(ExprOp.MATH_UNARY).infoProp("COS").left(num(0)).build()),
                set("u8", "u_tan", ExprNode.builder(ExprOp.MATH_UNARY).infoProp("TAN").left(num(0)).build()),
                set("u9", "u_asin", ExprNode.builder(ExprOp.MATH_UNARY).infoProp("ASIN").left(num(1)).build()),
                set("u10", "u_acos", ExprNode.builder(ExprOp.MATH_UNARY).infoProp("ACOS").left(num(1)).build()),
                set("u11", "u_atan", ExprNode.builder(ExprOp.MATH_UNARY).infoProp("ATAN").left(num(1)).build()),
                set("u12", "u_ln", ExprNode.builder(ExprOp.MATH_UNARY).infoProp("LN").left(num(Math.E)).build()),
                set("u13", "u_log", ExprNode.builder(ExprOp.MATH_UNARY).infoProp("LOG10").left(num(100)).build()),
                set("u14", "u_d2r", ExprNode.builder(ExprOp.MATH_UNARY).infoProp("DEG2RAD").left(num(180)).build()),
                set("u15", "u_r2d", ExprNode.builder(ExprOp.MATH_UNARY).infoProp("RAD2DEG").left(num(Math.PI)).build()),
                set("vu1", "vu_x", ExprNode.builder(ExprOp.VEC3_UNARY).infoProp("X").left(vec(3, 4, 0)).build()),
                set("vu2", "vu_y", ExprNode.builder(ExprOp.VEC3_UNARY).infoProp("Y").left(vec(3, 4, 0)).build()),
                set("vu3", "vu_z", ExprNode.builder(ExprOp.VEC3_UNARY).infoProp("Z").left(vec(3, 4, 12)).build()),
                set("vu4", "vu_len", ExprNode.builder(ExprOp.VEC3_UNARY).infoProp("LENGTH").left(vec(3, 4, 0)).build()),
                set("vu5", "vu_norm", ExprNode.builder(ExprOp.VEC3_UNARY).infoProp("NORM").left(vec(3, 4, 0)).build()),
                set("vu6", "vu_empty", ExprNode.builder(ExprOp.VEC3_UNARY).infoProp("LENGTH").build()),
                set("vb1", "vb_dot", ExprNode.builder(ExprOp.VEC3_BINARY).infoProp("DOT").left(vec(1, 2, 3)).right(vec(4, 5, 6)).build()),
                set("vb2", "vb_dist", ExprNode.builder(ExprOp.VEC3_BINARY).infoProp("DIST").left(vec(0, 0, 0)).right(vec(3, 4, 0)).build()),
                set("vb3", "vb_cross", ExprNode.builder(ExprOp.VEC3_BINARY).infoProp("CROSS").left(vec(1, 0, 0)).right(vec(0, 1, 0)).build()),
                set("vb4", "vb_angle", ExprNode.builder(ExprOp.VEC3_BINARY).infoProp("ANGLE").left(vec(1, 0, 0)).right(vec(0, 1, 0)).build()),
                set("vb5", "vb_clamp", ExprNode.builder(ExprOp.VEC3_BINARY).infoProp("CLAMP").left(vec(6, 8, 0)).right(num(5)).build()),
                set("vb6", "vb_min", ExprNode.builder(ExprOp.VEC3_BINARY).infoProp("MIN").left(vec(1, 5, 3)).right(vec(4, 2, 6)).build()),
                set("vb7", "vb_max", ExprNode.builder(ExprOp.VEC3_BINARY).infoProp("MAX").left(vec(1, 5, 3)).right(vec(4, 2, 6)).build()),
                set("vb8", "vb_proj", ExprNode.builder(ExprOp.VEC3_BINARY).infoProp("PROJECT").left(vec(3, 4, 0)).right(vec(1, 0, 0)).build()),
                set("vb9", "vb_scale", ExprNode.builder(ExprOp.VEC3_BINARY).infoProp("SCALE").left(vec(1, 2, 3)).right(num(3)).build())
        );
        ScriptIr original = new ScriptIr(
                1, "1.21.10", "math_vec",
                Collections.emptyList(), Collections.emptyList(),
                Collections.singletonList(new ThreadDef(
                        "t1", "mv",
                        new OnStartConfig(TriggerType.ON_SCRIPT_LOAD, null, null, null, ReentryPolicy.IGNORE, 0),
                        body
                ))
        );
        String json = IrSerializer.serialize(original);
        ScriptIr parsed = IrParser.parse(json);

        MockMcBridge bridge = new MockMcBridge();
        ScriptScheduler scheduler = new ScriptScheduler(bridge, ExecutionConfig.defaults(), LifecycleConfig.defaults(), () -> 0L);
        scheduler.loadScript(parsed);
        scheduler.tick();

        double rnd = scheduler.getVariableStore().get("rnd").asNumber();
        assertTrue(rnd >= 5.0 && rnd <= 10.0);
        assertEquals(3.0, scheduler.getVariableStore().get("m_min").asNumber(), 1e-9);
        assertEquals(8.0, scheduler.getVariableStore().get("m_max").asNumber(), 1e-9);
        assertEquals(4.5, scheduler.getVariableStore().get("u_abs").asNumber(), 1e-9);
        assertEquals(3.0, scheduler.getVariableStore().get("u_floor").asNumber(), 1e-9);
        assertEquals(4.0, scheduler.getVariableStore().get("u_ceil").asNumber(), 1e-9);
        assertEquals(4.0, scheduler.getVariableStore().get("u_round").asNumber(), 1e-9);
        assertEquals(3.0, scheduler.getVariableStore().get("u_sqrt").asNumber(), 1e-9);
        assertEquals(1.0, scheduler.getVariableStore().get("u_sin").asNumber(), 1e-9);
        assertEquals(1.0, scheduler.getVariableStore().get("u_cos").asNumber(), 1e-9);
        assertEquals(0.0, scheduler.getVariableStore().get("u_tan").asNumber(), 1e-9);
        assertEquals(Math.PI / 2.0, scheduler.getVariableStore().get("u_asin").asNumber(), 1e-9);
        assertEquals(0.0, scheduler.getVariableStore().get("u_acos").asNumber(), 1e-9);
        assertEquals(Math.PI / 4.0, scheduler.getVariableStore().get("u_atan").asNumber(), 1e-9);
        assertEquals(1.0, scheduler.getVariableStore().get("u_ln").asNumber(), 1e-9);
        assertEquals(2.0, scheduler.getVariableStore().get("u_log").asNumber(), 1e-9);
        assertEquals(Math.PI, scheduler.getVariableStore().get("u_d2r").asNumber(), 1e-9);
        assertEquals(180.0, scheduler.getVariableStore().get("u_r2d").asNumber(), 1e-9);

        assertEquals(3.0, scheduler.getVariableStore().get("vu_x").asNumber(), 1e-9);
        assertEquals(4.0, scheduler.getVariableStore().get("vu_y").asNumber(), 1e-9);
        assertEquals(12.0, scheduler.getVariableStore().get("vu_z").asNumber(), 1e-9);
        assertEquals(5.0, scheduler.getVariableStore().get("vu_len").asNumber(), 1e-9);
        assertEquals(new Vec3d(0.6, 0.8, 0.0), scheduler.getVariableStore().get("vu_norm").asVector3());
        assertEquals(0.0, scheduler.getVariableStore().get("vu_empty").asNumber(), 1e-9);

        assertEquals(32.0, scheduler.getVariableStore().get("vb_dot").asNumber(), 1e-9);
        assertEquals(5.0, scheduler.getVariableStore().get("vb_dist").asNumber(), 1e-9);
        assertEquals(new Vec3d(0, 0, 1), scheduler.getVariableStore().get("vb_cross").asVector3());
        assertEquals(90.0, scheduler.getVariableStore().get("vb_angle").asNumber(), 1e-9);
        assertEquals(new Vec3d(3, 4, 0), scheduler.getVariableStore().get("vb_clamp").asVector3());
        assertEquals(new Vec3d(1, 2, 3), scheduler.getVariableStore().get("vb_min").asVector3());
        assertEquals(new Vec3d(4, 5, 6), scheduler.getVariableStore().get("vb_max").asVector3());
        assertEquals(new Vec3d(3, 0, 0), scheduler.getVariableStore().get("vb_proj").asVector3());
        assertEquals(new Vec3d(3, 6, 9), scheduler.getVariableStore().get("vb_scale").asVector3());
    }
}
