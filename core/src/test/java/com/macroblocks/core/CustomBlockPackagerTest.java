package com.macroblocks.core;

import com.macroblocks.core.ir.BlockNode;
import com.macroblocks.core.ir.BlockOp;
import com.macroblocks.core.ir.CustomBlockDef;
import com.macroblocks.core.ir.CustomBlockPackager;
import com.macroblocks.core.ir.CustomBlockParam;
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
}
