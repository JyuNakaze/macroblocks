package com.macroblocks.core.ir;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Top-level executable thread inside a ScriptIr.
 */
public final class ThreadDef {
    private final String id;
    private final String name;
    private final OnStartConfig onStart;
    private final List<BlockNode> body;

    public ThreadDef(String id, String name, OnStartConfig onStart, List<BlockNode> body) {
        this.id = id;
        this.name = name;
        this.onStart = onStart;
        this.body = Collections.unmodifiableList(new ArrayList<BlockNode>(body));
    }

    public String getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public OnStartConfig getOnStart() {
        return onStart;
    }

    public List<BlockNode> getBody() {
        return body;
    }
}
