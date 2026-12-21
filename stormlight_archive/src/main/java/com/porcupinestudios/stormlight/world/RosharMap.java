package com.porcupinestudios.stormlight.world;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.porcupinestudios.stormlight.StormlightArchive;
import java.awt.image.BufferedImage;
import java.awt.image.Raster;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import javax.imageio.ImageIO;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

/**
 * Roshar's map, bundled in {@code data/stormlight_archive/map/} (made by {@code stormlight_archive/tools/}): one biome
 * per map pixel and a ground height, in latitude and longitude. The world is the planet laid on a cube
 * ({@link RosharGlobe}, {@code cube} in {@code roshar_map.json}): a column's place on the planet, and so its map pixel,
 * comes from {@link #mapAt}; the other way is {@link #blockAt}. The equatorial row of faces repeats every
 * {@link #circumference()} blocks in x, so {@link WorldWrap} moves players across the seam without a visible join, and
 * moves them over the cube's edges that don't meet in the world.
 */
public final class RosharMap {
    public record Entry(ResourceLocation biome, double variation) {
    }

    private static volatile RosharMap instance;

    private final JsonObject json;
    private final int bpp;
    private final double originX;
    private final double originZ;
    private final int seaLevel;
    private final RosharGlobe globe;
    private final int width;
    private final int height;
    private final byte[] biomes;
    private final List<Entry> entries;
    private final int oceanIndex;
    /** The map index of the Shattered Plains biome (-1 if the map has none). */
    private final int plainsIndex;
    private final Map<ResourceLocation, Integer> indexById = new HashMap<>();
    private final int hw;
    private final int hh;
    private final float[] ground;
    private final float[] variation;
    private final SphereNoise noise;

    public static RosharMap get() {
        RosharMap m = instance;
        if (m == null) {
            synchronized (RosharMap.class) {
                if (instance == null) {
                    instance = load();
                }
                m = instance;
            }
        }
        return m;
    }

    static JsonObject readJson(String name) {
        try (InputStream in = open(name)) {
            return JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
        } catch (IOException e) {
            throw new IllegalStateException("Could not read the bundled map file " + name, e);
        }
    }

    static InputStream open(String name) throws IOException {
        InputStream in = RosharMap.class.getResourceAsStream("/data/" + StormlightArchive.MOD_ID + "/map/" + name);
        if (in == null) {
            throw new IOException("missing " + name);
        }
        return in;
    }

    static BufferedImage readImage(String name) {
        try (InputStream in = open(name)) {
            BufferedImage img = ImageIO.read(in);
            if (img == null) {
                throw new IOException("not an image: " + name);
            }
            return img;
        } catch (IOException e) {
            throw new IllegalStateException("Could not read the bundled map image " + name, e);
        }
    }

    private static RosharMap load() {
        long t = System.nanoTime();
        RosharMap m = new RosharMap(readJson("roshar_map.json"));
        StormlightArchive.LOG.info("Roshar map {}x{} loaded in {} ms ({} biomes, {} blocks round the world)",
                m.width, m.height, (System.nanoTime() - t) / 1_000_000, m.entries.size(), m.circumference());
        return m;
    }

