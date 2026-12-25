package com.macroblocks.core;

import com.macroblocks.core.ir.BlockOp;
import com.macroblocks.core.ir.IrParseException;
import com.macroblocks.core.ir.IrParser;
import com.macroblocks.core.ir.ReentryPolicy;
import com.macroblocks.core.ir.ScriptIr;
import com.macroblocks.core.ir.ThreadDef;
import com.macroblocks.core.ir.TriggerType;
import com.macroblocks.core.value.ValueType;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

public class JsonAndIrParserTest {

    public static final String AUTO_WALK_AND_EAT_JSON = "{\n"
            + "  \"schemaVersion\": 1,\n"
            + "  \"mcVersion\": \"1.21.10\",\n"
            + "  \"scriptName\": \"auto_walk_and_eat\",\n"
            + "  \"variables\": [\n"
            + "    { \"name\": \"hunger_threshold\", \"type\": \"NUMBER\", \"initialValue\": 14.0 }\n"
            + "  ],\n"
            + "  \"customBlocks\": [],\n"
            + "  \"threads\": [\n"
            + "    {\n"
            + "      \"id\": \"thread_walk\",\n"
            + "      \"name\": \"Toggle Walk\",\n"
            + "      \"onStart\": {\n"
            + "        \"triggerType\": \"HOTKEY\",\n"
            + "        \"hotkey\": \"G\",\n"
            + "        \"reentryPolicy\": \"TOGGLE\",\n"
            + "        \"priority\": 0\n"
            + "      },\n"
            + "      \"body\": [\n"
            + "        {\n"
            + "          \"id\": \"blk_1\",\n"
            + "          \"op\": \"WHILE\",\n"
            + "          \"condition\": { \"op\": \"CONST_BOOL\", \"value\": true },\n"
            + "          \"do\": [\n"
            + "            { \"id\": \"blk_2\", \"op\": \"KEY_HOLD\", \"key\": \"FORWARD\", \"ticks\": 1 }\n"
            + "          ]\n"
            + "        }\n"
            + "      ]\n"
            + "    },\n"
            + "    {\n"
            + "      \"id\": \"thread_eat\",\n"
            + "      \"name\": \"Auto Eat Guard\",\n"
            + "      \"onStart\": {\n"
            + "        \"triggerType\": \"ON_SCRIPT_LOAD\",\n"
            + "        \"reentryPolicy\": \"IGNORE\",\n"
            + "        \"priority\": 10\n"
            + "      },\n"
            + "      \"body\": [\n"
            + "        {\n"
            + "          \"id\": \"blk_10\",\n"
            + "          \"op\": \"WHILE\",\n"
            + "          \"condition\": { \"op\": \"CONST_BOOL\", \"value\": true },\n"
            + "          \"do\": [\n"
            + "            {\n"
            + "              \"id\": \"blk_11\",\n"
            + "              \"op\": \"WAIT_UNTIL\",\n"
            + "              \"condition\": {\n"
            + "                \"op\": \"LT\",\n"
            + "                \"left\": { \"op\": \"INFO_PLAYER\", \"prop\": \"HUNGER\" },\n"
            + "                \"right\": { \"op\": \"GET_VAR\", \"name\": \"hunger_threshold\" }\n"
            + "              }\n"
            + "            },\n"
            + "            {\n"
            + "              \"id\": \"blk_12\",\n"
            + "              \"op\": \"IF\",\n"
            + "              \"condition\": {\n"
            + "                \"op\": \"GTE\",\n"
            + "                \"left\": { \"op\": \"INFO_ITEM\", \"itemId\": \"minecraft:cooked_beef\", \"prop\": \"INV_SLOT\" },\n"
            + "                \"right\": { \"op\": \"CONST_NUMBER\", \"value\": 0.0 }\n"
            + "              },\n"
            + "              \"do\": [\n"
            + "                {\n"
            + "                  \"id\": \"blk_13\",\n"
            + "                  \"op\": \"MOVE_SLOT\",\n"
            + "                  \"fromRegion\": \"PLAYER\",\n"
            + "                  \"fromSlot\": { \"op\": \"INFO_ITEM\", \"itemId\": \"minecraft:cooked_beef\", \"prop\": \"INV_SLOT\" },\n"
            + "                  \"toRegion\": \"PLAYER\",\n"
            + "                  \"toSlot\": 0,\n"
            + "                  \"count\": -1\n"
            + "                },\n"
            + "                { \"id\": \"blk_14\", \"op\": \"SELECT_SLOT\", \"slot\": 0 },\n"
            + "                { \"id\": \"blk_15\", \"op\": \"KEY_HOLD\", \"key\": \"USE\", \"ticks\": 36 }\n"
            + "              ]\n"
            + "            }\n"
            + "          ]\n"
            + "        }\n"
            + "      ]\n"
            + "    }\n"
            + "  ]\n"
            + "}";

