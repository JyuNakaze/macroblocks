package com.macroblocks.uicore.render;

import com.macroblocks.uicore.canvas.ParamSlot;

/**
 * Pure Java 8 scanline-based procedural renderer for Square (puzzle notch),
 * Capsule (rounded expression), Diamond (boolean hexagon), and tactile UI buttons.
 */
public final class BlockShapeRenderer {
    public static final int NOTCH_X_OFFSET = 14;
    public static final int NOTCH_WIDTH = 18;
    public static final int NOTCH_DEPTH = 3;

    private BlockShapeRenderer() {
    }

    public static void fillHatBlock(
            IRenderContext rc,
            int x,
            int y,
            int w,
            int capH,
            int headerH,
            int fillArgb,
            boolean hasBottomTab
    ) {
        int capW = Math.min(116, Math.max(48, w - 20));
        int capColor = brighten(fillArgb, 0.08f);
        int capBorder = darken(fillArgb, 0.28f);
        // Slightly bevelled hat cap
        if (capH >= 3 && capW >= 12) {
            rc.fillRect(x + 2, y, capW - 4, 1, capColor);
            rc.fillRect(x + 1, y + 1, capW - 2, 1, capColor);
            rc.fillRect(x, y + 2, capW, capH - 2, capColor);
            rc.fillRect(x + 2, y, capW - 4, 1, brighten(fillArgb, 0.22f));
        } else {
            rc.fillRect(x, y, capW, capH, capColor);
        }
        int bodyY = y + capH;
        rc.fillRect(x, bodyY, w, headerH, fillArgb);
        rc.fillRect(x, bodyY, w, 1, brighten(fillArgb, 0.16f));
        rc.fillRect(x, bodyY + headerH - 1, w, 1, capBorder);
        rc.fillRect(x, bodyY, 1, headerH, capBorder);
        rc.fillRect(x + w - 1, bodyY, 1, headerH, capBorder);

        if (hasBottomTab && w >= NOTCH_X_OFFSET + NOTCH_WIDTH + 6) {
            int tabX = x + NOTCH_X_OFFSET;
            int tabY = bodyY + headerH;
            rc.fillRect(tabX, tabY, NOTCH_WIDTH, NOTCH_DEPTH - 1, fillArgb);
            rc.fillRect(tabX + 1, tabY + NOTCH_DEPTH - 1, NOTCH_WIDTH - 2, 1, capBorder);
        }
    }

    public static void fillStackBlock(
            IRenderContext rc,
            int x,
            int y,
            int w,
            int h,
            int fillArgb,
            boolean hasTopNotch,
            boolean hasBottomTab
    ) {
        int border = darken(fillArgb, 0.30f);
        int highlight = brighten(fillArgb, 0.16f);
        int notchDepth = (hasTopNotch && h > 8 && w >= NOTCH_X_OFFSET + NOTCH_WIDTH + 6) ? NOTCH_DEPTH : 0;

        if (notchDepth > 0) {
            int nx = x + NOTCH_X_OFFSET;
            int rightStart = nx + NOTCH_WIDTH;
            int rightW = (x + w) - rightStart;
            rc.fillRect(x, y, NOTCH_X_OFFSET, notchDepth, fillArgb);
            if (rightW > 0) {
                rc.fillRect(rightStart, y, rightW, notchDepth, fillArgb);
            }
            rc.fillRect(x, y, NOTCH_X_OFFSET, 1, highlight);
            if (rightW > 0) {
                rc.fillRect(rightStart, y, rightW, 1, highlight);
            }
            rc.fillRect(nx, y + notchDepth - 1, NOTCH_WIDTH, 1, border);
            rc.fillRect(x, y + notchDepth, w, h - notchDepth, fillArgb);
        } else {
            rc.fillRect(x, y, w, h, fillArgb);
            rc.fillRect(x, y, w, 1, highlight);
        }

        rc.fillRect(x, y, 1, h, border);
        rc.fillRect(x + w - 1, y, 1, h, border);
        rc.fillRect(x, y + h - 1, w, 1, border);

        if (hasBottomTab && w >= NOTCH_X_OFFSET + NOTCH_WIDTH + 6) {
            int tabX = x + NOTCH_X_OFFSET;
            int tabY = y + h;
            rc.fillRect(tabX, tabY, NOTCH_WIDTH, NOTCH_DEPTH - 1, fillArgb);
            rc.fillRect(tabX + 1, tabY + NOTCH_DEPTH - 1, NOTCH_WIDTH - 2, 1, border);
        }
    }

