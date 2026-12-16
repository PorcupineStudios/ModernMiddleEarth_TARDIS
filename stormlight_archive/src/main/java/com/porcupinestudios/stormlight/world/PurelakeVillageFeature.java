package com.porcupinestudios.stormlight.world;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.FeatureConfiguration;

/**
 * A Purelaker village ({@code stormlight_archive:purelake_village}; docs/plans/roshar-regions/purelake.md). Canon (TWoK
 * Interlude 1): Purelakers like their cottage floors low enough that a few inches of water still cover them, and in a
 * storm they push their rafts into crevices between stone ridges. Our guesses: low cottages of the lake's own stone with
 * gnarlroot posts and a flat roof, their door to the west (the lee), stood straight on the lakebed so the lake runs in
 * over the floor; a table raised on a post above the water inside; fish traps (rings of stakes, open on one side) in
 * the water between the houses; reed rafts on the surface. Only placed where the centre of its chunk is open lake.
 */
public class PurelakeVillageFeature extends Feature<PurelakeVillageFeature.Config> {
    public record Config(BlockState wall, BlockState post, BlockState roof, BlockState tableLeg, BlockState tableTop,
                         BlockState stake, BlockState raft, int minHouses, int maxHouses, int radius, int traps, int rafts)
            implements FeatureConfiguration {
        public static final Codec<Config> CODEC = RecordCodecBuilder.create(i -> i.group(
                BlockState.CODEC.fieldOf("wall").forGetter(Config::wall),
                BlockState.CODEC.fieldOf("post").forGetter(Config::post),
                BlockState.CODEC.fieldOf("roof").forGetter(Config::roof),
                BlockState.CODEC.fieldOf("table_leg").forGetter(Config::tableLeg),
                BlockState.CODEC.fieldOf("table_top").forGetter(Config::tableTop),
                BlockState.CODEC.fieldOf("stake").forGetter(Config::stake),
                BlockState.CODEC.fieldOf("raft").forGetter(Config::raft),
                Codec.intRange(1, 8).fieldOf("min_houses").forGetter(Config::minHouses),
                Codec.intRange(1, 8).fieldOf("max_houses").forGetter(Config::maxHouses),
                Codec.intRange(4, 20).fieldOf("radius").forGetter(Config::radius),
                Codec.intRange(0, 6).fieldOf("traps").forGetter(Config::traps),
                Codec.intRange(0, 6).fieldOf("rafts").forGetter(Config::rafts)).apply(i, Config::new));
    }

    public PurelakeVillageFeature() {
        super(Config.CODEC);
    }

    @Override
    public boolean place(FeaturePlaceContext<Config> ctx) {
        WorldGenLevel level = ctx.level();
        RandomSource r = ctx.random();
        Config c = ctx.config();
        int cx = (ctx.origin().getX() >> 4) * 16 + 8, cz = (ctx.origin().getZ() >> 4) * 16 + 8;
        BlockPos centre = floor(level, cx, cz);
        if (centre == null) {
            return false;
        }
        List<BlockPos> houses = new ArrayList<>();
        int want = c.minHouses() + r.nextInt(Math.max(1, c.maxHouses() - c.minHouses() + 1));
        for (int tries = 0; tries < want * 8 && houses.size() < want; tries++) {
            int x = cx + r.nextInt(2 * c.radius() + 1) - c.radius(), z = cz + r.nextInt(2 * c.radius() + 1) - c.radius();
            BlockPos f = floor(level, x, z);
            if (f == null || houses.stream().anyMatch(h -> Math.abs(h.getX() - x) < 8 && Math.abs(h.getZ() - z) < 8)) {
                continue;
            }
            houses.add(f);
            cottage(level, f, 2 + r.nextInt(2), 2 + r.nextInt(2), r, c);
        }
        if (houses.isEmpty()) {
            return false;
        }
        for (int t = 0; t < c.traps(); t++) {
            BlockPos h = houses.get(r.nextInt(houses.size()));
            BlockPos f = floor(level, h.getX() + (r.nextBoolean() ? 6 : -6), h.getZ() + r.nextInt(7) - 3);
            if (f != null) {
                trap(level, f, Direction.Plane.HORIZONTAL.getRandomDirection(r), c);
            }
        }
        for (int t = 0; t < c.rafts(); t++) {
            BlockPos h = houses.get(r.nextInt(houses.size()));
            BlockPos f = floor(level, h.getX() - 5 - r.nextInt(3), h.getZ() + r.nextInt(5) - 2);   // moored by the doors
            if (f != null) {
                raft(level, f, r.nextBoolean(), c);
            }
        }
        return true;
    }

