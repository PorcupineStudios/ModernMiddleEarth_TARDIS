package com.porcupinestudios.lotrport.world.delve;

import java.util.List;
import java.util.Set;

/**
 * The pieces a goblin town is built from ({@link GoblinPlanner}): the rift and its pool and falls, rough tunnels, the
 * scaffolding (platforms, walkways along the walls, bridges across, ladders between levels, huts, hanging cages), the
 * Great Goblin's throne on its rock spire, the Front Porch and its chute, the landing, Gollum's lake and the back door.
 * Platforms and bridges ask the rift's shape where rock is, never the world, so every chunk builds the same scaffold.
 */
final class GoblinPieces {
    private GoblinPieces() {}

    static String dir(int side) {
        return DelveSpec.SIDES[side];
    }

    static String axisOf(int side) {
        return side == DelveSpec.E || side == DelveSpec.W ? "x" : "z";
    }

    /** A rough tunnel along a 3D path (floor heights interpolated, half-block steps), sealed where it meets air. */
    static final class TunnelPiece extends Piece {
        private final double[][] pts;
        private final double[] cum;
        private final int half;
        private final int height;
        private final double rough;
        private final int water;
        private final Palette pal;
        /** Blocks before the end over which the roughness fades out (0: rough to the end). */
        private double calm;

        /**
         * Smooth (no roughness) over the last {@code blocks} to its end (fading in over 4 more), so its mouth is exactly
         * as wide and high as planned: where it breaks into the town, the planner lays the deck to it.
         */
        TunnelPiece calmEnd(double blocks) {
            this.calm = blocks;
            return this;
        }

        TunnelPiece(List<double[]> points, int half, int height, double rough, int water, Palette pal) {
            super(0);
            this.pts = points.toArray(new double[0][]);
            this.half = half;
            this.height = height;
            this.rough = rough;
            this.water = water;
            this.pal = pal;
            cum = new double[pts.length];
            double minX = 1e9;
            double minZ = 1e9;
            double maxX = -1e9;
            double maxZ = -1e9;
            double minY = 1e9;
            double maxY = -1e9;
            for (int i = 0; i < pts.length; i++) {
                if (i > 0) {
                    cum[i] = cum[i - 1] + Math.hypot(pts[i][0] - pts[i - 1][0], pts[i][2] - pts[i - 1][2]);
                }
                minX = Math.min(minX, pts[i][0]);
                maxX = Math.max(maxX, pts[i][0]);
                minZ = Math.min(minZ, pts[i][2]);
                maxZ = Math.max(maxZ, pts[i][2]);
                minY = Math.min(minY, pts[i][1]);
                maxY = Math.max(maxY, pts[i][1]);
            }
            int pad = half + 3 + (int) Math.ceil(rough);
            bounds((int) Math.floor(minX) - pad, (int) Math.floor(minY) - 3, (int) Math.floor(minZ) - pad,
                    (int) Math.ceil(maxX) + pad, (int) Math.ceil(maxY) + height + 3, (int) Math.ceil(maxZ) + pad);
        }

        @Override
        void build(Draw d) {
            d.palette(pal);
            for (int x = Math.max(x0, d.c.minX()); x <= Math.min(x1, d.c.maxX()); x++) {
                for (int z = Math.max(z0, d.c.minZ()); z <= Math.min(z1, d.c.maxZ()); z++) {
                    double best = Double.MAX_VALUE;
                    double floor = 0;
                    for (int i = 0; i + 1 < pts.length; i++) {
                        double ax = pts[i][0];
                        double az = pts[i][2];
                        double dx = pts[i + 1][0] - ax;
                        double dz = pts[i + 1][2] - az;
                        double len = dx * dx + dz * dz;
                        double t = len == 0 ? 0 : Math.max(0, Math.min(1, ((x + 0.5 - ax) * dx + (z + 0.5 - az) * dz) / len));
                        double dist = Math.hypot(ax + t * dx - x - 0.5, az + t * dz - z - 0.5);
                        if (dist < best) {
                            best = dist;
                            floor = pts[i][1] + t * (pts[i + 1][1] - pts[i][1]);
                        }
                    }
                    double r = rough;
                    double slack = 0;
                    if (calm > 0) {
                        double[] e = pts[pts.length - 1];
                        double fade = Math.max(0, Math.min(1, (Math.hypot(e[0] - x - 0.5, e[2] - z - 0.5) - calm) / 4));
                        r *= fade;
                        // half a block over, so the rows exactly half out are dug whatever the rounding
                        slack = 0.5 * (1 - fade);
                    }
                    double hw = half + slack + (Rng.noise(d.seed + 81, x, 0, z, 6) - 0.5) * 2 * r;
                    if (best > hw + 1.6) {
                        continue;
                    }
                    double q = Math.round(floor * 2) / 2.0;
                    int fl = (int) Math.floor(q);
                    boolean halfStep = q != fl;
                    int top = fl + height + (int) Math.round((Rng.noise(d.seed + 83, x, 1, z, 5) - 0.5) * 2 * r);
                    if (best <= hw) {
                        for (int y = fl; y < top; y++) {
                            d.set(x, y, z, y < water ? d.pick("water", x, y, z) : Mat.AIR);
                        }
                        d.set(x, fl - 1, z, d.pick("tunnel_floor", x, fl - 1, z));
                        if (halfStep && fl >= water) {
                            d.role(x, fl, z, "tunnel_slab", "type", "bottom");
                        }
                        d.fillOpen(x, top, z, x, top, z, "rock");
                    } else {
                        d.fillOpen(x, fl - 1, z, x, top, z, "rock");
                    }
                }
            }
        }
    }

    /** The rift itself: carved out, a pool at the bottom (its waterfalls are {@link FallPiece}s). */
    static final class RiftPiece extends Piece {
        final RiftShape rift;
        private final int poolTop;
        private final Palette pal;

        RiftPiece(RiftShape rift, int poolTop, Palette pal) {
            super(1);
            this.rift = rift;
            this.poolTop = poolTop;
            this.pal = pal;
            int reach = rift.reach() + 2;
            bounds(rift.x(0, -reach), rift.bottom - 1, rift.z(0, -reach), rift.x(rift.length, reach), rift.top + 1,
                    rift.z(rift.length, reach));
        }