    private RosharMap(JsonObject json) {
        this.json = json;
        this.bpp = json.get("blocks_per_pixel").getAsInt();
        JsonArray origin = json.getAsJsonArray("origin");
        this.originX = origin.get(0).getAsDouble();
        this.originZ = origin.get(1).getAsDouble();
        this.seaLevel = json.get("sea_level").getAsInt();
        JsonObject roshar = json.getAsJsonObject("roshar");

        List<Entry> list = new ArrayList<>();
        Map<Integer, Integer> byColour = new HashMap<>();
        int ocean = 0;
        for (JsonElement e : roshar.getAsJsonArray("legend")) {
            JsonObject o = e.getAsJsonObject();
            int colour = Integer.parseInt(o.get("color").getAsString().substring(1), 16);
            ResourceLocation id = ResourceLocation.parse(o.get("biome").getAsString());
            if (id.getPath().equals("ocean")) {
                ocean = list.size();
            }
            byColour.put(colour, list.size());
            list.add(new Entry(id, o.get("variation").getAsDouble()));
        }
        // biomes the map doesn't paint but systems on it place (the Shattered Plains' chasms and plateau kinds)
        int plains = -1;
        for (int i = 0; i < list.size(); i++) {
            if (list.get(i).biome().getPath().equals("shattered_plains")) {
                plains = i;
            }
        }
        if (json.has("shattered_plains")) {
            JsonObject sp = json.getAsJsonObject("shattered_plains");
            List<String> extra = new ArrayList<>();
            extra.add(sp.get("chasm_biome").getAsString());
            extra.add(sp.get("core_biome").getAsString());
            for (JsonElement e : sp.getAsJsonArray("kinds")) {
                extra.add(e.getAsJsonObject().get("biome").getAsString());
            }
            for (String id : extra) {
                ResourceLocation rl = ResourceLocation.parse(id);
                if (list.stream().noneMatch(en -> en.biome().equals(rl))) {
                    list.add(new Entry(rl, 1));
                }
            }
        }
        this.plainsIndex = plains;
        this.entries = List.copyOf(list);
        this.oceanIndex = ocean;
        for (int i = 0; i < entries.size(); i++) {
            indexById.put(entries.get(i).biome(), i);
        }

        BufferedImage img = readImage(roshar.get("biomes").getAsString());
        this.width = img.getWidth();
        this.height = img.getHeight();
        int[] rgb = img.getRGB(0, 0, width, height, null, 0, width);
        this.biomes = new byte[rgb.length];
        int unknown = 0;
        for (int i = 0; i < rgb.length; i++) {
            Integer idx = byColour.get(rgb[i] & 0xFFFFFF);
            if (idx == null) {
                unknown++;
                idx = ocean;
            }
            biomes[i] = (byte) (int) idx;
        }
        if (unknown > 0) {
            StormlightArchive.LOG.warn("Roshar map: {} pixels of colours not in the legend, read as ocean", unknown);
        }

        BufferedImage hImg = readImage(roshar.get("height").getAsString());
        this.hw = hImg.getWidth();
        this.hh = hImg.getHeight();
        double unitsPerBlock = roshar.get("height_units_per_block").getAsDouble();
        double offset = roshar.get("height_offset").getAsDouble();
        Raster raster = hImg.getRaster();
        this.ground = new float[hw * hh];
        for (int z = 0; z < hh; z++) {
            for (int x = 0; x < hw; x++) {
                ground[z * hw + x] = (float) (raster.getSample(x, z, 0) / unitsPerBlock + offset);
            }
        }
        // hilliness per biome, at the height grid's size, smoothed so borders between calm and rough land ease
        float[] raw = new float[hw * hh];
        for (int z = 0; z < hh; z++) {
            for (int x = 0; x < hw; x++) {
                int bx = Math.min(width - 1, x * width / hw);
                int bz = Math.min(height - 1, z * height / hh);
                raw[z * hw + x] = (float) entries.get(biomes[bz * width + bx] & 0xFF).variation();
            }
        }
        this.variation = boxBlur(raw, hw, hh, json.getAsJsonObject("noise").get("blend_pixels").getAsInt());
        JsonObject n = json.getAsJsonObject("noise");
        this.globe = new RosharGlobe(json.getAsJsonObject("cube").get("face0_lon_deg").getAsDouble(), circumference(),
                width, height, originX, originZ);
        this.noise = new SphereNoise(n.get("seed").getAsLong(), globe.radius(), n.get("scale_blocks").getAsDouble(),
                n.get("octaves").getAsInt());
    }

    /** Box blur that wraps in x and clamps in z (two passes of a running sum). */
    static float[] boxBlur(float[] src, int w, int h, int r) {
        if (r <= 0) {
            return src;
        }
        float[] tmp = new float[src.length];
        float[] out = new float[src.length];
        int n = 2 * r + 1;
        for (int z = 0; z < h; z++) {
            float sum = 0;
            for (int k = -r; k <= r; k++) {
                sum += src[z * w + Math.floorMod(k, w)];
            }
            for (int x = 0; x < w; x++) {
                tmp[z * w + x] = sum / n;
                sum += src[z * w + Math.floorMod(x + r + 1, w)] - src[z * w + Math.floorMod(x - r, w)];
            }
        }
        for (int x = 0; x < w; x++) {
            for (int z = 0; z < h; z++) {
                float sum = 0;
                for (int k = -r; k <= r; k++) {
                    sum += tmp[Mth.clamp(z + k, 0, h - 1) * w + x];
                }
                out[z * w + x] = sum / n;
            }
        }
        return out;
    }

    public JsonObject json() {
        return json;
    }

    public List<Entry> entries() {
        return entries;
    }

    public int oceanIndex() {
        return oceanIndex;
    }

    public int seaLevel() {
        return seaLevel;
    }

    public int blocksPerPixel() {
        return bpp;
    }

    public int width() {
        return width;
    }

    public int height() {
        return height;
    }

    /** Blocks once round the planet. */
    public int circumference() {
        return width * bpp;
    }

    /** Where the planet lies in the world: faces, seams, longitude and latitude of a column. */
    public RosharGlobe globe() {
        return globe;
    }

    /** World x where map x is 0: players who cross it, or its copy one circumference east, are moved round. */
    public double seamX() {
        return globe.seamX();
    }

    /** The map pixel {x, z} a column shows (x in [0, width)). */
    public double[] mapAt(double blockX, double blockZ) {
        return globe.mapAt(blockX, blockZ);
    }

    /** World {x, z} of a map pixel position, on its own face (the first copy east of the seam). */
    public double[] blockAt(double mapX, double mapZ) {
        return globe.blockOfMap(mapX, mapZ);
    }

    /**
     * Where a column lies on the flat latitude-longitude map in its blocks ({x, z}: map pixels from Kholinar's, times
     * blocks per pixel), as the weather model sees the world. x is the copy nearest the column's own x, so on the
     * equatorial faces it is the column's x exactly.
     */
    public double[] modelAt(double blockX, double blockZ) {
        double[] m = mapAt(blockX, blockZ);
        double x = (m[0] - originX) * bpp;
        x += circumference() * Math.floor((blockX - x) / circumference() + 0.5);
        return new double[] {x, (m[1] - originZ) * bpp};
    }

