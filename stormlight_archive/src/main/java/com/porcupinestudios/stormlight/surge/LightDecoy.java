package com.porcupinestudios.stormlight.surge;

import java.util.Optional;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.RandomStrollGoal;
import net.minecraft.world.level.Level;

/**
 * A Lightweaver's double: light in their shape, dressed as they were, wandering where it was set and drawing the eyes
 * of what hunts them. A blow bursts it. Never saved.
 */
public class LightDecoy extends PathfinderMob {
    private static final EntityDataAccessor<Optional<UUID>> OF =
            SynchedEntityData.defineId(LightDecoy.class, EntityDataSerializers.OPTIONAL_UUID);
    private long until = Long.MAX_VALUE;
    private double draw = 16;

    public LightDecoy(EntityType<? extends PathfinderMob> type, Level level) {
        super(type, level);
        setPersistenceRequired();
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes().add(Attributes.MAX_HEALTH, 1).add(Attributes.MOVEMENT_SPEED, 0.25);
    }

    /** Takes a player's look, for so long. */
    void shape(ServerPlayer player, int ticks, double draw, float health) {
        entityData.set(OF, Optional.of(player.getUUID()));
        until = level().getGameTime() + ticks;
        this.draw = draw;
        getAttribute(Attributes.MAX_HEALTH).setBaseValue(health);
        setHealth(health);
        setCustomName(player.getName());
        setCustomNameVisible(true); // as a player's is
        for (EquipmentSlot slot : EquipmentSlot.values()) {
            if (slot != EquipmentSlot.BODY) {
                setItemSlot(slot, player.getItemBySlot(slot).copy());
                setDropChance(slot, 0);
            }
        }
    }

    /** Whose likeness it wears. */
    @Nullable
    public UUID likeness() {
        return entityData.get(OF).orElse(null);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(OF, Optional.empty());
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(1, new RandomStrollGoal(this, 1, 30));
        goalSelector.addGoal(2, new RandomLookAroundGoal(this));
    }

    @Override
    public void tick() {
        super.tick();
        if (!(level() instanceof ServerLevel level)) {
            return;
        }
        if (level.getGameTime() >= until) {
            fade(level);
        } else if (tickCount % 10 == 1) {
            // what hunts the Lightweaver turns to the likeness
            for (Mob m : level.getEntitiesOfClass(Mob.class, getBoundingBox().inflate(draw))) {
                if (m.getTarget() != null && m.getTarget().getUUID().equals(likeness()) && m.hasLineOfSight(this)) {
                    m.setTarget(this);
                }
            }
        }
    }

    @Override
    public void die(DamageSource source) {
        if (level() instanceof ServerLevel level) {
            fade(level);
        }
    }

    void fade(ServerLevel level) {
        level.sendParticles(ParticleTypes.END_ROD, getX(), getY(0.5), getZ(), 30, 0.25, 0.5, 0.25, 0.05);
        playSound(SoundEvents.ILLUSIONER_MIRROR_MOVE, 0.8f, 1.4f);
        discard();
    }

    @Override
    public boolean canPickUpLoot() {
        return false;
    }

    @Override
    public boolean shouldDropExperience() {
        return false;
    }
}