        @Override
        void build(Draw d) {
            d.palette(pal);
            double limit = rift.reach();
            for (int x = Math.max(x0, d.c.minX()); x <= Math.min(x1, d.c.maxX()); x++) {
                for (int z = Math.max(z0, d.c.minZ()); z <= Math.min(z1, d.c.maxZ()); z++) {
                    if (Math.abs(rift.v(x, z)) > limit) {
                        continue;
                    }
                    for (int y = rift.bottom; y <= rift.top; y++) {
                        if (rift.inside(x, y, z)) {
                            d.set(x, y, z, y < poolTop ? d.pick("water", x, y, z) : Mat.AIR);
                        }
                    }
                }
            }
        }
    }

    /**
     * A waterfall spilling from a wall into the pool: a spring in the rock at row u, side sign, height ys, and a
     * column of falling water in front of it down to the pool, drawn after the scaffolding so it falls through a
     * one-block notch in each deck it passes (by the wall; the planner keeps ladders, bridges, huts and supports clear
     * of it) instead of spreading over them (before 2026-12-01 the decks covered the column and the water ran over
     * them).
     */
    static final class FallPiece extends Piece {
        private final RiftShape rift;
        private final int poolTop;
        private final int u;
        private final int sign;
        private final int ys;
        private final int a;
        private final Palette pal;

        FallPiece(RiftShape rift, int poolTop, int u, int sign, int ys, int a, Palette pal) {
            super(3);
            this.rift = rift;
            this.poolTop = poolTop;
            this.u = u;
            this.sign = sign;
            this.ys = ys;
            this.a = a;
            this.pal = pal;
            bounds(rift.x(u, sign * (a - 1)), poolTop - 1, rift.z(u, sign * (a - 1)), rift.x(u, sign * a), ys,
                    rift.z(u, sign * a));
            zone("town");
        }

        @Override
        void build(Draw d) {
            d.palette(pal);
            d.set(rift.x(u, sign * a), ys, rift.z(u, sign * a), d.pick("water", 0, 0, 0));
            int fx = rift.x(u, sign * (a - 1));
            int fz = rift.z(u, sign * (a - 1));
            d.set(fx, ys, fz, d.pick("water", 0, 0, 0));
            for (int y = ys - 1; y >= poolTop && rift.inside(fx, y, fz); y--) {
                d.set(fx, y, fz, d.pick("falling_water", fx, y, fz));
            }
        }
    }

    /**
     * A run of one wall's gallery on one level ({@code GoblinPlanner.Gallery}): per row u, a deck from the rail's
     * {@code edge} out to the rock ({@code wall}), so it always meets the rock and never runs under it; a rope rail
     * along the edge (turning a corner where the edge steps in or out, so the rails join like a fence), lashed posts
     * at {@code posts} rows, the supports the planner worked out (each ending in the rock or on a deck below), and at
     * its platforms lean-to huts against the wall ({@code huts}: centre rows) or braziers. Junk and braziers stand
     * against the rock only where the deck is wide enough to walk past them.
     */
    static final class PlatformPiece extends Piece {
        final RiftShape rift;
        final int y;
        final int sign;
        final int u0;
        final int u1;
        final int[] edge;
        final int[] wall;
        final Set<Integer> openings;
        final Set<Integer> posts;
        final List<int[]> supports;
        final List<Integer> huts;
        final List<Integer> braziers;
        final Palette pal;

        PlatformPiece(RiftShape rift, int y, int sign, int u0, int u1, int[] edge, int[] wall, Set<Integer> openings,
                      Set<Integer> posts, List<int[]> supports, List<Integer> huts, List<Integer> braziers,
                      Palette pal) {
            super(2);
            this.rift = rift;
            this.y = y;
            this.sign = sign;
            this.u0 = u0;
            this.u1 = u1;
            this.edge = java.util.Arrays.copyOfRange(edge, 0, edge.length);
            this.wall = java.util.Arrays.copyOfRange(wall, 0, wall.length);
            this.openings = Set.copyOf(openings);
            this.posts = Set.copyOf(posts);
            List<int[]> mine = new java.util.ArrayList<>();
            int aMin = Integer.MAX_VALUE;
            int aMax = Integer.MIN_VALUE;
            int yMin = y - 2;
            for (int u = u0; u <= u1; u++) {
                aMin = Math.min(aMin, edge[u]);
                aMax = Math.max(aMax, wall[u]);
            }
            for (int[] c : supports) {
                if (c[0] >= u0 && c[0] <= u1) {
                    mine.add(c);
                    aMax = Math.max(aMax, c[1]);
                    yMin = Math.min(yMin, c[2]);
                }
            }
            this.supports = List.copyOf(mine);
            this.huts = List.copyOf(huts);
            this.braziers = List.copyOf(braziers);
            this.pal = pal;
            bounds(rift.x(u0, sign * aMin), yMin - 1, rift.z(u0, sign * aMin), rift.x(u1, sign * (aMax + 1)), y + 5,
                    rift.z(u1, sign * (aMax + 1)));
            zone("town");
        }

        int x(int u, int a) {
            return rift.x(u, sign * a);
        }

        int z(int u, int a) {
            return rift.z(u, sign * a);
        }

