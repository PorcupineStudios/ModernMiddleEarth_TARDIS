package com.porcupinestudios.stormlight.entity;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.AvoidEntityGoal;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.PanicGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.pathfinder.PathType;

/**
 * A cremling: one of Roshar's small crustacean scavengers, scuttling over rock and crem everywhere crem falls and
 * thickest by fresh water. Harmless and quick to flee; they climb walls, as they do into cracks in the books.
 * Which biomes: the {@code ambient} spawners the export writes (CREMLING_WEIGHTS).
 */
public class Cremling extends PathfinderMob {
    private static final CreatureStats STATS = CreatureStats.load("cremling");

    public Cremling(EntityType<? extends Cremling> type, Level level) {
        super(type, level);
        setPathfindingMalus(PathType.WATER, 4.0f);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes().add(Attributes.MAX_HEALTH, STATS.get("max_health"))
                .add(Attributes.MOVEMENT_SPEED, STATS.get("movement_speed"));
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
        goalSelector.addGoal(1, new PanicGoal(this, STATS.get("panic_speed")));
        goalSelector.addGoal(2, new AvoidEntityGoal<>(this, Player.class, (float) STATS.get("flee_distance"), 1.2,
                STATS.get("panic_speed")));
        goalSelector.addGoal(5, new WaterAvoidingRandomStrollGoal(this, STATS.get("wander_speed")));
        goalSelector.addGoal(6, new RandomLookAroundGoal(this));
    }

    /** Up any wall it walks into, as a spider does. */
    @Override
    public boolean onClimbable() {
        return horizontalCollision || super.onClimbable();
    }

    @Override
    public float getWalkTargetValue(BlockPos pos, LevelReader level) {
        // they keep to the ground's cracks and shade more than open light
        return 0.5f - level.getRawBrightness(pos, 0) / 30.0f;
    }

    public static boolean canSpawn(EntityType<Cremling> type, LevelAccessor level, MobSpawnType reason, BlockPos pos,
                                   RandomSource random) {
        return level.getBlockState(pos.below()).isFaceSturdy(level, pos.below(), Direction.UP);
    }
}
