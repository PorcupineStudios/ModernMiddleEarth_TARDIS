package com.porcupinestudios.lotrport.world.map;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;
import java.util.function.IntBinaryOperator;

/**
 * Designed places (map.json {@code landmarks}, written by converter/landmarks.py): terrain, biomes, waterfalls and
 * building sites shaped by hand instead of painted on the map. The first is Rivendell (docs/plans/rivendell.md): a
 * glacial trough cut into the upland the map paints round the Bruinen's fork, after Lauterbrunnen.
 *
 * <p>A landmark follows a <b>spine</b>, a line of points with the valley floor's half-width and height at each. A
 * column is placed by its nearest point on the spine: how far along ({@code s}), on which side ({@code +1} left of the
 * spine's direction, -1 right) and how far out ({@code u}, blocks past the floor's edge). Its cross-section, outwards:
 * the floor (with a stream at sea level), a scree apron, a sheer face up to the land around it (the ground the map
 * gives, so the valley is cut into whatever stands there). On one side a <b>terrace</b> splits the face into a lower
 * face, a flat shelf and an upper face. <b>Paths</b> are ledges cut into the faces in switchbacks: each leg runs along
 * the spine from one height to another, and its ledge sits where the face is at that height. Everything is a pure
 * function of the column and the world seed (the faces' bays, the falls' places), so chunks agree at their edges.
 */
public final class Landmarks {
    private static final Landmarks NONE = new Landmarks();
    private final List<Landmark> all;

    private Landmarks() {
        this.all = List.of();
    }

    Landmarks(JsonElement json, List<MiddleEarthMap.Entry> biomes) {
        if (json == null || !json.isJsonArray()) {
            this.all = List.of();
            return;
        }
        List<Landmark> list = new ArrayList<>();
        for (JsonElement e : json.getAsJsonArray()) {
            list.add(new Landmark(e.getAsJsonObject(), biomes));
        }
        this.all = Collections.unmodifiableList(list);
    }

    static Landmarks none() {
        return NONE;
    }

    /** Gives every landmark the map's ground before landmarks (for planning its ridges and falls). */
    void bind(IntBinaryOperator landAt) {
        for (Landmark l : all) {
            l.bind(landAt);
        }
    }

    public List<Landmark> all() {
        return all;
    }

    public boolean any() {
        return !all.isEmpty();
    }

    public Landmark named(String name) {
        for (Landmark l : all) {
            if (l.name.equals(name)) {
                return l;
            }
        }
        return null;
    }

    /** Where a column lies in a landmark, or null outside every landmark's reach. */
    public Geo at(int x, int z) {
        if (all.isEmpty()) {
            return null;
        }
        GeoCache c = CACHE.get();
        if (c.owner == this && c.x == x && c.z == z) {
            return c.geo;
        }
        Geo found = null;
        for (Landmark l : all) {
            found = l.geo(x, z);
            if (found != null) {
                break;
            }
        }
        c.owner = this;
        c.x = x;
        c.z = z;
        c.geo = found;
        return found;
    }

    /** The landmark whose domain (its whole area, upland included) holds a column, or null. */
    public Landmark domainAt(int x, int z) {
        for (Landmark l : all) {
            if (l.inDomain(x, z)) {
                return l;
            }
        }
        return null;
    }

    private static final class GeoCache {
        Landmarks owner;
        int x;
        int z;
        Geo geo;
    }

    private static final ThreadLocal<GeoCache> CACHE = ThreadLocal.withInitial(GeoCache::new);

    /**
     * A column's place in a landmark: the spine point nearest it ({@code s} blocks along), its side, its distance
     * from the spine, and the floor's half-width (its line wiggled into bays) and height there.
     */
    public record Geo(Landmark landmark, double s, int side, double d, double halfWidth, double floor, double nx,
            double nz, double tx, double tz, double spineHalf) {
        /** Signed blocks from the spine (+ on the left). */
        public double y() {
            return side * d;
        }

        /** Blocks past the floor's edge (negative on the floor). */
        public double u() {
            return d - halfWidth;
        }
    }

    /** One switchback leg of a path: along the spine from {@code fromS} to {@code toS}, from one height to another. */
    public record Leg(double fromS, double toS, double fromY, double toY) {
        double lo() {
            return Math.min(fromS, toS);
        }

        double hi() {
            return Math.max(fromS, toS);
        }

        /** The ledge's height at s (held level past its ends, for landings at the turns). */
        double y(double s) {
            double t = (s - fromS) / (toS - fromS);
            t = Math.max(0, Math.min(1, t));
            return fromY + (toY - fromY) * t;
        }

        /** Direction of travel down the leg along the spine (+1 or -1). */
        public int dir() {
            return toS > fromS ? 1 : -1;
        }
    }

    /** A path down a face: its side, ledge width, how much its faces widen to hold it, and its legs. */
    public record Path(int side, double width, double widen, double margin, double landing, List<Leg> legs) {
        double lo() {
            double lo = Double.MAX_VALUE;
            for (Leg l : legs) {
                lo = Math.min(lo, l.lo());
            }
            return lo;
        }

        double hi() {
            double hi = -Double.MAX_VALUE;
            for (Leg l : legs) {
                hi = Math.max(hi, l.hi());
            }
            return hi;
        }
    }

    /** The shelf on one side: its span along the spine, its height over the floor, depth and faces. */
    public record Terrace(int side, double from, double to, double height, double depth, double lowerFace,
            double upperFace, double round, double streamS, double[] strands) {}

    /** What kind of fall: off the rim to the floor, off the rim onto the terrace, off the terrace's front. */
    public enum FallKind { RIM, TERRACE_UPPER, STRAND }

    /** A waterfall: where along the spine, on which side, how wide, how far its stream runs back from the lip. */
    public record Fall(Landmark landmark, FallKind kind, double s, int side, int width, int back) {
        /** The fall's lip as the landmark plans it (the face's top, or the terrace's front for a strand). */
        public double[] lip() {
            return landmark.lipOf(this);
        }
    }

    /**
     * An inner cliff band of the walls: a ledge at {@code height} (a share of the wall's height, wandering between
     * its two values along the valley) up to {@code width} blocks wide, there where a seeded noise along the spine
     * passes {@code threshold} (eased over {@code blend}), so walls step back here and stand sheer there.
     */
    public record Tier(double low, double high, double width, double scale, double threshold, double blend) {}

