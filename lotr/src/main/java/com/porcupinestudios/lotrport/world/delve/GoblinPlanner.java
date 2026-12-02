package com.porcupinestudios.lotrport.world.delve;

import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.SplittableRandom;

/**
 * Plans a goblin town (layout {@code goblin}) around an anchor, from its spec's sections, each optional:
 * <ul>
 * <li>{@code town}: a rift under the mountain (as deep as the ground over it allows, {@code cover} under it), its pool
 * and falls, scaffold levels (platforms against both walls, walkways between them, bridges across, ladders between
 * levels, huts, braziers, hanging cages);</li>
 * <li>{@code throne}: the Great Goblin's deck on a rock spire, bridged to both walls;</li>
 * <li>{@code porch}: the Front Porch, a cave in a steep slope. With {@code over_town} it is looked for first on the
 * mountainside right over the cavern, so its chute drops through the rock beside the cavern to a landing that opens
 * straight onto a town level (issue #109: the film's fall into Goblin Town); else (or if no slope there fits) near
 * {@code near} (or the anchor), its chute to a landing on a town level below and a tunnel into the town's end. Armed
 * ({@code chute}) or a harmless decoy;</li>
 * <li>{@code lake}: Gollum's lake beyond the rift's far end at the pool's level, a flooded tunnel to it (the deep
 * falls drop into the pool);</li>
 * <li>{@code back_door}: a door in a slope on the far side, a tunnel up to it from the lake (or the pool).</li>
 * </ul>
 * Returns null where a scattered copy doesn't fit (no room under the ground, no slope for its porch).
 */
public final class GoblinPlanner {
    private final DelveSpec spec;
    private final JsonObject j;
    private final Ground ground;
    private final long seed;
    private final SplittableRandom rnd;
    private final int ax;
    private final int az;
    private final boolean scattered;
    private final Palette pal;
    private final List<Piece> pieces = new ArrayList<>();
    private final Map<String, int[]> doorways = new HashMap<>();
    private final StringBuilder log = new StringBuilder();
    private RiftShape rift;
    private int poolTop;
    private int[] levels = new int[0];

    /** A platform: where a wall's gallery widens to {@code depth} (rail to rock) over rows u0..u1. */
    private record Plat(int level, int y, int sign, int u0, int u1, int depth) {}

    private final List<Plat> plats = new ArrayList<>();
    /**
     * The throne's level, y, centre, half width, bridges' half width and half length, for the scaffold to bridge to.
     */
    private int[] throneAt;

    private GoblinPlanner(DelveSpec spec, long worldSeed, Ground ground, int ax, int az) {
        this.spec = spec;
        this.j = spec.json;
        this.ground = ground;
        this.ax = ax;
        this.az = az;
        this.scattered = spec.scatter != null;
        this.seed = Rng.mix(worldSeed ^ Rng.mix(spec.salt) ^ Rng.hash(0, ax, az, 7));
        this.rnd = new SplittableRandom(seed);
        this.pal = spec.palettes.get("goblin");
        if (pal == null) {
            throw new IllegalArgumentException("delve " + spec.name + ": a goblin layout needs a \"goblin\" palette");
        }
    }

    /** The plan of a goblin town around (ax, az), or null if it doesn't fit there. */
    public static DelvePlan plan(DelveSpec spec, long worldSeed, Ground ground, int ax, int az) {
        return new GoblinPlanner(spec, worldSeed, ground, ax, az).run();
    }

    private int range(JsonObject o, String k) {
        int[] r = J.range(o, k);
        return r[0] + (r[1] > r[0] ? rnd.nextInt(r[1] - r[0] + 1) : 0);
    }

    private DelvePlan run() {
        log.append(String.format("goblin %s at (%d, %d)%n", spec.name, ax, az));
        if (j.has("town") && !town(j.getAsJsonObject("town"))) {
            return null;
        }
        if (j.has("throne") && rift != null) {
            throne(j.getAsJsonObject("throne"));
        }
        // the porch before the scaffolding: a landing in the town's wall clears the platforms in its way and gets its own
        if (j.has("porch") && !porch(j.getAsJsonObject("porch")) && scattered) {
            return null;
        }
        if (rift != null) {
            scaffold(j.getAsJsonObject("town"));
        }
        int[] from = null;
        if (j.has("lake") && rift != null) {
            from = lake(j.getAsJsonObject("lake"));
        }
        if (j.has("back_door")) {
            JsonObject bd = j.getAsJsonObject("back_door");
            if (!bd.has("chance") || rnd.nextDouble() < bd.get("chance").getAsDouble()) {
                if (from == null && rift != null) {
                    from = new int[] {rift.x(rift.length - 4, 0), poolTop, rift.z(rift.length - 4, 0)};
                }
                if (from != null) {
                    backDoor(bd, from);
                }
            }
        }
        if (pieces.isEmpty()) {
            return null;
        }
        log.append(String.format("  %d pieces%n", pieces.size()));
        return new DelvePlan(spec, seed, 0, 0, List.of(), List.of(), List.copyOf(pieces), List.of(), true,
                log.toString(), doorways);
    }

    // ---- the rift ----

    private boolean town(JsonObject t) {
        int length = range(t, "length");
        double hw = range(t, "half_width");
        int height = range(t, "height");
        String axis = J.s(t, "axis");
        boolean alongX = axis.equals("x") || (axis.equals("random") && rnd.nextBoolean());
        int start = (alongX ? ax : az) - length / 2;
        int line = alongX ? az : ax;
        double groundMin = Double.MAX_VALUE;
        for (int u = 0; u <= length; u += 8) {
            for (int v = (int) -hw; v <= hw; v += 8) {
                int x = alongX ? start + u : line + v;
                int z = alongX ? line + v : start + u;
                groundMin = Math.min(groundMin, ground.height(x, z));
            }
        }
        int top = (int) Math.min(groundMin - J.i(t, "cover"), J.i(t, "max_top"));
        int bottom = top - height;
        if (bottom < J.i(t, "min_bottom")) {
            bottom = J.i(t, "min_bottom");
            if (top - bottom < J.i(t, "min_height")) {
                log.append(String.format("  no room under the ground (ground %.0f)%n", groundMin));
                return false;
            }
        }
        rift = new RiftShape(alongX, start, line, length, bottom, top, hw, J.d(t, "roughness"), seed + 1,
                RiftShape.Shape.of(J.o(t, "shape")));
        poolTop = bottom + J.i(t, "pool_depth");
        JsonObject lv = J.o(t, "levels");
        int gap = J.i(lv, "gap");
        int y0 = bottom + (int) Math.round(J.d(lv, "from") * (top - bottom));
        int y1 = bottom + (int) Math.round(J.d(lv, "to") * (top - bottom));
        List<Integer> ys = new ArrayList<>();
        for (int y = y0; y <= y1; y += gap) {
            ys.add(y);
        }
        levels = ys.stream().mapToInt(Integer::intValue).toArray();
        int falls = J.i(t, "falls");
        int reachAll = (int) rift.reach() + 4;
        for (int i = 0; i < falls; i++) {
            int u = (int) (length * (0.15 + 0.7 * rnd.nextDouble()));
            int sign = rnd.nextBoolean() ? 1 : -1;
            int spring = poolTop + 20 + rnd.nextInt(Math.max(1, top - poolTop - 35));
            int a = rift.wallFrom(u, spring, sign, 0, reachAll);
            this.falls.add(new int[] {u, sign, spring, a});
            pieces.add(new GoblinPieces.FallPiece(rift, poolTop, u, sign, spring, a, pal));
        }
        pieces.add(new GoblinPieces.RiftPiece(rift, poolTop, pal).zone("town"));
        log.append(String.format("  rift along %s, %d long, half %.0f, y %d..%d (ground %.0f), pool to %d, %d levels%n",
                alongX ? "x" : "z", length, hw, bottom, top, groundMin, poolTop, levels.length));
        // platforms on both walls of every level
        JsonObject p = J.o(t, "platforms");
        int endMargin = J.i(p, "end_margin");
        for (int k = 0; k < levels.length; k++) {
            int y = levels[k];
            for (int sign : new int[] {-1, 1}) {
                int u = endMargin + rnd.nextInt(Math.max(1, J.range(p, "spacing")[0]));
                while (u < length - endMargin) {
                    int len = range(p, "length");
                    int depth = range(p, "depth");
                    addPlatform(k, y, sign, u, u + len - 1, depth);
                    u += len + range(p, "spacing");
                }
            }
        }
        return true;
    }

    /**
     * Doorway "town" for {@code /lotr_delve goto}: on the lowest level's gallery nearest the cavern's middle, a step
     * in from its rail, looking across the cavern (its 5th value is the side to face).
     */
    private void townView(List<Gallery> galleries) {
        int mid = rift.length / 2;
        Gallery best = null;
        int bestU = -1;
        for (Gallery g : galleries) {
            if (g.k != 0) {
                continue;
            }
            for (int d = 0; d < rift.length / 2; d++) {
                for (int u : new int[] {mid - d, mid + d}) {
                    if (u > 0 && u < rift.length && g.edge[u] >= 0 && g.wall[u] - g.edge[u] >= 3
                            && (best == null || d < Math.abs(bestU - mid))) {
                        best = g;
                        bestU = u;
                    }
                }
            }
        }
        if (best == null) {
            return;
        }
        int v = best.sign * (best.edge[bestU] + 2);
        // v runs along z when the rift runs along x, else along x; face back towards v = 0
        int look = rift.alongX ? (best.sign > 0 ? DelveSpec.N : DelveSpec.S) : (best.sign > 0 ? DelveSpec.W : DelveSpec.E);
        doorways.put("town", new int[] {rift.x(bestU, v), best.y, rift.z(bestU, v), -1, look});
    }

