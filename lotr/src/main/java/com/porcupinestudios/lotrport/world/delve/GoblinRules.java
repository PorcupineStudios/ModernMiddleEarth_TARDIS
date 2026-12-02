package com.porcupinestudios.lotrport.world.delve;

import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.List;

/**
 * Goblin Town's plan rules, checked without a world (GameTests {@code GoblinTests}, and outside the game): every part
 * is placed and zoned, the chute drops from the Front Porch to the landing, the falls and the lake lie under the
 * town, a porch meant to be over the town ({@code over_town}) is, and its landing opens onto a town deck (issue #109),
 * and a decoy porch at the real porch's spot is the same block for block above its floor.
 */
public final class GoblinRules {
    private GoblinRules() {}

    /** Null if the town keeps the rules, else what is wrong. */
    public static String check(JsonObject spec, long seed, Ground ground) {
        DelveSpec s = DelveSpec.parse(spec);
        int[] anchor = J.ints(spec.getAsJsonArray("anchor"));
        DelvePlan plan = GoblinPlanner.plan(s, seed, ground, anchor[0], anchor[1]);
        if (plan == null) {
            return "no plan";
        }
        String[][] parts = {{"front_porch", "porch"}, {"landing", "landing"}, {"throne", "throne"},
                {"lake", "gollum_lake"}, {"back_door", "back_door"}};
        for (String[] p : parts) {
            int[] d = plan.doorway(p[0]);
            if (d == null) {
                return p[0] + " wasn't placed:\n" + plan.summary;
            }
            String zone = plan.zoneAt(d[0], d[1] + 1, d[2]);
            if (!p[1].equals(zone)) {
                return p[0] + " at " + d[0] + " " + d[1] + " " + d[2] + " is in zone " + zone + ", not " + p[1];
            }
        }
        int[] porch = plan.doorway("front_porch");
        int[] landing = plan.doorway("landing");
        int[] lake = plan.doorway("lake");
        int[] throne = plan.doorway("throne");
        if (landing[1] > porch[1] - 16) {
            return "the chute drops only " + (porch[1] - landing[1]) + " blocks";
        }
        String chute = chuteIsOpen(plan, porch, landing, spec.getAsJsonObject("porch"), ground);
        if (chute != null) {
            return chute;
        }
        if (lake[1] >= throne[1]) {
            return "Gollum's lake (y " + lake[1] + ") isn't under the town (throne y " + throne[1] + ")";
        }
        if (spec.getAsJsonObject("porch").has("over_town")) {
            if (!plan.summary.contains("over the town")) {
                return "the Front Porch isn't over the town:\n" + plan.summary;
            }
            String deck = landingReachesDeck(plan, landing, ground);
            if (deck != null) {
                return deck;
            }
        }
        // a decoy at the porch's own spot: everything from the floor up must be the same
        JsonObject decoySpec = spec.deepCopy();
        decoySpec.getAsJsonObject("porch").addProperty("armed", false);
        decoySpec.getAsJsonObject("porch").addProperty("chute", false);
        DelvePlan decoy = GoblinPlanner.plan(DelveSpec.parse(decoySpec), seed, ground, anchor[0], anchor[1]);
        if (decoy == null || decoy.doorway("front_porch") == null
                || !java.util.Arrays.equals(decoy.doorway("front_porch"), porch)) {
            return "the decoy porch isn't where the real one is";
        }
        int x0 = porch[0] - 24;
        int z0 = porch[2] - 24;
        MemoryCanvas real = new MemoryCanvas(x0, z0, x0 + 48, z0 + 48, ground);
        MemoryCanvas twin = new MemoryCanvas(x0, z0, x0 + 48, z0 + 48, ground);
        plan.build(real);
        decoy.build(twin);
        int floors = 0;
        int under = 0;
        for (int x = x0; x <= x0 + 48; x++) {
            for (int z = z0; z <= z0 + 48; z++) {
                for (int y = porch[1] - 1; y <= porch[1] + 12; y++) {
                    Mat m = real.at(x, y, z);
                    Mat n = twin.at(x, y, z);
                    String a = m == null ? "-" : m.toString();
                    String b = n == null ? "-" : n.toString();
                    if (!a.equals(b)) {
                        return "the decoy differs at " + x + " " + y + " " + z + ": " + a + " vs " + b;
                    }
                    if (y == porch[1] - 1 && m != null && m.id.equals("lotr_port:porch_floor")) {
                        floors++;
                        Mat below = real.at(x, y - 1, z);
                        Mat decoyBelow = twin.at(x, y - 1, z);
                        boolean open = below != null && below.isAir();
                        boolean shut = decoyBelow == null ? twin.solid(x, y - 1, z) : !decoyBelow.isAir();
                        if (open && shut) {
                            under++;
                        }
                    }
                }
            }
        }
        if (floors < 20) {
            return "the porch has only " + floors + " floor blocks";
        }
        if (under != floors) {
            return under + " of " + floors + " floor blocks are over the chute in the real porch and on rock in the decoy";
        }
        return null;
    }

