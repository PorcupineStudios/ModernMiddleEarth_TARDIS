package com.porcupinestudios.stormlight.world;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.levelgen.synth.SimplexNoise;

/**
 * The Shattered Plains: plateaus split by chasms that radiate from Narak as if something struck the centre, different
 * in every world seed. Data: {@code roshar_map.json} {@code shattered_plains}. Three kinds of crack, all pure functions
 * of (seed, x, z), so worldgen, tests and (later) the map screen agree:
 * <ul>
 * <li><b>spokes</b>: the borders between 5 to 8 seeded sectors, running out from the centre;</li>
 * <li><b>major chasms</b>: edges of a Voronoi diagram in log-polar space (angle, log radius), so cells grow outward
 * and the pattern reads as rings and spokes;</li>
 * <li><b>minor chasms</b>: edges of a plain Voronoi diagram that cuts the big cells into plateaus a few hundred blocks
 * across, narrow enough to bridge; a seeded share of big cells stay whole, great plateaus among the small.</li>
 * </ul>
 * Each plateau has a seeded height tier and kind (its biome); some are tilted slabs, some carry spires; the core round
 * Narak is one high plateau; towards the rim the chasms grow shallow and the tiers flatten into the plains round them.
 * {@link #density} gives the rock in 3D: undercut walls, strata ledges, swaying slot canyons, rock bridges.
 */
public final class ShatteredPlains {
    /** What a column is: the crack it is nearest, how far into it (t below 1 is in the chasm), and its plateau. */
    public record Sample(double t, double depth, long plateau, boolean core, double fade, double r,
                         double edge, double halfWidth, double side, long edgeId, boolean slot,
                         double cellX, double cellZ, boolean great, double along) {
        public boolean inChasm() {
            return t < 1 && fade > 0.05;
        }
    }

    private static volatile long worldSeed = Long.MIN_VALUE;
    private static volatile ShatteredPlains current;

    private final long seed;
    private final double cx;
    private final double cz;
    private final double radius;
    private final double core;
    private final double fadeFrom;
    private final double fadeTo;
    private final int sectors;
    private final double rotation;
    private final double sectorAngle;
    private final double[] spokeHalfWidth;
    private final int columns;
    private final double logCell;
    private final double jitter;
    private final double[] majorHalfWidth;
    private final double majorDepth;
    private final double minorCell;
    private final double[] minorHalfWidth;
    private final double minorDepth;
    private final double greatShare;
    private final double spokeDepth;
    private final double tierStep;
    private final int tierCount;
    private final double coreLift;
    private final double wallNoise;
    private final double lip, undercut, foot, strataBand, strataAmp, swayAmp, swayLen;
    private final double bridgeSpacing, bridgeShare;
    private final double[] bridgeWidth, bridgeDepth, bridgeThickness;
    private final double tiltShare, tiltMax, tiltStep, spireShare;
    private final double[] tiltSlope, spireHeight, spireRadius;
    private final SimplexNoise noise;
    private final List<ResourceLocation> kinds = new ArrayList<>();
    private final List<Integer> kindWeights = new ArrayList<>();
    private final int weightTotal;
    private final ResourceLocation chasmBiome;
    private final ResourceLocation coreBiome;

    /** The world seed, set when a server starts; before that (or with no server) the map's own seed. */
    public static void setWorldSeed(long seed) {
        worldSeed = seed;
        current = null;
    }

    public static ShatteredPlains current() {
        ShatteredPlains c = current;
        if (c == null) {
            RosharMap map = RosharMap.get();
            long s = worldSeed == Long.MIN_VALUE ? map.json().getAsJsonObject("noise").get("seed").getAsLong() : worldSeed;
            c = new ShatteredPlains(s, map);
            current = c;
        }
        return c;
    }

