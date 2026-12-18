package com.macroblocks.core.value;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.Consumer;

/**
 * Capped FIFO list supporting safe bounds-checked operations with debug warnings.
 */
public final class MacroList {
    public static final int DEFAULT_MAX_CAPACITY = 1024;

    private final int maxCapacity;
    private final List<MacroValue> items;

    public MacroList() {
        this(DEFAULT_MAX_CAPACITY);
    }

    public MacroList(int maxCapacity) {
        if (maxCapacity < 1) {
            throw new IllegalArgumentException("maxCapacity must be >= 1, got " + maxCapacity);
        }
        this.maxCapacity = maxCapacity;
        this.items = new ArrayList<MacroValue>();
    }

    public void append(MacroValue value) {
        MacroValue nonNull = value == null ? MacroValue.ofNumber(0.0) : value;
        if (items.size() >= maxCapacity) {
            // FIFO eviction: drop oldest item at index 0 before appending.
            items.remove(0);
        }
        items.add(nonNull);
    }

    public MacroValue get(int index, Consumer<String> warningSink) {
        if (index < 0 || index >= items.size()) {
            if (warningSink != null) {
                warningSink.accept("List read index out of bounds: index=" + index + ", size=" + items.size());
            }
            return MacroValue.ofNumber(0.0);
        }
        return items.get(index);
    }

    public boolean set(int index, MacroValue value, Consumer<String> warningSink) {
        if (index < 0 || index >= items.size()) {
            if (warningSink != null) {
                warningSink.accept("List write index out of bounds: index=" + index + ", size=" + items.size());
            }
            return false;
        }
        items.set(index, value == null ? MacroValue.ofNumber(0.0) : value);
        return true;
    }

    public boolean removeAt(int index, Consumer<String> warningSink) {
        if (index < 0 || index >= items.size()) {
            if (warningSink != null) {
                warningSink.accept("List remove index out of bounds: index=" + index + ", size=" + items.size());
            }
            return false;
        }
        items.remove(index);
        return true;
    }

    public void clear() {
        items.clear();
    }

    public int size() {
        return items.size();
    }

    public int getMaxCapacity() {
        return maxCapacity;
    }

    public List<MacroValue> snapshot() {
        return Collections.unmodifiableList(new ArrayList<MacroValue>(items));
    }

    public MacroList copy() {
        MacroList copy = new MacroList(this.maxCapacity);
        for (MacroValue item : this.items) {
            copy.items.add(item.deepCopy());
        }
        return copy;
    }

    public boolean valueEquals(MacroList other) {
        if (this == other) {
            return true;
        }
        if (other == null || this.items.size() != other.items.size()) {
            return false;
        }
        for (int i = 0; i < this.items.size(); i++) {
            if (!this.items.get(i).valueEquals(other.items.get(i))) {
                return false;
            }
        }
        return true;
    }

    @Override
    public String toString() {
        StringBuilder sb = new StringBuilder();
        sb.append('[');
        for (int i = 0; i < items.size(); i++) {
            if (i > 0) {
                sb.append(", ");
            }
            sb.append(items.get(i).asString());
        }
        sb.append(']');
        return sb.toString();
    }
}