    /**
     * A spur: a rock ridge from one wall part way across the floor (interlocking with the next, from the other wall),
     * at s, {@code reach} of the floor's width long, {@code thick} blocks either side of its crest at the wall, its crest
     * {@code height} over the floor at the wall falling to nothing at its tip, bent {@code skew} downstream.
     */
    public record Spur(double s, int side, double reach, double thick, double height, double skew) {}

    /**
     * A rock knoll on the floor (a roche moutonnee): long and gentle on its upstream side, short and sheer on its
     * downstream side, {@code y} blocks off the spine.
     */
    public record Knob(double s, double y, double length, double width, double height) {}

    /** A cove: the wall stepping back {@code depth} blocks over {@code span} either side of s, a pocket off the floor. */
    public record Cove(double s, int side, double depth, double span) {}

    /** The inner ridges, knolls and coves of a landmark as a world seed plans them. */
    public record Inner(long seed, List<Spur> spurs, List<Knob> knobs, List<Cove> coves) {}

    /** A building site: a spot on the spine and side, and its layout (data for the site's structure). */
    public record Site(String name, double s, int side, JsonArray parts) {}

    public static final class Landmark {
        private final String name;
        private final double[] px;
        private final double[] pz;
        private final double[] cum;
        private final double[] hw;
        private final double[] fl;
        private final double length;
        private final double talusWidth;
        private final double talusHeight;
        private final double face;
        private final double wiggle;
        private final double wiggleScale;
        private final double rimCalm;
        private final double floorRough;
        private final double floorRoughScale;
        private final double streamHalf;
        private final double streamBank;
        private final double streamBed;
        private final double streamBias;
        private final double streamMeander;
        private final double streamWave;
        private final double streamPhase;
        private final double seaLevel;
        private final Terrace terrace;
        private final List<Path> paths;
        private final int floorBiome;
        private final int woodsBiome;
        private final double woodsShare;
        private final double woodsScale;
        private final int faceBiome;
        private final int keepBiome;
        private final int minX;
        private final int minZ;
        private final int maxX;
        private final int maxZ;
        private final double reach;
        private final double structureMargin;
        private final String floorVariant;
        private final String groveVariant;
        private final double groveShare;
        private final double groveScale;
        private final double seep;
        private final List<Tier> tiers;
        private final JsonObject innerJson;
        private volatile Inner inner;
        private volatile IntBinaryOperator land = (x, z) -> 0;
        private final double spurSteep;
        private final double ridgeRough;
        private final double[] roadGap;
        private final double[] fallSpacing;
        private final double fallMinDrop;
        private final int[] fallWidth;
        private final int[] fallBack;
        private final double fallEndGap;
        private final List<Site> sites;
        // segment index: cells of CELL blocks listing the segments within reach
        private static final int CELL = 64;
        private final int gridX;
        private final int gridZ;
        private final int gridW;
        private final int gridH;
        private final int[][] grid;
        private volatile FallsCache falls;

        private record FallsCache(long seed, List<Fall> list) {}