    public ShatteredPlains(long seed, RosharMap map) {
        this.seed = seed;
        JsonObject j = map.json().getAsJsonObject("shattered_plains");
        JsonArray centre = j.getAsJsonArray("center");
        double[] c = map.blockAt(centre.get(0).getAsDouble(), centre.get(1).getAsDouble());
        this.cx = c[0];
        this.cz = c[1];
        this.radius = j.get("radius_blocks").getAsDouble();
        this.core = j.get("core_radius").getAsDouble() * radius;
        JsonArray fade = j.getAsJsonArray("rim_fade");
        this.fadeFrom = fade.get(0).getAsDouble() * radius;
        this.fadeTo = fade.get(1).getAsDouble() * radius;
        RandomSource random = RandomSource.create(mix(seed, 0x5A77E2EDL));
        JsonObject spokes = j.getAsJsonObject("spokes");
        JsonArray sectorRange = spokes.getAsJsonArray("sectors");
        this.sectors = sectorRange.get(0).getAsInt()
                + random.nextInt(sectorRange.get(1).getAsInt() - sectorRange.get(0).getAsInt() + 1);
        this.sectorAngle = 2 * Math.PI / sectors;
        this.rotation = random.nextDouble() * sectorAngle;
        this.spokeHalfWidth = new double[sectors];
        JsonArray shw = spokes.getAsJsonArray("half_width");
        for (int i = 0; i < sectors; i++) {
            spokeHalfWidth[i] = Mth.lerp(random.nextDouble(), shw.get(0).getAsDouble(), shw.get(1).getAsDouble());
        }
        this.spokeDepth = spokes.get("depth").getAsDouble();
        JsonObject major = j.getAsJsonObject("major");
        this.columns = Math.max(6, (int) Math.round(2 * Math.PI / major.get("cell").getAsDouble()));
        this.logCell = 2 * Math.PI / columns;
        JsonArray jr = major.getAsJsonArray("jitter");
        // how shattered: some seeds near-regular, some chaotic
        this.jitter = Mth.lerp(random.nextDouble(), jr.get(0).getAsDouble(), jr.get(1).getAsDouble());
        this.majorHalfWidth = range(major.getAsJsonArray("half_width"));
        this.majorDepth = major.get("depth").getAsDouble();
        JsonObject minor = j.getAsJsonObject("minor");
        this.minorCell = minor.get("cell_blocks").getAsDouble();
        this.minorHalfWidth = range(minor.getAsJsonArray("half_width"));
        this.minorDepth = minor.get("depth").getAsDouble();
        this.greatShare = minor.get("great_plateau_share").getAsDouble();
        JsonObject tiers = j.getAsJsonObject("tiers");
        this.tierStep = tiers.get("step").getAsDouble();
        this.tierCount = tiers.get("count").getAsInt();
        this.coreLift = j.get("core_lift").getAsDouble();
        this.wallNoise = j.get("wall_noise").getAsDouble();
        JsonObject shape = j.getAsJsonObject("shape");
        this.lip = shape.get("lip").getAsDouble();
        this.undercut = shape.get("undercut").getAsDouble();
        this.foot = shape.get("foot").getAsDouble();
        this.strataBand = shape.get("strata_band").getAsDouble();
        this.strataAmp = shape.get("strata_amp").getAsDouble();
        this.swayAmp = shape.get("sway").getAsDouble();
        this.swayLen = shape.get("sway_length").getAsDouble();
        JsonObject bridges = shape.getAsJsonObject("bridges");
        this.bridgeSpacing = bridges.get("spacing").getAsDouble();
        this.bridgeShare = bridges.get("share").getAsDouble();
        this.bridgeWidth = range(bridges.getAsJsonArray("width"));
        this.bridgeDepth = range(bridges.getAsJsonArray("depth"));
        this.bridgeThickness = range(bridges.getAsJsonArray("thickness"));
        this.tiltShare = shape.get("tilt_share").getAsDouble();
        this.tiltSlope = range(shape.getAsJsonArray("tilt_slope"));
        this.tiltMax = shape.get("tilt_max").getAsDouble();
        this.tiltStep = shape.get("tilt_step").getAsDouble();
        this.spireShare = shape.get("spire_share").getAsDouble();
        this.spireHeight = range(shape.getAsJsonArray("spire_height"));
        this.spireRadius = range(shape.getAsJsonArray("spire_radius"));
        this.noise = new SimplexNoise(RandomSource.create(mix(seed, 0xC4A5ED)));
        int total = 0;
        for (JsonElement e : j.getAsJsonArray("kinds")) {
            JsonObject k = e.getAsJsonObject();
            kinds.add(ResourceLocation.parse(k.get("biome").getAsString()));
            total += k.get("weight").getAsInt();
            kindWeights.add(total);
        }
        this.weightTotal = total;
        this.chasmBiome = ResourceLocation.parse(j.get("chasm_biome").getAsString());
        this.coreBiome = ResourceLocation.parse(j.get("core_biome").getAsString());
    }

