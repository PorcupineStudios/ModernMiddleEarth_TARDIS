package com.porcupinestudios.stormlight.world;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Random;
import net.minecraft.util.Mth;
import org.junit.jupiter.api.Test;

/**
 * No floating rock on the Shattered Plains. In windows round the chasms across the plains and three seeds, it builds
 * the rock as the game has it ({@link RosharRock} at cell corners every 4 blocks, interpolated, then
 * {@link LooseRock}) and checks that every solid block joins, through faces, the rock under the chasm floors.
 * Rock that reaches a window's sides counts as held, since it may be held from outside. The windows are placed
 * without regard to the support's tiles, so this checks it from outside.
 */
final class FloatingRockTest {
    private static final int W = 72; // a multiple of 4
    private static final long[] SEEDS = {1173L, -42L, 99L};
    private static final int WINDOWS = 50;

    /** Loose blocks and pieces in one window, without and with the support. */
    private static int[] floating(ShatteredPlains plains, RosharMap map, int ox, int oz) {
        int corners = W / 4 + 1;
        double low = Double.MAX_VALUE, high = -Double.MAX_VALUE;
        for (int k = 0; k < corners; k++) {
            for (int i = 0; i < corners; i++) {
                double b = map.baseSurfaceAt(ox + i * 4, oz + k * 4);
                low = Math.min(low, b);
                high = Math.max(high, b);
            }
        }
        int y0 = Math.floorDiv((int) (low - plains.maxDepth()) - 12, 4) * 4;
        int y1 = Math.floorDiv((int) (high + plains.maxRise()) + 12, 4) * 4;
        int ny = y1 - y0, layers = ny / 4 + 1;
        double[] d = new double[corners * corners * layers];
        for (int j = 0; j < layers; j++) {
            for (int k = 0; k < corners; k++) {
                for (int i = 0; i < corners; i++) {
                    d[(j * corners + k) * corners + i] = RosharRock.at(ox + i * 4, y0 + j * 4, oz + k * 4);
                }
            }
        }
        boolean[] raw = new boolean[W * W * ny];
        boolean[] kept = new boolean[W * W * ny];
        for (int y = 0; y < ny; y++) {
            for (int z = 0; z < W; z++) {
                for (int x = 0; x < W; x++) {
                    int i = x / 4, j = y / 4, k = z / 4;
                    double v = Mth.lerp3((x % 4) / 4.0, (y % 4) / 4.0, (z % 4) / 4.0,
                            d[(j * corners + k) * corners + i], d[(j * corners + k) * corners + i + 1],
                            d[((j + 1) * corners + k) * corners + i], d[((j + 1) * corners + k) * corners + i + 1],
                            d[(j * corners + k + 1) * corners + i], d[(j * corners + k + 1) * corners + i + 1],
                            d[((j + 1) * corners + k + 1) * corners + i],
                            d[((j + 1) * corners + k + 1) * corners + i + 1]);
                    int idx = (y * W + z) * W + x;
                    raw[idx] = v > 0;
                    kept[idx] = v > 0 && !LooseRock.loose(ox + x, y0 + y, oz + z);
                }
            }
        }
        int[] a = count(raw, ny);
        int[] b = count(kept, ny);
        return new int[] {a[0], a[1], b[0], b[1]};
    }

    private static int[] count(boolean[] rock, int ny) {
        boolean[] held = LooseRock.holdUp(rock, W, ny);
        boolean[] loose = new boolean[rock.length];
        int blocks = 0;
        for (int i = 0; i < rock.length; i++) {
            if (rock[i] && !held[i]) {
                loose[i] = true;
                blocks++;
            }
        }
        // pieces: flood the loose blocks from each one not yet reached
        int pieces = 0;
        int[] queue = new int[rock.length];
        int layer = W * W;
        for (int s = 0; s < rock.length; s++) {
            if (!loose[s]) {
                continue;
            }
            pieces++;
            int head = 0, tail = 0;
            queue[tail++] = s;
            loose[s] = false;
            while (head < tail) {
                int p = queue[head++];
                int x = p % W, z = (p / W) % W, y = p / layer;
                int[] nb = {x > 0 ? p - 1 : -1, x < W - 1 ? p + 1 : -1, z > 0 ? p - W : -1, z < W - 1 ? p + W : -1,
                        y > 0 ? p - layer : -1, y < ny - 1 ? p + layer : -1};
                for (int n : nb) {
                    if (n >= 0 && loose[n]) {
                        loose[n] = false;
                        queue[tail++] = n;
                    }
                }
            }
        }
        return new int[] {blocks, pieces};
    }

    @Test
    void noRockFloatsOverTheChasms() {
        RosharMap map = RosharMap.get();
        int[] total = new int[4];
        try {
            for (long seed : SEEDS) {
                ShatteredPlains.setWorldSeed(seed);
                ShatteredPlains plains = ShatteredPlains.current();
                Random random = new Random(seed);
                int windows = 0;
                while (windows < WINDOWS) {
                    double a = random.nextDouble() * 2 * Math.PI;
                    double r = plains.radius() * Math.sqrt(random.nextDouble()) * 1.04;
                    double x = plains.centerX() + Math.cos(a) * r, z = plains.centerZ() + Math.sin(a) * r;
                    if (plains.sample(x, z).t() > 2) {
                        continue; // look where the chasms are
                    }
                    windows++;
                    int[] f = floating(plains, map, Math.floorDiv((int) x - W / 2, 4) * 4,
                            Math.floorDiv((int) z - W / 2, 4) * 4);
                    for (int i = 0; i < 4; i++) {
                        total[i] += f[i];
                    }
                }
            }
        } finally {
            ShatteredPlains.setWorldSeed(Long.MIN_VALUE);
        }
        System.out.println("Shattered Plains, " + SEEDS.length * WINDOWS + " windows: before the support "
                + total[1] + " loose pieces (" + total[0] + " blocks), after it " + total[3] + " (" + total[2]
                + " blocks)");
        assertTrue(total[1] > 0, "the check found nothing to take away, so it may not be looking");
        assertEquals(0, total[2], "loose rock left: " + total[3] + " pieces, " + total[2] + " blocks");
    }
}
