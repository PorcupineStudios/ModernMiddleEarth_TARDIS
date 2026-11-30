package com.porcupinestudios.lotrport.world.delve;

import com.google.gson.JsonObject;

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

    private static boolean standable(MemoryCanvas c, int x, int y, int z) {
        return c.solid(x, y - 1, z) && !c.solid(x, y, z) && !c.solid(x, y + 1, z);
    }
}
