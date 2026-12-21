package com.porcupinestudios.ringbearer.api.client.map;

import java.util.Optional;
import net.minecraft.resources.ResourceLocation;

/**
 * A dimension that is a planet, shown as a turning globe when zoomed out past the flat map. By default its surface is
 * a rectangle of blocks that goes once round in x (west edge longitude -180) and from pole to pole in z (north at
 * {@code minZ}), as the TARDIS mod's planets are. A world laid out another way (Roshar as a cube-sphere) passes a
 * {@link Projection}; the map then only ever goes through {@link #lonLat} and {@link #block}. {@code texture} is the
 * picture wrapped round it (equirectangular, the whole surface); none: the dimension's painted map, else plain paper.
 */
public record MapGlobe(double minX, double minZ, double width, double height, Optional<ResourceLocation> texture,
        Optional<Projection> projection) {
    /** How blocks and longitude/latitude (radians) map to each other on a surface that isn't a plain rectangle. */
    public interface Projection {
        /** Longitude (-pi..pi, east positive) and latitude (pi/2 north) of a block position. */
        double[] lonLat(double x, double z);

        /** The block x, z at a longitude and latitude. */
        double[] block(double lon, double lat);
    }

    public MapGlobe(double minX, double minZ, double width, double height, Optional<ResourceLocation> texture) {
        this(minX, minZ, width, height, texture, Optional.empty());
    }

    /** A globe of any layout, by its projection; the rectangle numbers are unused. */
    public static MapGlobe of(Projection projection, Optional<ResourceLocation> texture) {
        return new MapGlobe(0, 0, 1, 1, texture, Optional.of(projection));
    }

    /** Longitude and latitude of a block position, in radians. */
    public double[] lonLat(double x, double z) {
        if (projection.isPresent()) {
            return projection.get().lonLat(x, z);
        }
        return new double[] {lon(x), lat(z)};
    }

    /** The block x, z at a longitude and latitude (radians). */
    public double[] block(double lon, double lat) {
        if (projection.isPresent()) {
            return projection.get().block(lon, lat);
        }
        return new double[] {x(lon), z(lat)};
    }

    // the rectangle's own sums; with a projection use lonLat and block instead

    public double lon(double x) {
        return (x - minX) / width * 2 * Math.PI - Math.PI;
    }

    public double lat(double z) {
        return Math.PI / 2 - (z - minZ) / height * Math.PI;
    }

    public double x(double lon) {
        return minX + (lon + Math.PI) / (2 * Math.PI) * width;
    }

    public double z(double lat) {
        return minZ + (Math.PI / 2 - lat) / Math.PI * height;
    }

    /** A copy with a picture. */
    public MapGlobe withTexture(ResourceLocation tex) {
        return new MapGlobe(minX, minZ, width, height, Optional.ofNullable(tex), projection);
    }
}
