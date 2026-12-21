package com.porcupinestudios.ringbearer.api.map.ink;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.LongFunction;
import net.minecraft.resources.ResourceLocation;

/**
 * One region's columns with a {@link #PAD}-block border from its neighbours, copied so a tile can be shaded off the
 * main thread (slopes need the next column, cast shadows up to 32 blocks). Columns nobody has seen have height
 * {@link MapRegion#UNKNOWN}. Biomes are indices into {@link #biomes}, shared by every region in the window.
 */
public final class TileWindow {
    public static final int PAD = 32;
    public static final int SIDE = MapRegion.SIZE + 2 * PAD;

    public final int rx;
    public final int rz;
    public final short[] height = new short[SIDE * SIDE];
    public final int[] color = new int[SIDE * SIDE];
    public final byte[] water = new byte[SIDE * SIDE];
    public final short[] biome = new short[SIDE * SIDE];
    /** Which of the centre region's chunks are explored (bit = lcz * 32 + lcx). */
    public final long[] explored;
    public final List<ResourceLocation> biomes = new ArrayList<>();

    private TileWindow(int rx, int rz, long[] explored) {
        this.rx = rx;
        this.rz = rz;
        this.explored = explored;
        Arrays.fill(height, MapRegion.UNKNOWN);
        Arrays.fill(biome, (short) -1);
    }

    /** Copies the region and the borders of whichever neighbours {@code regions} has (by {@link MapRegion#key}). */
    public static TileWindow of(MapRegion centre, LongFunction<MapRegion> regions) {
        TileWindow w = new TileWindow(centre.rx, centre.rz, centre.explored.clone());
        Map<ResourceLocation, Short> index = new HashMap<>();
        for (int dz = -1; dz <= 1; dz++) {
            for (int dx = -1; dx <= 1; dx++) {
                MapRegion r = dx == 0 && dz == 0 ? centre : regions.apply(MapRegion.key(centre.rx + dx, centre.rz + dz));
                if (r != null) {
                    w.copy(r, dx, dz, index);
                }
            }
        }
        return w;
    }

    private void copy(MapRegion r, int dx, int dz, Map<ResourceLocation, Short> index) {
        short[] remap = new short[r.biomes().size()];
        for (int i = 0; i < remap.length; i++) {
            ResourceLocation id = r.biomes().get(i);
            Short s = index.get(id);
            if (s == null) {
                s = (short) biomes.size();
                biomes.add(id);
                index.put(id, s);
            }
            remap[i] = s;
        }
        // window x range covered by this region, in window coordinates
        int ox = PAD + dx * MapRegion.SIZE;
        int oz = PAD + dz * MapRegion.SIZE;
        int x0 = Math.max(0, ox);
        int x1 = Math.min(SIDE, ox + MapRegion.SIZE);
        int z0 = Math.max(0, oz);
        int z1 = Math.min(SIDE, oz + MapRegion.SIZE);
        for (int z = z0; z < z1; z++) {
            int src = (z - oz) << MapRegion.SHIFT;
            int dst = z * SIDE;
            for (int x = x0; x < x1; x++) {
                int s = src + x - ox;
                int d = dst + x;
                height[d] = r.height[s];
                color[d] = r.color[s];
                water[d] = r.water[s];
                short b = r.biome[s];
                biome[d] = b < 0 || b >= remap.length ? -1 : remap[b];
            }
        }
    }

    public boolean explored(int lcx, int lcz) {
        int bit = lcz * MapRegion.CHUNKS + lcx;
        return (explored[bit >> 6] >>> (bit & 63) & 1) != 0;
    }
}
