package com.porcupinestudios.lotrport.world.map;

import net.minecraft.core.BlockPos;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.zip.GZIPInputStream;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.levelgen.synth.ImprovedNoise;

/**
 * The map of Middle-earth: one biome per map pixel (LOTR's own map image, 128 blocks a pixel), and per biome a ground
 * height and a hilliness in blocks. Heights are read smoothly between pixel centres (optionally box-blurred first), so
 * terrain changes gradually from one biome to the next; positions are wobbled with a cheap value noise so biome
 * borders and slopes don't follow the pixel grid.
 *
 * <p>Files (written by {@code converter/generate.py}): {@code /lotr_port/map/map.json} (settings and the biome table,
 * in pixel-index order) and {@code /lotr_port/map/biomes.bin.gz} (width x height bytes, row by row, each a biome
 * index; 255 = outside the map, read as the ocean biome).
 */
public final class MiddleEarthMap {
    private static volatile MiddleEarthMap instance;
    /** The world seed the mountain ranges use (set as a server starts, before terrain is made). */
    private static volatile long seed;

    private final int width;
    private final int height;
    private final int blocksPerPixel;
    private final int originX;
    private final int originZ;
    private final int blur;
    private final int borderWobble;
    private final int oceanIndex;
    private final byte[] pixels;
    private final List<Entry> biomes;
    private final float[] biomeHeights;
    private final float[] biomeVariations;
    /** Per biome: the tallest of its "downs" (round hills, {@link #downs}), in blocks; 0 for none. */
    private final float[] biomeDowns;
    private final Rivers rivers;
    private final Variants variants;
    /** Fenced plots with flattened ground (Shire orchards and fields): {@link Enclosures}. */
    private final Enclosures enclosures;
    /** Named areas over the map ({@link Regions}): where sub-biomes may appear, and later underground realms. */
    private final Regions regions;
    /** Seeded lairs (Mirkwood's spider nests): small cores with a biome of infested ground round them. */
    private final Lairs lairs;
    /** The wild lands' gorges ({@link Wilds}). */
    private final Wilds wilds;
    /** Beaches and rocky coasts by the sea, green banks of desert rivers ({@link Coasts}). */
    private final Coasts coasts;
    /** Seeded oases and clearings ({@link Patches}). */
    private final Patches patches;
    /** Sheer walls where low biomes meet high ones: Rivendell, river gorges ({@link Walls}). */
    private final Walls walls;
    /** Designed places: Rivendell's valley ({@link Landmarks}). */
    private final Landmarks landmarks;
    /** Where trees stop growing ({@link Treeline}). */
    private final Treeline treeline;
    /** Per biome: 1 where its small rivers may run in canyons (map.json rivers.canyons), smoothed like heights. */
    private final float[] canyonTable = new float[256];
    /** The small rivers' canyons: [scale, threshold, blend, wall, rim, min lift, max lift, lift scale, calm]. */
    private final double[] canyons;
    /** Per biome with variants: a table that is 1 for it, smoothed like heights to fade its variants' terrain out. */
    private final java.util.Map<Integer, float[]> variantMasks = new java.util.LinkedHashMap<>();

    /**
     * Small rivers LOTR drew with its river layer rather than on the map: lines where a fixed noise crosses zero, cut
     * down to {@code bed} and given the river biome. They fade out on high ground and stay out of water.
     *
     * @param scale noise scale in blocks (bigger = longer, straighter rivers)
     * @param width noise distance that counts as the river itself
     * @param bank how many river widths the valley sides reach
     * @param bed y of the river bed
     * @param maxHeight ground above this has no rivers
     * @param minHeight ground below this (lakes, sea) has no rivers
     * @param biomeWidth river widths from the middle that get the river biome
     * @param maskScale scale (blocks) of a second noise where rivers run at all (0: everywhere); where it is low they
     *     fade out to dry valleys, so whole stretches of the network are missing (Aaron, 2026-11-14: fewer rivers)
     * @param keep biome indexes whose rivers keep the land's own biome (Mordor, deserts): no green river banks there
     */
    record Rivers(int biome, double scale, double width, double bank, double bed, double maxHeight,
            double minHeight, double biomeWidth, boolean[] keep, ImprovedNoise noise, double maskScale,
            ImprovedNoise mask) {
        static Rivers read(JsonObject o, List<Entry> biomes) {
            if (o == null) {
                return null;
            }
            String id = o.get("biome").getAsString();
            int index = -1;
            for (int i = 0; i < biomes.size(); i++) {
                if (biomes.get(i).id().equals(id)) {
                    index = i;
                }
            }
            if (index < 0) {
                throw new IllegalArgumentException("river biome " + id + " is not in the biome table");
            }
            boolean[] keep = new boolean[256];
            if (o.has("keep_biome")) {
                for (JsonElement k : o.getAsJsonArray("keep_biome")) {
                    for (int i = 0; i < biomes.size(); i++) {
                        if (biomes.get(i).id().equals(k.getAsString())) {
                            keep[i] = true;
                        }
                    }
                }
            }
            return new Rivers(index, o.get("scale").getAsDouble(), o.get("width").getAsDouble(),
                    o.get("bank").getAsDouble(), o.get("bed").getAsDouble(), o.get("max_height").getAsDouble(),
                    o.get("min_height").getAsDouble(), o.get("biome_width").getAsDouble(), keep,
                    new ImprovedNoise(RandomSource.create(o.get("seed").getAsLong())),
                    o.has("mask_scale") ? o.get("mask_scale").getAsDouble() : 0,
                    new ImprovedNoise(RandomSource.create(o.get("seed").getAsLong() + 1)));
        }

        /** Distance from the river's middle, in river widths. */
        double distance(double x, double z) {
            return Math.abs(noise.noise(x / scale, 0.37, z / scale)) / width;
        }

        /** How strongly a river can cut, from the ground height without rivers. */
        double strength(double ground) {
            if (ground < minHeight) {
                return 0;
            }
            return Math.max(0, Math.min(1, (maxHeight - ground) / 25.0)) * Math.min(1, (ground - minHeight) / 3.0);
        }

        /**
         * Distance from the river's middle in river widths, narrowed by the mask: where the mask fades, the river
         * gets narrower (not shallower) and ends, about a third of the network (2026-11-14; fading the depth left
         * short slits of water).
         */
        double reach(double x, double z) {
            double d = distance(x, z);
            if (maskScale <= 0) {
                return d;
            }
            double m = smooth(Math.max(0, Math.min(1, (mask.noise(x / maskScale, 0.71, z / maskScale) + 0.12) / 0.18)));
            return m < 0.02 ? Double.MAX_VALUE : d / m;
        }

        /**
         * The ground a river leaves at distance {@code d} (river widths) from its middle: its bed in the channel
         * (inside half a width), rising to one block over sea level ({@code minHeight}) at a width, then up its banks
         * to the land at {@code bank} widths. Only the channel holds water: before 2026-11-14 the whole valley was cut
         * towards the bed, and on low ground that flooded 60-80 blocks wide (lakes, not rivers).
         */
        double carve(double ground, double d) {
            double target;
            if (d <= 0.5) {
                target = bed;
            } else if (d <= 1) {
                target = bed + (minHeight - bed) * smooth((d - 0.5) / 0.5);
            } else if (d < bank) {
                target = minHeight + (ground - minHeight) * smooth((d - 1) / (bank - 1));
            } else {
                return ground;
            }
            return Math.min(ground, target);
        }

        /** 1 in the river and its near banks, falling to 0 at the valley edge. */
        double cut(double distance) {
            if (distance <= 0.5) {
                return 1;
            }
            if (distance >= bank) {
                return 0;
            }
            return 1 - smooth((distance - 0.5) / (bank - 0.5));
        }
    }

    /**
     * One biome of the map: its id, ground height (y of the surface), hilliness (blocks up or down, from noise) and
     * downs (the tallest of its round hills, {@link #downs}; 0 for none).
     */
    public record Entry(String id, float height, float variation, float downs) {}

    /**
     * LOTRMountains: the ground rises in a cone to {@code peak} (a y level) at x, z over {@code range} blocks; hills
     * flatten by 1 + LOTR's height {@code boost} there. A volcano (Mount Doom) has a flat crater floor at {@code floor}
     * within {@code crater} blocks, filled with lava up to {@code lava} within crater + 6 (LOTR's getLavaHeight).
     */
    public record Mountain(int x, int z, int range, int peak, double boost, int crater, int floor, int lava) {
        double distance(int blockX, int blockZ) {
            return Math.sqrt((double) (blockX - x) * (blockX - x) + (double) (blockZ - z) * (blockZ - z));
        }
    }

    private final List<Mountain> mountains = new ArrayList<>();
    /** The noise band (NoiseTop): above, below, hill bias, sea level, top of the world; null if the map has none. */
    final double[] noiseBand;
    /** The mountain ranges' massifs (Misty Mountains...); null if the map has none. */
    private final Ranges ranges;
    /** Per biome: its height scale if it is a range, else 0. */
    private final float[] rangeScale = new float[256];
    /** Per biome: 1 for a range (its noise hilliness is replaced by the massif), else 0. */
    private final float[] rangeShare = new float[256];

