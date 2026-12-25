package com.macroblocks.core.validation;

import com.macroblocks.core.bridge.IMcBridge;
import com.macroblocks.core.ir.BlockNode;
import com.macroblocks.core.ir.BlockOp;
import com.macroblocks.core.ir.CustomBlockDef;
import com.macroblocks.core.ir.ExprNode;
import com.macroblocks.core.ir.ExprOp;
import com.macroblocks.core.ir.ScriptIr;
import com.macroblocks.core.ir.ThreadDef;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;

/**
 * Validates item IDs, block IDs, and custom block references against IMcBridge before script execution.
 */
public final class PreflightValidator {
    private static final int DEFAULT_SUGGESTION_LIMIT = 5;

    private PreflightValidator() {
    }

    public static PreflightReport validate(ScriptIr script, IMcBridge bridge) {
        return validate(script, bridge, null);
    }

    public static PreflightReport validate(
            ScriptIr script,
            IMcBridge bridge,
            Function<String, CustomBlockDef> externalCustomBlockLookup
    ) {
        if (script == null || bridge == null) {
            return PreflightReport.empty();
        }
        List<ValidationIssue> issues = new ArrayList<ValidationIssue>();
        for (ThreadDef thread : script.getThreads()) {
            String loc = "thread:" + thread.getId();
            if (thread.getOnStart().getCondition() != null) {
                validateExpr(thread.getOnStart().getCondition(), loc, "", bridge, issues);
            }
            validateBlocks(thread.getBody(), loc, script, bridge, externalCustomBlockLookup, issues);
        }
        for (CustomBlockDef custom : script.getCustomBlocks()) {
            String loc = "customBlock:" + custom.getName();
            validateBlocks(custom.getBody(), loc, script, bridge, externalCustomBlockLookup, issues);
        }
        return new PreflightReport(issues);
    }

    private static void validateBlocks(
            List<BlockNode> blocks,
            String location,
            ScriptIr script,
            IMcBridge bridge,
            Function<String, CustomBlockDef> externalCustomBlockLookup,
            List<ValidationIssue> issues
    ) {
        if (blocks == null) {
            return;
        }
        for (BlockNode block : blocks) {
            String blockId = block.getId() == null ? "" : block.getId();
            if (block.getOp() == BlockOp.SELECT_ITEM) {
                checkConstItemId(block.getItemIdExpr(), location, blockId, bridge, issues);
            } else if (block.getOp() == BlockOp.DROP_ITEM && block.getItemIdExpr() != null) {
                if (block.getItemIdExpr().getOp() == ExprOp.CONST_STRING
                        && block.getItemIdExpr().getStringValue() != null
                        && !block.getItemIdExpr().getStringValue().trim().isEmpty()) {
                    checkConstItemId(block.getItemIdExpr(), location, blockId, bridge, issues);
                }
            } else if (block.getOp() == BlockOp.BARITONE_MINE) {
                List<ExprNode> targets = !block.getArgs().isEmpty()
                        ? block.getArgs()
                        : (block.getItemIdExpr() != null
                            ? java.util.Collections.singletonList(block.getItemIdExpr())
                            : java.util.Collections.<ExprNode>emptyList());
                for (ExprNode targetExpr : targets) {
                    if (targetExpr != null && targetExpr.getOp() == ExprOp.CONST_STRING && targetExpr.getStringValue() != null) {
                        for (String token : targetExpr.getStringValue().trim().split("\\s+")) {
                            if (!token.isEmpty()) {
                                checkConstBlockId(token, location, blockId, bridge, issues);
                            }
                        }
                    }
                }
            } else if (block.getOp() == BlockOp.CALL_CUSTOM) {
                String name = block.getCustomBlockName();
                boolean found = script.findCustomBlock(name) != null
                        || (externalCustomBlockLookup != null && externalCustomBlockLookup.apply(name) != null);
                if (!found) {
                    issues.add(new ValidationIssue(
                            ValidationIssue.IssueKind.UNKNOWN_CUSTOM_BLOCK,
                            location,
                            blockId,
                            name,
                            "Unknown custom block: " + name,
                            null
                    ));
                }
            }

            validateExpr(block.getCondition(), location, blockId, bridge, issues);
            validateExpr(block.getCountExpr(), location, blockId, bridge, issues);
            validateExpr(block.getFromExpr(), location, blockId, bridge, issues);
            validateExpr(block.getToExpr(), location, blockId, bridge, issues);
            validateExpr(block.getStepExpr(), location, blockId, bridge, issues);
            validateExpr(block.getTicksExpr(), location, blockId, bridge, issues);
            validateExpr(block.getValueExpr(), location, blockId, bridge, issues);
            validateExpr(block.getIndexExpr(), location, blockId, bridge, issues);
            validateExpr(block.getItemIdExpr(), location, blockId, bridge, issues);
            validateExpr(block.getSlotExpr(), location, blockId, bridge, issues);
            validateExpr(block.getYawExpr(), location, blockId, bridge, issues);
            validateExpr(block.getPitchExpr(), location, blockId, bridge, issues);
            validateExpr(block.getDurationTicksExpr(), location, blockId, bridge, issues);
            for (ExprNode arg : block.getArgs()) {
                validateExpr(arg, location, blockId, bridge, issues);
            }

            validateBlocks(block.getDoBlocks(), location, script, bridge, externalCustomBlockLookup, issues);
            validateBlocks(block.getElseBlocks(), location, script, bridge, externalCustomBlockLookup, issues);
        }
    }