    @Test
    void parsesCanonicalAutoWalkAndEatSchema() {
        ScriptIr ir = IrParser.parse(AUTO_WALK_AND_EAT_JSON);
        assertEquals(1, ir.getSchemaVersion());
        assertEquals("1.21.10", ir.getMcVersion());
        assertEquals("auto_walk_and_eat", ir.getScriptName());
        assertEquals(1, ir.getVariables().size());
        assertEquals(ValueType.NUMBER, ir.getVariables().get(0).getType());
        assertEquals(14.0, ir.getVariables().get(0).getInitialValue().asNumber());
        assertEquals(2, ir.getThreads().size());

        ThreadDef walk = ir.getThreads().get(0);
        assertEquals("thread_walk", walk.getId());
        assertEquals(TriggerType.HOTKEY, walk.getOnStart().getTriggerType());
        assertEquals("G", walk.getOnStart().getHotkey());
        assertEquals(ReentryPolicy.TOGGLE, walk.getOnStart().getReentryPolicy());
        assertEquals(0, walk.getOnStart().getPriority());
        assertEquals(BlockOp.WHILE, walk.getBody().get(0).getOp());

        ThreadDef eat = ir.getThreads().get(1);
        assertEquals(TriggerType.ON_SCRIPT_LOAD, eat.getOnStart().getTriggerType());
        assertEquals(10, eat.getOnStart().getPriority());
    }

    @Test
    void parsesAllFiveVariableTypesAndCustomBlocks() {
        String json = "{\n"
                + "  \"schemaVersion\": 1,\n"
                + "  \"mcVersion\": \"1.21.10\",\n"
                + "  \"scriptName\": \"types_and_custom\",\n"
                + "  \"variables\": [\n"
                + "    { \"name\": \"num\", \"type\": \"NUMBER\", \"initialValue\": 42.5 },\n"
                + "    { \"name\": \"flag\", \"type\": \"BOOLEAN\", \"initialValue\": true },\n"
                + "    { \"name\": \"label\", \"type\": \"STRING\", \"initialValue\": \"hello\\nworld\" },\n"
                + "    { \"name\": \"pos\", \"type\": \"VECTOR3\", \"initialValue\": {\"x\": 1.0, \"y\": 64.0, \"z\": -2.5} },\n"
                + "    { \"name\": \"items\", \"type\": \"LIST\", \"initialValue\": [1, \"two\", true] }\n"
                + "  ],\n"
                + "  \"customBlocks\": [\n"
                + "    {\n"
                + "      \"name\": \"helper\",\n"
                + "      \"params\": [{\"name\": \"p\", \"type\": \"NUMBER\"}],\n"
                + "      \"body\": [{\"id\": \"c1\", \"op\": \"RETURN\"}]\n"
                + "    }\n"
                + "  ],\n"
                + "  \"threads\": []\n"
                + "}";

        ScriptIr ir = IrParser.parse(json);
        assertEquals(5, ir.getVariables().size());
        assertEquals(42.5, ir.getVariables().get(0).getInitialValue().asNumber());
        assertTrue(ir.getVariables().get(1).getInitialValue().asBoolean());
        assertEquals("hello\nworld", ir.getVariables().get(2).getInitialValue().asString());
        assertEquals(64.0, ir.getVariables().get(3).getInitialValue().asVector3().y);
        assertEquals(3, ir.getVariables().get(4).getInitialValue().asList().size());
        assertNotNull(ir.findCustomBlock("helper"));
    }

    @Test
    void rejectsUnsupportedSchemaAndMalformedJson() {
        assertThrows(IrParseException.class, () -> IrParser.parse("{bad json"));
        assertThrows(IrParseException.class, () -> IrParser.parse("{\"schemaVersion\": 99, \"scriptName\": \"x\"}"));
    }
}