    /** A platform if the wall there leaves room for it (its rail goes where the rock leaves {@code depth}). */
    private Plat addPlatform(int k, int y, int sign, int u0, int u1, int depth) {
        int uc = (u0 + u1) / 2;
        double w = rift.halfAt(uc, y, sign);
        if (w < depth + 3 || u0 < 2 || u1 > rift.length - 2) {
            return null;
        }
        Plat pl = new Plat(k, y, sign, u0, u1, depth);
        plats.add(pl);
        return pl;
    }

    // ---- the scaffolding: a gallery along each wall of each level, bridges, ladders, supports ----

    /**
     * One level's walk along one wall (Aaron 2026-12-01, issue #157: the old walkways ran straight into the rock;
     * they should wind round it, and every deck reach the wall). Per row u: {@code wall}, how far out from the axis
     * the rock starts at the deck's level, foot height or head height (the nearest of the three), and {@code edge},
     * where the rail stands (-1: no deck in that row). The deck fills every row from its edge to the wall, so it
     * always meets the rock and never runs under it; the edge is the rock less the platform's depth (or the
     * walkway's width between platforms), pulled in smoothly where the rock bulges ({@code walkway_turn} blocks in
     * per block along at most), so the walk winds round the bulge instead of running into it.
     */
    static final class Gallery {
        final int k;
        final int y;
        final int sign;
        final int[] wall;
        final int[] edge;
        /** Which segment (run of rows with a deck) each row is in, -1 for none. */
        final int[] seg;
        final List<int[]> segs = new ArrayList<>();
        final Set<Integer> openings = new HashSet<>();
        final Set<Integer> posts = new HashSet<>();
        /** Rows a ladder comes up or goes down through (and the rows either side). */
        final Set<Integer> ladders = new HashSet<>();
        /** Rows where the landing's tunnel comes in from the rock: no hut against the wall there. */
        final Set<Integer> mouths = new HashSet<>();
        /** Support cells under the deck: {u, a, y, axis (0 y, 1 along u, 2 across)}. */
        final List<int[]> supports = new ArrayList<>();
        /** The smoothed edge before rounding, and how fast it may turn, to widen the deck later. */
        double[] smooth;
        double turn;

        /**
         * Brings the rail out to at most {@code e} over rows u0..u1 (a wider deck there), the rows round them
         * following within the turn; the deck still reaches the same rock.
         */
        void widen(int u0, int u1, int e) {
            for (int u = u0; u <= u1; u++) {
                smooth[u] = Math.min(smooth[u], e);
            }
            for (int u = 1; u < smooth.length; u++) {
                smooth[u] = Math.min(smooth[u], smooth[u - 1] + turn);
            }
            for (int u = smooth.length - 2; u >= 0; u--) {
                smooth[u] = Math.min(smooth[u], smooth[u + 1] + turn);
            }
            for (int u = 0; u < edge.length; u++) {
                if (edge[u] >= 0) {
                    edge[u] = Math.min(edge[u], (int) Math.floor(smooth[u]));
                }
            }
        }

        Gallery(int k, int y, int sign, int length) {
            this.k = k;
            this.y = y;
            this.sign = sign;
            wall = new int[length + 1];
            edge = new int[length + 1];
            seg = new int[length + 1];
            java.util.Arrays.fill(edge, -1);
            java.util.Arrays.fill(seg, -1);
        }

        boolean deck(int u) {
            return u >= 0 && u < edge.length && edge[u] >= 0;
        }

        /** Whether rows u0..u1 all have a deck in one segment, with its rail straight (no corner). */
        boolean straight(int u0, int u1) {
            if (u0 < 0 || u1 >= edge.length || !deck(u0)) {
                return false;
            }
            for (int u = u0; u <= u1; u++) {
                if (seg[u] != seg[u0] || edge[u] != edge[u0]) {
                    return false;
                }
            }
            return true;
        }

        /** Whether a block is in this gallery's walk: its deck, or the two blocks over it. */
        boolean walk(int u, int a, int yy) {
            return deck(u) && a >= edge[u] && a < wall[u] && yy >= y - 1 && yy <= y + 2;
        }
    }

    /** How far out from the axis the rock starts at (u, y) on side sign, at the deck, foot or head height. */
    private int wallAt(int u, int y, int sign, int max) {
        for (int a = 0; a <= max; a++) {
            int x = rift.x(u, sign * a);
            int z = rift.z(u, sign * a);
            if (!rift.inside(x, y - 1, z) || !rift.inside(x, y, z) || !rift.inside(x, y + 1, z)) {
                return a;
            }
        }
        return max + 1;
    }

    private boolean open(int u, int a, int yy) {
        return inDome(u, a, yy) || inCarved(u, a, yy) || rift.inside(rift.x(u, a), yy, rift.z(u, a));
    }

    /**
     * Whether a block is in the landing's cave (with a block to spare), which is dug and strawed after the scaffolding
     * is planned: air, so no support ends on rock there, and nothing of the scaffolding goes in it either.
     */
    private boolean inDome(int u, int a, int yy) {
        if (dome == null || yy < dome[2] - 1 || yy > dome[2] + dome[4]) {
            return false;
        }
        double dx = rift.x(u, a) - dome[0];
        double dz = rift.z(u, a) - dome[1];
        return dx * dx + dz * dz <= (dome[3] + 1.5) * (dome[3] + 1.5);
    }

    /** Whether a block is within d blocks (across) of the landing's cave. */
    private boolean nearDome(int u, int signedA, int d) {
        if (dome == null) {
            return false;
        }
        double dx = rift.x(u, signedA) - dome[0];
        double dz = rift.z(u, signedA) - dome[1];
        return dx * dx + dz * dz <= (dome[3] + d) * (double) (dome[3] + d);
    }

    /** The waterfalls: row, side, the spring's height, and how far out the spring is (the column one block in). */
    private final List<int[]> falls = new ArrayList<>();

    /** Whether a block is in a waterfall's column (or the spring's), which nothing of the scaffolding may take. */
    private boolean inFall(int u, int signedA, int yy) {
        for (int[] f : falls) {
            if (f[0] == u && Integer.signum(signedA) == f[1] && yy <= f[2]
                    && (Math.abs(signedA) == f[3] - 1 || Math.abs(signedA) == f[3])) {
                return true;
            }
        }
        return false;
    }

    /** Whether a waterfall on this side comes down within d rows of u. */
    private boolean nearFall(int sign, int u, int d) {
        for (int[] f : falls) {
            if (f[1] == sign && Math.abs(f[0] - u) <= d) {
                return true;
            }
        }
        return false;
    }

    /** The landing's cave when it opens on the town: x, z, floor y, radius, height; null without one. */
    private int[] dome;

    private Gallery gallery(int k, int sign, List<Plat> mine, int width, double turn, int[] minEdge) {
        int length = rift.length;
        Gallery g = new Gallery(k, levels[k], sign, length);
        int max = rift.reach() + 2;
        double[] f = new double[length + 1];
        java.util.Arrays.fill(f, Double.MAX_VALUE);
        int first = Integer.MAX_VALUE;
        int last = Integer.MIN_VALUE;
        for (Plat p : mine) {
            first = Math.min(first, p.u0());
            last = Math.max(last, p.u1());
        }
        if (first > last) {
            return g;
        }
        for (int u = Math.max(1, first); u <= Math.min(length - 1, last); u++) {
            g.wall[u] = wallAt(u, g.y, sign, max);
            int want = width;
            for (Plat p : mine) {
                if (u >= p.u0() && u <= p.u1()) {
                    want = p.depth();
                }
            }
            f[u] = g.wall[u] - want;
        }
        // the largest edge no further out than wanted anywhere that turns at most `turn` blocks per block along
        for (int u = 1; u <= length; u++) {
            f[u] = Math.min(f[u], f[u - 1] + turn);
        }
        for (int u = length - 1; u >= 0; u--) {
            f[u] = Math.min(f[u], f[u + 1] + turn);
        }
        g.smooth = f;
        g.turn = turn;
        for (int u = Math.max(1, first); u <= Math.min(length - 1, last); u++) {
            int e = (int) Math.floor(f[u]);
            if (e >= Math.max(2, minEdge[u]) && g.wall[u] - e >= 3) {
                g.edge[u] = e;
            }
        }
        for (int u = 0; u <= length; u++) {
            if (!g.deck(u)) {
                continue;
            }
            if (u == 0 || !g.deck(u - 1)) {
                g.segs.add(new int[] {u, u});
            }
            g.segs.get(g.segs.size() - 1)[1] = u;
            g.seg[u] = g.segs.size() - 1;
        }
        // a lone row or two isn't a walk
        for (int i = 0; i < g.segs.size(); i++) {
            int[] sg = g.segs.get(i);
            if (sg[1] - sg[0] < 2) {
                for (int u = sg[0]; u <= sg[1]; u++) {
                    g.edge[u] = -1;
                    g.seg[u] = -1;
                }
            }
        }
        return g;
    }