        @Override
        void build(Draw d) {
            d.palette(pal);
            String along = axisOf(rift.plusU());
            String across = axisOf(rift.plusV());
            int outward = sign > 0 ? rift.plusV() : (rift.plusV() + 2) % 4;
            Set<Long> hutCells = new java.util.HashSet<>();
            for (int uc : huts) {
                hut(d, uc, outward, hutCells);
            }
            for (int u = u0; u <= u1; u++) {
                int e = edge[u];
                int w = wall[u];
                for (int a = e; a < w; a++) {
                    int x = x(u, a);
                    int z = z(u, a);
                    d.set(x, y - 1, z, d.pick("deck", x, y - 1, z));
                }
                if (!openings.contains(u)) {
                    boolean post = posts.contains(u);
                    d.set(x(u, e), y, z(u, e), post ? d.pick("post", 0, 0, 0).with("axis", "y")
                            : d.pick("rail", x(u, e), y, z(u, e)).with("axis", along));
                    if (post) {
                        d.set(x(u, e), y + 1, z(u, e), d.pick("post", 0, 0, 0).with("axis", "y"));
                    }
                }
                // where the edge steps, a rail across the step joins the two runs (on the deck of the row with the
                // nearer rail; rope rails tie on to each other like a fence)
                if (u < u1 && edge[u + 1] != e) {
                    int cu = edge[u + 1] > e ? u : u + 1;
                    int ca = Math.max(e, edge[u + 1]);
                    if (!openings.contains(cu) && !openings.contains(u) && !openings.contains(u + 1)) {
                        d.set(x(cu, ca), y, z(cu, ca), d.pick("rail", x(cu, ca), y, z(cu, ca)).with("axis", across));
                    }
                }
                // against the rock, where there is room to walk past: junk, or the platform's brazier
                int room = w - e - 1;
                int ax = x(u, w - 1);
                int az = z(u, w - 1);
                if (room >= 4 && !hutCells.contains(key(u, w - 1))) {
                    if (braziers.contains(u)) {
                        d.role(ax, y, az, "brazier");
                    } else if (d.u(ax, y, az, 5) < 0.18) {
                        Mat m = d.pick("junk", ax, y, az);
                        d.set(ax, y, az, m.with("facing", dir((outward + 2) % 4)));
                    }
                }
                if (posts.contains(u) && d.u(x(u, e), y, z(u, e), 3) < 0.4) {
                    d.role(x(u, e + 1), y - 2, z(u, e + 1), "lantern");
                }
            }
            String[] axes = {"y", along, across};
            for (int[] c : supports) {
                int x = x(c[0], c[1]);
                int z = z(c[0], c[1]);
                // upright under the rail: a lashed post; braces and beams: logs
                Mat m = c[3] == 0 && c[1] == edge[c[0]] ? d.pick("post", 0, 0, 0) : d.pick("beam", x, c[2], z);
                d.set(x, c[2], z, m.with("axis", axes[c[3]]));
            }
        }

        private static long key(int u, int a) {
            return ((long) u << 32) ^ (a & 0xFFFFFFFFL);
        }

        /**
         * A lean-to shack against the wall at rows uc-2..uc+2: plank walls with gaps, a sloping stair roof, a doorway
         * toward the rail, and at least two blocks of deck in front of it to walk along.
         */
        void hut(Draw d, int uc, int outward, Set<Long> cells) {
            int a1 = Integer.MAX_VALUE;
            int front = Integer.MIN_VALUE;
            for (int u = uc - 2; u <= uc + 2; u++) {
                if (u < u0 || u > u1) {
                    return;
                }
                a1 = Math.min(a1, wall[u] - 1);
                front = Math.max(front, edge[u]);
            }
            int a0 = a1 - 4;
            if (a0 < front + 3) {
                return;
            }
            for (int u = uc - 2; u <= uc + 2; u++) {
                for (int a = a0; a <= a1; a++) {
                    int x = x(u, a);
                    int z = z(u, a);
                    cells.add(key(u, a));
                    boolean side = u == uc - 2 || u == uc + 2 || a == a0 || a == a1;
                    for (int yy = y; yy < y + 3; yy++) {
                        boolean door = a == a0 && u == uc && yy < y + 2;
                        d.set(x, yy, z, side && !door ? d.pick("hut_wall", x, yy, z) : Mat.AIR);
                    }
                    d.set(x, y + 3, z, d.pick("roof", x, y + 3, z).with("facing", dir(outward)).with("half", "bottom"));
                }
            }
            d.role(x(uc - 1, a1 - 1), y, z(uc - 1, a1 - 1), "straw");
            Mat chest = d.pick("hut_store", x(uc + 1, a1 - 1), y, z(uc + 1, a1 - 1));
            d.set(x(uc + 1, a1 - 1), y, z(uc + 1, a1 - 1), chest.with("facing", dir((outward + 2) % 4)));
            d.role(x(uc, a0 + 2), y + 2, z(uc, a0 + 2), "lantern");
        }
    }

    /**
     * A bridge across the rift at u, rows u - half - 1 .. u + half + 1 (the outer two its rails), each from
     * {@code -aLeft[row]} to {@code +aRight[row]} (a negative end stops short of the axis on the other side, as at the
     * throne): a sagging rope bridge (half-block steps joined by ramps, issue #110) or a flat plank one, railed with
     * rope (the rails following the deck's steps) and posted at its ends, on the galleries' rail lines.
     */
    static final class BridgePiece extends Piece {
        private final RiftShape rift;
        private final int y;
        private final int u;
        private final int[] aLeft;
        private final int[] aRight;
        private final int half;
        private final double sag;
        private final boolean rope;
        private final Palette pal;
        BridgePiece(RiftShape rift, int y, int u, int[] aLeft, int[] aRight, int half, double sag, boolean rope,
                    Palette pal) {
            super(2);
            this.rift = rift;
            this.y = y;
            this.u = u;
            this.aLeft = aLeft.clone();
            this.aRight = aRight.clone();
            this.half = half;
            this.sag = sag;
            this.rope = rope;
            this.pal = pal;
            int l = java.util.Arrays.stream(aLeft).max().orElse(0);
            int r = java.util.Arrays.stream(aRight).max().orElse(0);
            bounds(rift.x(u - half - 1, -l), y - (int) Math.ceil(sag) - 2, rift.z(u - half - 1, -l),
                    rift.x(u + half + 1, r), y + 3, rift.z(u + half + 1, r));
            zone("town");
        }

