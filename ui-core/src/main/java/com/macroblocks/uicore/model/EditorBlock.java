package com.macroblocks.uicore.model;

import com.macroblocks.core.bridge.LogLevel;
import com.macroblocks.core.bridge.LogicalKey;
import com.macroblocks.core.ir.BlockNode;
import com.macroblocks.core.ir.BlockOp;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Mutable statement or C-block node manipulated by the visual editor.
 */
public final class EditorBlock {
    private static final AtomicInteger ID_SEQ = new AtomicInteger(100);

    private String id;
    private BlockOp op;
    private boolean autoYield = true;
    private EditorExpr condition;
    private EditorExpr countExpr;
    private EditorExpr fromExpr;
    private EditorExpr toExpr;
    private EditorExpr stepExpr;
    private EditorExpr ticksExpr;
    private final List<EditorBlock> doBlocks = new ArrayList<EditorBlock>();
    private final List<EditorBlock> elseBlocks = new ArrayList<EditorBlock>();
    private String varName;
    private EditorExpr valueExpr;
    private EditorExpr indexExpr;
    private String customBlockName;
    private final List<EditorExpr> args = new ArrayList<EditorExpr>();
    private String message;
    private LogicalKey logicalKey;
    private EditorExpr itemIdExpr;
    private EditorExpr slotExpr;
    private EditorExpr yawExpr;
    private EditorExpr pitchExpr;
    private EditorExpr durationTicksExpr;
    private LogLevel logLevel = LogLevel.INFO;
    private String actionMode;
    private String actionTarget;
    private String secondaryTarget;
    private String keyCombo;
    private EditorExpr targetPosExpr;
    private EditorExpr toSlotExpr;
    private EditorExpr rangeExpr;
    private EditorExpr volumeExpr;

    public EditorBlock(String id, BlockOp op) {
        this.id = (id == null || id.trim().isEmpty()) ? nextId() : id;
        this.op = op;
    }

    public static String nextId() {
        return "blk_" + ID_SEQ.incrementAndGet();
    }

    public static List<EditorBlock> fromBlockNodeList(List<BlockNode> nodes) {
        List<EditorBlock> out = new ArrayList<EditorBlock>();
        if (nodes == null) {
            return out;
        }
        for (BlockNode node : nodes) {
            EditorBlock eb = fromBlockNode(node);
            if (node.getOp() == BlockOp.IF && !node.getElseBlocks().isEmpty()) {
                eb.elseBlocks.clear();
                out.add(eb);
                EditorBlock elseBlk = new EditorBlock(null, BlockOp.ELSE);
                elseBlk.doBlocks.addAll(fromBlockNodeList(node.getElseBlocks()));
                out.add(elseBlk);
            } else {
                out.add(eb);
            }
        }
        return out;
    }

