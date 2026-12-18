package com.macroblocks.core.runtime;

import com.macroblocks.core.ir.VariableDef;
import com.macroblocks.core.value.MacroValue;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Stores script-level shared variables for a running script session.
 */
public final class VariableStore {
    private final Map<String, MacroValue> variables = new LinkedHashMap<String, MacroValue>();

    public VariableStore(List<VariableDef> definitions) {
        if (definitions != null) {
            for (VariableDef def : definitions) {
                variables.put(def.getName(), def.getInitialValue().deepCopy());
            }
        }
    }

    public MacroValue get(String name) {
        MacroValue value = variables.get(name);
        return value == null ? MacroValue.ofNumber(0.0) : value;
    }

    public void set(String name, MacroValue value) {
        if (name == null || name.isEmpty()) {
            return;
        }
        variables.put(name, value == null ? MacroValue.ofNumber(0.0) : value);
    }

    public boolean has(String name) {
        return variables.containsKey(name);
    }

    public Map<String, MacroValue> snapshot() {
        Map<String, MacroValue> copy = new LinkedHashMap<String, MacroValue>();
        for (Map.Entry<String, MacroValue> entry : variables.entrySet()) {
            copy.put(entry.getKey(), entry.getValue().deepCopy());
        }
        return Collections.unmodifiableMap(copy);
    }
}