        @Override
        void build(Draw d) {
            d.palette(pal);
            String across = axisOf(rift.plusV());
            for (int w = -half - 1; w <= half + 1; w++) {
                int aL = aLeft[w + half + 1];
                int aR = aRight[w + half + 1];
                int span = aL + aR;
                if (span < 0) {
                    continue;
                }
                int[] level = new int[span + 1];
                for (int v = -aL; v <= aR; v++) {
                    double t = (v + aL) / (double) Math.max(1, span);
                    level[v + aL] = (int) Math.round(2 * (y - sag * 4 * t * (1 - t)));
                }
                boolean rail = Math.abs(w) == half + 1;
                for (int v = -aL; v <= aR; v++) {
                    // a rope bridge: in half blocks; where it steps, the block on the step's low side is a ramp up to
                    // it (RopeSlope's rule, so a neighbour update never reshapes it), its rails following the deck
                    int here = level[v + aL];
                    int prev = v > -aL ? level[v + aL - 1] : here;
                    int low = Math.min(here, prev);
                    // +v is always the positive end of the across axis (RiftShape.plusV is E or S)
                    String slope = here == prev ? "flat" : here > prev ? "up" : "down";
                    int fl = Math.floorDiv(low, 2);
                    boolean raised = Math.floorMod(low, 2) == 1;
                    int x = rift.x(u + w, v);
                    int z = rift.z(u + w, v);
                    if (!rail) {
                        if (rope) {
                            // a slat missing at the sides now and then, never down the middle
                            if (w != 0 && d.u(x, fl, z, 31) < d.spec.ruin.holes() * 0.5) {
                                continue;
                            }
                            d.set(x, fl, z, d.pick("bridge", x, fl, z).with("axis", across)
                                    .with("half", raised ? "top" : "bottom").with("slope", slope));
                        } else {
                            int flat = Math.floorDiv(here, 2);
                            if (Math.floorMod(here, 2) == 1) {
                                d.set(x, flat, z, d.pick("deck_slab", x, flat, z).with("type", "bottom"));
                            } else {
                                d.set(x, flat - 1, z, d.pick("deck_slab", x, flat - 1, z).with("type", "top"));
                            }
                        }
                        continue;
                    }
                    boolean end = v == -aL || v == aR;
                    if (end) {
                        d.set(x, y, z, d.pick("post", 0, 0, 0).with("axis", "y"));
                        d.set(x, y + 1, z, d.pick("post", 0, 0, 0).with("axis", "y"));
                    } else if (rope) {
                        d.set(x, fl, z, d.pick("rail", x, fl, z).with("axis", across)
                                .with("half", raised ? "top" : "bottom").with("slope", slope));
                    } else {
                        int flat = Math.floorDiv(here, 2);
                        d.set(x, flat, z, d.pick("rail", x, flat, z).with("axis", across)
                                .with("half", Math.floorMod(here, 2) == 1 ? "top" : "bottom"));
                    }
                }
            }
        }
    }

    /** A plank pillar with a ladder from a lower deck up through a hatch in the one above. */
    static final class LadderPiece extends Piece {
        private final RiftShape rift;
        private final int sign;
        private final int u;
        private final int a;
        private final int yLow;
        private final int yHigh;
        private final Palette pal;

        LadderPiece(RiftShape rift, int sign, int u, int a, int yLow, int yHigh, Palette pal) {
            super(3);
            this.rift = rift;
            this.sign = sign;
            this.u = u;
            this.a = a;
            this.yLow = yLow;
            this.yHigh = yHigh;
            this.pal = pal;
            bounds(rift.x(u, sign * a), yLow - 1, rift.z(u, sign * a), rift.x(u, sign * (a + 1)), yHigh + 1,
                    rift.z(u, sign * (a + 1)));
            zone("town");
        }

        @Override
        void build(Draw d) {
            d.palette(pal);
            int inward = sign > 0 ? (rift.plusV() + 2) % 4 : rift.plusV();
            int px = rift.x(u, sign * (a + 1));
            int pz = rift.z(u, sign * (a + 1));
            int lx = rift.x(u, sign * a);
            int lz = rift.z(u, sign * a);
            for (int yy = yLow; yy < yHigh; yy++) {
                d.set(px, yy, pz, d.pick("ladder_post", px, yy, pz));
                d.set(lx, yy, lz, d.pick("ladder", lx, yy, lz).with("facing", dir(inward)));
            }
        }
    }

    /** A cage (or two) hanging on a chain from the rift's roof. */
    static final class CagePiece extends Piece {
        private final int x;
        private final int z;
        private final int yCage;
        private final int yTop;
        private final Palette pal;

        CagePiece(int x, int z, int yCage, int yTop, Palette pal) {
            super(3);
            this.x = x;
            this.z = z;
            this.yCage = yCage;
            this.yTop = yTop;
            this.pal = pal;
            bounds(x, yCage - 1, z, x, yTop, z);
            zone("town");
        }

        @Override
        void build(Draw d) {
            d.palette(pal);
            d.role(x, yCage, z, "cage");
            if (d.u(x, yCage, z, 37) < 0.5) {
                d.role(x, yCage - 1, z, "cage");
            }
            for (int y = yCage + 1; y <= yTop; y++) {
                d.set(x, y, z, d.pick("chain", x, y, z).with("axis", "y"));
            }
        }
    }

    /**
     * The Great Goblin's court: a broad deck on a rock spire rising out of the pool, braziers, a dais and a throne of
     * logs and skulls, cages hanging round it.
     */
    static final class ThronePiece extends Piece {
        private final RiftShape rift;
        private final int y;
        private final int uc;
        private final int hl;
        private final int hw;
        private final int spire;
        private final int poolBottom;
        private final int bridgeHalf;
        private final Palette pal;

        ThronePiece(RiftShape rift, int y, int uc, int hl, int hw, int spire, int bridgeHalf, Palette pal) {
            super(3);
            this.rift = rift;
            this.y = y;
            this.uc = uc;
            this.hl = hl;
            this.hw = hw;
            this.spire = spire;
            this.bridgeHalf = bridgeHalf;
            this.poolBottom = rift.bottom;
            this.pal = pal;
            bounds(rift.x(uc - hl - 2, -hw - 2), rift.bottom, rift.z(uc - hl - 2, -hw - 2),
                    rift.x(uc + hl + 2, hw + 2), y + 10, rift.z(uc + hl + 2, hw + 2));
            zone("throne");
        }

        private double spireRadius(int yy) {
            double flareFrom = y - 16;
            double t = Math.max(0, (yy - flareFrom) / 15.0);
            return spire + (Math.min(hw, hl) * 0.8 - spire) * Math.pow(Math.min(1, t), 1.6);
        }

