package com.macroblocks.uicore.editor;

import com.macroblocks.uicore.render.IRenderContext;

/**
 * Pure Java 8 procedural 16x16 vector icons drawn strictly via IRenderContext.
 */
public final class UiIcons {
    private UiIcons() {
    }

    public static void drawMenu(IRenderContext rc, int x, int y, int color) {
        rc.fillRect(x + 2, y + 3, 12, 2, color);
        rc.fillRect(x + 2, y + 7, 12, 2, color);
        rc.fillRect(x + 2, y + 11, 12, 2, color);
    }

    public static void drawFlow(IRenderContext rc, int x, int y, int color) {
        // Branching flow control icon (Vizzy style)
        rc.fillRect(x + 2, y + 2, 9, 3, color);
        rc.fillRect(x + 2, y + 5, 3, 7, color);
        rc.fillRect(x + 5, y + 7, 8, 2, color);
        rc.fillRect(x + 2, y + 11, 10, 3, color);
    }

    public static void drawOperators(IRenderContext rc, int x, int y, int color) {
        // 2x2 operator grid (+, -, =, *)
        rc.drawBorder(x + 2, y + 2, 12, 12, color, 1);
        rc.fillRect(x + 7, y + 2, 2, 12, color);
        rc.fillRect(x + 2, y + 7, 12, 2, color);
        rc.fillRect(x + 4, y + 4, 2, 2, color);
        rc.fillRect(x + 10, y + 4, 2, 2, color);
        rc.fillRect(x + 4, y + 10, 2, 2, color);
        rc.fillRect(x + 10, y + 10, 2, 2, color);
    }

    public static void drawInformation(IRenderContext rc, int x, int y, int color) {
        // Info circle / compass badge
        rc.drawBorder(x + 2, y + 2, 12, 12, color, 1);
        rc.fillRect(x + 7, y + 4, 2, 2, color);
        rc.fillRect(x + 7, y + 7, 2, 5, color);
    }

    public static void drawActions(IRenderContext rc, int x, int y, int color) {
        // Straight-edged right-pointing play triangle (linear 1px taper per 2px column)
        for (int col = 0; col < 5; col++) {
            rc.fillRect(x + 3 + col * 2, y + 2 + col, 2, 12 - col * 2, color);
        }
        rc.fillRect(x + 13, y + 7, 1, 2, color);
    }

    public static void drawVariables(IRenderContext rc, int x, int y, int color) {
        // Handwritten calligraphic mathematical 'x' glyph
        // Primary stroke (upper-left hook curving down to lower-right hook)
        rc.fillRect(x + 2, y + 5, 1, 1, color);
        rc.fillRect(x + 3, y + 3, 2, 2, color);
        rc.fillRect(x + 5, y + 4, 2, 2, color);
        rc.fillRect(x + 6, y + 6, 2, 4, color);
        rc.fillRect(x + 8, y + 7, 2, 3, color);
        rc.fillRect(x + 9, y + 10, 2, 2, color);
        rc.fillRect(x + 11, y + 11, 2, 2, color);
        rc.fillRect(x + 13, y + 10, 1, 2, color);
        // Secondary stroke (upper-right serif curving down to lower-left serif)
        rc.fillRect(x + 11, y + 3, 2, 2, color);
        rc.fillRect(x + 13, y + 4, 1, 1, color);
        rc.fillRect(x + 9, y + 4, 2, 2, color);
        rc.fillRect(x + 8, y + 6, 2, 1, color);
        rc.fillRect(x + 5, y + 9, 2, 2, color);
        rc.fillRect(x + 3, y + 11, 2, 2, color);
        rc.fillRect(x + 2, y + 10, 1, 2, color);
    }

    public static void drawLists(IRenderContext rc, int x, int y, int color) {
        // Bulleted list lines
        rc.fillRect(x + 2, y + 3, 2, 2, color);
        rc.fillRect(x + 6, y + 3, 8, 2, color);
        rc.fillRect(x + 2, y + 7, 2, 2, color);
        rc.fillRect(x + 6, y + 7, 8, 2, color);
        rc.fillRect(x + 2, y + 11, 2, 2, color);
        rc.fillRect(x + 6, y + 11, 8, 2, color);
    }

    public static void drawCustom(IRenderContext rc, int x, int y, int color) {
        // Stacked custom function modules
        rc.drawBorder(x + 3, y + 2, 10, 5, color, 1);
        rc.fillRect(x + 5, y + 4, 6, 1, color);
        rc.drawBorder(x + 3, y + 9, 10, 5, color, 1);
        rc.fillRect(x + 5, y + 11, 6, 1, color);
    }

    public static void drawSettings(IRenderContext rc, int x, int y, int color) {
        // Sliders icon
        rc.fillRect(x + 2, y + 4, 12, 1, color);
        rc.fillRect(x + 5, y + 2, 3, 5, color);
        rc.fillRect(x + 2, y + 8, 12, 1, color);
        rc.fillRect(x + 9, y + 6, 3, 5, color);
        rc.fillRect(x + 2, y + 12, 12, 1, color);
        rc.fillRect(x + 4, y + 10, 3, 5, color);
    }

    public static void drawWarning(IRenderContext rc, int x, int y, int color) {
        rc.drawBorder(x + 2, y + 2, 12, 12, color, 1);
        rc.fillRect(x + 7, y + 4, 2, 5, color);
        rc.fillRect(x + 7, y + 10, 2, 2, color);
    }

    public static void drawTrash(IRenderContext rc, int x, int y, int color) {
        // Lid handle & bar
        rc.fillRect(x + 6, y + 2, 4, 1, color);
        rc.fillRect(x + 3, y + 3, 10, 2, color);
        // Bin body
        rc.drawBorder(x + 4, y + 5, 8, 9, color, 1);
        rc.fillRect(x + 6, y + 7, 1, 5, color);
        rc.fillRect(x + 9, y + 7, 1, 5, color);
    }

    public static void drawDuplicateSingle(IRenderContext rc, int x, int y, int color) {
        rc.drawBorder(x + 4, y + 3, 8, 10, color, 1);
        rc.fillRect(x + 6, y + 6, 4, 1, color);
        rc.fillRect(x + 6, y + 9, 4, 1, color);
    }

    public static void drawDuplicateStack(IRenderContext rc, int x, int y, int color) {
        // Back stacked page
        rc.drawBorder(x + 2, y + 2, 8, 9, color, 1);
        // Front offset page
        rc.fillRect(x + 5, y + 5, 8, 9, 0xFF1D4ED8);
        rc.drawBorder(x + 5, y + 5, 8, 9, color, 1);
        rc.fillRect(x + 7, y + 8, 4, 1, color);
        rc.fillRect(x + 7, y + 10, 4, 1, color);
    }

    public static void drawPencil(IRenderContext rc, int x, int y, int color) {
        // Eraser / cap top-right
        rc.fillRect(x + 11, y + 2, 3, 2, color);
        rc.fillRect(x + 10, y + 3, 3, 2, color);
        // Diagonal body
        for (int i = 0; i < 6; i++) {
            rc.fillRect(x + 9 - i, y + 4 + i, 3, 2, color);
        }
        // Tapered nib bottom-left
        rc.fillRect(x + 3, y + 10, 3, 2, color);
        rc.fillRect(x + 2, y + 11, 2, 2, color);
        rc.fillRect(x + 2, y + 13, 1, 1, color);
    }
}