    /** Union-find over every gallery segment: what the bridges and ladders join. */
    private static final class Joins {
        final Map<Long, Integer> id = new HashMap<>();
        final List<Integer> parent = new ArrayList<>();

        int of(Gallery g, int seg) {
            return id.computeIfAbsent(((long) g.k << 32) ^ ((g.sign + 1L) << 24) ^ seg, key -> {
                parent.add(parent.size());
                return parent.size() - 1;
            });
        }

        int find(int i) {
            while (parent.get(i) != i) {
                parent.set(i, parent.get(parent.get(i)));
                i = parent.get(i);
            }
            return i;
        }

        boolean join(int a, int b) {
            int ra = find(a);
            int rb = find(b);
            if (ra == rb) {
                return false;
            }
            parent.set(ra, rb);
            return true;
        }

        int groups() {
            Set<Integer> roots = new HashSet<>();
            for (int i = 0; i < parent.size(); i++) {
                roots.add(find(i));
            }
            return roots.size();
        }
    }

    private Gallery galleryOf(List<Gallery> galleries, int k, int sign) {
        for (Gallery g : galleries) {
            if (g.k == k && g.sign == sign) {
                return g;
            }
        }
        return null;
    }

    /** The ladder's a (the hatch; its plank pillar is a + 1) between two galleries at u, or -1 if it doesn't fit. */
    private int ladderAt(Gallery lo, Gallery up, int u, Set<Integer> taken) {
        // deck two rows either way; the ladder goes inside every rail on its row and the rows beside it, so no corner
        // of a rail closes it in (before 2026-12-01 both rails had to be straight 5 rows, which small towns' rough
        // walls seldom gave, so whole levels went unjoined)
        if (!bridgeable(lo, u) || !bridgeable(up, u)) {
            return -1;
        }
        // a post's brace steps out along its own row, so only the ladder's row must be clear of posts
        if (up.posts.contains(u) || lo.posts.contains(u)) {
            return -1;
        }
        for (int w = u - 2; w <= u + 2; w++) {
            if (lo.openings.contains(w) || up.openings.contains(w) || lo.ladders.contains(w) || up.ladders.contains(w)) {
                return -1;
            }
        }
        for (int w = u - 5; w <= u + 5; w++) {
            if (taken.contains(w)) {
                return -1;
            }
        }
        int a = 0;
        for (int w = u - 1; w <= u + 1; w++) {
            a = Math.max(a, Math.max(lo.edge[w], up.edge[w]) + 1);
        }
        // below: the ladder, its pillar and a block to walk past them; above: the hatch and the pillar's top
        if (a + 2 > lo.wall[u] - 1 || a + 1 > up.wall[u] - 1) {
            return -1;
        }
        for (int yy = lo.y; yy < up.y; yy++) {
            if (!open(u, lo.sign * a, yy) || !open(u, lo.sign * (a + 1), yy)) {
                return -1;
            }
        }
        return a;
    }

    private void scaffold(JsonObject t) {
        JsonObject br = J.o(t, "bridges");
        JsonObject hut = J.o(t, "huts");
        int maxPost = J.i(t, "max_post");
        int width = J.i(t, "walkway_width");
        double turn = J.d(t, "walkway_turn");
        int length = rift.length;
        // the throne's ledges stay out of its way
        int[] minEdge = new int[length + 1];
        List<Gallery> galleries = new ArrayList<>();
        for (int k = 0; k < levels.length; k++) {
            for (int sign : new int[] {-1, 1}) {
                int kk = k;
                int ss = sign;
                java.util.Arrays.fill(minEdge, 0);
                if (throneAt != null && throneAt[0] == k) {
                    int uc = throneAt[2];
                    int hl = J.i(J.o(j, "throne"), "half_length");
                    for (int u = Math.max(0, uc - hl - 3); u <= Math.min(length, uc + hl + 3); u++) {
                        minEdge[u] = throneAt[3] + 3;
                    }
                }
                List<Plat> mine = plats.stream().filter(p -> p.level() == kk && p.sign() == ss).toList();
                galleries.add(gallery(k, sign, mine, width, turn, minEdge));
            }
        }
        Joins joins = new Joins();
        for (Gallery g : galleries) {
            for (int i = 0; i < g.segs.size(); i++) {
                if (g.edge[g.segs.get(i)[0]] >= 0) {
                    joins.of(g, i);
                }
            }
        }
        // the throne's bridges to both walls
        if (throneAt != null) {
            int k = throneAt[0];
            int uc = throneAt[2];
            int hw = throneAt[3];
            int bh = throneAt[4];
            int joined = -1;
            for (int sign : new int[] {-1, 1}) {
                Gallery g = galleryOf(galleries, k, sign);
                if (g == null || !g.deck(uc - bh - 1) || !g.deck(uc + bh + 1) || g.seg[uc - bh - 1] != g.seg[uc + bh + 1]) {
                    log.append(String.format("  no ledge for the throne's bridge on side %d%n", sign));
                    continue;
                }
                int[] ends = new int[2 * bh + 3];
                int[] throneEnd = new int[2 * bh + 3];
                for (int w = -bh - 1; w <= bh + 1; w++) {
                    ends[w + bh + 1] = g.edge[uc + w];
                    throneEnd[w + bh + 1] = -hw;
                }
                for (int u = uc - bh; u <= uc + bh; u++) {
                    g.openings.add(u);
                }
                Piece piece = sign < 0
                        ? new GoblinPieces.BridgePiece(rift, levels[k], uc, ends, throneEnd, bh, 0, false, pal)
                        : new GoblinPieces.BridgePiece(rift, levels[k], uc, throneEnd, ends, bh, 0, false, pal);
                pieces.add(piece);
                connectors.add(new Object[] {piece, joins.of(g, g.seg[uc])});
                bridges.add(new int[] {levels[k], uc, bh});
                int id = joins.of(g, g.seg[uc]);
                if (joined >= 0) {
                    joins.join(joined, id);
                }
                joined = id;
            }
        }
        // bridges across each level, between platforms facing each other
        for (int k = 0; k < levels.length; k++) {
            Gallery left = galleryOf(galleries, k, -1);
            Gallery right = galleryOf(galleries, k, 1);
            List<Plat[]> pairs = new ArrayList<>();
            for (Plat l : plats) {
                for (Plat r : plats) {
                    if (l.level() == k && r.level() == k && l.sign() < 0 && r.sign() > 0
                            && Math.min(l.u1(), r.u1()) - Math.max(l.u0(), r.u0()) >= 3) {
                        pairs.add(new Plat[] {l, r});
                    }
                }
            }
            shuffle(pairs);
            int made = 0;
            Set<Plat> used = new HashSet<>();
            for (Plat[] pr : pairs) {
                if (used.contains(pr[0]) || used.contains(pr[1])) {
                    continue;
                }
                if (made >= J.i(br, "min_per_level") && rnd.nextDouble() >= J.d(br, "chance")) {
                    continue;
                }
                int lo = Math.max(pr[0].u0(), pr[1].u0()) + 1;
                int hi = Math.min(pr[0].u1(), pr[1].u1()) - 1;
                if (bridge(left, right, (lo + hi) / 2, br, joins)) {
                    used.add(pr[0]);
                    used.add(pr[1]);
                    made++;
                }
            }
        }
        // the posts along each rail (every 4th row, both ends of a segment), then ladders clear of them
        for (Gallery g : galleries) {
            for (int[] sg : g.segs) {
                for (int u = sg[0]; u <= sg[1]; u++) {
                    if (g.deck(u) && (u == sg[0] || u == sg[1] || (u - sg[0]) % 4 == 0) && !g.openings.contains(u)
                            && !inFall(u, g.sign * g.edge[u], g.y + 1)) {
                        g.posts.add(u);
                    }
                }
            }
        }
        int ladders = (J.i(t, "ladders_per_level") + 1) / 2;
        Set<Long> ladderAt = new HashSet<>();
        for (int k = 1; k < levels.length; k++) {
            for (int sign : new int[] {-1, 1}) {
                Gallery lo = galleryOf(galleries, k - 1, sign);
                Gallery up = galleryOf(galleries, k, sign);
                List<Integer> us = new ArrayList<>();
                for (int u = 2; u < length - 1; u++) {
                    us.add(u);
                }
                shuffle(us);
                int made = 0;
                Set<Integer> taken = new HashSet<>();
                for (int u : us) {
                    if (made >= ladders) {
                        break;
                    }
                    if (ladder(lo, up, u, taken, joins)) {
                        made++;
                    }
                }
                // too few where the decks already meet: bring the rails out for the rest
                for (int u : us) {
                    if (made >= ladders) {
                        break;
                    }
                    if (lo != null && up != null && lo.deck(u) && up.deck(u) && ladderAt(lo, up, u, taken) < 0
                            && widenFor(lo, up, u) && ladder(lo, up, u, taken, joins)) {
                        made++;
                    }
                }
            }
        }
        // every part of the scaffolding reachable from every other: more ladders and bridges where it isn't
        int before = joins.groups();
        boolean added = true;
        while (joins.groups() > 1 && added) {
            added = false;
            for (int k = 0; k < levels.length && !added; k++) {
                for (int sign : new int[] {-1, 1}) {
                    Gallery g = galleryOf(galleries, k, sign);
                    Gallery up = k + 1 < levels.length ? galleryOf(galleries, k + 1, sign) : null;
                    Gallery across = sign < 0 ? galleryOf(galleries, k, 1) : null;
                    for (int u = 2; u < length - 1 && !added; u++) {
                        if (!g.deck(u)) {
                            continue;
                        }
                        int me = joins.of(g, g.seg[u]);
                        if (up != null && up.deck(u) && joins.find(me) != joins.find(joins.of(up, up.seg[u]))) {
                            added = ladder(g, up, u, new HashSet<>(), joins)
                                    || (widenFor(g, up, u) && ladder(g, up, u, new HashSet<>(), joins));
                        }
                        if (!added && across != null && across.deck(u)
                                && joins.find(me) != joins.find(joins.of(across, across.seg[u]))) {
                            added = bridge(g, across, u, br, joins);
                        }
                    }
                }
            }
        }
        if (joins.groups() > 1) {
            // what can't be joined isn't built: keep the part with the most deck, drop the rest and their ladders
            Map<Integer, Integer> rows = new HashMap<>();
            for (Gallery g : galleries) {
                for (int u = 0; u <= length; u++) {
                    if (g.deck(u)) {
                        rows.merge(joins.find(joins.of(g, g.seg[u])), 1, Integer::sum);
                    }
                }
            }
            int main = rows.entrySet().stream().max(Map.Entry.comparingByValue()).orElseThrow().getKey();
            int dropped = 0;
            for (Gallery g : galleries) {
                for (int u = 0; u <= length; u++) {
                    if (g.deck(u) && joins.find(joins.of(g, g.seg[u])) != main) {
                        g.edge[u] = -1;
                        dropped++;
                    }
                }
            }
            for (Object[] c : connectors) {
                if (joins.find((Integer) c[1]) != main) {
                    pieces.remove(c[0]);
                }
            }
            log.append(String.format("  scaffolding in %d parts that don't join (%d before mending): %d rows of deck "
                    + "cut off, left out%n", joins.groups(), before, dropped));
        }
        if (entryAt != null) {
            entryTunnel(galleries);
        }
        // supports, from the top level down: a post that comes down on a lower rail makes that row a post
        for (int k = levels.length - 1; k >= 0; k--) {
            for (int sign : new int[] {-1, 1}) {
                Gallery g = galleryOf(galleries, k, sign);
                Gallery below = k > 0 ? galleryOf(galleries, k - 1, sign) : null;
                List<Integer> rows = new ArrayList<>(g.posts);
                java.util.Collections.sort(rows);
                for (int u : rows) {
                    if (!g.deck(u)) {
                        continue;
                    }
                    supports(g, below, galleries, u, maxPost);
                }
            }
        }
        // the galleries themselves, one piece per segment, with their platforms' huts and braziers
        int segments = 0;
        for (Gallery g : galleries) {
            for (int[] sg : g.segs) {
                if (!g.deck(sg[0])) {
                    continue;
                }
                List<Integer> huts = new ArrayList<>();
                List<Integer> braziers = new ArrayList<>();
                for (Plat p : plats) {
                    if (p.level() != g.k || p.sign() != g.sign || p.u0() > sg[1] || p.u1() < sg[0]) {
                        continue;
                    }
                    int uc = (p.u0() + p.u1()) / 2;
                    // nothing against the wall where a waterfall comes down or the landing's cave opens
                    boolean clear = !nearFall(g.sign, uc, 3) && !nearDome(uc, g.sign * g.wall[uc], 6);
                    for (int u = uc - 2; u <= uc + 2; u++) {
                        clear &= !g.mouths.contains(u);
                    }
                    for (int u = uc - 4; u <= uc + 4; u++) {
                        clear &= !g.ladders.contains(u) && !g.openings.contains(u);
                    }
                    if (!clear) {
                        continue;
                    }
                    if (p.depth() >= J.i(hut, "min_depth") && p.u1() - p.u0() + 1 >= J.i(hut, "min_length")
                            && rnd.nextDouble() < J.d(hut, "chance")) {
                        huts.add(uc);
                    } else if (rnd.nextDouble() < J.d(t, "braziers")) {
                        braziers.add(uc);
                    }
                }
                pieces.add(new GoblinPieces.PlatformPiece(rift, g.y, g.sign, sg[0], sg[1], g.edge, g.wall, g.openings,
                        g.posts, g.supports, huts, braziers, pal));
                segments++;
            }
        }
        townView(galleries);
        // cages hanging from the roof
        for (int i = 0; i < J.i(t, "cages"); i++) {
            int u = (int) (rift.length * (0.1 + 0.8 * rnd.nextDouble()));
            int y = levels.length == 0 ? poolTop + 20 : levels[rnd.nextInt(levels.length)] + 3 + rnd.nextInt(4);
            double w = rift.halfAt(u, y);
            int v = (int) ((rnd.nextDouble() - 0.5) * w);
            int x = rift.x(u, v);
            int z = rift.z(u, v);
            int topY = y;
            while (topY < rift.top && rift.inside(x, topY + 1, z)) {
                topY++;
            }
            if (topY - y <= J.i(t, "max_chain") && cageClear(galleries, u, v, y - 1, topY)) {
                pieces.add(new GoblinPieces.CagePiece(x, z, y, topY, pal));
            }
        }
        log.append(String.format("  %d platforms, %d gallery segments, %d ladders%n", plats.size(), segments,
                ladderCount));
    }

