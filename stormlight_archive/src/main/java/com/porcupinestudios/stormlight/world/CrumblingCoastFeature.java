package com.porcupinestudios.stormlight.world;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.FeatureConfiguration;

/**
 * Natanatan's crumbling east coast ({@code stormlight_archive:crumbling_coast}; docs/plans/roshar-regions/natanatan.md).
 * Canon (Fandom: Highstorm): the storms are fiercest in the east, and their winds leave crumbling cliffs and jagged
 * rock there. The land stays flat, so ours is what the storms leave of a coast that faces them: where the sea lies to the
 * {@code storm_side} of the spot (or on any side, with {@code any_side}), jagged rock stacks stand in the shallows, banded and notched where the waves bit them,
 * a broken shelf of fallen slabs runs along the waterline, and loose rubble is strewn on the shore behind it.
 */
public class CrumblingCoastFeature extends Feature<CrumblingCoastFeature.Config> {
    public record Config(BlockState stack, BlockState band, BlockState rubble, Direction stormSide, int shoreReach,
            int minStacks, int maxStacks, int minHeight, int maxHeight, int spread, float notchChance, int rubbleTries, boolean anySide)
            implements FeatureConfiguration {
        public static final Codec<Config> CODEC = RecordCodecBuilder.create(i -> i.group(
                BlockState.CODEC.fieldOf("stack").forGetter(Config::stack),
                BlockState.CODEC.fieldOf("band").forGetter(Config::band),
                BlockState.CODEC.fieldOf("rubble").forGetter(Config::rubble),
                Direction.CODEC.fieldOf("storm_side").forGetter(Config::stormSide),
                Codec.intRange(3, 14).fieldOf("shore_reach").forGetter(Config::shoreReach),
                Codec.intRange(0, 6).fieldOf("min_stacks").forGetter(Config::minStacks),
                Codec.intRange(0, 6).fieldOf("max_stacks").forGetter(Config::maxStacks),
                Codec.intRange(2, 20).fieldOf("min_height").forGetter(Config::minHeight),
                Codec.intRange(2, 20).fieldOf("max_height").forGetter(Config::maxHeight),
                Codec.intRange(1, 12).fieldOf("spread").forGetter(Config::spread),
                Codec.floatRange(0, 1).fieldOf("notch_chance").forGetter(Config::notchChance),
                Codec.intRange(0, 64).fieldOf("rubble_tries").forGetter(Config::rubbleTries),
                Codec.BOOL.optionalFieldOf("any_side", false).forGetter(Config::anySide)).apply(i, Config::new));
    }

    public CrumblingCoastFeature() {
        super(Config.CODEC);
    }