    private static double[] range(JsonArray a) {
        return new double[] {a.get(0).getAsDouble(), a.get(1).getAsDouble()};
    }

    public long seed() {
        return seed;
    }

    public int sectors() {
        return sectors;
    }

    public double centerX() {
        return cx;
    }

    public double centerZ() {
        return cz;
    }

    public double radius() {
        return radius;
    }

    public List<ResourceLocation> kinds() {
        return kinds;
    }

    public ResourceLocation chasmBiome() {
        return chasmBiome;
    }

    public ResourceLocation coreBiome() {
        return coreBiome;
    }

    /** Whether a column is near enough to the plains to be shaped by them. */
    public boolean near(double x, double z) {
        return Math.abs(x - cx) < fadeTo && Math.abs(z - cz) < fadeTo;
    }

    public Sample sample(double x, double z) {
        double dx = x - cx;
        double dz = z - cz;
        double r = Math.sqrt(dx * dx + dz * dz);
        double fade = 1 - Mth.clamp((r - fadeFrom) / (fadeTo - fadeFrom), 0, 1);
        fade = fade * fade * (3 - 2 * fade);
        if (r < core) {
            return new Sample(99, 0, 1, true, fade, r, 1e9, 1, 1, 0, false, cx, cz, true, 0);
        }
        double wobble = wallNoise * noise.getValue(x / 23.0, z / 23.0);
        double theta = Mth.positiveModulo(Math.atan2(dz, dx) + rotation, 2 * Math.PI);
        int sector = Math.min(sectors - 1, (int) (theta / sectorAngle));
        double phi = theta - sector * sectorAngle;
        // spokes: the sector borders, widening a little outward
        double edgeSpoke = r * Math.min(phi, sectorAngle - phi) + wobble;
        int spokeSector = phi < sectorAngle / 2 ? sector : (sector + 1) % sectors;
        double tSpoke = edgeSpoke / (spokeHalfWidth[spokeSector] * (0.7 + 0.5 * Math.min(1, r / radius)));

        // major chasms: Voronoi in log-polar space (angle, log r), measured back in blocks
        double u = theta / logCell;
        double v = Math.log(r) / logCell;
        double[] maj = voronoi(u, v, columns, 1, jitter);
        double edgeMajor = maj[0] * logCell * r + wobble;
        long majorId = (long) maj[1];
        double hwMajor = Mth.lerp(unit(mix(seed, (long) maj[2])), majorHalfWidth[0], majorHalfWidth[1]);
        double tMajor = edgeMajor / hwMajor;

        // minor chasms: plain Voronoi, a few hundred blocks a cell
        double[] min = voronoi(x / minorCell, z / minorCell, 0, 2, 0.85);
        double edgeMinor = min[0] * minorCell + wobble;
        long minorId = (long) min[1];
        double hwMinor = Mth.lerp(unit(mix(seed, (long) min[2])), minorHalfWidth[0], minorHalfWidth[1]);
        double tMinor = edgeMinor / hwMinor;
        // some big cells are never split: great plateaus among the small ones
        if (unit(mix(seed ^ 0x6EA7L, majorId)) < greatShare) {
            tMinor = Double.MAX_VALUE;
            minorId = 0;
        }

        double t = tMajor;
        double depth = majorDepth;
        double edge = edgeMajor, hw = hwMajor, side = maj[5];
        long edgeId = (long) maj[2];
        boolean slot = false;
        if (tSpoke < t) {
            t = tSpoke;
            depth = spokeDepth;
            edge = edgeSpoke;
            hw = tSpoke == 0 ? 1 : edgeSpoke / tSpoke;
            side = phi < sectorAngle / 2 ? -1 : 1;
            edgeId = 0x5B0CEL + spokeSector;
        }
        if (tMinor < t) {
            t = tMinor;
            depth = minorDepth;
            edge = edgeMinor;
            hw = hwMinor;
            side = min[5];
            edgeId = (long) min[2];
            slot = true;
        }
        boolean great = minorId == 0;
        long plateau = mix(mix(seed, majorId), minorId) | 2; // never 1, the core
        return new Sample(t, depth, plateau, false, fade, r, edge, hw, side, edgeId, slot,
                min[3] * minorCell, min[4] * minorCell, great, min[6] * minorCell);
    }

