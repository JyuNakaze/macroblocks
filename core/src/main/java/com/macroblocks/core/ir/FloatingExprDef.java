package com.macroblocks.core.ir;

import java.util.Objects;

/**
 * Unattached floating expression (capsule or diamond) stored on the editor canvas
 * as commented-out code. Ignored by {@link com.macroblocks.core.runtime.ScriptScheduler}.
 */
public final class FloatingExprDef {
    private final double x;
    private final double y;
    private final ExprNode expr;

    public FloatingExprDef(double x, double y, ExprNode expr) {
        this.x = x;
        this.y = y;
        this.expr = Objects.requireNonNull(expr, "expr");
    }

    public double getX() {
        return x;
    }

    public double getY() {
        return y;
    }

    public ExprNode getExpr() {
        return expr;
    }
}