    public static EditorBlock fromBlockNode(BlockNode node) {
        EditorBlock b = new EditorBlock(node.getId(), node.getOp());
        b.autoYield = node.isAutoYield();
        b.condition = node.getCondition() != null ? EditorExpr.fromExprNode(node.getCondition()) : null;
        b.countExpr = node.getCountExpr() != null ? EditorExpr.fromExprNode(node.getCountExpr()) : null;
        b.fromExpr = node.getFromExpr() != null ? EditorExpr.fromExprNode(node.getFromExpr()) : null;
        b.toExpr = node.getToExpr() != null ? EditorExpr.fromExprNode(node.getToExpr()) : null;
        b.stepExpr = node.getStepExpr() != null ? EditorExpr.fromExprNode(node.getStepExpr()) : null;
        b.ticksExpr = node.getTicksExpr() != null ? EditorExpr.fromExprNode(node.getTicksExpr()) : null;
        b.doBlocks.addAll(fromBlockNodeList(node.getDoBlocks()));
        for (BlockNode child : node.getElseBlocks()) {
            b.elseBlocks.add(fromBlockNode(child));
        }
        b.varName = node.getVarName();
        b.valueExpr = node.getValueExpr() != null ? EditorExpr.fromExprNode(node.getValueExpr()) : null;
        b.indexExpr = node.getIndexExpr() != null ? EditorExpr.fromExprNode(node.getIndexExpr()) : null;
        b.customBlockName = node.getCustomBlockName();
        for (int i = 0; i < node.getArgs().size(); i++) {
            b.args.add(EditorExpr.fromExprNode(node.getArgs().get(i)));
        }
        b.message = node.getMessage();
        b.logicalKey = node.getLogicalKey();
        b.itemIdExpr = node.getItemIdExpr() != null ? EditorExpr.fromExprNode(node.getItemIdExpr()) : null;
        b.slotExpr = node.getSlotExpr() != null ? EditorExpr.fromExprNode(node.getSlotExpr()) : null;
        b.yawExpr = node.getYawExpr() != null ? EditorExpr.fromExprNode(node.getYawExpr()) : null;
        b.pitchExpr = node.getPitchExpr() != null ? EditorExpr.fromExprNode(node.getPitchExpr()) : null;
        b.durationTicksExpr = node.getDurationTicksExpr() != null
                ? EditorExpr.fromExprNode(node.getDurationTicksExpr())
                : null;
        b.logLevel = node.getLogLevel();
        b.actionMode = node.getActionMode();
        b.actionTarget = node.getActionTarget();
        b.secondaryTarget = node.getSecondaryTarget();
        b.keyCombo = node.getKeyCombo();
        b.targetPosExpr = node.getTargetPosExpr() != null ? EditorExpr.fromExprNode(node.getTargetPosExpr()) : null;
        b.toSlotExpr = node.getToSlotExpr() != null ? EditorExpr.fromExprNode(node.getToSlotExpr()) : null;
        b.rangeExpr = node.getRangeExpr() != null ? EditorExpr.fromExprNode(node.getRangeExpr()) : null;
        b.volumeExpr = node.getVolumeExpr() != null ? EditorExpr.fromExprNode(node.getVolumeExpr()) : null;
        if (b.op == BlockOp.BARITONE_MINE && b.args.isEmpty()) {
            b.args.add(b.itemIdExpr != null ? b.itemIdExpr.deepCopy() : EditorExpr.string("minecraft:diamond_ore"));
            b.itemIdExpr = b.args.get(0);
        }
        return b;
    }

