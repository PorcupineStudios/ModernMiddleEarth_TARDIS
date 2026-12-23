package com.porcupinestudios.tardisrb.creature.silence.block;

import com.porcupinestudios.ringbearer.api.ApiComponents;
import com.porcupinestudios.ringbearer.api.time.TimeCharge;
import com.porcupinestudios.tardisrb.creature.silence.Haunting;
import com.porcupinestudios.tardisrb.creature.silence.Perception;
import com.porcupinestudios.tardisrb.creature.silence.Pranks;
import com.porcupinestudios.tardisrb.creature.silence.Silence;
import com.porcupinestudios.tardisrb.creature.silence.SilenceTuning;
import com.porcupinestudios.tardisrb.creature.silence.Suggestions;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * An autopilot in need of a pilot. It calls to people who pass, takes hold of whoever touches the controls, and burns
 * them: it can only use somebody who wants to leave. Somebody with a home near by doesn't, and that is what stops it.
 * The room round it is easily forgotten: come down again and you were in a small house with one floor.
 */
public class ShipConsoleBlockEntity extends BlockEntity {
    private static final int CALLS = 4;
    private UUID pilot;
    private int held;
    private int ticks;
    private final Set<UUID> inside = new HashSet<>();

    public ShipConsoleBlockEntity(BlockPos pos, BlockState state) {
        super(Silence.SHIP_CONSOLE_BE.get(), pos, state);
    }

    /** The ship's room round the console. */
    private AABB room() {
        double r = SilenceTuning.get().ship().room();
        return new AABB(worldPosition).inflate(r, 0, r).expandTowards(0, 4, 0);
    }

    void tick() {
        if (!(level instanceof ServerLevel sl)) {
            return;
        }
        ticks++;
        SilenceTuning.Ship t = SilenceTuning.get().ship();
        if (pilot != null) {
            hold(sl, t);
        }
        if (ticks % 10 != 0) {
            return;
        }
        AABB room = room();
        Vec3 at = Vec3.atCenterOf(worldPosition);
        boolean call = ticks % t.callTicks() == 0;
        for (ServerPlayer p : sl.players()) {
            if (p.isSpectator() || p.distanceToSqr(at) > t.callRange() * t.callRange()) {
                inside.remove(p.getUUID());
            } else if (room.contains(p.position())) {
                inside.add(p.getUUID());
            } else if (inside.remove(p.getUUID()) && !Perception.remembers(p)) {
                Suggestions.think(p, "silence.tardis_rb.ship.forgotten");
            } else if (call) {
                p.playNotifySound(Silence.BROADCAST.get(), SoundSource.BLOCKS, 0.25F, 1.3F);
                Suggestions.think(p, "silence.tardis_rb.ship.call." + (1 + sl.random.nextInt(CALLS)));
            }
        }
    }

    /** Somebody puts a hand on the controls: they are taken hold of, or, with one held already, help them. */
    public void touch(ServerPlayer p) {
        if (!(level instanceof ServerLevel sl)) {
            return;
        }
        if (pilot != null) {
            if (!p.getUUID().equals(pilot) && stays(p)) {
                shutDown(sl);
            }
            return;
        }
        pilot = p.getUUID();
        held = 0;
        Suggestions.think(p, "silence.tardis_rb.ship.held");
        sl.playSound(null, worldPosition, Silence.CHARGE.get(), SoundSource.BLOCKS, 1.4F, 0.8F);
    }

    /** Whether somebody has a home near by, and so no wish to go (anyone in creative mode has none to fear it). */
    public boolean stays(ServerPlayer p) {
        BlockPos home = p.getRespawnPosition();
        double r = SilenceTuning.get().ship().homeRange();
        return p.isCreative() || home != null && p.getRespawnDimension() == level.dimension()
                && home.distSqr(worldPosition) < r * r;
    }

    private void hold(ServerLevel sl, SilenceTuning.Ship t) {
        if (!(sl.getPlayerByUUID(pilot) instanceof ServerPlayer p) || !p.isAlive()
                || !room().inflate(1).contains(p.position())) {
            pilot = null;
            return;
        }
        held++;
        p.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 10, 6, false, false));
        Vec3 hand = p.position().add(0, 1.1, 0);
        Vec3 from = Vec3.atCenterOf(worldPosition).add(0, 0.5, 0);
        for (int i = 0; i < 3; i++) {
            Vec3 s = from.lerp(hand, sl.random.nextDouble());
            sl.sendParticles(ParticleTypes.ELECTRIC_SPARK, s.x, s.y, s.z, 1, 0.05, 0.05, 0.05, 0.02);
        }
        if (held % 20 == 0) {
            p.hurt(p.damageSources().source(Silence.DAMAGE), t.damage());
        }
        if (held >= t.holdTicks()) {
            pilot = null;
            if (p.isAlive() && stays(p)) {
                shutDown(sl);
            } else if (p.isAlive()) {
                reject(sl, p, t);
            }
        }
    }

    /** Not one it can use: thrown off, and its makers are told. */
    private void reject(ServerLevel sl, ServerPlayer p, SilenceTuning.Ship t) {
        Vec3 off = p.position().subtract(Vec3.atBottomCenterOf(worldPosition)).multiply(1, 0, 1);
        off = off.lengthSqr() < 0.01 ? new Vec3(0, 0, 1) : off.normalize();
        p.setDeltaMovement(off.x * 1.1, 0.4, off.z * 1.1);
        p.hurtMarked = true;
        Suggestions.think(p, "silence.tardis_rb.ship.rejected");
        sl.playSound(null, worldPosition, Silence.DISCHARGE.get(), SoundSource.BLOCKS, 1.4F, 0.8F);
        Pranks.drain(sl, worldPosition, 12, 100);
        Haunting.come(p, t.answer());
    }

    /** Someone who wants to stay: it has nowhere to go any more. */
    private void shutDown(ServerLevel sl) {
        pilot = null;
        sl.setBlock(worldPosition, getBlockState().setValue(ShipConsoleBlock.LIT, false), Block.UPDATE_ALL);
        sl.playSound(null, worldPosition, Silence.DISCHARGE.get(), SoundSource.BLOCKS, 1.4F, 0.5F);
        Vec3 at = Vec3.atCenterOf(worldPosition);
        sl.sendParticles(ParticleTypes.ELECTRIC_SPARK, at.x, at.y + 1, at.z, 60, 0.5, 0.6, 0.5, 0.4);
        SilenceTuning.Ship t = SilenceTuning.get().ship();
        ItemStack rotor = new ItemStack(Silence.SHIP_ROTOR.get());
        rotor.set(ApiComponents.TIME_CHARGE.get(), new TimeCharge(t.rotorTier(), t.rotorEnergy(), t.rotorEnergy()));
        Block.popResource(sl, worldPosition.above(), rotor);
        for (ServerPlayer p : sl.getEntitiesOfClass(ServerPlayer.class, room().inflate(2))) {
            Suggestions.think(p, "silence.tardis_rb.ship.stopped");
        }
    }
}