        Landmark(JsonObject o, List<MiddleEarthMap.Entry> biomes) {
            this.name = o.get("name").getAsString();
            JsonArray spine = o.getAsJsonArray("spine");
            int n = spine.size();
            px = new double[n];
            pz = new double[n];
            hw = new double[n];
            fl = new double[n];
            cum = new double[n];
            for (int i = 0; i < n; i++) {
                JsonArray p = spine.get(i).getAsJsonArray();
                px[i] = p.get(0).getAsDouble();
                pz[i] = p.get(1).getAsDouble();
                hw[i] = p.get(2).getAsDouble();
                fl[i] = p.get(3).getAsDouble();
                if (i > 0) {
                    cum[i] = cum[i - 1] + Math.hypot(px[i] - px[i - 1], pz[i] - pz[i - 1]);
                }
            }
            this.length = cum[n - 1];
            JsonObject wall = o.getAsJsonObject("wall");
            this.talusWidth = wall.get("talus_width").getAsDouble();
            this.talusHeight = wall.get("talus_height").getAsDouble();
            this.face = wall.get("face").getAsDouble();
            this.wiggle = wall.get("wiggle").getAsDouble();
            this.wiggleScale = wall.get("wiggle_scale").getAsDouble();
            this.rimCalm = wall.get("rim_calm").getAsDouble();
            this.seep = wall.has("seep") ? wall.get("seep").getAsDouble() : 0;
            List<Tier> ts = new ArrayList<>();
            if (wall.has("tiers")) {
                for (JsonElement e : wall.getAsJsonArray("tiers")) {
                    JsonObject t = e.getAsJsonObject();
                    ts.add(new Tier(t.getAsJsonArray("height").get(0).getAsDouble(),
                            t.getAsJsonArray("height").get(1).getAsDouble(), t.get("width").getAsDouble(),
                            t.get("scale").getAsDouble(), t.get("threshold").getAsDouble(),
                            t.get("blend").getAsDouble()));
                }
            }
            ts.sort(java.util.Comparator.comparingDouble(Tier::low));
            this.tiers = List.copyOf(ts);
            this.innerJson = o.has("inner") ? o.getAsJsonObject("inner") : null;
            this.spurSteep = innerJson != null && innerJson.has("spurs")
                    ? innerJson.getAsJsonObject("spurs").get("steep").getAsDouble() : 3;
            this.ridgeRough = innerJson != null && innerJson.has("rough") ? innerJson.get("rough").getAsDouble() : 0;
            this.roadGap = innerJson != null && innerJson.has("road_gap")
                    ? new double[] { innerJson.getAsJsonArray("road_gap").get(0).getAsDouble(),
                            innerJson.getAsJsonArray("road_gap").get(1).getAsDouble() }
                    : new double[] { 6, 14 };
            JsonObject floor = o.getAsJsonObject("floor");
            this.floorRough = floor.get("rough").getAsDouble();
            this.floorRoughScale = floor.get("rough_scale").getAsDouble();
            this.structureMargin = floor.get("structure_margin").getAsDouble();
            this.floorVariant = floor.has("variant") ? floor.get("variant").getAsString() : null;
            this.groveVariant = floor.has("groves") ? floor.get("groves").getAsString() : null;
            this.groveShare = floor.has("grove_share") ? floor.get("grove_share").getAsDouble() : 0;
            this.groveScale = floor.has("grove_scale") ? floor.get("grove_scale").getAsDouble() : 100;
            JsonObject stream = o.getAsJsonObject("stream");
            this.streamHalf = stream.get("half_width").getAsDouble();
            this.streamBank = stream.get("bank").getAsDouble();
            this.streamBed = stream.get("bed").getAsDouble();
            this.streamBias = stream.get("bias").getAsDouble();
            this.streamMeander = stream.get("meander").getAsDouble();
            this.streamWave = stream.get("wavelength").getAsDouble();
            this.streamPhase = stream.get("phase").getAsDouble();
            this.seaLevel = o.get("sea_level").getAsDouble();
            if (o.has("terrace")) {
                JsonObject t = o.getAsJsonObject("terrace");
                JsonArray st = t.getAsJsonArray("strands");
                double[] strands = new double[st.size()];
                for (int i = 0; i < strands.length; i++) {
                    strands[i] = st.get(i).getAsDouble();
                }
                this.terrace = new Terrace(t.get("side").getAsInt(), t.get("from").getAsDouble(),
                        t.get("to").getAsDouble(), t.get("height").getAsDouble(), t.get("depth").getAsDouble(),
                        t.get("lower_face").getAsDouble(), t.get("upper_face").getAsDouble(),
                        t.get("round").getAsDouble(), t.get("stream").getAsDouble(), strands);
            } else {
                this.terrace = null;
            }
            List<Path> ps = new ArrayList<>();
            if (o.has("paths")) {
                for (JsonElement e : o.getAsJsonArray("paths")) {
                    JsonObject p = e.getAsJsonObject();
                    List<Leg> legs = new ArrayList<>();
                    for (JsonElement l : p.getAsJsonArray("legs")) {
                        JsonArray a = l.getAsJsonArray();
                        legs.add(new Leg(a.get(0).getAsDouble(), a.get(1).getAsDouble(), a.get(2).getAsDouble(),
                                a.get(3).getAsDouble()));
                    }
                    ps.add(new Path(p.get("side").getAsInt(), p.get("width").getAsDouble(),
                            p.get("widen").getAsDouble(), p.get("margin").getAsDouble(),
                            p.get("landing").getAsDouble(), List.copyOf(legs)));
                }
            }
            this.paths = List.copyOf(ps);
            JsonObject b = o.getAsJsonObject("biomes");
            this.floorBiome = index(biomes, b.get("floor").getAsString());
            this.woodsBiome = b.has("woods") ? index(biomes, b.get("woods").getAsString()) : -1;
            this.woodsShare = b.has("woods_share") ? b.get("woods_share").getAsDouble() : 0;
            this.woodsScale = b.has("woods_scale") ? b.get("woods_scale").getAsDouble() : 100;
            this.faceBiome = index(biomes, b.get("face").getAsString());
            this.keepBiome = b.has("keep") ? index(biomes, b.get("keep").getAsString()) : -1;
            JsonArray dom = o.getAsJsonArray("domain");
            this.minX = dom.get(0).getAsInt();
            this.minZ = dom.get(1).getAsInt();
            this.maxX = dom.get(2).getAsInt();
            this.maxZ = dom.get(3).getAsInt();
            JsonObject f = o.getAsJsonObject("falls");
            this.fallSpacing = new double[] { f.getAsJsonArray("spacing").get(0).getAsDouble(),
                    f.getAsJsonArray("spacing").get(1).getAsDouble() };
            this.fallMinDrop = f.get("min_drop").getAsDouble();
            this.fallWidth = new int[] { f.getAsJsonArray("width").get(0).getAsInt(),
                    f.getAsJsonArray("width").get(1).getAsInt() };
            this.fallBack = new int[] { f.getAsJsonArray("back").get(0).getAsInt(),
                    f.getAsJsonArray("back").get(1).getAsInt() };
            this.fallEndGap = f.get("end_gap").getAsDouble();
            List<Site> ss = new ArrayList<>();
            if (o.has("sites")) {
                for (JsonElement e : o.getAsJsonArray("sites")) {
                    JsonObject s = e.getAsJsonObject();
                    ss.add(new Site(s.get("name").getAsString(), s.get("s").getAsDouble(), s.get("side").getAsInt(),
                            s.getAsJsonArray("parts")));
                }
            }
            this.sites = List.copyOf(ss);
            double widest = 0;
            for (double w : hw) {
                widest = Math.max(widest, w);
            }
            double faces = face;
            if (terrace != null) {
                faces = Math.max(faces, terrace.lowerFace() + terrace.depth() + terrace.upperFace());
            }
            double widen = 1;
            for (Path p : paths) {
                widen = Math.max(widen, p.widen());
            }
            double ledges = 0;
            for (Tier t : tiers) {
                ledges += t.width();
            }
            if (innerJson != null && innerJson.has("coves")) {
                ledges += innerJson.getAsJsonObject("coves").getAsJsonArray("depth").get(1).getAsDouble();
            }
            this.reach = widest + wiggle + talusWidth + faces * widen + ledges + rimCalm + 8;
            // the segment grid
            double gx0 = Double.MAX_VALUE;
            double gz0 = Double.MAX_VALUE;
            double gx1 = -Double.MAX_VALUE;
            double gz1 = -Double.MAX_VALUE;
            for (int i = 0; i < n; i++) {
                gx0 = Math.min(gx0, px[i]);
                gz0 = Math.min(gz0, pz[i]);
                gx1 = Math.max(gx1, px[i]);
                gz1 = Math.max(gz1, pz[i]);
            }
            this.gridX = (int) Math.floor((gx0 - reach) / CELL);
            this.gridZ = (int) Math.floor((gz0 - reach) / CELL);
            this.gridW = (int) Math.floor((gx1 + reach) / CELL) - gridX + 1;
            this.gridH = (int) Math.floor((gz1 + reach) / CELL) - gridZ + 1;
            List<List<Integer>> cells = new ArrayList<>();
            for (int i = 0; i < gridW * gridH; i++) {
                cells.add(new ArrayList<>());
            }
            for (int i = 0; i + 1 < n; i++) {
                int cx0 = (int) Math.floor((Math.min(px[i], px[i + 1]) - reach) / CELL) - gridX;
                int cz0 = (int) Math.floor((Math.min(pz[i], pz[i + 1]) - reach) / CELL) - gridZ;
                int cx1 = (int) Math.floor((Math.max(px[i], px[i + 1]) + reach) / CELL) - gridX;
                int cz1 = (int) Math.floor((Math.max(pz[i], pz[i + 1]) + reach) / CELL) - gridZ;
                for (int cz = Math.max(0, cz0); cz <= Math.min(gridH - 1, cz1); cz++) {
                    for (int cx = Math.max(0, cx0); cx <= Math.min(gridW - 1, cx1); cx++) {
                        cells.get(cz * gridW + cx).add(i);
                    }
                }
            }
            this.grid = new int[cells.size()][];
            for (int i = 0; i < grid.length; i++) {
                grid[i] = cells.get(i).stream().mapToInt(Integer::intValue).toArray();
            }
        }