    /**
     * Walks from the landing's floor (steps of one block up or down, two blocks of headroom) and must reach a plank
     * deck of the town within {@code 28} blocks: the fall ends in Goblin Town, not in a sealed cave.
     */
    private static String landingReachesDeck(DelvePlan plan, int[] landing, Ground ground) {
        int r = 28;
        int lx = landing[0];
        int ly = landing[1];
        int lz = landing[2];
        MemoryCanvas c = new MemoryCanvas(lx - r - 4, lz - r - 4, lx + r + 4, lz + r + 4, ground);
        plan.build(c);
        Boolean deck = walks(c, landing, r, p -> {
            Mat floor = c.at(p[0], p[1] - 1, p[2]);
            return floor != null && floor.id.contains("plank");
        });
        if (deck == null) {
            return "nowhere to stand at the landing " + lx + " " + ly + " " + lz;
        }
        return deck ? null : "the landing at " + lx + " " + ly + " " + lz + " doesn't open onto a deck of the town";
    }

    /**
     * Walks from where one stands at {@code from} (its x, z, and a y within a block or four of it; steps of one block
     * up or down, two blocks of headroom) and whether it reaches {@code goal} within {@code r} blocks; null if there
     * is nowhere to stand at the start.
     */
    private static Boolean walks(MemoryCanvas c, int[] from, int r, java.util.function.Predicate<int[]> goal) {
        int lx = from[0];
        int lz = from[2];
        java.util.ArrayDeque<int[]> open = new java.util.ArrayDeque<>();
        java.util.Set<Long> seen = new java.util.HashSet<>();
        for (int y = from[1] - 1; y <= from[1] + 4; y++) {
            if (standable(c, lx, y, lz)) {
                open.add(new int[] {lx, y, lz});
                seen.add(((long) lx << 40) ^ ((long) y << 20) ^ lz);
                break;
            }
        }
        if (open.isEmpty()) {
            return null;
        }
        while (!open.isEmpty()) {
            int[] p = open.poll();
            if (goal.test(p)) {
                return true;
            }
            for (int side = 0; side < 4; side++) {
                int x = p[0] + DelveSpec.DX[side];
                int z = p[2] + DelveSpec.DZ[side];
                if (Math.abs(x - lx) > r || Math.abs(z - lz) > r) {
                    continue;
                }
                for (int dy = -1; dy <= 1; dy++) {
                    int y = p[1] + dy;
                    if (standable(c, x, y, z) && (dy <= 0 || !c.solid(p[0], p[1] + 2, p[2]))
                            && seen.add(((long) x << 40) ^ ((long) y << 20) ^ z)) {
                        open.add(new int[] {x, y, z});
                        break;
                    }
                }
            }
        }
        return false;
    }

