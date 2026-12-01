package com.porcupinestudios.lotrport.world.feature;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.FeatureConfiguration;

/**
 * Feature {@code lotr_port:land_form}: small natural shapes that give a land its character (no buildings; docs/plans/
 * atmosphere-and-terrain.md), one {@code form} per configured feature:
 * <ul>
 * <li>{@code mound}: a grassy barrow mound on the Barrow-downs, radius {@code min..max}, now and then a standing stone
 * on its crown;</li>
 * <li>{@code stone_ring}: seven to eleven standing stones in a ring;</li>
 * <li>{@code cairn}: a pile of stones on a hilltop (only where the ground falls away all round), a waymark;</li>
 * <li>{@code vent}: a fuming vent on Gorgoroth, a small crater rimmed with {@code main} round {@code accent} (magma),
 * which the client's steam sensor finds.</li>
 * </ul>
 * Each stands only on fairly level natural ground and never on water.
 */
public final class LandFormFeature extends Feature<LandFormFeature.Config> {
    public record Config(String form, BlockState main, BlockState top, BlockState accent, int min, int max)
            implements FeatureConfiguration {
        public static final Codec<Config> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.STRING.fieldOf("form").forGetter(Config::form),
                BlockState.CODEC.fieldOf("main").forGetter(Config::main),
                BlockState.CODEC.optionalFieldOf("top", Blocks.GRASS_BLOCK.defaultBlockState()).forGetter(Config::top),
                BlockState.CODEC.optionalFieldOf("accent", Blocks.MOSSY_COBBLESTONE.defaultBlockState())
                        .forGetter(Config::accent),
                Codec.INT.optionalFieldOf("min", 4).forGetter(Config::min),
                Codec.INT.optionalFieldOf("max", 8).forGetter(Config::max)).apply(i, Config::new));
    }

    public LandFormFeature() {
        super(Config.CODEC);
    }

    private static int ground(WorldGenLevel level, int x, int z) {
        return level.getHeight(Heightmap.Types.OCEAN_FLOOR_WG, x, z) - 1;
    }

    private static boolean dry(WorldGenLevel level, int x, int z) {
        return level.getHeight(Heightmap.Types.OCEAN_FLOOR_WG, x, z) == level.getHeight(Heightmap.Types.WORLD_SURFACE_WG,
                x, z) || level.getFluidState(new BlockPos(x, ground(level, x, z) + 1, z)).isEmpty();
    }

    /** Whether the ground within r of a column is within {@code step} blocks of its own, and dry. */
    private static boolean level(WorldGenLevel level, BlockPos o, int r, int step) {
        int g = ground(level, o.getX(), o.getZ());
        for (int[] d : new int[][] { { r, 0 }, { -r, 0 }, { 0, r }, { 0, -r }, { 0, 0 } }) {
            int x = o.getX() + d[0];
            int z = o.getZ() + d[1];
            if (Math.abs(ground(level, x, z) - g) > step || !dry(level, x, z)) {
                return false;
            }
        }
        return true;
    }

    @Override
    public boolean place(FeaturePlaceContext<Config> context) {
        WorldGenLevel level = context.level();
        Config c = context.config();
        RandomSource random = context.random();
        BlockPos o = context.origin();
        int size = c.min() + random.nextInt(Math.max(1, c.max() - c.min() + 1));
        return switch (c.form()) {
            case "mound" -> mound(level, c, random, o, size);
            case "stone_ring" -> ring(level, c, random, o, size);
            case "cairn" -> cairn(level, c, random, o);
            case "vent" -> vent(level, c, random, o, size);
            default -> false;
        };
    }

    private boolean mound(WorldGenLevel level, Config c, RandomSource random, BlockPos o, int r) {
        if (!level(level, o, r, 3)) {
            return false;
        }
        double h = r * (0.5 + 0.2 * random.nextDouble());
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        int crown = ground(level, o.getX(), o.getZ());
        for (int dx = -r; dx <= r; dx++) {
            for (int dz = -r; dz <= r; dz++) {
                double d = Math.sqrt(dx * dx + dz * dz) / r;
                if (d > 1) {
                    continue;
                }
                int x = o.getX() + dx;
                int z = o.getZ() + dz;
                int g = ground(level, x, z);
                int up = (int) Math.round(h * Math.pow(1 - d * d, 0.7));
                for (int y = 1; y <= up; y++) {
                    level.setBlock(p.set(x, g + y, z), y == up ? c.top() : c.main(), 2);
                }
                if (up > 0) {
                    level.setBlock(p.set(x, g, z), c.main(), 2);
                    BlockState above = level.getBlockState(p.set(x, g + up + 1, z));
                    if (!above.isAir() && above.canBeReplaced()) {
                        level.setBlock(p, Blocks.AIR.defaultBlockState(), 2);
                    }
                }
                if (dx == 0 && dz == 0) {
                    crown = g + up;
                }
            }
        }
        if (random.nextInt(4) == 0) { // a standing stone on the crown
            for (int y = 1; y <= 2 + random.nextInt(2); y++) {
                level.setBlock(p.set(o.getX(), crown + y, o.getZ()), c.accent(), 2);
            }
        }
        return true;
    }

    private boolean ring(WorldGenLevel level, Config c, RandomSource random, BlockPos o, int r) {
        if (!level(level, o, r, 2)) {
            return false;
        }
        int n = 7 + random.nextInt(5);
        double turn = random.nextDouble() * Math.PI * 2;
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int i = 0; i < n; i++) {
            if (random.nextInt(9) == 0) {
                continue; // one fallen or taken
            }
            double a = turn + i * Math.PI * 2 / n;
            int x = o.getX() + (int) Math.round(Math.cos(a) * r);
            int z = o.getZ() + (int) Math.round(Math.sin(a) * r);
            int g = ground(level, x, z);
            int tall = 2 + random.nextInt(3);
            for (int y = 1; y <= tall; y++) {
                level.setBlock(p.set(x, g + y, z), random.nextInt(3) == 0 ? c.accent() : c.main(), 2);
            }
        }
        return true;
    }

    private boolean cairn(WorldGenLevel level, Config c, RandomSource random, BlockPos o) {
        int g = ground(level, o.getX(), o.getZ());
        if (!dry(level, o.getX(), o.getZ())) {
            return false;
        }
        for (int k = 0; k < 8; k++) { // a hilltop: the ground falls away all round
            double a = k * Math.PI / 4;
            if (ground(level, o.getX() + (int) Math.round(Math.cos(a) * 10),
                    o.getZ() + (int) Math.round(Math.sin(a) * 10)) > g - 2) {
                return false;
            }
        }
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                if (Math.abs(dx) + Math.abs(dz) == 2 && random.nextBoolean()) {
                    continue;
                }
                int y = ground(level, o.getX() + dx, o.getZ() + dz) + 1;
                level.setBlock(p.set(o.getX() + dx, y, o.getZ() + dz), random.nextInt(3) == 0 ? c.accent() : c.main(),
                        2);
            }
        }
        int tall = 1 + random.nextInt(2);
        for (int y = 2; y <= 1 + tall; y++) {
            level.setBlock(p.set(o.getX(), g + y, o.getZ()), c.main(), 2);
        }
        level.setBlock(p.set(o.getX(), g + 2 + tall, o.getZ()), c.accent(), 2);
        return true;
    }

    private boolean vent(WorldGenLevel level, Config c, RandomSource random, BlockPos o, int r) {
        if (!level(level, o, r + 1, 3)) {
            return false;
        }
        int g = ground(level, o.getX(), o.getZ());
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int dx = -r - 1; dx <= r + 1; dx++) {
            for (int dz = -r - 1; dz <= r + 1; dz++) {
                double d = Math.sqrt(dx * dx + dz * dz);
                int x = o.getX() + dx;
                int z = o.getZ() + dz;
                if (d <= r - 0.5) { // the throat: dug down, magma at the bottom
                    int depth = d < 1.2 ? 2 : 1;
                    for (int y = g - depth + 1; y <= g + 1; y++) {
                        level.setBlock(p.set(x, y, z), Blocks.AIR.defaultBlockState(), 2);
                    }
                    level.setBlock(p.set(x, g - depth, z), d < 1.5 || random.nextInt(3) == 0 ? c.accent() : c.main(),
                            2);
                } else if (d <= r + 1.2) { // the rim
                    int gg = ground(level, x, z);
                    level.setBlock(p.set(x, gg + 1, z), c.main(), 2);
                    if (random.nextInt(3) == 0) {
                        level.setBlock(p.set(x, gg + 2, z), c.main(), 2);
                    }
                }
            }
        }
        return true;
    }

    /** Whether a block is the land's own surface (for tests and tools). */
    static boolean natural(BlockState s) {
        return s.is(BlockTags.DIRT) || s.is(BlockTags.BASE_STONE_OVERWORLD) || s.is(BlockTags.SAND);
    }
}
