package com.macroblocks.uicore.model;

import com.macroblocks.core.bridge.LogicalKey;
import com.macroblocks.core.ir.ExprNode;
import com.macroblocks.core.ir.ExprOp;

/**
 * Mutable expression node used inside the visual block editor.
 */
public final class EditorExpr {
    private ExprOp op;
    private double numberValue;
    private boolean booleanValue;
    private String stringValue;
    private String name;
    private LogicalKey logicalKey;
    private EditorExpr left;
    private EditorExpr right;
    private EditorExpr xExpr;
    private EditorExpr yExpr;
    private EditorExpr zExpr;
    private EditorExpr indexExpr;
    private EditorExpr itemIdExpr;
    private EditorExpr maxDistanceExpr;

    public EditorExpr(ExprOp op) {
        this.op = op == null ? ExprOp.CONST_NUMBER : op;
    }

    public static EditorExpr number(double val) {
        EditorExpr e = new EditorExpr(ExprOp.CONST_NUMBER);
        e.setNumberValue(val);
        return e;
    }

    public static EditorExpr bool(boolean val) {
        EditorExpr e = new EditorExpr(ExprOp.CONST_BOOL);
        e.setBooleanValue(val);
        return e;
    }

    public static EditorExpr string(String val) {
        EditorExpr e = new EditorExpr(ExprOp.CONST_STRING);
        e.setStringValue(val == null ? "" : val);
        return e;
    }

    public static EditorExpr getVar(String varName) {
        EditorExpr e = new EditorExpr(ExprOp.GET_VAR);
        e.setName(varName == null ? "x" : varName);
        return e;
    }

    public static EditorExpr fromExprNode(ExprNode node) {
        if (node == null) {
            return number(0.0);
        }
        EditorExpr e = new EditorExpr(node.getOp());
        e.numberValue = node.getNumberValue();
        e.booleanValue = node.getBooleanValue();
        e.stringValue = node.getStringValue();
        e.name = node.getName();
        e.logicalKey = node.getLogicalKey();
        e.left = node.getLeft() != null ? fromExprNode(node.getLeft()) : null;
        e.right = node.getRight() != null ? fromExprNode(node.getRight()) : null;
        e.xExpr = node.getXExpr() != null ? fromExprNode(node.getXExpr()) : null;
        e.yExpr = node.getYExpr() != null ? fromExprNode(node.getYExpr()) : null;
        e.zExpr = node.getZExpr() != null ? fromExprNode(node.getZExpr()) : null;
        e.indexExpr = node.getIndexExpr() != null ? fromExprNode(node.getIndexExpr()) : null;
        e.itemIdExpr = node.getItemIdExpr() != null ? fromExprNode(node.getItemIdExpr()) : null;
        e.maxDistanceExpr = node.getMaxDistanceExpr() != null ? fromExprNode(node.getMaxDistanceExpr()) : null;
        return e;
    }

    public ExprNode toExprNode() {
        ExprNode.Builder b = ExprNode.builder(op)
                .numberValue(numberValue)
                .booleanValue(booleanValue)
                .stringValue(stringValue)
                .name(name)
                .logicalKey(logicalKey);
        if (left != null) b.left(left.toExprNode());
        if (right != null) b.right(right.toExprNode());
        if (xExpr != null) b.xExpr(xExpr.toExprNode());
        if (yExpr != null) b.yExpr(yExpr.toExprNode());
        if (zExpr != null) b.zExpr(zExpr.toExprNode());
        if (indexExpr != null) b.indexExpr(indexExpr.toExprNode());
        if (itemIdExpr != null) b.itemIdExpr(itemIdExpr.toExprNode());
        if (maxDistanceExpr != null) b.maxDistanceExpr(maxDistanceExpr.toExprNode());
        return b.build();
    }