        private static int index(List<MiddleEarthMap.Entry> biomes, String id) {
            for (int i = 0; i < biomes.size(); i++) {
                if (biomes.get(i).id().equals(id)) {
                    return i;
                }
            }
            throw new IllegalArgumentException("landmark biome " + id + " is not in the biome table");
        }

        public String name() {
            return name;
        }

        public double length() {
            return length;
        }

        public Terrace terrace() {
            return terrace;
        }

        public List<Path> paths() {
            return paths;
        }

        public List<Site> sites() {
            return sites;
        }

        public double talusWidth() {
            return talusWidth;
        }

        public double seaLevel() {
            return seaLevel;
        }

        public int floorBiome() {
            return floorBiome;
        }

        public int faceBiome() {
            return faceBiome;
        }

        public double seep() {
            return seep;
        }

        /** Gives the landmark the map's own ground (before landmarks), which planning its ridges and falls reads. */
        void bind(IntBinaryOperator landAt) {
            this.land = landAt;
            this.inner = null;
        }

        /**
         * The inner ridges (Nora 2026-11-30: "cliff ridges inside the valley so even if the whole valley cant be hidden
         * it adds more hidden nooks and crannies"), seeded per world: spurs from alternate walls every {@code spacing}
         * blocks, interlocking so no view runs far along the floor (the floor's rooms stay about two to three times as
         * wide as the walls are high, where a space still feels enclosed); knolls on the wide floor, on the far side
         * from the stream; coves stepping back into the walls, each with a fall at its back. None on the terrace, the
         * paths, round the house (its view down the valley) or near the spine's ends.
         */
        public Inner inner() {
            long seed = MiddleEarthMap.seed();
            Inner c = inner;
            if (c != null && c.seed() == seed) {
                return c;
            }
            c = planInner(seed);
            inner = c;
            return c;
        }

        private double wallHeight(double s, int side) {
            double[] p = point(s); // without coves: this plans them
            double out = side * (p[6] + talusWidth + face + 12);
            double[] rim = { p[0] + p[2] * out, p[1] + p[3] * out };
            return land.applyAsInt((int) Math.floor(rim[0]), (int) Math.floor(rim[1])) - point(s)[7];
        }

        private boolean keepClear(double s, int side, double gap) {
            if (s < fallEndGap + gap || s > length - fallEndGap - gap) {
                return true;
            }
            if (terrace != null && s > terrace.from() - gap && s < terrace.to() + gap
                    && (side == terrace.side() || side == 0)) {
                return true;
            }
            for (Site site : sites) {
                if (Math.abs(s - site.s()) < gap + 120) {
                    return true;
                }
            }
            return nearPath(s, side == 0 ? 1 : side, gap) || (side == 0 && nearPath(s, -1, gap));
        }

        private static double between(Random r, JsonArray a) {
            double lo = a.get(0).getAsDouble();
            return lo + r.nextDouble() * (a.get(1).getAsDouble() - lo);
        }

        private Inner planInner(long seed) {
            List<Spur> spurs = new ArrayList<>();
            List<Knob> knobs = new ArrayList<>();
            List<Cove> coves = new ArrayList<>();
            if (innerJson == null) {
                return new Inner(seed, List.of(), List.of(), List.of());
            }
            Random r = new Random(MiddleEarthMap.mixHash(seed ^ 0x494E4E52L ^ name.hashCode()));
            if (innerJson.has("spurs")) {
                JsonObject o = innerJson.getAsJsonObject("spurs");
                int side = r.nextBoolean() ? 1 : -1;
                double s = fallEndGap + between(r, o.getAsJsonArray("spacing")) * 0.5;
                while (s < length) {
                    double half = point(s)[6];
                    if (half >= o.get("min_half_width").getAsDouble() && !keepClear(s, 0, 40)) {
                        double wall = wallHeight(s, side);
                        if (wall > 30) {
                            spurs.add(new Spur(s, side, between(r, o.getAsJsonArray("reach")),
                                    between(r, o.getAsJsonArray("thickness")),
                                    wall * between(r, o.getAsJsonArray("height")), o.get("skew").getAsDouble()));
                            side = -side; // interlocking: the next from the other wall
                        }
                    }
                    s += between(r, o.getAsJsonArray("spacing"));
                }
            }
            if (innerJson.has("coves")) {
                JsonObject o = innerJson.getAsJsonObject("coves");
                for (int side : new int[] { 1, -1 }) {
                    double s = fallEndGap + between(r, o.getAsJsonArray("spacing")) * 0.5;
                    while (s < length) {
                        double span = between(r, o.getAsJsonArray("span"));
                        boolean clash = keepClear(s, side, span + 20);
                        for (Spur sp : spurs) {
                            clash |= sp.side() == side && Math.abs(sp.s() - s) < span + sp.thick() + 30;
                        }
                        if (!clash && wallHeight(s, side) >= 40) {
                            coves.add(new Cove(s, side, between(r, o.getAsJsonArray("depth")), span));
                        }
                        s += between(r, o.getAsJsonArray("spacing"));
                    }
                }
            }
            if (innerJson.has("knobs")) {
                JsonObject o = innerJson.getAsJsonObject("knobs");
                double s = fallEndGap + between(r, o.getAsJsonArray("spacing")) * 0.5;
                while (s < length) {
                    double half = point(s)[6];
                    double len = between(r, o.getAsJsonArray("length"));
                    double width = between(r, o.getAsJsonArray("width"));
                    double height = between(r, o.getAsJsonArray("height"));
                    if (half >= o.get("min_half_width").getAsDouble() && !keepClear(s, 0, len)) {
                        double stream = streamOffset(s, half, spurs);
                        double side = stream > 0 ? -1 : 1; // the half of the floor away from the stream
                        double y = side * half * (0.25 + 0.4 * r.nextDouble());
                        boolean clash = Math.abs(y - stream) < width + streamHalf + streamBank + 6
                                || Math.abs(y) + width > half - 8;
                        for (Spur sp : spurs) {
                            clash |= Math.abs(sp.s() - s) < sp.thick() + len + 30;
                        }
                        if (!clash) {
                            knobs.add(new Knob(s, y, len, width, height));
                        }
                    }
                    s += between(r, o.getAsJsonArray("spacing"));
                }
            }
            return new Inner(seed, List.copyOf(spurs), List.copyOf(knobs), List.copyOf(coves));
        }

