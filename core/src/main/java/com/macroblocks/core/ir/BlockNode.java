package com.macroblocks.core.ir;

import com.macroblocks.core.bridge.LogLevel;
import com.macroblocks.core.bridge.LogicalKey;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Immutable statement block node in a thread or custom block body.
 */
public final class BlockNode {
    private final String id;
    private final BlockOp op;
    private final boolean autoYield;
    private final ExprNode condition;
    private final ExprNode countExpr;
    private final ExprNode fromExpr;
    private final ExprNode toExpr;
    private final ExprNode stepExpr;
    private final ExprNode ticksExpr;
    private final List<BlockNode> doBlocks;
    private final List<BlockNode> elseBlocks;
    private final String varName;
    private final ExprNode valueExpr;
    private final ExprNode indexExpr;
    private final String customBlockName;
    private final List<ExprNode> args;
    private final String message;
    private final LogicalKey logicalKey;
    private final ExprNode itemIdExpr;
    private final ExprNode slotExpr;
    private final ExprNode yawExpr;
    private final ExprNode pitchExpr;
    private final ExprNode durationTicksExpr;
    private final LogLevel logLevel;
    private final String actionMode;
    private final String actionTarget;
    private final String secondaryTarget;
    private final String keyCombo;
    private final ExprNode targetPosExpr;
    private final ExprNode toSlotExpr;
    private final ExprNode rangeExpr;
    private final ExprNode volumeExpr;

    private BlockNode(Builder builder) {
        this.id = builder.id;
        this.op = builder.op;
        this.autoYield = builder.autoYield;
        this.condition = builder.condition;
        this.countExpr = builder.countExpr;
        this.fromExpr = builder.fromExpr;
        this.toExpr = builder.toExpr;
        this.stepExpr = builder.stepExpr;
        this.ticksExpr = builder.ticksExpr;
        this.doBlocks = Collections.unmodifiableList(new ArrayList<BlockNode>(builder.doBlocks));
        this.elseBlocks = Collections.unmodifiableList(new ArrayList<BlockNode>(builder.elseBlocks));
        this.varName = builder.varName;
        this.valueExpr = builder.valueExpr;
        this.indexExpr = builder.indexExpr;
        this.customBlockName = builder.customBlockName;
        this.args = Collections.unmodifiableList(new ArrayList<ExprNode>(builder.args));
        this.message = builder.message;
        this.logicalKey = builder.logicalKey;
        this.itemIdExpr = builder.itemIdExpr;
        this.slotExpr = builder.slotExpr;
        this.yawExpr = builder.yawExpr;
        this.pitchExpr = builder.pitchExpr;
        this.durationTicksExpr = builder.durationTicksExpr;
        this.logLevel = builder.logLevel == null ? LogLevel.INFO : builder.logLevel;
        this.actionMode = builder.actionMode;
        this.actionTarget = builder.actionTarget;
        this.secondaryTarget = builder.secondaryTarget;
        this.keyCombo = builder.keyCombo;
        this.targetPosExpr = builder.targetPosExpr;
        this.toSlotExpr = builder.toSlotExpr;
        this.rangeExpr = builder.rangeExpr;
        this.volumeExpr = builder.volumeExpr;
    }

    public String getId() {
        return id;
    }

    public BlockOp getOp() {
        return op;
    }

    public boolean isAutoYield() {
        return autoYield;
    }

    public ExprNode getCondition() {
        return condition;
    }

    public ExprNode getCountExpr() {
        return countExpr;
    }

    public ExprNode getFromExpr() {
        return fromExpr;
    }

    public ExprNode getToExpr() {
        return toExpr;
    }

    public ExprNode getStepExpr() {
        return stepExpr;
    }

    public ExprNode getTicksExpr() {
        return ticksExpr;
    }

    public List<BlockNode> getDoBlocks() {
        return doBlocks;
    }

    public List<BlockNode> getElseBlocks() {
        return elseBlocks;
    }

    public String getVarName() {
        return varName;
    }

    public ExprNode getValueExpr() {
        return valueExpr;
    }

    public ExprNode getIndexExpr() {
        return indexExpr;
    }

    public String getCustomBlockName() {
        return customBlockName;
    }

    public List<ExprNode> getArgs() {
        return args;
    }

    public String getMessage() {
        return message;
    }

    public LogicalKey getLogicalKey() {
        return logicalKey;
    }

    public ExprNode getItemIdExpr() {
        return itemIdExpr;
    }

    public ExprNode getSlotExpr() {
        return slotExpr;
    }

    public ExprNode getYawExpr() {
        return yawExpr;
    }

    public ExprNode getPitchExpr() {
        return pitchExpr;
    }

    public ExprNode getDurationTicksExpr() {
        return durationTicksExpr;
    }

    public LogLevel getLogLevel() {
        return logLevel;
    }

    public String getActionMode() {
        return actionMode;
    }

    public String getActionTarget() {
        return actionTarget;
    }

    public String getSecondaryTarget() {
        return secondaryTarget;
    }

    public String getKeyCombo() {
        return keyCombo;
    }

    public ExprNode getTargetPosExpr() {
        return targetPosExpr;
    }

    public ExprNode getToSlotExpr() {
        return toSlotExpr;
    }

