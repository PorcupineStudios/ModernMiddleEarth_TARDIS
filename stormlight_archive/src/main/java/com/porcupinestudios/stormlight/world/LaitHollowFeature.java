package com.porcupinestudios.stormlight.world;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.MultifaceBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.FeatureConfiguration;

/**
 * A real lait ({@code stormlight_archive:lait_hollow}; docs/plans/roshar-regions/frostlands.md). Canon (TWoK 3; WoR 17,
 * 30): a lait is a place sheltered from the highstorms by a rock outcrop, and abundant with life; Kharbranth sits in one,
 * and Shallan sketches a lait's plants and small creatures. Ours: a crescent of shale, high in its middle, curving round
 * the east like a cupped hand against the storms, rime on its storm face; in its lee a hollow a block or two below the
 * land, thick with colourful growth round a small pool; and now and then a hamlet's hut or two in the shelter, doors west.
 */
public class LaitHollowFeature extends Feature<LaitHollowFeature.Config> {
    public record Config(BlockState rock, BlockState rime, List<BlockState> plants, BlockState hut, BlockState roof,
                         int hamletOneIn) implements FeatureConfiguration {
        public static final Codec<Config> CODEC = RecordCodecBuilder.create(i -> i.group(
                BlockState.CODEC.fieldOf("rock").forGetter(Config::rock),
                BlockState.CODEC.fieldOf("rime").forGetter(Config::rime),
                BlockState.CODEC.listOf().fieldOf("plants").forGetter(Config::plants),
                BlockState.CODEC.fieldOf("hut").forGetter(Config::hut),
                BlockState.CODEC.fieldOf("roof").forGetter(Config::roof),
                Codec.intRange(1, 100).fieldOf("hamlet_one_in").forGetter(Config::hamletOneIn)).apply(i, Config::new));
    }

    private static final int ARC = 11, HOLLOW = 8;

    public LaitHollowFeature() {
        super(Config.CODEC);
    }

    @Override
    public boolean place(FeaturePlaceContext<Config> ctx) {
        WorldGenLevel level = ctx.level();
        RandomSource r = ctx.random();
        Config c = ctx.config();
        int cx = (ctx.origin().getX() >> 4) * 16 + 8, cz = (ctx.origin().getZ() >> 4) * 16 + 8;
        if (Shore.water(level, cx, cz)) {
            return false;
        }
        int base = Shore.ground(level, cx, cz).getY();
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
        int arcHigh = 5 + r.nextInt(3);
        // the crescent: a band two to three thick at radius ARC, from north round through east to south
        for (int dx = -ARC - 3; dx <= ARC + 3; dx++) {
            for (int dz = -ARC - 3; dz <= ARC + 3; dz++) {
                double d = Math.sqrt(dx * dx + dz * dz), a = Math.atan2(dz, dx);   // a = 0 due east
                double span = Math.abs(a);
                if (span > Math.PI * 0.62 || Math.abs(d - ARC) > 1.6 - span * 0.4) {
                    continue;
                }
                int h = Math.max(1, (int) Math.round(arcHigh * Math.cos(span * 0.8) - Math.abs(d - ARC) - r.nextInt(2)));
                int x = cx + dx, z = cz + dz;
                int g = Shore.ground(level, x, z).getY();
                for (int y = g - 2; y < base + h; y++) {
                    level.setBlock(m.set(x, y, z), c.rock(), 2);
                }
                // rime on the storm (east) face
                BlockPos face = new BlockPos(x + 1, base + h - 1 - r.nextInt(Math.max(1, h)), z);
                if (dx > 0 && level.getBlockState(face).isAir() && c.rime().getBlock() instanceof MultifaceBlock) {
                    level.setBlock(face, c.rime().setValue(MultifaceBlock.getFaceProperty(Direction.WEST), true), 2);
                }
            }
        }
        // the hollow in the lee: an ellipse west of the arc's middle, sunk one block, two in its heart, a pool at the very
        // bottom; plants over most of its floor
        int hx = cx - 1, hz = cz;
        for (int dx = -HOLLOW; dx <= HOLLOW / 2 + 2; dx++) {
            for (int dz = -HOLLOW; dz <= HOLLOW; dz++) {
                double e = Mth.square(dx / (double) HOLLOW) + Mth.square(dz / (double) HOLLOW);
                if (e > 1) {
                    continue;
                }
                int x = hx + dx, z = hz + dz;
                if (level.getBlockState(m.set(x, base + 1, z)).is(c.rock().getBlock())) {
                    continue;                                   // the crescent itself
                }
                // one level floor across the hollow (a clean bowl, whatever the ground did), its heart a block deeper
                int floor = base - (e < 0.3 ? 2 : 1);
                for (int y = floor; y < base + 3; y++) {
                    level.setBlock(m.set(x, y, z), Blocks.AIR.defaultBlockState(), 2);
                }
                if (!level.getBlockState(m.set(x, floor - 1, z)).isSolid()) {
                    level.setBlock(m, c.rock(), 2);
                }
                if (e < 0.05) {
                    level.setBlock(m.set(x, floor - 1, z), Blocks.WATER.defaultBlockState(), 2);
                } else if (!c.plants().isEmpty() && r.nextFloat() < 0.7f) {
                    BlockState plant = c.plants().get(r.nextInt(c.plants().size()));
                    BlockPos at = new BlockPos(x, floor, z);
                    if (plant.canSurvive(level, at)) {
                        level.setBlock(at, plant, 2);
                    }
                }
            }
        }
        if (r.nextInt(c.hamletOneIn()) == 0) {
            int huts = 1 + r.nextInt(2);
            for (int k = 0; k < huts; k++) {
                hut(level, Shore.ground(level, cx - 3 - r.nextInt(2), cz + (k == 0 ? -5 : 5)), c);
            }
        }
        return true;
    }

    /** A low round-cornered hut of shale bricks, its door west and a flat roof. */
    private static void hut(WorldGenLevel level, BlockPos g, Config c) {
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
        for (int dx = -2; dx <= 2; dx++) {
            for (int dz = -2; dz <= 2; dz++) {
                if (Math.abs(dx) == 2 && Math.abs(dz) == 2) {
                    continue;
                }
                for (int y = -2; y < 0; y++) {
                    if (!level.getBlockState(m.set(g.getX() + dx, g.getY() + y, g.getZ() + dz)).isSolid()) {
                        level.setBlock(m, c.hut(), 2);
                    }
                }
                boolean edge = Math.abs(dx) == 2 || Math.abs(dz) == 2 || Math.abs(dx) + Math.abs(dz) == 3;
                for (int y = 0; y < 3; y++) {
                    boolean door = dx == -2 && dz == 0 && y < 2;
                    level.setBlock(m.set(g.getX() + dx, g.getY() + y, g.getZ() + dz),
                            edge && !door ? c.hut() : Blocks.AIR.defaultBlockState(), 2);
                }
                level.setBlock(m.set(g.getX() + dx, g.getY() + 3, g.getZ() + dz), c.roof(), 2);
            }
        }
    }
}