    public BlockNode toBlockNode() {
        BlockNode.Builder b = BlockNode.builder(id, op)
                .autoYield(autoYield)
                .varName(varName)
                .customBlockName(customBlockName)
                .message(message)
                .logicalKey(logicalKey)
                .logLevel(logLevel)
                .actionMode(actionMode)
                .actionTarget(actionTarget)
                .secondaryTarget(secondaryTarget)
                .keyCombo(keyCombo);
        if (condition != null) b.condition(condition.toExprNode());
        if (countExpr != null) b.countExpr(countExpr.toExprNode());
        if (fromExpr != null) b.fromExpr(fromExpr.toExprNode());
        if (toExpr != null) b.toExpr(toExpr.toExprNode());
        if (stepExpr != null) b.stepExpr(stepExpr.toExprNode());
        if (ticksExpr != null) b.ticksExpr(ticksExpr.toExprNode());
        if (valueExpr != null) b.valueExpr(valueExpr.toExprNode());
        if (indexExpr != null) b.indexExpr(indexExpr.toExprNode());
        if (op == BlockOp.BARITONE_MINE && !args.isEmpty()) {
            EditorExpr first = args.get(0);
            b.itemIdExpr(first != null
                    ? first.toExprNode()
                    : com.macroblocks.core.ir.ExprNode.builder(com.macroblocks.core.ir.ExprOp.CONST_STRING)
                            .stringValue("").build());
        } else if (itemIdExpr != null) {
            b.itemIdExpr(itemIdExpr.toExprNode());
        }
        if (slotExpr != null) b.slotExpr(slotExpr.toExprNode());
        if (yawExpr != null) b.yawExpr(yawExpr.toExprNode());
        if (pitchExpr != null) b.pitchExpr(pitchExpr.toExprNode());
        if (durationTicksExpr != null) b.durationTicksExpr(durationTicksExpr.toExprNode());
        if (targetPosExpr != null) b.targetPosExpr(targetPosExpr.toExprNode());
        if (toSlotExpr != null) b.toSlotExpr(toSlotExpr.toExprNode());
        if (rangeExpr != null) b.rangeExpr(rangeExpr.toExprNode());
        if (volumeExpr != null) b.volumeExpr(volumeExpr.toExprNode());

        List<BlockNode> doList = new ArrayList<BlockNode>(doBlocks.size());
        for (EditorBlock child : doBlocks) {
            doList.add(child.toBlockNode());
        }
        b.doBlocks(doList);

        List<BlockNode> elseList = new ArrayList<BlockNode>(elseBlocks.size());
        for (EditorBlock child : elseBlocks) {
            elseList.add(child.toBlockNode());
        }
        b.elseBlocks(elseList);

        List<com.macroblocks.core.ir.ExprNode> argNodes = new ArrayList<com.macroblocks.core.ir.ExprNode>(args.size());
        for (EditorExpr arg : args) {
            if (arg != null) {
                argNodes.add(arg.toExprNode());
            } else if (op == BlockOp.BARITONE_MINE) {
                argNodes.add(com.macroblocks.core.ir.ExprNode.builder(com.macroblocks.core.ir.ExprOp.CONST_STRING)
                        .stringValue("").build());
            } else {
                argNodes.add(com.macroblocks.core.ir.ExprNode.builder(com.macroblocks.core.ir.ExprOp.CONST_NUMBER)
                        .numberValue(0.0).build());
            }
        }
        b.args(argNodes);
        return b.build();
    }

    public EditorBlock deepCopy(boolean regenerateIds) {
        EditorBlock copy = new EditorBlock(regenerateIds ? nextId() : id, op);
        copy.autoYield = autoYield;
        copy.condition = condition != null ? condition.deepCopy() : null;
        copy.countExpr = countExpr != null ? countExpr.deepCopy() : null;
        copy.fromExpr = fromExpr != null ? fromExpr.deepCopy() : null;
        copy.toExpr = toExpr != null ? toExpr.deepCopy() : null;
        copy.stepExpr = stepExpr != null ? stepExpr.deepCopy() : null;
        copy.ticksExpr = ticksExpr != null ? ticksExpr.deepCopy() : null;
        for (EditorBlock child : doBlocks) {
            copy.doBlocks.add(child.deepCopy(regenerateIds));
        }
        for (EditorBlock child : elseBlocks) {
            copy.elseBlocks.add(child.deepCopy(regenerateIds));
        }
        copy.varName = varName;
        copy.valueExpr = valueExpr != null ? valueExpr.deepCopy() : null;
        copy.indexExpr = indexExpr != null ? indexExpr.deepCopy() : null;
        copy.customBlockName = customBlockName;
        for (EditorExpr arg : args) {
            copy.args.add(arg != null ? arg.deepCopy() : null);
        }
        copy.message = message;
        copy.logicalKey = logicalKey;
        copy.itemIdExpr = itemIdExpr != null ? itemIdExpr.deepCopy() : null;
        copy.slotExpr = slotExpr != null ? slotExpr.deepCopy() : null;
        copy.yawExpr = yawExpr != null ? yawExpr.deepCopy() : null;
        copy.pitchExpr = pitchExpr != null ? pitchExpr.deepCopy() : null;
        copy.durationTicksExpr = durationTicksExpr != null ? durationTicksExpr.deepCopy() : null;
        copy.logLevel = logLevel;
        copy.actionMode = actionMode;
        copy.actionTarget = actionTarget;
        copy.secondaryTarget = secondaryTarget;
        copy.keyCombo = keyCombo;
        copy.targetPosExpr = targetPosExpr != null ? targetPosExpr.deepCopy() : null;
        copy.toSlotExpr = toSlotExpr != null ? toSlotExpr.deepCopy() : null;
        copy.rangeExpr = rangeExpr != null ? rangeExpr.deepCopy() : null;
        copy.volumeExpr = volumeExpr != null ? volumeExpr.deepCopy() : null;
        return copy;
    }