    /**
     * A porch planned from {@code spec} round (x, z) on any land (the GameTest gives one land of each kind): null if
     * it keeps the rules, else what is wrong; the variant the planner chose goes in {@code variant[0]}. Rules (issue
     * #144): nothing the porch builds stands more than a block above the land, as the old porch's box did on a gentle
     * slope; from its mouth one can walk out under open sky and onto its porch floor.
     */
    public static String checkPorch(JsonObject spec, long seed, Ground ground, int x, int z, String[] variant) {
        DelvePlan plan = GoblinPlanner.plan(DelveSpec.parse(spec), seed, ground, x, z);
        int[] porch = plan == null ? null : plan.doorway("front_porch");
        if (porch == null) {
            return "no porch:\n" + (plan == null ? "no plan" : plan.summary);
        }
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("(?:armed|a decoy), (\\w+)").matcher(plan.summary);
        variant[0] = m.find() ? m.group(1) : "?";
        int r = 40;
        MemoryCanvas c = new MemoryCanvas(porch[0] - r, porch[2] - r, porch[0] + r, porch[2] + r, ground);
        plan.build(c);
        for (int bx = porch[0] - r; bx <= porch[0] + r; bx++) {
            for (int bz = porch[2] - r; bz <= porch[2] + r; bz++) {
                double land = ground.height(bx, bz);
                for (int y = (int) Math.floor(land) + 1; y <= porch[1] + 60; y++) {
                    Mat b = c.at(bx, y, bz);
                    if (b != null && !b.isAir() && y >= land + 1) {
                        return variant[0] + ": " + b + " stands above the land at " + bx + " " + y + " " + bz;
                    }
                }
            }
        }
        int top = porch[1] + 60;
        Boolean sky = walks(c, porch, r, p -> {
            for (int y = p[1]; y <= top; y++) {
                if (c.solid(p[0], y, p[2])) {
                    return false;
                }
            }
            return true;
        });
        if (sky == null) {
            return variant[0] + ": nowhere to stand in the porch's mouth " + porch[0] + " " + porch[1] + " " + porch[2];
        }
        if (!sky) {
            return variant[0] + ": no way out under the sky from the porch's mouth";
        }
        Boolean trap = walks(c, porch, r, p -> {
            Mat floor = c.at(p[0], p[1] - 1, p[2]);
            return floor != null && floor.id.equals("lotr_port:porch_floor");
        });
        return Boolean.TRUE.equals(trap) ? null : variant[0] + ": the porch floor can't be walked onto from the mouth";
    }

    /**
     * Every column of the chute is open from under the trap floor down to the straw, and lands on straw (issues #142,
     * #145: the landing's roof had sealed the chute's foot, so the fall ended on rock).
     */
    private static String chuteIsOpen(DelvePlan plan, int[] porch, int[] landing, JsonObject p, Ground ground) {
        int half = J.i(p, "floor_half");
        int strawTop = landing[1] + J.i(p, "straw") - 1;
        MemoryCanvas c = new MemoryCanvas(landing[0] - half, landing[2] - half, landing[0] + half,
                landing[2] + half, ground);
        plan.build(c);
        for (int x = landing[0] - half; x <= landing[0] + half; x++) {
            for (int z = landing[2] - half; z <= landing[2] + half; z++) {
                for (int y = porch[1] - 2; y > strawTop; y--) {
                    if (c.solid(x, y, z)) {
                        return "the chute is blocked at " + x + " " + y + " " + z + ": " + c.at(x, y, z);
                    }
                }
                Mat m = c.at(x, strawTop, z);
                if (m == null || !m.id.equals("lotr_port:goblin_straw")) {
                    return "the chute at " + x + " " + z + " ends on " + m + ", not straw";
                }
            }
        }
        return null;
    }

    // ---- the Great Goblin's court (Aaron 2026-12-02) ----

    /** How much air the Great Goblin needs over where he walks and sits (he stands about five and a half high). */
    static final int KING_HEAD_ROOM = 6;

