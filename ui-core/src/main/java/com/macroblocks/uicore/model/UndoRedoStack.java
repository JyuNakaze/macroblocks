package com.macroblocks.uicore.model;

import java.util.ArrayDeque;
import java.util.Deque;

/**
 * Bounded deep-snapshot undo/redo history stack for EditorDocument edits.
 */
public final class UndoRedoStack {
    public static final int DEFAULT_CAPACITY = 50;

    private final int maxCapacity;
    private final Deque<EditorDocument> undoStack = new ArrayDeque<EditorDocument>();
    private final Deque<EditorDocument> redoStack = new ArrayDeque<EditorDocument>();

    public UndoRedoStack() {
        this(DEFAULT_CAPACITY);
    }

    public UndoRedoStack(int maxCapacity) {
        this.maxCapacity = Math.max(1, maxCapacity);
    }

    public void pushSnapshot(EditorDocument current) {
        if (current == null) {
            return;
        }
        if (undoStack.size() >= maxCapacity) {
            undoStack.removeLast();
        }
        undoStack.push(current.deepCopy());
        redoStack.clear();
    }

    public EditorDocument undo(EditorDocument current) {
        if (undoStack.isEmpty()) {
            return null;
        }
        if (current != null) {
            redoStack.push(current.deepCopy());
        }
        return undoStack.pop();
    }

    public EditorDocument redo(EditorDocument current) {
        if (redoStack.isEmpty()) {
            return null;
        }
        if (current != null) {
            undoStack.push(current.deepCopy());
        }
        return redoStack.pop();
    }

    public boolean canUndo() {
        return !undoStack.isEmpty();
    }

    public boolean canRedo() {
        return !redoStack.isEmpty();
    }

    public void clear() {
        undoStack.clear();
        redoStack.clear();
    }
}