        /** How far a cove sets the wall back at s on a side. */
        double cove(double s, int side) {
            if (innerJson == null || !innerJson.has("coves")) {
                return 0;
            }
            double back = 0;
            for (Cove c : inner().coves()) {
                if (c.side() == side) {
                    double x = (s - c.s()) / c.span();
                    if (x > -1 && x < 1) {
                        back = Math.max(back, c.depth() * (1 - x * x) * (1 - x * x));
                    }
                }
            }
            return back;
        }

        /** The inner ridges' height over the floor at a column (spurs and knolls, without their rough surface). */
        public double ridge(Geo g) {
            if (innerJson == null) {
                return 0;
            }
            Inner in = inner();
            double s = g.s();
            double y = g.y();
            double w = g.spineHalf();
            double h = 0;
            for (Spur sp : in.spurs()) {
                double l2 = 2 * w * sp.reach();
                if (Math.abs(s - sp.s()) > sp.thick() + sp.skew() * l2 + 4) {
                    continue;
                }
                double t = (w - sp.side() * y) / l2;
                if (t >= 1) {
                    continue;
                }
                t = Math.max(0, t);
                double a = Math.abs(s - (sp.s() - sp.skew() * l2 * t));
                double thick = sp.thick() * (1 - 0.45 * t);
                if (a >= thick) {
                    continue;
                }
                double crest = sp.height() * Math.pow(1 - t, 0.6);
                h = Math.max(h, Math.min(crest, (thick - a) * spurSteep));
            }
            for (Knob k : in.knobs()) {
                double ds = s - k.s();
                if (Math.abs(ds) > k.length()) {
                    continue;
                }
                double ls = ds >= 0 ? k.length() : k.length() * 0.45; // gentle upstream, sheer downstream
                double rs = ds / ls;
                double ry = (y - k.y()) / k.width();
                double r2 = rs * rs + ry * ry;
                if (r2 >= 1) {
                    continue;
                }
                h = Math.max(h, k.height() * (ds >= 0 ? 1 - r2 : 1 - r2 * r2 * r2));
            }
            return h;
        }

        /** Whether a column is in the landmark's whole area (valley and the upland round it). */
        public boolean inDomain(int x, int z) {
            return x >= minX && x <= maxX && z >= minZ && z <= maxZ;
        }

        public int[] domain() {
            return new int[] { minX, minZ, maxX, maxZ };
        }

        /** The nearest spine point to a column and the column's place across the valley; null beyond its reach. */
        Geo geo(int x, int z) {
            int cx = Math.floorDiv(x, CELL) - gridX;
            int cz = Math.floorDiv(z, CELL) - gridZ;
            if (cx < 0 || cz < 0 || cx >= gridW || cz >= gridH) {
                return null;
            }
            int[] segs = grid[cz * gridW + cx];
            if (segs.length == 0) {
                return null;
            }
            double qx = x + 0.5;
            double qz = z + 0.5;
            double best = Double.MAX_VALUE;
            int bi = -1;
            double bt = 0;
            for (int i : segs) {
                double dx = px[i + 1] - px[i];
                double dz = pz[i + 1] - pz[i];
                double len2 = dx * dx + dz * dz;
                double t = len2 == 0 ? 0 : ((qx - px[i]) * dx + (qz - pz[i]) * dz) / len2;
                t = Math.max(0, Math.min(1, t));
                double ex = px[i] + dx * t - qx;
                double ez = pz[i] + dz * t - qz;
                double d2 = ex * ex + ez * ez;
                if (d2 < best) {
                    best = d2;
                    bi = i;
                    bt = t;
                }
            }
            double d = Math.sqrt(best);
            if (d > reach) {
                return null;
            }
            double dx = px[bi + 1] - px[bi];
            double dz = pz[bi + 1] - pz[bi];
            double len = Math.hypot(dx, dz);
            double tx = dx / len;
            double tz = dz / len;
            double nx = tz; // left of travel: (dz, -dx)
            double nz = -tx;
            double ox = qx - (px[bi] + dx * bt);
            double oz = qz - (pz[bi] + dz * bt);
            int side = ox * nx + oz * nz >= 0 ? 1 : -1;
            double s = cum[bi] + len * bt;
            double half = hw[bi] + (hw[bi + 1] - hw[bi]) * bt;
            double spineHalf = half;
            double floor = fl[bi] + (fl[bi + 1] - fl[bi]) * bt;
            long seed = MiddleEarthMap.seed();
            half += cove(s, side);
            double designed = Math.max(terraceWindow(s, side, terrace == null ? 0 : terrace.round()),
                    pathWindow(s, side));
            half += wiggle * (1 - designed)
                    * MiddleEarthMap.valueNoise(qx / wiggleScale, qz / wiggleScale, MiddleEarthMap.mixHash(seed ^ 0x52495645L));
            floor += floorRough * MiddleEarthMap.valueNoise(qx / floorRoughScale, qz / floorRoughScale,
                    MiddleEarthMap.mixHash(seed ^ 0x464C4F4FL));
            return new Geo(this, s, side, d, half, floor, nx, nz, tx, tz, spineHalf);
        }

        /** 0..1: how far into the terrace's span s is on this side (0 off it), easing in over {@code round}. */
        double terraceWindow(double s, int side, double round) {
            if (terrace == null || side != terrace.side()) {
                return 0;
            }
            return window(s, terrace.from(), terrace.to(), round);
        }

        /** 0..1: how far into a path's zone s is on this side. */
        double pathWindow(double s, int side) {
            double w = 0;
            for (Path p : paths) {
                if (p.side() == side) {
                    w = Math.max(w, window(s, p.lo() - p.margin(), p.hi() + p.margin(), p.margin()));
                }
            }
            return w;
        }

        private double widen(double s, int side) {
            double w = 1;
            for (Path p : paths) {
                if (p.side() == side) {
                    double k = window(s, p.lo() - p.margin(), p.hi() + p.margin(), p.margin());
                    w = Math.max(w, 1 + (p.widen() - 1) * k);
                }
            }
            return w;
        }

