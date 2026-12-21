package com.porcupinestudios.ringbearer.api.client.map;

import com.mojang.blaze3d.platform.NativeImage;
import com.porcupinestudios.ringbearer.api.RingBearerApi;
import com.porcupinestudios.ringbearer.api.map.ink.InkStyle;
import com.porcupinestudios.ringbearer.api.map.ink.MapRegion;
import com.porcupinestudios.ringbearer.api.map.ink.TileShader;
import com.porcupinestudios.ringbearer.api.map.ink.TileWindow;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.client.Minecraft;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.client.renderer.texture.DynamicTexture;

/**
 * The drawn tiles: one texture per region in the chosen style, at full detail (a pixel a block) and an eighth size
 * for far zooms. Shading runs on the map's worker ({@link TileShader}); the texture is made on the main thread. A
 * tile is redrawn when its region changed (at most every {@link #REDRAW_NANOS}), when a neighbour loads, or when the
 * style changes. Client side.
 */
public final class MapTiles {
    public static final int SMALL = 8;
    private static final long REDRAW_NANOS = 1_500_000_000L;
    private static final int MAX_JOBS = 2;

    /** A tile's textures and what they were drawn from. */
    public static final class Tile {
        final ResourceKey<Level> dim;
        final int rx;
        final int rz;
        ResourceLocation full;
        ResourceLocation small;
        int changes = -1;
        int generation = -1;
        ResourceLocation style;
        ResourceLocation mask;
        int maskChanges = -1;
        int maskColor;
        boolean building;
        boolean neighbourChanged;
        long drawnAt;
        long usedAt;

        Tile(ResourceKey<Level> dim, int rx, int rz) {
            this.dim = dim;
            this.rx = rx;
            this.rz = rz;
        }

        /** The texture for this zoom, or null while none is drawn yet. */
        public ResourceLocation texture(boolean small) {
            usedAt = System.nanoTime();
            return small ? this.small : full;
        }
    }

    private static final Map<String, Tile> TILES = new HashMap<>();
    private static int jobs;
    private static int serial;

    private MapTiles() {}

    private static String key(ResourceKey<Level> dim, int rx, int rz) {
        return dim.location() + "|" + rx + "|" + rz;
    }

    /** The tile for a loaded region, asking for a (re)draw if it's out of date. */
    public static Tile get(ResourceKey<Level> dim, MapRegion region, ResourceLocation style, boolean wantFull,
            MapStore.Dim store) {
        Tile t = TILES.computeIfAbsent(key(dim, region.rx, region.rz), k -> new Tile(dim, region.rx, region.rz));
        t.usedAt = System.nanoTime();
        boolean stale = t.changes != region.changes() || t.generation != MapStyles.generation()
                || !style.equals(t.style) || t.neighbourChanged || wantFull && t.full == null;
        boolean due = t.full == null && t.small == null || System.nanoTime() - t.drawnAt > REDRAW_NANOS
                || !style.equals(t.style) || t.generation != MapStyles.generation();
        if (stale && due && !t.building && jobs < MAX_JOBS && region.anyExplored()) {
            build(t, region, style, wantFull, store);
        }
        return t;
    }