    /**
     * The surface over the plains: plateau tops at their tier, chasm floors sunk below, sheer walls between (the
     * last tenth of the crack's half-width). {@code base} is the map's ground height there.
     */
    public double surface(double x, double z, double base) {
        Sample s = sample(x, z);
        if (s.fade() <= 0) {
            return base;
        }
        if (s.core()) {
            return base + coreLift * s.fade();
        }
        double top = top(s, x, z, base);
        if (s.t() >= 1) {
            return top;
        }
        // the floor's roughness fades with the depth, so the rim path meets the land exactly at the plains' edge
        double floor = base - (s.depth() - 1.5 * noise.getValue(x / 11.0, z / 11.0)) * s.fade();
        double w = Mth.clamp((s.t() - 0.88) / 0.12, 0, 1);
        return Mth.lerp(w * w, floor, top);
    }

    /**
     * A plateau's top. Most are flat at their tier; a seeded share are slabs tilted up out of the plain, rising in
     * steps toward one side to a prow (only plateaus cut by minor chasms, so a slab is a few hundred blocks across).
     */
    public double top(Sample s, double x, double z, double base) {
        // gentle relief across a plateau's top: shallow swells and hollows where crem collects
        double top = base + tier(s.plateau()) * s.fade() + 1.0 * noise.getValue(x / 61.0, z / 61.0) * s.fade();
        if (!tilted(s)) {
            return top;
        }
        double angle = unit(mix(s.plateau(), 0xD1A0L)) * 2 * Math.PI;
        double proj = (x - s.cellX()) * Math.cos(angle) + (z - s.cellZ()) * Math.sin(angle);
        double slope = Mth.lerp(unit(mix(s.plateau(), 0x51DEL)), tiltSlope[0], tiltSlope[1]);
        double rise = Mth.clamp((proj + minorCell * 0.15) * slope, 0, tiltMax);
        return top + Math.floor(rise / tiltStep) * tiltStep * s.fade();
    }

    /** Whether a plateau is a tilted slab. */
    public boolean tilted(Sample s) {
        return !s.core() && !s.great() && unit(mix(s.plateau(), 0x7117L)) < tiltShare;
    }

    /** Whether a plateau carries a spire, and its height and radius (from the plateau's seed). */
    private double[] spire(Sample s) {
        if (s.great() || unit(mix(s.plateau(), 0x5917EL)) >= spireShare) {
            return null;
        }
        double h = Mth.lerp(unit(mix(s.plateau(), 0x4E16L)), spireHeight[0], spireHeight[1]);
        double r = Mth.lerp(unit(mix(s.plateau(), 0x4AD1L)), spireRadius[0], spireRadius[1]);
        return new double[] {h, r};
    }

