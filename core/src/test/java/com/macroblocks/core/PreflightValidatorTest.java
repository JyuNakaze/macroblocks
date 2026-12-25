package com.macroblocks.core;

import com.macroblocks.core.ir.IrParser;
import com.macroblocks.core.ir.ScriptIr;
import com.macroblocks.core.mock.MockMcBridge;
import com.macroblocks.core.validation.PreflightReport;
import com.macroblocks.core.validation.PreflightValidator;
import com.macroblocks.core.validation.ValidationIssue;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

public class PreflightValidatorTest {

    @Test
    void detectsInvalidItemBlockAndCustomBlockWithFuzzySuggestions() {
        String json = "{\n"
                + "  \"schemaVersion\": 1,\n"
                + "  \"mcVersion\": \"1.21.10\",\n"
                + "  \"scriptName\": \"preflight_bad\",\n"
                + "  \"variables\": [],\n"
                + "  \"customBlocks\": [],\n"
                + "  \"threads\": [\n"
                + "    {\n"
                + "      \"id\": \"t1\",\n"
                + "      \"onStart\": { \"triggerType\": \"ON_SCRIPT_LOAD\", \"priority\": 5 },\n"
                + "      \"body\": [\n"
                + "        { \"id\": \"blk_item\", \"op\": \"SET_VAR\", \"name\": \"s\", \"value\": { \"op\": \"INFO_ITEM\", \"itemId\": \"minecraft:coked_bef\", \"prop\": \"HOTBAR_SLOT\" } },\n"
                + "        {\n"
                + "          \"id\": \"blk_if\",\n"
                + "          \"op\": \"IF\",\n"
                + "          \"condition\": { \"op\": \"EQ\", \"left\": { \"op\": \"INFO_TARGET\", \"prop\": \"BLOCK_ID\", \"maxDistance\": 5 }, \"right\": { \"op\": \"CONST_STRING\", \"value\": \"minecraft:stne\" } },\n"
                + "          \"do\": [ { \"id\": \"blk_call\", \"op\": \"CALL_CUSTOM\", \"name\": \"missing_fn\" } ]\n"
                + "        }\n"
                + "      ]\n"
                + "    }\n"
                + "  ]\n"
                + "}";

        MockMcBridge bridge = new MockMcBridge();
        bridge.registerValidItemId("minecraft:cooked_beef");
        bridge.registerValidItemId("minecraft:cooked_porkchop");
        bridge.registerValidItemId("minecraft:diamond_sword");
        bridge.registerValidBlockId("minecraft:stone");
        bridge.registerValidBlockId("minecraft:cobblestone");
        bridge.registerValidBlockId("minecraft:dirt");

        ScriptIr ir = IrParser.parse(json);
        PreflightReport report = PreflightValidator.validate(ir, bridge);

        assertFalse(report.isValid());
        assertEquals(3, report.getIssues().size());
        assertTrue(report.hasBlockIssue("blk_item"));
        assertTrue(report.hasBlockIssue("blk_if"));
        assertTrue(report.hasBlockIssue("blk_call"));

        ValidationIssue itemIssue = report.getIssuesForBlock("blk_item").get(0);
        assertEquals(ValidationIssue.IssueKind.UNKNOWN_ITEM_ID, itemIssue.getKind());
        assertEquals("minecraft:cooked_beef", itemIssue.getSuggestions().get(0));

        ValidationIssue blockIssue = report.getIssuesForBlock("blk_if").get(0);
        assertEquals(ValidationIssue.IssueKind.UNKNOWN_BLOCK_ID, blockIssue.getKind());
        assertEquals("minecraft:stone", blockIssue.getSuggestions().get(0));
    }

    @Test
    void passesCleanlyWhenAllIdsExist() {
        MockMcBridge bridge = new MockMcBridge();
        bridge.registerValidItemId("minecraft:cooked_beef");
        ScriptIr ir = IrParser.parse(JsonAndIrParserTest.AUTO_WALK_AND_EAT_JSON);

        PreflightReport report = PreflightValidator.validate(ir, bridge);
        assertTrue(report.isValid());
    }

    @Test
    void validatesLiteralRunCommandSyntaxWithoutFlaggingDynamicOrSendChat() {
        String json = "{\n"
                + "  \"schemaVersion\": 1,\n"
                + "  \"mcVersion\": \"1.21.10\",\n"
                + "  \"scriptName\": \"cmd_syntax\",\n"
                + "  \"variables\": [{ \"name\": \"msg\", \"type\": \"STRING\", \"initialValue\": \"hi\" }],\n"
                + "  \"customBlocks\": [],\n"
                + "  \"threads\": [\n"
                + "    {\n"
                + "      \"id\": \"t1\",\n"
                + "      \"onStart\": { \"triggerType\": \"ON_SCRIPT_LOAD\", \"priority\": 0 },\n"
                + "      \"body\": [\n"
                + "        { \"id\": \"c_bad\", \"op\": \"CHAT_ACTION\", \"mode\": \"RUN_COMMAND\", \"text\": \"/givee @s diamond\" },\n"
                + "        { \"id\": \"c_ok\", \"op\": \"CHAT_ACTION\", \"mode\": \"RUN_COMMAND\", \"text\": \"/say ok\" },\n"
                + "        { \"id\": \"c_dyn\", \"op\": \"CHAT_ACTION\", \"mode\": \"RUN_COMMAND\", \"text\": { \"op\": \"GET_VAR\", \"name\": \"msg\" } },\n"
                + "        { \"id\": \"c_chat\", \"op\": \"CHAT_ACTION\", \"mode\": \"SEND_CHAT\", \"text\": \"/givee not a command\" }\n"
                + "      ]\n"
                + "    }\n"
                + "  ]\n"
                + "}";

        MockMcBridge bridge = new MockMcBridge();
        bridge.setCommandSyntaxValidator(cmd -> cmd != null && cmd.startsWith("/givee") ? "未知命令" : null);

        PreflightReport report = PreflightValidator.validate(IrParser.parse(json), bridge);
        assertFalse(report.isValid());
        assertEquals(1, report.getIssues().size());
        ValidationIssue issue = report.getIssues().get(0);
        assertEquals(ValidationIssue.IssueKind.INVALID_COMMAND_SYNTAX, issue.getKind());
        assertEquals("c_bad", issue.getBlockId());
        assertTrue(issue.getMessage().contains("未知命令"));
    }
}
