package com.porcupinestudios.stormlight.world;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.FeatureConfiguration;

/**
 * A Shin farmstead ({@code stormlight_archive:shin_farmstead}; docs/plans/roshar-regions/shinovar.md). Canon (TWoK
 * Interlude 4 and 6): the Shin revere those who make food; they keep horses, chickens, pigs and sheep, which the rest
 * of Roshar finds strange; and they will not walk on stone, which is holy. So all of it is timber and earth: a
 * timber-framed farmhouse with a pitched roof on an earth footing, a fenced sheep pasture, a wheat field with a water
 * furrow, hay, and an earth path to the door. Layout and materials are our guesses.
 */
public class ShinFarmsteadFeature extends Feature<ShinFarmsteadFeature.Config> {
    public record Config(BlockState frame, BlockState wall, BlockState roof, BlockState fence, BlockState path,
                         BlockState crop, BlockState hay, BlockState footing, int sheep) implements FeatureConfiguration {
        public static final Codec<Config> CODEC = RecordCodecBuilder.create(i -> i.group(
                BlockState.CODEC.fieldOf("frame").forGetter(Config::frame),
                BlockState.CODEC.fieldOf("wall").forGetter(Config::wall),
                BlockState.CODEC.fieldOf("roof").forGetter(Config::roof),
                BlockState.CODEC.fieldOf("fence").forGetter(Config::fence),
                BlockState.CODEC.fieldOf("path").forGetter(Config::path),
                BlockState.CODEC.fieldOf("crop").forGetter(Config::crop),
                BlockState.CODEC.fieldOf("hay").forGetter(Config::hay),
                BlockState.CODEC.fieldOf("footing").forGetter(Config::footing),
                Codec.intRange(0, 6).fieldOf("sheep").forGetter(Config::sheep)).apply(i, Config::new));
    }

    private static final int HX = 3, HZ = 2, WALL = 3;

    public ShinFarmsteadFeature() {
        super(Config.CODEC);
    }

    @Override
    public boolean place(FeaturePlaceContext<Config> ctx) {
        WorldGenLevel level = ctx.level();
        RandomSource r = ctx.random();
        Config c = ctx.config();
        int cx = (ctx.origin().getX() >> 4) * 16 + 8, cz = (ctx.origin().getZ() >> 4) * 16 + 8;
        BlockPos house = top(level, cx, cz);
        if (level.getBlockState(house.below()).is(Blocks.WATER)) {
            return false;
        }
        farmhouse(level, house, c);
        for (int i = 1; i <= 7; i++) {      // the earth path from the door, south
            BlockPos p = top(level, cx, cz + HZ + i).below();
            if (level.getBlockState(p).is(Blocks.GRASS_BLOCK) || level.getBlockState(p).is(Blocks.DIRT)) {
                level.setBlock(p, c.path(), 2);
            }
        }
        field(level, cx - HX - 12, cz - 4, r, c);
        pasture(level, cx + HX + 3, cz - 4, r, c);
        level.setBlock(top(level, cx + HX + 1, cz + HZ + 1), c.hay(), 2);
        level.setBlock(top(level, cx + HX + 2, cz + HZ + 1), c.hay(), 2);
        return true;
    }

    /** The farmhouse: a 7x5 timber frame three high on an earth footing, plank walls, a door south, a pitched roof. */
    private static void farmhouse(WorldGenLevel level, BlockPos base, Config c) {
        int y0 = base.getY();
        for (int dx = -HX - 1; dx <= HX + 1; dx++) {
            for (int dz = -HZ - 1; dz <= HZ + 1; dz++) {
                int x = base.getX() + dx, z = base.getZ() + dz;
                for (int y = y0 - 1; y > y0 - 6 && !level.getBlockState(new BlockPos(x, y, z)).isSolid(); y--) {
                    level.setBlock(new BlockPos(x, y, z), c.footing(), 2);       // earth under it where the ground dips
                }
                for (int y = y0; y < y0 + WALL + 5; y++) {
                    level.setBlock(new BlockPos(x, y, z), Blocks.AIR.defaultBlockState(), 2);
                }
                if (Math.abs(dx) > HX || Math.abs(dz) > HZ) {
                    continue;
                }
                level.setBlock(new BlockPos(x, y0 - 1, z), c.wall(), 2);           // plank floor
                boolean edgeX = Math.abs(dx) == HX, edgeZ = Math.abs(dz) == HZ;
                if (!edgeX && !edgeZ) {
                    continue;
                }
                boolean post = (edgeX && edgeZ) || (edgeZ && dx == 0 && dz < 0);
                for (int y = y0; y < y0 + WALL; y++) {
                    boolean top = y == y0 + WALL - 1;
                    boolean door = dz == HZ && dx == 0 && y < y0 + 2;
                    boolean window = y == y0 + 1 && ((edgeZ && Math.abs(dx) == 2) || (edgeX && dz == 0));
                    if (door || window) {
                        continue;
                    }
                    level.setBlock(new BlockPos(x, y, z), post || top ? frame(c, top && !post, edgeX) : c.wall(), 2);
                }
            }
        }
        // the roof: stairs rising from both long sides (north and south) to a ridge of frame
        int roofBase = y0 + WALL;
        for (int step = 0; step <= HZ + 1; step++) {
            int y = roofBase + step;
            for (int dx = -HX - 1; dx <= HX + 1; dx++) {
                int x = base.getX() + dx;
                if (step == HZ + 1) {
                    level.setBlock(new BlockPos(x, y - 1, base.getZ()), c.wall(), 2);
                    level.setBlock(new BlockPos(x, y, base.getZ()), slabOf(c), 2);
                    continue;
                }
                level.setBlock(new BlockPos(x, y, base.getZ() - HZ - 1 + step), stair(c, Direction.SOUTH), 2);
                level.setBlock(new BlockPos(x, y, base.getZ() + HZ + 1 - step), stair(c, Direction.NORTH), 2);
                if (Math.abs(dx) == HX) {      // gable ends filled in with planks under the roof
                    for (int z = base.getZ() - HZ + step; z <= base.getZ() + HZ - step; z++) {
                        if (step > 0) {
                            level.setBlock(new BlockPos(x, y - 1, z), c.wall(), 2);
                        }
                    }
                }
            }
        }
    }