    public static void fillSlotShape(
            IRenderContext rc,
            ParamSlot.SlotShape shape,
            int x,
            int y,
            int w,
            int h,
            int fillArgb,
            int borderArgb
    ) {
        if (shape == ParamSlot.SlotShape.DIAMOND) {
            fillDiamond(rc, x, y, w, h, fillArgb, borderArgb);
        } else if (shape == ParamSlot.SlotShape.CAPSULE) {
            fillCapsule(rc, x, y, w, h, fillArgb, borderArgb);
        } else {
            rc.fillRect(x, y, w, h, fillArgb);
            if (borderArgb != 0) {
                rc.drawBorder(x, y, w, h, borderArgb, 1);
            }
        }
    }

    public static void fillCapsule(
            IRenderContext rc,
            int x,
            int y,
            int w,
            int h,
            int fillArgb,
            int borderArgb
    ) {
        if (w <= 2 || h <= 2) {
            rc.fillRect(x, y, Math.max(1, w), Math.max(1, h), fillArgb);
            return;
        }
        int r = Math.min(h / 2, Math.max(2, w / 3));
        int[] insets = new int[h];
        for (int ry = 0; ry < h; ry++) {
            int dy = 0;
            if (ry < r) {
                dy = r - ry;
            } else if (ry >= h - r) {
                dy = ry - (h - 1 - r);
            }
            int inset = dy <= 0 ? 0 : r - (int) Math.floor(Math.sqrt(Math.max(0, r * r - dy * dy)) + 0.35);
            insets[ry] = Math.max(0, Math.min(inset, (w - 2) / 2));
        }
        fillSymmetricalShape(rc, x, y, w, h, insets, fillArgb, borderArgb, (fillArgb >>> 24) == 0 ? 0 : brighten(fillArgb, 0.14f));
    }

    public static void drawSlotOutline(
            IRenderContext rc,
            ParamSlot.SlotShape shape,
            int x,
            int y,
            int w,
            int h,
            int borderArgb,
            int thickness
    ) {
        if (thickness <= 1) {
            fillSlotShape(rc, shape, x, y, w, h, 0, borderArgb);
            return;
        }
        fillSlotShape(rc, shape, x, y, w, h, 0, borderArgb);
        fillSlotShape(rc, shape, x - 1, y - 1, w + 2, h + 2, 0, borderArgb);
    }

    public static int[] computeDiamondInsets(int w, int h) {
        int[] insets = new int[Math.max(1, h)];
        int chamfer = Math.max(2, Math.min((h - 2) / 2, (h + 1) / 3));
        int maxInset = Math.max(0, Math.min(chamfer, (w - 4) / 2));
        for (int ry = 0; ry < h; ry++) {
            int dist = 0;
            if (ry < maxInset) {
                dist = maxInset - ry;
            } else if (ry >= h - maxInset) {
                dist = ry - (h - 1 - maxInset);
            }
            insets[ry] = dist;
        }
        return insets;
    }

    public static void fillDiamond(
            IRenderContext rc,
            int x,
            int y,
            int w,
            int h,
            int fillArgb,
            int borderArgb
    ) {
        if (w <= 2 || h <= 2) {
            rc.fillRect(x, y, Math.max(1, w), Math.max(1, h), fillArgb);
            return;
        }
        int[] insets = computeDiamondInsets(w, h);
        fillSymmetricalShape(rc, x, y, w, h, insets, fillArgb, borderArgb, (fillArgb >>> 24) == 0 ? 0 : brighten(fillArgb, 0.14f));
    }