    /**
     * Null if the throne suits its king, else what is wrong: his seat is a slab on the dais with head room over it,
     * every point of his walk round the court is open floor with head room, and so is the straight way between each
     * point and the next and from the front of the dais to his seat.
     */
    public static String checkThrone(JsonObject spec, long seed, Ground ground) {
        DelveSpec s = DelveSpec.parse(spec);
        int[] anchor = J.ints(spec.getAsJsonArray("anchor"));
        DelvePlan plan = GoblinPlanner.plan(s, seed, ground, anchor[0], anchor[1]);
        if (plan == null || plan.doorway("throne_seat") == null) {
            return "no throne seat";
        }
        int[] seat = plan.doorway("throne_seat");
        List<int[]> walk = new ArrayList<>();
        for (int i = 0; plan.doorway("throne_walk_" + i) != null; i++) {
            walk.add(plan.doorway("throne_walk_" + i));
        }
        if (walk.size() < 4) {
            return "the king's walk has only " + walk.size() + " points";
        }
        int r = 40;
        MemoryCanvas c = new MemoryCanvas(seat[0] - r, seat[2] - r, seat[0] + r, seat[2] + r, ground);
        plan.build(c);
        Mat m = c.at(seat[0], seat[1], seat[2]);
        if (m == null || !m.id.endsWith("_slab")) {
            return "the throne's seat at " + seat[0] + " " + seat[1] + " " + seat[2] + " is " + m + ", not a slab";
        }
        for (int y = seat[1] + 1; y <= seat[1] + KING_HEAD_ROOM; y++) {
            if (c.solid(seat[0], y, seat[2])) {
                return "no head room over the throne at y " + y + ": " + c.at(seat[0], y, seat[2]);
            }
        }
        for (int i = 0; i < walk.size(); i++) {
            int[] a = walk.get(i);
            int[] b = walk.get((i + 1) % walk.size());
            String wrong = openLine(c, a[0], a[2], b[0], b[2], a[1]);
            if (wrong != null) {
                return "the king's walk from point " + i + ": " + wrong;
            }
        }
        // in front of the dais up to the seat: the deck, the dais step and floor, all with head room
        int[] front = walk.get(0);
        int steps = Math.max(Math.abs(seat[0] - front[0]), Math.abs(seat[2] - front[2]));
        for (int k = 0; k < steps; k++) {
            int x = front[0] + Integer.signum(seat[0] - front[0]) * k;
            int z = front[2] + Integer.signum(seat[2] - front[2]) * k;
            int y = front[1];
            while (y < front[1] + 3 && c.solid(x, y, z)) {
                y++;
            }
            for (int yy = y; yy < y + KING_HEAD_ROOM; yy++) {
                if (c.solid(x, yy, z)) {
                    return "the way up to the throne is blocked at " + x + " " + yy + " " + z + ": " + c.at(x, yy, z);
                }
            }
        }
        return null;
    }

    /** Whether every column on a straight line has floor under {@code y} and head room from it; null if so. */
    private static String openLine(MemoryCanvas c, int x0, int z0, int x1, int z1, int y) {
        int n = Math.max(Math.abs(x1 - x0), Math.abs(z1 - z0));
        for (int k = 0; k <= n; k++) {
            int x = (int) Math.round(x0 + (x1 - x0) * (double) k / Math.max(1, n));
            int z = (int) Math.round(z0 + (z1 - z0) * (double) k / Math.max(1, n));
            if (!c.solid(x, y - 1, z)) {
                return "no floor at " + x + " " + (y - 1) + " " + z;
            }
            for (int yy = y; yy < y + KING_HEAD_ROOM; yy++) {
                if (c.solid(x, yy, z)) {
                    return "blocked at " + x + " " + yy + " " + z + ": " + c.at(x, yy, z);
                }
            }
        }
        return null;
    }

    // ---- the scaffolding's walkability (Aaron 2026-12-01, issue #157) ----

    /** Blocks that are the rock (or rock put back), not the scaffolding: what unwritten blocks are too. */
    private static boolean rockId(String id) {
        return id.equals("minecraft:stone") || id.equals("minecraft:cobblestone") || id.equals("minecraft:andesite")
                || id.equals("minecraft:tuff") || id.equals("minecraft:gravel") || id.equals("minecraft:mossy_cobblestone")
                || id.equals("minecraft:deepslate") || id.equals("minecraft:cobbled_deepslate")
                || id.equals("minecraft:diorite") || id.equals("minecraft:granite") || id.equals("minecraft:dirt")
                || id.equals("minecraft:coarse_dirt") || id.equals("minecraft:calcite");
    }

    static boolean rock(BoxCanvas c, int x, int y, int z) {
        Mat m = c.get(x, y, z);
        return m == null ? c.solid(x, y, z) : rockId(m.id);
    }

    /** What a deck is made of: plank blocks and slabs, rope bridge slats. */
    static boolean deckId(String id) {
        return id.endsWith("_planks") || id.endsWith("_slab") || id.equals("lotr_port:rope_bridge")
                || id.equals("lotr_port:goblin_scaffold");
    }

