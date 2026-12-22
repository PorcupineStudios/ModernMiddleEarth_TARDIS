package com.porcupinestudios.stormlight.world;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.FeatureConfiguration;

/**
 * The golden pedestals in Kasitor's bay where Cusicesh's four hands come to rest (canon, Coppermind via search;
 * docs/plans/roshar-regions/iri.md): four round columns of gold standing up out of the water round the spren's foot,
 * at its arms' reach, each with a broad cap just over the waves. Each chunk builds the columns that stand in it.
 */
public class CusiceshPedestalsFeature extends Feature<CusiceshPedestalsFeature.Config> {
    public record Config(int x, int z, double reach, BlockState gold, BlockState cap, int above) implements FeatureConfiguration {
        public static final Codec<Config> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.INT.fieldOf("x").forGetter(Config::x),
                Codec.INT.fieldOf("z").forGetter(Config::z),
                Codec.doubleRange(2, 64).fieldOf("reach").forGetter(Config::reach),
                BlockState.CODEC.fieldOf("gold").forGetter(Config::gold),
                BlockState.CODEC.fieldOf("cap").forGetter(Config::cap),
                Codec.intRange(0, 6).fieldOf("above").forGetter(Config::above)).apply(i, Config::new));
    }

    public CusiceshPedestalsFeature() {
        super(Config.CODEC);
    }

    /** Where hand n rests, at the same angles as spren/Cusicesh's arms. */
    public static int[] hand(Config c, int n) {
        double ang = Math.PI / 4 + n * Math.PI / 2;
        return new int[] {c.x() + (int) Math.round(Math.cos(ang) * c.reach()), c.z() + (int) Math.round(Math.sin(ang) * c.reach())};
    }

    @Override
    public boolean place(FeaturePlaceContext<Config> ctx) {
        WorldGenLevel level = ctx.level();
        Config c = ctx.config();
        int x0 = (ctx.origin().getX() >> 4) << 4, z0 = (ctx.origin().getZ() >> 4) << 4;
        int sea = level.getSeaLevel();
        boolean any = false;
        for (int n = 0; n < 4; n++) {
            int[] h = hand(c, n);
            for (int dx = -2; dx <= 2; dx++) {
                for (int dz = -2; dz <= 2; dz++) {
                    int x = h[0] + dx, z = h[1] + dz;
                    if (x < x0 || x >= x0 + 16 || z < z0 || z >= z0 + 16 || dx * dx + dz * dz > 5) {
                        continue;
                    }
                    boolean column = dx * dx + dz * dz <= 2;
                    BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos(x, sea - 1, z);
                    while (m.getY() > level.getMinBuildHeight() + 1 && level.getFluidState(m).is(FluidTags.WATER)) {
                        m.move(0, -1, 0);
                    }
                    int top = sea - 1 + c.above();
                    if (column) {
                        for (int y = m.getY(); y < top; y++) {
                            level.setBlock(m.setY(y), c.gold(), 2);
                        }
                    }
                    level.setBlock(m.setY(top), c.cap(), 2);
                    any = true;
                }
            }
        }
        return any;
    }
}
