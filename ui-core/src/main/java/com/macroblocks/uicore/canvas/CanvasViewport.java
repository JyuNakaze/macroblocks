package com.macroblocks.uicore.canvas;

/**
 * Tracks canvas pan offset and zoom scale with screen<->world coordinate transforms.
 */
public final class CanvasViewport {
    public static final float MIN_ZOOM = 0.15f;
    public static final float MAX_ZOOM = 3.00f;

    private double panX = 0.0;
    private double panY = 0.0;
    private float zoom = 1.0f;

    public double screenToWorldX(double screenX, int canvasLeft) {
        return (screenX - canvasLeft - panX) / zoom;
    }

    public double screenToWorldY(double screenY, int canvasTop) {
        return (screenY - canvasTop - panY) / zoom;
    }

    public double worldToScreenX(double worldX, int canvasLeft) {
        return canvasLeft + panX + worldX * zoom;
    }

    public double worldToScreenY(double worldY, int canvasTop) {
        return canvasTop + panY + worldY * zoom;
    }

    public void panByScreenDelta(double dx, double dy) {
        this.panX += dx;
        this.panY += dy;
    }

    public void zoomAtScreenPoint(double screenX, double screenY, int canvasLeft, int canvasTop, double scrollDelta) {
        if (scrollDelta == 0.0) {
            return;
        }
        float factor = scrollDelta > 0.0 ? 1.15f : (1.0f / 1.15f);
        zoomByFactorAtScreenPoint(factor, screenX, screenY, canvasLeft, canvasTop);
    }

    public void zoomByFactorAtScreenPoint(float factor, double screenX, double screenY, int canvasLeft, int canvasTop) {
        double worldBeforeX = screenToWorldX(screenX, canvasLeft);
        double worldBeforeY = screenToWorldY(screenY, canvasTop);

        float nextZoom = Math.max(MIN_ZOOM, Math.min(MAX_ZOOM, zoom * factor));
        this.zoom = nextZoom;

        this.panX = (screenX - canvasLeft) - worldBeforeX * zoom;
        this.panY = (screenY - canvasTop) - worldBeforeY * zoom;
    }

    public void zoomByFactorAtCenter(float factor, int canvasLeft, int canvasTop, int canvasW, int canvasH) {
        zoomByFactorAtScreenPoint(factor, canvasLeft + canvasW / 2.0, canvasTop + canvasH / 2.0, canvasLeft, canvasTop);
    }

    public void fitBounds(int minX, int minY, int maxX, int maxY, int canvasW, int canvasH) {
        int contentW = Math.max(1, maxX - minX);
        int contentH = Math.max(1, maxY - minY);
        int margin = 40;
        int availW = Math.max(40, canvasW - margin * 2);
        int availH = Math.max(40, canvasH - margin * 2);

        float fitZoom = Math.min((float) availW / contentW, (float) availH / contentH);
        this.zoom = Math.max(MIN_ZOOM, Math.min(1.25f, fitZoom));

        double centerWorldX = (minX + maxX) / 2.0;
        double centerWorldY = (minY + maxY) / 2.0;
        this.panX = canvasW / 2.0 - centerWorldX * this.zoom;
        this.panY = canvasH / 2.0 - centerWorldY * this.zoom;
    }

    public void reset() {
        this.panX = 0.0;
        this.panY = 0.0;
        this.zoom = 1.0f;
    }

    public double getPanX() {
        return panX;
    }

    public void setPanX(double panX) {
        this.panX = panX;
    }

    public double getPanY() {
        return panY;
    }

    public void setPanY(double panY) {
        this.panY = panY;
    }

    public float getZoom() {
        return zoom;
    }

    public void setZoom(float zoom) {
        this.zoom = Math.max(MIN_ZOOM, Math.min(MAX_ZOOM, zoom));
    }
}
