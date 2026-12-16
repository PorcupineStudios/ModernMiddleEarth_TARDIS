package com.porcupinestudios.stormlight.entity;

import com.porcupinestudios.stormlight.StormlightArchive;
import java.util.EnumSet;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.TagKey;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.control.MoveControl;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

/**
 * A skyeel (canon, TWoK 1 and 3: an eel four or five feet long that flies on lighter-than-air gas in pouches under its
 * wings, common on coasts, unafraid of people; it dives on fish, crabs and rats, lets the gas out in the dive, rolls on
 * its prey, eats, and wiggles off to fill its pouches again; tiny blue arrow-shaped spren, "luckspren", swarm round it).
 * Ours cruise over the coast, dive on what the tag {@code stormlight_archive:skyeel_prey} names, then crawl on the ground
 * deflated for {@code regas_ticks} before they rise again. Numbers: {@code creature/skyeel.json}.
 */
public class Skyeel extends PathfinderMob {
    private static final CreatureStats STATS = CreatureStats.load("skyeel");
    public static final TagKey<EntityType<?>> PREY = TagKey.create(Registries.ENTITY_TYPE, StormlightArchive.id("skyeel_prey"));
    private static final EntityDataAccessor<Boolean> INFLATED =
            SynchedEntityData.defineId(Skyeel.class, EntityDataSerializers.BOOLEAN);
    private static final DustParticleOptions LUCKSPREN = new DustParticleOptions(new Vector3f(0.45f, 0.7f, 1.0f), 0.5f);
    private int regasTicks;

    public Skyeel(EntityType<? extends Skyeel> type, Level level) {
        super(type, level);
        moveControl = new SkyeelMoveControl(this);
        setNoGravity(true);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes().add(Attributes.MAX_HEALTH, STATS.get("max_health"))
                .add(Attributes.MOVEMENT_SPEED, STATS.get("movement_speed"))
                .add(Attributes.FLYING_SPEED, STATS.get("flight_speed"))
                .add(Attributes.FOLLOW_RANGE, STATS.get("hunt_range"));
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(INFLATED, true);
    }

    public boolean inflated() {
        return entityData.get(INFLATED);
    }

    /** Let the gas out (after a dive) or fill up again. */
    public void setInflated(boolean inflated) {
        entityData.set(INFLATED, inflated);
        setNoGravity(inflated);
        regasTicks = inflated ? 0 : (int) STATS.get("regas_ticks");
        getNavigation().stop();
        moveControl.setWantedPosition(getX(), getY(), getZ(), 0);
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
        goalSelector.addGoal(1, new DiveGoal());
        goalSelector.addGoal(3, new CruiseGoal());
        goalSelector.addGoal(4, new WaterAvoidingRandomStrollGoal(this, STATS.get("wander_speed")) {
            @Override
            public boolean canUse() {
                return !inflated() && super.canUse();
            }

            @Override
            public boolean canContinueToUse() {
                return !inflated() && super.canContinueToUse();
            }
        });
        goalSelector.addGoal(6, new RandomLookAroundGoal(this));
    }

    @Override
    public void aiStep() {
        super.aiStep();
        if (level().isClientSide && inflated() && random.nextDouble() < STATS.get("luckspren_chance")) {
            Vec3 at = position().add(random.nextGaussian() * 0.8, 0.3 + random.nextGaussian() * 0.5, random.nextGaussian() * 0.8);
            level().addParticle(LUCKSPREN, at.x, at.y, at.z, getDeltaMovement().x, 0.01, getDeltaMovement().z);
        }
    }

    @Override
    protected void customServerAiStep() {
        super.customServerAiStep();
        if (!inflated() && --regasTicks <= 0) {
            setInflated(true);
        }
    }

    @Override
    public boolean causeFallDamage(float distance, float multiplier, DamageSource source) {
        return false;   // the "rolling pounce": it lands on purpose
    }

    @Override
    protected void checkFallDamage(double y, boolean onGround, net.minecraft.world.level.block.state.BlockState state,
                                   BlockPos pos) {
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putBoolean("Inflated", inflated());
        tag.putInt("RegasTicks", regasTicks);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        if (tag.contains("Inflated")) {
            setInflated(tag.getBoolean("Inflated"));
            regasTicks = tag.getInt("RegasTicks");
        }
    }

    public int regasTicks() {
        return regasTicks;
    }

