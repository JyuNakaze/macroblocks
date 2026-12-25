package com.macroblocks.core.security;

import com.macroblocks.core.bridge.LogicalKey;
import com.macroblocks.core.ir.BlockNode;
import com.macroblocks.core.ir.CustomBlockDef;
import com.macroblocks.core.ir.ExprNode;
import com.macroblocks.core.ir.ExprOp;
import com.macroblocks.core.ir.ScriptIr;
import com.macroblocks.core.ir.ThreadDef;

import java.util.ArrayList;
import java.util.List;

/**
 * Scans scripts and inlined custom blocks for sensitive actions (send_chat, run_command, drop_item)
 * and Minecraft version mismatches before first run.
 */
public final class SecurityScanner {
    private SecurityScanner() {
    }

    public static SecurityScanReport scan(ScriptIr script, String currentMcVersion) {
        if (script == null) {
            return new SecurityScanReport("", currentMcVersion, false, null);
        }
        String srcVer = script.getMcVersion() == null ? "" : script.getMcVersion().trim();
        String tgtVer = currentMcVersion == null ? "" : currentMcVersion.trim();
        boolean versionMismatch = !srcVer.isEmpty() && !tgtVer.isEmpty() && !srcVer.equals(tgtVer);

        List<SecurityFinding> findings = new ArrayList<SecurityFinding>();
        for (ThreadDef thread : script.getThreads()) {
            scanBlocks(thread.getBody(), "thread:" + thread.getId(), findings);
        }
        for (CustomBlockDef custom : script.getCustomBlocks()) {
            scanBlocks(custom.getBody(), "customBlock:" + custom.getName(), findings);
        }
        return new SecurityScanReport(srcVer, tgtVer, versionMismatch, findings);
    }

    private static void scanBlocks(List<BlockNode> blocks, String location, List<SecurityFinding> findings) {
        if (blocks == null) {
            return;
        }
        for (BlockNode block : blocks) {
            String blockId = block.getId() == null ? "" : block.getId();
            switch (block.getOp()) {
                case SEND_CHAT:
                    findings.add(new SecurityFinding(
                            SecurityFinding.FindingKind.SEND_CHAT,
                            SecurityFinding.Severity.HIGH,
                            location,
                            blockId,
                            "Sends chat message: " + describeExpr(block.getValueExpr())
                    ));
                    break;
                case RUN_COMMAND:
                    findings.add(new SecurityFinding(
                            SecurityFinding.FindingKind.RUN_COMMAND,
                            SecurityFinding.Severity.CRITICAL,
                            location,
                            blockId,
                            "Executes command: " + describeExpr(block.getValueExpr())
                    ));
                    break;
                case DROP_ITEM:
                    findings.add(new SecurityFinding(
                            SecurityFinding.FindingKind.DROP_ITEM,
                            SecurityFinding.Severity.HIGH,
                            location,
                            blockId,
                            "Drops item: " + describeExpr(block.getItemIdExpr())
                    ));
                    break;
                case KEY_HOLD:
                case KEY_PRESS:
                case KEY_ACTION:
                    if (block.getLogicalKey() == LogicalKey.DROP
                            && !"UP".equals(block.getActionMode())
                            && !"RELEASE_ALL".equals(block.getActionMode())) {
                        findings.add(new SecurityFinding(
                                SecurityFinding.FindingKind.KEY_DROP,
                                SecurityFinding.Severity.MEDIUM,
                                location,
                                blockId,
                                "Triggers logical DROP key (" + block.getOp().name() + ")"
                        ));
                    }
                    break;
                case CHAT_ACTION:
                    if ("RUN_COMMAND".equals(block.getActionMode())) {
                        findings.add(new SecurityFinding(
                                SecurityFinding.FindingKind.RUN_COMMAND,
                                SecurityFinding.Severity.CRITICAL,
                                location,
                                blockId,
                                "Executes command: " + describeExpr(block.getValueExpr())
                        ));
                    } else {
                        findings.add(new SecurityFinding(
                                SecurityFinding.FindingKind.SEND_CHAT,
                                SecurityFinding.Severity.HIGH,
                                location,
                                blockId,
                                "Sends chat message: " + describeExpr(block.getValueExpr())
                        ));
                    }
                    break;
                case SESSION_ACTION:
                    if ("DISCONNECT".equals(block.getActionMode()) || block.getActionMode() == null) {
                        findings.add(new SecurityFinding(
                                SecurityFinding.FindingKind.SESSION_DISCONNECT,
                                SecurityFinding.Severity.HIGH,
                                location,
                                blockId,
                                "Disconnects from current server"
                        ));
                    }
                    break;
                default:
                    break;
            }
            scanBlocks(block.getDoBlocks(), location, findings);
            scanBlocks(block.getElseBlocks(), location, findings);
        }
    }

    private static String describeExpr(ExprNode expr) {
        if (expr == null) {
            return "<active slot>";
        }
        if (expr.getOp() == ExprOp.CONST_STRING) {
            return "\"" + expr.getStringValue() + "\"";
        }
        return "<" + expr.getOp().name() + ">";
    }
}