    public boolean isCBlock() {
        return op == BlockOp.IF
                || op == BlockOp.ELSE_IF
                || op == BlockOp.ELSE
                || op == BlockOp.WHILE
                || op == BlockOp.REPEAT
                || op == BlockOp.FOR;
    }

    public boolean isTerminator() {
        return op == BlockOp.BREAK
                || op == BlockOp.CONTINUE
                || op == BlockOp.STOP_THREAD
                || op == BlockOp.RETURN;
    }

    public boolean containsSubtreeBlock(EditorBlock target) {
        if (this == target) {
            return true;
        }
        for (EditorBlock child : doBlocks) {
            if (child.containsSubtreeBlock(target)) {
                return true;
            }
        }
        for (EditorBlock child : elseBlocks) {
            if (child.containsSubtreeBlock(target)) {
                return true;
            }
        }
        return false;
    }

    public int getCategoryColor() {
        switch (op) {
            case IF:
            case ELSE_IF:
            case ELSE:
            case WHILE:
            case REPEAT:
            case FOR:
            case WAIT_TICKS:
            case WAIT_UNTIL:
            case YIELD:
            case LOG:
            case DISPLAY:
            case BROADCAST:
                return 0xFF2D6CC0; // Flow: Lapis Blue
            case BREAK:
            case CONTINUE:
            case STOP_THREAD:
                return 0xFFD97706; // Terminators: Copper/Amber
            case SET_VAR:
            case CHANGE_VAR:
                return 0xFFC86A28; // Variables: Warm Copper/Honey
            case LIST_APPEND:
            case LIST_SET:
            case LIST_REMOVE:
            case LIST_CLEAR:
                return 0xFF6B5B95; // Lists: Amethyst Purple
            case CALL_CUSTOM:
            case RETURN:
                return 0xFF7E3AF2; // Custom: Ender Violet
            case SEND_CHAT:
            case RUN_COMMAND:
            case DROP_ITEM:
            case CHAT_ACTION:
            case SESSION_ACTION:
                return 0xFFB91C3C; // Sensitive Actions: Redstone Crimson
            case BARITONE_GOTO:
            case BARITONE_MINE:
            case BARITONE_TASK:
            case BARITONE_FOLLOW:
                return 0xFF256D7B; // Optional Baritone pathing: Deep Prismarine Teal
            default:
                return 0xFF2E8B57; // Actions: Emerald Green
        }
    }

    public String getId() {
        return id;
    }

    public void setId(String id) {
        this.id = id;
    }

    public BlockOp getOp() {
        return op;
    }

    public void setOp(BlockOp op) {
        this.op = op;
    }

    public boolean isAutoYield() {
        return autoYield;
    }

    public void setAutoYield(boolean autoYield) {
        this.autoYield = autoYield;
    }

    public EditorExpr getCondition() {
        return condition;
    }

    public void setCondition(EditorExpr condition) {
        this.condition = condition;
    }

    public EditorExpr getCountExpr() {
        return countExpr;
    }

    public void setCountExpr(EditorExpr countExpr) {
        this.countExpr = countExpr;
    }

    public EditorExpr getFromExpr() {
        return fromExpr;
    }

    public void setFromExpr(EditorExpr fromExpr) {
        this.fromExpr = fromExpr;
    }

    public EditorExpr getToExpr() {
        return toExpr;
    }

    public void setToExpr(EditorExpr toExpr) {
        this.toExpr = toExpr;
    }

    public EditorExpr getStepExpr() {
        return stepExpr;
    }

    public void setStepExpr(EditorExpr stepExpr) {
        this.stepExpr = stepExpr;
    }

    public EditorExpr getTicksExpr() {
        return ticksExpr;
    }

