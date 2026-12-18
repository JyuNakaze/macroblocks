package com.macroblocks.uicore.render;

/**
 * Minimal 2D rendering abstraction implemented by version-specific adapters.
 */
public interface IRenderContext {
    void fillRect(int x, int y, int w, int h, int argb);

    void drawBorder(int x, int y, int w, int h, int argb, int thickness);

    void drawLine(int x1, int y1, int x2, int y2, int argb);

    void drawText(String text, int x, int y, int argb, boolean shadow);

    int measureTextWidth(String text);

    int getFontHeight();

    void enableScissor(int x, int y, int w, int h);

    void disableScissor();

    void pushMatrix();

    void popMatrix();

    void translate(float x, float y);

    void scale(float sx, float sy);

    /**
     * Optional hint that subsequent draw calls belong to a strictly higher UI overlay layer
     * and must not be reordered underneath earlier draws by batched renderers.
     */
    default void nextLayer() {
    }
}