    /**
     * The plains in three dimensions, in blocks (positive is rock): plateau tops, chasm floors, and between them walls
     * that are not straight. A chasm's half-width changes with height: a lip that overhangs at the top, an undercut
     * waist, a narrower floor; every strata band steps the wall in or out (ledges and overhangs); slot canyons sway
     * from side to side as they rise; rock bridges hang across the narrow chasms near the top; spires stand on some
     * plateaus. {@code base} is the map's ground height at the column, {@code s} its {@link #sample}.
     */
    public double density(Sample s, double x, double y, double z, double base) {
        if (s.fade() <= 0) {
            return base - y;
        }
        if (s.core()) {
            return base + coreLift * s.fade() - y;
        }
        double top = top(s, x, z, base);
        double rock = top - y;
        double[] spire = spire(s);
        if (spire != null) {
            double k = Mth.clamp((y - top) / spire[0], 0, 1);
            double radius = spire[1] * Math.pow(1 - k, 1.3) + (y < top + 4 ? 3 : 0);
            // rough sides, but never so rough near the thin top that a lump breaks off
            double rough = Math.min(1.5, 0.25 * radius);
            double d = Math.hypot(x - s.cellX(), z - s.cellZ()) + rough * noise.getValue(x / 5.0, y / 7.0, z / 5.0);
            rock = Math.max(rock, Math.min(radius - d, top + spire[0] - y));
        }
        if (s.t() > 2.2) {
            return rock;
        }
        // the floor's roughness fades with the depth, so the rim path meets the land exactly at the plains' edge
        double floor = base - (s.depth() - 1.5 * noise.getValue(x / 11.0, z / 11.0)) * s.fade();
        if (y <= floor) {
            return Math.min(rock, floor - y + 0.5);
        }
        double frac = Mth.clamp((top - y) / Math.max(1, top - floor), 0, 1); // 0 at the lip, 1 at the floor
        // the wall's profile down the chasm: overhanging lip, undercut waist, narrower floor
        double profile = frac < 0.55 ? Mth.lerp(frac / 0.55, lip, undercut) : Mth.lerp((frac - 0.55) / 0.45, undercut, foot);
        int band = Mth.floor(y / strataBand);
        double strata = (unit(mix(s.edgeId() * 31 + band, seed)) - 0.5) * 2 * strataAmp;
        // towards the rim the floor rises and the walls sink, but the chasm keeps most of its width: a sloping path
        // down into the plains from the land round them, never a crack that pinches shut
        double hw = s.halfWidth() * profile * (0.4 + 0.6 * s.fade()) + strata;
        double sway = 0;
        if (s.slot()) {
            double phase = unit(mix(s.edgeId(), 0x5EA1L)) * 2 * Math.PI;
            sway = swayAmp * s.halfWidth() * Math.sin(y / swayLen + phase);
        }
        // across the chasm from this side's wall (negative past the middle); each side keeps only its own rock, so a
        // swaying canyon never carries rock over from the far side where it would hang over nothing
        double across = s.edge() + s.side() * sway;
        double wall = across - hw;
        double solid = Math.min(rock, wall);
        // rock bridges across the narrow chasms: a span the whole way across at one place along the crack, a little
        // below the plain, so both ends sit in the walls
        if (s.slot()) {
            double bridge = bridge(s, y, base);
            if (bridge > 0) {
                solid = Math.max(solid, Math.min(rock, bridge));
            }
        }
        return solid;
    }

    /**
     * A rock bridge's density at a column of a slot canyon (positive inside it): bridges stand every
     * {@code bridge_spacing} blocks along a crack where the crack's seed says so, each a few blocks wide and thick, its
     * top {@code bridge_depth} below the plain. The column's place along the crack is the same from both walls.
     */
    private double bridge(Sample s, double y, double base) {
        int slotIndex = Mth.floor(s.along() / bridgeSpacing);
        long h = mix(s.edgeId() * 977 + slotIndex, seed ^ 0xB121D6EL);
        if (unit(h) >= bridgeShare || s.fade() < 0.6) {
            return -1;
        }
        double centre = (slotIndex + 0.2 + 0.6 * unit(h * 31 + 1)) * bridgeSpacing;
        double half = Mth.lerp(unit(h * 31 + 2), bridgeWidth[0], bridgeWidth[1]) / 2;
        double topY = base - Mth.lerp(unit(h * 31 + 3), bridgeDepth[0], bridgeDepth[1]);
        double thick = Mth.lerp(unit(h * 31 + 4), bridgeThickness[0], bridgeThickness[1]);
        double inLength = half - Math.abs(s.along() - centre);
        // arched underneath: thicker at the walls than in the middle
        double sag = Math.min(1, s.edge() / Math.max(1, s.halfWidth()));
        double inHeight = Math.min(topY - y, y - (topY - thick - 2 * sag));
        return Math.min(inLength, inHeight + 0.5);
    }

    /** The most a column of the plains rises above its map height (blocks): top tier, tilt, spire, core. */
    public double maxRise() {
        return tierStep * (tierCount - 1) + tiltMax + spireHeight[1] + coreLift + 4;
    }

    /** The deepest a chasm floor sinks below its map height (blocks). */
    public double maxDepth() {
        return Math.max(spokeDepth, Math.max(majorDepth, minorDepth)) + 4;
    }

    /** A plateau's height above the plains, in steps. */
    public double tier(long plateau) {
        return tierStep * Math.floorMod(plateau >>> 7, tierCount);
    }

    /** The biome id a column has, or null to keep the map's. */
    public ResourceLocation biome(double x, double z) {
        Sample s = sample(x, z);
        if (s.fade() < 0.2) {
            return null;
        }
        if (s.core()) {
            return coreBiome;
        }
        if (s.t() < 1.15) {
            return chasmBiome;
        }
        return kinds.get(kindIndex(s.plateau()));
    }

