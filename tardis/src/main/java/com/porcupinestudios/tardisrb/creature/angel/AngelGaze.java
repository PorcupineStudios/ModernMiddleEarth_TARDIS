package com.porcupinestudios.tardisrb.creature.angel;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * What looking at angels does to the one who looks: eyes that dry until they blink, and the angel that gets into them.
 * Statues dry the eyes too, or they would be told apart by it.
 */
public final class AngelGaze {
    /** A player's eyes: how wet, whether an angel is in view, and what their client was last told. */
    private static final class Look {
        float wet = 1;
        boolean watching;
        int said = 11;
        /** What the client was last told; null: whatever it was before this world. */
        @javax.annotation.Nullable
        AngelNet.Gaze told;
    }

    private static final Map<UUID, Look> LOOKS = new HashMap<>();

    private AngelGaze() {}

    static void register() {
        NeoForge.EVENT_BUS.addListener((PlayerTickEvent.Post e) -> {
            if (e.getEntity() instanceof ServerPlayer p) {
                tick(p);
            }
        });
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedOutEvent e) -> {
            LOOKS.remove(e.getEntity().getUUID());
            AngelSight.forget(e.getEntity().getUUID());
        });
        // another world: the client starts afresh, and is told again
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerChangedDimensionEvent e) ->
                LOOKS.remove(e.getEntity().getUUID()));
    }

    /** How wet a player's eyes are (0: they blink). */
    public static float wet(ServerPlayer p) {
        Look l = LOOKS.get(p.getUUID());
        return l == null ? 1 : l.wet;
    }

    private static void tick(ServerPlayer p) {
        AngelTuning t = AngelTuning.get();
        ServerLevel level = p.serverLevel();
        Look l = LOOKS.computeIfAbsent(p.getUUID(), k -> new Look());
        long now = level.getGameTime();
        AngelSight.View view = AngelSight.view(p);
        boolean mortal = !p.isSpectator() && !p.getAbilities().invulnerable && p.isAlive();
        float image = AngelTouch.victim(p).image();
        List<LivingEntity> near = !mortal ? List.of() : level.getEntitiesOfClass(LivingEntity.class,
                p.getBoundingBox().inflate(t.eyes().range()), a -> a.getType().is(AngelContent.ANGELS));
        if (near.isEmpty() && l.wet >= 1 && image <= 0) {
            if (!AngelNet.Gaze.NOTHING.equals(l.told)) {
                tell(p, l, AngelNet.Gaze.NOTHING);
            }
            return;
        }
        l.watching = near.stream().anyMatch(a -> AngelSight.sees(p, a, t.eyes().range()));
        if (t.eyes().enabled() && mortal) {
            dry(p, l, view, t.eyes(), now);
        } else {
            l.wet = 1;
        }
        float next = mortal ? image(p, l, view, t.image(), near, image, now) : image;
        if (next != image) {
            p.setData(AngelContent.VICTIM, AngelTouch.victim(p).withImage(next));
        }
        int blink = (int) Math.max(0, AngelSight.view(p).blinkUntil() - now);
        AngelNet.Gaze gaze = new AngelNet.Gaze(!near.isEmpty() || l.wet < 1, l.watching, l.wet, next, blink);
        if (l.told == null || blink > l.told.blink() || p.tickCount % 3 == 0 && !gaze.equals(l.told)) {
            tell(p, l, gaze);
        }
    }

    private static void tell(ServerPlayer p, Look l, AngelNet.Gaze gaze) {
        l.told = gaze;
        PacketDistributor.sendToPlayer(p, gaze);
    }

    private static void dry(ServerPlayer p, Look l, AngelSight.View view, AngelTuning.Eyes e, long now) {
        boolean both = view.leftShut() && view.rightShut();
        boolean one = view.leftShut() != view.rightShut();
        float change;
        if (now < view.blinkUntil()) {
            return; // what a blink gives back it gave at once
        } else if (both) {
            change = 1F / e.closedTicks();
        } else if (one) {
            change = 1F / e.winkTicks();
        } else {
            change = l.watching ? -1F / e.dryTicks() : 1F / e.restTicks();
        }
        l.wet = Mth.clamp(l.wet + change, 0, 1);
        if (l.wet <= 0) {
            l.wet = e.afterBlink();
            AngelSight.blink(p, now + e.blinkTicks());
        }
    }

    /** The angel in the eye: takes hold while eyes meet, counts down, starves while both eyes are shut. */
    private static float image(ServerPlayer p, Look l, AngelSight.View view, AngelTuning.Image t,
            List<LivingEntity> near, float image, long now) {
        if (!t.enabled()) {
            return 0;
        }
        if (view.leftShut() && view.rightShut()) {
            float left = Math.max(0, image - 2F / t.starveTicks());
            if (image > 0 && left == 0) {
                l.said = 11;
                p.displayClientMessage(Component.translatable("tardis_angels.image_gone"), true);
            }
            return left;
        }
        if (image < 1) {
            boolean met = near.stream().anyMatch(a -> a instanceof WeepingAngel w && meets(p, w, t));
            float next = met ? image + 1F / t.stareTicks() : Math.max(0, image - 0.25F / t.stareTicks());
            if (next >= 1) {
                p.displayClientMessage(Component.translatable("tardis_angels.image_in"), true);
                p.level().playSound(null, p.blockPosition(), SoundEvents.WARDEN_HEARTBEAT, SoundSource.PLAYERS, 1, 0.6F);
                return 1;
            }
            return next;
        }
        float next = image + 1F / t.countdownTicks();
        int count = Mth.clamp((int) Math.ceil((2 - next) * 10), 0, 10);
        if (count < l.said) {
            // they don't know they are saying it: everyone near hears
            Component says = Component.translatable("tardis_angels.says", p.getDisplayName(),
                    Component.translatable("tardis_angels.count." + count)).withStyle(ChatFormatting.ITALIC);
            for (ServerPlayer o : p.serverLevel().players()) {
                if (o.distanceToSqr(p) < 32 * 32) {
                    o.sendSystemMessage(says);
                }
            }
        }
        l.said = count;
        if (next >= 2) {
            climbOut(p, t);
            l.said = 11;
            return 0;
        }
        return next;
    }

    /** Whether a player looks straight into a real angel's uncovered eyes, and it looks back. */
    private static boolean meets(ServerPlayer p, WeepingAngel a, AngelTuning.Image t) {
        if (a.isStatue() || !a.angelPose().eyesOpen() || AngelSight.view(p).blind(p.level().getGameTime())) {
            return false;
        }
        Vec3 eye = p.getEyePosition();
        Vec3 d = a.getEyePosition().subtract(eye);
        double len = d.length();
        if (len > t.range() || len < 1e-3 || d.dot(p.getViewVector(1)) / len < Math.cos(Math.toRadians(t.angle()))) {
            return false;
        }
        Vec3 face = Vec3.directionFromRotation(0, a.getYRot());
        return face.dot(d) < 0 && AngelSight.clear(a, eye, a.getEyePosition());
    }

    /** At nothing left to count, it is there. */
    static void climbOut(ServerPlayer p, AngelTuning.Image t) {
        ServerLevel level = p.serverLevel();
        WeepingAngel a = AngelContent.ANGEL.get().create(level);
        if (a == null) {
            return;
        }
        Vec3 look = Vec3.directionFromRotation(0, p.getYRot());
        Vec3 at = p.position();
        // in front of them if there is room, else on top of them
        for (double d = 2; d > 0; d -= 0.5) {
            Vec3 to = p.position().add(look.scale(d));
            if (level.noCollision(a, a.getDimensions(a.getPose()).makeBoundingBox(to))) {
                at = to;
                break;
            }
        }
        a.moveTo(at.x, at.y, at.z, p.getYRot() + 180, 0);
        a.setFed(t.born());
        a.wake();
        a.setAngelPose(AngelPose.SCREAMING);
        level.addFreshEntity(a);
        level.playSound(null, p.blockPosition(), SoundEvents.ENDERMAN_SCREAM, SoundSource.HOSTILE, 0.8F, 0.5F);
        AngelSight.blink(p, level.getGameTime() + AngelTuning.get().eyes().blinkTicks());
    }
}