    /** Things one walks through (or climbs): not a floor, not in the way. */
    private static boolean passable(BoxCanvas c, int x, int y, int z) {
        Mat m = c.get(x, y, z);
        if (m == null) {
            return !c.solid(x, y, z);
        }
        String id = m.id;
        return m.isAir() || id.equals("minecraft:ladder") || id.startsWith("minecraft:lantern")
                || id.equals("minecraft:cobweb") || id.equals("minecraft:glow_lichen") || id.contains("button")
                || id.contains("torch") || id.equals("minecraft:chain");
    }

    private static boolean ladder(BoxCanvas c, int x, int y, int z) {
        Mat m = c.get(x, y, z);
        return m != null && m.id.equals("minecraft:ladder");
    }

    private static boolean stand(BoxCanvas c, int x, int y, int z) {
        Mat f = c.get(x, y - 1, z);
        boolean floor = f == null ? c.solid(x, y - 1, z) : !passable(c, x, y - 1, z) && !f.id.contains("water")
                && !f.id.contains("rail") && !f.id.contains("lashed_post") && !f.id.contains("fence");
        return (floor || ladder(c, x, y, z)) && passable(c, x, y, z) && passable(c, x, y + 1, z);
    }

    private static long key(int x, int y, int z) {
        return ((long) (x & 0x3FFFFFF) << 38) | ((long) (z & 0x3FFFFFF) << 12) | (y & 0xFFF);
    }

