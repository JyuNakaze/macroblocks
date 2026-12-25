package com.macroblocks.core.runtime;

import com.macroblocks.core.ir.BlockNode;
import com.macroblocks.core.value.MacroValue;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Explicit heap stack frame used by CoroutineThread to avoid JVM recursion.
 */
final class ExecutionFrame {
    enum Kind {
        ROOT_BODY,
        CUSTOM_CALL,
        IF_BRANCH,
        WHILE_LOOP,
        REPEAT_LOOP,
        FOR_LOOP
    }

    final Kind kind;
    final List<BlockNode> blocks;
    final BlockNode ownerBlock;
    final Map<String, MacroValue> locals;
    int pc;
    int remainingRepeats;
    long iterStartTick;
    boolean madeProgressThisIter;
    boolean lastIfChainMatched;
    String loopVarName;
    double loopCurrent;
    double loopEnd;
    double loopStep;

    ExecutionFrame(
            Kind kind,
            List<BlockNode> blocks,
            BlockNode ownerBlock,
            Map<String, MacroValue> locals,
            int remainingRepeats,
            long iterStartTick
    ) {
        this.kind = kind;
        this.blocks = blocks;
        this.ownerBlock = ownerBlock;
        this.locals = locals == null ? null : new LinkedHashMap<String, MacroValue>(locals);
        this.pc = 0;
        this.remainingRepeats = remainingRepeats;
        this.iterStartTick = iterStartTick;
    }

    BlockNode currentBlock() {
        if (pc < 0 || pc >= blocks.size()) {
            return null;
        }
        return blocks.get(pc);
    }
}