    public EditorExpr deepCopy() {
        EditorExpr copy = new EditorExpr(op);
        copy.numberValue = numberValue;
        copy.booleanValue = booleanValue;
        copy.stringValue = stringValue;
        copy.name = name;
        copy.logicalKey = logicalKey;
        copy.left = left != null ? left.deepCopy() : null;
        copy.right = right != null ? right.deepCopy() : null;
        copy.xExpr = xExpr != null ? xExpr.deepCopy() : null;
        copy.yExpr = yExpr != null ? yExpr.deepCopy() : null;
        copy.zExpr = zExpr != null ? zExpr.deepCopy() : null;
        copy.indexExpr = indexExpr != null ? indexExpr.deepCopy() : null;
        copy.itemIdExpr = itemIdExpr != null ? itemIdExpr.deepCopy() : null;
        copy.maxDistanceExpr = maxDistanceExpr != null ? maxDistanceExpr.deepCopy() : null;
        return copy;
    }

    public String toDisplayLabel() {
        switch (op) {
            case CONST_NUMBER:
                if (numberValue == Math.rint(numberValue) && Math.abs(numberValue) < 1e12) {
                    return Long.toString((long) numberValue);
                }
                return Double.toString(numberValue);
            case CONST_BOOL:
                return Boolean.toString(booleanValue);
            case CONST_STRING:
                return "\"" + (stringValue == null ? "" : stringValue) + "\"";
            case CONST_VEC3:
                return "vec3(" + safeLabel(xExpr) + ", " + safeLabel(yExpr) + ", " + safeLabel(zExpr) + ")";
            case GET_VAR:
                return name == null ? "var" : name;
            case LIST_GET:
                return (name == null ? "list" : name) + "[" + safeLabel(indexExpr) + "]";
            case LIST_LENGTH:
                return "len(" + (name == null ? "list" : name) + ")";
            case ADD:
                return "(" + safeLabel(left) + " + " + safeLabel(right) + ")";
            case SUB:
                return "(" + safeLabel(left) + " - " + safeLabel(right) + ")";
            case MUL:
                return "(" + safeLabel(left) + " * " + safeLabel(right) + ")";
            case DIV:
                return "(" + safeLabel(left) + " / " + safeLabel(right) + ")";
            case MOD:
                return "(" + safeLabel(left) + " % " + safeLabel(right) + ")";
            case POW:
                return "(" + safeLabel(left) + " ^ " + safeLabel(right) + ")";
            case LT:
                return "(" + safeLabel(left) + " < " + safeLabel(right) + ")";
            case LTE:
                return "(" + safeLabel(left) + " <= " + safeLabel(right) + ")";
            case GT:
                return "(" + safeLabel(left) + " > " + safeLabel(right) + ")";
            case GTE:
                return "(" + safeLabel(left) + " >= " + safeLabel(right) + ")";
            case EQ:
                return "(" + safeLabel(left) + " == " + safeLabel(right) + ")";
            case NEQ:
                return "(" + safeLabel(left) + " != " + safeLabel(right) + ")";
            case AND:
                return "(" + safeLabel(left) + " && " + safeLabel(right) + ")";
            case OR:
                return "(" + safeLabel(left) + " || " + safeLabel(right) + ")";
            case XOR:
                return "(" + safeLabel(left) + " ^ " + safeLabel(right) + ")";
            case NOT:
                return "!" + safeLabel(left);
            case GET_PLAYER_HUNGER:
                return "hunger";
            case GET_PLAYER_HEALTH:
                return "health";
            case GET_PLAYER_POS:
                return "playerPos";
            case GET_PLAYER_YAW:
                return "yaw";
            case GET_PLAYER_PITCH:
                return "pitch";
            case FIND_HOTBAR_SLOT:
                return "hotbarSlot(" + safeLabel(itemIdExpr) + ")";
            case FIND_INVENTORY_SLOT:
                return "invSlot(" + safeLabel(itemIdExpr) + ")";
            case GET_TARGETED_BLOCK:
                return "targetBlock(" + safeLabel(maxDistanceExpr) + ")";
            case IS_KEY_DOWN:
                return "keyDown(" + (logicalKey == null ? "FORWARD" : logicalKey.name()) + ")";
            case IS_GUI_OPEN:
                return "guiOpen";
            case IS_WINDOW_FOCUSED:
                return "focused";
            default:
                return op.name();
        }
    }