    /** {@link #modelAt}'s inverse for map lookups: the map pixel of a model block. */
    public double[] mapOfModel(double modelX, double modelZ) {
        return new double[] {modelX / bpp + originX, modelZ / bpp + originZ};
    }

    /** The painted biome at a map pixel (x wraps, z is held to the map). */
    public int mapBiomeIndexAtMap(double mapX, double mapZ) {
        int px = Math.floorMod((int) Math.floor(mapX), width);
        int pz = Mth.clamp((int) Math.floor(mapZ), 0, height - 1);
        return biomes[pz * width + px] & 0xFF;
    }

    /** The map's own biome (what is painted), before systems like the Shattered Plains place theirs. */
    public int mapBiomeIndexAt(int blockX, int blockZ) {
        double[] m = mapAt(blockX + 0.5, blockZ + 0.5);
        return mapBiomeIndexAtMap(m[0], m[1]);
    }

    /** Whether the painted map has the Shattered Plains here (before the plains place their own biomes). */
    public boolean paintedPlains(int blockX, int blockZ) {
        return mapBiomeIndexAt(blockX, blockZ) == plainsIndex;
    }

    public int biomeIndexAt(int blockX, int blockZ) {
        int index = mapBiomeIndexAt(blockX, blockZ);
        if (index == plainsIndex) {
            ResourceLocation placed = ShatteredPlains.current().biome(unwrapX(blockX), blockZ);
            if (placed != null) {
                Integer i = indexById.get(placed);
                return i == null ? index : i;
            }
        }
        return index;
    }

    /** A world x moved into the first copy of the world east of the seam (where the plains' centre is). */
    public double unwrapX(double blockX) {
        return seamX() + Math.floorMod((long) Math.floor(blockX - seamX()), (long) circumference())
                + (blockX - Math.floor(blockX));
    }

    public ResourceLocation biomeAt(int blockX, int blockZ) {
        return entries.get(biomeIndexAt(blockX, blockZ)).biome();
    }

    /** Ground height at a map position (map pixels, x unwrapped), without the hills' noise. */
    public double groundAtMap(double mx, double mz) {
        return bilinear(ground, mx * hw / width - 0.5, mz * hh / height - 0.5);
    }

    public double groundAt(double blockX, double blockZ) {
        double[] m = mapAt(blockX, blockZ);
        return groundAtMap(m[0], m[1]);
    }

    public double variationAt(double blockX, double blockZ) {
        double[] m = mapAt(blockX, blockZ);
        return bilinear(variation, m[0] * hw / width - 0.5, m[1] * hh / height - 0.5);
    }

    /** The land before the Shattered Plains shape it: ground height plus hills read on the planet's surface. */
    public double baseSurfaceAt(double blockX, double blockZ) {
        double[] p = globe.point(blockX, blockZ);
        double[] ll = CubeSphere.lonLat(p);
        double mx = globe.mapXOfLon(ll[0]);
        double mz = globe.mapZOfLat(ll[1]);
        double g = groundAtMap(mx, mz);
        double v = bilinear(variation, mx * hw / width - 0.5, mz * hh / height - 0.5);
        if (v <= 0.01) {
            return g;
        }
        // hills fade out towards the coast so beaches stay low
        double fade = Mth.clamp((g - seaLevel) / 6.0, 0, 1);
        return g + v * fade * noise.sample(p);
    }

    /** The land with the rivers' channels and valleys cut in ({@link RosharRivers}), before the Shattered Plains. */
    public double landSurfaceAt(double blockX, double blockZ) {
        return RosharRivers.get().surface(blockX, blockZ, baseSurfaceAt(blockX, blockZ));
    }

    /**
     * The terrain's top surface in 2D (heights, crossing between realms, tests). The plains' rock in 3D, with its
     * overhangs, is {@link RosharDensity}.
     */
    public double surfaceAt(double blockX, double blockZ) {
        ShatteredPlains plains = ShatteredPlains.current();
        double ux = unwrapX(blockX);
        return plains.near(ux, blockZ) ? plains.surface(ux, blockZ, baseSurfaceAt(blockX, blockZ))
                : landSurfaceAt(blockX, blockZ);
    }

    private float sample(float[] grid, int x, int z) {
        return grid[Mth.clamp(z, 0, hh - 1) * hw + Math.floorMod(x, hw)];
    }

    private double bilinear(float[] grid, double fx, double fz) {
        int x0 = Mth.floor(fx);
        int z0 = Mth.floor(fz);
        double ax = fx - x0;
        double az = fz - z0;
        double top = sample(grid, x0, z0) * (1 - ax) + sample(grid, x0 + 1, z0) * ax;
        double bottom = sample(grid, x0, z0 + 1) * (1 - ax) + sample(grid, x0 + 1, z0 + 1) * ax;
        return top * (1 - az) + bottom * az;
    }
}
