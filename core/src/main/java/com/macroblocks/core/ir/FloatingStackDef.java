package com.macroblocks.core.ir;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

/**
 * Unattached floating block stack stored on the editor canvas as commented-out code.
 * Ignored by {@link com.macroblocks.core.runtime.ScriptScheduler}.
 */
public final class FloatingStackDef {
    private final double x;
    private final double y;
    private final List<BlockNode> blocks;

    public FloatingStackDef(double x, double y, List<BlockNode> blocks) {
        this.x = x;
        this.y = y;
        Objects.requireNonNull(blocks, "blocks");
        this.blocks = Collections.unmodifiableList(new ArrayList<BlockNode>(blocks));
    }

    public double getX() {
        return x;
    }

    public double getY() {
        return y;
    }

    public List<BlockNode> getBlocks() {
        return blocks;
    }
}
