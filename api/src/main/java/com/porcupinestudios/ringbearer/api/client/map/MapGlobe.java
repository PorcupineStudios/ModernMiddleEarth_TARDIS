package com.porcupinestudios.ringbearer.api.client.map;

import java.util.Optional;
import net.minecraft.resources.ResourceLocation;

/**
 * A dimension that is a planet: its surface rectangle in blocks goes once round in x (west edge longitude -180) and
 * from pole to pole in z (north at {@code minZ}), as the TARDIS mod's planets and Roshar are. The map shows it as a
 * turning globe when zoomed out past the flat map. {@code texture} is the picture wrapped round it (equirectangular,
 * the whole surface); none: the dimension's painted map if it covers the surface, else plain paper with a graticule.
 */
public record MapGlobe(double minX, double minZ, double width, double height, Optional<ResourceLocation> texture) {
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
        return new MapGlobe(minX, minZ, width, height, Optional.ofNullable(tex));
    }
}
