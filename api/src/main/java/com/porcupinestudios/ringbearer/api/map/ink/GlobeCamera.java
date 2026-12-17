package com.porcupinestudios.ringbearer.api.map.ink;

/**
 * Looking at a globe from far off (an orthographic view): which longitude and latitude face the viewer, and how big the
 * globe is on screen. Longitude and latitude follow the TARDIS mod's planets ({@code Planet}): x goes once round
 * (east +), north up; the outward direction is (cos lat sin lon, sin lat, cos lat cos lon). Pure, so it is tested
 * without the game.
 */
public final class GlobeCamera {
    /** The longitude and latitude at the middle of the disc, radians. */
    public double lon;
    public double lat;
    /** Screen pixels from the globe's centre to its rim. */
    public double radius;
    public double centerX;
    public double centerY;

    public GlobeCamera(double lon, double lat, double radius) {
        this.lon = lon;
        this.lat = clampLat(lat);
        this.radius = radius;
    }

    public static double clampLat(double lat) {
        return Math.max(-Math.PI / 2 * 0.98, Math.min(Math.PI / 2 * 0.98, lat));
    }

    /**
     * Where a point of the globe shows: screen x, y and its depth towards the viewer (above 0 on the near side, the rim
     * at 0, the far side below).
     */
    public double[] project(double pointLon, double pointLat) {
        // the point's direction, turned so the camera's longitude faces +z, then tipped by its latitude
        double cl = Math.cos(pointLat);
        double x = cl * Math.sin(pointLon - lon);
        double y = Math.sin(pointLat);
        double z = cl * Math.cos(pointLon - lon);
        double sin = Math.sin(lat);
        double cos = Math.cos(lat);
        double y2 = y * cos - z * sin;
        double z2 = y * sin + z * cos;
        return new double[] {centerX + x * radius, centerY - y2 * radius, z2};
    }

    /** The longitude and latitude under a screen point, or null off the globe. */
    public double[] unproject(double sx, double sy) {
        double x = (sx - centerX) / radius;
        double y2 = (centerY - sy) / radius;
        double r2 = x * x + y2 * y2;
        if (r2 > 1) {
            return null;
        }
        double z2 = Math.sqrt(1 - r2);
        double sin = Math.sin(lat);
        double cos = Math.cos(lat);
        double y = y2 * cos + z2 * sin;
        double z = -y2 * sin + z2 * cos;
        double pointLat = Math.asin(Math.max(-1, Math.min(1, y)));
        double pointLon = lon + Math.atan2(x, z);
        return new double[] {wrap(pointLon), pointLat};
    }

    /** Turns the globe by a screen drag. */
    public void drag(double dx, double dy) {
        lon = wrap(lon - dx / radius);
        lat = clampLat(lat + dy / radius);
    }

    public static double wrap(double lon) {
        double t = (lon + Math.PI) % (2 * Math.PI);
        if (t < 0) {
            t += 2 * Math.PI;
        }
        return t - Math.PI;
    }
}
