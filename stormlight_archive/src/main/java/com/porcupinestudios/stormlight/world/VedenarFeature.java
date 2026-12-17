package com.porcupinestudios.stormlight.world;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.FeatureConfiguration;

/**
 * Vedenar, the burned capital of Jah Keved ({@code stormlight_archive:vedenar}; docs/plans/roshar-regions/jahkeved.md).
 * Canon (Words of Radiance Interlude 14; Fandom: Vedenar): on the southern coast over the Tarat Sea; the city had huge
 * terraced formations like plates or shelves of shalebark; in the war of succession every highprince converged on it, it
 * caught fire and was mostly destroyed: now black, its buildings and palace gone, a heap of rubble and ash. Ours: rounded
 * stone plates stacked in terraces of a few heights (the land stays flat: a plate is at most a few blocks up), the
 * biggest and highest in the middle for the palace; on the plates the stumps of blackened houses in their outlines,
 * rubble, ash and charred beams, a little of the old pale stone still showing through the soot. Like Yeddaw, every column
 * is worked out from its place, so each chunk builds its own part.
 */
public class VedenarFeature extends Feature<VedenarFeature.Config> {
    public record Config(int x, int z, int radius, int plates, int step, BlockState plate, BlockState sooted,
                         BlockState wall, BlockState rubble, BlockState ash, BlockState beam)
            implements FeatureConfiguration {
        public static final Codec<Config> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.INT.fieldOf("x").forGetter(Config::x),
                Codec.INT.fieldOf("z").forGetter(Config::z),
                Codec.intRange(40, 400).fieldOf("radius").forGetter(Config::radius),
                Codec.intRange(1, 60).fieldOf("plates").forGetter(Config::plates),
                Codec.intRange(1, 4).fieldOf("step").forGetter(Config::step),
                BlockState.CODEC.fieldOf("plate").forGetter(Config::plate),
                BlockState.CODEC.fieldOf("sooted").forGetter(Config::sooted),
                BlockState.CODEC.fieldOf("wall").forGetter(Config::wall),
                BlockState.CODEC.fieldOf("rubble").forGetter(Config::rubble),
                BlockState.CODEC.fieldOf("ash").forGetter(Config::ash),
                BlockState.CODEC.fieldOf("beam").forGetter(Config::beam)).apply(i, Config::new));
    }

    /** A terrace plate: an ellipse at a height (in steps). */
    public record Plate(double x, double z, double rx, double rz, double angle, int level) {
        boolean contains(double px, double pz, double grow) {
            double dx = px - x, dz = pz - z, c = Math.cos(angle), s = Math.sin(angle);
            double u = (dx * c + dz * s) / (rx + grow), v = (-dx * s + dz * c) / (rz + grow);
            return u * u + v * v <= 1;
        }
    }

    private static final int HOUSE = 9;

    public VedenarFeature() {
        super(Config.CODEC);
    }

    /** The city's plates (pure): the palace plate in the middle, the rest scattered round it, lower outward. */
    public static List<Plate> plates(Config c) {
        List<Plate> out = new ArrayList<>();
        out.add(new Plate(c.x(), c.z(), c.radius() * 0.22, c.radius() * 0.18, 0.3, 4));
        for (int i = 0; i < c.plates(); i++) {
            double a = hash(i, 1) * Mth.TWO_PI, r = c.radius() * (0.2 + 0.6 * Math.sqrt(hash(i, 2)));
            double size = c.radius() * (0.08 + 0.12 * hash(i, 3));
            int level = Math.max(1, 3 - (int) (3 * r / c.radius()) + (hash(i, 4) < 0.3 ? 1 : 0));
            out.add(new Plate(c.x() + Math.cos(a) * r, c.z() + Math.sin(a) * r, size, size * (0.55 + 0.4 * hash(i, 5)),
                    hash(i, 6) * Math.PI, level));
        }
        return out;
    }

    /** How many steps up the terrace is at this column: 0 off every plate (pure). */
    public static int level(List<Plate> plates, double x, double z) {
        int best = 0;
        for (Plate p : plates) {
            if (p.level() > best && p.contains(x, z, 0)) {
                best = p.level();
            }
        }
        return best;
    }

    /** What stands on a terrace column: 0 open, 1 a house's burned wall stump, 2 inside a house (pure). */
    public static int house(Config c, List<Plate> plates, int x, int z) {
        int u = x - c.x(), v = z - c.z();
        int cellX = Math.floorDiv(u, HOUSE + 3), cellZ = Math.floorDiv(v, HOUSE + 3);
        long key = cellX * 73428767L + cellZ * 91283467L;
        if (hash(key, 7) > 0.55) {
            return 0;
        }
        int w = 5 + (int) (hash(key, 8) * (HOUSE - 4)), d = 5 + (int) (hash(key, 9) * (HOUSE - 4));
        int ox = cellX * (HOUSE + 3) + 1, oz = cellZ * (HOUSE + 3) + 1;
        int lx = u - ox, lz = v - oz;
        if (lx < 0 || lz < 0 || lx >= w || lz >= d) {
            return 0;
        }
        // the house stands on one terrace: all four corners at the same level
        int lvl = level(plates, c.x() + ox, c.z() + oz);
        if (lvl == 0 || level(plates, c.x() + ox + w - 1, c.z() + oz) != lvl
                || level(plates, c.x() + ox, c.z() + oz + d - 1) != lvl || level(plates, c.x() + ox + w - 1, c.z() + oz + d - 1) != lvl) {
            return 0;
        }
        return lx == 0 || lz == 0 || lx == w - 1 || lz == d - 1 ? 1 : 2;
    }

    @Override
    public boolean place(FeaturePlaceContext<Config> ctx) {
        WorldGenLevel level = ctx.level();
        Config c = ctx.config();
        int x0 = (ctx.origin().getX() >> 4) << 4, z0 = (ctx.origin().getZ() >> 4) << 4;
        List<Plate> plates = plates(c);
        List<Plate> near = new ArrayList<>();
        for (Plate p : plates) {
            if (Math.abs(p.x() - (x0 + 8)) < Math.max(p.rx(), p.rz()) + 12 && Math.abs(p.z() - (z0 + 8)) < Math.max(p.rx(), p.rz()) + 12) {
                near.add(p);
            }
        }
        if (near.isEmpty()) {
            return false;
        }
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
        boolean any = false;
        for (int x = x0; x < x0 + 16; x++) {
            for (int z = z0; z < z0 + 16; z++) {
                int lvl = level(near, x, z);
                if (lvl == 0) {
                    continue;
                }
                int ground = FeatureSurface.height(level, x, z);
                if (!level.getBlockState(m.set(x, ground - 1, z)).isSolid()) {
                    continue;                                   // over the water: the city stops at the shore
                }
                any = true;
                int top = ground - 1 + lvl * c.step();
                long h = x * 3129871L ^ z * 116129781L;
                // the plate: its edge a shade back on each lower step, so the stack reads as shelves
                for (int y = ground; y <= top; y++) {
                    int stepsUp = (y - ground) / c.step() + 1;
                    boolean shelf = level(near, x, z) >= stepsUp;
                    if (shelf) {
                        level.setBlock(m.set(x, y, z), soot(x, y, z) ? c.sooted() : c.plate(), 2);
                    }
                }
                for (int y = top + 1; y <= top + 6; y++) {
                    level.setBlock(m.set(x, y, z), Blocks.AIR.defaultBlockState(), 2);
                }
                int kind = house(c, near, x, z);
                if (kind == 1) {                                // a burned wall stump, broken to an uneven height
                    int stump = 1 + (int) (hash(h, 11) * 3.2);
                    for (int y = top + 1; y <= top + stump; y++) {
                        level.setBlock(m.set(x, y, z), c.wall(), 2);
                    }
                } else {
                    double r = hash(h, 12);
                    if (r < (kind == 2 ? 0.2 : 0.04)) {
                        level.setBlock(m.set(x, top + 1, z), c.ash(), 2);
                    } else if (r < (kind == 2 ? 0.3 : 0.06)) {
                        level.setBlock(m.set(x, top + 1, z), c.rubble(), 2);
                    } else if (kind == 2 && r < 0.36) {        // a fallen roof beam, charred
                        level.setBlock(m.set(x, top + 1, z), c.beam(), 2);
                    }
                }
            }
        }
        return any;
    }

    /**
     * Whether the soot covers this block: in broad patches (smooth noise on a six-block grid), so the old pale stone
     * shows through in streaks and patches rather than speckles; the soot lies thicker higher up, where the fire ran.
     */
    static boolean soot(int x, int y, int z) {
        double fx = x / 6.0, fz = z / 6.0;
        int ix = (int) Math.floor(fx), iz = (int) Math.floor(fz);
        double tx = fx - ix, tz = fz - iz;
        tx = tx * tx * (3 - 2 * tx);
        tz = tz * tz * (3 - 2 * tz);
        double a = hash(ix * 4813L + iz * 9127L, 13), b = hash((ix + 1) * 4813L + iz * 9127L, 13);
        double cc = hash(ix * 4813L + (iz + 1) * 9127L, 13), d = hash((ix + 1) * 4813L + (iz + 1) * 9127L, 13);
        double n = Mth.lerp(tz, Mth.lerp(tx, a, b), Mth.lerp(tx, cc, d));
        return n + 0.08 * hash(x * 31L + y * 7L + z * 131L, 14) > 0.38 - 0.02 * Math.floorMod(y, 8);
    }

    /** A steady 0-1 value for a number and a salt. */
    private static double hash(long n, int salt) {
        long h = n * 0x9E3779B97F4A7C15L + salt * 0xC2B2AE3D27D4EB4FL;
        h ^= h >>> 31;
        h *= 0xBF58476D1CE4E5B9L;
        h ^= h >>> 29;
        return (h >>> 11) * 0x1.0p-53;
    }
}
