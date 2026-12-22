package com.porcupinestudios.tardisrb.creature.zygon;

import com.mojang.serialization.Codec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;

/**
 * A living Zygon ship sunk in the bed of a lake, river or sea: a ribbed shell, dry inside, with a membrane at each end
 * of a passage that lets people through but not water. Inside: pods round the wall with people asleep in some of them,
 * the vat in the middle, a commander and its cell; outside, the Skarasen. Where nobody would find it but by following
 * a Zygon, or seeing the glow.
 */
public class ZygonShipFeature extends Feature<NoneFeatureConfiguration> {
    /** Half its length and width; with the passage it stays within one chunk of its own. */
    private static final int RADIUS = 11;
    private static final int HEIGHT = 6;
    private static final int PASSAGE = 5;
    private static final int PODS = 8;
    private static final int WATER = 5;

    public ZygonShipFeature(Codec<NoneFeatureConfiguration> codec) {
        super(codec);
    }

    @Override
    public boolean place(FeaturePlaceContext<NoneFeatureConfiguration> context) {
        WorldGenLevel level = context.level();
        RandomSource random = context.random();
        int x = (context.origin().getX() & ~15) + 8;
        int z = (context.origin().getZ() & ~15) + 8;
        int bed = level.getHeight(Heightmap.Types.OCEAN_FLOOR_WG, x, z);
        BlockPos bedPos = new BlockPos(x, bed, z);
        if (!level.getFluidState(bedPos.above(WATER)).is(FluidTags.WATER)
                || bed - HEIGHT - 4 < level.getMinBuildHeight()) {
            return false;
        }
        BlockPos centre = bedPos.below(3); // its back stands out of the bed, the rest is in it
        Direction way = Direction.Plane.HORIZONTAL.getRandomDirection(random);
        shell(level, random, centre);
        passage(level, random, centre, way);
        furnish(level, random, centre, way);
        crew(level, random, centre, bedPos);
        return true;
    }

    /** How far out a cell is: 1 on the shell's surface. A flattened, slightly lobed ellipsoid. */
    static double out(int dx, int dy, int dz) {
        double angle = Math.atan2(dz, dx);
        double r = RADIUS * (0.93 + 0.07 * Math.cos(angle * 5));
        double h = dy < 0 ? HEIGHT * 0.6 : HEIGHT;
        return Math.sqrt((dx * dx + dz * dz) / (r * r) + dy * dy / (h * h));
    }