    @Override
    public boolean place(FeaturePlaceContext<Config> ctx) {
        WorldGenLevel level = ctx.level();
        RandomSource r = ctx.random();
        Config c = ctx.config();
        BlockPos o = ctx.origin();
        BlockPos base = new BlockPos(o.getX(), FeatureSurface.height(level, o.getX(), o.getZ()), o.getZ());
        if (wet(level, base.below())) {
            return false;
        }
        Direction sea = c.stormSide();
        int shore = -1;                                   // how far seaward the water starts
        for (Direction dir : c.anySide() ? Direction.Plane.HORIZONTAL.stream().toList() : java.util.List.of(sea)) {
            for (int d = 1; d <= c.shoreReach(); d++) {      // any_side: the nearest sea in the four directions
                if (wet(level, base.relative(dir, d).below())) {
                    if (shore < 0 || d < shore) {
                        shore = d;
                        sea = dir;
                    }
                    break;
                }
            }
        }
        if (shore < 0) {
            return false;
        }
        Direction side = sea.getClockWise();
        int waterY = base.getY() - 1;
        // the broken shelf: fallen slabs along the waterline, tilted out of the water in steps
        for (int b = -c.spread() - 2; b <= c.spread() + 2; b++) {
            if (r.nextFloat() < 0.35f) {
                continue;
            }
            int a = shore + r.nextInt(2);
            BlockPos p = base.relative(sea, a).relative(side, b);
            BlockPos floor = floor(level, p);
            int top = waterY + (r.nextFloat() < 0.4f ? 1 : 0);
            for (BlockPos q = floor; q.getY() <= top; q = q.above()) {
                put(level, o, q, r.nextFloat() < 0.3f ? c.band() : c.stack());
            }
        }
        // the stacks: jagged towers in the shallows, banded every few blocks, notched by the waves near the water
        int stacks = c.minStacks() + r.nextInt(Math.max(1, c.maxStacks() - c.minStacks() + 1));
        for (int s = 0; s < stacks; s++) {
            int a = shore + 2 + r.nextInt(Math.max(1, 21 - shore - 2 - 2));
            a = Math.min(a, 20);
            int b = r.nextInt(c.spread() * 2 + 1) - c.spread();
            BlockPos foot = base.relative(sea, a).relative(side, b);
            int cx = (o.getX() & ~15) + 8, cz = (o.getZ() & ~15) + 8;
            if (Math.abs(foot.getX() - cx) > 19 || Math.abs(foot.getZ() - cz) > 19) {
                continue;                                 // keep whole stacks inside what this chunk may touch
            }
            if (!wet(level, new BlockPos(foot.getX(), waterY, foot.getZ()))) {
                continue;
            }
            BlockPos floor = floor(level, foot);
            int height = c.minHeight() + r.nextInt(Math.max(1, c.maxHeight() - c.minHeight() + 1));
            int topY = waterY + height;
            double radius = 1.2 + r.nextFloat() * 1.3;
            int bandEvery = 3 + r.nextInt(2);
            for (int y = floor.getY(); y <= topY; y++) {
                double up = Math.max(0, (y - waterY) / (double) height);
                double rr = radius * (1 - 0.6 * up) + (y <= waterY + 1 ? 0.4 : 0);
                int ri = (int) Math.ceil(rr);
                for (int dx = -ri; dx <= ri; dx++) {
                    for (int dz = -ri; dz <= ri; dz++) {
                        double d = Math.sqrt(dx * dx + dz * dz) + r.nextFloat() * 0.6;
                        if (d > rr + 0.3) {
                            continue;
                        }
                        boolean edge = d > rr - 0.8;
                        if (edge && y >= waterY && y <= waterY + 2 && r.nextFloat() < c.notchChance()) {
                            continue;                     // where the waves bite
                        }
                        if (edge && y > topY - 2 && r.nextFloat() < 0.5f) {
                            continue;                     // the jagged crown
                        }
                        BlockState st = Math.floorMod(y, bandEvery) == 0 ? c.band() : c.stack();
                        put(level, o, new BlockPos(foot.getX() + dx, y, foot.getZ() + dz), st);
                    }
                }
            }
        }
        // rubble thrown up on the shore behind
        for (int t = 0; t < c.rubbleTries(); t++) {
            int a = shore - 1 - r.nextInt(Math.max(1, Math.min(6, shore + 4)));
            int b = r.nextInt(c.spread() * 2 + 5) - c.spread() - 2;
            BlockPos p = base.relative(sea, a).relative(side, b);
            BlockPos g = new BlockPos(p.getX(), FeatureSurface.height(level, p.getX(), p.getZ()), p.getZ());
            if (wet(level, g.below()) || !level.getBlockState(g).canBeReplaced()) {
                continue;
            }
            put(level, o, g, c.rubble());
            if (r.nextFloat() < 0.25f && level.getBlockState(g.above()).canBeReplaced()) {
                put(level, o, g.above(), c.rubble());
            }
        }
        return true;
    }

    /** Sets a block unless it lies too far from the chunk being decorated (worldgen may only reach its neighbours). */
    private static void put(WorldGenLevel level, BlockPos origin, BlockPos p, BlockState st) {
        int cx = (origin.getX() & ~15) + 8, cz = (origin.getZ() & ~15) + 8;
        if (Math.abs(p.getX() - cx) <= 22 && Math.abs(p.getZ() - cz) <= 22) {
            level.setBlock(p, st, 2);
        }
    }

    private static boolean wet(WorldGenLevel level, BlockPos p) {
        return level.getFluidState(p).is(FluidTags.WATER);
    }

    /** The lowest water block over the sea floor below a spot. */
    private static BlockPos floor(WorldGenLevel level, BlockPos p) {
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos(p.getX(), FeatureSurface.height(level, p.getX(), p.getZ()) - 1, p.getZ());
        while (m.getY() > level.getMinBuildHeight() + 1 && wet(level, m.below())) {
            m.move(0, -1, 0);
        }
        return m.immutable();
    }
}