    private static void build(Tile t, MapRegion region, ResourceLocation styleId, boolean full, MapStore.Dim store) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            return;
        }
        InkStyle style = MapStyles.get(styleId);
        TileWindow window = TileWindow.of(region, store::peek);
        TileShader.Biomes biomes = biomes(window.biomes, style, mc.level.registryAccess().registryOrThrow(Registries.BIOME));
        int changes = region.changes();
        int generation = MapStyles.generation();
        t.building = true;
        t.neighbourChanged = false;
        jobs++;
        MapStore.work(() -> {
            int[] px = null;
            int[] small = null;
            try {
                px = TileShader.shade(window, style, biomes);
                small = TileShader.shrink(px, SMALL);
            } catch (RuntimeException e) {
                RingBearerApi.LOG.warn("Could not draw map tile {} {}", t.rx, t.rz, e);
            }
            int[] fpx = px;
            int[] spx = small;
            MapStore.onMain(() -> {
                jobs--;
                t.building = false;
                if (fpx == null) {
                    return;
                }
                t.full = upload(t.full, "f", t, fpx, MapRegion.SIZE, full || t.full != null);
                t.small = upload(t.small, "s", t, spx, MapRegion.SIZE / SMALL, true);
                t.changes = changes;
                t.generation = generation;
                t.style = styleId;
                t.drawnAt = System.nanoTime();
                trim();
            });
        });
    }

    private static ResourceLocation upload(ResourceLocation id, String kind, Tile t, int[] argb, int side, boolean wanted) {
        if (!wanted) {
            return id;
        }
        Minecraft mc = Minecraft.getInstance();
        NativeImage img = new NativeImage(side, side, false);
        for (int z = 0; z < side; z++) {
            for (int x = 0; x < side; x++) {
                int c = argb[z * side + x];
                img.setPixelRGBA(x, z, c & 0xFF00FF00 | (c & 0xFF) << 16 | (c >> 16) & 0xFF);
            }
        }
        if (id != null && mc.getTextureManager().getTexture(id, null) instanceof DynamicTexture d) {
            d.setPixels(img);
            d.upload();
            return id;
        }
        ResourceLocation nid = RingBearerApi.id("map_tile/" + kind + (serial++));
        DynamicTexture tex = new DynamicTexture(img);
        tex.setFilter(false, false);
        mc.getTextureManager().register(nid, tex);
        return nid;
    }

    /** The full fog over a region's unexplored chunks: a 32 x 32 texture, fog where nobody has been, clear elsewhere. */
    public static ResourceLocation mask(ResourceKey<Level> dim, MapRegion region, int fog) {
        Tile t = TILES.computeIfAbsent(key(dim, region.rx, region.rz), k -> new Tile(dim, region.rx, region.rz));
        if (t.mask == null || t.maskChanges != region.changes() || t.maskColor != fog) {
            int n = MapRegion.CHUNKS;
            int[] px = new int[n * n];
            for (int z = 0; z < n; z++) {
                for (int x = 0; x < n; x++) {
                    px[z * n + x] = region.explored(x, z) ? 0 : fog | 0xFF000000;
                }
            }
            t.mask = upload(t.mask, "m", t, px, n, true);
            t.maskChanges = region.changes();
            t.maskColor = fog;
        }
        return t.mask;
    }

    /** Frees the least used full-detail textures beyond the configured count (small ones are cheap). */
    private static void trim() {
        List<Tile> withFull = new ArrayList<>();
        for (Tile t : TILES.values()) {
            if (t.full != null) {
                withFull.add(t);
            }
        }
        int keep = MapClientConfig.TILE_TEXTURES.get();
        if (withFull.size() <= keep) {
            return;
        }
        withFull.sort((a, b) -> Long.compare(a.usedAt, b.usedAt));
        for (int i = 0; i < withFull.size() - keep; i++) {
            Tile t = withFull.get(i);
            Minecraft.getInstance().getTextureManager().release(t.full);
            t.full = null;
        }
    }

    /** A region loaded next to these: their edges (slopes, shadows) can now be drawn right. */
    static void neighbourLoaded(ResourceKey<Level> dim, int rx, int rz) {
        for (int dz = -1; dz <= 1; dz++) {
            for (int dx = -1; dx <= 1; dx++) {
                Tile t = TILES.get(key(dim, rx + dx, rz + dz));
                if (t != null && (dx != 0 || dz != 0)) {
                    t.neighbourChanged = true;
                }
            }
        }
    }

    /** Frees every texture (leaving a world). */
    public static void clear() {
        Minecraft mc = Minecraft.getInstance();
        for (Tile t : TILES.values()) {
            if (t.full != null) {
                mc.getTextureManager().release(t.full);
            }
            if (t.small != null) {
                mc.getTextureManager().release(t.small);
            }
            if (t.mask != null) {
                mc.getTextureManager().release(t.mask);
            }
        }
        TILES.clear();
    }

    /** The water colour and the style's wash for each of a window's biomes. */
    static TileShader.Biomes biomes(List<ResourceLocation> ids, InkStyle style, Registry<Biome> registry) {
        int n = ids.size();
        int[] water = new int[n];
        int[] wash = new int[n];
        int[] mix = new int[n];
        for (int i = 0; i < n; i++) {
            Optional<Holder.Reference<Biome>> h = registry.getHolder(ResourceKey.create(Registries.BIOME, ids.get(i)));
            water[i] = 0xFF000000 | h.map(b -> b.value().getWaterColor()).orElse(0x3F76E4);
            for (Map.Entry<String, String> e : style.washes().entrySet()) {
                String k = e.getKey();
                boolean match;
                if (k.startsWith("#")) {
                    ResourceLocation tag = ResourceLocation.tryParse(k.substring(1));
                    match = tag != null && h.isPresent() && h.get().is(TagKey.create(Registries.BIOME, tag));
                } else {
                    match = k.equals(ids.get(i).toString());
                }
                if (match) {
                    Optional<int[]> w = InkStyle.wash(e.getValue());
                    if (w.isPresent()) {
                        wash[i] = w.get()[0];
                        mix[i] = w.get()[1];
                        break;
                    }
                }
            }
        }
        return new TileShader.Biomes(water, wash, mix);
    }
}
