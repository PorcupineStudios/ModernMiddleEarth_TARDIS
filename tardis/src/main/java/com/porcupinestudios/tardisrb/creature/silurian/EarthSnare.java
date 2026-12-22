package com.porcupinestudios.tardisrb.creature.silurian;

import com.porcupinestudios.tardisrb.TardisRB;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.TagKey;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Ground opening under somebody. It holds tighter the longer they stand in it; stepping out ends it, and so do enough
 * blows on it, theirs or a friend's. Too slow, and they wake up in the shelter's cells, with everything they carried.
 */
public final class EarthSnare extends Entity {
    public static final TagKey<Block> GROUND = TagKey.create(Registries.BLOCK, TardisRB.id("silurian_snare_ground"));
    private static final EntityDataAccessor<Integer> SUNK = SynchedEntityData.defineId(EarthSnare.class, EntityDataSerializers.INT);
    private static final double REACH = 1.5;

    private UUID victim;
    private BlockPos core;
    private int hits;

    public EarthSnare(EntityType<? extends EarthSnare> type, Level level) {
        super(type, level);
    }

    EarthSnare(ServerLevel level, LivingEntity victim, BlockPos core) {
        this(Silurians.SNARE.get(), level);
        this.victim = victim.getUUID();
        this.core = core;
        moveTo(victim.getX(), victim.getY(), victim.getZ());
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(SUNK, 0);
    }

    /** Ticks it has held on for. */
    public int sunk() {
        return entityData.get(SUNK);
    }

    @Override
    public void tick() {
        super.tick();
        BlockState ground = level().getBlockState(blockPosition().below());
        if (level().isClientSide) {
            for (int i = 0; i < 4; i++) {
                double a = random.nextDouble() * Math.PI * 2;
                double r = 0.5 + random.nextDouble() * 0.7;
                level().addParticle(new BlockParticleOption(ParticleTypes.BLOCK, ground), getX() + Math.cos(a) * r,
                        getY() + 0.1, getZ() + Math.sin(a) * r, 0, 0.15, 0);
            }
            return;
        }
        ServerLevel server = (ServerLevel) level();
        if (victim == null || !(server.getEntity(victim) instanceof LivingEntity body) || !body.isAlive() || body.isSpectator()) {
            discard();
            return;
        }
        double x = body.getX() - getX();
        double z = body.getZ() - getZ();
        if (x * x + z * z > REACH * REACH || Math.abs(body.getY() - getY()) > 2) {
            release(body, "tardis_rb.silurian.snare_free");
            return;
        }
        int t = sunk() + 1;
        entityData.set(SUNK, t);
        int time = SilurianData.settings().snare().time();
        if (t % 10 == 1) {
            server.playSound(null, blockPosition(), ground.getSoundType(server, blockPosition().below(), this).getBreakSound(),
                    SoundSource.HOSTILE, 1, 0.5F);
            // from a drag to a grip: quick feet get out easily, slow ones have to break it
            body.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 14, t * 5 / time, false, false));
            if (t == 1 && body instanceof Player p) {
                p.displayClientMessage(Component.translatable("tardis_rb.silurian.snare"), true);
            }
        }
        if (t >= time) {
            swallow(server, body);
        }
    }

    private void release(LivingEntity body, String key) {
        body.removeEffect(MobEffects.MOVEMENT_SLOWDOWN);
        if (body instanceof Player p) {
            p.displayClientMessage(Component.translatable(key), true);
        }
        discard();
    }

    private void swallow(ServerLevel server, LivingEntity body) {
        discard();
        if (!(server.getBlockEntity(core) instanceof ShelterCoreEntity shelter)) {
            return;
        }
        BlockPos to = shelter.cell(server);
        server.playSound(null, blockPosition(), SoundEvents.WARDEN_DIG, SoundSource.HOSTILE, 1, 1);
        body.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 80, 0, false, false));
        body.teleportTo(to.getX() + 0.5, to.getY() + 0.5, to.getZ() + 0.5);
        body.resetFallDistance();
        if (body instanceof Player p) {
            p.displayClientMessage(Component.translatable("tardis_rb.silurian.taken"), false);
        }
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (!level().isClientSide && source.getEntity() instanceof Player && !isRemoved()) {
            hits++;
            level().playSound(null, blockPosition(), SoundEvents.ROOTED_DIRT_BREAK, SoundSource.HOSTILE, 1, 0.8F);
            if (hits >= SilurianData.settings().snare().hits()) {
                if (((ServerLevel) level()).getEntity(victim) instanceof LivingEntity body) {
                    release(body, "tardis_rb.silurian.snare_broken");
                } else {
                    discard();
                }
            }
            return true;
        }
        return false;
    }

    @Override
    public boolean isPickable() {
        return true;
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
    }
}
