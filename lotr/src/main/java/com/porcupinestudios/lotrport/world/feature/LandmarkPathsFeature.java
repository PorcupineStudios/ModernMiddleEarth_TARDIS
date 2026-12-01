package com.porcupinestudios.lotrport.world.feature;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.porcupinestudios.lotrport.world.map.Landmarks;
import com.porcupinestudios.lotrport.world.map.MiddleEarthMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.FeatureConfiguration;

/**
 * Feature {@code lotr_port:landmark_paths}, once per chunk before the plants: paves the ledge paths the designed
 * places cut into their faces ({@link Landmarks}: Rivendell's zig-zag path from the rim down to the terrace and from
 * the terrace to the floor). Each ledge column gets paving (some of it mossy), headroom cleared above it, a step where
 * the ledge climbs a block towards its next column up the path, and a low parapet on its outer edge where the face
 * drops away {@code parapet_drop} or more. Paved before the plants, so no tree takes root on the path.
 */
public final class LandmarkPathsFeature extends Feature<LandmarkPathsFeature.Config> {
    public record Config(Block paving, Block steps, Block parapet, int parapetDrop, Block mossy, float mossyShare)
            implements FeatureConfiguration {
        public static final Codec<Config> CODEC = RecordCodecBuilder.create(i -> i.group(
                BuiltInRegistries.BLOCK.byNameCodec().fieldOf("paving").forGetter(Config::paving),
                BuiltInRegistries.BLOCK.byNameCodec().fieldOf("steps").forGetter(Config::steps),
                BuiltInRegistries.BLOCK.byNameCodec().fieldOf("parapet").forGetter(Config::parapet),
                Codec.INT.optionalFieldOf("parapet_drop", 3).forGetter(Config::parapetDrop),
                BuiltInRegistries.BLOCK.byNameCodec().fieldOf("mossy").forGetter(Config::mossy),
                Codec.FLOAT.optionalFieldOf("mossy_share", 0.2f).forGetter(Config::mossyShare))
                .apply(i, Config::new));
    }

    /** Blocks of headroom kept clear over the path. */
    private static final int HEADROOM = 3;

    public LandmarkPathsFeature() {
        super(Config.CODEC);
    }

    @Override
    public boolean place(FeaturePlaceContext<Config> context) {
        if (!(context.chunkGenerator().getBiomeSource()
                instanceof com.porcupinestudios.lotrport.world.map.MapBiomeSource)) {
            return false;
        }
        MiddleEarthMap map = MiddleEarthMap.get();
        if (!map.landmarks().any()) {
            return false;
        }
        WorldGenLevel level = context.level();
        Config config = context.config();
        int x0 = context.origin().getX() & ~15;
        int z0 = context.origin().getZ() & ~15;
        boolean any = false;
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int dx = 0; dx < 16; dx++) {
            for (int dz = 0; dz < 16; dz++) {
                int x = x0 + dx;
                int z = z0 + dz;
                Landmarks.Geo g = map.landmarks().at(x, z);
                if (g == null || g.landmark().paths().isEmpty()) {
                    continue;
                }
                Landmarks.Leg leg = g.landmark().ledgeAt(g, map.mapHeightAt(x, z));
                if (leg == null) {
                    continue;
                }
                any = true;
                int top = LandmarkFallsFeature.ground(level, x, z);
                long h = MiddleEarthMap.mixHash(x * 0x9E3779B97F4A7C15L ^ z * 0xC2B2AE3D27D4EB4FL);
                boolean mossy = ((h >>> 11) * 0x1.0p-53) < config.mossyShare();
                level.setBlock(p.set(x, top, z), (mossy ? config.mossy() : config.paving()).defaultBlockState(), 2);
                for (int y = top + 1; y <= top + HEADROOM; y++) {
                    p.set(x, y, z);
                    BlockState s = level.getBlockState(p);
                    if (LandmarkFallsFeature.natural(s) || LandmarkFallsFeature.clutter(s)) {
                        level.setBlock(p, Blocks.AIR.defaultBlockState(), 2);
                    }
                }
                // up the path: against the leg's direction of travel where it descends that way
                int up = leg.fromY() > leg.toY() ? -leg.dir() : leg.dir();
                Direction uphill = cardinal(up * g.tx(), up * g.tz());
                int ux = x + uphill.getStepX();
                int uz = z + uphill.getStepZ();
                int next = LandmarkFallsFeature.ground(level, ux, uz);
                boolean stepped = false;
                if (next == top + 1 && x >= x0 - 16 && x < x0 + 32) {
                    level.setBlock(p.set(x, top + 1, z), config.steps().defaultBlockState()
                            .setValue(StairBlock.FACING, uphill), 2);
                    stepped = true;
                }
                // a parapet on the outer edge, where the face falls away
                Direction outward = cardinal(-g.side() * g.nx(), -g.side() * g.nz());
                int ox = x + outward.getStepX();
                int oz = z + outward.getStepZ();
                Landmarks.Geo og = map.landmarks().at(ox, oz);
                boolean edge = og == null || og.landmark().ledgeAt(og, map.mapHeightAt(ox, oz)) == null;
                if (!stepped && edge && LandmarkFallsFeature.ground(level, ox, oz) <= top - config.parapetDrop()) {
                    level.setBlock(p.set(x, top + 1, z), config.parapet().defaultBlockState(), 2);
                }
            }
        }
        return any;
    }

    private static Direction cardinal(double dx, double dz) {
        return Math.abs(dx) >= Math.abs(dz) ? (dx >= 0 ? Direction.EAST : Direction.WEST)
                : (dz >= 0 ? Direction.SOUTH : Direction.NORTH);
    }
}