    /** A cottage: walls two above the water on the lakebed, posts at the corners, a flat roof, a west door. */
    private static void cottage(WorldGenLevel level, BlockPos f, int hx, int hz, RandomSource r, Config c) {
        int top = f.getY() + 2;
        for (int dx = -hx; dx <= hx; dx++) {
            for (int dz = -hz; dz <= hz; dz++) {
                boolean edgeX = Math.abs(dx) == hx, edgeZ = Math.abs(dz) == hz;
                int x = f.getX() + dx, z = f.getZ() + dz;
                if (edgeX || edgeZ) {
                    boolean corner = edgeX && edgeZ;
                    for (int y = f.getY(); y <= top; y++) {
                        boolean door = dx == -hx && dz == 0 && y < top;
                        boolean window = !corner && edgeZ && dx == 0 && y == f.getY() + 1;
                        if (!door && !window) {
                            level.setBlock(new BlockPos(x, y, z), corner ? c.post() : c.wall(), 2);
                        }
                    }
                }
                level.setBlock(new BlockPos(x, top + 1, z), c.roof(), 2);
            }
        }
        // the raised table, off the middle toward the back
        BlockPos leg = new BlockPos(f.getX() + 1, f.getY(), f.getZ() + (r.nextBoolean() ? 1 : -1));
        level.setBlock(leg, waterlogged(c.tableLeg()), 2);
        level.setBlock(leg.above(), c.tableTop(), 2);
    }

    /** A fish trap: a ring of stakes round a 3x3 pool, the mouth open on one side. */
    private static void trap(WorldGenLevel level, BlockPos f, Direction mouth, Config c) {
        List<BlockPos> placed = new ArrayList<>();
        for (int dx = -2; dx <= 2; dx++) {
            for (int dz = -2; dz <= 2; dz++) {
                if (Math.max(Math.abs(dx), Math.abs(dz)) != 2 || (Math.abs(dx) == 2 && Math.abs(dz) == 2)) {
                    continue;
                }
                if (dx == mouth.getStepX() * 2 && dz == mouth.getStepZ() * 2) {
                    continue;
                }
                BlockPos p = f.offset(dx, 0, dz);
                if (level.getBlockState(p).is(Blocks.WATER)) {
                    level.setBlock(p, waterlogged(c.stake()), 2);
                    placed.add(p);
                }
            }
        }
        for (BlockPos p : placed) {
            level.setBlock(p, Block.updateFromNeighbourShapes(level.getBlockState(p), level, p), 2);
        }
    }

    /** A reed raft: two by three, floating on the surface. */
    private static void raft(WorldGenLevel level, BlockPos f, boolean alongX, Config c) {
        for (int a = -1; a <= 1; a++) {
            for (int b = 0; b <= 1; b++) {
                BlockPos p = f.offset(alongX ? a : b, 0, alongX ? b : a);
                BlockPos surface = surface(level, p);
                if (surface != null && level.getBlockState(surface.above()).isAir()) {
                    level.setBlock(surface.above(), c.raft(), 2);
                }
            }
        }
    }

    private static BlockState waterlogged(BlockState s) {
        return s.hasProperty(net.minecraft.world.level.block.state.properties.BlockStateProperties.WATERLOGGED)
                ? s.setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.WATERLOGGED, true) : s;
    }

    /** The topmost water block of the column, or null if the column's top isn't water. */
    private static BlockPos surface(WorldGenLevel level, BlockPos at) {
        BlockPos p = new BlockPos(at.getX(), level.getHeight(Heightmap.Types.WORLD_SURFACE_WG, at.getX(), at.getZ()) - 1, at.getZ());
        return level.getBlockState(p).is(Blocks.WATER) ? p : null;
    }

    /** The lowest water block over the lakebed (where the floor's water is), or null where there's no open lake. */
    private static BlockPos floor(WorldGenLevel level, int x, int z) {
        BlockPos s = surface(level, new BlockPos(x, 0, z));
        if (s == null) {
            return null;
        }
        BlockPos.MutableBlockPos m = s.mutable();
        while (level.getBlockState(m.below()).is(Blocks.WATER) && s.getY() - m.getY() < 3) {
            m.move(0, -1, 0);
        }
        return level.getBlockState(m.below()).isSolid() ? m.immutable() : null;
    }
}
