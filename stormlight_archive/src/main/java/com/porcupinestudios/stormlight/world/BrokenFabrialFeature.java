package com.porcupinestudios.stormlight.world;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.FeatureConfiguration;

/**
 * A broken Aimian fabrial ({@code stormlight_archive:broken_fabrial}; docs/plans/roshar-regions/aimia.md). Canon
 * (Coppermind, the Scouring of Aimia): fabrials once kept Aimia's ecosystem alive, and the invaders who scoured the
 * islands broke them, letting the harsh storms and cold back in. Ours: a ring of weathered posts round a plinth, the
 * fabrial's metal cage toppled and its gems shattered about it, and inside the ring a last patch of living green that
 * the device's old influence still keeps, bright against the dark crem. Every block and size is data.
 */
public class BrokenFabrialFeature extends Feature<BrokenFabrialFeature.Config> {
    public record Config(BlockState post, BlockState plinth, BlockState cage, BlockState shard, BlockState ground,
                         List<BlockState> growth, int radius, int greenRadius) implements FeatureConfiguration {
        public static final Codec<Config> CODEC = RecordCodecBuilder.create(i -> i.group(
                BlockState.CODEC.fieldOf("post").forGetter(Config::post),
                BlockState.CODEC.fieldOf("plinth").forGetter(Config::plinth),
                BlockState.CODEC.fieldOf("cage").forGetter(Config::cage),
                BlockState.CODEC.fieldOf("shard").forGetter(Config::shard),
                BlockState.CODEC.fieldOf("ground").forGetter(Config::ground),
                BlockState.CODEC.listOf().fieldOf("growth").forGetter(Config::growth),
                Codec.intRange(3, 12).fieldOf("radius").forGetter(Config::radius),
                Codec.intRange(2, 16).fieldOf("green_radius").forGetter(Config::greenRadius)).apply(i, Config::new));
    }

    public BrokenFabrialFeature() {
        super(Config.CODEC);
    }

    @Override
    public boolean place(FeaturePlaceContext<Config> ctx) {
        WorldGenLevel level = ctx.level();
        RandomSource r = ctx.random();
        Config c = ctx.config();
        int cx = (ctx.origin().getX() >> 4) * 16 + 8, cz = (ctx.origin().getZ() >> 4) * 16 + 8;
        BlockPos mid = ShinFarmsteadFeature.top(level, cx, cz);
        if (!level.getFluidState(mid).isEmpty() || !level.getFluidState(mid.below()).isEmpty()) {
            return false;
        }
        // the green that lingers: living ground and growth, thinning toward the edge
        for (int dx = -c.greenRadius(); dx <= c.greenRadius(); dx++) {
            for (int dz = -c.greenRadius(); dz <= c.greenRadius(); dz++) {
                double d = Math.hypot(dx, dz) / c.greenRadius();
                if (d > 1 || r.nextDouble() < d * d * 0.9) {
                    continue;
                }
                BlockPos p = ShinFarmsteadFeature.top(level, cx + dx, cz + dz);
                if (!level.getFluidState(p).isEmpty()) {
                    continue;
                }
                if (!level.getBlockState(p).isAir() && level.getBlockState(p).canBeReplaced()) {
                    level.setBlock(p, Blocks.AIR.defaultBlockState(), 2);
                }
                while (!level.getBlockState(p.below()).isCollisionShapeFullBlock(level, p.below()) && p.getY() > level.getMinBuildHeight() + 2) {
                    level.setBlock(p.below(), Blocks.AIR.defaultBlockState(), 2);       // crem layers and the like give way
                    p = p.below();
                }
                level.setBlock(p.below(), c.ground(), 2);
                if (!c.growth().isEmpty() && r.nextInt(3) == 0) {
                    level.setBlock(p, c.growth().get(r.nextInt(c.growth().size())), 2);
                }
            }
        }
        // the ring of posts, one in three fallen to a stump
        int posts = 7;
        for (int k = 0; k < posts; k++) {
            double a = k * Math.PI * 2 / posts + r.nextDouble() * 0.2;
            int px = cx + (int) Math.round(Math.cos(a) * c.radius()), pz = cz + (int) Math.round(Math.sin(a) * c.radius());
            BlockPos p = ShinFarmsteadFeature.top(level, px, pz);
            int h = r.nextInt(3) == 0 ? 1 : 3 + r.nextInt(2);
            for (int y = 0; y < h; y++) {
                level.setBlock(p.above(y), c.post(), 2);
            }
        }
        // the plinth, and the toppled cage lying off it to one side
        BlockPos base = ShinFarmsteadFeature.top(level, cx, cz);
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                level.setBlock(base.offset(dx, 0, dz), c.plinth(), 2);
            }
        }
        int dir = r.nextInt(4);
        int ox = dir == 0 ? 2 : dir == 1 ? -2 : 0, oz = dir == 2 ? 2 : dir == 3 ? -2 : 0;
        for (int s = 0; s < 3; s++) {
            BlockPos q = ShinFarmsteadFeature.top(level, cx + ox * (1 + s / 2) + (oz != 0 ? s - 1 : 0), cz + oz * (1 + s / 2) + (ox != 0 ? s - 1 : 0));
            level.setBlock(q, c.cage(), 2);
        }
        // shattered gems scattered round it
        for (int k = 0; k < 5 + r.nextInt(5); k++) {
            BlockPos q = ShinFarmsteadFeature.top(level, cx + r.nextInt(9) - 4, cz + r.nextInt(9) - 4);
            if (level.getBlockState(q).isAir() && level.getBlockState(q.below()).isSolid()) {
                level.setBlock(q, c.shard(), 2);
            }
        }
        return true;
    }
}