    public void setTicksExpr(EditorExpr ticksExpr) {
        this.ticksExpr = ticksExpr;
    }

    public List<EditorBlock> getDoBlocks() {
        return doBlocks;
    }

    public List<EditorBlock> getElseBlocks() {
        return elseBlocks;
    }

    public String getVarName() {
        return varName;
    }

    public void setVarName(String varName) {
        this.varName = varName;
    }

    public EditorExpr getValueExpr() {
        return valueExpr;
    }

    public void setValueExpr(EditorExpr valueExpr) {
        this.valueExpr = valueExpr;
    }

    public EditorExpr getIndexExpr() {
        return indexExpr;
    }

    public void setIndexExpr(EditorExpr indexExpr) {
        this.indexExpr = indexExpr;
    }

    public String getCustomBlockName() {
        return customBlockName;
    }

    public void setCustomBlockName(String customBlockName) {
        this.customBlockName = customBlockName;
    }

    public List<EditorExpr> getArgs() {
        return args;
    }

    public String getMessage() {
        return message;
    }

    public void setMessage(String message) {
        this.message = message;
    }

    public LogicalKey getLogicalKey() {
        return logicalKey;
    }

    public void setLogicalKey(LogicalKey logicalKey) {
        this.logicalKey = logicalKey;
    }

    public EditorExpr getItemIdExpr() {
        return itemIdExpr;
    }

    public void setItemIdExpr(EditorExpr itemIdExpr) {
        this.itemIdExpr = itemIdExpr;
    }

    public EditorExpr getSlotExpr() {
        return slotExpr;
    }

    public void setSlotExpr(EditorExpr slotExpr) {
        this.slotExpr = slotExpr;
    }

    public EditorExpr getYawExpr() {
        return yawExpr;
    }

    public void setYawExpr(EditorExpr yawExpr) {
        this.yawExpr = yawExpr;
    }

    public EditorExpr getPitchExpr() {
        return pitchExpr;
    }

    public void setPitchExpr(EditorExpr pitchExpr) {
        this.pitchExpr = pitchExpr;
    }

    public EditorExpr getDurationTicksExpr() {
        return durationTicksExpr;
    }

    public void setDurationTicksExpr(EditorExpr durationTicksExpr) {
        this.durationTicksExpr = durationTicksExpr;
    }

    public LogLevel getLogLevel() {
        return logLevel;
    }

    public void setLogLevel(LogLevel logLevel) {
        this.logLevel = logLevel;
    }

    public String getActionMode() {
        return actionMode;
    }

    public void setActionMode(String actionMode) {
        this.actionMode = actionMode;
    }

    public String getActionTarget() {
        return actionTarget;
    }

    public void setActionTarget(String actionTarget) {
        this.actionTarget = actionTarget;
    }

    public String getSecondaryTarget() {
        return secondaryTarget;
    }

    public void setSecondaryTarget(String secondaryTarget) {
        this.secondaryTarget = secondaryTarget;
    }

    public String getKeyCombo() {
        return keyCombo;
    }

    public void setKeyCombo(String keyCombo) {
        this.keyCombo = keyCombo;
    }

    public EditorExpr getTargetPosExpr() {
        return targetPosExpr;
    }

    public void setTargetPosExpr(EditorExpr targetPosExpr) {
        this.targetPosExpr = targetPosExpr;
    }

    public EditorExpr getToSlotExpr() {
        return toSlotExpr;
    }

    public void setToSlotExpr(EditorExpr toSlotExpr) {
        this.toSlotExpr = toSlotExpr;
    }

    public EditorExpr getRangeExpr() {
        return rangeExpr;
    }

    public void setRangeExpr(EditorExpr rangeExpr) {
        this.rangeExpr = rangeExpr;
    }

    public EditorExpr getVolumeExpr() {
        return volumeExpr;
    }

    public void setVolumeExpr(EditorExpr volumeExpr) {
        this.volumeExpr = volumeExpr;
    }
}
