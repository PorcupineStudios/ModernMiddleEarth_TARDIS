package com.porcupinestudios.stormlight.entity;

import com.porcupinestudios.stormlight.StormlightArchive;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.tags.TagKey;
import net.minecraft.core.registries.Registries;
import net.minecraft.util.RandomSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.entity.AnimationState;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.BreedGoal;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.FollowParentGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.PanicGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.TemptGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.core.Direction;

/**
 * A chull: Roshar's big, slow, armoured crustacean, the beast of burden that pulls wagons. Docile: it wanders, follows
 * its food ({@code stormlight_archive:chull_food}, rockbuds by default), breeds on it, and only panics when hurt. Its
 * call is a low thrum, and now and then it clacks its claws (entity event {@link #CLACK}, the model's clack
 * animation). With the harness mod it pulls carts (its draught data ships in this mod). Numbers: {@link CreatureStats}.
 */
public class Chull extends Animal {
    public static final byte CLACK = 64;
    public static final TagKey<Item> FOOD = TagKey.create(Registries.ITEM, StormlightArchive.id("chull_food"));
    private static CreatureStats stats;

    /** Client: the claw clack, started by {@link #CLACK}. */
    public final AnimationState clackState = new AnimationState();
    private int clackTick;

    public Chull(EntityType<? extends Animal> type, Level level) {
        super(type, level);
    }

    static CreatureStats stats() {
        if (stats == null) {
            stats = CreatureStats.load("chull");
        }
        return stats;
    }

    public static AttributeSupplier.Builder createAttributes() {
        CreatureStats s = stats();
        return Animal.createMobAttributes()
                .add(Attributes.MAX_HEALTH, s.get("max_health"))
                .add(Attributes.MOVEMENT_SPEED, s.get("movement_speed"))
                .add(Attributes.ARMOR, s.get("armor"))
                .add(Attributes.KNOCKBACK_RESISTANCE, s.get("knockback_resistance"))
                .add(Attributes.STEP_HEIGHT, s.get("step_height"))
                .add(Attributes.FOLLOW_RANGE, s.get("follow_range"));
    }

    @Override
    protected void registerGoals() {
        CreatureStats s = stats();
        goalSelector.addGoal(0, new FloatGoal(this));
        goalSelector.addGoal(1, new PanicGoal(this, s.get("panic_speed")));
        goalSelector.addGoal(2, new BreedGoal(this, 1.0));
        goalSelector.addGoal(3, new TemptGoal(this, s.get("tempt_speed"), st -> st.is(FOOD), false));
        goalSelector.addGoal(4, new FollowParentGoal(this, 1.1));
        goalSelector.addGoal(5, new WaterAvoidingRandomStrollGoal(this, s.get("wander_speed")));
        goalSelector.addGoal(6, new LookAtPlayerGoal(this, Player.class, 8.0f));
        goalSelector.addGoal(7, new RandomLookAroundGoal(this));
    }

    @Override
    public boolean isFood(ItemStack stack) {
        return stack.is(FOOD);
    }

    @Override
    public AgeableMob getBreedOffspring(ServerLevel level, AgeableMob other) {
        return SAEntities.CHULL.get().create(level);
    }

    /** Spawns on any solid ground in daylight (Roshar's ground is rock, so not vanilla's grass rule). */
    public static boolean canSpawn(EntityType<Chull> type, LevelAccessor level, MobSpawnType reason, BlockPos pos,
                                   RandomSource random) {
        return level.getBlockState(pos.below()).isFaceSturdy(level, pos.below(), Direction.UP)
                && level.getRawBrightness(pos, 0) > 8;
    }

    // ---- sounds and the clack

    @Override
    public int getAmbientSoundInterval() {
        return 200;
    }

    @Override
    protected SoundEvent getAmbientSound() {
        return SASounds.CHULL_AMBIENT.get();
    }

    @Override
    public void playAmbientSound() {
        super.playAmbientSound();
        if (!level().isClientSide && random.nextDouble() < stats().get("clack_chance")) {
            clack();
        }
    }

    /** Clacks its claws: the sound, and the animation on every client watching. */
    public void clack() {
        playSound(SASounds.CHULL_CLACK.get(), 0.8f, 0.9f + random.nextFloat() * 0.2f);
        level().broadcastEntityEvent(this, CLACK);
    }

    @Override
    public void handleEntityEvent(byte id) {
        if (id == CLACK) {
            clackState.start(tickCount);
            clackTick = tickCount;
        } else {
            super.handleEntityEvent(id);
        }
    }

    @Override
    public void tick() {
        super.tick();
        if (level().isClientSide && clackState.isStarted() && tickCount - clackTick > 20) {
            clackState.stop();                            // the clack lasts 0.9 s
        }
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return SASounds.CHULL_HURT.get();
    }

    @Override
    protected SoundEvent getDeathSound() {
        return SASounds.CHULL_DEATH.get();
    }

    @Override
    protected void playStepSound(BlockPos pos, BlockState state) {
        playSound(SASounds.CHULL_STEP.get(), 0.35f, 0.8f + random.nextFloat() * 0.3f);
    }

    @Override
    protected float getSoundVolume() {
        return 1.2f;
    }
}