    private void shell(WorldGenLevel level, RandomSource random, BlockPos centre) {
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int dx = -RADIUS; dx <= RADIUS; dx++) {
            for (int dz = -RADIUS; dz <= RADIUS; dz++) {
                for (int dy = -HEIGHT; dy <= HEIGHT; dy++) {
                    double out = out(dx, dy, dz);
                    if (out > 1) {
                        continue;
                    }
                    p.setWithOffset(centre, dx, dy, dz);
                    if (level.getBlockState(p).is(BlockTags.FEATURES_CANNOT_REPLACE)) {
                        continue;
                    }
                    boolean wall = out > 0.82 || dy <= -2;
                    set(level, p, wall ? skin(random, dx, dz, dy, out) : Blocks.CAVE_AIR.defaultBlockState());
                }
            }
        }
    }

    /** Ribs run from the crown down the sides; lights sit between them. */
    private static BlockState skin(RandomSource random, int dx, int dz, int dy, double out) {
        double turn = (Math.atan2(dz, dx) / Mth.TWO_PI + 1) * 10 % 1;
        if (turn < 0.28 && dx * dx + dz * dz > 6) {
            return Zygons.RIBBED_FLESH.get().defaultBlockState();
        }
        if (dy > 0 && out < 0.95 && turn > 0.5 && turn < 0.75 && random.nextInt(5) == 0) {
            return Zygons.NODULE.get().defaultBlockState();
        }
        return Zygons.FLESH.get().defaultBlockState();
    }

    /** The way in: through the shell and up out of the bed, water kept out by a membrane at each end. */
    private void passage(WorldGenLevel level, RandomSource random, BlockPos centre, Direction way) {
        Direction side = way.getClockWise();
        for (int along = RADIUS - 3; along <= RADIUS + PASSAGE - 1; along++) {
            boolean membrane = along == RADIUS - 2 || along == RADIUS + PASSAGE - 1;
            for (int across = -2; across <= 2; across++) {
                for (int up = -2; up <= 3; up++) {
                    BlockPos p = centre.relative(way, along).relative(side, across).above(up);
                    if (level.getBlockState(p).is(BlockTags.FEATURES_CANNOT_REPLACE)) {
                        continue;
                    }
                    boolean open = Math.abs(across) <= 1 && up >= -1 && up <= 1 + (across == 0 ? 1 : 0);
                    boolean inside = out(p.getX() - centre.getX(), up, p.getZ() - centre.getZ()) < 0.82;
                    if (open) {
                        set(level, p, membrane ? Zygons.MEMBRANE.get().defaultBlockState()
                                : Blocks.CAVE_AIR.defaultBlockState());
                    } else if (!inside) {
                        set(level, p, (along % 2 == 0 ? Zygons.RIBBED_FLESH : Zygons.FLESH).get().defaultBlockState());
                    }
                }
            }
        }
        // clear the bed in front of it, up to the open water
        for (int along = RADIUS + PASSAGE; along <= RADIUS + PASSAGE + 6; along++) {
            for (int across = -1; across <= 1; across++) {
                for (int up = -1 + (along - RADIUS - PASSAGE) / 2; up <= 5; up++) {
                    BlockPos p = centre.relative(way, along).relative(side, across).above(up);
                    BlockState there = level.getBlockState(p);
                    if (inReach(centre, p) && !there.isAir() && !there.is(BlockTags.FEATURES_CANNOT_REPLACE)
                            && p.getY() < level.getSeaLevel()) {
                        set(level, p, Blocks.WATER.defaultBlockState());
                        level.scheduleTick(p, net.minecraft.world.level.material.Fluids.WATER, 0);
                    }
                }
            }
        }
    }

    /** World generation may write one chunk either side of the ship's own. */
    private static boolean inReach(BlockPos centre, BlockPos p) {
        return Math.abs((p.getX() >> 4) - (centre.getX() >> 4)) <= 1
                && Math.abs((p.getZ() >> 4) - (centre.getZ() >> 4)) <= 1;
    }

    private void furnish(WorldGenLevel level, RandomSource random, BlockPos centre, Direction way) {
        BlockPos floor = centre.below(1);
        set(level, floor, Zygons.VAT.get().defaultBlockState().setValue(LactoVatBlock.LEVEL, 3));
        for (Direction d : Direction.Plane.HORIZONTAL) {
            set(level, floor.relative(d, 2).below(), Zygons.NODULE.get().defaultBlockState());
        }
        double start = Math.toRadians(way.toYRot() + 90) + Math.PI / PODS; // none in front of the way in
        for (int i = 0; i < PODS; i++) {
            double a = start + i * Mth.TWO_PI / PODS;
            BlockPos at = floor.offset((int) Math.round(Math.cos(a) * 7), 0, (int) Math.round(Math.sin(a) * 7));
            Direction facing = Direction.getNearest(centre.getX() - at.getX(), 0, centre.getZ() - at.getZ());
            SpecimenPodBlock.place(level, at, facing);
            if (random.nextInt(5) < 2 && level.getBlockEntity(at) instanceof SpecimenPodBlockEntity pod) {
                Mob sleeper = EntityType.VILLAGER.create(level.getLevel());
                if (sleeper != null) {
                    ready(level, sleeper, at);
                    pod.store(sleeper);
                }
            }
        }
    }

    private void crew(WorldGenLevel level, RandomSource random, BlockPos centre, BlockPos bed) {
        ResourceLocation[] cell = {ZygonCaste.COMMANDER, ZygonCaste.WARRIOR, ZygonCaste.ZYGON, ZygonCaste.ZYGON,
                ZygonCaste.HATCHLING, ZygonCaste.HATCHLING};
        for (int i = 0; i < cell.length; i++) {
            Zygon z = Zygons.ZYGON.get().create(level.getLevel());
            if (z == null) {
                return;
            }
            double a = i * Mth.TWO_PI / cell.length;
            ready(level, z, centre.offset((int) Math.round(Math.cos(a) * 4), -1, (int) Math.round(Math.sin(a) * 4)));
            z.setCaste(cell[i]);
            z.setHealth(z.getMaxHealth());
            z.setHome(centre.below());
            z.setPersistenceRequired();
            level.addFreshEntityWithPassengers(z);
        }
        Skarasen beast = Zygons.SKARASEN.get().create(level.getLevel());
        if (beast != null) {
            ready(level, beast, bed.above(WATER - 1));
            level.addFreshEntityWithPassengers(beast);
        }
    }

    private static void ready(WorldGenLevel level, Mob mob, BlockPos at) {
        mob.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, level.getRandom().nextFloat() * 360, 0);
        mob.finalizeSpawn(level, level.getCurrentDifficultyAt(at), MobSpawnType.STRUCTURE, null);
    }

    private static void set(WorldGenLevel level, BlockPos pos, BlockState state) {
        level.setBlock(pos, state, Block.UPDATE_CLIENTS);
    }
}
