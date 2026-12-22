package com.porcupinestudios.stormlight.world;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.FeatureConfiguration;

/**
 * An open Shin pasture ({@code stormlight_archive:shin_pasture}; docs/plans/roshar-regions/shinovar.md). Canon (TWoK
 * Interlude 4; RoW Interlude 7): the Shin keep horses, sheep and other beasts the rest of Roshar finds strange, and
 * shorter, heavier horse-like beasts pull their wagons; nothing they build is of stone. Ours: a large timber-fenced
 * paddock with a gate on the west, a log-sided trough and hay inside, its animals grazing, and now and then a wagon
 * (a plank bed on four wheels, a barrel or hay aboard) left by the gate. Every number and block is data.
 */
public class ShinPastureFeature extends Feature<ShinPastureFeature.Config> {
    public record Config(BlockState fence, BlockState gate, BlockState trough, BlockState hay, BlockState bed,
                         BlockState wheel, BlockState cargo, int minRadius, int maxRadius, List<ResourceLocation> animals,
                         int minAnimals, int maxAnimals, float wagonChance) implements FeatureConfiguration {
        public static final Codec<Config> CODEC = RecordCodecBuilder.create(i -> i.group(
                BlockState.CODEC.fieldOf("fence").forGetter(Config::fence),
                BlockState.CODEC.fieldOf("gate").forGetter(Config::gate),
                BlockState.CODEC.fieldOf("trough").forGetter(Config::trough),
                BlockState.CODEC.fieldOf("hay").forGetter(Config::hay),
                BlockState.CODEC.fieldOf("bed").forGetter(Config::bed),
                BlockState.CODEC.fieldOf("wheel").forGetter(Config::wheel),
                BlockState.CODEC.fieldOf("cargo").forGetter(Config::cargo),
                Codec.intRange(4, 14).fieldOf("min_radius").forGetter(Config::minRadius),
                Codec.intRange(4, 14).fieldOf("max_radius").forGetter(Config::maxRadius),
                ResourceLocation.CODEC.listOf().fieldOf("animals").forGetter(Config::animals),
                Codec.intRange(0, 12).fieldOf("min_animals").forGetter(Config::minAnimals),
                Codec.intRange(0, 12).fieldOf("max_animals").forGetter(Config::maxAnimals),
                Codec.floatRange(0, 1).fieldOf("wagon_chance").forGetter(Config::wagonChance)).apply(i, Config::new));
    }

    public ShinPastureFeature() {
        super(Config.CODEC);
    }

    @Override
    public boolean place(FeaturePlaceContext<Config> ctx) {
        WorldGenLevel level = ctx.level();
        RandomSource r = ctx.random();
        Config c = ctx.config();
        int cx = (ctx.origin().getX() >> 4) * 16 + 8, cz = (ctx.origin().getZ() >> 4) * 16 + 8;
        int span = Math.max(1, c.maxRadius() - c.minRadius() + 1);
        int rx = c.minRadius() + r.nextInt(span), rz = c.minRadius() + r.nextInt(span);
        for (int dx = -rx - 4; dx <= rx; dx += 2) {           // all of it, the wagon's place too, on dry ground
            for (int dz = -rz; dz <= rz; dz += 2) {
                if (wet(level, cx + dx, cz + dz)) {
                    return false;
                }
            }
        }
        List<BlockPos> fences = new ArrayList<>();
        for (int dx = -rx; dx <= rx; dx++) {
            for (int dz = -rz; dz <= rz; dz++) {
                if (Math.abs(dx) != rx && Math.abs(dz) != rz) {
                    continue;
                }
                BlockPos p = ShinFarmsteadFeature.top(level, cx + dx, cz + dz);
                clearPlant(level, p);
                level.setBlock(p, dx == -rx && dz == 0 ? c.gate() : c.fence(), 2);
                fences.add(p);
            }
        }
        for (BlockPos p : fences) {
            level.setBlock(p, Block.updateFromNeighbourShapes(level.getBlockState(p), level, p), 2);
        }
        // the trough: three of water in a log rim, sunk into the ground, by the east fence
        for (int dz = -2; dz <= 2; dz++) {
            for (int dx = -1; dx <= 1; dx++) {
                BlockPos p = ShinFarmsteadFeature.top(level, cx + rx - 3 + dx, cz + dz).below();
                boolean rim = Math.abs(dz) == 2 || dx != 0;
                level.setBlock(p, rim ? c.trough() : Blocks.WATER.defaultBlockState(), 2);
                clearPlant(level, p.above());
            }
        }
        for (int i = 0; i < 2 + r.nextInt(2); i++) {
            BlockPos p = ShinFarmsteadFeature.top(level, cx - rx + 2 + r.nextInt(3), cz + rz - 2 - r.nextInt(3));
            clearPlant(level, p);
            level.setBlock(p, c.hay(), 2);
        }
        if (r.nextFloat() < c.wagonChance()) {
            wagon(level, cx - rx - 4, cz + 2, c, r);
        }
        if (!c.animals().isEmpty()) {
            int n = c.minAnimals() + r.nextInt(Math.max(1, c.maxAnimals() - c.minAnimals() + 1));
            for (int i = 0; i < n; i++) {
                EntityType<?> type = BuiltInRegistries.ENTITY_TYPE.get(c.animals().get(r.nextInt(c.animals().size())));
                if (type.create(level.getLevel()) instanceof Mob mob) {
                    BlockPos p = ShinFarmsteadFeature.top(level, cx - rx + 2 + r.nextInt(2 * rx - 4), cz - rz + 2 + r.nextInt(2 * rz - 4));
                    mob.moveTo(p.getX() + 0.5, p.getY(), p.getZ() + 0.5, r.nextFloat() * 360, 0);
                    mob.setPersistenceRequired();
                    level.addFreshEntityWithPassengers(mob);
                }
            }
        }
        return true;
    }

    /** A wagon, its bed two wide and four long north to south, on four wheels, with cargo aboard. */
    private static void wagon(WorldGenLevel level, int x, int z, Config c, RandomSource r) {
        BlockPos base = ShinFarmsteadFeature.top(level, x, z);
        for (int dx = 0; dx < 2; dx++) {
            for (int dz = 0; dz < 4; dz++) {
                BlockPos p = new BlockPos(x + dx, base.getY(), z + dz);
                clearPlant(level, p);
                level.setBlock(p, c.bed(), 2);
            }
        }
        for (int dz : new int[] {0, 3}) {
            level.setBlock(new BlockPos(x - 1, base.getY(), z + dz), c.wheel(), 2);
            level.setBlock(new BlockPos(x + 2, base.getY(), z + dz), c.wheel(), 2);
        }
        level.setBlock(new BlockPos(x + r.nextInt(2), base.getY() + 1, z + 1 + r.nextInt(2)), c.cargo(), 2);
    }

    private static void clearPlant(WorldGenLevel level, BlockPos p) {
        if (level.getBlockState(p).canBeReplaced()) {
            level.setBlock(p, Blocks.AIR.defaultBlockState(), 2);
        }
    }

    /** Whether water stands over the ground here. */
    private static boolean wet(WorldGenLevel level, int x, int z) {
        BlockPos p = ShinFarmsteadFeature.top(level, x, z);
        return !level.getFluidState(p).isEmpty() || !level.getFluidState(p.below()).isEmpty()
                || !level.getFluidState(new BlockPos(x, FeatureSurface.height(level, x, z) - 1, z)).isEmpty();
    }
}
