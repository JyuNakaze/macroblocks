package com.macroblocks.uicore.editor;

import com.macroblocks.core.ir.InfoCatalog;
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

    public static void drawSearch(IRenderContext rc, int x, int y, int color) {
        // Crisp 16x16 magnifying glass
        rc.fillRect(x + 4, y + 2, 5, 1, color);
        rc.fillRect(x + 3, y + 3, 1, 1, color);
        rc.fillRect(x + 9, y + 3, 1, 1, color);
        rc.fillRect(x + 2, y + 4, 1, 5, color);
        rc.fillRect(x + 10, y + 4, 1, 5, color);
        rc.fillRect(x + 3, y + 9, 1, 1, color);
        rc.fillRect(x + 9, y + 9, 1, 1, color);
        rc.fillRect(x + 4, y + 10, 5, 1, color);
        // Diagonal handle
        rc.fillRect(x + 9, y + 10, 2, 2, color);
        rc.fillRect(x + 10, y + 11, 2, 2, color);
        rc.fillRect(x + 12, y + 12, 2, 2, color);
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

    /**
     * Draws a 9x9px rounded-corner pure-symbol type badge per BLOCK_DESIGN_SPEC.md section 5.1.
     */
    public static void drawTypeBadge(IRenderContext rc, int x, int y, InfoCatalog.BadgeKind kind, boolean dimmed) {
        if (kind == null || kind == InfoCatalog.BadgeKind.ENUM) {
            return;
        }
        int bg;
        int fg;
        switch (kind) {
            case NUMBER:
                bg = 0xFF2E9BF0;
                fg = 0xFF0B1220;
                break;
            case VEC3:
                bg = 0xFFF59E0B;
                fg = 0xFF0B1220;
                break;
            case BOOLEAN:
                bg = 0xFFEAB308;
                fg = 0xFF0B1220;
                break;
            case STRING:
                bg = 0xFF22C55E;
                fg = 0xFF0B1220;
                break;
            case LIST:
                bg = 0xFFA855F7;
                fg = 0xFFF8FAFC;
                break;
            default:
                return;
        }
        if (dimmed) {
            bg = dimBadgeColor(bg);
            fg = dimBadgeColor(fg);
        }
        // Rounded 9x9 badge body (cut 1px corners)
        rc.fillRect(x + 1, y, 7, 9, bg);
        rc.fillRect(x, y + 1, 9, 7, bg);

        switch (kind) {
            case NUMBER:
                // Compact '#' glyph
                rc.fillRect(x + 3, y + 2, 1, 5, fg);
                rc.fillRect(x + 5, y + 2, 1, 5, fg);
                rc.fillRect(x + 2, y + 3, 5, 1, fg);
                rc.fillRect(x + 2, y + 5, 5, 1, fg);
                break;
            case VEC3:
                // Compact '↗' glyph
                rc.fillRect(x + 4, y + 2, 3, 1, fg);
                rc.fillRect(x + 6, y + 2, 1, 3, fg);
                rc.fillRect(x + 5, y + 3, 1, 1, fg);
                rc.fillRect(x + 4, y + 4, 1, 1, fg);
                rc.fillRect(x + 3, y + 5, 1, 1, fg);
                rc.fillRect(x + 2, y + 6, 1, 1, fg);
                break;
            case BOOLEAN:
                // Compact hollow diamond '◇'
                rc.fillRect(x + 4, y + 2, 1, 1, fg);
                rc.fillRect(x + 3, y + 3, 1, 1, fg);
                rc.fillRect(x + 5, y + 3, 1, 1, fg);
                rc.fillRect(x + 2, y + 4, 1, 1, fg);
                rc.fillRect(x + 6, y + 4, 1, 1, fg);
                rc.fillRect(x + 3, y + 5, 1, 1, fg);
                rc.fillRect(x + 5, y + 5, 1, 1, fg);
                rc.fillRect(x + 4, y + 6, 1, 1, fg);
                break;
            case STRING:
                // Compact 'Aa' pixel glyph inside 9x9
                // 'A' (cols 1..3)
                rc.fillRect(x + 2, y + 2, 1, 1, fg);
                rc.fillRect(x + 1, y + 3, 1, 4, fg);
                rc.fillRect(x + 3, y + 3, 1, 4, fg);
                rc.fillRect(x + 2, y + 4, 1, 1, fg);
                // 'a' (cols 5..7)
                rc.fillRect(x + 5, y + 3, 2, 1, fg);
                rc.fillRect(x + 7, y + 4, 1, 3, fg);
                rc.fillRect(x + 5, y + 4, 2, 1, fg);
                rc.fillRect(x + 5, y + 5, 1, 2, fg);
                rc.fillRect(x + 6, y + 6, 1, 1, fg);
                break;
            case LIST:
                // Compact '≡' three horizontal bars
                rc.fillRect(x + 2, y + 2, 5, 1, fg);
                rc.fillRect(x + 2, y + 4, 5, 1, fg);
                rc.fillRect(x + 2, y + 6, 5, 1, fg);
                break;
            default:
                break;
        }
    }

    /**
     * Draws a crisp 5x3px chevron arrow pointing down (or up when expanded).
     */
    public static void drawChevron(IRenderContext rc, int x, int y, boolean up, int color) {
        if (up) {
            rc.fillRect(x + 2, y, 1, 1, color);
            rc.fillRect(x + 1, y + 1, 1, 1, color);
            rc.fillRect(x + 3, y + 1, 1, 1, color);
            rc.fillRect(x, y + 2, 1, 1, color);
            rc.fillRect(x + 4, y + 2, 1, 1, color);
        } else {
            rc.fillRect(x, y, 1, 1, color);
            rc.fillRect(x + 4, y, 1, 1, color);
            rc.fillRect(x + 1, y + 1, 1, 1, color);
            rc.fillRect(x + 3, y + 1, 1, 1, color);
            rc.fillRect(x + 2, y + 2, 1, 1, color);
        }
    }

    private static int dimBadgeColor(int argb) {
        int a = (argb >>> 24) & 0xFF;
        int r = (argb >>> 16) & 0xFF;
        int g = (argb >>> 8) & 0xFF;
        int b = argb & 0xFF;
        int avg = (r + g + b) / 3;
        r = Math.max(12, ((r + avg * 2) / 3) * 3 / 4);
        g = Math.max(12, ((g + avg * 2) / 3) * 3 / 4);
        b = Math.max(12, ((b + avg * 2) / 3) * 3 / 4);
        return (a << 24) | (r << 16) | (g << 8) | b;
    }
}