    private static void validateExpr(
            ExprNode expr,
            String location,
            String blockId,
            IMcBridge bridge,
            List<ValidationIssue> issues
    ) {
        if (expr == null) {
            return;
        }
        ExprOp op = expr.getOp();
        if (op == ExprOp.FIND_HOTBAR_SLOT || op == ExprOp.FIND_INVENTORY_SLOT || op == ExprOp.INFO_ITEM) {
            checkConstItemId(expr.getItemIdExpr(), location, blockId, bridge, issues);
        } else if (op == ExprOp.INFO_FIND_BLOCK) {
            if (expr.getItemIdExpr() != null && expr.getItemIdExpr().getOp() == ExprOp.CONST_STRING) {
                checkConstBlockId(expr.getItemIdExpr().getStringValue(), location, blockId, bridge, issues);
            }
        } else if (op == ExprOp.EQ || op == ExprOp.NEQ) {
            ExprNode left = expr.getLeft();
            ExprNode right = expr.getRight();
            if (left != null && right != null) {
                if (left.getOp() == ExprOp.GET_TARGETED_BLOCK && right.getOp() == ExprOp.CONST_STRING) {
                    checkConstBlockId(right.getStringValue(), location, blockId, bridge, issues);
                } else if (right.getOp() == ExprOp.GET_TARGETED_BLOCK && left.getOp() == ExprOp.CONST_STRING) {
                    checkConstBlockId(left.getStringValue(), location, blockId, bridge, issues);
                }
            }
        }
        validateExpr(expr.getLeft(), location, blockId, bridge, issues);
        validateExpr(expr.getRight(), location, blockId, bridge, issues);
        validateExpr(expr.getXExpr(), location, blockId, bridge, issues);
        validateExpr(expr.getYExpr(), location, blockId, bridge, issues);
        validateExpr(expr.getZExpr(), location, blockId, bridge, issues);
        validateExpr(expr.getIndexExpr(), location, blockId, bridge, issues);
        validateExpr(expr.getItemIdExpr(), location, blockId, bridge, issues);
        validateExpr(expr.getMaxDistanceExpr(), location, blockId, bridge, issues);
        for (ExprNode part : expr.getParts()) {
            validateExpr(part, location, blockId, bridge, issues);
        }
    }

    private static void checkConstItemId(
            ExprNode itemIdExpr,
            String location,
            String blockId,
            IMcBridge bridge,
            List<ValidationIssue> issues
    ) {
        if (itemIdExpr == null || itemIdExpr.getOp() != ExprOp.CONST_STRING) {
            return;
        }
        String itemId = itemIdExpr.getStringValue();
        if (itemId == null || itemId.trim().isEmpty() || !bridge.isValidItemId(itemId)) {
            List<String> suggestions = bridge.suggestItemIds(itemId, DEFAULT_SUGGESTION_LIMIT);
            issues.add(new ValidationIssue(
                    ValidationIssue.IssueKind.UNKNOWN_ITEM_ID,
                    location,
                    blockId,
                    itemId,
                    "Unknown item ID: " + itemId,
                    suggestions
            ));
        }
    }

    private static void checkConstBlockId(
            String blockTypeId,
            String location,
            String blockId,
            IMcBridge bridge,
            List<ValidationIssue> issues
    ) {
        if (blockTypeId == null || blockTypeId.trim().isEmpty() || !bridge.isValidBlockId(blockTypeId)) {
            List<String> suggestions = bridge.suggestBlockIds(blockTypeId, DEFAULT_SUGGESTION_LIMIT);
            issues.add(new ValidationIssue(
                    ValidationIssue.IssueKind.UNKNOWN_BLOCK_ID,
                    location,
                    blockId,
                    blockTypeId,
                    "Unknown block ID: " + blockTypeId,
                    suggestions
            ));
        }
    }
}
