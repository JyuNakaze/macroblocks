package com.macroblocks.uicore;

import com.macroblocks.uicore.render.IRenderContext;

import java.util.ArrayList;
import java.util.List;

/**
 * Recording mock IRenderContext for headless ui-core unit tests.
 */
public final class MockRenderContext implements IRenderContext {
    public final List<String> drawnTexts = new ArrayList<String>();
    public int fillRectCount;
    public int borderCount;
    public int scissorDepth;
    public int matrixDepth;

    @Override
    public void fillRect(int x, int y, int w, int h, int argb) {
        fillRectCount++;
    }

    @Override
    public void drawBorder(int x, int y, int w, int h, int argb, int thickness) {
        borderCount++;
    }

    @Override
    public void drawLine(int x1, int y1, int x2, int y2, int argb) {
    }

    @Override
    public void drawText(String text, int x, int y, int argb, boolean shadow) {
        if (text != null) {
            drawnTexts.add(text);
        }
    }

    @Override
    public int measureTextWidth(String text) {
        return text == null ? 0 : text.length() * 6;
    }

    @Override
    public int getFontHeight() {
        return 9;
    }

    @Override
    public void enableScissor(int x, int y, int w, int h) {
        scissorDepth++;
    }

    @Override
    public void disableScissor() {
        scissorDepth--;
    }

    @Override
    public void pushMatrix() {
        matrixDepth++;
    }

    @Override
    public void popMatrix() {
        matrixDepth--;
    }

    @Override
    public void translate(float x, float y) {
    }

    @Override
    public void scale(float sx, float sy) {
    }

    public void resetCounts() {
        drawnTexts.clear();
        fillRectCount = 0;
        borderCount = 0;
    }
}