        @Override
        void build(Draw d) {
            d.palette(pal);
            String along = axisOf(rift.plusU());
            String across = axisOf(rift.plusV());
            for (int u = uc - hl - 2; u <= uc + hl + 2; u++) {
                for (int v = -hw - 2; v <= hw + 2; v++) {
                    int x = rift.x(u, v);
                    int z = rift.z(u, v);
                    if (!d.in(x, z)) {
                        continue;
                    }
                    double r = Math.hypot(u - uc, v) + (Rng.noise(d.seed + 91, x, 0, z, 5) - 0.5) * 2;
                    for (int yy = poolBottom; yy < y - 1; yy++) {
                        if (r < spireRadius(yy)) {
                            d.set(x, yy, z, d.pick("spire", x, yy, z));
                        }
                    }
                    if (Math.abs(u - uc) <= hl && Math.abs(v) <= hw) {
                        d.set(x, y - 1, z, d.pick("deck", x, y - 1, z));
                        for (int yy = y; yy < y + 9; yy++) { // head room for the king
                            d.set(x, yy, z, Mat.AIR);
                        }
                        boolean edgeU = Math.abs(u - uc) == hl;
                        boolean edgeV = Math.abs(v) == hw;
                        boolean bridgeGap = edgeV && Math.abs(u - uc) <= bridgeHalf;
                        if ((edgeU || edgeV) && !bridgeGap) {
                            boolean corner = edgeU && edgeV;
                            boolean post = corner || (edgeU ? Math.abs(v) % 4 == 0 : Math.abs(u - uc) % 4 == 0);
                            if (post) {
                                d.set(x, y, z, d.pick("post", 0, 0, 0).with("axis", "y"));
                                d.set(x, y + 1, z, d.pick("post", 0, 0, 0).with("axis", "y"));
                                if (corner) {
                                    d.role(x, y + 2, z, "brazier");
                                }
                            } else {
                                d.set(x, y, z, d.pick("rail", x, y, z).with("axis", edgeU ? across : along));
                            }
                        }
                    }
                }
            }
            // the dais at the far end: a step, then a floor a block up
            int far = uc + hl - 1;
            int dv = daisHalf(hw);
            for (int u = far - 6; u <= far; u++) {
                for (int v = -dv; v <= dv; v++) {
                    int x = rift.x(u, v);
                    int z = rift.z(u, v);
                    d.set(x, y, z, d.pick(u == far - 6 ? "throne_step" : "throne_floor", x, y, z)
                            .with("facing", dir((rift.plusU() + 2) % 4)).with("half", "bottom"));
                }
            }
            // the throne, sized for the king (about five blocks tall): a low wide seat of slabs a row deep, arm rests
            // of logs, a tall back of logs crowned with skulls; he stands on the dais in front of the seat and sits back
            // onto it, his feet staying planted (rig seat in rig/goblin_king.json)
            for (int v = -2; v <= 2; v++) {
                int x = rift.x(far - 1, v);
                int z = rift.z(far - 1, v);
                d.set(x, y + 1, z, d.pick("throne_seat", x, y + 1, z).with("type", "bottom")
                        .with("facing", dir(rift.plusU())).with("half", "bottom"));
            }
            for (int v = -3; v <= 3; v++) {
                int top = Math.abs(v) <= 1 ? y + 7 : Math.abs(v) == 2 ? y + 6 : y + 5;
                for (int yy = y + 1; yy <= top; yy++) {
                    d.set(rift.x(far, v), yy, rift.z(far, v), d.pick("throne_back", 0, yy, 0).with("axis", "y"));
                }
            }
            d.role(rift.x(far, 0), y + 8, rift.z(far, 0), "skull");
            for (int v : new int[] {-1, 1}) {
                for (int u = far - 2; u <= far - 1; u++) {
                    for (int yy = y + 1; yy <= y + 2; yy++) {
                        d.set(rift.x(u, 3 * v), yy, rift.z(u, 3 * v), d.pick("throne_back", 0, yy, 0).with("axis", "y"));
                    }
                }
                d.set(rift.x(far - 2, 3 * v), y + 3, rift.z(far - 2, 3 * v), d.pick("skull", 0, 0, 0));
                d.set(rift.x(far, 2 * v), y + 7, rift.z(far, 2 * v), d.pick("skull", 0, 0, 0));
                d.set(rift.x(far, 3 * v), y + 6, rift.z(far, 3 * v), d.pick("post", 0, 0, 0).with("axis", "y"));
                d.set(rift.x(far, 3 * v), y + 7, rift.z(far, 3 * v), d.pick("skull", 0, 0, 0));
                d.role(rift.x(far - 5, dv * v), y + 1, rift.z(far - 5, dv * v), "brazier");
            }
            // bones and junk strewn about the court, off the king's walk
            int[] loop = walkBox(uc, hl, hw);
            for (int i = 0; i < 10; i++) {
                int u = uc - hl + 2 + Rng.range(Rng.hash(d.seed, 141, i, uc), 0, 2 * hl - 8);
                int v = Rng.range(Rng.hash(d.seed, 143, i, uc), -hw + 2, hw - 2);
                boolean onWalk = (Math.abs(Math.abs(v) - loop[2]) <= 1 && u >= loop[0] - 1 && u <= loop[1] + 1)
                        || ((Math.abs(u - loop[0]) <= 1 || Math.abs(u - loop[1]) <= 1) && Math.abs(v) <= loop[2] + 1);
                if (!onWalk && u < far - 7) {
                    d.role(rift.x(u, v), y, rift.z(u, v), "court_junk");
                }
            }
        }

        /** How far either side the dais reaches. */
        static int daisHalf(int hw) {
            return Math.max(3, Math.min(5, hw - 2));
        }

        /** The king's walk round the court: {u nearest the gate end, u in front of the dais, v either side}. */
        static int[] walkBox(int uc, int hl, int hw) {
            int far = uc + hl - 1;
            return new int[] {uc - hl + 3, far - 8, Math.max(1, hw - 3)};
        }

        /**
         * Where the king sits ({@code u, v}: the seat's block, on the dais) and the points of his walk round the court
         * in order (a loop starting in front of the dais), each {@code {u, v}} on the deck.
         */
        static int[][] walk(int uc, int hl, int hw) {
            int[] b = walkBox(uc, hl, hw);
            int mid = (b[0] + b[1]) / 2;
            return new int[][] {{b[1], 0}, {b[1], -b[2]}, {mid, -b[2]}, {b[0], -b[2]}, {b[0], 0}, {b[0], b[2]},
                {mid, b[2]}, {b[1], b[2]}};
        }
    }

    /**
     * How a Front Porch meets the land (one of {@code porch.variants}, chosen by {@code GoblinPlanner} from the ground):
     * the cave's {@code width} x {@code height}, how much its ceiling drops toward the walls ({@code arch}), and the
     * way in from the land down to its floor ({@code approach}): {@code gully} (as wide as the mouth, widening by
     * {@code spread} a block), {@code cleft} ({@code halfWidth} either side of a line wandering {@code wiggle}) or
     * {@code bowl} (a round pit, flat for {@code flat} blocks round the mouth). Its floor rises one block every
     * {@code run} blocks out from the mouth until it meets the land, at most {@code reach} out; {@code top} is above the
     * highest ground the porch crosses.
     */
    record PorchShape(String name, String approach, int width, int height, double arch, double run, double spread,
                      double halfWidth, double wiggle, int flat, int reach, int top) {
        /** How far out in front of the mouth the porch may cut (a pit is centred {@code flat} out). */
        int back() {
            return reach + flat;
        }

        /** How far either side of the porch's line it may cut. */
        int across() {
            int gully = (int) Math.ceil(width / 2.0 + spread * reach) + 2;
            return Math.max(width / 2 + 3, approach.equals("bowl") ? reach + 2 : gully);
        }

        PorchShape withTop(int y) {
            return new PorchShape(name, approach, width, height, arch, run, spread, halfWidth, wiggle, flat, reach, y);
        }
    }

