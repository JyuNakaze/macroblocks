package com.macroblocks.core.ir;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Inlined custom block definition referenced by CALL_CUSTOM statements.
 */
public final class CustomBlockDef {
    private final String name;
    private final List<CustomBlockParam> params;
    private final List<BlockNode> body;

    public CustomBlockDef(String name, List<CustomBlockParam> params, List<BlockNode> body) {
        this.name = name;
        this.params = Collections.unmodifiableList(new ArrayList<CustomBlockParam>(params));
        this.body = Collections.unmodifiableList(new ArrayList<BlockNode>(body));
    }

    public String getName() {
        return name;
    }

    public List<CustomBlockParam> getParams() {
        return params;
    }

    public List<BlockNode> getBody() {
        return body;
    }
}
