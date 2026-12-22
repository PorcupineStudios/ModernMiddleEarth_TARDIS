package com.porcupinestudios.tardisrb.creature.teselecta;

import java.util.Optional;
import javax.annotation.Nullable;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.navigation.FlyingPathNavigation;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.phys.Vec3;

/**
 * A Teselecta's antibody: a floating robot that destroys anyone aboard without a wristband. It says so first, and
 * waits: put a band on in that time and it lets you be. Outside a ship it guards nothing and leaves everyone alone.
 */
public class Antibody extends Mob {
    private static final EntityDataAccessor<Integer> TARGET =
            SynchedEntityData.defineId(Antibody.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Boolean> KILLING =
            SynchedEntityData.defineId(Antibody.class, EntityDataSerializers.BOOLEAN);

    private int warned;
    @Nullable
    private Path way;

    public Antibody(EntityType<? extends Antibody> type, Level level) {
        super(type, level);
        setNoGravity(true);
    }

    public static AttributeSupplier.Builder attributes() {
        return Mob.createMobAttributes().add(Attributes.MAX_HEALTH, 18).add(Attributes.ARMOR, 4)
                .add(Attributes.FOLLOW_RANGE, 24);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(TARGET, 0);
        builder.define(KILLING, false);
    }

    /** Who it is dealing with. Both sides. */
    @Nullable
    public Entity intruder() {
        int id = entityData.get(TARGET);
        return id == 0 ? null : level().getEntity(id);
    }

    /** Past warning them: the beams are on. */
    public boolean killing() {
        return entityData.get(KILLING);
    }

    private void drop() {
        entityData.set(TARGET, 0);
        entityData.set(KILLING, false);
        warned = 0;
    }

    @Override
    protected void customServerAiStep() {
        super.customServerAiStep();
        Optional<Fleet.Vessel> vessel = Fleet.at(level(), blockPosition());
        LivingEntity t = intruder() instanceof LivingEntity l ? l : null;
        if (vessel.isEmpty() || !vessel.get().antibodies()) {
            if (t != null) {
                drop();
            }
            hover(null);
            return;
        }
        Fleet.Vessel v = vessel.get();
        if (t == null || !t.isAlive() || t.level() != level() || Fleet.cleared(t, v) || distanceTo(t) > 40) {
            drop();
            t = null;
            if (tickCount % 10 == 0) {
                t = level().getEntitiesOfClass(LivingEntity.class, getBoundingBox().inflate(24),
                                e -> e.isAlive() && !Fleet.cleared(e, v) && hasLineOfSight(e)).stream()
                        .min((a, b) -> Double.compare(distanceToSqr(a), distanceToSqr(b))).orElse(null);
                if (t != null) {
                    entityData.set(TARGET, t.getId());
                    if (t instanceof ServerPlayer p) {
                        p.displayClientMessage(Component.translatable("teselecta.say.antibody"), false);
                    }
                    playSound(TeselectaSounds.ANTIBODY_WARN.get(), 1, 1);
                }
            }
        }
        hover(t);
        if (t == null) {
            return;
        }
        getLookControl().setLookAt(t, 40, 40);
        TeselectaTuning.Inside tune = TeselectaTuning.get().inside();
        warned++;
        if (warned == tune.warningTicks()) {
            entityData.set(KILLING, true);
            playSound(TeselectaSounds.ANTIBODY_WARN.get(), 1, 1.25F);
        }
        if (killing() && warned % 15 == 0 && distanceTo(t) < 7 && hasLineOfSight(t)) {
            t.hurt(TeselectaContent.antibody(level(), this), (float) tune.antibodyDamage());
            playSound(TeselectaSounds.ANTIBODY_BEAM.get(), 0.7F, 1);
        }
    }

    /** Drifts: round whoever it is dealing with at head height, or up and down where it is. */
    private void hover(@Nullable LivingEntity t) {
        Vec3 want;
        if (t == null) {
            want = new Vec3(Mth.sin((tickCount + getId() * 7) * 0.021F) * 0.02,
                    Mth.cos((tickCount + getId() * 13) * 0.05F) * 0.02, Mth.cos((tickCount + getId()) * 0.017F) * 0.02);
        } else {
            double a = getId() * 2.1 + tickCount * 0.02;
            Vec3 spot = t.getEyePosition().add(Math.cos(a) * 2.6, 0.4 + 0.3 * Math.sin(tickCount * 0.1),
                    Math.sin(a) * 2.6);
            Vec3 to = (hasLineOfSight(t) ? spot : round(t)).subtract(position());
            want = to.length() < 0.15 ? Vec3.ZERO : to.normalize().scale(Math.min(0.28, to.length() * 0.2));
        }
        setDeltaMovement(getDeltaMovement().scale(0.7).add(want.scale(0.3)));
    }

    /** Out of sight: the next step of a way round the walls, straight on when there is none. */
    private Vec3 round(LivingEntity t) {
        if (way == null || tickCount % 20 == 0) {
            way = getNavigation().createPath(t, 1);
        }
        while (way != null && !way.isDone() && way.getNextEntityPos(this).distanceToSqr(position()) < 0.5) {
            way.advance();
        }
        return way == null || way.isDone() ? t.getEyePosition() : way.getNextEntityPos(this);
    }

    @Override
    protected PathNavigation createNavigation(Level level) {
        return new FlyingPathNavigation(this, level);
    }

    @Override
    public void travel(Vec3 input) {
        if (isControlledByLocalInstance()) {
            move(net.minecraft.world.entity.MoverType.SELF, getDeltaMovement());
        }
        calculateEntityAnimation(true);
    }

    @Override
    public void die(DamageSource source) {
        if (level() instanceof ServerLevel server) {
            server.sendParticles(ParticleTypes.ELECTRIC_SPARK, getX(), getY(0.5), getZ(), 25, 0.2, 0.3, 0.2, 0.3);
        }
        super.die(source);
    }

    @Override
    protected SoundEvent getAmbientSound() {
        return TeselectaSounds.ANTIBODY_HUM.get();
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return SoundEvents.SHULKER_BULLET_HURT;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return SoundEvents.BEACON_DEACTIVATE;
    }

    @Override
    public boolean causeFallDamage(float distance, float multiplier, DamageSource source) {
        return false;
    }

    @Override
    public boolean removeWhenFarAway(double distance) {
        return !level().dimension().equals(Fleet.DIMENSION);
    }
}