    /** Which of {@link #kinds()} a plateau is (its biome). */
    public int kindIndex(long plateau) {
        int pick = (int) Math.floorMod(plateau >>> 17, (long) weightTotal);
        for (int i = 0; i < kinds.size(); i++) {
            if (pick < kindWeights.get(i)) {
                return i;
            }
        }
        return kinds.size() - 1;
    }

    /** A plateau's height step, 0 to {@code tierCount - 1}. */
    public int tierIndex(long plateau) {
        return (int) Math.floorMod(plateau >>> 7, tierCount);
    }

    public int tierCount() {
        return tierCount;
    }

    /** How far out from the centre the plains shape the land (blocks). */
    public double extent() {
        return fadeTo;
    }

    /** Map overlay codes ({@link PlainsOverlay}): nothing, chasm, the core plateau, then plateaus by kind and tier. */
    public static final int CODE_NONE = 0;
    public static final int CODE_CHASM = 1;
    public static final int CODE_CORE = 2;
    public static final int CODE_PLATEAU = 3;
    /** Painted as the plains on the map but past the shattering: the plains' plain rim. */
    public static final int CODE_RIM = 0xFF;

    public int overlayCode(double x, double z) {
        Sample s = sample(x, z);
        if (s.fade() < 0.2) {
            return CODE_NONE;
        }
        if (s.core()) {
            return CODE_CORE;
        }
        if (s.t() < 1.15) {
            return CODE_CHASM;
        }
        return CODE_PLATEAU + kindIndex(s.plateau()) * 16 + tierIndex(s.plateau());
    }

    /**
     * Worley noise: distance to the nearest Voronoi edge (cell units), the nearest cell's id and the edge's id. x
     * wraps every {@code wrapX} cells when that is above 0 (the log-polar angle).
     */
    private double[] voronoi(double x, double y, int wrapX, int salt, double jit) {
        int ix = Mth.floor(x);
        int iy = Mth.floor(y);
        double best1 = Double.MAX_VALUE, best2 = Double.MAX_VALUE;
        double p1x = 0, p1y = 0, p2x = 0, p2y = 0;
        long id1 = 0, id2 = 0;
        for (int oy = -2; oy <= 2; oy++) {
            for (int ox = -2; ox <= 2; ox++) {
                int gx = ix + ox;
                int gy = iy + oy;
                int hx = wrapX > 0 ? Math.floorMod(gx, wrapX) : gx;
                long h = mix(mix(mix(seed, salt), hx), gy);
                double px = gx + 0.5 + (unit(h) - 0.5) * jit;
                double py = gy + 0.5 + (unit(h * 31 + 7) - 0.5) * jit;
                double d = (px - x) * (px - x) + (py - y) * (py - y);
                long id = (long) hx * 73856093L ^ (long) gy * 19349663L;
                if (d < best1) {
                    best2 = best1; p2x = p1x; p2y = p1y; id2 = id1;
                    best1 = d; p1x = px; p1y = py; id1 = id;
                } else if (d < best2) {
                    best2 = d; p2x = px; p2y = py; id2 = id;
                }
            }
        }
        // distance to the bisector between the two nearest points
        double sep = Math.sqrt((p2x - p1x) * (p2x - p1x) + (p2y - p1y) * (p2y - p1y));
        double edge = (best2 - best1) / (2 * Math.max(sep, 1e-9));
        long edgeId = Math.min(id1, id2) * 31 + Math.max(id1, id2);
        // how far along the edge, from the midpoint of the two points, the same from both sides of it
        double nx = (p2x - p1x) / Math.max(sep, 1e-9), ny = (p2y - p1y) / Math.max(sep, 1e-9);
        if (id1 > id2) {
            nx = -nx;
            ny = -ny;
        }
        double along = (x - (p1x + p2x) / 2) * -ny + (y - (p1y + p2y) / 2) * nx;
        return new double[] {edge, id1, edgeId, p1x, p1y, id1 < id2 ? 1 : -1, along};
    }

    static long mix(long a, long b) {
        long z = a + 0x9E3779B97F4A7C15L * (b + 0x632BE59BD9B4E019L);
        z = (z ^ (z >>> 30)) * 0xBF58476D1CE4E5B9L;
        z = (z ^ (z >>> 27)) * 0x94D049BB133111EBL;
        return z ^ (z >>> 31);
    }

    static double unit(long h) {
        return (h >>> 11) * 0x1.0p-53;
    }
}
