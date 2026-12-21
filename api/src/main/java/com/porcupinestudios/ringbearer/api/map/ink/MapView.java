package com.porcupinestudios.ringbearer.api.map.ink;

/**
 * The map's camera: the block at the middle of the window, and the zoom as a power of two (screen pixels per block =
 * 2^zoom, so 3 is 8 pixels a block and -9 a whole continent). Converts between blocks and the screen. Pure.
 */
public final class MapView {
    public double centerX;
    public double centerZ;
    private double zoom;
    public final double minZoom;
    public final double maxZoom;
    /** The window on screen. */
    public float left;
    public float top;
    public float right;
    public float bottom;

    public MapView(double minZoom, double maxZoom, double zoom) {
        this.minZoom = minZoom;
        this.maxZoom = maxZoom;
        this.zoom = clampZoom(zoom);
    }

    public double zoom() {
        return zoom;
    }

    public void zoom(double z) {
        this.zoom = clampZoom(z);
    }

    private double clampZoom(double z) {
        return Math.max(minZoom, Math.min(maxZoom, z));
    }

    /** Screen pixels per block. */
    public double scale() {
        return Math.pow(2, zoom);
    }

    public void window(float left, float top, float right, float bottom) {
        this.left = left;
        this.top = top;
        this.right = right;
        this.bottom = bottom;
    }

    public float midX() {
        return (left + right) / 2;
    }

    public float midY() {
        return (top + bottom) / 2;
    }

    public double screenX(double blockX) {
        return midX() + (blockX - centerX) * scale();
    }

    public double screenY(double blockZ) {
        return midY() + (blockZ - centerZ) * scale();
    }

    public double blockX(double screenX) {
        return centerX + (screenX - midX()) / scale();
    }

    public double blockZ(double screenY) {
        return centerZ + (screenY - midY()) / scale();
    }

    /** The blocks the window shows: west, north, east, south. */
    public double[] bounds() {
        return new double[] {blockX(left), blockZ(top), blockX(right), blockZ(bottom)};
    }

    /** Zooms by {@code by} powers of two, keeping the block under the screen point where it is. */
    public void zoomAt(double by, double screenX, double screenY) {
        double bx = blockX(screenX);
        double bz = blockZ(screenY);
        zoom(zoom + by);
        centerX = bx - (screenX - midX()) / scale();
        centerZ = bz - (screenY - midY()) / scale();
    }

    public boolean inside(double sx, double sy) {
        return sx >= left && sx < right && sy >= top && sy < bottom;
    }
}
