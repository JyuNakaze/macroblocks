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
    private final List<CustomBlockPart> signatureParts;
    private final List<BlockNode> body;
    private final double canvasX;
    private final double canvasY;
    private final boolean hasCanvasPos;

    public CustomBlockDef(String name, List<CustomBlockParam> params, List<BlockNode> body) {
        this(name, params, null, body, 0.0, 0.0, false);
    }

    public CustomBlockDef(
            String name,
            List<CustomBlockParam> params,
            List<CustomBlockPart> signatureParts,
            List<BlockNode> body,
            double canvasX,
            double canvasY,
            boolean hasCanvasPos
    ) {
        this.name = name;
        this.params = Collections.unmodifiableList(new ArrayList<CustomBlockParam>(params));
        if (signatureParts != null && !signatureParts.isEmpty()) {
            this.signatureParts = Collections.unmodifiableList(new ArrayList<CustomBlockPart>(signatureParts));
        } else {
            List<CustomBlockPart> derived = new ArrayList<CustomBlockPart>();
            derived.add(CustomBlockPart.text(name));
            for (CustomBlockParam p : this.params) {
                derived.add(CustomBlockPart.param(p.getName()));
            }
            this.signatureParts = Collections.unmodifiableList(derived);
        }
        this.body = Collections.unmodifiableList(new ArrayList<BlockNode>(body));
        this.canvasX = canvasX;
        this.canvasY = canvasY;
        this.hasCanvasPos = hasCanvasPos;
    }

    public String getName() {
        return name;
    }

    public List<CustomBlockParam> getParams() {
        return params;
    }

    public List<CustomBlockPart> getSignatureParts() {
        return signatureParts;
    }

    public List<BlockNode> getBody() {
        return body;
    }

    public double getCanvasX() {
        return canvasX;
    }

    public double getCanvasY() {
        return canvasY;
    }

    public boolean hasCanvasPos() {
        return hasCanvasPos;
    }
}
