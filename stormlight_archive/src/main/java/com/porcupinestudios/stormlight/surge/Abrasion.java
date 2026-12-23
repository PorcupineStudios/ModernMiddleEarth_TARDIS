package com.porcupinestudios.stormlight.surge;

import com.porcupinestudios.stormlight.StormlightArchive;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Abrasion, friction at will. Sliding: the Radiant keeps their speed over any ground, gains it downhill, carves turns
 * and flies off ramps (moved by their client with {@link SlideMath}; the server pays). Slick ground: everyone else on
 * it loses their footing.
 */
public final class Abrasion {
    private static final ResourceLocation GLIDE = StormlightArchive.id("sliding");
    /** Until when each creature that slipped lies there. */
    private static final Map<Entity, Long> FALLEN = new WeakHashMap<>();

    private Abrasion() {}

    static boolean toggle(ServerPlayer player, SurgeState s, SurgeTier t) {
        if (s.sliding) {
            stop(player, s);
            return true;
        }
        if (player.isPassenger() || !Surges.pay(player, t.num("cost", 1))) {
            return false;
        }
        s.sliding = true;
        var step = player.getAttribute(Attributes.STEP_HEIGHT);
        if (step != null) { // slides up a block's step instead of stopping dead at it
            step.addOrUpdateTransientModifier(new AttributeModifier(GLIDE, 0.45, AttributeModifier.Operation.ADD_VALUE));
        }
        Surges.sendActive(player, s);
        return true;
    }

    static void stop(ServerPlayer player, SurgeState s) {
        var step = player.getAttribute(Attributes.STEP_HEIGHT);
        if (step != null) {
            step.removeModifier(GLIDE);
        }
        if (s.sliding) {
            s.sliding = false;
            Surges.sendActive(player, s);
        }
    }

    static void tick(ServerPlayer player, SurgeState s) {
        SurgeTier t = s.tier(Surge.ABRASION);
        if (!s.sliding || t == null) {
            return;
        }
        if (player.isPassenger() || player.tickCount % 20 == 0 && !Surges.pay(player, t.num("cost_per_second", 0.4))) {
            stop(player, s);
        }
    }

    static void boost(ServerPlayer player, SurgeState s) {
        SurgeTier t = s.tier(Surge.ABRASION);
        long now = player.level().getGameTime();
        if (!s.sliding || t == null || now < s.boostReady || !Surges.pay(player, t.num("boost_cost", 3))) {
            return;
        }
        s.boostReady = now + t.seconds("boost_cooldown_seconds", 1.5);
        SurgeNet.send(player, new SurgeNet.Boosted((float) t.num("boost", 0.45)));
        player.level().playSound(null, player.blockPosition(), SoundEvents.BREEZE_SLIDE, SoundSource.PLAYERS, 0.8f, 1.3f);
    }

    static boolean slick(ServerPlayer player, SurgeTier t) {
        ServerLevel level = player.serverLevel();
        HitResult hit = Surges.aim(player, t.num("slick_range", 12), Surges.CREATURES);
        if (hit.getType() == HitResult.Type.MISS || !Surges.pay(player, t.num("slick_cost", 8))) {
            return false;
        }
        BlockPos at = BlockPos.containing(hit.getLocation());
        double r = t.num("slick_radius", 3);
        SurgeFields.add(level, SurgeField.Kind.SLICK, new AABB(at).inflate(r, 1.5, r), at, t.seconds("slick_seconds", 8),
                player.getUUID(), t.num("fall_chance", 0.06), Blocks.AIR.defaultBlockState());
        level.playSound(null, at, SoundEvents.GLASS_PLACE, SoundSource.PLAYERS, 0.8f, 1.7f);
        return true;
    }

    /** One tick of slick ground under one creature: it glides on where it was going, and now and then falls. */
    static void slip(ServerLevel level, Entity e, SurgeField f) {
        ServerPlayer owner = level.getServer().getPlayerList().getPlayer(f.owner());
        if (!(e instanceof LivingEntity mob) || e instanceof LightDecoy || !e.onGround() || e.getUUID().equals(f.owner())
                || owner != null && Surges.ally(owner, e) || Adhesion.grip(e) == Adhesion.Grip.RIPS_FREE
                || e instanceof ServerPlayer p && (Surges.state(p).sliding || p.isCreative())) {
            return;
        }
        long now = level.getGameTime();
        boolean down = FALLEN.getOrDefault(e, 0L) > now;
        if (!(e instanceof ServerPlayer)) { // a player's client glides them itself
            Vec3 v = e.getDeltaMovement();
            double k = Math.hypot(v.x, v.z) < 0.35 ? 1.6 : 1;
            e.setDeltaMovement(v.x * k, v.y, v.z * k);
        }
        if (down) {
            if (mob instanceof Mob m) {
                m.getNavigation().stop();
            }
            return;
        }
        if (level.random.nextDouble() < f.strength()) {
            int ticks = SurgeData.tier(Surge.ABRASION, new SurgeUser.Access(StormlightArchive.id("none"), 0, false))
                    .seconds("fall_seconds", 1.5);
            FALLEN.put(e, now + ticks);
            Adhesion.stagger(e, ticks);
            SurgeNet.sendToLevel(level, new SurgeNet.Tumble(e.getId(), ticks));
        }
    }

    static boolean fallen(Entity e) {
        return FALLEN.getOrDefault(e, 0L) > e.level().getGameTime();
    }
}
