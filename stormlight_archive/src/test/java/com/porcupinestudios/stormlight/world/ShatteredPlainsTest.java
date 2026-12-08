package com.porcupinestudios.stormlight.world;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.image.BufferedImage;
import java.io.File;
import java.util.HashSet;
import java.util.Set;
import javax.imageio.ImageIO;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

/**
 * The Shattered Plains' shape, without a game: chasms cover a fair share of the plains and are deep, plateaus stand at
 * several heights and are of several kinds, and two seeds shatter differently. Writes top-down previews to
 * {@code build/plains-preview/seed-*.png} (height shaded, chasms dark, plateau kinds tinted) for looking at.
 */
final class ShatteredPlainsTest {
    private static final int SIZE = 900;

    record Stats(double chasmShare, double deepest, int tiers, int kinds, boolean[] chasm) {
    }

    private static Stats render(long seed) throws Exception {
        RosharMap map = RosharMap.get();
        ShatteredPlains plains = new ShatteredPlains(seed, map);
        double r = plains.radius() * 1.15;
        double step = 2 * r / SIZE;
        BufferedImage img = new BufferedImage(SIZE, SIZE, BufferedImage.TYPE_INT_RGB);
        boolean[] chasm = new boolean[SIZE * SIZE];
        int inside = 0, inChasm = 0;
        double deepest = 0;
        Set<Double> tiers = new HashSet<>();
        Set<ResourceLocation> kinds = new HashSet<>();
        for (int j = 0; j < SIZE; j++) {
            for (int i = 0; i < SIZE; i++) {
                double x = plains.centerX() - r + i * step;
                double z = plains.centerZ() - r + j * step;
                double base = 80;
                ShatteredPlains.Sample s = plains.sample(x, z);
                double h = plains.surface(x, z, base);
                ResourceLocation biome = plains.biome(x, z);
                if (s.fade() > 0.9) {
                    inside++;
                    if (s.inChasm()) {
                        inChasm++;
                        chasm[j * SIZE + i] = true;
                        deepest = Math.max(deepest, base - h);
                    } else if (!s.core()) {
                        tiers.add(plains.tier(s.plateau()));
                    }
                    if (biome != null) {
                        kinds.add(biome);
                    }
                }
                int shade = (int) Math.max(0, Math.min(255, 120 + (h - base) * 6));
                int rr = shade, gg = shade, bb = shade;
                if (biome != null && !s.inChasm()) {
                    int k = Math.floorMod(biome.getPath().hashCode(), 5);
                    rr += (k * 37) % 40 - 10;
                    gg += (k * 53) % 30 - 10;
                    bb -= 20;
                }
                if (s.inChasm()) {
                    rr = (int) (shade * 0.45); gg = (int) (shade * 0.55); bb = (int) (shade * 0.4);
                }
                img.setRGB(i, j, clamp(rr) << 16 | clamp(gg) << 8 | clamp(bb));
            }
        }
        File dir = new File("build/plains-preview");
        dir.mkdirs();
        ImageIO.write(img, "png", new File(dir, "seed-" + seed + ".png"));
        return new Stats((double) inChasm / inside, deepest, tiers.size(), kinds.size(), chasm);
    }

    private static int clamp(int v) {
        return Math.max(0, Math.min(255, v));
    }

    @Test
    void chasmsCutThePlainsIntoPlateausOfManyHeightsAndKinds() throws Exception {
        Stats a = render(1173L);
        assertTrue(a.chasmShare() > 0.08 && a.chasmShare() < 0.45, "chasms cover " + a.chasmShare());
        assertTrue(a.deepest() > 30, "deepest chasm " + a.deepest());
        assertTrue(a.tiers() >= 5, "plateau heights: " + a.tiers());
        assertTrue(a.kinds() >= 5, "biomes on the plains: " + a.kinds());
    }