    private int ladderCount;
    /** Ladders and bridges with a segment they join, to drop with it if it's cut off. */
    private final List<Object[]> connectors = new ArrayList<>();
    /** Every ladder so far: {u, a, sign, y low, y high}. */
    private final List<int[]> ladderSpots = new ArrayList<>();
    /** Every bridge so far: {y, u, half}. */
    private final List<int[]> bridges = new ArrayList<>();

    /**
     * Whether a cage's chain at (u, v) from y0 to y1 keeps a block clear of every gallery (deck, walk, rail and
     * supports) and bridge, so nothing hangs through a walk.
     */
    private boolean cageClear(List<Gallery> galleries, int u, int v, int y0, int y1) {
        // nothing hangs into the king's court: he walks there and his crown is five blocks up
        if (throneAt != null && Math.abs(u - throneAt[2]) <= throneAt[5] + 2 && Math.abs(v) <= throneAt[3] + 2
                && y1 >= throneAt[1] - 1) {
            return false;
        }
        int sign = v < 0 ? -1 : 1;
        int a = Math.abs(v);
        for (int yy = y0; yy <= y1; yy++) {
            for (int du = -1; du <= 1; du++) {
                for (int da = -1; da <= 1; da++) {
                    for (Gallery g : galleries) {
                        if (g.sign == sign && g.walk(u + du, a + da, yy)) {
                            return false;
                        }
                    }
                }
            }
            for (int[] l : ladderSpots) {
                if (l[2] == sign && Math.abs(l[0] - u) <= 1 && Math.abs(l[1] - a) <= 2 && yy >= l[3] - 1 && yy <= l[4]) {
                    return false;
                }
            }
            for (int[] b : bridges) {
                if (Math.abs(u - b[1]) <= b[2] + 2 && yy >= b[0] - 6 && yy <= b[0] + 3) {
                    return false;
                }
            }
        }
        for (Gallery g : galleries) {
            for (int[] c : g.supports) {
                if (g.sign == sign && Math.abs(c[0] - u) <= 1 && Math.abs(c[1] - a) <= 1 && c[2] >= y0 && c[2] <= y1) {
                    return false;
                }
            }
        }
        return true;
    }

    /**
     * Where no ladder fits as the galleries are (the wall leans in going up, so the gallery above stands further out
     * than the one below; or a rail turns a corner right there), bring both rails out at u (the decks wider there,
     * straight two rows either way) so one does. Only where no bridge, ladder or the throne's ledge is near enough to be
     * moved, and the ladder's way up is open.
     */
    private boolean widenFor(Gallery lo, Gallery up, int u) {
        if (up.posts.contains(u) || lo.posts.contains(u)) {
            return false;
        }
        // the ladder as far out as the rock lets it (so the rails move as little as they can): its pillar under the
        // rock above, and a block to walk past it below
        int a = Integer.MAX_VALUE;
        for (int w = u - 2; w <= u + 2; w++) {
            if (!lo.deck(w) || lo.seg[w] != lo.seg[u] || !up.deck(w) || up.seg[w] != up.seg[u]) {
                return false;
            }
            if (Math.abs(w - u) <= 1) {
                a = Math.min(a, Math.min(up.wall[w] - 2, lo.wall[w] - 3));
            }
        }
        int toLo = a - 1;
        if (toLo < 2) {
            return false;
        }
        // the rails move only where nothing is built against them: no bridge (and its rail rows), ladder or throne
        int[][] keep = new int[2][];
        Gallery[] both = {lo, up};
        int[] to = {toLo, a - 1};
        for (int i = 0; i < 2; i++) {
            Gallery g = both[i];
            int[] before = g.edge.clone();
            double[] smooth = g.smooth.clone();
            g.widen(u - 2, u + 2, to[i]);
            keep[i] = g.edge.clone();
            System.arraycopy(before, 0, g.edge, 0, before.length);
            System.arraycopy(smooth, 0, g.smooth, 0, smooth.length);
            for (int w = 0; w < before.length; w++) {
                if (keep[i][w] == before[w]) {
                    continue;
                }
                for (int d = -2; d <= 2; d++) {
                    if (g.openings.contains(w + d) || g.ladders.contains(w + d)) {
                        return false;
                    }
                }
                if (throneAt != null && throneAt[0] == g.k && Math.abs(w - throneAt[2]) < 40) {
                    return false;
                }
            }
        }
        for (int yy = lo.y; yy < up.y; yy++) {
            if (!open(u, lo.sign * a, yy) || !open(u, lo.sign * (a + 1), yy)) {
                return false;
            }
        }
        lo.widen(u - 2, u + 2, toLo);
        up.widen(u - 2, u + 2, a - 1);
        return true;
    }