    private static BlockState frame(Config c, boolean beam, boolean alongZ) {
        BlockState s = c.frame();
        if (beam && s.hasProperty(BlockStateProperties.AXIS)) {
            s = s.setValue(BlockStateProperties.AXIS, alongZ ? Direction.Axis.Z : Direction.Axis.X);
        }
        return s;
    }

    private static BlockState stair(Config c, Direction facing) {
        BlockState s = c.roof();
        if (s.hasProperty(BlockStateProperties.HORIZONTAL_FACING)) {
            s = s.setValue(BlockStateProperties.HORIZONTAL_FACING, facing);
        }
        if (s.hasProperty(BlockStateProperties.HALF)) {
            s = s.setValue(BlockStateProperties.HALF, Half.BOTTOM);
        }
        return s;
    }

    /** The ridge cap: the roof wood's slab if it has one, else the roof block. */
    private static BlockState slabOf(Config c) {
        return c.wall().is(Blocks.SPRUCE_PLANKS) ? Blocks.SPRUCE_SLAB.defaultBlockState() : c.wall();
    }

    /** A wheat field, 9 by 9, with a water furrow down the middle. */
    private static void field(WorldGenLevel level, int x0, int z0, RandomSource r, Config c) {
        int age = 3 + r.nextInt(5);
        for (int dx = 0; dx < 9; dx++) {
            for (int dz = 0; dz < 9; dz++) {
                BlockPos g = top(level, x0 + dx, z0 + dz).below();
                if (!level.getBlockState(g).is(Blocks.GRASS_BLOCK) && !level.getBlockState(g).is(Blocks.DIRT)) {
                    continue;
                }
                if (dx == 4) {
                    level.setBlock(g, Blocks.WATER.defaultBlockState(), 2);
                    continue;
                }
                level.setBlock(g, Blocks.FARMLAND.defaultBlockState().setValue(BlockStateProperties.MOISTURE, 7), 2);
                BlockState crop = c.crop();
                if (crop.getBlock() instanceof CropBlock cb) {
                    crop = cb.getStateForAge(Math.min(cb.getMaxAge(), age + r.nextInt(2)));
                }
                level.setBlock(g.above(), crop, 2);
            }
        }
    }

    /** A fenced pasture, 9 by 9, a gate gap on the west, with a few sheep. */
    private static void pasture(WorldGenLevel level, int x0, int z0, RandomSource r, Config c) {
        java.util.List<BlockPos> fences = new java.util.ArrayList<>();
        for (int dx = 0; dx < 9; dx++) {
            for (int dz = 0; dz < 9; dz++) {
                boolean edge = dx == 0 || dx == 8 || dz == 0 || dz == 8;
                if (!edge || (dx == 0 && dz == 4)) {
                    continue;
                }
                BlockPos p = top(level, x0 + dx, z0 + dz);
                level.setBlock(p, c.fence(), 2);
                fences.add(p);
            }
        }
        for (BlockPos p : fences) {
            level.setBlock(p, Block.updateFromNeighbourShapes(level.getBlockState(p), level, p), 2);
        }
        for (int i = 0; i < c.sheep(); i++) {
            Mob sheep = EntityType.SHEEP.create(level.getLevel());
            if (sheep != null) {
                BlockPos p = top(level, x0 + 2 + r.nextInt(5), z0 + 2 + r.nextInt(5));
                sheep.moveTo(p.getX() + 0.5, p.getY(), p.getZ() + 0.5, r.nextFloat() * 360, 0);
                sheep.setPersistenceRequired();
                level.addFreshEntityWithPassengers(sheep);
            }
        }
    }

    /** The first open block above the ground (grass and small plants count as open). */
    private static BlockPos top(WorldGenLevel level, int x, int z) {
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos(x, level.getHeight(Heightmap.Types.WORLD_SURFACE_WG, x, z), z);
        while (m.getY() > level.getMinBuildHeight() + 1) {
            BlockState below = level.getBlockState(m.below());
            if (!below.isAir() && !below.canBeReplaced() && !below.is(net.minecraft.tags.BlockTags.LEAVES)
                    && !below.is(net.minecraft.tags.BlockTags.LOGS)) {
                break;
            }
            m.move(0, -1, 0);
        }
        return m.immutable();
    }
}