    /**
     * The Front Porch: a small natural-looking cave whose back part is porch floor: over a chute down to the landing
     * for the real one, which makes it a trap, on solid rock for a decoy; everything else is built the same, so nobody
     * can tell them apart by looking. Only ever carved: rock goes back only under the land's own surface (sealing the
     * cave's sides and roof from caves the land has there), never above it (issue #144: on a gentle slope the old
     * porch's shell stood out of the ground as a square box).
     */
    static final class PorchPiece extends Piece {
        private final int px;
        private final int pz;
        private final int floor;
        private final int in;
        private final boolean armed;
        private final int landingTop;
        private final PorchShape s;
        private final int depth;
        private final int from;
        private final int to;
        private final int floorHalf;
        private final Palette pal;

        PorchPiece(int px, int pz, int floor, int in, boolean armed, int landingTop, PorchShape s, int depth,
                   int from, int to, int floorHalf, Palette pal) {
            super(1);
            this.px = px;
            this.pz = pz;
            this.floor = floor;
            this.in = in;
            this.armed = armed;
            this.landingTop = landingTop;
            this.s = s;
            this.depth = depth;
            this.from = from;
            this.to = to;
            this.floorHalf = floorHalf;
            this.pal = pal;
            int[] a = xz(-s.back(), -s.across());
            int[] b = xz(depth + 4, s.across());
            bounds(a[0], landingTop == Integer.MIN_VALUE ? floor - 8 : landingTop, a[1], b[0], s.top(), b[1]);
            zone("porch");
        }

        int[] xz(int u, int v) {
            boolean ew = in == DelveSpec.E || in == DelveSpec.W;
            return ew ? new int[] {px + DelveSpec.DX[in] * u, pz + v} : new int[] {px + v, pz + DelveSpec.DZ[in] * u};
        }

        boolean trapFloor(int u, int v) {
            return u >= from && u <= to && Math.abs(v) <= floorHalf;
        }

        @Override
        void build(Draw d) {
            d.palette(pal);
            int r = s.across();
            for (int u = -s.back(); u <= depth + 3; u++) {
                for (int v = -r; v <= r; v++) {
                    int[] p = xz(u, v);
                    int x = p[0];
                    int z = p[1];
                    if (!d.in(x, z)) {
                        continue;
                    }
                    // the shape depends only on the porch's place: a real porch and a decoy at one spot are twins
                    int surf = surface(d, x, z);
                    // a pit's back wall curves round the mouth instead of running straight across
                    double side = Math.abs(v) - s.width() / 2.0 - 2;
                    if (u < 0 || (s.approach().equals("bowl") && side > 0 && u < side * 0.6)) {
                        approach(d, x, z, u, v, surf);
                    } else {
                        cave(d, x, z, u, v, surf);
                    }
                    if (landingTop != Integer.MIN_VALUE) {
                        chute(d, x, z, u, v);
                    } else if (trapFloor(u, v)) {
                        // a decoy's floor never gives way, even over a cave the land happens to have there
                        d.fillOpen(x, floor - 7, z, x, floor - 2, z, "rock");
                    }
                }
            }
        }

        /** The land's top solid block in a column, read before the porch cuts it (floor - 8 if it lies lower). */
        private int surface(Draw d, int x, int z) {
            for (int y = s.top(); y > floor - 8; y--) {
                if (d.c.solid(x, y, z)) {
                    return y;
                }
            }
            return floor - 8;
        }

        /**
         * The cave (u from 0): arched (its ceiling dropping toward the walls by {@code arch}), narrowing and lowering
         * inward, a crack at its back. Where the land over it is too thin for a roof it is simply open to the sky.
         */
        private void cave(Draw d, int x, int z, int u, int v, int surf) {
            int av = Math.abs(v);
            if (u > depth) {
                if (v == 0 && u <= depth + 3 && surf >= floor) {
                    d.air(x, floor, z, x, Math.min(floor + 3, surf), z);
                }
                return;
            }
            double f = u / (double) depth;
            double hw = s.width() / 2.0 * (1 - 0.3 * f * f) + (Rng.noise(d.seed + 101, x, floor, z, 4) - 0.5) * 1.4;
            if (u >= from && u <= to) {
                hw = Math.max(hw, floorHalf + 0.6); // all of the trap floor is open to stand on
            }
            int hh = (int) Math.round(s.height() - 2 * f + (Rng.noise(d.seed + 103, x, floor, z, 4) - 0.5) * 1.6);
            if (av <= hw) {
                double k = av / (hw + 0.5);
                int ceil = floor + Math.max(av <= floorHalf ? 3 : 2,
                        (int) Math.round(hh * Math.sqrt(Math.max(0, 1 - s.arch() * k * k))));
                boolean roofed = ceil <= surf;
                d.air(x, floor, z, x, roofed ? ceil - 1 : Math.max(floor + 1, surf + 2), z);
                d.set(x, floor - 1, z, d.pick(trapFloor(u, v) ? "porch_floor" : "porch_rock", x, floor - 1, z));
                if (roofed) {
                    d.fillOpen(x, ceil, z, x, ceil, z, "rock");
                    if (u >= 2 && Math.abs(av - Math.floor(hw)) < 1 && d.u(x, ceil, z, 109) < 0.3) {
                        d.role(x, ceil - 1, z, "web");
                    }
                }
                // the same few stones in every porch, never on the trap floor
                if (u >= 1 && u < from && av <= hw - 1 && d.u(x, floor, z, 107) < 0.08) {
                    d.role(x, floor, z, "porch_decor");
                }
            } else if (av <= hw + 1.5 && surf >= floor - 1) {
                d.fillOpen(x, floor - 1, z, x, Math.min(floor + hh, surf), z, "rock");
            }
        }