    /** A ladder between two galleries at u if it fits; joins their segments. */
    private boolean ladder(Gallery lo, Gallery up, int u, Set<Integer> taken, Joins joins) {
        if (lo == null || up == null || !lo.deck(u) || !up.deck(u)) {
            return false;
        }
        int a = ladderAt(lo, up, u, taken);
        if (a < 0) {
            return false;
        }
        Piece piece = new GoblinPieces.LadderPiece(rift, lo.sign, u, a, lo.y, up.y, pal);
        pieces.add(piece);
        connectors.add(new Object[] {piece, joins.of(lo, lo.seg[u])});
        ladderSpots.add(new int[] {u, a, lo.sign, lo.y, up.y});
        taken.add(u);
        // the ladder's rows keep their rail but no post, and nothing else comes down through them
        for (int w = u - 1; w <= u + 1; w++) {
            lo.ladders.add(w);
            up.ladders.add(w);
        }
        up.posts.remove(u);
        joins.join(joins.of(lo, lo.seg[u]), joins.of(up, up.seg[u]));
        ladderCount++;
        return true;
    }

    /**
     * Whether a bridge 3 wide can leave a gallery at row u: deck on rows u-2..u+2 in one segment, and the rail stepping
     * at most a block between rows (before 2026-12-01 the rail had to be straight 7 rows, which a gallery following a
     * rough wall seldom is, so small towns' walls went unjoined).
     */
    private boolean bridgeable(Gallery g, int u) {
        if (g == null || u - 2 < 0 || u + 2 >= g.edge.length || !g.deck(u) || nearFall(g.sign, u, 2)) {
            return false;
        }
        for (int w = u - 2; w <= u + 2; w++) {
            if (!g.deck(w) || g.seg[w] != g.seg[u] || (w > u - 2 && Math.abs(g.edge[w] - g.edge[w - 1]) > 1)) {
                return false;
            }
        }
        return true;
    }

    /** A bridge across a level at ub, from the left gallery's rail to the right one's. */
    private boolean bridge(Gallery left, Gallery right, int ub, JsonObject br, Joins joins) {
        if (!bridgeable(left, ub) || !bridgeable(right, ub)) {
            return false;
        }
        for (int w = ub - 4; w <= ub + 4; w++) {
            if (left.openings.contains(w) || right.openings.contains(w) || left.ladders.contains(w)
                    || right.ladders.contains(w)) {
                return false;
            }
        }
        int span = left.edge[ub] + right.edge[ub];
        double sag = Math.min(J.d(br, "max_sag"), span * J.d(br, "sag"));
        boolean rope = rnd.nextDouble() < J.d(br, "rope_share");
        // each row from one gallery's rail to the other's, so a bridge meets a curving gallery without a gap
        int[] ls = new int[5];
        int[] rs = new int[5];
        for (int w = -2; w <= 2; w++) {
            ls[w + 2] = left.edge[ub + w];
            rs[w + 2] = right.edge[ub + w];
        }
        Piece piece = new GoblinPieces.BridgePiece(rift, left.y, ub, ls, rs, 1, rope ? sag : 0, rope, pal);
        pieces.add(piece);
        connectors.add(new Object[] {piece, joins.of(left, left.seg[ub])});
        bridges.add(new int[] {left.y, ub, 1});
        for (int w = -1; w <= 1; w++) {
            left.openings.add(ub + w);
            right.openings.add(ub + w);
        }
        joins.join(joins.of(left, left.seg[ub]), joins.of(right, right.seg[ub]));
        return true;
    }

    /**
     * What holds a gallery up under the rail at row u, always ending in the rock or on a deck below: a post straight
     * down to the rock (or onto the rail of the gallery below, whose row then gets a post too); else a brace stepping
     * out and down until it meets the rock; else a beam under the deck out to the wall. Nothing goes through another
     * gallery's walk or a ladder's way.
     */
    private void supports(Gallery g, Gallery below, List<Gallery> galleries, int u, int maxPost) {
        int a = g.edge[u];
        int top = g.y - 2;
        // a post straight down to the rock, or onto the rail of the gallery below
        for (int yy = top; yy >= top - maxPost; yy--) {
            if (!open(u, g.sign * a, yy)) {
                if (yy < top) {
                    for (int c = top; c > yy; c--) {
                        g.supports.add(new int[] {u, a, c, 0});
                    }
                    return;
                }
                break;
            }
            if (below != null && below.walk(u, a, yy)) {
                if (a == below.edge[u] && !below.openings.contains(u) && !below.ladders.contains(u)) {
                    for (int c = top; c >= below.y; c--) {
                        g.supports.add(new int[] {u, a, c, 0});
                    }
                    below.posts.add(u);
                    return;
                }
                break;
            }
            if (taken(galleries, g.sign, u, a, yy)) {
                break;
            }
        }
        // a brace stepping out and down to the rock
        List<int[]> cells = new ArrayList<>();
        int ca = a;
        int cy = top;
        boolean held = false;
        if (open(u, g.sign * ca, cy) && !taken(galleries, g.sign, u, ca, cy)) {
            cells.add(new int[] {u, ca, cy, 0});
            for (int step = 0; step < 2 * maxPost && !held; step++) {
                boolean out = step % 2 == 0;
                int na = out ? ca + 1 : ca;
                int ny = out ? cy : cy - 1;
                if (!open(u, g.sign * na, ny)) {
                    held = true;
                    break;
                }
                if (taken(galleries, g.sign, u, na, ny)) {
                    break;
                }
                // the step before a turn down is a beam across, the rest stand upright
                cells.get(cells.size() - 1)[3] = out ? 2 : 0;
                ca = na;
                cy = ny;
                cells.add(new int[] {u, ca, cy, 0});
            }
        }
        if (held) {
            g.supports.addAll(cells);
            return;
        }
        // a beam under the deck out to the wall
        List<int[]> beam = new ArrayList<>();
        for (int b = a; b <= rift.reach() + 2; b++) {
            if (taken(galleries, g.sign, u, b, top)) {
                return;
            }
            if (!open(u, g.sign * b, top)) {
                g.supports.addAll(beam);
                return;
            }
            beam.add(new int[] {u, b, top, 2});
        }
    }

    /**
     * Whether a support may not go in a block: some gallery's walk, a ladder's way (the ladder and its pillar, drawn
     * after the supports, so a brace through them would be cut in two), a waterfall or the landing's cave.
     */
    private boolean taken(List<Gallery> galleries, int sign, int u, int a, int yy) {
        if (blocked(galleries, sign, u, a, yy) || inDome(u, sign * a, yy) || inFall(u, sign * a, yy)
                || inCarved(u, sign * a, yy)) {
            return true;
        }
        for (int[] l : ladderSpots) {
            if (l[0] == u && l[2] == sign && (a == l[1] || a == l[1] + 1) && yy >= l[3] - 1 && yy <= l[4]) {
                return true;
            }
        }
        return false;
    }

    /** Whether a block is in some gallery's walk on this side (its deck or the space over it). */
    private static boolean blocked(List<Gallery> galleries, int sign, int u, int a, int yy) {
        for (Gallery g : galleries) {
            if (g.sign == sign && g.walk(u, a, yy)) {
                return true;
            }
        }
        return false;
    }

    private <T> void shuffle(List<T> list) {
        for (int i = list.size() - 1; i > 0; i--) {
            int k = rnd.nextInt(i + 1);
            T tmp = list.get(i);
            list.set(i, list.get(k));
            list.set(k, tmp);
        }
    }

    private void throne(JsonObject th) {
        if (levels.length == 0) {
            return;
        }
        int k = (int) Math.round(J.d(th, "level") * (levels.length - 1));
        int y = levels[k];
        int uc = (int) Math.round(J.d(th, "at") * rift.length);
        int hl = J.i(th, "half_length");
        double w = rift.halfAt(uc, y) * (1 - rift.roughness / 2);
        int hw = (int) Math.min(J.i(th, "half_width"), w - 6);
        if (hw < 4) {
            log.append("  no room for the throne\n");
            return;
        }
        int bh = J.i(th, "bridge_half");
        pieces.add(new GoblinPieces.ThronePiece(rift, y, uc, hl, hw, J.i(th, "spire_radius"), bh, pal));
        // ledges on both walls facing it (the scaffold bridges them to its sides); other platforms of its level
        // keep clear of it
        plats.removeIf(p -> p.level() == k && p.u1() >= uc - hl - 3 && p.u0() <= uc + hl + 3);
        for (int sign : new int[] {-1, 1}) {
            addPlatform(k, y, sign, uc - bh - 3, uc + bh + 3, 5);
        }
        throneAt = new int[] {k, y, uc, hw, bh, hl};
        doorways.put("throne", new int[] {rift.x(uc, 0), y, rift.z(uc, 0), -1});
        // the Great Goblin's seat (the slab's block, facing out over his court) and his walk round the deck
        // (ThroneKings reads them)
        int far = uc + hl - 1;
        doorways.put("throne_seat", new int[] {rift.x(far - 1, 0), y + 1, rift.z(far - 1, 0), (rift.plusU() + 2) % 4});
        int[][] walk = GoblinPieces.ThronePiece.walk(uc, hl, hw);
        for (int i = 0; i < walk.length; i++) {
            doorways.put("throne_walk_" + i, new int[] {rift.x(walk[i][0], walk[i][1]), y, rift.z(walk[i][0], walk[i][1]),
                -1});
        }
        log.append(String.format("  throne on level %d (y %d) at u %d%n", k, y, uc));
    }