        static double window(double s, double a, double b, double round) {
            if (s <= a || s >= b) {
                return 0;
            }
            double t = Math.min(1, Math.min(s - a, b - s) / Math.max(1e-6, round));
            return t * t * (3 - 2 * t);
        }

        /** The terrace's shelf depth at s on this side (0 off it). */
        double terraceDepth(double s, int side) {
            return terrace == null ? 0 : terrace.depth() * terraceWindow(s, side, terrace.round());
        }

        /** Blocks past the floor's edge where the faces end and the land round the valley begins. */
        public double rimU(double s, int side) {
            double widen = widen(s, side);
            double normal = talusWidth + face * widen;
            double[] ledges = ledges(s, side);
            for (int i = 1; i < ledges.length; i += 2) {
                normal += ledges[i];
            }
            double w = terraceWindow(s, side, terrace == null ? 0 : terrace.round());
            if (w <= 0) {
                return normal;
            }
            double shelf = talusWidth + (terrace.lowerFace() + terrace.upperFace()) * widen + terraceDepth(s, side);
            return normal + (shelf - normal) * w;
        }

        /** Blocks past the floor's edge where the terrace's shelf begins (its front edge), or NaN off the terrace. */
        public double terraceFrontU(double s, int side) {
            if (terraceWindow(s, side, terrace == null ? 0 : terrace.round()) <= 0) {
                return Double.NaN;
            }
            return talusWidth + terrace.lowerFace() * widen(s, side);
        }

        /** The ground across the valley before paths and the stream: monotonic in u from the floor up to {@code land}. */
        double profile(double u, double s, int side, double floor, double land) {
            if (u <= 0) {
                return floor;
            }
            if (u <= talusWidth) {
                return floor + talusHeight * Math.pow(u / talusWidth, 1.6);
            }
            double base = floor + talusHeight;
            double v = u - talusWidth;
            double widen = widen(s, side);
            double k = face * widen;
            double normal = tiered(v, k, base, Math.max(land, base), ledges(s, side));
            double w = terraceWindow(s, side, terrace == null ? 0 : terrace.round());
            if (w <= 0) {
                return normal;
            }
            double shelf = floor + terrace.height();
            double top = Math.max(land, shelf);
            double k1 = terrace.lowerFace() * widen;
            double k2 = terrace.upperFace() * widen;
            double depth = terraceDepth(s, side);
            double t;
            if (v <= k1) {
                t = base + (shelf - base) * (v / k1);
            } else if (v <= k1 + depth) {
                t = shelf;
            } else if (v <= k1 + depth + k2) {
                t = shelf + (top - shelf) * ((v - k1 - depth) / k2);
            } else {
                t = top;
            }
            return normal + (t - normal) * w;
        }

        /**
         * The inner cliff bands at s on a side: (share of the wall's height, ledge width) per tier, seeded per world;
         * none on the paths or the terrace, which are shaped by hand.
         */
        double[] ledges(double s, int side) {
            if (tiers.isEmpty()) {
                return new double[0];
            }
            double keep = 1 - Math.max(pathWindow(s, side), terraceWindow(s, side, terrace == null ? 0
                    : terrace.round()));
            long seed = MiddleEarthMap.seed();
            double[] out = new double[tiers.size() * 2];
            for (int i = 0; i < tiers.size(); i++) {
                Tier t = tiers.get(i);
                long salt = MiddleEarthMap.mixHash(seed ^ 0x54494552L ^ (i * 0x9E3779B97F4A7C15L) ^ side);
                double n = MiddleEarthMap.valueNoise(s / t.scale(), side * 7.31, salt);
                double w = Math.max(0, Math.min(1, (n - t.threshold()) / t.blend()));
                double h = 0.5 + 0.5 * MiddleEarthMap.valueNoise(s / (t.scale() * 1.7), side * 3.17, salt * 31 + 7);
                out[i * 2] = t.low() + (t.high() - t.low()) * h;
                out[i * 2 + 1] = t.width() * w * w * (3 - 2 * w) * keep;
            }
            return out;
        }

        /**
         * A face from {@code base} to {@code top} over {@code k} blocks, broken by ledges: each band rises its share of
         * the height over its share of {@code k} (as sheer as the whole), then a flat ledge.
         */
        static double tiered(double v, double k, double base, double top, double[] ledges) {
            double height = top - base;
            double y = base;
            double done = 0;
            for (int i = 0; i < ledges.length; i += 2) {
                double f = ledges[i];
                double rise = (f - done) * height;
                double run = (f - done) * k;
                if (v <= run) {
                    return y + rise * (v / run);
                }
                v -= run;
                y += rise;
                if (v <= ledges[i + 1]) {
                    return y;
                }
                v -= ledges[i + 1];
                done = f;
            }
            double run = (1 - done) * k;
            return v <= run ? y + (1 - done) * height * (v / run) : top;
        }

        /** u where the profile reaches height y (bisection; the profile only rises outwards). */
        double invert(double y, double s, int side, double floor, double land) {
            double lo = 0;
            double hi = rimU(s, side) + 1;
            if (profile(hi, s, side, floor, land) <= y) {
                return hi;
            }
            if (profile(lo, s, side, floor, land) >= y) {
                return lo;
            }
            for (int i = 0; i < 22; i++) {
                double mid = (lo + hi) / 2;
                if (profile(mid, s, side, floor, land) < y) {
                    lo = mid;
                } else {
                    hi = mid;
                }
            }
            return (lo + hi) / 2;
        }

        /** The path leg whose ledge holds a column, or null: what the path's paving reads. */
        public Leg ledgeAt(Geo g, double land) {
            double u = g.u();
            for (Path p : paths) {
                if (p.side() != g.side() || g.s() < p.lo() - p.landing() || g.s() > p.hi() + p.landing()) {
                    continue;
                }
                for (Leg leg : p.legs()) {
                    if (g.s() < leg.lo() - p.landing() || g.s() > leg.hi() + p.landing()) {
                        continue;
                    }
                    double y = leg.y(g.s());
                    double ul = invert(y, g.s(), g.side(), g.floor(), land);
                    if (u >= ul - 0.5 && u <= ul + p.width() - 0.5) {
                        return leg;
                    }
                }
            }
            return null;
        }

