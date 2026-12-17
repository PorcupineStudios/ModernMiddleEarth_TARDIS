package com.porcupinestudios.stormlight.world;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.Mth;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.FeatureConfiguration;

/**
 * Storm ripples over a whole chunk ({@code stormlight_archive:ripple_field}; docs/plans/roshar-regions/hexi.md): rows
 * of a crust block running north to south, across the storms' east-to-west path, a few blocks apart, wavering and
 * broken here and there. The rows are worked out from world coordinates, so they carry on across chunk borders; only
 * columns in the configured biome get them. Place once per chunk, at the chunk's corner.
 */
public class RippleFieldFeature extends Feature<RippleFieldFeature.Config> {
    public record Config(BlockState block, ResourceKey<Biome> biome, int spacing, float gapChance) implements FeatureConfiguration {
        public static final Codec<Config> CODEC = RecordCodecBuilder.create(i -> i.group(
                BlockState.CODEC.fieldOf("block").forGetter(Config::block),
                ResourceKey.codec(Registries.BIOME).fieldOf("biome").forGetter(Config::biome),
                Codec.intRange(2, 16).fieldOf("spacing").forGetter(Config::spacing),
                Codec.floatRange(0, 1).fieldOf("gap_chance").forGetter(Config::gapChance)).apply(i, Config::new));
    }

    public RippleFieldFeature() {
        super(Config.CODEC);
    }

    /** A smooth value in [0, 1) along one axis, from hashed lattice points every {@code cell} blocks. */
    private static float smooth(long seed, int a, int cell) {
        int i = Math.floorDiv(a, cell);
        float t = (a - i * cell) / (float) cell;
        t = t * t * (3 - 2 * t);
        return Mth.lerp(t, hash(seed, i), hash(seed, i + 1));
    }

    private static float hash(long seed, long i) {
        long h = seed ^ (i * 0x9E3779B97F4A7C15L);
        h = (h ^ (h >>> 31)) * 0xBF58476D1CE4E5B9L;
        h ^= h >>> 29;
        return (h >>> 40) / (float) (1L << 24);
    }

    @Override
    public boolean place(FeaturePlaceContext<Config> ctx) {
        WorldGenLevel level = ctx.level();
        Config c = ctx.config();
        long seed = level.getSeed() ^ 0x5249_5050_4C45L;
        BlockPos o = ctx.origin();
        int x0 = o.getX() & ~15, z0 = o.getZ() & ~15;
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        int placed = 0;
        for (int dx = 0; dx < 16; dx++) {
            for (int dz = 0; dz < 16; dz++) {
                int x = x0 + dx, z = z0 + dz;
                // each row wanders east and west as it runs north to south
                int wobble = Math.round(smooth(seed, z, 11) * c.spacing() * 1.6f + smooth(seed + 7, z, 4) * 1.2f);
                if (Math.floorMod(x + wobble, c.spacing()) != 0) {
                    continue;
                }
                int row = Math.floorDiv(x + wobble, c.spacing());
                if (hash(seed + row * 31L, Math.floorDiv(z + row * 5, 6)) < c.gapChance()) {
                    continue;
                }
                p.set(x, level.getHeight(Heightmap.Types.WORLD_SURFACE_WG, x, z), z);
                if (!level.isEmptyBlock(p) || !level.getFluidState(p.below()).isEmpty()
                        || !level.getBlockState(p.below()).isFaceSturdy(level, p.below(), Direction.UP)
                        || !level.getBiome(p).is(c.biome())) {
                    continue;
                }
                level.setBlock(p, c.block(), 2);
                placed++;
            }
        }
        return placed > 0;
    }
}
