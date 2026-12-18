package com.macroblocks.uicore.model;

import com.macroblocks.core.ir.FloatingExprDef;

/**
 * Unattached capsule or diamond expression positioned freely on the editor canvas.
 * Treated as commented-out code and excluded from runtime execution.
 */
public final class FloatingExpr {
    private double x;
    private double y;
    private EditorExpr expr;

    public FloatingExpr(double x, double y, EditorExpr expr) {
        this.x = x;
        this.y = y;
        this.expr = expr;
    }

    public static FloatingExpr fromFloatingExprDef(FloatingExprDef def) {
        return new FloatingExpr(
                def.getX(),
                def.getY(),
                EditorExpr.fromExprNode(def.getExpr())
        );
    }

    public FloatingExprDef toFloatingExprDef() {
        return new FloatingExprDef(x, y, expr != null ? expr.toExprNode() : EditorExpr.number(0).toExprNode());
    }

    public FloatingExpr deepCopy(boolean offsetPosition) {
        return new FloatingExpr(
                x + (offsetPosition ? 24.0 : 0.0),
                y + (offsetPosition ? 24.0 : 0.0),
                expr != null ? expr.deepCopy() : null
        );
    }

    public double getX() {
        return x;
    }

    public void setX(double x) {
        this.x = x;
    }

    public double getY() {
        return y;
    }

    public void setY(double y) {
        this.y = y;
    }

    public EditorExpr getExpr() {
        return expr;
    }

    public void setExpr(EditorExpr expr) {
        this.expr = expr;
    }
}
