package com.macroblocks.uicore.canvas;

import com.macroblocks.uicore.model.EditorBlock;
import com.macroblocks.uicore.model.EditorThread;
import com.macroblocks.uicore.model.FloatingStack;

import java.util.List;

/**
 * Valid drop target discovered during block or expression drag-and-snap.
 */
public final class SnapTarget {
    public enum Kind {
        STATEMENT_INSERT,
        EXPR_REPLACE
    }

    private final Kind kind;
    private final EditorThread ownerThread;
    private final FloatingStack ownerFloatingStack;
    private final EditorBlock ownerCBlock;
    private final List<EditorBlock> targetList;
    private final int insertIndex;
    private final ParamSlot targetExprSlot;
    private final Rect highlightRect;

    private SnapTarget(
            Kind kind,
            EditorThread ownerThread,
            FloatingStack ownerFloatingStack,
            EditorBlock ownerCBlock,
            List<EditorBlock> targetList,
            int insertIndex,
            ParamSlot targetExprSlot,
            Rect highlightRect
    ) {
        this.kind = kind;
        this.ownerThread = ownerThread;
        this.ownerFloatingStack = ownerFloatingStack;
        this.ownerCBlock = ownerCBlock;
        this.targetList = targetList;
        this.insertIndex = insertIndex;
        this.targetExprSlot = targetExprSlot;
        this.highlightRect = highlightRect;
    }

    public static SnapTarget statementInsert(
            EditorThread ownerThread,
            EditorBlock ownerCBlock,
            List<EditorBlock> targetList,
            int insertIndex,
            Rect indicatorRect
    ) {
        return new SnapTarget(
                Kind.STATEMENT_INSERT,
                ownerThread,
                null,
                ownerCBlock,
                targetList,
                insertIndex,
                null,
                indicatorRect
        );
    }

    public static SnapTarget floatingInsert(
            FloatingStack ownerFloatingStack,
            EditorBlock ownerCBlock,
            List<EditorBlock> targetList,
            int insertIndex,
            Rect indicatorRect
    ) {
        return new SnapTarget(
                Kind.STATEMENT_INSERT,
                null,
                ownerFloatingStack,
                ownerCBlock,
                targetList,
                insertIndex,
                null,
                indicatorRect
        );
    }

    public static SnapTarget exprReplace(ParamSlot slot) {
        return new SnapTarget(
                Kind.EXPR_REPLACE,
                slot.getOwnerThread(),
                null,
                slot.getOwnerBlock(),
                null,
                -1,
                slot,
                slot.getBounds()
        );
    }

    public Kind getKind() {
        return kind;
    }

    public EditorThread getOwnerThread() {
        return ownerThread;
    }

    public FloatingStack getOwnerFloatingStack() {
        return ownerFloatingStack;
    }

    public EditorBlock getOwnerCBlock() {
        return ownerCBlock;
    }

    public List<EditorBlock> getTargetList() {
        return targetList;
    }

    public int getInsertIndex() {
        return insertIndex;
    }

    public ParamSlot getTargetExprSlot() {
        return targetExprSlot;
    }

    public Rect getHighlightRect() {
        return highlightRect;
    }
}
