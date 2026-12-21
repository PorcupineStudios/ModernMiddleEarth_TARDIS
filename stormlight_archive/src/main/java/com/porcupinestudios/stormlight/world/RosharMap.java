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
 * per map pixel and a ground height, on a globe that wraps east to west. World x runs round the planet: a column's map
 * x is {@code x / blocks_per_pixel + origin} modulo the map's width, so terrain repeats every {@link #circumference()}
 * blocks and {@link WorldWrap} moves players across the seam without a visible join. North and south of the map the
 * edge rows (polar ice) carry on.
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
    private final int width;
    private final int height;
    private final byte[] biomes;
    private final List<Entry> entries;
    private final int oceanIndex;
    /** The map index of the Shattered Plains biome (-1 if the map has none). */
    private final int plainsIndex;
    private final Map<ResourceLocation, Integer> indexById = new HashMap<>();
    /** Variants: per painted entry index, the entries that may stand in for it (null: none) and their running weights. */
    private final int[][] variantPick;
    private final int[][] variantWeight;
    private final double variantCell;
    private final double variantWarp;
    private final Map<ResourceLocation, ResourceLocation> parents = new HashMap<>();
    private final int hw;
    private final int hh;
    private final float[] ground;
    private final float[] variation;
    private final PeriodicNoise noise;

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
        // variants: patches of a painted biome that read as another of its kind (farmland in Alethkar, rime flats in
        // the Frostlands), picked per warped cell so the painted map's borders stay where they are
        Map<Integer, List<int[]>> picks = new HashMap<>();
        double cell = 320, warp = 96;
        if (roshar.has("variants")) {
            JsonObject v = roshar.getAsJsonObject("variants");
            cell = v.get("cell").getAsDouble();
            warp = v.get("warp").getAsDouble();
            for (Map.Entry<String, JsonElement> p : v.getAsJsonObject("parents").entrySet()) {
                ResourceLocation parent = ResourceLocation.parse(p.getKey());
                int parentIndex = -1;
                for (int i = 0; i < list.size(); i++) {
                    if (list.get(i).biome().equals(parent)) {
                        parentIndex = i;
                    }
                }
                if (parentIndex < 0) {
                    StormlightArchive.LOG.warn("Roshar map: variants of {}, which the map doesn't paint", parent);
                    continue;
                }
                List<int[]> options = new ArrayList<>();
                for (JsonElement e : p.getValue().getAsJsonArray()) {
                    JsonObject o = e.getAsJsonObject();
                    ResourceLocation rl = ResourceLocation.parse(o.get("biome").getAsString());
                    int at = -1;
                    for (int i = 0; i < list.size(); i++) {
                        if (list.get(i).biome().equals(rl)) {
                            at = i;
                        }
                    }
                    if (at < 0) {
                        at = list.size();
                        list.add(new Entry(rl, list.get(parentIndex).variation()));
                    }
                    if (at != parentIndex) {
                        parents.put(rl, parent);
                    }
                    options.add(new int[] {at, o.get("weight").getAsInt()});
                }
                picks.put(parentIndex, options);
            }
        }
        this.variantCell = cell;
        this.variantWarp = warp;
        this.variantPick = new int[list.size()][];
        this.variantWeight = new int[list.size()][];
        for (Map.Entry<Integer, List<int[]>> p : picks.entrySet()) {
            List<int[]> options = p.getValue();
            int[] pick = new int[options.size()];
            int[] weight = new int[options.size()];
            int total = 0;
            for (int i = 0; i < options.size(); i++) {
                pick[i] = options.get(i)[0];
                total += options.get(i)[1];
                weight[i] = total;
            }
            if (total > 0) {
                variantPick[p.getKey()] = pick;
                variantWeight[p.getKey()] = weight;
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
        this.noise = new PeriodicNoise(n.get("seed").getAsLong(), circumference(), n.get("scale_blocks").getAsDouble(),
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

    /** World x where map x is 0: players who cross it, or its copy one circumference east, are moved round. */
    public double seamX() {
        return -originX * bpp;
    }

    /** Map x (unwrapped, in map pixels) of a world x. */
    public double mapX(double blockX) {
        return blockX / bpp + originX;
    }

    public double mapZ(double blockZ) {
        return blockZ / bpp + originZ;
    }

    /** World x and z of a map pixel position (the first copy east of the seam). */
    public double blockX(double mapX) {
        return (Math.floorMod((long) Math.floor(mapX * 1024), (long) width * 1024) / 1024.0 - originX) * bpp;
    }

    public double blockZ(double mapZ) {
        return (mapZ - originZ) * bpp;
    }

    /** The map's own biome (what is painted), before systems like the Shattered Plains place theirs. */
    public int mapBiomeIndexAt(int blockX, int blockZ) {
        int px = Math.floorMod(Math.floorDiv(blockX, bpp) + (int) Math.floor(originX), width);
        int pz = Mth.clamp(Math.floorDiv(blockZ, bpp) + (int) Math.floor(originZ), 0, height - 1);
        return biomes[pz * width + px] & 0xFF;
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
        if (index < variantPick.length && variantPick[index] != null) {
            return variantAt(index, blockX, blockZ);
        }
        return index;
    }

    /** The biome a painted entry's variants put at a block: the nearest jittered cell of a warped grid, picked by weight. */
    private int variantAt(int index, int blockX, int blockZ) {
        double x = unwrapX(blockX);
        double z = blockZ;
        double wx = x + variantWarp * (valueNoise(x / variantCell, z / variantCell, 0x51A7) * 2 - 1);
        double wz = z + variantWarp * (valueNoise(x / variantCell, z / variantCell, 0x2C3B) * 2 - 1);
        long gx = (long) Math.floor(wx / variantCell);
        long gz = (long) Math.floor(wz / variantCell);
        long bestX = gx, bestZ = gz;
        double best = Double.MAX_VALUE;
        for (long i = gx - 1; i <= gx + 1; i++) {
            for (long j = gz - 1; j <= gz + 1; j++) {
                double px = (i + 0.15 + 0.7 * unit(i, j, 1)) * variantCell;
                double pz = (j + 0.15 + 0.7 * unit(i, j, 2)) * variantCell;
                double d = (px - wx) * (px - wx) + (pz - wz) * (pz - wz);
                if (d < best) {
                    best = d;
                    bestX = i;
                    bestZ = j;
                }
            }
        }
        int[] weight = variantWeight[index];
        long r = Math.floorMod(mix(bestX, bestZ, 3 + index), (long) weight[weight.length - 1]);
        for (int i = 0; i < weight.length; i++) {
            if (r < weight[i]) {
                return variantPick[index][i];
            }
        }
        return index;
    }

    /** The painted biome a variant stands in for (the biome itself when it is no variant). */
    public ResourceLocation parentOf(ResourceLocation biome) {
        return parents.getOrDefault(biome, biome);
    }

    private static long mix(long x, long z, long salt) {
        long h = x * 0x9E3779B97F4A7C15L ^ z * 0xC2B2AE3D27D4EB4FL ^ salt * 0x165667B19E3779F9L;
        h ^= h >>> 31;
        h *= 0xBF58476D1CE4E5B9L;
        h ^= h >>> 29;
        return h & Long.MAX_VALUE;
    }

    private static double unit(long x, long z, long salt) {
        return (mix(x, z, salt) >>> 11) / (double) (1L << 52);
    }

    private static double valueNoise(double x, double z, long salt) {
        long x0 = (long) Math.floor(x), z0 = (long) Math.floor(z);
        double fx = x - x0, fz = z - z0;
        fx = fx * fx * (3 - 2 * fx);
        fz = fz * fz * (3 - 2 * fz);
        double a = unit(x0, z0, salt), b = unit(x0 + 1, z0, salt);
        double c = unit(x0, z0 + 1, salt), d = unit(x0 + 1, z0 + 1, salt);
        return Mth.lerp(fz, Mth.lerp(fx, a, b), Mth.lerp(fx, c, d));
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
        return groundAtMap(mapX(blockX), mapZ(blockZ));
    }

    public double variationAt(double blockX, double blockZ) {
        return bilinear(variation, mapX(blockX) * hw / width - 0.5, mapZ(blockZ) * hh / height - 0.5);
    }

    /** The land before the Shattered Plains shape it: ground height plus hills that repeat once round the world. */
    public double baseSurfaceAt(double blockX, double blockZ) {
        double g = groundAt(blockX, blockZ);
        double v = variationAt(blockX, blockZ);
        if (v <= 0.01) {
            return g;
        }
        // hills fade out towards the coast so beaches stay low
        double fade = Mth.clamp((g - seaLevel) / 6.0, 0, 1);
        return g + v * fade * noise.sample(blockX - seamX(), blockZ);
    }

    /**
     * The terrain's top surface in 2D (heights, crossing between realms, tests). The plains' rock in 3D, with its
     * overhangs, is {@link RosharDensity}.
     */
    public double surfaceAt(double blockX, double blockZ) {
        double surface = baseSurfaceAt(blockX, blockZ);
        ShatteredPlains plains = ShatteredPlains.current();
        double ux = unwrapX(blockX);
        return plains.near(ux, blockZ) ? plains.surface(ux, blockZ, surface) : surface;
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
