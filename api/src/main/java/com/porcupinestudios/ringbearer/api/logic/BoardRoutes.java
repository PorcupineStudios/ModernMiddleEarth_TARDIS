package com.porcupinestudios.ringbearer.api.logic;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;

/**
 * Lays a circuit's wires on the board's grid of holes: round the parts, never along another wire, crossing where they
 * must and with as few bends as possible. The same circuit always gives the same routes, so the screen and the board on
 * the wall match.
 */
public final class BoardRoutes {
    /** How wide a part is, in holes. */
    public static final int PART_WIDTH = 8;
    private static final int[] DX = {1, 0, -1, 0};
    private static final int[] DY = {0, 1, 0, -1};
    private static final int BEND = 6;
    private static final int CROSS = 5;
    private static final int SHARE = 60;
    private static final int THROUGH = 400;

    private final int w;
    private final int h;
    private final boolean[] blocked;
    /** Wires already lying along each hole: bit 1 across, bit 2 down. Two wires of one output may lie together. */
    private final int[] used;
    private final long[][] owner;

    private BoardRoutes(int w, int h) {
        this.w = w;
        this.h = h;
        blocked = new boolean[w * h];
        used = new int[w * h];
        owner = new long[2][w * h];
    }

    /** The row of terminal {@code i} of {@code n} on a board {@code height} holes high, spread evenly. */
    public static int terminalRow(int i, int n, int height) {
        return Math.min(height - 1, (int) ((i + 0.5) * height / n));
    }

    public static int[] outHole(Circuit c, int from, int out, int width, int height) {
        if (from < 0) {
            return new int[] {0, terminalRow(-1 - from, c.inputs().size(), height)};
        }
        Circuit.Part p = c.part(from).orElseThrow();
        return new int[] {p.x() + PART_WIDTH, p.y() + 1 + out};
    }

    public static int[] inHole(Circuit c, int to, int in, int width, int height) {
        if (to < 0) {
            return new int[] {width - 1, terminalRow(-1 - to, c.outputs().size(), height)};
        }
        Circuit.Part p = c.part(to).orElseThrow();
        return new int[] {p.x() - 1, p.y() + 1 + in};
    }

    /** Each wire's corners, in holes, from its output to its input. */
    public static Map<Circuit.Wire, List<int[]>> lay(Circuit c, int width, int height) {
        BoardRoutes r = new BoardRoutes(width, height);
        for (Circuit.Part p : c.parts()) {
            for (int x = p.x(); x < p.x() + PART_WIDTH; x++) {
                for (int y = p.y(); y < p.y() + p.height(); y++) {
                    if (x >= 0 && y >= 0 && x < width && y < height) {
                        r.blocked[y * width + x] = true;
                    }
                }
            }
        }
        // short wires first: they have the least room to go round others
        List<Circuit.Wire> order = new ArrayList<>(c.wires());
        order.sort(Comparator.comparingInt((Circuit.Wire x) -> {
            int[] a = outHole(c, x.from(), x.out(), width, height);
            int[] b = inHole(c, x.to(), x.in(), width, height);
            return Math.abs(a[0] - b[0]) + Math.abs(a[1] - b[1]);
        }).thenComparingInt(Circuit.Wire::to).thenComparingInt(Circuit.Wire::in));
        Map<Circuit.Wire, List<int[]>> out = new HashMap<>();
        for (Circuit.Wire x : order) {
            int[] a = outHole(c, x.from(), x.out(), width, height);
            int[] b = inHole(c, x.to(), x.in(), width, height);
            out.put(x, r.route(clamp(a, width, height), clamp(b, width, height),
                    ((long) x.from() << 8 | x.out()) ^ Long.MIN_VALUE));
        }
        return out;
    }

    private static int[] clamp(int[] p, int w, int h) {
        return new int[] {Math.max(0, Math.min(w - 1, p[0])), Math.max(0, Math.min(h - 1, p[1]))};
    }

    private List<int[]> route(int[] a, int[] b, long net) {
        int n = w * h * 4;
        int[] cost = new int[n];
        int[] prev = new int[n];
        Arrays.fill(cost, Integer.MAX_VALUE);
        PriorityQueue<long[]> todo = new PriorityQueue<>(Comparator.<long[]>comparingLong(x -> x[0])
                .thenComparingLong(x -> x[1]));
        int start = (a[1] * w + a[0]) * 4; // leaves to the right
        int goal = b[1] * w + b[0];
        cost[start] = 0;
        prev[start] = -1;
        todo.add(new long[] {0, start});
        int end = -1;
        while (!todo.isEmpty()) {
            long[] t = todo.poll();
            int s = (int) t[1];
            int g = cost[s];
            if (t[0] > g + far(s / 4, b)) {
                continue;
            }
            if (s / 4 == goal && s % 4 == 0) {
                end = s;
                break;
            }
            int x = s / 4 % w;
            int y = s / 4 / w;
            for (int d = 0; d < 4; d++) {
                if (d == (s % 4 + 2) % 4) {
                    continue;
                }
                int nx = x;
                int ny = y;
                int add = BEND;
                if (d == s % 4) {
                    nx += DX[d];
                    ny += DY[d];
                    if (nx < 0 || ny < 0 || nx >= w || ny >= h) {
                        continue;
                    }
                    int cell = ny * w + nx;
                    int axis = d & 1;
                    add = 1 + (blocked[cell] ? THROUGH : 0);
                    if ((used[cell] & 1 << axis) != 0 && owner[axis][cell] != net) {
                        add += SHARE;
                    }
                    if ((used[cell] & 1 << (1 - axis)) != 0 && owner[1 - axis][cell] != net) {
                        add += CROSS;
                    }
                } else {
                    // a bend lies along both directions of its hole
                    int cell = y * w + x;
                    if ((used[cell] & 1 << (d & 1)) != 0 && owner[d & 1][cell] != net) {
                        add += SHARE;
                    }
                }
                int to = (ny * w + nx) * 4 + d;
                if (g + add < cost[to]) {
                    cost[to] = g + add;
                    prev[to] = s;
                    todo.add(new long[] {g + add + far(to / 4, b), to});
                }
            }
        }
        List<int[]> path = new ArrayList<>();
        for (int s = end; s >= 0; s = prev[s]) {
            int cell = s / 4;
            int axis = s % 4 & 1;
            used[cell] |= 1 << axis;
            owner[axis][cell] = net;
            path.add(new int[] {cell % w, cell / w});
        }
        Collections.reverse(path);
        if (end < 0) {
            path.add(a);
            path.add(b);
        }
        return corners(path);
    }

    private int far(int cell, int[] b) {
        return Math.abs(cell % w - b[0]) + Math.abs(cell / w - b[1]);
    }

    private static List<int[]> corners(List<int[]> path) {
        List<int[]> out = new ArrayList<>();
        for (int[] p : path) {
            int k = out.size();
            if (k > 0 && out.get(k - 1)[0] == p[0] && out.get(k - 1)[1] == p[1]) {
                continue;
            }
            if (k > 1 && (out.get(k - 2)[0] == p[0] && out.get(k - 1)[0] == p[0]
                    || out.get(k - 2)[1] == p[1] && out.get(k - 1)[1] == p[1])) {
                out.set(k - 1, p);
            } else {
                out.add(p);
            }
        }
        return out;
    }
}
