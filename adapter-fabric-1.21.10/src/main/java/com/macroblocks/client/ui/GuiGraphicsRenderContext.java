package com.macroblocks.client.ui;

import com.macroblocks.uicore.render.IRenderContext;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;

/**
 * Minecraft 1.21.10 GuiGraphics implementation of the pure Java 8 IRenderContext interface.
 */
public final class GuiGraphicsRenderContext implements IRenderContext {
    private final GuiGraphics graphics;
    private final Font font;

    public GuiGraphicsRenderContext(GuiGraphics graphics, Font font) {
        this.graphics = graphics;
        this.font = font;
    }

    @Override
    public void fillRect(int x, int y, int w, int h, int argb) {
        if (w <= 0 || h <= 0) {
            return;
        }
        graphics.fill(x, y, x + w, y + h, argb);
    }

    @Override
    public void drawBorder(int x, int y, int w, int h, int argb, int thickness) {
        if (w <= 0 || h <= 0 || thickness <= 0) {
            return;
        }
        int t = Math.min(thickness, Math.min(w, h));
        // Top
        graphics.fill(x, y, x + w, y + t, argb);
        // Bottom
        graphics.fill(x, y + h - t, x + w, y + h, argb);
        // Left
        graphics.fill(x, y + t, x + t, y + h - t, argb);
        // Right
        graphics.fill(x + w - t, y + t, x + w, y + h - t, argb);
    }

    @Override
    public void drawLine(int x1, int y1, int x2, int y2, int argb) {
        if (x1 == x2) {
            int minY = Math.min(y1, y2);
            int maxY = Math.max(y1, y2);
            graphics.fill(x1, minY, x1 + 1, maxY + 1, argb);
            return;
        }
        if (y1 == y2) {
            int minX = Math.min(x1, x2);
            int maxX = Math.max(x1, x2);
            graphics.fill(minX, y1, maxX + 1, y1 + 1, argb);
            return;
        }
        int dx = Math.abs(x2 - x1);
        int dy = Math.abs(y2 - y1);
        int sx = x1 < x2 ? 1 : -1;
        int sy = y1 < y2 ? 1 : -1;
        int err = dx - dy;
        int x = x1;
        int y = y1;
        while (true) {
            graphics.fill(x, y, x + 1, y + 1, argb);
            if (x == x2 && y == y2) {
                break;
            }
            int e2 = 2 * err;
            if (e2 > -dy) {
                err -= dy;
                x += sx;
            }
            if (e2 < dx) {
                err += dx;
                y += sy;
            }
        }
    }

    @Override
    public void drawText(String text, int x, int y, int argb, boolean shadow) {
        if (text == null) {
            return;
        }
        graphics.drawString(font, text, x, y, argb, shadow);
    }

    @Override
    public int measureTextWidth(String text) {
        return text == null ? 0 : font.width(text);
    }

    @Override
    public int getFontHeight() {
        return font.lineHeight;
    }

    @Override
    public void enableScissor(int x, int y, int w, int h) {
        graphics.enableScissor(x, y, x + Math.max(0, w), y + Math.max(0, h));
    }

    @Override
    public void disableScissor() {
        graphics.disableScissor();
    }

    @Override
    public void pushMatrix() {
        graphics.pose().pushMatrix();
    }

    @Override
    public void popMatrix() {
        graphics.pose().popMatrix();
    }

    @Override
    public void translate(float x, float y) {
        graphics.pose().translate(x, y);
    }

    @Override
    public void scale(float sx, float sy) {
        graphics.pose().scale(sx, sy);
    }

    @Override
    public void nextLayer() {
        graphics.nextStratum();
    }
}
