package com.porcupinestudios.stormlight.entity;

import com.porcupinestudios.stormlight.SAContent;
import com.porcupinestudios.stormlight.weather.PlantSettings;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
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
import net.minecraft.world.level.block.MultifaceBlock;
import net.minecraft.world.level.block.state.BlockState;

/**
 * A lurg (canon, TWoK 16: a fist-sized, slick brown-green amphibian with six legs that grip stone and eyes in the middle
 * of its back; it bounces from rock to rock after insects and lives in a silk cocoon in the cracks between rocks, which
 * rain dissolves). Ours hop while they move, come out of their cocoons in the rain (block/LurgCocoonBlock) and, once
 * dry again and out a while, spin a new cocoon on a rock face nearby and go into it ({@link #trySpin}). Tuning:
 * {@code lurg_*} in stormlight/plants.json.
 */
public class Lurg extends PathfinderMob {
    private static final CreatureStats STATS = CreatureStats.load("lurg");
    private int outTicks;

    public Lurg(EntityType<? extends Lurg> type, Level level) {
        super(type, level);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes().add(Attributes.MAX_HEALTH, STATS.get("max_health"))
                .add(Attributes.MOVEMENT_SPEED, STATS.get("movement_speed"))
                .add(Attributes.JUMP_STRENGTH, 0.5);
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
        goalSelector.addGoal(1, new PanicGoal(this, STATS.get("panic_speed")));
        goalSelector.addGoal(2, new AvoidEntityGoal<>(this, Player.class, (float) STATS.get("flee_distance"), 1.1,
                STATS.get("panic_speed")));
        goalSelector.addGoal(5, new WaterAvoidingRandomStrollGoal(this, 1.0, 0.02f));
        goalSelector.addGoal(6, new RandomLookAroundGoal(this));
    }

    @Override
    protected void customServerAiStep() {
        super.customServerAiStep();
        // it bounces rather than walks: a hop whenever it is under way on the ground
        if (onGround() && !getNavigation().isDone() && tickCount % (int) STATS.get("hop_interval") == 0) {
            jumpControl.jump();
        }
        outTicks++;
        PlantSettings s = PlantSettings.get();
        if (outTicks >= s.lurgMinOutTicks() && !level().isRaining() && getRandom().nextDouble() < s.lurgSpinChance()) {
            trySpin();
        }
    }

    /**
     * Spin a cocoon on a sturdy rock face within a few blocks (the lee, west, faces first) and go into it. False if
     * there is no such face nearby.
     */
    public boolean trySpin() {
        BlockState cocoon = SAContent.LURG_COCOON.get().defaultBlockState();
        BlockPos base = blockPosition();
        Direction[] faces = {Direction.EAST, Direction.NORTH, Direction.SOUTH, Direction.WEST};  // EAST: the rock east of it
        for (Direction face : faces) {
            for (int r = 0; r <= 3; r++) {
                for (BlockPos p : BlockPos.betweenClosed(base.offset(-r, 0, -r), base.offset(r, 1, r))) {
                    BlockState here = level().getBlockState(p);
                    if (!here.isAir()) {
                        continue;
                    }
                    BlockPos rock = p.relative(face);
                    if (!level().getBlockState(rock).isFaceSturdy(level(), rock, face.getOpposite())) {
                        continue;
                    }
                    level().setBlock(p, cocoon.setValue(MultifaceBlock.getFaceProperty(face), true), 3);
                    level().playSound(null, p, SoundEvents.WOOL_PLACE, SoundSource.NEUTRAL, 0.6f, 1.4f);
                    discard();
                    return true;
                }
            }
        }
        return false;
    }

    public int outTicks() {
        return outTicks;
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putInt("OutTicks", outTicks);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        outTicks = tag.getInt("OutTicks");
    }

    @Override
    public boolean removeWhenFarAway(double distance) {
        return false;   // they live in their cocoons: the population is the cocoons on the rocks
    }

    public static boolean canSpawn(EntityType<Lurg> type, LevelAccessor level, MobSpawnType reason, BlockPos pos,
                                   RandomSource random) {
        return level.getBlockState(pos.below()).isFaceSturdy(level, pos.below(), Direction.UP);
    }

    /** Out of a dissolved cocoon at {@code pos}. */
    public static void hatch(ServerLevel level, BlockPos pos) {
        Lurg lurg = SAEntities.LURG.get().create(level);
        if (lurg != null) {
            lurg.moveTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, level.random.nextFloat() * 360, 0);
            level.addFreshEntity(lurg);
        }
    }
}