    /**
     * The scaffolding's rules, built in memory over the whole cavern (null if kept, else every rule broken, the first
     * few places each); {@code report} gets the numbers.
     * <ol>
     * <li>A deck never runs under the rock: the two blocks over every deck block are open.</li>
     * <li>Decks reach the wall: past the last deck block of every platform row and walkway row is rock, at the deck's
     * level, at foot height or at head height, never a gap.</li>
     * <li>Everything holding a deck up ends in the rock: every post, brace and beam is joined, through other
     * supports, to a block of rock (or stands on a deck, as a rail post does).</li>
     * <li>All of it is one town: from the landing one can walk (and climb the ladders) onto every platform, walkway
     * and the throne.</li>
     * </ol>
     */
    public static String checkScaffold(JsonObject spec, long seed, Ground ground, StringBuilder report) {
        DelveSpec s = DelveSpec.parse(spec);
        int[] anchor = J.ints(spec.getAsJsonArray("anchor"));
        DelvePlan plan = GoblinPlanner.plan(s, seed, ground, anchor[0], anchor[1]);
        if (plan == null) {
            return "no plan";
        }
        RiftShape rift = null;
        int yLo = Integer.MAX_VALUE;
        int yHi = Integer.MIN_VALUE;
        List<GoblinPieces.PlatformPiece> platforms = new ArrayList<>();
        for (Piece p : plan.pieces) {
            if (p instanceof GoblinPieces.RiftPiece r) {
                rift = r.rift;
            } else if (p instanceof GoblinPieces.PlatformPiece pl) {
                platforms.add(pl);
                yLo = Math.min(yLo, pl.y - 24);
                yHi = Math.max(yHi, pl.y + 6);
            }
        }
        if (rift == null || platforms.isEmpty()) {
            return "no cavern or no platforms:\n" + plan.summary;
        }
        int reach = rift.reach() + 4;
        int xa = Math.min(rift.x(0, -reach), rift.x(rift.length, reach));
        int xb = Math.max(rift.x(0, -reach), rift.x(rift.length, reach));
        int za = Math.min(rift.z(0, -reach), rift.z(rift.length, reach));
        int zb = Math.max(rift.z(0, -reach), rift.z(rift.length, reach));
        yLo = Math.max(yLo, rift.bottom - 2);
        BoxCanvas c = new BoxCanvas(xa, yLo, za, xb, yHi, zb, ground);
        plan.build(c);
        List<String> wrong = new ArrayList<>();
        int[] counts = new int[4];
        // 1, 2: per row of every platform and walkway, outward from its edge
        List<int[]> rows = new ArrayList<>();
        for (GoblinPieces.PlatformPiece p : platforms) {
            for (int u = p.u0; u <= p.u1; u++) {
                rows.add(new int[] {u, p.y, p.sign, p.edge[u]});
            }
        }
        for (int[] r : rows) {
            int u = r[0];
            int y = r[1];
            int sign = r[2];
            int last = Integer.MIN_VALUE;
            for (int a = r[3]; a <= reach; a++) {
                int x = rift.x(u, sign * a);
                int z = rift.z(u, sign * a);
                Mat m = c.get(x, y - 1, z);
                if (m != null && (deckId(m.id) || m.id.equals("minecraft:ladder"))) {
                    last = a;
                    counts[0]++;
                    if (rock(c, x, y, z) || rock(c, x, y + 1, z)) {
                        add(wrong, "a deck runs under the rock at " + x + " " + (y - 1) + " " + z);
                    }
                } else if (last != Integer.MIN_VALUE) {
                    break;
                }
            }
            if (last == Integer.MIN_VALUE) {
                continue; // a row a bridge or ladder took, or the walkway gave way there (holes)
            }
            int x = rift.x(u, sign * (last + 1));
            int z = rift.z(u, sign * (last + 1));
            counts[1]++;
            Mat end = c.get(x, y - 1, z);
            boolean fall = end != null && end.id.equals("minecraft:water"); // a waterfall's notch by the wall
            if (!fall && !rock(c, x, y - 1, z) && !rock(c, x, y, z) && !rock(c, x, y + 1, z)) {
                Mat m = c.get(x, y - 1, z);
                add(wrong, "a deck stops short of the wall at " + x + " " + (y - 1) + " " + z + " (then " + m + ")");
            }
        }
        // 3: supports, in clusters joined face to face, each touching rock or standing on a deck
        java.util.Set<Long> seen = new java.util.HashSet<>();
        for (int x = c.minX(); x <= c.maxX(); x++) {
            for (int z = c.minZ(); z <= c.maxZ(); z++) {
                for (int y = c.minY() + 1; y < c.maxY(); y++) {
                    if (!support(c, x, y, z) || seen.contains(key(x, y, z))) {
                        continue;
                    }
                    java.util.ArrayDeque<int[]> q = new java.util.ArrayDeque<>();
                    q.add(new int[] {x, y, z});
                    seen.add(key(x, y, z));
                    boolean held = false;
                    int n = 0;
                    while (!q.isEmpty()) {
                        int[] p = q.poll();
                        n++;
                        for (int[] d : new int[][] {{1, 0, 0}, {-1, 0, 0}, {0, 1, 0}, {0, -1, 0}, {0, 0, 1}, {0, 0, -1}}) {
                            int nx = p[0] + d[0];
                            int ny = p[1] + d[1];
                            int nz = p[2] + d[2];
                            if (ny < c.minY() || ny > c.maxY()) {
                                continue;
                            }
                            if (support(c, nx, ny, nz)) {
                                if (seen.add(key(nx, ny, nz))) {
                                    q.add(new int[] {nx, ny, nz});
                                }
                            } else if (rock(c, nx, ny, nz)) {
                                held = true;
                            } else if (d[1] == -1) {
                                // standing on a deck (or on whatever stands on one, a rail or the throne's fence)
                                held |= c.solid(nx, ny, nz);
                            }
                        }
                    }
                    counts[2]++;
                    if (!held) {
                        add(wrong, "a support of " + n + " blocks hangs in the air at " + x + " " + y + " " + z);
                    }
                }
            }
        }
        // 4: one town: walk from the landing (or the town's view) and every platform's deck is reached
        // from the landing, or where its tunnel comes out when it's off in the rock (the tunnel itself isn't checked)
        int[] from = plan.doorway("entry") != null ? plan.doorway("entry")
                : plan.doorway("landing") != null ? plan.doorway("landing") : plan.doorway("town");
        java.util.Set<Long> reached = new java.util.HashSet<>();
        java.util.ArrayDeque<int[]> open = new java.util.ArrayDeque<>();
        if (from != null) {
            for (int y = from[1] - 2; y <= from[1] + 4; y++) {
                if (y > c.minY() && y < c.maxY() && stand(c, from[0], y, from[2])) {
                    open.add(new int[] {from[0], y, from[2]});
                    reached.add(key(from[0], y, from[2]));
                    break;
                }
            }
        }
        if (open.isEmpty()) {
            add(wrong, "nowhere to stand where the walk starts (" + java.util.Arrays.toString(from) + ")");
        }
        while (!open.isEmpty()) {
            int[] p = open.poll();
            boolean onLadder = ladder(c, p[0], p[1], p[2]) || ladder(c, p[0], p[1] - 1, p[2]);
            for (int side = 0; side < 6; side++) {
                int x = p[0] + (side < 4 ? DelveSpec.DX[side] : 0);
                int z = p[2] + (side < 4 ? DelveSpec.DZ[side] : 0);
                if (x < c.minX() || x > c.maxX() || z < c.minZ() || z > c.maxZ()) {
                    continue;
                }
                int[] dys = side < 4 ? new int[] {0, 1, -1} : new int[] {side == 4 ? 1 : -1};
                if (side >= 4 && !onLadder) {
                    continue;
                }
                for (int dy : dys) {
                    int y = p[1] + dy;
                    if (y <= c.minY() + 1 || y >= c.maxY() - 1) {
                        continue;
                    }
                    if (side < 4 && dy == 1 && !passable(c, p[0], p[1] + 2, p[2])) {
                        continue;
                    }
                    if (stand(c, x, y, z) || (side >= 4 && passable(c, x, y, z) && passable(c, x, y + 1, z)
                            && (ladder(c, x, y, z) || ladder(c, x, y - 1, z)))) {
                        if (reached.add(key(x, y, z))) {
                            open.add(new int[] {x, y, z});
                        }
                        break;
                    }
                }
            }
        }
        for (GoblinPieces.PlatformPiece p : platforms) {
            boolean ok = false;
            for (int u = p.u0; u <= p.u1 && !ok; u++) {
                for (int a = p.edge[u] + 1; a < p.wall[u] && !ok; a++) {
                    ok = reached.contains(key(rift.x(u, p.sign * a), p.y, rift.z(u, p.sign * a)));
                }
            }
            counts[3]++;
            if (!ok) {
                int um = (p.u0 + p.u1) / 2;
                add(wrong, "the gallery (" + (p.u1 - p.u0 + 1) + " rows) at " + rift.x(um, p.sign * p.edge[um]) + " "
                        + p.y + " " + rift.z(um, p.sign * p.edge[um]) + " can't be walked to from the landing");
            }
        }
        int[] throne = plan.doorway("throne");
        if (throne != null) {
            boolean ok = false;
            for (int dx = -2; dx <= 2 && !ok; dx++) {
                for (int dz = -2; dz <= 2 && !ok; dz++) {
                    for (int dy = -1; dy <= 2 && !ok; dy++) {
                        ok = reached.contains(key(throne[0] + dx, throne[1] + dy, throne[2] + dz));
                    }
                }
            }
            if (!ok) {
                add(wrong, "the throne can't be walked to from the landing");
            }
        }
        report.append(String.format("%d deck blocks, %d rows to the wall, %d supports, %d gallery segments, %d places reached%n",
                counts[0], counts[1], counts[2], counts[3], reached.size()));
        if (wrong.isEmpty()) {
            return null;
        }
        return String.join("\n", wrong);
    }


