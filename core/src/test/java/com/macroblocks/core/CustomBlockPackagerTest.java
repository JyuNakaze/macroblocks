package com.macroblocks.core;

import com.macroblocks.core.ir.BlockNode;
import com.macroblocks.core.ir.BlockOp;
import com.macroblocks.core.ir.CustomBlockDef;
import com.macroblocks.core.ir.CustomBlockPackager;
import com.macroblocks.core.ir.CustomBlockParam;
import com.macroblocks.core.ir.CustomBlockPart;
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
import com.macroblocks.core.value.MacroValue;
import com.macroblocks.core.value.ValueType;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

public class CustomBlockPackagerTest {

    @Test
    void packagesSerializesAndParsesCustomBlock() {
        CustomBlockDef def = CustomBlockPackager.packageBlocks(
                "eat_beef",
                Collections.singletonList(new CustomBlockParam("ticks", ValueType.NUMBER)),
                Arrays.asList(
                        BlockNode.builder("b1", BlockOp.SELECT_ITEM)
                                .itemIdExpr(ExprNode.builder(ExprOp.CONST_STRING).stringValue("minecraft:cooked_beef").build())
                                .build(),
                        BlockNode.builder("b2", BlockOp.KEY_HOLD)
                                .logicalKey(com.macroblocks.core.bridge.LogicalKey.USE)
                                .ticksExpr(ExprNode.builder(ExprOp.GET_VAR).name("ticks").build())
                                .build()
                )
        );

        String json = CustomBlockPackager.serializeCustomBlock(def);
        CustomBlockDef reparsed = CustomBlockPackager.parseCustomBlock(json);
        assertEquals("eat_beef", reparsed.getName());
        assertEquals(1, reparsed.getParams().size());
        assertEquals(2, reparsed.getBody().size());
    }

    @Test
    void inlinesTransitiveCustomBlockDependenciesWithoutCycles() {
        CustomBlockDef leaf = CustomBlockPackager.packageBlocks(
                "leaf_step",
                Collections.<CustomBlockParam>emptyList(),
                Collections.singletonList(BlockNode.builder("l1", BlockOp.YIELD).build())
        );
        CustomBlockDef middle = CustomBlockPackager.packageBlocks(
                "mid_step",
                Collections.<CustomBlockParam>emptyList(),
                Arrays.asList(
                        BlockNode.builder("m1", BlockOp.CALL_CUSTOM).customBlockName("leaf_step").build(),
                        BlockNode.builder("m2", BlockOp.CALL_CUSTOM).customBlockName("mid_step").build()
                )
        );

        final Map<String, CustomBlockDef> library = new HashMap<String, CustomBlockDef>();
        library.put("leaf_step", leaf);
        library.put("mid_step", middle);

        ThreadDef thread = new ThreadDef(
                "t1",
                "Main",
                new OnStartConfig(TriggerType.ON_SCRIPT_LOAD, null, null, null, ReentryPolicy.IGNORE, 5),
                Collections.singletonList(
                        BlockNode.builder("c1", BlockOp.CALL_CUSTOM).customBlockName("mid_step").build()
                )
        );
        ScriptIr script = new ScriptIr(
                1,
                "1.21.10",
                "export_demo",
                Collections.<VariableDef>emptyList(),
                Collections.<CustomBlockDef>emptyList(),
                Collections.singletonList(thread)
        );

        ScriptIr inlined = CustomBlockPackager.inlineDependencies(script, library::get);
        assertNotNull(inlined.findCustomBlock("mid_step"));
        assertNotNull(inlined.findCustomBlock("leaf_step"));
        assertEquals(2, inlined.getCustomBlocks().size());

        // Round-trip through JSON
        ScriptIr reparsed = IrParser.parse(IrSerializer.serialize(inlined));
        assertNotNull(reparsed.findCustomBlock("leaf_step"));
    }