    /**
     * How LOTRMountains peaks are roughed up so they aren't round cones: the distance to the peak is stretched by a
     * low noise ({@code warp}, share of the distance) so the foot spreads into lobes and spurs, ridged noise
     * ({@code ridges}, share of the peak's rise, at {@code scale} blocks) cuts crests and gullies down the flanks, and
     * hills flatten by only {@code flatten} x LOTR's boost. All zero gives the old smooth cone.
     */
    record MountainShape(double warp, double ridges, double scale, double flatten, ImprovedNoise noise) {
        static MountainShape read(JsonObject o) {
            if (o == null) {
                return new MountainShape(0, 0, 1, 1, new ImprovedNoise(RandomSource.create(0)));
            }
            return new MountainShape(o.get("warp").getAsDouble(), o.get("ridges").getAsDouble(),
                    o.get("scale").getAsDouble(), o.get("flatten").getAsDouble(),
                    new ImprovedNoise(RandomSource.create(o.get("seed").getAsLong())));
        }

        /** The distance to the peak, stretched by the warp noise. */
        double distance(Mountain m, int x, int z) {
            double d = m.distance(x, z);
            if (warp == 0) {
                return d;
            }
            double n = noise.noise(x / (scale * 3), 11.3, z / (scale * 3)) + 0.5 * noise.noise(x / scale, 17.9,
                    z / scale);
            return d * (1 + warp * n);
        }

        /** Ridged noise around 0 (sharp crests up, broad gullies down), two octaves. */
        double ridged(int x, int z) {
            double a = 1 - Math.abs(noise.noise(x / scale, 3.7, z / scale)) * 2;
            double b = 1 - Math.abs(noise.noise(x / (scale / 2.3), 5.1, z / (scale / 2.3))) * 2;
            return (a * 0.65 + b * 0.35) - 0.3;
        }
    }

    private final MountainShape mountainShape;

    MiddleEarthMap(JsonObject settings, byte[] pixels, JsonObject regionsJson) {
        this.width = settings.get("width").getAsInt();
        this.height = settings.get("height").getAsInt();
        this.regions = Regions.read(regionsJson);
        this.blocksPerPixel = settings.get("blocks_per_pixel").getAsInt();
        this.originX = settings.get("origin_x").getAsInt();
        this.originZ = settings.get("origin_z").getAsInt();
        this.blur = settings.get("blur").getAsInt();
        this.borderWobble = settings.get("border_wobble").getAsInt();
        if (pixels.length != width * height) {
            throw new IllegalArgumentException("map has " + pixels.length + " pixels, expected " + width * height);
        }
        this.pixels = paint(settings, pixels, regions, width, height);
        List<Entry> list = new ArrayList<>();
        for (JsonElement e : settings.getAsJsonArray("biomes")) {
            JsonObject o = e.getAsJsonObject();
            list.add(new Entry(o.get("id").getAsString(), o.get("height").getAsFloat(),
                    o.get("variation").getAsFloat(), o.has("downs") ? o.get("downs").getAsFloat() : 0));
        }
        this.biomes = Collections.unmodifiableList(list);
        this.biomeHeights = new float[256];
        this.biomeVariations = new float[256];
        this.biomeDowns = new float[256];
        String ocean = settings.get("ocean").getAsString();
        int oceanAt = -1;
        for (int i = 0; i < list.size(); i++) {
            biomeHeights[i] = list.get(i).height();
            biomeVariations[i] = list.get(i).variation();
            biomeDowns[i] = list.get(i).downs();
            if (list.get(i).id().equals(ocean)) {
                oceanAt = i;
            }
        }
        if (oceanAt < 0) {
            throw new IllegalArgumentException("ocean biome " + ocean + " is not in the biome table");
        }
        this.oceanIndex = oceanAt;
        biomeHeights[255] = biomeHeights[oceanAt];
        biomeVariations[255] = biomeVariations[oceanAt];
        if (settings.has("mountains")) {
            for (JsonElement e : settings.getAsJsonArray("mountains")) {
                JsonObject o = e.getAsJsonObject();
                mountains.add(new Mountain(o.get("x").getAsInt(), o.get("z").getAsInt(), o.get("range").getAsInt(),
                        o.get("peak").getAsInt(), o.has("boost") ? o.get("boost").getAsDouble() : 0,
                        o.has("crater") ? o.get("crater").getAsInt() : 0, o.has("floor") ? o.get("floor").getAsInt() : 0,
                        o.has("lava") ? o.get("lava").getAsInt() : 0));
            }
        }
        JsonObject band = settings.has("noise_band") ? settings.getAsJsonObject("noise_band") : null;
        this.noiseBand = band == null ? null : new double[] {band.get("above").getAsDouble(),
                band.get("below").getAsDouble(), band.get("hill_bias").getAsDouble(),
                band.get("sea_level").getAsDouble(), band.get("top").getAsDouble()};
        this.ranges = settings.has("ranges") ? new Ranges(settings.getAsJsonObject("ranges"), list, pixels, width,
                height, blocksPerPixel, originX, originZ) : null;
        for (int i = 0; i < list.size(); i++) {
            if (ranges != null && ranges.isRange(i)) {
                rangeScale[i] = ranges.scale(i);
                rangeShare[i] = 1;
            }
        }
        this.mountainShape = MountainShape.read(
                settings.has("mountain_shape") ? settings.getAsJsonObject("mountain_shape") : null);
        this.rivers = Rivers.read(settings.has("rivers") ? settings.getAsJsonObject("rivers") : null, list);
        this.variants = new Variants(settings.has("variants") ? settings.getAsJsonObject("variants") : null, list);
        this.enclosures = new Enclosures(settings.has("enclosures") ? settings.getAsJsonObject("enclosures") : null,
                list);
        this.lairs = new Lairs(settings.has("lairs") ? settings.getAsJsonObject("lairs") : null, list);
        this.wilds = new Wilds(settings.has("wilds") ? settings.getAsJsonObject("wilds") : null, list);
        this.coasts = new Coasts(settings.has("coasts") ? settings.getAsJsonObject("coasts") : null, list,
                this.pixels, width, height, oceanAt);
        this.patches = new Patches(settings.has("patches") ? settings.getAsJsonObject("patches") : null, list);
        this.walls = new Walls(settings.has("walls") ? settings.getAsJsonObject("walls") : null, list);
        this.landmarks = settings.has("landmarks") ? new Landmarks(settings.get("landmarks"), list) : Landmarks.none();
        this.landmarks.bind((x, z) -> (int) Math.floor(mapHeightAt(x, z)));
        this.treeline = new Treeline(settings.has("treeline") ? settings.getAsJsonObject("treeline") : null);
        JsonObject riversJson = settings.has("rivers") ? settings.getAsJsonObject("rivers") : null;
        JsonObject canyonJson = riversJson != null && riversJson.has("canyons") ? riversJson.getAsJsonObject("canyons")
                : null;
        if (canyonJson != null) {
            for (JsonElement b : canyonJson.getAsJsonArray("biomes")) {
                for (int i = 0; i < list.size(); i++) {
                    if (list.get(i).id().equals(b.getAsString())) {
                        canyonTable[i] = 1;
                    }
                }
            }
            this.canyons = new double[] { canyonJson.get("scale").getAsDouble(),
                    canyonJson.get("threshold").getAsDouble(), canyonJson.get("blend").getAsDouble(),
                    canyonJson.get("wall").getAsDouble(), canyonJson.get("rim").getAsDouble(),
                    canyonJson.getAsJsonArray("lift").get(0).getAsDouble(),
                    canyonJson.getAsJsonArray("lift").get(1).getAsDouble(), canyonJson.get("lift_scale").getAsDouble(),
                    canyonJson.get("calm").getAsDouble() };
        } else {
            this.canyons = null;
        }
        if (settings.has("seas")) {
            JsonObject seas = settings.getAsJsonObject("seas");
            this.seaWobble = seas.get("wobble").getAsInt();
            for (JsonElement e : seas.getAsJsonArray("zones")) {
                JsonObject z = e.getAsJsonObject();
                seaZones.add(new SeaZone(z.get("biome").getAsString(),
                        z.has("below_z") ? z.get("below_z").getAsInt() : Integer.MAX_VALUE));
            }
        }
        for (int i = 0; i < list.size(); i++) {
            if (variants.has(i)) {
                float[] mask = new float[256];
                mask[i] = 1;
                variantMasks.put(i, mask);
            }
        }
    }

    /**
     * The world seed for the seeded parts of the terrain (the mountain ranges; Aaron 2026-11-15: they "should change
     * depending on seed"). Called as a server starts, before its levels make any terrain.
     */
    /** The noise band: above, below, hill bias, sea level, top of the world (map.json noise_band); null if none. */
    public double[] noiseBand() {
        return noiseBand == null ? null : noiseBand.clone();
    }

    /** LOTR's single peaks (Erebor, the Lonely Mountain, Mount Doom...), from map.json {@code mountains}. */
    public List<Mountain> mountains() {
        return java.util.Collections.unmodifiableList(mountains);
    }