    // ---- the Front Porch ----

    /**
     * How one of {@code porch.variants} fits a porch spot: its index (lower is better), how much the ground rises
     * behind the mouth (the tie-break between sides and spots: the most rock at its back) and the cave's floor y.
     */
    private record Fit(int index, double rise, JsonObject variant, int floor) {
        boolean beats(Fit o) {
            return o == null || index < o.index || (index == o.index && rise > o.rise);
        }
    }

    /** A porch spot: its mouth (x, z), the side it faces in from, its fit, and (over the town) landing y and wall side. */
    private record Site(int x, int z, int in, Fit fit, int landingY, int sign) {}

    /** The ground at a porch footprint's column (u in, v across) for a porch at (px, pz) facing in from side in. */
    private double groundAt(int px, int pz, int in, int u, int v) {
        int[] xz = porchXZ(px, pz, in, u, v);
        return ground.height(xz[0], xz[1]);
    }

    /**
     * Which of {@code porch.variants} fits the land at a porch mouth (px, pz) facing in from side {@code in}: the
     * first whose terms the ground meets, each measured from the mouth's ground g: {@code min_rise} / {@code max_rise}
     * (the ground {@code look} blocks in, less g), {@code min_fall} (g less the ground 4 blocks out in front),
     * {@code front_max} (the ground 4 out, less g, at most), {@code side_tolerance} (the ground 4 to either side within
     * that of g). The last variant takes any ground, so every spot has one. Its floor is sunk until the land over the
     * trap floor and the cave behind it is {@code cover} thick over its {@code height}. Null if the mouth's ground is
     * outside gMin..gMax or the fit wouldn't beat {@code best}.
     */
    private Fit fit(JsonObject p, int px, int pz, int in, double gMin, double gMax, Fit best) {
        double g0 = groundAt(px, pz, in, 0, 0);
        if (g0 < gMin || g0 > gMax) {
            return null;
        }
        double rise = groundAt(px, pz, in, J.i(p, "look"), 0) - g0;
        double front = groundAt(px, pz, in, -4, 0) - g0;
        double side = Math.max(Math.abs(groundAt(px, pz, in, 0, -4) - g0), Math.abs(groundAt(px, pz, in, 0, 4) - g0));
        com.google.gson.JsonArray vs = J.a(p, "variants");
        for (int i = 0; i < vs.size(); i++) {
            JsonObject v = vs.get(i).getAsJsonObject();
            boolean meets = (!v.has("min_rise") || rise >= J.d(v, "min_rise"))
                    && (!v.has("max_rise") || rise <= J.d(v, "max_rise"))
                    && (!v.has("min_fall") || -front >= J.d(v, "min_fall"))
                    && (!v.has("front_max") || front <= J.d(v, "front_max"))
                    && (!v.has("side_tolerance") || side < J.d(v, "side_tolerance"));
            if (!meets && i < vs.size() - 1) {
                continue;
            }
            if (best != null && (i > best.index || (i == best.index && rise <= best.rise))) {
                return null;
            }
            double over = Double.MAX_VALUE;
            int width = J.i(v, "width");
            for (int u = J.i(p, "floor_from"); u <= J.i(p, "depth"); u += 2) {
                for (int w = -width / 2; w <= width / 2; w += 2) {
                    over = Math.min(over, groundAt(px, pz, in, u, w));
                }
            }
            int floor = Math.min((int) Math.floor(g0) + 1,
                    (int) Math.floor(over) - J.i(v, "height") - J.i(v, "cover") + 1);
            return new Fit(i, rise, v, floor);
        }
        throw new IllegalArgumentException("delve " + spec.name + ": porch.variants is empty");
    }

    /**
     * The shape to build for a site: the way in reaches as far out as it takes to climb from the floor back to the
     * mouth's ground ({@code run} blocks a step, a pit's {@code flat} bottom besides), and the land's surface is read
     * from above the highest ground the porch crosses.
     */
    private GoblinPieces.PorchShape shape(JsonObject p, Site site) {
        JsonObject v = site.fit().variant();
        int floor = site.fit().floor();
        double g0 = groundAt(site.x(), site.z(), site.in(), 0, 0);
        String approach = J.s(v, "approach");
        double run = J.d(v, "run");
        int flat = approach.equals("bowl") ? J.i(v, "flat") : 0;
        int reach = flat + (int) Math.ceil(((int) Math.floor(g0) + 1 - floor) * run) + 3;
        GoblinPieces.PorchShape s = new GoblinPieces.PorchShape(J.s(v, "name"), approach, J.i(v, "width"),
                J.i(v, "height"), J.d(v, "arch"), run, v.has("spread") ? J.d(v, "spread") : 0,
                v.has("half_width") ? J.d(v, "half_width") : 0, v.has("wiggle") ? J.d(v, "wiggle") : 0, flat, reach, 0);
        double high = g0;
        for (int u = -s.back(); u <= J.i(p, "depth") + 3; u += 2) {
            for (int w = -s.across(); w <= s.across(); w += 2) {
                high = Math.max(high, groundAt(site.x(), site.z(), site.in(), u, w));
            }
        }
        // a margin over the predicted ground for the real land's own bumps
        return s.withTop((int) Math.ceil(high) + 8);
    }

    /** The best porch spot near (cx, cz), from minDist out to search: the best variant, backed by the most rock. */
    private Site slope(JsonObject p, int cx, int cz, int minDist, int search, double gMin, double gMax) {
        int start = rnd.nextInt(16);
        Site best = null;
        for (int dist = minDist; dist <= search; dist += 6) {
            int steps = Math.max(8, dist / 6);
            for (int i = 0; i < steps; i++) {
                double a = 2 * Math.PI * (i + start / 16.0) / steps;
                int x = cx + (int) Math.round(Math.cos(a) * dist);
                int z = cz + (int) Math.round(Math.sin(a) * dist);
                for (int side = 0; side < 4; side++) {
                    Fit f = fit(p, x, z, side, gMin, gMax, best == null ? null : best.fit());
                    if (f != null) {
                        best = new Site(x, z, side, f, Integer.MIN_VALUE, 0);
                    }
                }
                if (best != null && best.fit().index() == 0) {
                    return best;
                }
            }
        }
        return best;
    }

    /** A porch footprint's column (u in, v across) for a porch at (px, pz) facing in from side {@code in}. */
    private static int[] porchXZ(int px, int pz, int in, int u, int v) {
        boolean ew = in == DelveSpec.E || in == DelveSpec.W;
        return ew ? new int[] {px + DelveSpec.DX[in] * u, pz + v} : new int[] {px + v, pz + DelveSpec.DZ[in] * u};
    }

    /**
     * A porch spot on the mountainside right over the cavern ({@code over_town}): its trap floor's centre a few blocks
     * ({@code offset}) behind the cavern wall at a town level at least {@code min_drop} under it, the chute down to
     * there all through rock, and the cavern open at the landing's foot height so the landing's cave breaks into it.
     * Of those, the one with the best variant (a cliff first); since the last variant fits any ground, the one real
     * town always gets its porch over it. Null only if the cavern leaves no room.
     */
    private Site overTown(JsonObject p, JsonObject o, int[] g) {
        int from = J.i(p, "floor_from");
        int to = J.i(p, "floor_to");
        int mid = (from + to) / 2;
        int half = J.i(p, "floor_half");
        int depth = J.i(p, "depth");
        int lh = J.i(p, "landing_height");
        int minDrop = J.i(p, "min_drop");
        int[] offset = J.range(o, "offset");
        int margin = J.i(o, "end_margin");
        int step = J.i(o, "step");
        int reach = rift.reach() + 2;
        List<int[]> cands = new ArrayList<>();
        for (int u = margin; u <= rift.length - margin; u += step) {
            for (int sign : new int[] {-1, 1}) {
                for (int k = 0; k < levels.length; k++) {
                    int wall = rift.wallFrom(u, levels[k] + 1, sign, 0, reach);
                    // only where the deck in front of the landing fits (addPlatform's rule), so it joins the town
                    if (wall < 3 || wall > reach || rift.halfAt(u, levels[k], sign) < J.i(o, "deck_depth") + 3) {
                        continue;
                    }
                    for (int off = offset[0]; off <= offset[1]; off++) {
                        cands.add(new int[] {u, sign, k, wall, off});
                    }
                }
            }
        }
        shuffle(cands);
        Site best = null;
        for (int[] c : cands) {
            int u = c[0];
            int sign = c[1];
            int y = levels[c[2]];
            int wall = c[3];
            // cavern air at the wall's foot for the landing to open into
            boolean open = true;
            for (int yy = y; yy <= y + 2 && open; yy++) {
                open = rift.inside(rift.x(u, sign * (wall - 1)), yy, rift.z(u, sign * (wall - 1)));
            }
            if (!open) {
                continue;
            }
            int cx = rift.x(u, sign * (wall + c[4]));
            int cz = rift.z(u, sign * (wall + c[4]));
            for (int in = 0; in < 4; in++) {
                int sx = cx - DelveSpec.DX[in] * mid;
                int sz = cz - DelveSpec.DZ[in] * mid;
                Fit f = fit(p, sx, sz, in, -Double.MAX_VALUE, g[1], best == null ? null : best.fit());
                if (f == null || y > f.floor() - minDrop) {
                    continue;
                }
                if (throughRock(sx, sz, in, from - 1, depth, half + 1, y + lh, f.floor() + J.i(f.variant(), "height"))) {
                    best = new Site(sx, sz, in, f, y, sign);
                    if (f.index() == 0) {
                        return best;
                    }
                }
            }
        }
        return best;
    }

