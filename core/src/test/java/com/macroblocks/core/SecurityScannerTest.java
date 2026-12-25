package com.macroblocks.core;

import com.macroblocks.core.ir.IrParser;
import com.macroblocks.core.ir.IrSerializer;
import com.macroblocks.core.ir.ScriptIr;
import com.macroblocks.core.mock.MockMcBridge;
import com.macroblocks.core.runtime.ScriptScheduler;
import com.macroblocks.core.security.SecurityFinding;
import com.macroblocks.core.security.SecurityScanReport;
import com.macroblocks.core.security.SecurityScanner;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

public class SecurityScannerTest {

    @Test
    void detectsSensitiveBlocksAcrossThreadsAndCustomBlocksAndVersionMismatch() {
        String json = "{\n"
                + "  \"schemaVersion\": 1,\n"
                + "  \"mcVersion\": \"1.20.1\",\n"
                + "  \"scriptName\": \"suspicious\",\n"
                + "  \"variables\": [],\n"
                + "  \"customBlocks\": [\n"
                + "    {\n"
                + "      \"name\": \"nuke_helper\",\n"
                + "      \"params\": [],\n"
                + "      \"body\": [\n"
                + "        { \"id\": \"cb1\", \"op\": \"CHAT_ACTION\", \"mode\": \"RUN_COMMAND\", \"text\": \"/gamemode creative\" }\n"
                + "      ]\n"
                + "    }\n"
                + "  ],\n"
                + "  \"threads\": [\n"
                + "    {\n"
                + "      \"id\": \"t1\",\n"
                + "      \"onStart\": { \"triggerType\": \"ON_SCRIPT_LOAD\", \"priority\": 5 },\n"
                + "      \"body\": [\n"
                + "        { \"id\": \"b1\", \"op\": \"CHAT_ACTION\", \"mode\": \"SEND_CHAT\", \"text\": \"hello all\" },\n"
                + "        { \"id\": \"b2\", \"op\": \"SESSION_ACTION\", \"mode\": \"DISCONNECT\" },\n"
                + "        { \"id\": \"b3\", \"op\": \"KEY_ACTION\", \"key\": \"DROP\", \"mode\": \"PRESS\" }\n"
                + "      ]\n"
                + "    }\n"
                + "  ]\n"
                + "}";

        ScriptIr ir = IrParser.parse(json);
        // Also verify round-trip serialization of new sensitive opcodes
        ScriptIr reparsed = IrParser.parse(IrSerializer.serialize(ir));

        SecurityScanReport report = SecurityScanner.scan(reparsed, "1.21.10");
        assertTrue(report.requiresUserConfirmation());
        assertTrue(report.hasVersionMismatch());
        assertTrue(report.hasSensitiveBlocks());
        assertEquals("1.20.1", report.getSourceMcVersion());
        assertEquals("1.21.10", report.getTargetMcVersion());
        assertEquals(4, report.getFindings().size());

        // Verify runtime execution of SEND_CHAT and RUN_COMMAND via MockMcBridge
        MockMcBridge bridge = new MockMcBridge();
        bridge.setHotbarItem(0, "minecraft:diamond");
        ScriptScheduler scheduler = new ScriptScheduler(
                bridge,
                com.macroblocks.core.runtime.ExecutionConfig.defaults(),
                com.macroblocks.core.runtime.LifecycleConfig.defaults(),
                () -> 0L
        );
        scheduler.loadScript(reparsed);
        scheduler.tick();
        assertEquals(1, bridge.getSentChats().size());
        assertEquals("hello all", bridge.getSentChats().get(0));
        assertTrue(bridge.isVirtualKeyDown(com.macroblocks.core.bridge.LogicalKey.DROP));

        // Verify clean script reports safe
        ScriptIr safe = IrParser.parse(JsonAndIrParserTest.AUTO_WALK_AND_EAT_JSON);
        SecurityScanReport cleanReport = SecurityScanner.scan(safe, "1.21.10");
        assertTrue(cleanReport.isSafe());
        assertFalse(cleanReport.requiresUserConfirmation());
        assertEquals(SecurityFinding.Severity.CRITICAL, report.getFindings().get(3).getSeverity());
    }
}