    /** Posts, braces and beams. */
    private static boolean support(BoxCanvas c, int x, int y, int z) {
        Mat m = c.get(x, y, z);
        return m != null && (m.id.equals("lotr_port:lashed_post") || m.id.endsWith("_log"));
    }

    /** Keeps the first few of each kind of problem (what comes before " at "), and a count of the rest. */
    private static void add(List<String> wrong, String what) {
        String kind = what.replaceAll(" at .*", "").replaceAll("^a support of \\d+ blocks", "a support");
        int same = 0;
        for (int i = 0; i < wrong.size(); i++) {
            String w = wrong.get(i);
            if (w.startsWith("(and ") && w.endsWith(" more: " + kind + ")")) {
                int n = Integer.parseInt(w.substring(5, w.indexOf(' ', 5)));
                wrong.set(i, "(and " + (n + 1) + " more: " + kind + ")");
                return;
            }
            if (w.replaceAll(" at .*", "").replaceAll("^a support of \\d+ blocks", "a support").equals(kind)) {
                same++;
            }
        }
        wrong.add(same < 5 ? what : "(and 1 more: " + kind + ")");
    }

    private static boolean standable(MemoryCanvas c, int x, int y, int z) {
        return c.solid(x, y - 1, z) && !c.solid(x, y, z) && !c.solid(x, y + 1, z);
    }
}