        /** The ground at a column: the map's ground ({@code land}) with the valley cut into it. */
        double ground(Geo g, double land) {
            return ground(g, land, () -> Double.MAX_VALUE, 0, 0);
        }

        /**
         * As {@link #ground(Geo, double)}, with the inner ridges raised on the floor (their surface broken a few blocks,
         * cut back where a road runs, {@code road} giving its distance) and the stream cut through them where it must.
         */
        double ground(Geo g, double land, java.util.function.DoubleSupplier road, int x, int z) {
            double h = valley(g, land);
            if (innerJson != null && g.u() <= rimU(g.s(), g.side())) {
                double r = ridge(g);
                if (r > 0) {
                    double gap = road.getAsDouble();
                    if (gap < roadGap[1]) {
                        double t = Math.max(0, (gap - roadGap[0]) / (roadGap[1] - roadGap[0]));
                        r *= t * t * (3 - 2 * t);
                    }
                    if (r > 0.5) {
                        r += ridgeRough * Math.min(1, r / 8) * MiddleEarthMap.valueNoise((x + 0.5) / 11,
                                (z + 0.5) / 11, MiddleEarthMap.mixHash(MiddleEarthMap.seed() ^ 0x52524F55L));
                    }
                    h = Math.max(h, g.floor() + r);
                }
            }
            if (g.u() <= 0) {
                h = Math.min(h, stream(g));
            }
            return h;
        }

        /** The valley's ground before its inner ridges and stream: the profile with the paths' ledges cut in. */
        private double valley(Geo g, double land) {
            double u = g.u();
            double h = Math.min(land, profile(u, g.s(), g.side(), g.floor(), land));
            for (Path p : paths) {
                if (p.side() != g.side() || g.s() < p.lo() - p.landing() || g.s() > p.hi() + p.landing()) {
                    continue;
                }
                for (Leg leg : p.legs()) {
                    if (g.s() < leg.lo() - p.landing() || g.s() > leg.hi() + p.landing()) {
                        continue;
                    }
                    double y = leg.y(g.s());
                    double ul = invert(y, g.s(), g.side(), g.floor(), land);
                    if (u >= ul - 0.5 && u <= ul + p.width() - 0.5) {
                        h = Math.min(h, y);
                    }
                }
            }
            return h;
        }

        /** The stream's offset from the spine at s (+ on the left), kept inside the floor, bending round the spurs. */
        public double streamOffset(double s, double halfWidth) {
            return streamOffset(s, halfWidth, innerJson == null ? List.of() : inner().spurs());
        }

        private double streamOffset(double s, double halfWidth, List<Spur> spurs) {
            double c = halfWidth * (streamBias + streamMeander * Math.sin(2 * Math.PI * s / streamWave + streamPhase));
            for (Spur sp : spurs) { // round the spur's tip, on the far side from the wall it comes from
                double span = sp.thick() + 2 * halfWidth * sp.reach() * sp.skew() + 80;
                double x = (s - sp.s() + sp.skew() * halfWidth * sp.reach()) / span;
                if (x > -1 && x < 1) {
                    double k = (1 - x * x) * (1 - x * x);
                    double tip = sp.side() * halfWidth * (1 - 2 * sp.reach());
                    double away = tip - sp.side() * (streamHalf + streamBank + 10);
                    c += k * (Math.min(sp.side() * c, sp.side() * away) * sp.side() - c);
                }
            }
            double room = Math.max(0, halfWidth - streamHalf - streamBank - 3);
            return Math.max(-room, Math.min(room, c));
        }

        /** The stream's channel at a floor column: its bed in the middle, banks up to the floor. */
        double stream(Geo g) {
            double e = Math.abs(g.y() - streamOffset(g.s(), g.spineHalf()));
            if (e >= streamHalf + streamBank) {
                return Double.MAX_VALUE;
            }
            if (e <= streamHalf) {
                double t = e / streamHalf;
                return streamBed + (seaLevel - 2 - streamBed) * t * t * (3 - 2 * t);
            }
            double t = (e - streamHalf) / streamBank;
            return seaLevel + 1 + (g.floor() - seaLevel - 1) * t * t * (3 - 2 * t);
        }

        /** Whether a floor column is in the stream (its water or bed). */
        public boolean inStream(Geo g) {
            return g.u() <= 0 && Math.abs(g.y() - streamOffset(g.s(), g.spineHalf())) <= streamHalf;
        }

        /** How much of the map's hilliness is kept: none in the valley, coming back over {@code rim_calm}. */
        double calm(Geo g) {
            double over = g.u() - rimU(g.s(), g.side());
            if (over <= 0) {
                return 0;
            }
            double t = Math.min(1, over / rimCalm);
            return t * t * (3 - 2 * t);
        }

        /** The biome a column takes: the floor's (woods in patches), the faces', or -1 for the map's own. */
        int biome(Geo g, int x, int z) {
            double u = g.u();
            if (u <= talusWidth + 1) {
                if (woodsBiome >= 0 && !inStream(g) && MiddleEarthMap.valueNoise((x + 0.5) / woodsScale,
                        (z + 0.5) / woodsScale, 0x574F4F44L) > 1 - 2 * woodsShare) {
                    return woodsBiome;
                }
                return floorBiome;
            }
            return u <= rimU(g.s(), g.side()) ? faceBiome : -1;
        }

        /**
         * The variant patch of a floor column (its plants follow it): the floor's own (meadows) with groves in patches;
         * null off the floor or without one, where the map's variants apply.
         */
        public String floorVariant(Geo g, int x, int z) {
            if (floorVariant == null || g.u() > talusWidth + 1) {
                return null;
            }
            if (groveVariant != null && MiddleEarthMap.valueNoise((x + 0.5) / groveScale, (z + 0.5) / groveScale,
                    0x47524F56L) > 1 - 2 * groveShare) {
                return groveVariant;
            }
            return floorVariant;
        }

        /** Whether a column is on the valley's faces (scree to rim): dressed as cliff. */
        boolean steep(Geo g) {
            double u = g.u();
            if (u < talusWidth - 2 && innerJson != null && ridge(g) > 6) {
                return true; // an inner ridge's cliffs
            }
            if (u < talusWidth - 2 || u > rimU(g.s(), g.side()) + 2) {
                return false;
            }
            double front = terraceFrontU(g.s(), g.side());
            // the terrace's flat shelf is not a face
            return Double.isNaN(front) || u < front + 1
                    || u > front + terraceDepth(g.s(), g.side()) - 1;
        }