    @Test
    void customBlockSignaturePartsAndCanvasPositionRoundTripAndExecute() {
        java.util.List<CustomBlockPart> sig = Arrays.asList(
                CustomBlockPart.text("abc"),
                CustomBlockPart.param("j"),
                CustomBlockPart.text("to"),
                CustomBlockPart.param("k")
        );
        java.util.List<CustomBlockParam> params = Arrays.asList(
                new CustomBlockParam("j", ValueType.NUMBER),
                new CustomBlockParam("k", ValueType.NUMBER)
        );
        java.util.List<BlockNode> body = Arrays.asList(
                BlockNode.builder("cb1", BlockOp.SET_VAR)
                        .varName("result")
                        .valueExpr(ExprNode.builder(ExprOp.ADD)
                                .left(ExprNode.builder(ExprOp.GET_VAR).name("j").build())
                                .right(ExprNode.builder(ExprOp.GET_VAR).name("k").build())
                                .build())
                        .build(),
                BlockNode.builder("cb2", BlockOp.RETURN).build(),
                BlockNode.builder("cb3", BlockOp.SET_VAR)
                        .varName("result")
                        .valueExpr(ExprNode.builder(ExprOp.CONST_NUMBER).numberValue(-1.0).build())
                        .build()
        );
        CustomBlockDef def = new CustomBlockDef("abc", params, sig, body, 128.5, 256.25, true);
        ThreadDef main = new ThreadDef(
                "t_main",
                "Main",
                new OnStartConfig(TriggerType.ON_SCRIPT_LOAD, null, null, null, ReentryPolicy.IGNORE, 0),
                Collections.singletonList(
                        BlockNode.builder("call1", BlockOp.CALL_CUSTOM)
                                .customBlockName("abc")
                                .args(Arrays.asList(
                                        ExprNode.builder(ExprOp.CONST_NUMBER).numberValue(13.0).build(),
                                        ExprNode.builder(ExprOp.CONST_NUMBER).numberValue(29.0).build()
                                ))
                                .build()
                )
        );
        ScriptIr script = new ScriptIr(
                1,
                "1.21.10",
                "custom_sig_demo",
                Collections.singletonList(new VariableDef("result", ValueType.NUMBER, MacroValue.ofNumber(0.0))),
                Collections.singletonList(def),
                Collections.singletonList(main)
        );

        String json = IrSerializer.serialize(script);
        ScriptIr reparsed = IrParser.parse(json);
        CustomBlockDef rpDef = reparsed.findCustomBlock("abc");
        assertNotNull(rpDef);
        assertTrue(rpDef.hasCanvasPos());
        assertEquals(128.5, rpDef.getCanvasX(), 1e-6);
        assertEquals(256.25, rpDef.getCanvasY(), 1e-6);
        assertEquals(4, rpDef.getSignatureParts().size());
        assertEquals(CustomBlockPart.Kind.TEXT, rpDef.getSignatureParts().get(0).getKind());
        assertEquals("abc", rpDef.getSignatureParts().get(0).getText());
        assertEquals(CustomBlockPart.Kind.PARAM, rpDef.getSignatureParts().get(1).getKind());
        assertEquals("j", rpDef.getSignatureParts().get(1).getText());
        assertEquals(CustomBlockPart.Kind.TEXT, rpDef.getSignatureParts().get(2).getKind());
        assertEquals("to", rpDef.getSignatureParts().get(2).getText());
        assertEquals(CustomBlockPart.Kind.PARAM, rpDef.getSignatureParts().get(3).getKind());
        assertEquals("k", rpDef.getSignatureParts().get(3).getText());

        // Execute multi-param CALL_CUSTOM and ensure RETURN stops before cb3
        MockMcBridge bridge = new MockMcBridge();
        ScriptScheduler scheduler = new ScriptScheduler(bridge, ExecutionConfig.defaults(), LifecycleConfig.defaults(), () -> 0L);
        scheduler.loadScript(reparsed);
        scheduler.tick();
        assertEquals(42.0, scheduler.getVariableStore().get("result").asNumber(), 1e-9);
    }
}