    private static String safeLabel(EditorExpr e) {
        return e == null ? "?" : e.toDisplayLabel();
    }

    public boolean isBooleanExpr() {
        switch (op) {
            case CONST_BOOL:
            case EQ:
            case NEQ:
            case LT:
            case LTE:
            case GT:
            case GTE:
            case AND:
            case OR:
            case XOR:
            case NOT:
            case IS_KEY_DOWN:
            case IS_GUI_OPEN:
            case IS_WINDOW_FOCUSED:
                return true;
            default:
                return false;
        }
    }

    public int getCategoryColor() {
        switch (op) {
            case CONST_NUMBER:
            case CONST_BOOL:
            case CONST_STRING:
                return 0xFF1A1E24;
            case GET_VAR:
                return 0xFF3E8E46;
            case LIST_LENGTH:
            case LIST_GET:
                return 0xFF6B5B95;
            case GET_PLAYER_POS:
            case GET_PLAYER_YAW:
            case GET_PLAYER_PITCH:
            case GET_PLAYER_HEALTH:
            case GET_PLAYER_HUNGER:
            case FIND_HOTBAR_SLOT:
            case FIND_INVENTORY_SLOT:
            case GET_TARGETED_BLOCK:
            case IS_KEY_DOWN:
            case IS_GUI_OPEN:
            case IS_WINDOW_FOCUSED:
                return 0xFF3A6D8C;
            default:
                return 0xFF1B8EA3;
        }
    }

    public String getTypeBadge() {
        if (isBooleanExpr()) {
            return "?";
        }
        switch (op) {
            case CONST_STRING:
            case CONCAT:
            case GET_TARGETED_BLOCK:
                return "abc";
            case CONST_VEC3:
            case VEC3_ADD:
            case VEC3_SUB:
            case VEC3_SCALE:
            case GET_PLAYER_POS:
                return "xyz";
            case GET_VAR:
                return "$";
            default:
                return "#";
        }
    }

    public ExprOp getOp() {
        return op;
    }

    public void setOp(ExprOp op) {
        this.op = op;
    }

    public double getNumberValue() {
        return numberValue;
    }

    public void setNumberValue(double numberValue) {
        this.numberValue = numberValue;
    }

    public boolean isBooleanValue() {
        return booleanValue;
    }

    public void setBooleanValue(boolean booleanValue) {
        this.booleanValue = booleanValue;
    }

    public String getStringValue() {
        return stringValue;
    }

    public void setStringValue(String stringValue) {
        this.stringValue = stringValue;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public LogicalKey getLogicalKey() {
        return logicalKey;
    }

    public void setLogicalKey(LogicalKey logicalKey) {
        this.logicalKey = logicalKey;
    }

    public EditorExpr getLeft() {
        return left;
    }

    public void setLeft(EditorExpr left) {
        this.left = left;
    }

    public EditorExpr getRight() {
        return right;
    }

    public void setRight(EditorExpr right) {
        this.right = right;
    }

    public EditorExpr getXExpr() {
        return xExpr;
    }

    public void setXExpr(EditorExpr xExpr) {
        this.xExpr = xExpr;
    }

    public EditorExpr getYExpr() {
        return yExpr;
    }

    public void setYExpr(EditorExpr yExpr) {
        this.yExpr = yExpr;
    }

    public EditorExpr getZExpr() {
        return zExpr;
    }

    public void setZExpr(EditorExpr zExpr) {
        this.zExpr = zExpr;
    }

    public EditorExpr getIndexExpr() {
        return indexExpr;
    }

    public void setIndexExpr(EditorExpr indexExpr) {
        this.indexExpr = indexExpr;
    }

    public EditorExpr getItemIdExpr() {
        return itemIdExpr;
    }

    public void setItemIdExpr(EditorExpr itemIdExpr) {
        this.itemIdExpr = itemIdExpr;
    }

    public EditorExpr getMaxDistanceExpr() {
        return maxDistanceExpr;
    }

    public void setMaxDistanceExpr(EditorExpr maxDistanceExpr) {
        this.maxDistanceExpr = maxDistanceExpr;
    }
}
