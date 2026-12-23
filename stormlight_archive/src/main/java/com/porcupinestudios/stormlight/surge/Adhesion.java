package com.porcupinestudios.stormlight.surge;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.Locale;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.TagKey;
import net.minecraft.util.GsonHelper;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.entity.PartEntity;

/**
 * Adhesion, the Full Lashing: a block coated in Stormlight holds what touches it until the light runs out. Look at a
 * block to coat it, or at a creature to coat what it is touching. How firmly it holds goes by the creature
 * ({@code surge/grip.json}).
 */
public final class Adhesion {
    /** How a coat holds a creature. */
    public enum Grip { HELD, SLOWED, RIPS_FREE, BREAKS_FREE }

    /** How often a boss was caught, and when its present catch ends and the next may begin. */
    private static final class Caught {
        int times;
        long heldUntil;
        long freeUntil;
    }

    private static final Map<Entity, Caught> CAUGHT = new WeakHashMap<>();
    /** Nearly nothing: a zero here would mean "not stuck" to the game. */
    private static final Vec3 FAST = new Vec3(0.001, 0.001, 0.001);
    /** How far past the block's faces the coat reaches. */
    private static final double SKIN = 0.06;

    private Adhesion() {}

    static boolean stick(ServerPlayer player, SurgeTier t) {
        ServerLevel level = player.serverLevel();
        HitResult hit = Surges.aim(player, t.num("range", 5), Surges.CREATURES);
        java.util.List<BlockPos> coat = new java.util.ArrayList<>();
        if (hit instanceof EntityHitResult eh) {
            Entity e = eh.getEntity() instanceof PartEntity<?> p ? p.getParent() : eh.getEntity();
            // whatever it stands on or leans against
            for (BlockPos p : BlockPos.betweenClosed(BlockPos.containing(e.getBoundingBox().inflate(0.3).getMinPosition()),
                    BlockPos.containing(e.getBoundingBox().inflate(0.3).getMaxPosition()))) {
                if (coat.size() < 64 && solid(level, p)
                        && new AABB(p).inflate(SKIN).intersects(e.getBoundingBox())) {
                    coat.add(p.immutable());
                }
            }
        } else if (hit.getType() == HitResult.Type.BLOCK) {
            BlockHitResult bh = (BlockHitResult) hit;
            int r = t.count("coat_radius", 0);
            var axis = bh.getDirection().getAxis();
            for (BlockPos p : BlockPos.betweenClosed(bh.getBlockPos().offset(-r, -r, -r), bh.getBlockPos().offset(r, r, r))) {
                if (p.get(axis) == bh.getBlockPos().get(axis) && solid(level, p)) {
                    coat.add(p.immutable());
                }
            }
        }
        if (coat.isEmpty() || !Surges.pay(player, t.num("cost", 6))) {
            return false;
        }
        SurgeFields.end(level, f -> f.kind() == SurgeField.Kind.STICK && coat.contains(f.pos()));
        for (BlockPos p : coat) {
            SurgeFields.add(level, SurgeField.Kind.STICK, new AABB(p).inflate(SKIN), p, t.seconds("seconds", 12),
                    player.getUUID(), t.num("slow", 0.35), level.getBlockState(p));
        }
        level.playSound(null, coat.get(0), SoundEvents.HONEY_BLOCK_PLACE, SoundSource.PLAYERS, 1, 1.4f);
        return true;
    }

    private static boolean solid(ServerLevel level, BlockPos p) {
        return !level.getBlockState(p).getCollisionShape(level, p).isEmpty();
    }

    public static Grip grip(Entity e) {
        if (!(e instanceof LivingEntity)) {
            return Grip.HELD;
        }
        JsonObject o = SurgeData.file("grip");
        JsonElement own = SurgeData.match(SurgeData.object(o, "overrides"),
                id -> id.equals(BuiltInRegistries.ENTITY_TYPE.getKey(e.getType())),
                tag -> e.getType().is(TagKey.create(Registries.ENTITY_TYPE, tag)));
        if (own != null) {
            return Grip.valueOf(own.getAsString().toUpperCase(Locale.ROOT));
        }
        double volume = e.getBbWidth() * e.getBbWidth() * e.getBbHeight();
        return volume <= GsonHelper.getAsDouble(o, "held_up_to_volume", 4) ? Grip.HELD
                : volume <= GsonHelper.getAsDouble(o, "slowed_up_to_volume", 20) ? Grip.SLOWED : Grip.RIPS_FREE;
    }

    /** One tick of a coat on whatever touches it. */
    static void hold(ServerLevel level, Entity e, SurgeField f) {
        if (e.getUUID().equals(f.owner())) {
            return;
        }
        SurgeTier base = SurgeData.tier(Surge.ADHESION, BASE);
        switch (grip(e)) {
            case HELD -> fast(e, f);
            case SLOWED -> e.makeStuckInBlock(f.look(), new Vec3(f.strength(), f.strength(), f.strength()));
            case RIPS_FREE -> {
                // the coat tears; it reels
                SurgeFields.end(level, g -> g.kind() == SurgeField.Kind.STICK && g.box().intersects(e.getBoundingBox()));
                stagger(e, base.seconds("stagger_seconds", 1.5));
                level.sendParticles(ParticleTypes.END_ROD, e.getX(), e.getY(), e.getZ(), 20, e.getBbWidth() / 2, 0.2,
                        e.getBbWidth() / 2, 0.1);
                level.playSound(null, e.blockPosition(), SoundEvents.HONEY_BLOCK_BREAK, SoundSource.HOSTILE, 2, 0.6f);
            }
            case BREAKS_FREE -> {
                long now = level.getGameTime();
                Caught c = CAUGHT.computeIfAbsent(e, k -> new Caught());
                if (now >= c.freeUntil && now >= c.heldUntil) {
                    int ticks = Math.max(1, base.seconds("boss_seconds", 3) >> Math.min(c.times++, 20));
                    c.heldUntil = now + ticks;
                    c.freeUntil = c.heldUntil + 40;
                }
                if (now < c.heldUntil) {
                    fast(e, f);
                }
            }
        }
    }

    private static final SurgeUser.Access BASE = new SurgeUser.Access(
            com.porcupinestudios.stormlight.StormlightArchive.id("none"), 0, false);

    private static void fast(Entity e, SurgeField f) {
        e.setDeltaMovement(Vec3.ZERO);
        e.makeStuckInBlock(f.look(), FAST);
        e.hurtMarked = e instanceof ServerPlayer; // a player's own client moves them
    }

    static void stagger(Entity e, int ticks) {
        e.setDeltaMovement(e.getDeltaMovement().scale(0.1));
        if (e instanceof LivingEntity l) {
            l.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, ticks, 3, false, false));
        }
    }
}
