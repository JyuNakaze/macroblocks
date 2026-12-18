package com.macroblocks.core.ir;

import com.macroblocks.core.bridge.LogicalKey;

/**
 * Immutable expression AST node.
 */
public final class ExprNode {
    private final ExprOp op;
    private final double numberValue;
    private final boolean booleanValue;
    private final String stringValue;
    private final String name;
    private final LogicalKey logicalKey;
    private final ExprNode left;
    private final ExprNode right;
    private final ExprNode xExpr;
    private final ExprNode yExpr;
    private final ExprNode zExpr;
    private final ExprNode indexExpr;
    private final ExprNode itemIdExpr;
    private final ExprNode maxDistanceExpr;

    private ExprNode(Builder builder) {
        this.op = builder.op;
        this.numberValue = builder.numberValue;
        this.booleanValue = builder.booleanValue;
        this.stringValue = builder.stringValue;
        this.name = builder.name;
        this.logicalKey = builder.logicalKey;
        this.left = builder.left;
        this.right = builder.right;
        this.xExpr = builder.xExpr;
        this.yExpr = builder.yExpr;
        this.zExpr = builder.zExpr;
        this.indexExpr = builder.indexExpr;
        this.itemIdExpr = builder.itemIdExpr;
        this.maxDistanceExpr = builder.maxDistanceExpr;
    }

    public ExprOp getOp() {
        return op;
    }

    public double getNumberValue() {
        return numberValue;
    }

    public boolean getBooleanValue() {
        return booleanValue;
    }

    public String getStringValue() {
        return stringValue;
    }

    public String getName() {
        return name;
    }

    public LogicalKey getLogicalKey() {
        return logicalKey;
    }

    public ExprNode getLeft() {
        return left;
    }

    public ExprNode getRight() {
        return right;
    }

    public ExprNode getXExpr() {
        return xExpr;
    }

    public ExprNode getYExpr() {
        return yExpr;
    }

    public ExprNode getZExpr() {
        return zExpr;
    }

    public ExprNode getIndexExpr() {
        return indexExpr;
    }

    public ExprNode getItemIdExpr() {
        return itemIdExpr;
    }

    public ExprNode getMaxDistanceExpr() {
        return maxDistanceExpr;
    }

    public static Builder builder(ExprOp op) {
        return new Builder(op);
    }

    public static final class Builder {
        private final ExprOp op;
        private double numberValue;
        private boolean booleanValue;
        private String stringValue;
        private String name;
        private LogicalKey logicalKey;
        private ExprNode left;
        private ExprNode right;
        private ExprNode xExpr;
        private ExprNode yExpr;
        private ExprNode zExpr;
        private ExprNode indexExpr;
        private ExprNode itemIdExpr;
        private ExprNode maxDistanceExpr;

        private Builder(ExprOp op) {
            this.op = op;
        }

        public Builder numberValue(double numberValue) {
            this.numberValue = numberValue;
            return this;
        }

        public Builder booleanValue(boolean booleanValue) {
            this.booleanValue = booleanValue;
            return this;
        }

        public Builder stringValue(String stringValue) {
            this.stringValue = stringValue;
            return this;
        }

        public Builder name(String name) {
            this.name = name;
            return this;
        }

        public Builder logicalKey(LogicalKey logicalKey) {
            this.logicalKey = logicalKey;
            return this;
        }

        public Builder left(ExprNode left) {
            this.left = left;
            return this;
        }

        public Builder right(ExprNode right) {
            this.right = right;
            return this;
        }

        public Builder xExpr(ExprNode xExpr) {
            this.xExpr = xExpr;
            return this;
        }

        public Builder yExpr(ExprNode yExpr) {
            this.yExpr = yExpr;
            return this;
        }

        public Builder zExpr(ExprNode zExpr) {
            this.zExpr = zExpr;
            return this;
        }

        public Builder indexExpr(ExprNode indexExpr) {
            this.indexExpr = indexExpr;
            return this;
        }

        public Builder itemIdExpr(ExprNode itemIdExpr) {
            this.itemIdExpr = itemIdExpr;
            return this;
        }

        public Builder maxDistanceExpr(ExprNode maxDistanceExpr) {
            this.maxDistanceExpr = maxDistanceExpr;
            return this;
        }

        public ExprNode build() {
            return new ExprNode(this);
        }
    }
}