    /** Whether nothing of the cavern lies in the porch's footprint (u0..u1 in, |v| <= half) from y0 to y1. */
    private boolean throughRock(int px, int pz, int in, int u0, int u1, int half, int y0, int y1) {
        for (int u = u0; u <= u1; u++) {
            for (int v = -half; v <= half; v++) {
                int[] xz = porchXZ(px, pz, in, u, v);
                for (int y = y0; y <= y1; y++) {
                    if (rift.inside(xz[0], y, xz[1])) {
                        return false;
                    }
                }
            }
        }
        return true;
    }

    private boolean porch(JsonObject p) {
        int cx = ax;
        int cz = az;
        if (p.has("near")) {
            cx = J.ints(J.a(p, "near"))[0];
            cz = J.ints(J.a(p, "near"))[1];
        }
        int[] g = J.range(p, "ground");
        // over the town first (the same spot for a real porch and a decoy built from the same spec)
        boolean wantTown = p.has("over_town") && rift != null && levels.length > 0;
        Site site = wantTown ? overTown(p, J.o(p, "over_town"), g) : null;
        boolean intoTown = site != null;
        if (site == null) {
            site = slope(p, cx, cz, J.i(p, "min_distance"), J.i(p, "search"), g[0], g[1]);
        }
        if (site == null) {
            log.append("  no ground for the porch\n");
            return false;
        }
        int floor = site.fit().floor();
        int in = site.in();
        boolean armed = J.b(p, "armed");
        int landingY = Integer.MIN_VALUE;
        if (armed && J.b(p, "chute") && intoTown) {
            landingY = site.landingY();
        } else if (armed && J.b(p, "chute") && rift != null) {
            for (int y : levels) {
                if (y <= floor - J.i(p, "min_drop")) {
                    landingY = y;
                }
            }
            if (landingY == Integer.MIN_VALUE) {
                log.append("  the porch is below every level of the town\n");
                return false;
            }
        }
        GoblinPieces.PorchShape shape = shape(p, site);
        GoblinPieces.PorchPiece porch = new GoblinPieces.PorchPiece(site.x(), site.z(), floor, in, armed,
                landingY == Integer.MIN_VALUE ? Integer.MIN_VALUE : landingY + J.i(p, "landing_height"), shape,
                J.i(p, "depth"), J.i(p, "floor_from"), J.i(p, "floor_to"), J.i(p, "floor_half"), pal);
        pieces.add(porch);
        doorways.put("front_porch", new int[] {site.x(), floor, site.z(), (in + 2) % 4});
        log.append(String.format("  porch at (%d, %d, %d) facing %s, %s, %s%s%n", site.x(), floor, site.z(),
                DelveSpec.SIDES[(in + 2) % 4], armed ? "armed" : "a decoy", shape.name(),
                intoTown ? ", over the town" : ""));
        if (landingY != Integer.MIN_VALUE) {
            int[] c = porch.centre();
            pieces.add(new GoblinPieces.LandingPiece(c[0], c[1], landingY, J.i(p, "landing_radius"),
                    J.i(p, "landing_height"), J.i(p, "straw"), J.i(p, "floor_half") + 1, intoTown ? rift : null, pal));
            doorways.put("landing", new int[] {c[0], landingY, c[1], -1});
            if (intoTown) {
                dome = new int[] {c[0], c[1], landingY, J.i(p, "landing_radius"), J.i(p, "landing_height")};
            }
            log.append(String.format("  landing at (%d, %d, %d), a %d-block drop%n", c[0], landingY, c[1],
                    floor - landingY));
            if (intoTown) {
                landingDeck(J.o(p, "over_town"), c[0], c[1], landingY, site.sign());
            } else {
                entry(c[0], c[1], landingY, J.o(j, "tunnel"));
            }
        }
        return true;
    }

    /**
     * The landing opens onto the town: its level's platforms on that wall near it give way to one deck in front of it
     * ({@code deck_length} along the wall, {@code deck_depth} out), which the scaffolding then links up like any other.
     */
    private void landingDeck(JsonObject o, int lx, int lz, int y, int sign) {
        int k = java.util.Arrays.binarySearch(levels, y);
        if (k < 0) {
            return;
        }
        int lu = (int) Math.round(rift.u(lx, lz));
        int halfLen = J.i(o, "deck_length") / 2;
        plats.removeIf(pl -> pl.level() == k && pl.sign() == sign && pl.u1() >= lu - halfLen - 3
                && pl.u0() <= lu + halfLen + 3);
        if (addPlatform(k, y, sign, lu - halfLen, lu + halfLen, J.i(o, "deck_depth")) == null) {
            log.append("  no room for a deck in front of the landing\n");
        }
    }

    /**
     * The landing isn't over the town: a tunnel from it at its level, to be dug once the scaffolding is planned
     * ({@link #entryTunnel}), so it comes out onto a gallery. Before 2026-12-01 it ran to a short bridge 12 rows in,
     * which left its mouth over the drop and joined no gallery.
     */
    private void entry(int lx, int lz, int y, JsonObject tun) {
        entryAt = new int[] {lx, lz, y};
        entryTun = tun;
    }

    /**
     * Digs the tunnel from the landing to the deck nearest it on the landing's level (one wide enough, clear of
     * bridges, ladders and waterfalls), breaking through the wall onto the deck, and records doorway "entry" there.
     */
    private void entryTunnel(List<Gallery> galleries) {
        int half = J.i(entryTun, "half_width");
        int height = J.i(entryTun, "height");
        double rough = J.d(entryTun, "roughness");
        int reach = half + 3;
        int max = rift.reach() + 2;
        List<double[]> cands = new ArrayList<>();
        for (int gi = 0; gi < galleries.size(); gi++) {
            Gallery g = galleries.get(gi);
            for (int u = reach; u < rift.length - reach; u++) {
                boolean ok = g.deck(u) && g.wall[u] - g.edge[u] >= 3 && !nearFall(g.sign, u, reach)
                        && !nearDome(u, g.sign * g.wall[u], 2);
                for (int w = u - reach; w <= u + reach && ok; w++) {
                    ok = g.deck(w) && !g.openings.contains(w) && !g.ladders.contains(w);
                }
                if (ok) {
                    // nearest, on the landing's level if it can (a tunnel slopes gently: 4 blocks along per block up)
                    cands.add(new double[] {Math.hypot(rift.x(u, g.sign * g.wall[u]) - entryAt[0],
                            rift.z(u, g.sign * g.wall[u]) - entryAt[1]) + 4 * Math.abs(g.y - entryAt[2]), gi, u});
                }
            }
        }
        cands.sort(java.util.Comparator.comparingDouble(c -> c[0]));
        // the first whose tunnel stays in the rock until it turns in to the town (one running along the cavern a
        // block or two behind the wall would dig the wall away behind the decks)
        for (int i = 0; i < Math.min(cands.size(), 40); i++) {
            Gallery g = galleries.get((int) cands.get(i)[1]);
            int u = (int) cands.get(i)[2];
            int wall = g.wall[u];
            int far = wall + half + 6;
            double[] out = {rift.x(u, g.sign * far) + 0.5, g.y, rift.z(u, g.sign * far) + 0.5};
            List<double[]> path = new ArrayList<>();
            path.add(new double[] {entryAt[0] + 0.5, entryAt[2], entryAt[1] + 0.5});
            wiggle(path, path.get(0), out, J.d(entryTun, "wiggle"));
            if (!inRock(path, half + rough + 2, height + rough + 1)) {
                continue;
            }
            int mouth = Math.max(g.edge[u] + 1, wall - 2);
            path.add(new double[] {rift.x(u, g.sign * mouth) + 0.5, g.y, rift.z(u, g.sign * mouth) + 0.5});
            pieces.add(new GoblinPieces.TunnelPiece(path, half, height, rough, Integer.MIN_VALUE, pal)
                    .calmEnd(far - mouth + 2).zone("tunnels"));
            // the rows it digs through: where the wall leaned out over the deck (the rock nearer at head height than
            // at the deck's), the tunnel takes the overhang away, so the deck goes on to the rock at its own level
            for (int w = u - half; w <= u + half; w++) {
                g.wall[w] = Math.max(g.wall[w], Math.min(rift.wallFrom(w, g.y - 1, g.sign, 0, max), wall + 3));
            }
            // what the tunnel digs out of the walls, so no support ends on it or goes through it
            carved.add(new double[] {out[0], out[2], rift.x(u, g.sign * mouth) + 0.5, rift.z(u, g.sign * mouth) + 0.5,
                half + rough + 2, g.y - 2, g.y + height + rough + 1});
            for (int w = u - half - 2; w <= u + half + 2; w++) {
                g.mouths.add(w);
            }
            doorways.put("entry", new int[] {rift.x(u, g.sign * mouth), g.y, rift.z(u, g.sign * mouth), -1});
            log.append(String.format("  the landing's tunnel comes out on level %d at row %d%n", g.k, u));
            return;
        }
        log.append("  no gallery for the landing's tunnel to come out on\n");
    }

