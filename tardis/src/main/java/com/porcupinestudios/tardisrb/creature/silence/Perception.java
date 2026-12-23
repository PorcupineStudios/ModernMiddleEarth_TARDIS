package com.porcupinestudios.tardisrb.creature.silence;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Predicate;
import net.minecraft.core.GlobalPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.core.Holder;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Who sees which Silent, and the forgetting. Worked out on the server from where each player looks: a Silent within
 * {@code sight.view_angle} of a player's view with nothing solid between is seen, and {@code sight.forget_ticks} after
 * the last one leaves their sight the whole encounter is gone: the words, the wounds, the fact of it. What remains is
 * evidence the player set up beforehand (a recorder, a trap camera's photograph) and the suggestion they were given.
 * Mostly it doesn't come to looking away: a glimpse is enough to lose the time as well ({@link LostTime}).
 *
 * <p>Players who {@link #remembers remember} (an eye drive, a photograph in hand; other systems add their own with
 * {@link #rememberIf}) lose nothing.
 */
public final class Perception {
    /** One player's encounter while it lasts. Never saved: leaving the game is looking away too. */
    static final class Witness {
        final long since;
        long last;
        float wounds;
        int most;
        double nearest = Double.MAX_VALUE;
        GlobalPos where;
        ResourceLocation suggestion;
        boolean order;

        Witness(long now) {
            since = now;
            last = now;
        }
    }

    private static final Map<UUID, Witness> WITNESSES = new HashMap<>();
    private static final List<Predicate<ServerPlayer>> REMEMBERERS = new CopyOnWriteArrayList<>();

    private Perception() {}

    /** Adds a way of remembering Silents (an implant, a potion, a race's nature...). */
    public static void rememberIf(Predicate<ServerPlayer> test) {
        REMEMBERERS.add(test);
    }

    /** Whether this player keeps their memory of Silents. */
    public static boolean remembers(ServerPlayer player) {
        for (Predicate<ServerPlayer> p : REMEMBERERS) {
            if (p.test(player)) {
                return true;
            }
        }
        return false;
    }

    /** Whether a player is looking at a Silent right now (as far as the last check knows). */
    public static boolean witnessing(ServerPlayer player) {
        return WITNESSES.containsKey(player.getUUID());
    }

    static Witness witness(ServerPlayer player) {
        return WITNESSES.get(player.getUUID());
    }

    /** Whether {@code target} is in {@code player}'s view with a clear line to its head or middle. */
    public static boolean sees(ServerPlayer player, LivingEntity target) {
        SilenceTuning.Sight s = SilenceTuning.get().sight();
        if (player.isSpectator() || player.isSleeping() || !player.isAlive() || target.isInvisible()
                || player.level() != target.level() || player.distanceToSqr(target) > s.range() * s.range()) {
            return false;
        }
        Vec3 eye = player.getEyePosition();
        double cos = Math.cos(Math.toRadians(s.viewAngle()));
        for (double h : new double[] {0.9, 0.5}) {
            Vec3 to = target.position().add(0, target.getBbHeight() * h, 0);
            if (inView(player, eye, to, cos) && clear(player, eye, to)) {
                return true;
            }
        }
        return false;
    }

    private static boolean inView(ServerPlayer player, Vec3 eye, Vec3 to, double cos) {
        Vec3 d = to.subtract(eye);
        double len = d.length();
        return len < 0.5 || d.dot(player.getViewVector(1)) / len >= cos;
    }

    private static boolean clear(ServerPlayer player, Vec3 eye, Vec3 to) {
        // VISUAL: glass and leaves don't hide anything
        return player.level().clip(new ClipContext(eye, to, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, player))
                .getType() == HitResult.Type.MISS;
    }

    /** Whether a spot is in any player's view (a Silent never appears or vanishes where someone looks). */
    public static boolean spotSeen(ServerLevel level, Vec3 spot, double within) {
        double cos = Math.cos(Math.toRadians(SilenceTuning.get().sight().viewAngle()));
        for (ServerPlayer p : level.players()) {
            if (!p.isSpectator() && p.distanceToSqr(spot) < within * within) {
                Vec3 eye = p.getEyePosition();
                for (double h : new double[] {0.3, 1.8}) {
                    Vec3 to = spot.add(0, h, 0);
                    if (inView(p, eye, to, cos) && clear(p, eye, to)) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    static void tick(MinecraftServer server) {
        if (server.getTickCount() % 2 != 0) {
            return;
        }
        for (ServerPlayer p : List.copyOf(server.getPlayerList().getPlayers())) {
            look(p);
        }
    }

    /** One look round by one player. Public to the package so tests can drive it. */
    static void look(ServerPlayer p) {
        Set<SilentEntity> near = SilentEntity.in(p.serverLevel());
        Witness w = WITNESSES.get(p.getUUID());
        if (near.isEmpty() && w == null || LostTime.gone(p)) {
            return;
        }
        long now = p.serverLevel().getGameTime();
        List<SilentEntity> seen = new ArrayList<>();
        for (SilentEntity s : List.copyOf(near)) {
            if (!s.isAlive() || !sees(p, s)) {
                continue;
            }
            seen.add(s);
            if (w == null) {
                w = new Witness(now);
                WITNESSES.put(p.getUUID(), w);
                Evidence.begin(p);
            }
            w.last = now;
            double d = p.distanceTo(s);
            if (d < w.nearest) {
                w.nearest = d;
                w.where = GlobalPos.of(p.level().dimension(), s.blockPosition());
            }
            s.seenBy(p);
        }
        if (w != null) {
            w.most = Math.max(w.most, seen.size());
            if (!seen.isEmpty() && now - w.since >= SilenceTuning.get().wake().glimpseTicks()
                    && LostTime.takes(p, seen)) {
                LostTime.begin(p, seen);
            } else if (seen.isEmpty() && now - w.last >= SilenceTuning.get().sight().forgetTicks()) {
                forget(p);
            }
        }
    }

    /** Ends a player's encounter: writes the evidence, arms the suggestion, takes the rest away. */
    static void forget(ServerPlayer p) {
        Witness w = WITNESSES.remove(p.getUUID());
        if (w == null) {
            return;
        }
        SilenceTuning t = SilenceTuning.get();
        SilenceMemory m = Silence.memory(p);
        m.encounters++;
        m.addAttention(-t.haunt().encounterCost());
        Evidence.end(p, w);
        boolean remembers = remembers(p);
        if (w.suggestion != null && !remembers) {
            Suggestions.arm(p, w.suggestion, w.where);
        }
        if (!remembers) {
            SilenceNet.forget(p, t.sight().forgetWounds() ? w.wounds : 0,
                    LostTime.gone(p) ? t.wake().darkTicks() : 0);
        }
    }

    /** The player left or died: nothing to tell them, but the encounter is over. */
    static void drop(ServerPlayer p) {
        WITNESSES.remove(p.getUUID());
    }

    static void clear() {
        WITNESSES.clear();
    }

    /** Says a line to everyone who can see this Silent; a player who remembers gets it in chat to keep. */
    static void say(SilentEntity who, String line, int ticks) {
        for (ServerPlayer p : who.watchers()) {
            tell(p, line, ticks);
        }
        sound(who, Silence.VOICE.get(), 1, 0.9F + who.getRandom().nextFloat() * 0.2F);
    }

    static void tell(ServerPlayer p, String line, int ticks) {
        SilenceNet.speak(p, line, ticks);
        if (remembers(p)) {
            p.sendSystemMessage(Component.translatable("silence.tardis_rb.said", Component.translatable(line)));
        }
    }

    /** A sound only those who see it hear (you can't remember hearing it otherwise). */
    static void sound(SilentEntity who, SoundEvent sound, float volume, float pitch) {
        for (ServerPlayer p : who.watchers()) {
            p.connection.send(new ClientboundSoundPacket(Holder.direct(sound), SoundSource.HOSTILE, who.getX(),
                    who.getEyeY(), who.getZ(), volume, pitch, who.getRandom().nextLong()));
        }
    }

    /** Players now in an encounter, for commands and tests. */
    static List<UUID> witnesses() {
        return new ArrayList<>(WITNESSES.keySet());
    }
}