        /**
         * The way in (u below 0), open to the sky: from the cave's floor it rises a block every {@code run} out until it
         * meets the land, so it fits any ground; where the land is already lower there is nothing to cut.
         */
        private void approach(Draw d, int x, int z, int u, int v, int surf) {
            double out = -u - 1;
            double dist;
            // how far inside the trench's edge the column lies (large for the bowl: its rim is already round)
            double edge = 99;
            switch (s.approach()) {
                case "bowl" -> {
                    double r = Math.hypot(u + s.flat(), v) + (Rng.noise(d.seed + 113, x, floor, z, 5) - 0.5) * 2;
                    if (r > s.reach()) {
                        return;
                    }
                    dist = Math.max(0, r - s.flat());
                }
                case "cleft" -> {
                    double line = (Rng.noise(d.seed + 115, u, floor, 0, 6) - 0.5) * 2 * s.wiggle() * Math.min(1, out / 4);
                    double half = s.halfWidth() + (Rng.noise(d.seed + 117, x, floor, z, 3) - 0.5) * 0.8;
                    if (Math.abs(v - line) > half) {
                        return;
                    }
                    edge = half - Math.abs(v - line);
                    dist = out;
                }
                default -> {
                    double half = s.width() / 2.0 + s.spread() * out
                            + (Rng.noise(d.seed + 101, x, floor, z, 4) - 0.5) * 1.4;
                    if (Math.abs(v) > half) {
                        return;
                    }
                    edge = half - Math.abs(v);
                    dist = out;
                }
            }
            int y = floor + (int) Math.floor(dist / s.run());
            if (edge < 3 && y <= surf) {
                // the trench's sides slope up to the land instead of standing as sheer square walls, so the mouth
                // reads as a natural gully (issue #156); the middle keeps its full depth to walk down
                int bank = surf - 1 - (int) Math.floor(edge * 1.5);
                y = Math.max(y, Math.min(bank, surf));
            }
            if (y <= surf) {
                d.air(x, y, z, x, surf + 2, z);
                d.fillOpen(x, y - 3, z, x, y - 1, z, "porch_rock");
            } else if (out < 3 && surf >= floor - 2) {
                // a one-block dip just before the mouth is filled level, a step to stand on
                d.fillOpen(x, surf + 1, z, x, floor - 1, z, "porch_rock");
            }
        }

        /** Under the trap floor: an open shaft down to the landing cave, sealed round its sides. */
        private void chute(Draw d, int x, int z, int u, int v) {
            boolean shaft = trapFloor(u, v);
            boolean ring = !shaft && u >= from - 1 && u <= to + 1 && Math.abs(v) <= floorHalf + 1;
            if (shaft) {
                d.air(x, landingTop, z, x, floor - 2, z);
            } else if (ring) {
                d.fillOpen(x, landingTop, z, x, floor - 2, z, "rock");
            }
        }

        /** The centre of the trap floor (for the landing below it). */
        int[] centre() {
            return xz((from + to) / 2, 0);
        }
    }

    /**
     * The landing at the bottom of the chute: a low cave with a heap of filthy straw that breaks the fall. Given the
     * rift ({@code openTo}), the cave is cut into the cavern's wall and opens onto the town: where the cavern already
     * is, no wall or roof is put back (it builds after the scaffolding, and its zone wins over the deck's).
     */
    static final class LandingPiece extends Piece {
        private final int cx;
        private final int cz;
        private final int y;
        private final int radius;
        private final int height;
        private final int straw;
        private final int strawRadius;
        private final RiftShape openTo;
        private final Palette pal;

        LandingPiece(int cx, int cz, int y, int radius, int height, int straw, int strawRadius, RiftShape openTo,
                     Palette pal) {
            super(openTo == null ? 1 : 3);
            this.openTo = openTo;
            this.cx = cx;
            this.cz = cz;
            this.y = y;
            this.radius = radius;
            this.height = height;
            this.straw = straw;
            this.strawRadius = strawRadius;
            this.pal = pal;
            bounds(cx - radius - 2, y - 2, cz - radius - 2, cx + radius + 2, y + height + 2, cz + radius + 2);
            zone("landing");
        }

        @Override
        void build(Draw d) {
            d.palette(pal);
            for (int x = Math.max(x0, d.c.minX()); x <= Math.min(x1, d.c.maxX()); x++) {
                for (int z = Math.max(z0, d.c.minZ()); z <= Math.min(z1, d.c.maxZ()); z++) {
                    double r = Math.hypot(x - cx, z - cz) + (Rng.noise(d.seed + 111, x, y, z, 4) - 0.5) * 2;
                    if (r <= radius) {
                        int cheb = Math.max(Math.abs(x - cx), Math.abs(z - cz));
                        // under the chute (it comes down to y + height): no roof and no ledge, or the fall ends on rock
                        // (issues #142, #145). shortcut: the chute is taken as the square inside the heap's rim, as
                        // the heap already does; pass the porch's floor extents if floor_to - floor_from ever differs
                        // from 2 * floor_half.
                        boolean chute = cheb < strawRadius;
                        int top = chute ? y + height
                                : y + (int) Math.round(height * Math.sqrt(Math.max(0.2, 1 - (r / radius) * (r / radius))));
                        // where the cavern already is, the scaffolding stays as it was (its deck, rails, posts)
                        boolean cut = !cavern(x, y - 1, z);
                        for (int yy = y; yy < top; yy++) {
                            if (!cavern(x, yy, z)) {
                                d.set(x, yy, z, Mat.AIR);
                                cut = true;
                            }
                        }
                        // a floor wherever the cave is cut from the rock (out in the open cavern the deck is the floor)
                        if (cut) {
                            d.set(x, y - 1, z, d.pick("tunnel_floor", x, y - 1, z));
                        }
                        if (!chute && !cavern(x, top, z)) {
                            d.fillOpen(x, top, z, x, top, z, "rock");
                        }
                        int heap = cheb <= strawRadius ? straw - (cheb == strawRadius ? 1 : 0) : 0;
                        for (int k = 0; k < heap; k++) {
                            // the heap's rim (outside the chute, nobody lands on it) may be plain hay bales
                            d.role(x, y + k, z, cheb == strawRadius ? "landing_rim" : "straw");
                        }
                    } else if (r <= radius + 1.5) {
                        for (int yy = y - 1; yy <= y + height; yy++) {
                            if (!cavern(x, yy, z)) {
                                d.fillOpen(x, yy, z, x, yy, z, "rock");
                            }
                        }
                    }
                }
            }
        }

