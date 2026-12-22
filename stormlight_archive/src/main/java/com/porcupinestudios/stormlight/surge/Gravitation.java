package com.porcupinestudios.stormlight.surge;

import com.porcupinestudios.stormlight.StormlightArchive;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Gravitation. The Basic Lashing turns which way a Radiant falls: toward where they look, faster with each Lashing
 * added the same way; against a surface they walk on it. The Reverse Lashing makes a point that things fall toward. The
 * server pays and takes the world's own pull away; the player's client does the falling ({@code client/surge}).
 */
public final class Gravitation {
    static final ResourceLocation WEIGHTLESS = StormlightArchive.id("lashed");

    private Gravitation() {}

    static boolean lash(ServerPlayer player, SurgeState s, SurgeTier t) {
        if (player.isPassenger() || !Surges.pay(player, t.num("cost", 2))) {
            return false;
        }
        Vec3 to = player.getLookAngle();
        boolean same = s.lash != null && s.lash.dot(to) > 0.9;
        s.lashings = same ? Math.min(t.count("max_lashings", 1), s.lashings + 1) : 1;
        s.lash = to;
        var gravity = player.getAttribute(Attributes.GRAVITY);
        if (gravity != null) {
            gravity.addOrUpdateTransientModifier(new AttributeModifier(WEIGHTLESS, -1,
                    AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
        }
        player.stopFallFlying();
        player.level().playSound(null, player.blockPosition(), SoundEvents.ILLUSIONER_CAST_SPELL, SoundSource.PLAYERS, 0.6f,
                1 + 0.15f * s.lashings);
        Surges.sendActive(player, s);
        return true;
    }

    static void release(ServerPlayer player, SurgeState s) {
        var gravity = player.getAttribute(Attributes.GRAVITY);
        if (gravity != null) {
            gravity.removeModifier(WEIGHTLESS);
        }
        if (s.lash != null) {
            s.lash = null;
            s.lashings = 0;
            Surges.sendActive(player, s);
        }
    }

    static void tick(ServerPlayer player, SurgeState s) {
        SurgeTier t = s.tier(Surge.GRAVITATION);
        if (s.lash == null || t == null) {
            return;
        }
        player.resetFallDistance();
        if (player.isPassenger() || player.tickCount % 20 == 0
                && !Surges.pay(player, t.num("cost_per_second", 1) * s.lashings)) {
            release(player, s);
        }
    }

    static boolean pull(ServerPlayer player, SurgeTier t) {
        ServerLevel level = player.serverLevel();
        HitResult hit = Surges.aim(player, t.num("pull_range", 24), Surges.CREATURES);
        if (hit.getType() == HitResult.Type.MISS || !Surges.pay(player, t.num("pull_cost", 10))) {
            return false;
        }
        double r = t.num("pull_radius", 6);
        BlockPos at = BlockPos.containing(hit.getLocation());
        SurgeFields.end(level, f -> f.kind() == SurgeField.Kind.PULL && f.owner().equals(player.getUUID()));
        SurgeFields.add(level, SurgeField.Kind.PULL, new AABB(at).inflate(r), at, t.seconds("pull_seconds", 6),
                player.getUUID(), t.num("pull_strength", 0.09), Blocks.AIR.defaultBlockState());
        level.playSound(null, at, SoundEvents.ILLUSIONER_PREPARE_MIRROR, SoundSource.PLAYERS, 1, 0.7f);
        return true;
    }

    /** One tick of a pull on one thing in it. The Radiant who made it and the biggest creatures don't feel it. */
    static void drawIn(Entity e, SurgeField f) {
        if (e.getUUID().equals(f.owner()) || Adhesion.grip(e) == Adhesion.Grip.RIPS_FREE) {
            return;
        }
        Vec3 to = Vec3.atCenterOf(f.pos()).subtract(e.getBoundingBox().getCenter());
        double d = to.length();
        double reach = f.box().getXsize() / 2;
        if (d < 0.6 || d > reach) {
            return;
        }
        Vec3 dir = to.scale(1 / d);
        if (e instanceof Projectile) {
            if (e instanceof AbstractArrow && e.getDeltaMovement().lengthSqr() < 1e-4) {
                return; // stuck in something already
            }
            // bends its flight round, keeping its speed
            double speed = e.getDeltaMovement().length();
            double turn = SurgeData.tier(Surge.GRAVITATION, new SurgeUser.Access(StormlightArchive.id("none"), 0, false))
                    .num("pull_projectiles", 0.45);
            e.setDeltaMovement(e.getDeltaMovement().normalize().scale(1 - turn).add(dir.scale(turn)).normalize().scale(speed));
        } else {
            double k = Adhesion.grip(e) == Adhesion.Grip.HELD ? 1 : 0.5;
            e.push(dir.x * f.strength() * k, dir.y * f.strength() * k + (dir.y > 0 ? 0.04 : 0), dir.z * f.strength() * k);
            e.resetFallDistance();
        }
        e.hurtMarked = true;
    }
}