    private static void fillSymmetricalShape(
            IRenderContext rc,
            int x,
            int y,
            int w,
            int h,
            int[] insets,
            int fillArgb,
            int borderArgb,
            int topHighlightArgb
    ) {
        int fillAlpha = (fillArgb >>> 24) & 0xFF;
        boolean hasBorder = (borderArgb >>> 24) != 0;
        boolean hasFill = fillAlpha != 0;

        int[] ilx = new int[h];
        int[] irx = new int[h];
        for (int ry = 1; ry < h - 1; ry++) {
            int innerInset = Math.max(insets[ry] + 1, Math.max(insets[ry - 1], insets[ry + 1]));
            ilx[ry] = x + innerInset;
            irx[ry] = x + w - innerInset;
        }

        // Fill pass using full top-to-mirror-bottom vertical slabs so fractional GPU scales never leak scanlines
        if (hasFill && h > 2) {
            int midLow = (h - 1) / 2;
            if (fillAlpha == 0xFF) {
                for (int ry = 1; ry <= midLow; ry++) {
                    int slabW = irx[ry] - ilx[ry];
                    if (slabW > 0) {
                        int yTop = y + ry;
                        int yBot = y + h - ry;
                        rc.fillRect(ilx[ry], yTop, slabW, Math.max(1, yBot - yTop), fillArgb);
                    }
                }
            } else {
                int prevIlx = ilx[1];
                int prevIrx = irx[1];
                if (prevIrx > prevIlx) {
                    rc.fillRect(prevIlx, y + 1, prevIrx - prevIlx, h - 2, fillArgb);
                }
                for (int ry = 2; ry <= midLow; ry++) {
                    int yTop = y + ry;
                    int rectH = Math.max(1, (y + h - ry) - yTop);
                    if (irx[ry] <= ilx[ry]) {
                        continue;
                    }
                    if (prevIrx <= prevIlx) {
                        rc.fillRect(ilx[ry], yTop, irx[ry] - ilx[ry], rectH, fillArgb);
                        prevIlx = ilx[ry];
                        prevIrx = irx[ry];
                    } else {
                        if (ilx[ry] < prevIlx) {
                            rc.fillRect(ilx[ry], yTop, Math.min(prevIlx, irx[ry]) - ilx[ry], rectH, fillArgb);
                            prevIlx = ilx[ry];
                        }
                        if (irx[ry] > prevIrx) {
                            int startX = Math.max(prevIrx, ilx[ry]);
                            rc.fillRect(startX, yTop, irx[ry] - startX, rectH, fillArgb);
                            prevIrx = irx[ry];
                        }
                    }
                }
            }
            if ((topHighlightArgb >>> 24) != 0 && irx[1] > ilx[1]) {
                rc.fillRect(ilx[1], y + 1, irx[1] - ilx[1], 1, topHighlightArgb);
            }
        }

        // Border pass: top/bottom caps + vertical run-merged left & right walls
        if (hasBorder) {
            int topInset = insets[0];
            rc.fillRect(x + topInset, y, Math.max(1, w - topInset * 2), 1, borderArgb);
            if (h > 1) {
                int botInset = insets[h - 1];
                rc.fillRect(x + botInset, y + h - 1, Math.max(1, w - botInset * 2), 1, borderArgb);
            }

            int runStartY = -1;
            int runLx = 0;
            int runLw = 0;
            int rStartY = -1;
            int rRx = 0;
            int rRw = 0;

            for (int ry = 1; ry < h - 1; ry++) {
                int inset = insets[ry];
                int lx = x + inset;
                int lw = Math.max(1, w - inset * 2);
                int rx = lx + lw;

                if (ilx[ry] >= irx[ry]) {
                    if (runStartY >= 0) {
                        rc.fillRect(runLx, y + runStartY, runLw, ry - runStartY, borderArgb);
                        runStartY = -1;
                    }
                    if (rStartY >= 0) {
                        rc.fillRect(rRx, y + rStartY, rRw, ry - rStartY, borderArgb);
                        rStartY = -1;
                    }
                    rc.fillRect(lx, y + ry, lw, 1, borderArgb);
                    continue;
                }

                int leftW = ilx[ry] - lx;
                if (leftW > 0) {
                    if (runStartY >= 0 && runLx == lx && runLw == leftW) {
                        // extend vertical run
                    } else {
                        if (runStartY >= 0) {
                            rc.fillRect(runLx, y + runStartY, runLw, ry - runStartY, borderArgb);
                        }
                        runStartY = ry;
                        runLx = lx;
                        runLw = leftW;
                    }
                } else if (runStartY >= 0) {
                    rc.fillRect(runLx, y + runStartY, runLw, ry - runStartY, borderArgb);
                    runStartY = -1;
                }

                int rightX = irx[ry];
                int rightW = rx - rightX;
                if (rightW > 0) {
                    if (rStartY >= 0 && rRx == rightX && rRw == rightW) {
                        // extend vertical run
                    } else {
                        if (rStartY >= 0) {
                            rc.fillRect(rRx, y + rStartY, rRw, ry - rStartY, borderArgb);
                        }
                        rStartY = ry;
                        rRx = rightX;
                        rRw = rightW;
                    }
                } else if (rStartY >= 0) {
                    rc.fillRect(rRx, y + rStartY, rRw, ry - rStartY, borderArgb);
                    rStartY = -1;
                }
            }
            if (runStartY >= 0) {
                rc.fillRect(runLx, y + runStartY, runLw, (h - 1) - runStartY, borderArgb);
            }
            if (rStartY >= 0) {
                rc.fillRect(rRx, y + rStartY, rRw, (h - 1) - rStartY, borderArgb);
            }
        }
    }