        private boolean cavern(int x, int y, int z) {
            return openTo != null && openTo.inside(x, y, z);
        }
    }

    /**
     * Gollum's lake: a dark domed cave, most of its floor deep still water round a rocky island, a shore ring, glow
     * lichen in the roof.
     */
    static final class LakePiece extends Piece {
        private final int cx;
        private final int cz;
        private final int water;
        private final int radius;
        private final int height;
        private final int depth;
        private final int island;
        private final Palette pal;

        LakePiece(int cx, int cz, int water, int radius, int height, int depth, int island, Palette pal) {
            super(1);
            this.cx = cx;
            this.cz = cz;
            this.water = water;
            this.radius = radius;
            this.height = height;
            this.depth = depth;
            this.island = island;
            this.pal = pal;
            bounds(cx - radius - 3, water - depth - 2, cz - radius - 3, cx + radius + 3, water + height + 2,
                    cz + radius + 3);
            zone("gollum_lake");
        }

        @Override
        void build(Draw d) {
            d.palette(pal);
            for (int x = Math.max(x0, d.c.minX()); x <= Math.min(x1, d.c.maxX()); x++) {
                for (int z = Math.max(z0, d.c.minZ()); z <= Math.min(z1, d.c.maxZ()); z++) {
                    double r = Math.hypot(x - cx, z - cz) * (1 + (Rng.noise(d.seed + 121, x, water, z, 9) - 0.5) * 0.3);
                    if (r > radius + 1.5) {
                        continue;
                    }
                    if (r > radius) {
                        d.fillOpen(x, water - depth - 1, z, x, water + height, z, "rock");
                        continue;
                    }
                    double k = r / radius;
                    int top = water + 1 + (int) Math.round(height * Math.sqrt(Math.max(0, 1 - k * k)));
                    boolean lake = k < 0.74;
                    int bed = water - depth + (int) Math.round((Rng.noise(d.seed + 123, x, 0, z, 6) - 0.5) * 2);
                    if (r <= island + (Rng.noise(d.seed + 125, x, 1, z, 3) - 0.5) * 2) {
                        d.fill(x, bed - 1, z, x, water, z, "island");
                        d.air(x, water + 1, z, x, top - 1, z);
                        if (d.u(x, water, z, 127) < 0.25) {
                            d.role(x, water + 1, z, "island_junk");
                        }
                    } else if (lake) {
                        d.set(x, bed - 1, z, d.pick("lake_floor", x, bed - 1, z));
                        for (int y = bed; y <= water; y++) {
                            d.set(x, y, z, d.pick("water", x, y, z));
                        }
                        d.air(x, water + 1, z, x, top - 1, z);
                    } else {
                        d.set(x, water, z, d.pick("shore", x, water, z));
                        d.fillOpen(x, water - depth - 1, z, x, water - 1, z, "rock");
                        d.air(x, water + 1, z, x, top - 1, z);
                    }
                    d.fillOpen(x, top, z, x, top, z, "rock");
                    if (top > water + 3 && d.u(x, top, z, 129) < 0.05) {
                        d.set(x, top - 1, z, d.pick("glow", x, top - 1, z).with("up", "true"));
                    }
                }
            }
        }
    }

    /** The back door: a small door left ajar in a rock face on the far side of the mountain, a passage behind it. */
    static final class BackDoorPiece extends Piece {
        private final int px;
        private final int pz;
        private final int floor;
        private final int out;
        private final int passage;
        private final Palette pal;

        BackDoorPiece(int px, int pz, int floor, int out, int passage, Palette pal) {
            super(2);
            this.px = px;
            this.pz = pz;
            this.floor = floor;
            this.out = out;
            this.passage = passage;
            this.pal = pal;
            int[] a = xz(-4, -6);
            int[] b = xz(passage + 1, 6);
            bounds(a[0], floor - 6, a[1], b[0], floor + 9, b[1]);
            zone("back_door");
        }

        /** u: inward from the doorway; v: across. */
        int[] xz(int u, int v) {
            int in = (out + 2) % 4;
            boolean ew = in == DelveSpec.E || in == DelveSpec.W;
            return ew ? new int[] {px + DelveSpec.DX[in] * u, pz + v} : new int[] {px + v, pz + DelveSpec.DZ[in] * u};
        }

        @Override
        void build(Draw d) {
            d.palette(pal);
            // a rough face of rock round the doorway
            for (int u = 0; u <= 3; u++) {
                for (int v = -5; v <= 5; v++) {
                    int[] p = xz(u, v);
                    int top = floor + 7 - Math.max(0, Math.abs(v) - 2);
                    d.fillOpen(p[0], floor - 1, p[1], p[0], top, p[1], "rock");
                }
            }
            for (int u = 0; u <= passage; u++) {
                for (int v = -2; v <= 2; v++) {
                    int[] p = xz(u, v);
                    if (Math.abs(v) <= 1 && (u > 0 || v == 0)) {
                        d.air(p[0], floor, p[1], p[0], floor + 2 + (u > 0 ? 1 : 0), p[1]);
                        d.set(p[0], floor - 1, p[1], d.pick("tunnel_floor", p[0], floor - 1, p[1]));
                    } else if (u > 0) {
                        d.fillOpen(p[0], floor - 1, p[1], p[0], floor + 4, p[1], "rock");
                    }
                }
            }
            int[] door = xz(0, 0);
            Mat lower = d.pick("door", door[0], floor, door[1]).with("facing", dir(out)).with("half", "lower")
                    .with("open", "true").with("hinge", "left");
            d.set(door[0], floor, door[1], lower);
            d.set(door[0], floor + 1, door[1], lower.with("half", "upper"));
            for (int v : new int[] {-1, 1}) {
                int[] p = xz(0, v);
                d.role(p[0], floor, p[1], "door_frame");
                d.role(p[0], floor + 1, p[1], "door_frame");
            }
            int[] lintel = xz(0, 0);
            d.role(lintel[0], floor + 2, lintel[1], "door_frame");
            // a ledge outside
            for (int u = -3; u <= -1; u++) {
                for (int v = -2; v <= 2; v++) {
                    int[] p = xz(u, v);
                    d.fillOpen(p[0], floor - 4, p[1], p[0], floor - 1, p[1], "porch_rock");
                    d.air(p[0], floor, p[1], p[0], floor + 3, p[1]);
                }
            }
        }
    }
}
