package com.porcupinestudios.stormlight.world;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.util.valueproviders.IntProvider;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.FeatureConfiguration;
import net.minecraft.world.level.levelgen.feature.stateproviders.BlockStateProvider;

/**
 * A Rosharan tree ({@code stormlight_archive:storm_tree}; docs/plans/roshar-regions/storm-trees.md): short, stubby and
 * built to take the highstorms. Aaron 2026-12-21: wood should come from very sturdy, stone-like plants that are short
 * and stubby. So: a squat trunk, two blocks thick at the foot where {@code girth} is 2, patched with stone crust; roots
 * that flare out over the ground and sink into the rock; a few thick limbs that reach out more than up, mostly to the
 * lee (west); and flat pads of leaves at their ends, shorn off on the windward (east) side. Every number comes from
 * the feature's JSON, so one feature grows every kind (markel, jella, mastwood, valaplume).
 */
public class StormTreeFeature extends Feature<StormTreeFeature.Config> {
    /** Roots: how many and how far they run over and into the ground. */
    public record Roots(IntProvider count, IntProvider length) {
        public static final Codec<Roots> CODEC = RecordCodecBuilder.create(i -> i.group(
                IntProvider.codec(0, 8).fieldOf("count").forGetter(Roots::count),
                IntProvider.codec(1, 6).fieldOf("length").forGetter(Roots::length)).apply(i, Roots::new));
    }

    /** Limbs: how many, how long, how often a step rises, the share aimed to the lee, how low on the trunk they start. */
    public record Limbs(IntProvider count, IntProvider length, float rise, float leeBias, float start) {
        public static final Codec<Limbs> CODEC = RecordCodecBuilder.create(i -> i.group(
                IntProvider.codec(0, 10).fieldOf("count").forGetter(Limbs::count),
                IntProvider.codec(1, 6).fieldOf("length").forGetter(Limbs::length),
                Codec.floatRange(0, 1).fieldOf("rise").forGetter(Limbs::rise),
                Codec.floatRange(0, 1).fieldOf("lee_bias").forGetter(Limbs::leeBias),
                Codec.floatRange(0, 1).fieldOf("start").forGetter(Limbs::start)).apply(i, Limbs::new));
    }

    /** Leaf pads: radius, how far west of the limb's end they sit, how far east of it they may reach, whether domed. */
    public record Pads(IntProvider radius, int leeShift, int windwardCut, boolean domed) {
        public static final Codec<Pads> CODEC = RecordCodecBuilder.create(i -> i.group(
                IntProvider.codec(0, 4).fieldOf("radius").forGetter(Pads::radius),
                Codec.intRange(0, 3).fieldOf("lee_shift").forGetter(Pads::leeShift),
                Codec.intRange(-1, 4).fieldOf("windward_cut").forGetter(Pads::windwardCut),
                Codec.BOOL.optionalFieldOf("domed", true).forGetter(Pads::domed)).apply(i, Pads::new));
    }

    public record Config(BlockState trunk, Optional<BlockState> crust, float crustChance, BlockStateProvider leaves,
                         IntProvider height, int girth, float lean, Roots roots, Limbs limbs, Pads pads)
            implements FeatureConfiguration {
        public static final Codec<Config> CODEC = RecordCodecBuilder.create(i -> i.group(
                BlockState.CODEC.fieldOf("trunk").forGetter(Config::trunk),
                BlockState.CODEC.optionalFieldOf("crust").forGetter(Config::crust),
                Codec.floatRange(0, 1).optionalFieldOf("crust_chance", 0f).forGetter(Config::crustChance),
                BlockStateProvider.CODEC.fieldOf("leaves").forGetter(Config::leaves),
                IntProvider.codec(1, 12).fieldOf("height").forGetter(Config::height),
                Codec.intRange(1, 2).optionalFieldOf("girth", 1).forGetter(Config::girth),
                Codec.floatRange(0, 1).optionalFieldOf("lean", 0f).forGetter(Config::lean),
                Roots.CODEC.fieldOf("roots").forGetter(Config::roots),
                Limbs.CODEC.fieldOf("limbs").forGetter(Config::limbs),
                Pads.CODEC.fieldOf("pads").forGetter(Config::pads)).apply(i, Config::new));
    }

    private static final int[][] LEE_DIRS = {{-1, 0}, {-1, -1}, {-1, 1}};
    private static final int[][] OTHER_DIRS = {{0, -1}, {0, 1}, {1, -1}, {1, 1}, {1, 0}};

    public StormTreeFeature() {
        super(Config.CODEC);
    }

