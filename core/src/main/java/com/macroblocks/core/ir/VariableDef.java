package com.macroblocks.core.ir;

import com.macroblocks.core.value.MacroValue;
import com.macroblocks.core.value.ValueType;

/**
 * Script-level shared variable definition.
 */
public final class VariableDef {
    private final String name;
    private final ValueType type;
    private final MacroValue initialValue;

    public VariableDef(String name, ValueType type, MacroValue initialValue) {
        this.name = name;
        this.type = type;
        this.initialValue = initialValue == null ? MacroValue.defaultFor(type) : initialValue;
    }

    public String getName() {
        return name;
    }

    public ValueType getType() {
        return type;
    }

    public MacroValue getInitialValue() {
        return initialValue;
    }
}