    /**
     * Writes a block-accurate patch of the plains (rock in 3D) round a tilted slab, for a perspective render:
     * {@code build/plains-preview/patch.bin}: int32 nx, ny, nz, y0, then a byte per block (x fastest, then z, then y;
     * 1 rock), then per column a byte of biome kind (0 chasm, 1-4 plateau kinds, 5 core) and the base height as a
     * float. Also checks that walls overhang: some rock has air under it inside the chasms.
     */
    @Test
    void wallsOverhangAndAPatchIsWrittenForLooking() throws Exception {
        RosharMap map = RosharMap.get();
        ShatteredPlains plains = new ShatteredPlains(1173L, map);
        // find a tilted slab half way out
        double fx = 0, fz = 0;
        search:
        for (double r = plains.radius() * 0.3; r < plains.radius() * 0.6; r += 40) {
            for (double a = 0; a < 2 * Math.PI; a += 0.02) {
                double x = plains.centerX() + Math.cos(a) * r, z = plains.centerZ() + Math.sin(a) * r;
                ShatteredPlains.Sample s = plains.sample(x, z);
                double base = map.baseSurfaceAt(x, z);
                double top = plains.top(s, x, z, base);
                if (s.t() > 3 && plains.tilted(s)) {
                    fx = s.cellX();
                    fz = s.cellZ();
                    break search;
                }
            }
        }
        assertTrue(fx != 0, "no tilted slab found");
        int nx = 420, nz = 420, ny = 190;
        double ox = fx - 210, oz = fz - 210;
        double base0 = map.baseSurfaceAt(fx, fz);
        int y0 = (int) base0 - 70;
        byte[] rock = new byte[nx * ny * nz];
        byte[] kind = new byte[nx * nz];
        float[] baseOut = new float[nx * nz];
        int overhangs = 0;
        for (int k = 0; k < nz; k++) {
            for (int i = 0; i < nx; i++) {
                double x = ox + i, z = oz + k;
                ShatteredPlains.Sample s = plains.sample(x, z);
                double base = map.baseSurfaceAt(x, z);
                baseOut[k * nx + i] = (float) base;
                ResourceLocation b = plains.biome(x, z);
                kind[k * nx + i] = (byte) (b == null ? 1 : b.equals(plains.chasmBiome()) ? 0
                        : b.equals(plains.coreBiome()) ? 5 : 1 + plains.kinds().indexOf(b));
                boolean below = false;
                for (int j = 0; j < ny; j++) {
                    boolean solid = plains.density(s, x, y0 + j, z, base) > 0;
                    rock[(j * nz + k) * nx + i] = (byte) (solid ? 1 : 0);
                    if (solid && j > 0 && !below && s.t() < 1.3 && y0 + j > base - s.depth() + 3) {
                        overhangs++;
                    }
                    below = solid;
                }
            }
        }
        assertTrue(overhangs > 200, "rock over air in the chasms: " + overhangs);
        File dir = new File("build/plains-preview");
        dir.mkdirs();
        try (var out = new java.io.DataOutputStream(new java.io.BufferedOutputStream(
                new java.io.FileOutputStream(new File(dir, "patch.bin"))))) {
            java.nio.ByteBuffer hdr = java.nio.ByteBuffer.allocate(16).order(java.nio.ByteOrder.LITTLE_ENDIAN);
            hdr.putInt(nx).putInt(ny).putInt(nz).putInt(y0);
            out.write(hdr.array());
            out.write(rock);
            out.write(kind);
            java.nio.ByteBuffer f = java.nio.ByteBuffer.allocate(baseOut.length * 4).order(java.nio.ByteOrder.LITTLE_ENDIAN);
            for (float v : baseOut) {
                f.putFloat(v);
            }
            out.write(f.array());
        }
    }

    /**
     * Aaron, 2026-12-08: chasms 30 to 45 blocks deep in most places, from the plateau top beside them to the floor;
     * at the edge of the plains they rise to the land round them as walkable paths in, never more than a block up at a
     * step.
     */
    @Test
    void chasmsAre30To45DeepWithPathsInAtTheRim() {
        RosharMap map = RosharMap.get();
        ShatteredPlains plains = new ShatteredPlains(1173L, map);
        java.util.Random random = new java.util.Random(7);
        int measured = 0, inRange = 0;
        double shallowest = Double.MAX_VALUE, deepest = 0;
        while (measured < 4000) {
            double a = random.nextDouble() * 2 * Math.PI, r = plains.radius() * Math.sqrt(random.nextDouble());
            double x = plains.centerX() + Math.cos(a) * r, z = plains.centerZ() + Math.sin(a) * r;
            ShatteredPlains.Sample s = plains.sample(x, z);
            if (s.core() || s.t() > 0.5 || s.fade() < 0.999) {
                continue;
            }
            double base = map.baseSurfaceAt(x, z);
            double depth = plains.top(s, x, z, base) - plains.surface(x, z, base);
            measured++;
            shallowest = Math.min(shallowest, depth);
            deepest = Math.max(deepest, depth);
            if (depth >= 30 && depth <= 45) {
                inRange++;
            }
        }
        double share = (double) inRange / measured;
        System.out.printf("chasm depth: %.0f%% of %d floors 30 to 45 deep (%.1f to %.1f)%n", share * 100, measured,
                shallowest, deepest);
        assertTrue(share > 0.85, "chasms 30 to 45 deep: " + share);
        // walk out along chasm floors through the rim: each block outward climbs at most one block
        int paths = 0;
        for (double a = 0; a < 2 * Math.PI && paths < 40; a += 0.004) {
            double r0 = plains.extent() - 260; // the rim's slope starts about here
            double x0 = plains.centerX() + Math.cos(a) * r0, z0 = plains.centerZ() + Math.sin(a) * r0;
            if (plains.sample(x0, z0).t() > 0.3) {
                continue;
            }
            double prev = Double.NaN;
            boolean inside = true;
            for (double r = r0; r < plains.extent() + 20 && inside; r += 1) {
                double x = plains.centerX() + Math.cos(a) * r, z = plains.centerZ() + Math.sin(a) * r;
                ShatteredPlains.Sample s = plains.sample(x, z);
                if (s.fade() > 0.02 && s.t() > 0.6) {
                    inside = false; // the crack turned away from this line
                    break;
                }
                double floor = Math.floor(plains.surface(x, z, map.baseSurfaceAt(x, z))); // the top block
                if (!Double.isNaN(prev)) {
                    assertTrue(floor - prev <= 1, "a step of " + (floor - prev) + " out of a chasm at r " + r);
                }
                prev = floor;
            }
            if (inside) {
                paths++;
            }
        }
        assertTrue(paths >= 5, "chasms followed out to the rim: " + paths);
    }

    @Test
    void everySeedShattersDifferently() throws Exception {
        Stats a = render(1173L);
        Stats b = render(-42L);
        int both = 0, either = 0;
        for (int i = 0; i < a.chasm().length; i++) {
            if (a.chasm()[i] || b.chasm()[i]) {
                either++;
                if (a.chasm()[i] && b.chasm()[i]) {
                    both++;
                }
            }
        }
        double overlap = (double) both / either;
        assertTrue(overlap < 0.5, "two seeds' chasms overlap " + overlap);
    }
}