        /**
         * Whether a LOTR structure may stand on a column: in the landmark's domain, only on the floor, at least
         * {@code structure_margin} blocks from the scree (never on the faces, the terrace, the paths, the falls' pools or
         * the upland, which stays wild so the valley stays hidden).
         */
        boolean allowsStructure(Geo g) {
            return g != null && g.landmark() == this && g.u() <= -structureMargin && ridge(g) < 1;
        }

        /** The spine's point, its left normal and its direction at s (clamped to the spine). */
        public double[] point(double s) {
            s = Math.max(0, Math.min(length, s));
            int i = 0;
            while (i + 2 < cum.length && cum[i + 1] < s) {
                i++;
            }
            double len = cum[i + 1] - cum[i];
            double t = len == 0 ? 0 : (s - cum[i]) / len;
            double dx = (px[i + 1] - px[i]) / len;
            double dz = (pz[i + 1] - pz[i]) / len;
            return new double[] { px[i] + (px[i + 1] - px[i]) * t, pz[i] + (pz[i + 1] - pz[i]) * t, dz, -dx, dx, dz,
                    hw[i] + (hw[i + 1] - hw[i]) * t, fl[i] + (fl[i + 1] - fl[i]) * t };
        }

        /** The world x, z at s along the spine, {@code u} blocks past the floor's (unwiggled) edge on a side. */
        public double[] at(double s, int side, double u) {
            double[] p = point(s);
            double out = side * (p[6] + cove(s, side) + u);
            return new double[] { p[0] + p[2] * out, p[1] + p[3] * out };
        }

        double[] lipOf(Fall f) {
            double u = switch (f.kind()) {
                case RIM, TERRACE_UPPER -> rimU(f.s(), f.side());
                case STRAND -> terraceFrontU(f.s(), f.side());
            };
            return at(f.s(), f.side(), u);
        }

        /**
         * The waterfalls, seeded per world: off the rim on both sides every {@code spacing} blocks where the wall is at
         * least {@code min_drop} high, none on the paths or the terrace (which has its own: one off the rim onto its
         * back, three strands off its front) and none within {@code end_gap} of the spine's ends.
         */
        public List<Fall> falls(IntBinaryOperator landAt) {
            long seed = MiddleEarthMap.seed();
            FallsCache c = falls;
            if (c != null && c.seed() == seed) {
                return c.list();
            }
            List<Fall> list = new ArrayList<>();
            for (int side : new int[] { 1, -1 }) {
                Random r = new Random(MiddleEarthMap.mixHash(seed ^ 0x46414C4CL ^ name.hashCode() * 31L ^ side));
                double s = fallEndGap + r.nextDouble() * fallSpacing[1];
                while (s < length - fallEndGap) {
                    boolean designed = nearCove(s, side, 50) || terraceWindow(s, side, 0) > 0
                            || (terrace != null && side == terrace.side() && s > terrace.from() - 40
                                    && s < terrace.to() + 40)
                            || pathWindow(s, side) > 0 || nearPath(s, side, 30);
                    if (!designed) {
                        double[] rim = at(s, side, rimU(s, side) + 6);
                        double[] p = point(s);
                        double drop = landAt.applyAsInt((int) Math.floor(rim[0]), (int) Math.floor(rim[1])) - p[7];
                        if (drop >= fallMinDrop) {
                            int width = fallWidth[0] + r.nextInt(fallWidth[1] - fallWidth[0] + 1);
                            int back = fallBack[0] + r.nextInt(fallBack[1] - fallBack[0] + 1);
                            list.add(new Fall(this, FallKind.RIM, s, side, width, back));
                        }
                    }
                    s += fallSpacing[0] + r.nextDouble() * (fallSpacing[1] - fallSpacing[0]);
                }
            }
            if (innerJson != null) {
                Random r = new Random(MiddleEarthMap.mixHash(seed ^ 0x434F5645L));
                for (Cove cv : inner().coves()) { // a fall at the back of every cove
                    list.add(new Fall(this, FallKind.RIM, cv.s(), cv.side(), 2 + r.nextInt(2),
                            fallBack[0] + r.nextInt(fallBack[1] - fallBack[0] + 1)));
                }
            }
            if (terrace != null) {
                list.add(new Fall(this, FallKind.TERRACE_UPPER, terrace.streamS(), terrace.side(), 2, fallBack[1]));
                for (double o : terrace.strands()) {
                    list.add(new Fall(this, FallKind.STRAND, terrace.streamS() + o, terrace.side(), 1, 0));
                }
            }
            list = List.copyOf(list);
            falls = new FallsCache(seed, list);
            return list;
        }

        private boolean nearCove(double s, int side, double gap) {
            if (innerJson == null) {
                return false;
            }
            for (Cove c : inner().coves()) {
                if (c.side() == side && Math.abs(c.s() - s) < gap) {
                    return true;
                }
            }
            return false;
        }

        private boolean nearPath(double s, int side, double gap) {
            for (Path p : paths) {
                if (p.side() == side && s > p.lo() - gap && s < p.hi() + gap) {
                    return true;
                }
            }
            return false;
        }

        /**
         * The terrace stream's water level: one level for the whole channel, two under the shelf's planned height (its
         * ground wanders a block or so either way), so it never spills over its banks.
         */
        public int terraceWaterY() {
            return terrace == null ? Integer.MIN_VALUE
                    : (int) Math.floor(point(terrace.streamS())[7] + terrace.height()) - 2;
        }

        /** Whether a column is the terrace stream's channel (across the shelf, and along its front to the strands). */
        public boolean terraceChannel(Geo g) {
            if (terrace == null || g.side() != terrace.side()) {
                return false;
            }
            double front = terraceFrontU(g.s(), g.side());
            if (Double.isNaN(front)) {
                return false;
            }
            double back = front + terraceDepth(g.s(), g.side());
            double u = g.u();
            double ds = g.s() - terrace.streamS();
            if (Math.abs(ds) <= 1.5 && u >= front + 1 && u <= back + 0.5) {
                return true; // across the shelf
            }
            double lo = 0;
            double hi = 0;
            for (double o : terrace.strands()) {
                lo = Math.min(lo, o);
                hi = Math.max(hi, o);
            }
            return ds >= lo - 0.5 && ds <= hi + 0.5 && u >= front + 1 && u <= front + 2.5; // along the front
        }
    }
}