    /** Whether a tunnel along the path (r out to the side, h up from its floor) stays clear of the cavern. */
    private boolean inRock(List<double[]> path, double r, double h) {
        for (int i = 0; i + 1 < path.size(); i++) {
            double[] p = path.get(i);
            double[] q = path.get(i + 1);
            int n = (int) Math.ceil(Math.hypot(q[0] - p[0], q[2] - p[2]));
            for (int s = 0; s <= n; s++) {
                double t = n == 0 ? 0 : s / (double) n;
                double x = p[0] + t * (q[0] - p[0]);
                double y = p[1] + t * (q[1] - p[1]);
                double z = p[2] + t * (q[2] - p[2]);
                for (int dx = (int) -r; dx <= r; dx += 2) {
                    for (int dz = (int) -r; dz <= r; dz += 2) {
                        for (int dy = -1; dy <= h; dy += 2) {
                            if (rift.inside((int) Math.floor(x + dx), (int) Math.floor(y + dy), (int) Math.floor(z + dz))) {
                                return false;
                            }
                        }
                    }
                }
            }
        }
        return true;
    }

    /** The landing (x, z, level y) when its tunnel comes into the town from the side; null if none. */
    private int[] entryAt;
    private JsonObject entryTun;
    /** Rock dug out after the scaffolding is planned: x0, z0, x1, z1 (a segment), radius, y from, y to. */
    private final List<double[]> carved = new ArrayList<>();

    /** Whether a block is in rock dug out after planning (the landing's tunnel near the cavern). */
    private boolean inCarved(int u, int signedA, int yy) {
        double x = rift.x(u, signedA) + 0.5;
        double z = rift.z(u, signedA) + 0.5;
        for (double[] c : carved) {
            if (yy < c[5] || yy > c[6]) {
                continue;
            }
            double dx = c[2] - c[0];
            double dz = c[3] - c[1];
            double len = dx * dx + dz * dz;
            double t = len == 0 ? 0 : Math.max(0, Math.min(1, ((x - c[0]) * dx + (z - c[1]) * dz) / len));
            if (Math.hypot(c[0] + t * dx - x, c[1] + t * dz - z) <= c[4]) {
                return true;
            }
        }
        return false;
    }

    /** Adds points from a towards b (b included), bending a little side to side. */
    private void wiggle(List<double[]> path, double[] a, double[] b, double amount) {
        double dx = b[0] - a[0];
        double dz = b[2] - a[2];
        double len = Math.hypot(dx, dz);
        int n = Math.max(1, (int) (len / 40));
        for (int i = 1; i < n; i++) {
            double t = i / (double) n;
            double off = (rnd.nextDouble() - 0.5) * 2 * amount * len / n;
            path.add(new double[] {a[0] + dx * t - dz / len * off, a[1] + (b[1] - a[1]) * t,
                a[2] + dz * t + dx / len * off});
        }
        path.add(b);
    }

    // ---- Gollum's lake and the back door ----

    /** The lake beyond the far end; returns the shore point a back door tunnel starts from. */
    private int[] lake(JsonObject l) {
        int radius = J.i(l, "radius");
        int dist = J.i(l, "distance");
        int water = poolTop - 1;
        int cu = rift.length + dist + radius;
        int cx = rift.x(cu, 0);
        int cz = rift.z(cu, 0);
        pieces.add(new GoblinPieces.LakePiece(cx, cz, water, radius, J.i(l, "height"), J.i(l, "water_depth"),
                J.i(l, "island_radius"), pal));
        List<double[]> path = new ArrayList<>();
        path.add(new double[] {rift.x(rift.length - 6, 0) + 0.5, water - 2, rift.z(rift.length - 6, 0) + 0.5});
        path.add(new double[] {rift.x(rift.length + dist + 3, 0) + 0.5, water - 2, rift.z(rift.length + dist + 3, 0) + 0.5});
        JsonObject tun = J.o(j, "tunnel");
        pieces.add(new GoblinPieces.TunnelPiece(path, J.i(tun, "half_width"), 5, J.d(tun, "roughness"), water + 1, pal)
                .zone("gollum_lake"));
        doorways.put("lake", new int[] {cx, water, cz, -1});
        log.append(String.format("  Gollum's lake at (%d, %d, %d)%n", cx, water, cz));
        int su = rift.length + dist + radius + radius - 5;
        return new int[] {rift.x(su, 0), water + 1, rift.z(su, 0)};
    }

    /** A spot near (cx, cz) on a slope rising {@code rise} within {@code look} blocks: {x, z, groundY, inward side}. */
    private int[] cliffSpot(int cx, int cz, int minDist, int search, int look, int rise, double gMin, double gMax) {
        int start = rnd.nextInt(16);
        for (int dist = minDist; dist <= search; dist += 6) {
            int steps = Math.max(8, dist / 6);
            for (int i = 0; i < steps; i++) {
                double a = 2 * Math.PI * (i + start / 16.0) / steps;
                int x = cx + (int) Math.round(Math.cos(a) * dist);
                int z = cz + (int) Math.round(Math.sin(a) * dist);
                double g = ground.height(x, z);
                if (g < gMin || g > gMax) {
                    continue;
                }
                for (int side = 0; side < 4; side++) {
                    if (cliff(x, z, g, side, look, rise)) {
                        return new int[] {x, z, (int) Math.floor(g), side};
                    }
                }
            }
        }
        return null;
    }

    /** Whether the ground at (x, z), height g, is the foot of a cliff rising {@code rise} within {@code look} on side. */
    private boolean cliff(int x, int z, double g, int side, int look, int rise) {
        double behind = ground.height(x + DelveSpec.DX[side] * look, z + DelveSpec.DZ[side] * look);
        int ls = (side + 1) % 4;
        double l1 = ground.height(x + DelveSpec.DX[ls] * 4, z + DelveSpec.DZ[ls] * 4);
        double l2 = ground.height(x - DelveSpec.DX[ls] * 4, z - DelveSpec.DZ[ls] * 4);
        double front = ground.height(x - DelveSpec.DX[side] * 4, z - DelveSpec.DZ[side] * 4);
        return behind - g >= rise && Math.abs(l1 - g) < 4 && Math.abs(l2 - g) < 4 && front <= g + 1;
    }

    private void backDoor(JsonObject b, int[] from) {
        int cx = from[0];
        int cz = from[2];
        if (b.has("near")) {
            cx = J.ints(J.a(b, "near"))[0];
            cz = J.ints(J.a(b, "near"))[1];
        }
        int[] above = J.range(b, "ground_above");
        int[] site = cliffSpot(cx, cz, J.i(b, "min_distance"), J.i(b, "search"), J.i(b, "look"), J.i(b, "rise"),
                from[1] + above[0], from[1] + above[1]);
        if (site == null) {
            log.append("  no slope for the back door\n");
            return;
        }
        int floor = site[2] + 1;
        int in = site[3];
        int out = (in + 2) % 4;
        int passage = J.i(b, "passage");
        pieces.add(new GoblinPieces.BackDoorPiece(site[0], site[1], floor, out, passage, pal));
        doorways.put("back_door", new int[] {site[0], floor, site[1], out});
        int ex = site[0] + DelveSpec.DX[in] * passage;
        int ez = site[1] + DelveSpec.DZ[in] * passage;
        JsonObject tun = J.o(j, "tunnel");
        double slope = J.d(tun, "max_slope");
        double[] a = {from[0] + 0.5, from[1], from[2] + 0.5};
        double[] e = {ex + 0.5, floor, ez + 0.5};
        double dx = e[0] - a[0];
        double dz = e[2] - a[2];
        double d = Math.hypot(dx, dz);
        double need = Math.abs(e[1] - a[1]) / slope;
        List<double[]> path = new ArrayList<>();
        path.add(a);
        if (need > d) {
            // too steep straight: zigzag so the climb stays walkable
            int n = 6;
            double amp = Math.min(160, Math.sqrt(Math.max(0, (need / n) * (need / n) - (d / n) * (d / n))));
            for (int i = 1; i < n; i++) {
                double t = i / (double) n;
                double off = (i % 2 == 0 ? -1 : 1) * amp;
                path.add(new double[] {a[0] + dx * t - dz / d * off, a[1] + (e[1] - a[1]) * t, a[2] + dz * t + dx / d * off});
            }
            path.add(e);
        } else {
            wiggle(path, a, e, J.d(tun, "wiggle"));
        }
        pieces.add(new GoblinPieces.TunnelPiece(path, J.i(tun, "half_width"), J.i(tun, "height"),
                J.d(tun, "roughness"), Integer.MIN_VALUE, pal).zone("tunnels"));
        log.append(String.format("  back door at (%d, %d, %d) facing %s%n", site[0], floor, site[1], DelveSpec.SIDES[out]));
    }
}