    public static void drawTactileButton(
            IRenderContext rc,
            int x,
            int y,
            int w,
            int h,
            String label,
            int baseColor,
            int textColor,
            boolean pressed,
            boolean active
    ) {
        int fill = pressed ? darken(baseColor, 0.16f) : (active ? brighten(baseColor, 0.08f) : baseColor);
        int topBevel = pressed ? darken(baseColor, 0.36f) : brighten(baseColor, 0.24f);
        int bottomBevel = pressed ? brighten(baseColor, 0.14f) : darken(baseColor, 0.36f);
        int outerBorder = darken(baseColor, 0.48f);

        rc.fillRect(x, y, w, h, fill);
        rc.drawBorder(x, y, w, h, outerBorder, 1);
        if (w > 4 && h > 4) {
            rc.fillRect(x + 1, y + 1, w - 2, 1, topBevel);
            rc.fillRect(x + 1, y + 1, 1, h - 2, topBevel);
            rc.fillRect(x + 1, y + h - 2, w - 2, 1, bottomBevel);
            rc.fillRect(x + w - 2, y + 1, 1, h - 2, bottomBevel);
        }

        String text = label == null ? "" : label;
        int tw = rc.measureTextWidth(text);
        int tx = x + Math.max(3, (w - tw) / 2);
        int ty = centerTextY(y, h, rc) + (pressed ? 1 : 0);
        rc.drawText(text, tx, ty, textColor, false);
    }

    /**
     * Vertically centers Minecraft bitmap text inside a container using visible glyph height
     * (~2px shorter than line-advance fontHeight) so glyphs sit optically centered without floating high.
     */
    public static int centerTextY(int boxY, int boxH, IRenderContext rc) {
        int fontH = rc == null ? 9 : Math.max(7, rc.getFontHeight());
        int visualH = Math.max(7, fontH - 2);
        return boxY + (boxH - visualH) / 2;
    }

    public static int brighten(int argb, float amount) {
        int a = (argb >>> 24) & 0xFF;
        int r = (argb >>> 16) & 0xFF;
        int g = (argb >>> 8) & 0xFF;
        int b = argb & 0xFF;
        r = Math.min(255, Math.round(r + (255 - r) * amount));
        g = Math.min(255, Math.round(g + (255 - g) * amount));
        b = Math.min(255, Math.round(b + (255 - b) * amount));
        return (a << 24) | (r << 16) | (g << 8) | b;
    }

    public static int darken(int argb, float amount) {
        int a = (argb >>> 24) & 0xFF;
        int r = (argb >>> 16) & 0xFF;
        int g = (argb >>> 8) & 0xFF;
        int b = argb & 0xFF;
        r = Math.max(0, Math.round(r * (1.0f - amount)));
        g = Math.max(0, Math.round(g * (1.0f - amount)));
        b = Math.max(0, Math.round(b * (1.0f - amount)));
        return (a << 24) | (r << 16) | (g << 8) | b;
    }

    public static int scaleAlpha(int argb, float factor) {
        int a = Math.max(0, Math.min(255, Math.round(((argb >>> 24) & 0xFF) * factor)));
        return (a << 24) | (argb & 0x00FFFFFF);
    }
}