    @Override
    public boolean place(FeaturePlaceContext<Config> ctx) {
        WorldGenLevel level = ctx.level();
        RandomSource r = ctx.random();
        Config c = ctx.config();
        BlockPos base = ctx.origin();
        // in air, or standing in shallow water (Rira's sinkwood in its flooded hollows)
        boolean open = level.isEmptyBlock(base) || level.getBlockState(base).is(net.minecraft.world.level.block.Blocks.WATER);
        if (!open || !level.getBlockState(base.below()).isFaceSturdy(level, base.below(), Direction.UP)) {
            return false;
        }
        int height = c.height().sample(r);
        // the trunk: two thick at the foot (the lower half) where girth is 2, stepping west now and then
        BlockPos.MutableBlockPos at = base.mutable();
        BlockPos[] column = new BlockPos[height];
        for (int y = 0; y < height; y++) {
            column[y] = at.immutable();
            log(level, r, c, at, Direction.Axis.Y);
            if (c.girth() == 2 && y < (height + 1) / 2) {
                log(level, r, c, at.west(), Direction.Axis.Y);
                log(level, r, c, at.north(), Direction.Axis.Y);
                log(level, r, c, at.west().north(), Direction.Axis.Y);
            }
            if (y > 0 && y < height - 1 && r.nextFloat() < c.lean()) {
                at.move(Direction.WEST);
                log(level, r, c, at, Direction.Axis.X);
            }
            at.move(Direction.UP);
        }
        roots(level, r, c, base);
        // limbs out of the upper trunk, thick and short, and a pad on each; one on the crown
        int limbs = c.limbs().count().sample(r);
        int from = Math.min(height - 1, Math.max(1, Math.round(height * c.limbs().start())));
        for (int i = 0; i < limbs; i++) {
            BlockPos p = column[from + (height - from <= 1 ? 0 : r.nextInt(height - from))];
            int[] d = r.nextFloat() < c.limbs().leeBias() ? LEE_DIRS[r.nextInt(LEE_DIRS.length)]
                    : OTHER_DIRS[r.nextInt(OTHER_DIRS.length)];
            int len = c.limbs().length().sample(r);
            for (int s = 0; s < len; s++) {
                p = p.offset(d[0], 0, d[1]);
                if (s == 0 || r.nextFloat() < c.limbs().rise()) {      // out of the trunk on a slant
                    log(level, r, c, p, d[0] != 0 ? Direction.Axis.X : Direction.Axis.Z);
                    p = p.above();
                }
                log(level, r, c, p, d[0] != 0 ? Direction.Axis.X : Direction.Axis.Z);
            }
            pad(level, r, c, p);
        }
        pad(level, r, c, column[height - 1]);
        return true;
    }

    /** Roots run out over the ground a block or two, then dive into the rock and grip it. */
    private static void roots(WorldGenLevel level, RandomSource r, Config c, BlockPos base) {
        int n = c.roots().count().sample(r);
        Direction[] dirs = {Direction.NORTH, Direction.SOUTH, Direction.EAST, Direction.WEST};
        for (int i = 0; i < n; i++) {
            Direction d = dirs[r.nextInt(4)];
            BlockPos start = c.girth() == 2 && (d == Direction.WEST || d == Direction.NORTH) ? base.relative(d) : base;
            int len = c.roots().length().sample(r);
            BlockPos p = start;
            for (int s = 1; s <= len; s++) {
                p = p.relative(d);
                if (s > 1 && r.nextFloat() < 0.3f) {
                    p = p.relative(r.nextBoolean() ? d.getClockWise() : d.getCounterClockWise());   // roots wander
                }
                BlockPos at = s == 1 ? p : p.below(s >= len ? 2 : 1);
                if (s == 1 && !level.getBlockState(p.below()).isFaceSturdy(level, p.below(), Direction.UP)) {
                    break;
                }
                if (s == 1 || level.getBlockState(at).isSolidRender(level, at)) {
                    place(level, at, axis(c.trunk(), d.getAxis()), s > 1);
                }
            }
        }
    }

    /** A flat pad of leaves (a smaller layer over it if domed), set to the lee and cut back on the windward side. */
    private static void pad(WorldGenLevel level, RandomSource r, Config c, BlockPos end) {
        int rad = c.pads().radius().sample(r);
        BlockPos centre = end.above().west(c.pads().leeShift());
        for (int layer = 0; layer <= (c.pads().domed() ? 1 : 0); layer++) {
            int lr = rad - layer;
            if (lr < 0) {
                break;
            }
            for (int dx = -lr; dx <= lr; dx++) {
                for (int dz = -lr; dz <= lr; dz++) {
                    if (dx * dx + dz * dz > lr * lr + lr || (c.pads().windwardCut() >= 0 && dx + c.pads().leeShift() > c.pads().windwardCut())) {
                        continue;
                    }
                    if (lr > 0 && Math.abs(dx) == lr && Math.abs(dz) == lr) {
                        continue;
                    }
                    BlockPos p = centre.offset(dx, layer, dz);
                    BlockState leaf = c.leaves().getState(r, p);
                    if (leaf.hasProperty(BlockStateProperties.PERSISTENT)) {
                        leaf = leaf.setValue(BlockStateProperties.PERSISTENT, true);
                    }
                    place(level, p, leaf, false);
                }
            }
        }
        if (rad == 0) {
            BlockState leaf = c.leaves().getState(r, centre);
            place(level, centre, leaf.hasProperty(BlockStateProperties.PERSISTENT)
                    ? leaf.setValue(BlockStateProperties.PERSISTENT, true) : leaf, false);
        }
    }

    private static void log(WorldGenLevel level, RandomSource r, Config c, BlockPos p, Direction.Axis axis) {
        BlockState s = c.crust().isPresent() && r.nextFloat() < c.crustChance() ? c.crust().get() : axis(c.trunk(), axis);
        place(level, p, s, false);
    }

    private static void place(WorldGenLevel level, BlockPos p, BlockState s, boolean intoRock) {
        BlockState here = level.getBlockState(p);
        if (intoRock || here.isAir() || here.canBeReplaced() || here.is(net.minecraft.tags.BlockTags.LEAVES)) {
            level.setBlock(p, s, 2);
        }
    }

    private static BlockState axis(BlockState s, Direction.Axis a) {
        return s.hasProperty(RotatedPillarBlock.AXIS) ? s.setValue(RotatedPillarBlock.AXIS, a) : s;
    }
}
