package com.macroblocks.uicore.model;

import com.macroblocks.core.ir.BlockNode;
import com.macroblocks.core.ir.FloatingStackDef;

import java.util.ArrayList;
import java.util.List;

/**
 * Unattached stack of statement/C-blocks positioned freely on the editor canvas.
 * Treated as commented-out code and excluded from runtime execution.
 */
public final class FloatingStack {
    private double x;
    private double y;
    private final List<EditorBlock> blocks = new ArrayList<EditorBlock>();

    public FloatingStack(double x, double y) {
        this.x = x;
        this.y = y;
    }

    public static FloatingStack fromFloatingStackDef(FloatingStackDef def) {
        FloatingStack stack = new FloatingStack(def.getX(), def.getY());
        stack.blocks.addAll(EditorBlock.fromBlockNodeList(def.getBlocks()));
        return stack;
    }

    public FloatingStackDef toFloatingStackDef() {
        List<BlockNode> nodes = new ArrayList<BlockNode>(blocks.size());
        for (EditorBlock b : blocks) {
            nodes.add(b.toBlockNode());
        }
        return new FloatingStackDef(x, y, nodes);
    }

    public FloatingStack deepCopy(boolean offsetPosition) {
        FloatingStack copy = new FloatingStack(x + (offsetPosition ? 24.0 : 0.0), y + (offsetPosition ? 24.0 : 0.0));
        for (EditorBlock b : blocks) {
            copy.blocks.add(b.deepCopy(offsetPosition));
        }
        return copy;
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

    public List<EditorBlock> getBlocks() {
        return blocks;
    }
}