    /**
     * The world seed the seeded parts use (ranges, variant patches, enclosures, lairs, old walls), so every new world
     * differs (Aaron 2026-11-25); 0 until a server starts (a client never knows it).
     */
    public static long seed() {
        return seed;
    }

    public static void setSeed(long worldSeed) {
        seed = worldSeed;
        MiddleEarthMap map = instance;
        if (map != null && map.ranges != null) {
            map.ranges.seed(worldSeed);
        }
    }

    public static MiddleEarthMap get() {
        MiddleEarthMap map = instance;
        if (map == null) {
            synchronized (MiddleEarthMap.class) {
                map = instance;
                if (map == null) {
                    map = load();
                    if (map.ranges != null) {
                        map.ranges.seed(seed);
                    }
                    instance = map;
                }
            }
        }
        return map;
    }

    private static MiddleEarthMap load() {
        try (InputStream json = open("map.json");
                DataInputStream bin = new DataInputStream(new GZIPInputStream(open("biomes.bin.gz")))) {
            JsonObject settings = JsonParser.parseReader(new InputStreamReader(json, StandardCharsets.UTF_8))
                    .getAsJsonObject();
            byte[] pixels = new byte[settings.get("width").getAsInt() * settings.get("height").getAsInt()];
            bin.readFully(pixels);
            JsonObject regions = null;
            InputStream regionsIn = MiddleEarthMap.class.getResourceAsStream("/lotr_port/map/regions.json");
            if (regionsIn != null) {
                try (InputStream in = regionsIn) {
                    regions = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8))
                            .getAsJsonObject();
                }
            }
            return new MiddleEarthMap(settings, pixels, regions);
        } catch (IOException e) {
            throw new UncheckedIOException("could not read the Middle-earth map", e);
        }
    }

    /**
     * The map's pixels with map.json's {@code overlays} painted on, in order: each paints {@code biome} over the
     * pixels of region {@code region} whose biome is one of {@code on} (Enchanted Mirkwood over northern Mirkwood, its
     * spider nests over it, the Enchanted River over the painted river there). The pixels given are not changed.
     */
    private static byte[] paint(JsonObject settings, byte[] pixels, Regions regions, int width, int height) {
        if (!settings.has("overlays") || settings.getAsJsonArray("overlays").isEmpty()) {
            return pixels;
        }
        List<String> ids = new ArrayList<>();
        for (JsonElement e : settings.getAsJsonArray("biomes")) {
            ids.add(e.getAsJsonObject().get("id").getAsString());
        }
        byte[] out = pixels.clone();
        for (JsonElement e : settings.getAsJsonArray("overlays")) {
            JsonObject o = e.getAsJsonObject();
            Regions.Region region = regions.region(o.get("region").getAsString());
            int to = ids.indexOf(o.get("biome").getAsString());
            if (to < 0) {
                throw new IllegalArgumentException("overlay biome " + o.get("biome") + " is not in the biome table");
            }
            if (region == null) {
                continue; // a region not drawn (yet): nothing to paint
            }
            boolean[] on = new boolean[256];
            for (JsonElement b : o.getAsJsonArray("on")) {
                int i = ids.indexOf(b.getAsString());
                if (i >= 0) {
                    on[i] = true;
                }
            }
            for (int pz = Math.max(0, region.z()); pz < Math.min(height, region.z() + region.height()); pz++) {
                for (int px = Math.max(0, region.x()); px < Math.min(width, region.x() + region.width()); px++) {
                    int i = pz * width + px;
                    if (on[out[i] & 0xFF] && region.contains(px, pz)) {
                        out[i] = (byte) to;
                    }
                }
            }
        }
        return out;
    }

    private static InputStream open(String name) throws IOException {
        InputStream in = MiddleEarthMap.class.getResourceAsStream("/lotr_port/map/" + name);
        if (in == null) {
            throw new IOException("missing /lotr_port/map/" + name);
        }
        return in;
    }

    /** The most hilliness any biome's noise gets (the ranges' is replaced by their massif). */
    public double mostHilliness() {
        double most = 0;
        for (int i = 0; i < biomes.size(); i++) {
            if (rangeShare[i] == 0) {
                most = Math.max(most, biomes.get(i).variation());
            }
        }
        return most;
    }

    public List<Entry> biomes() {
        return biomes;
    }

    /** The block at a map pixel position (pixel centres at .5). */
    public BlockPos blockOfPixel(double px, double pz) {
        return new BlockPos((int) Math.floor((px - originX) * blocksPerPixel), 0,
                (int) Math.floor((pz - originZ) * blocksPerPixel));
    }

    /** The map pixel x (fractional) under a block x: the inverse of {@link #blockOfPixel}. */
    public double pixelX(double blockX) {
        return blockX / blocksPerPixel + originX;
    }

    /** The map pixel y (fractional) under a block z. */
    public double pixelZ(double blockZ) {
        return blockZ / blocksPerPixel + originZ;
    }

    /** Map size in pixels. */
    public int width() {
        return width;
    }

    public int height() {
        return height;
    }

    public int blocksPerPixel() {
        return blocksPerPixel;
    }

    /** The biome index of rivers (the river layer and painted rivers), or -1 without one. */
    public int riverBiome() {
        return rivers == null ? -1 : rivers.biome();
    }

    /** A sea biome north of {@code belowZ} (block z), south of the zone before it (map.json "seas"). */
    public record SeaZone(String biome, int belowZ) {}

    /** The sea biomes by latitude, north to south (converter/waters.py); empty: one ocean everywhere. */
    private final List<SeaZone> seaZones = new ArrayList<>();
    private int seaWobble;

    public List<SeaZone> seaZones() {
        return Collections.unmodifiableList(seaZones);
    }

    /** The map's ocean biome index (its sea columns become a sea biome by latitude: {@link #seaAt}). */
    public int oceanIndex() {
        return oceanIndex;
    }

    /**
     * Which sea (index into {@link #seaZones}) a sea column at this block position is in: by latitude, with the
     * borders meandering a few thousand blocks north and south along the coast. -1 without zones.
     */
    public int seaAt(int blockX, int blockZ) {
        if (seaZones.isEmpty()) {
            return -1;
        }
        double z = blockZ + seaWobble * (0.6 * Math.sin(blockX * 0.00031 + 1.3) + 0.4 * Math.sin(blockX * 0.00087 + 4.1));
        for (int i = 0; i < seaZones.size(); i++) {
            if (z < seaZones.get(i).belowZ()) {
                return i;
            }
        }
        return seaZones.size() - 1;
    }

    /**
     * The biome index at a block position: the map pixel under it, with borders wobbled, a river's where one runs, or
     * a lair's where its infested ground lies ({@link Lairs}).
     */
    public int biomeIndexAt(int blockX, int blockZ) {
        int land = landIndexAt(blockX, blockZ);
        if (lairs.on(land)) {
            Lairs.Lair lair = lairs.at(this, blockX, blockZ, land);
            if (lair != null) {
                return lair.kind().biome();
            }
        }
        if (patches.on(land)) {
            Patches.Patch patch = patches.at(this, blockX, blockZ, land);
            if (patch != null && patch.kind().biome() >= 0) {
                return patch.kind().biome();
            }
        }
        return land;
    }

    /** The oasis or clearing ({@link Patches}) holding a column, or null. */
    public Patches.Patch patchAt(int blockX, int blockZ) {
        int land = landIndexAt(blockX, blockZ);
        return patches.on(land) ? patches.at(this, blockX, blockZ, land) : null;
    }

    /** The beach a land biome (by index) gets by the sea ({@link Coasts}), or -1. For tests and tools. */
    public int beachOf(int land) {
        return coasts.beachOf(land);
    }

    /** Where trees stop growing on the mountains. */
    public Treeline treeline() {
        return treeline;
    }

    /** Designed places (Rivendell's valley). */
    public Landmarks landmarks() {
        return landmarks;
    }

    /**
     * Whether a LOTR structure may stand on a footprint: outside every landmark's domain always; inside one only on its
     * floor, clear of its scree, faces, paths, falls and the upland round it ({@link Landmarks}).
     */
    public boolean landmarkAllows(int minX, int minZ, int maxX, int maxZ) {
        if (!landmarks.any()) {
            return true;
        }
        int[][] probes = { { minX, minZ }, { maxX, minZ }, { minX, maxZ }, { maxX, maxZ },
                { (minX + maxX) / 2, (minZ + maxZ) / 2 } };
        for (int[] p : probes) {
            Landmarks.Landmark in = landmarks.domainAt(p[0], p[1]);
            if (in == null) {
                continue;
            }
            Landmarks.Geo g = landmarks.at(p[0], p[1]);
            if (g == null || !g.landmark().allowsStructure(g)) {
                return false;
            }
        }
        return true;
    }

    /** The kinds of patch (oases, clearings). */
    public List<Patches.Kind> patchKinds() {
        return patches.kinds();
    }

    /** The patch of a kind planned in the cell holding a column (null: none there). */
    public Patches.Patch patchInCellOf(Patches.Kind kind, int blockX, int blockZ) {
        return patches.inCellOf(this, kind, blockX, blockZ);
    }

    /** The map pixel's biome at a column (borders wobbled), before rivers, beaches, lairs and patches. */
    public int pixelBiomeAt(int blockX, int blockZ) {
        return pixelIndex((int) Math.floor(wobbledX(blockX, blockZ) / blocksPerPixel + originX),
                (int) Math.floor(wobbledZ(blockX, blockZ) / blocksPerPixel + originZ));
    }

    /** Whether rivers through this biome keep its own ground and water instead of the river biome (map.json). */
    public boolean riversKeepBiome(int index) {
        return rivers != null && index >= 0 && index < rivers.keep().length && rivers.keep()[index];
    }

    /** The biome index at a block position without lairs: the map pixel (wobbled) or a river. */
    public int landIndexAt(int blockX, int blockZ) {
        double wx = wobbledX(blockX, blockZ);
        double wz = wobbledZ(blockX, blockZ);
        int px = (int) Math.floor(wx / blocksPerPixel + originX);
        int pz = (int) Math.floor(wz / blocksPerPixel + originZ);
        int land = pixelIndex(px, pz);
        if (landmarks.any() && (rivers == null || land != rivers.biome())) {
            Landmarks.Geo g = landmarks.at(blockX, blockZ);
            if (g != null) { // a designed place's own biomes: Rivendell's floor and faces
                int b = g.landmark().biome(g, blockX, blockZ);
                if (b >= 0) {
                    return b;
                }
            }
        }
        if (rivers != null) {
            if (!rivers.keep()[land]) {
                if (rivers.reach(wx, wz) < rivers.biomeWidth()
                        && rivers.strength(smoothed(wx, wz, biomeHeights)) > 0.5) {
                    return rivers.biome();
                }
            } else if (coasts.bankOf(land) >= 0 && onRiverbank(wx, wz)) {
                return coasts.bankOf(land); // a desert river's green banks (LOTR's Near Harad riverbanks)
            }
        }
        if (coasts.beachOf(land) >= 0 && coasts.coastal(px, pz)) {
            double base = smoothed(wx, wz, biomeHeights);
            Cliff cl = cliffAt(px, pz, wx, wz, base);
            if (cl != null && cl.strength() > 0.5) { // a sea cliff: its top is the land, a strip of shingle at its foot
                if (base < cl.cut() && coasts.inBand(base, seaLevel())) {
                    int foot = coasts.cliffs().foot();
                    return foot >= 0 ? foot : coasts.beachOf(land);
                }
                return land;
            }
            if (coasts.inBand(base, seaLevel())) {
                return coasts.beachOf(land); // the shore and its shallows (LOTR's beach layer)
            }
        }
        return land;
    }

    /** Whether a wobbled position lies on the banks of a small river or within reach of a river painted on the map. */
    private boolean onRiverbank(double wx, double wz) {
        if (rivers.reach(wx, wz) < coasts.bankWidth && rivers.strength(smoothed(wx, wz, biomeHeights)) > 0.5) {
            return true;
        }
        double fx = wx / blocksPerPixel + originX;
        double fz = wz / blocksPerPixel + originZ;
        int px = (int) Math.floor(fx);
        int pz = (int) Math.floor(fz);
        double reach = coasts.bankReach / blocksPerPixel;
        for (int dz = -1; dz <= 1; dz++) {
            for (int dx = -1; dx <= 1; dx++) {
                if ((dx != 0 || dz != 0) && pixelIndex(px + dx, pz + dz) == rivers.biome()) {
                    double ox = Math.max(0, Math.max(px + dx - fx, fx - (px + dx + 1)));
                    double oz = Math.max(0, Math.max(pz + dz - fz, fz - (pz + dz + 1)));
                    if (ox * ox + oz * oz <= reach * reach) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    private double wobbledX(int blockX, int blockZ) {
        return blockX + 0.5 + wobble(blockX, blockZ, 0x5DEECE66DL) * borderWobble;
    }

    private double wobbledZ(int blockX, int blockZ) {
        return blockZ + 0.5 + wobble(blockX, blockZ, 0x2545F4914F6CDD1DL) * borderWobble;
    }

    /**
     * The biome variant (LOTR's variant patches, {@link Variants}) at a column: its name, or null in the plain biome,
     * a river, or a biome without variants. Plants follow it ({@code lotr_port:in_variant}).
     */
    public String variantAt(int blockX, int blockZ) {
        if (landmarks.any()) { // a designed valley's floor: meadows with groves, as the landmark sets it
            Landmarks.Geo g = landmarks.at(blockX, blockZ);
            String own = g == null ? null : g.landmark().floorVariant(g, blockX, blockZ);
            if (own != null) {
                return own;
            }
        }
        Variants.Variant v = variants.at(biomeIndexAt(blockX, blockZ), blockX, blockZ);
        return v == null ? null : v.name();
    }

    /** Blocks over which the variant patches of the biome at a column feather their plants out. */
    public int variantFeather(int blockX, int blockZ) {
        return variants.feather(biomeIndexAt(blockX, blockZ));
    }

    /** The region layer ({@link Regions}). */
    public Regions regions() {
        return regions;
    }

    /** The map pixel a column's biome is read from (borders wobbled), as {x, z}. */
    public int[] pixelAt(int blockX, int blockZ) {
        return new int[] { (int) Math.floor(wobbledX(blockX, blockZ) / blocksPerPixel + originX),
                (int) Math.floor(wobbledZ(blockX, blockZ) / blocksPerPixel + originZ) };
    }

    /** Whether a column is in a region of the region layer, with the same wobbled borders as its biome. */
    public boolean inRegion(String region, int blockX, int blockZ) {
        int[] p = pixelAt(blockX, blockZ);
        return regions.contains(region, p[0], p[1]);
    }

    /** The regions a column is in (wobbled borders, as its biome). */
    public List<String> regionsAt(int blockX, int blockZ) {
        int[] p = pixelAt(blockX, blockZ);
        return regions.at(p[0], p[1]);
    }

    /** The enclosure (fenced orchard or field) whose fence holds a column, fence included, or null. */
    public Enclosures.Enclosure enclosureAt(int blockX, int blockZ) {
        return enclosures.near(this, blockX, blockZ, 0);
    }

    /** The enclosure within {@code margin} blocks of a column (margin up to fade + gap: 28 in the Shire), or null. */
    public Enclosures.Enclosure enclosureNear(int blockX, int blockZ, int margin) {
        return enclosures.near(this, blockX, blockZ, margin);
    }

    /** The enclosure planned in the grid cell holding a column (a chunk lies in one cell), or null. */
    public Enclosures.Enclosure enclosureInCellOf(int blockX, int blockZ) {
        return enclosures.inCellOf(this, blockX, blockZ);
    }

    /** Whether any enclosure, grown by {@code margin}, overlaps a box of columns (for buildings' footprints). */
    public boolean enclosureWithin(int minX, int minZ, int maxX, int maxZ, int margin) {
        if (!enclosures.any()) {
            return false;
        }
        int c = enclosures.cell();
        for (int cx = Math.floorDiv(minX - margin, c); cx <= Math.floorDiv(maxX + margin, c); cx++) {
            for (int cz = Math.floorDiv(minZ - margin, c); cz <= Math.floorDiv(maxZ + margin, c); cz++) {
                Enclosures.Enclosure e = enclosures.inCellOf(this, cx * c, cz * c);
                if (e != null && e.maxX() + margin >= minX && e.minX() - margin <= maxX
                        && e.maxZ() + margin >= minZ && e.minZ() - margin <= maxZ) {
                    return true;
                }
            }
        }
        return false;
    }

    /** The lair (spider nest...) whose infested ground holds a column, or null. */
    public Lairs.Lair lairAt(int blockX, int blockZ) {
        int land = landIndexAt(blockX, blockZ);
        return lairs.on(land) ? lairs.at(this, blockX, blockZ, land) : null;
    }

    /** The lairs planned in the grid cells holding a column (a chunk lies in one cell of each kind). */
    public List<Lairs.Lair> lairsInCellsOf(int blockX, int blockZ) {
        return lairs.inCellsOf(this, blockX, blockZ);
    }

    /** The kinds of lair. */
    public List<Lairs.Kind> lairKinds() {
        return lairs.kinds();
    }

    /** Test hook: the lair a kind would have in a cell for a given world seed (null: none). */
    public Lairs.Lair planLair(Lairs.Kind kind, int cellX, int cellZ, long worldSeed) {
        return lairs.plan(this, kind, cellX, cellZ, worldSeed);
    }

    /** Test hook: the enclosure a cell would have for a given world seed (null: none). */
    public Enclosures.Enclosure planEnclosure(int cellX, int cellZ, long worldSeed) {
        Enclosures.Enclosure e = enclosures.plan(this, cellX, cellZ, worldSeed);
        return e.kind() == null ? null : e;
    }

    /** The kinds of enclosure a biome (by index) has; empty for none. */
    public List<Enclosures.Kind> enclosureKinds(int biome) {
        return enclosures.kinds(biome);
    }

    /** Sea level of the map's terrain (map.json noise_band; 62 without one). */
    public double seaLevel() {
        return noiseBand == null ? 62 : noiseBand[3];
    }

    /** How the variant patches scale downs or hilliness here, faded in over their biome's smoothed pixels. */
    private double variantFactor(double wx, double wz, int blockX, int blockZ, boolean downs) {
        if (variantMasks.isEmpty()) {
            return 1;
        }
        if (blur == 0) {
            // the same as smoothing each variant biome's mask, from the four pixels the smoothing reads: a biome's
            // share is the weight of the corners it holds (2026-11-30: with variants in most biomes, a pass per biome
            // per column was too slow)
            double fx = wx / blocksPerPixel + originX - 0.5;
            double fz = wz / blocksPerPixel + originZ - 0.5;
            int x0 = (int) Math.floor(fx);
            int z0 = (int) Math.floor(fz);
            double tx = smooth(fx - x0);
            double tz = smooth(fz - z0);
            int[] corner = { pixelIndex(x0, z0), pixelIndex(x0 + 1, z0), pixelIndex(x0, z0 + 1),
                    pixelIndex(x0 + 1, z0 + 1) };
            double[] weight = { (1 - tx) * (1 - tz), tx * (1 - tz), (1 - tx) * tz, tx * tz };
            double f = 1;
            for (int i = 0; i < 4; i++) {
                if (weight[i] <= 0 || !variants.has(corner[i])) {
                    continue;
                }
                double w = weight[i];
                for (int j = i + 1; j < 4; j++) { // the same biome at several corners: one look-up
                    if (corner[j] == corner[i]) {
                        w += weight[j];
                        weight[j] = 0;
                    }
                }
                double v = downs ? variants.downsFactor(corner[i], blockX, blockZ)
                        : variants.variationFactor(corner[i], blockX, blockZ);
                f += w * (v - 1);
            }
            return f;
        }
        double f = 1;
        for (var e : variantMasks.entrySet()) {
            double share = smoothed(wx, wz, e.getValue());
            if (share > 0) {
                double v = downs ? variants.downsFactor(e.getKey(), blockX, blockZ)
                        : variants.variationFactor(e.getKey(), blockX, blockZ);
                f += share * (v - 1);
            }
        }
        return f;
    }

    /** The block centres of up to {@code limit} map pixels of a biome, in map order. For tests and tools. */
    public List<int[]> pixelCentres(int biome, int limit) {
        List<int[]> out = new ArrayList<>();
        for (int pz = 0; pz < height && out.size() < limit; pz++) {
            for (int px = 0; px < width && out.size() < limit; px++) {
                if ((pixels[pz * width + px] & 0xFF) == biome) {
                    out.add(new int[] { (px - originX) * blocksPerPixel + blocksPerPixel / 2,
                            (pz - originZ) * blocksPerPixel + blocksPerPixel / 2 });
                }
            }
        }
        return out;
    }

    /**
     * A block position inside each biome, by biome index: the centre of a pixel whose four neighbours are the same
     * biome where there is one, else any pixel of it. Null for a biome that isn't on the map. For tests and tools.
     */
    public int[][] samplePositions() {
        int[][] best = new int[biomes.size()][];
        int[] score = new int[biomes.size()];
        for (int pz = 0; pz < height; pz++) {
            for (int px = 0; px < width; px++) {
                int b = pixels[pz * width + px] & 0xFF;
                if (b >= biomes.size() || score[b] == 25) {
                    continue;
                }
                int same = 0; // pixels of the same biome in the 5x5 around this one: deep inside is best
                for (int dz = -2; dz <= 2; dz++) {
                    for (int dx = -2; dx <= 2; dx++) {
                        if (pixelIndex(px + dx, pz + dz) == b) {
                            same++;
                        }
                    }
                }
                if (best[b] == null || same > score[b]) {
                    best[b] = new int[] { (px - originX) * blocksPerPixel + blocksPerPixel / 2,
                            (pz - originZ) * blocksPerPixel + blocksPerPixel / 2 };
                    score[b] = same;
                }
            }
        }
        // biomes only a landmark places (Rivendell's floor once the map's lowland is upland): a spot on its floor
        for (Landmarks.Landmark l : landmarks.all()) {
            for (double s = l.length() * 0.3; s < l.length() * 0.8; s += 24) {
                double[] p = l.point(s);
                for (double off = -p[6] * 0.8; off <= p[6] * 0.8; off += 16) {
                    int x = (int) Math.floor(p[0] + p[2] * off);
                    int z = (int) Math.floor(p[1] + p[3] * off);
                    int b = biomeIndexAt(x, z);
                    if (b < best.length && best[b] == null) {
                        best[b] = new int[] { x, z };
                    }
                }
            }
        }
        return best;
    }

    /** The biome index of a map pixel; outside the map is ocean. */
    public int pixelIndex(int px, int pz) {
        if (px < 0 || pz < 0 || px >= width || pz >= height) {
            return oceanIndex;
        }
        int v = pixels[pz * width + px] & 0xFF;
        return v == 255 ? oceanIndex : v;
    }

    /**
     * Ground height (surface y) at a block position, smoothed across biome borders; inside an enclosure and its fade
     * pulled to the enclosure's level ({@link Enclosures}).
     */
    public double heightAt(int blockX, int blockZ) {
        double ground = plainHeightAt(blockX, blockZ);
        Enclosures.Enclosure e = enclosures.near(this, blockX, blockZ, enclosures.fade());
        if (e != null) {
            ground += enclosures.mask(e, blockX, blockZ) * (e.level() - ground);
        }
        return ground;
    }

    /** Ground height without enclosures (what an enclosure is planned on): the map's, with landmarks cut in. */
    public double plainHeightAt(int blockX, int blockZ) {
        double ground = mapHeightAt(blockX, blockZ);
        if (!landmarks.any()) {
            return ground;
        }
        Landmarks.Geo g = landmarks.at(blockX, blockZ);
        return g == null ? ground
                : g.landmark().ground(g, ground, () -> Roads.get().distance(blockX, blockZ), blockX, blockZ);
    }

    /** The map's ground height before landmarks: what a landmark's valley is cut into. */
    public double mapHeightAt(int blockX, int blockZ) {
        double wx = wobbledX(blockX, blockZ);
        double wz = wobbledZ(blockX, blockZ);
        double ground = smoothed(wx, wz, biomeHeights);
        double base = ground;
        double downs = smoothed(wx, wz, biomeDowns) * variantFactor(wx, wz, blockX, blockZ, true);
        if (downs > 0) {
            // flattened near roads, as LOTR flattened its hills there
            double road = Math.min(1, Roads.get().distance(blockX, blockZ) / Roads.FLATTEN);
            ground += downs * downs(blockX, blockZ) * (0.3 + 0.7 * road);
        }
        if (ranges != null) {
            double k = smoothed(wx, wz, rangeScale);
            if (k > 0) {
                ground = ranges.ceiling(ground + ranges.massif(blockX, blockZ, k));
            }
        }
        for (Mountain m : mountains) {
            double d = m.distance(blockX, blockZ);
            if (d < m.crater) {
                ground = Math.max(ground, m.floor);
                continue;
            }
            if (m.crater > 0) { // volcanoes keep their clean cone and crater rim
                if (d < m.range && m.peak > ground) {
                    ground += (m.peak - ground) * (1 - d / m.range);
                }
                continue;
            }
            double wd = mountainShape.distance(m, blockX, blockZ);
            if (wd < m.range && m.peak > ground) {
                double t = 1 - wd / m.range;
                double rise = m.peak - ground;
                // concave flanks (steeper near the top), crests and gullies strongest mid-slope
                ground += rise * (t * t * (1.6 - 0.6 * t))
                        + rise * mountainShape.ridges() * 4 * t * (1 - t) * mountainShape.ridged(blockX, blockZ);
            }
        }
        double gorge = gorgeAt(blockX, blockZ, wx, wz);
        if (gorge > 0) { // cut, but never under sea level + 3 (no flooded trenches)
            ground = Math.max(ground - wilds.depth() * gorge, Math.min(ground, seaLevel() + 3));
        }
        ground += mazeLiftAt(wx, wz); // the labyrinth's hills stand higher, so its cracks cut deep and stay dry
        double maze = mazeAt(blockX, blockZ, wx, wz);
        if (maze > 0) { // the Emyn Muil's labyrinth of cracks, dry like the gorges
            ground = Math.max(ground - wilds.mazeDepth() * maze, Math.min(ground, seaLevel() + 3));
        }
        if (coasts.cliffs() != null) { // sea cliffs: the land holds its height to the shore and drops into the sea
            Cliff cl = cliffAt((int) Math.floor(wx / blocksPerPixel + originX),
                    (int) Math.floor(wz / blocksPerPixel + originZ), wx, wz, base);
            if (cl != null) {
                ground = cliffGround(ground, base, cl, blockX, blockZ, wx, wz);
            }
        }
        Walls.At wall = wallAt(wx, wz);
        if (wall != null) { // Rivendell's walls, river gorges: a sheer step where low land meets high
            ground = wallGround(ground, base, wall, wx, wz);
        }
        Patches.Patch bowl = patches.shapingAt(this, blockX, blockZ);
        if (bowl != null && bowl.kind().bowl() && bowl.kind().floor() < ground) { // an oasis: a pool in a hollow
            ground += bowl.depth(blockX, blockZ) * (bowl.kind().floor() - ground);
        } else if (bowl != null && bowl.kind().shape() != Patches.Shape.NONE) { // a lone hill, a mesa, a crater
            double lift = bowl.lift(blockX, blockZ);
            // a pit never sinks under sea level + 2: dry craters, not ponds
            ground = lift >= 0 ? ground + lift : Math.max(ground + lift, Math.min(ground, seaLevel() + 2));
        }
        if (rivers == null) {
            return ground;
        }
        double strength = rivers.strength(ground);
        if (strength == 0) {
            return ground;
        }
        double d = rivers.reach(wx, wz);
        double target = rivers.carve(ground, d);
        double canyon = canyonAt(wx, wz);
        if (canyon > 0) { // a river between walls of rock: the channel at their foot, the rims lifted
            target += canyon * (canyonGround(ground, d, wx, wz) - target);
        }
        return ground - strength * (ground - target);
    }

    /** Hilliness (how far the ground rises and falls, in blocks) at a block position, smoothed like the height. */
    public double variationAt(int blockX, int blockZ) {
        double wx = wobbledX(blockX, blockZ);
        double wz = wobbledZ(blockX, blockZ);
        double variation = smoothed(wx, wz, biomeVariations) * variantFactor(wx, wz, blockX, blockZ, false);
        double base = smoothed(wx, wz, biomeHeights);
        double cut = riverCut(wx, wz, base);
        // gentle shores where a beach lies (the hills' noise fades out towards sea level), and a smooth oasis hollow
        if (coasts.any()) {
            int px = (int) Math.floor(wx / blocksPerPixel + originX);
            int pz = (int) Math.floor(wz / blocksPerPixel + originZ);
            Cliff cl = cliffAt(px, pz, wx, wz, base);
            if (cl != null && base >= cl.cut()) { // a clean cliff edge: the hills calmed towards it
                variation *= 1 - coasts.cliffs().calm() * cl.strength() * cliffLift(shoreDistance(cl, base, wx, wz));
            } else if (coasts.beachOf(pixelIndex(px, pz)) >= 0 && coasts.coastal(px, pz)) {
                variation *= 1 - coasts.flatten * coasts.closeness(base, seaLevel());
            }
        }
        Patches.Patch shaping = patches.shapingAt(this, blockX, blockZ);
        if (shaping != null) {
            variation *= 1 - shaping.calm(blockX, blockZ);
        }
        Walls.At wall = wallAt(wx, wz);
        if (wall != null) {
            variation *= 1 - wallCalm(wall, base, wx, wz);
        }
        if (canyons != null && rivers != null) {
            double canyon = canyonAt(wx, wz);
            if (canyon > 0) { // clean canyon walls and rims
                double d = rivers.reach(wx, wz);
                double w = Math.max(0, 1 - Math.max(0, d - 1) / (canyons[4] - 1));
                variation *= 1 - canyons[8] * canyon * rivers.strength(base) * w * w * (3 - 2 * w);
            }
        }
        // LOTR flattens the land within 32 blocks of a road (LOTRChunkProvider roadNear)
        double road = Math.min(1, Roads.get().distance(blockX, blockZ) / Roads.FLATTEN);
        double boost = 0; // LOTR: a mountain's hills flatten by 1 + its height boost (LOTRChunkProvider)
        for (Mountain m : mountains) {
            double d = m.distance(blockX, blockZ);
            if (d < m.range) {
                boost += m.boost * (1 - d / m.range) * (m.crater > 0 ? 1 : mountainShape.flatten());
            }
        }
        // a range's own massif replaces its noise hilliness: noise's 3D part overhung and floated rock (2026-11-15)
        double share = ranges == null ? 0 : smoothed(wx, wz, rangeShare);
        double flat = 1; // an enclosure keeps only its kind's roughness of the hills' noise
        Enclosures.Enclosure e = enclosures.near(this, blockX, blockZ, enclosures.fade());
        if (e != null) {
            flat = 1 - enclosures.mask(e, blockX, blockZ) * (1 - e.kind().roughness());
        }
        // a gorge (or a crack of the Emyn Muil's labyrinth) keeps its floor flat and its walls clean
        double gorge = Math.max(gorgeAt(blockX, blockZ, wx, wz), mazeAt(blockX, blockZ, wx, wz));
        double kept = 1; // a landmark's valley is shaped by hand: no hills in it, calm towards its rim
        if (landmarks.any()) {
            Landmarks.Geo g = landmarks.at(blockX, blockZ);
            if (g != null) {
                kept = g.landmark().calm(g);
            }
        }
        return variation * (1 - share) * (1 - cut) * (0.25 + 0.75 * road) / (1 + boost) * flat * (1 - 0.85 * gorge)
                * kept;
    }

    /**
     * How deep into a wild-land gorge a column is, 0..1 (1 = on its floor at full depth): {@link Wilds}, faded over
     * the biome's border, near roads (within {@link Roads#FLATTEN}) and where rivers cut.
     */
    public double gorgeAt(int blockX, int blockZ) {
        double wx = wobbledX(blockX, blockZ);
        double wz = wobbledZ(blockX, blockZ);
        return Math.max(gorgeAt(blockX, blockZ, wx, wz), mazeAt(blockX, blockZ, wx, wz));
    }

    /** How deep into a crack of the Emyn Muil's labyrinth a column is, 0..1 ({@link Wilds#maze}). */
    public double mazeAt(int blockX, int blockZ) {
        return mazeAt(blockX, blockZ, wobbledX(blockX, blockZ), wobbledZ(blockX, blockZ));
    }

    private double mazeAt(int blockX, int blockZ, double wx, double wz) {
        if (wilds.mazeDepth() <= 0) {
            return 0;
        }
        double k = smoothed(wx, wz, wilds.mazeShareTable());
        if (k <= 0.01) {
            return 0;
        }
        double g = wilds.maze(blockX, blockZ);
        if (g <= 0) {
            return 0;
        }
        double river = riverCut(wx, wz, smoothed(wx, wz, biomeHeights));
        return g * Wilds.smoothstep((k - 0.3) / 0.7) * (1 - river);
    }

    /** The rise of the labyrinth's land ({@link Wilds#mazeLift}), by its share, fading at rivers. */
    private double mazeLiftAt(double wx, double wz) {
        if (wilds.mazeLift() <= 0) {
            return 0;
        }
        double k = smoothed(wx, wz, wilds.mazeShareTable());
        if (k <= 0.01) {
            return 0;
        }
        double river = riverCut(wx, wz, smoothed(wx, wz, biomeHeights));
        return wilds.mazeLift() * Wilds.smoothstep((k - 0.3) / 0.7) * (1 - river);
    }

    private double gorgeAt(int blockX, int blockZ, double wx, double wz) {
        if (!wilds.any()) {
            return 0;
        }
        double k = smoothed(wx, wz, wilds.shareTable());
        if (k <= 0.01) {
            return 0;
        }
        double g = wilds.gorge(blockX, blockZ);
        if (g <= 0) {
            return 0;
        }
        double road = Math.min(1, Roads.get().distance(blockX, blockZ) / (Roads.FLATTEN * 1.5));
        double river = riverCut(wx, wz, smoothed(wx, wz, biomeHeights));
        return g * Wilds.smoothstep((k - 0.3) / 0.7) * road * (1 - river);
    }

    /** Grid spacing of the downs (blocks): about one hill per cell. */
    static final int DOWNS_CELL = 112;

    /**
     * The Shire's own hills (Aaron, 2026-11-14): round "downs" that only rise from the land, 0 on the flat to about 1
     * on a hilltop. One hill per {@link #DOWNS_CELL} grid cell, its middle jittered within the cell, each its own size
     * (radius 0.5-0.8 of a cell), height (0.55-1) and oval, turned shape (up to 1.6 times as long as wide); one cell
     * in five is left flat for meadows. A hill's profile is (height x (1 - r^2)^2), a bell with a gentle foot; where
     * hills overlap they are blended as the root of the sum of squares, so they merge into ridges without plateaus or
     * creases. At 30 blocks tall (the Shire's) the steepest slope is about 0.7 blocks per block: steep, round hills
     * whose every step is a grass edge (Aaron 2026-11-14). Unlike noise hills it never dips
     * under the biome's ground, so it makes no ponds, and it needs no seed: the same hills in every world, and reliable.
     * Tuned on a shaded preview of 1.5 km (2026-11-14).
     */
    static double downs(int x, int z) {
        int cx = Math.floorDiv(x, DOWNS_CELL);
        int cz = Math.floorDiv(z, DOWNS_CELL);
        double sum = 0;
        // 5 x 5 cells: a long hill reaches up to 1.44 cells from its middle, which can be in the next cell but one
        for (int i = -2; i <= 2; i++) {
            for (int k = -2; k <= 2; k++) {
                long h = mix((cx + i) * 0x9E3779B97F4A7C15L ^ (cz + k) * 0xC2B2AE3D27D4EB4FL ^ 0x5348495245L);
                if (unit(h, 0) < 0.2) {
                    continue; // a meadow
                }
                double hx = (cx + i + 0.15 + 0.7 * unit(h, 1)) * DOWNS_CELL;
                double hz = (cz + k + 0.15 + 0.7 * unit(h, 2)) * DOWNS_CELL;
                double radius = DOWNS_CELL * (0.5 + 0.3 * unit(h, 3));
                double height = 0.55 + 0.45 * unit(h, 4);
                double turn = Math.PI * unit(h, 5);
                double stretch = 1 + 0.6 * unit(h, 6);
                double dx = x - hx;
                double dz = z - hz;
                double along = (dx * Math.cos(turn) + dz * Math.sin(turn)) / (radius * stretch);
                double across = (-dx * Math.sin(turn) + dz * Math.cos(turn)) / radius;
                double r2 = along * along + across * across;
                if (r2 < 1) {
                    double u = 1 - r2;
                    double hill = height * u * u;
                    sum += hill * hill;
                }
            }
        }
        return Math.sqrt(sum);
    }

    private static long mix(long h) {
        h ^= h >>> 33;
        h *= 0xFF51AFD7ED558CCDL;
        h ^= h >>> 33;
        h *= 0xC4CEB9FE1A85EC53L;
        return h ^ (h >>> 33);
    }

    /** The map's 64-bit mixer, for the planners in this package. */
    public static long mixHash(long h) {
        return mix(h);
    }

    /** The {@code n}th number in [0, 1) drawn from hash {@code h}. */
    private static double unit(long h, int n) {
        return (mix(h + n * 0x632BE59BD9B4E019L) >>> 11) * 0x1.0p-53;
    }

    /** The lava level of a volcano's crater at a block column (LOTR's getLavaHeight), or 0. */
    public int lavaAt(int blockX, int blockZ) {
        for (Mountain m : mountains) {
            if (m.lava > 0 && m.distance(blockX, blockZ) < m.crater + 6) {
                return m.lava;
            }
        }
        return 0;
    }

    /** The four map pixels the smoothing reads at a wobbled position (with blur 0 these are all it reads). */
    private int[] corners(double wx, double wz) {
        int x0 = (int) Math.floor(wx / blocksPerPixel + originX - 0.5);
        int z0 = (int) Math.floor(wz / blocksPerPixel + originZ - 0.5);
        return new int[] { pixelIndex(x0, z0), pixelIndex(x0 + 1, z0), pixelIndex(x0, z0 + 1),
                pixelIndex(x0 + 1, z0 + 1) };
    }

    /** The smoothed height's slope (blocks of height per block) at a wobbled position. */
    private double smoothedSlope(double wx, double wz) {
        double gx = smoothed(wx + 2, wz, biomeHeights) - smoothed(wx - 2, wz, biomeHeights);
        double gz = smoothed(wx, wz + 2, biomeHeights) - smoothed(wx, wz - 2, biomeHeights);
        return Math.max(0.02, Math.sqrt(gx * gx + gz * gz) / 4);
    }

    /** The wall ({@link Walls}) whose line passes near a wobbled position, or null. */
    private Walls.At wallAt(double wx, double wz) {
        if (!walls.any()) {
            return null;
        }
        int[] c = corners(wx, wz);
        Walls.At probe = walls.at(c, biomeHeights, 0);
        if (probe == null) {
            return null;
        }
        Walls.Kind k = probe.kind();
        double n = valueNoise(wx / k.wiggleScale(), wz / k.wiggleScale(), mix(seed() ^ 0x57414C4CL) + k.index());
        return walls.at(c, biomeHeights, n);
    }

    /** Signed blocks from a wall's line (on the high side positive). */
    private double wallDistance(Walls.At at, double base, double wx, double wz) {
        return (base - at.line()) / smoothedSlope(wx, wz);
    }

    /** The ground by a wall: lifted to its top on the high side, the floor pulled down on the low side. */
    private double wallGround(double ground, double base, Walls.At at, double wx, double wz) {
        Walls.Kind k = at.kind();
        double d = wallDistance(at, base, wx, wz);
        if (d >= 0) {
            double edge = Math.min(1, d / k.face());
            edge = edge * edge * (3 - 2 * edge);
            double lift = Math.max(0, 1 - d / k.inland());
            lift = lift * lift * (3 - 2 * lift);
            double target = ground + (at.top() - ground) * lift;
            return target > ground ? ground + edge * (target - ground) : ground;
        }
        if (ground <= at.floorHeight() || k.floor() <= 0) {
            return ground;
        }
        double pull = Math.min(1, -d / k.face());
        pull = pull * pull * (3 - 2 * pull);
        return ground - k.floor() * pull * (ground - at.floorHeight());
    }

    /** How much the hills are calmed by a wall: near its line on either side. */
    private double wallCalm(Walls.At at, double base, double wx, double wz) {
        Walls.Kind k = at.kind();
        double d = Math.abs(wallDistance(at, base, wx, wz));
        double w = Math.max(0, 1 - d / k.inland());
        return k.calm() * w * w * (3 - 2 * w);
    }

    /** How strongly a small river runs in a canyon here (0..1): the canyon biomes, in seeded stretches. */
    private double canyonAt(double wx, double wz) {
        if (canyons == null) {
            return 0;
        }
        double share = smoothed(wx, wz, canyonTable);
        if (share <= 0) {
            return 0;
        }
        double m = valueNoise(wx / canyons[0], wz / canyons[0], mix(seed() ^ 0x43414E59L));
        double t = Math.max(0, Math.min(1, (m - canyons[1]) / canyons[2]));
        return share * t * t * (3 - 2 * t);
    }

    /** A canyon river's ground at {@code d} river widths: the channel, a sheer wall, a lifted rim easing back. */
    private double canyonGround(double ground, double d, double wx, double wz) {
        double wall = canyons[3];
        double rim = canyons[4];
        double lift = canyons[5] + (canyons[6] - canyons[5])
                * (0.5 + 0.5 * valueNoise(wx / canyons[7], wz / canyons[7], mix(seed() ^ 0x4C494654L)));
        double top = ground + lift;
        if (d <= 1) {
            return rivers.carve(ground, d);
        }
        if (d < wall) {
            double t = (d - 1) / (wall - 1);
            return rivers.minHeight() + (top - rivers.minHeight()) * t * t * (3 - 2 * t);
        }
        if (d < rim) {
            double t = (d - wall) / (rim - wall);
            return ground + lift * (1 - t * t * (3 - 2 * t));
        }
        return ground;
    }

    /**
     * A column's sea cliff ({@link Coasts}): how strongly it lies on a cliff stretch (0..1), the smoothed height of
     * its shore line, its top and the land's own height. Null off the cliff stretches, on land that never gets a
     * cliff (marshes, ranges) and where a river breaks through.
     */
    record Cliff(double strength, double cut, double top, double land) {}

    private Cliff cliffAt(int px, int pz, double wx, double wz, double base) {
        Coasts.Cliffs c = coasts.cliffs();
        if (c == null || !coasts.coastal(px, pz)) {
            return null;
        }
        int land = pixelIndex(px, pz);
        if (land != oceanIndex && coasts.beachOf(land) < 0) {
            return null;
        }
        long salt = mix(seed() ^ 0x434C494646L);
        double m = valueNoise(wx / c.scale(), wz / c.scale(), salt);
        double strength = Math.max(0, Math.min(1, (m - c.threshold()) / c.blend()));
        strength = strength * strength * (3 - 2 * strength) * (1 - riverCut(wx, wz, base));
        if (strength <= 0) {
            return null;
        }
        double sea = seaLevel();
        double cut = sea + c.cut() + c.wiggle() * valueNoise(wx / c.wiggleScale(), wz / c.wiggleScale(), salt * 31 + 7);
        double landHeight = Math.max(land == oceanIndex ? sea + 4 : biomeHeights[land], cut + 4);
        double top = Math.max(landHeight, sea + c.minHeight())
                + c.extra() * (0.5 + 0.5 * valueNoise(wx / c.heightScale(), wz / c.heightScale(), salt * 17 + 3))
                + c.rough() * valueNoise(wx / c.roughScale(), wz / c.roughScale(), salt * 13 + 5);
        return new Cliff(strength, cut, top, landHeight);
    }

    /**
     * A designed steep place a column belongs to: a sea cliff, a wall ({@link Walls}: Rivendell, the river gorges) or a
     * canyon river; its kind ("sea_cliff", the wall's name, "canyon"), how strongly (0..1) and its waterfalls per chunk.
     */
    public record Steep(String kind, double strength, double falls) {}

    /** The designed steep place at a column ({@link Steep}), or null: natural slopes are left alone. */
    public Steep steepAt(int blockX, int blockZ) {
        if (landmarks.any()) {
            Landmarks.Geo g = landmarks.at(blockX, blockZ);
            if (g != null && g.landmark().steep(g)) {
                return new Steep(g.landmark().name(), 1, g.landmark().seep());
            }
        }
        double wx = wobbledX(blockX, blockZ);
        double wz = wobbledZ(blockX, blockZ);
        int px = (int) Math.floor(wx / blocksPerPixel + originX);
        int pz = (int) Math.floor(wz / blocksPerPixel + originZ);
        double base = smoothed(wx, wz, biomeHeights);
        Walls.At wall = wallAt(wx, wz);
        if (wall != null && Math.abs(wallDistance(wall, base, wx, wz)) < wall.kind().inland()) {
            return new Steep(wall.kind().name(), 1, wall.kind().falls());
        }
        Cliff cl = cliffAt(px, pz, wx, wz, base);
        if (cl != null && cl.strength() > 0.3) {
            return new Steep("sea_cliff", cl.strength(), 0.06);
        }
        if (canyons != null && rivers != null) {
            double canyon = canyonAt(wx, wz) * rivers.strength(base);
            if (canyon > 0.3 && rivers.reach(wx, wz) < canyons[4]) {
                return new Steep("canyon", canyon, 0.5);
            }
        }
        return null;
    }

    /** How strongly a small river runs in a canyon at a column (0..1, 0 away from canyon country). For tests. */
    public double canyonStrengthAt(int blockX, int blockZ) {
        return canyonAt(wobbledX(blockX, blockZ), wobbledZ(blockX, blockZ));
    }

    /** The name of the wall whose line lies within {@code blocks} of a column, or null. For tests and tools. */
    public String wallNear(int blockX, int blockZ, double blocks) {
        double wx = wobbledX(blockX, blockZ);
        double wz = wobbledZ(blockX, blockZ);
        Walls.At wall = wallAt(wx, wz);
        return wall != null && Math.abs(wallDistance(wall, smoothed(wx, wz, biomeHeights), wx, wz)) <= blocks
                ? wall.kind().name() : null;
    }

    /** How strongly a column lies on a sea cliff stretch, 0..1 (0 off the coast). For tests and tools. */
    public double seaCliffAt(int blockX, int blockZ) {
        double wx = wobbledX(blockX, blockZ);
        double wz = wobbledZ(blockX, blockZ);
        Cliff cl = cliffAt((int) Math.floor(wx / blocksPerPixel + originX),
                (int) Math.floor(wz / blocksPerPixel + originZ), wx, wz, smoothed(wx, wz, biomeHeights));
        return cl == null ? 0 : cl.strength();
    }

    /**
     * Blocks from a cliff's shore line (landward positive): the smoothed height's distance from the cut over its
     * slope there, so the face is as sharp at a narrow inlet as on an open coast.
     */
    private double shoreDistance(Cliff cl, double base, double wx, double wz) {
        double gx = smoothed(wx + 2, wz, biomeHeights) - smoothed(wx - 2, wz, biomeHeights);
        double gz = smoothed(wx, wz + 2, biomeHeights) - smoothed(wx, wz - 2, biomeHeights);
        double slope = Math.max(0.02, Math.sqrt(gx * gx + gz * gz) / 4);
        return (base - cl.cut()) / slope;
    }

    /** How much a cliff lifts a column on its land side: 1 at the shore line, easing to 0 inland. */
    private double cliffLift(double distance) {
        double w = Math.max(0, 1 - distance / coasts.cliffs().inland());
        return w * w * (3 - 2 * w);
    }

    /** The ground of a sea cliff stretch: lifted to the cliff's top on the land side, sea stacks offshore. */
    private double cliffGround(double ground, double base, Cliff cl, int blockX, int blockZ, double wx, double wz) {
        Coasts.Cliffs c = coasts.cliffs();
        if (base >= cl.cut()) {
            double distance = shoreDistance(cl, base, wx, wz);
            double edge = Math.min(1, distance / c.face());
            edge = edge * edge * (3 - 2 * edge);
            double target = ground + (cl.top() - ground) * cliffLift(distance);
            return target > ground ? ground + cl.strength() * edge * (target - ground) : ground;
        }
        // offshore: a sea stack in this cell or a neighbour, standing where the cliff is strong
        int cell = c.stackCell();
        int cx = Math.floorDiv(blockX, cell);
        int cz = Math.floorDiv(blockZ, cell);
        long salt = mix(seed() ^ 0x535441434BL);
        for (int i = -1; i <= 1; i++) {
            for (int k = -1; k <= 1; k++) {
                long h = mix((cx + i) * 0x9E3779B97F4A7C15L ^ (cz + k) * 0xC2B2AE3D27D4EB4FL ^ salt);
                if (unit(h, 0) >= c.stackChance()) {
                    continue;
                }
                double sx = (cx + i + 0.2 + 0.6 * unit(h, 1)) * cell;
                double sz = (cz + k + 0.2 + 0.6 * unit(h, 2)) * cell;
                double r = c.stackMin() + (c.stackMax() - c.stackMin()) * unit(h, 3);
                double d = Math.sqrt((blockX - sx) * (blockX - sx) + (blockZ - sz) * (blockZ - sz));
                if (d > r) {
                    continue;
                }
                double swx = wobbledX((int) sx, (int) sz);
                double swz = wobbledZ((int) sx, (int) sz);
                double sbase = smoothed(swx, swz, biomeHeights);
                Cliff at = cliffAt((int) Math.floor(swx / blocksPerPixel + originX),
                        (int) Math.floor(swz / blocksPerPixel + originZ), swx, swz, sbase);
                if (at == null || at.strength() < 0.6) {
                    continue;
                }
                double off = -shoreDistance(at, sbase, swx, swz);
                if (off < c.offshoreMin() || off > c.offshoreMax()) {
                    continue;
                }
                double peak = seaLevel() + (at.top() - seaLevel()) * (0.55 + 0.4 * unit(h, 4));
                double t = d / r;
                ground = Math.max(ground, peak - (peak - (seaLevel() - 3)) * Math.pow(t, 6));
            }
        }
        return ground;
    }

    private double riverCut(double wx, double wz, double ground) {
        if (rivers == null) {
            return 0;
        }
        double strength = rivers.strength(ground);
        return strength == 0 ? 0 : strength * rivers.cut(rivers.reach(wx, wz));
    }

    /**
     * Read between the four nearest pixel centres with smoothstep weights (no creases along the pixel grid), at the
     * same wobbled position the biome lookup uses, so a river's water lines up with the river biome.
     */
    private double smoothed(double wx, double wz, float[] table) {
        double fx = wx / blocksPerPixel + originX - 0.5;
        double fz = wz / blocksPerPixel + originZ - 0.5;
        int x0 = (int) Math.floor(fx);
        int z0 = (int) Math.floor(fz);
        double tx = smooth(fx - x0);
        double tz = smooth(fz - z0);
        double a = blurred(x0, z0, table);
        double b = blurred(x0 + 1, z0, table);
        double c = blurred(x0, z0 + 1, table);
        double d = blurred(x0 + 1, z0 + 1, table);
        double top = a + (b - a) * tx;
        double bottom = c + (d - c) * tx;
        return top + (bottom - top) * tz;
    }

    private double blurred(int px, int pz, float[] table) {
        if (blur == 0) {
            return table[pixelIndex(px, pz)];
        }
        double sum = 0;
        for (int dz = -blur; dz <= blur; dz++) {
            for (int dx = -blur; dx <= blur; dx++) {
                sum += table[pixelIndex(px + dx, pz + dz)];
            }
        }
        int side = blur * 2 + 1;
        return sum / (side * side);
    }

    /** Smooth value noise in [-1, 1]: a 64-block and a 16-block octave. */
    private static double wobble(int x, int z, long salt) {
        return valueNoise(x / 64.0, z / 64.0, salt) * 0.7 + valueNoise(x / 16.0, z / 16.0, salt * 31) * 0.3;
    }

    static double valueNoise(double x, double z, long salt) {
        int x0 = (int) Math.floor(x);
        int z0 = (int) Math.floor(z);
        double tx = smooth(x - x0);
        double tz = smooth(z - z0);
        double a = hash(x0, z0, salt);
        double b = hash(x0 + 1, z0, salt);
        double c = hash(x0, z0 + 1, salt);
        double d = hash(x0 + 1, z0 + 1, salt);
        double top = a + (b - a) * tx;
        double bottom = c + (d - c) * tx;
        return top + (bottom - top) * tz;
    }

    private static double smooth(double t) {
        return t * t * (3 - 2 * t);
    }

    private static double hash(int x, int z, long salt) {
        long h = x * 0x9E3779B97F4A7C15L ^ z * 0xC2B2AE3D27D4EB4FL ^ salt;
        h ^= h >>> 33;
        h *= 0xFF51AFD7ED558CCDL;
        h ^= h >>> 33;
        return ((h >>> 11) * 0x1.0p-53) * 2 - 1;
    }

    /** Test hook: a map built from a JSON settings object and pixels, without the bundled files. */
    public static MiddleEarthMap of(JsonObject settings, byte[] pixels) {
        return new MiddleEarthMap(settings, pixels, null);
    }

    /** Test hook: as {@link #of(JsonObject, byte[])}, with a region layer (regions.json's object). */
    public static MiddleEarthMap of(JsonObject settings, byte[] pixels, JsonObject regions) {
        return new MiddleEarthMap(settings, pixels, regions);
    }
}
