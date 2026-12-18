package com.macroblocks.core.ir;

import com.macroblocks.core.value.ValueType;

/**
 * Parameter declaration for a reusable custom block.
 */
public final class CustomBlockParam {
    private final String name;
    private final ValueType type;

    public CustomBlockParam(String name, ValueType type) {
        this.name = name;
        this.type = type;
    }

    public String getName() {
        return name;
    }

    public ValueType getType() {
        return type;
    }
}