    public static boolean canSpawn(EntityType<Skyeel> type, LevelAccessor level, MobSpawnType reason, BlockPos pos,
                                   RandomSource random) {
        return level.getBlockState(pos.below()).isFaceSturdy(level, pos.below(), Direction.UP) && level.canSeeSky(pos);
    }

    /** Hunt: the nearest prey below within range, a dive, the kill, the gas let out. */
    public boolean strike(LivingEntity prey) {
        prey.hurt(damageSources().mobAttack(this), Math.max(prey.getHealth(), 1f) + 1f);
        playSound(SoundEvents.PHANTOM_BITE, 0.5f, 1.4f);
        setInflated(false);
        return !prey.isAlive();
    }

    private final class DiveGoal extends Goal {
        private LivingEntity prey;

        DiveGoal() {
            setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
        }

        @Override
        public boolean canUse() {
            if (!inflated() || random.nextDouble() >= STATS.get("hunt_chance")) {
                return false;
            }
            double r = STATS.get("hunt_range");
            List<LivingEntity> near = level().getEntitiesOfClass(LivingEntity.class, getBoundingBox().inflate(r, r, r),
                    e -> e.getType().is(PREY) && e.isAlive() && e.getY() <= getY() + 1);
            prey = near.stream().min(java.util.Comparator.comparingDouble(e -> e.distanceToSqr(Skyeel.this))).orElse(null);
            return prey != null;
        }

        @Override
        public boolean canContinueToUse() {
            return inflated() && prey != null && prey.isAlive() && distanceToSqr(prey) < Mth.square(STATS.get("hunt_range") * 1.5);
        }

        @Override
        public void tick() {
            getLookControl().setLookAt(prey);
            moveControl.setWantedPosition(prey.getX(), prey.getY() + prey.getBbHeight() * 0.5, prey.getZ(), STATS.get("dive_speed"));
            if (getBoundingBox().inflate(0.4).intersects(prey.getBoundingBox())) {
                strike(prey);
            }
        }

        @Override
        public void stop() {
            prey = null;
        }
    }

    /** Wander the air over the ground: a new point now and then, a few blocks above the surface below it. */
    private final class CruiseGoal extends Goal {
        CruiseGoal() {
            setFlags(EnumSet.of(Flag.MOVE));
        }

        @Override
        public boolean canUse() {
            return inflated() && (!moveControl.hasWanted() || random.nextInt(60) == 0);
        }

        @Override
        public boolean canContinueToUse() {
            return false;
        }

        @Override
        public void start() {
            int range = (int) STATS.get("cruise_range");
            double x = getX() + (random.nextDouble() * 2 - 1) * range, z = getZ() + (random.nextDouble() * 2 - 1) * range;
            int ground = level().getHeight(Heightmap.Types.MOTION_BLOCKING, Mth.floor(x), Mth.floor(z));
            int lo = (int) STATS.get("cruise_height_min"), hi = (int) STATS.get("cruise_height_max");
            double y = ground + lo + random.nextInt(Math.max(1, hi - lo + 1));
            moveControl.setWantedPosition(x, y, z, 1.0);
        }
    }

    /** Flying: straight at the wanted point, eased, turning to face it. Deflated: an ordinary ground mover. */
    private static final class SkyeelMoveControl extends MoveControl {
        private final Skyeel eel;

        SkyeelMoveControl(Skyeel eel) {
            super(eel);
            this.eel = eel;
        }

        @Override
        public void tick() {
            if (!eel.inflated()) {
                super.tick();
                return;
            }
            if (operation != Operation.MOVE_TO) {
                eel.setDeltaMovement(eel.getDeltaMovement().scale(0.9));
                return;
            }
            Vec3 to = new Vec3(wantedX - eel.getX(), wantedY - eel.getY(), wantedZ - eel.getZ());
            double len = to.length();
            if (len < 1.0) {
                operation = Operation.WAIT;
                return;
            }
            double speed = eel.getAttributeValue(Attributes.FLYING_SPEED) * speedModifier;
            Vec3 v = eel.getDeltaMovement().scale(0.85).add(to.scale(speed * 0.06 / len));
            eel.setDeltaMovement(v);
            float yaw = (float) (Mth.atan2(v.z, v.x) * Mth.RAD_TO_DEG) - 90f;
            eel.setYRot(rotlerp(eel.getYRot(), yaw, 12f));
            eel.yBodyRot = eel.getYRot();
        }
    }
}