    public ExprNode getRangeExpr() {
        return rangeExpr;
    }

    public ExprNode getVolumeExpr() {
        return volumeExpr;
    }

    public static Builder builder(String id, BlockOp op) {
        return new Builder(id, op);
    }

    public static final class Builder {
        private final String id;
        private final BlockOp op;
        private boolean autoYield = true;
        private ExprNode condition;
        private ExprNode countExpr;
        private ExprNode fromExpr;
        private ExprNode toExpr;
        private ExprNode stepExpr;
        private ExprNode ticksExpr;
        private List<BlockNode> doBlocks = Collections.emptyList();
        private List<BlockNode> elseBlocks = Collections.emptyList();
        private String varName;
        private ExprNode valueExpr;
        private ExprNode indexExpr;
        private String customBlockName;
        private List<ExprNode> args = Collections.emptyList();
        private String message;
        private LogicalKey logicalKey;
        private ExprNode itemIdExpr;
        private ExprNode slotExpr;
        private ExprNode yawExpr;
        private ExprNode pitchExpr;
        private ExprNode durationTicksExpr;
        private LogLevel logLevel = LogLevel.INFO;
        private String actionMode;
        private String actionTarget;
        private String secondaryTarget;
        private String keyCombo;
        private ExprNode targetPosExpr;
        private ExprNode toSlotExpr;
        private ExprNode rangeExpr;
        private ExprNode volumeExpr;

        private Builder(String id, BlockOp op) {
            this.id = id;
            this.op = op;
        }

        public Builder autoYield(boolean autoYield) {
            this.autoYield = autoYield;
            return this;
        }

        public Builder condition(ExprNode condition) {
            this.condition = condition;
            return this;
        }

        public Builder countExpr(ExprNode countExpr) {
            this.countExpr = countExpr;
            return this;
        }

        public Builder fromExpr(ExprNode fromExpr) {
            this.fromExpr = fromExpr;
            return this;
        }

        public Builder toExpr(ExprNode toExpr) {
            this.toExpr = toExpr;
            return this;
        }

        public Builder stepExpr(ExprNode stepExpr) {
            this.stepExpr = stepExpr;
            return this;
        }

        public Builder ticksExpr(ExprNode ticksExpr) {
            this.ticksExpr = ticksExpr;
            return this;
        }

        public Builder doBlocks(List<BlockNode> doBlocks) {
            this.doBlocks = doBlocks == null ? Collections.<BlockNode>emptyList() : doBlocks;
            return this;
        }

        public Builder elseBlocks(List<BlockNode> elseBlocks) {
            this.elseBlocks = elseBlocks == null ? Collections.<BlockNode>emptyList() : elseBlocks;
            return this;
        }

        public Builder varName(String varName) {
            this.varName = varName;
            return this;
        }

        public Builder valueExpr(ExprNode valueExpr) {
            this.valueExpr = valueExpr;
            return this;
        }

        public Builder indexExpr(ExprNode indexExpr) {
            this.indexExpr = indexExpr;
            return this;
        }

        public Builder customBlockName(String customBlockName) {
            this.customBlockName = customBlockName;
            return this;
        }

        public Builder args(List<ExprNode> args) {
            this.args = args == null ? Collections.<ExprNode>emptyList() : args;
            return this;
        }

        public Builder message(String message) {
            this.message = message;
            return this;
        }

        public Builder logicalKey(LogicalKey logicalKey) {
            this.logicalKey = logicalKey;
            return this;
        }

        public Builder itemIdExpr(ExprNode itemIdExpr) {
            this.itemIdExpr = itemIdExpr;
            return this;
        }

        public Builder slotExpr(ExprNode slotExpr) {
            this.slotExpr = slotExpr;
            return this;
        }

        public Builder yawExpr(ExprNode yawExpr) {
            this.yawExpr = yawExpr;
            return this;
        }

        public Builder pitchExpr(ExprNode pitchExpr) {
            this.pitchExpr = pitchExpr;
            return this;
        }

        public Builder durationTicksExpr(ExprNode durationTicksExpr) {
            this.durationTicksExpr = durationTicksExpr;
            return this;
        }

        public Builder logLevel(LogLevel logLevel) {
            this.logLevel = logLevel;
            return this;
        }

        public Builder actionMode(String actionMode) {
            this.actionMode = actionMode;
            return this;
        }

        public Builder actionTarget(String actionTarget) {
            this.actionTarget = actionTarget;
            return this;
        }

        public Builder secondaryTarget(String secondaryTarget) {
            this.secondaryTarget = secondaryTarget;
            return this;
        }

        public Builder keyCombo(String keyCombo) {
            this.keyCombo = keyCombo;
            return this;
        }

        public Builder targetPosExpr(ExprNode targetPosExpr) {
            this.targetPosExpr = targetPosExpr;
            return this;
        }

        public Builder toSlotExpr(ExprNode toSlotExpr) {
            this.toSlotExpr = toSlotExpr;
            return this;
        }

        public Builder rangeExpr(ExprNode rangeExpr) {
            this.rangeExpr = rangeExpr;
            return this;
        }

        public Builder volumeExpr(ExprNode volumeExpr) {
            this.volumeExpr = volumeExpr;
            return this;
        }

        public BlockNode build() {
            return new BlockNode(this);
        }
    }
}
