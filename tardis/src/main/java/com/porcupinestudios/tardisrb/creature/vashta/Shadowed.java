package com.porcupinestudios.tardisrb.creature.vashta;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.porcupinestudios.tardisrb.creature.vashta.gear.ExpeditionSuit;
import io.netty.buffer.ByteBuf;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.common.NeoForge;

/**
 * The extra shadow. A swarm that touches a player in the dark sends part of itself along: a second, person-shaped
 * shadow that everyone can see (drawn by the client from {@link State}). It has patience, used up in the dark; when
 * it runs out it feeds until the player reaches light or dies. Bright light, long enough, starves it.
 */
public final class Shadowed {
    /**
     * A player's extra shadow.
     *
     * @param mass how much of a swarm it is; 0 for none
     * @param hive the hive it came from
     * @param used ticks of patience used up
     * @param starved ticks of bright light so far
     * @param angle which way it falls, in degrees
     */
    public record State(float mass, long hive, int used, int starved, float angle) {
        public static final State NONE = new State(0, 0, 0, 0, 0);
        public static final Codec<State> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.FLOAT.fieldOf("mass").forGetter(State::mass),
                Codec.LONG.optionalFieldOf("hive", 0L).forGetter(State::hive),
                Codec.INT.optionalFieldOf("used", 0).forGetter(State::used),
                Codec.INT.optionalFieldOf("starved", 0).forGetter(State::starved),
                Codec.FLOAT.optionalFieldOf("angle", 0F).forGetter(State::angle)).apply(i, State::new));
        public static final StreamCodec<ByteBuf, State> STREAM = StreamCodec.composite(ByteBufCodecs.FLOAT, State::mass,
                ByteBufCodecs.VAR_LONG, State::hive, ByteBufCodecs.VAR_INT, State::used, ByteBufCodecs.VAR_INT,
                State::starved, ByteBufCodecs.FLOAT, State::angle, State::new);

        public boolean none() {
            return mass <= 0;
        }
    }

    /** Ticks each player has lately spent in a swarm's reach. */
    private static final Map<UUID, Integer> CONTACT = new HashMap<>();

    private Shadowed() {}

    public static State get(Player player) {
        State s = player.getExistingDataOrNull(VashtaContent.SHADOW);
        return s == null ? State.NONE : s;
    }

    /** How far along it is: 0 none, 1 follows, 2 restless, 3 about to feed, 4 feeding. */
    public static int stage(State s) {
        if (s.none()) {
            return 0;
        }
        double share = s.used() / (double) VashtaTuning.get().latch().patience();
        return share >= 1 ? 4 : share >= 0.75 ? 3 : share >= 0.4 ? 2 : 1;
    }

    private static void set(ServerPlayer p, State s, boolean sync) {
        p.setData(VashtaContent.SHADOW, s);
        if (sync) {
            p.syncData(VashtaContent.SHADOW);
        }
    }

    /** A swarm has {@code p} in its reach, in the dark, for {@code ticks} more. */
    static void touch(ServerPlayer p, VashtaSwarm swarm, int ticks) {
        VashtaTuning.Latch t = VashtaTuning.get().latch();
        State s = get(p);
        if (!s.none()) {
            // it is already on them: standing in the swarm itself wears patience out faster
            set(p, new State(s.mass(), s.hive(), s.used() + ticks, 0, s.angle()), false);
            return;
        }
        int contact = CONTACT.merge(p.getUUID(), ticks, Integer::sum);
        double needed = t.contact() * (ExpeditionSuit.sealed(p) ? t.suitPatience() : 1);
        if (contact >= needed && latch(p, Math.min(t.mass(), swarm.mass()), swarm.hive())) {
            swarm.lose(Math.min(t.mass(), swarm.mass() - 1), null);
        }
    }

    /** Puts an extra shadow on a player. False if something kept it off. */
    public static boolean latch(ServerPlayer p, float mass, long hive) {
        if (!get(p).none() || NeoForge.EVENT_BUS.post(new VashtaEvent.Latch(p)).isCanceled()) {
            return false;
        }
        CONTACT.remove(p.getUUID());
        set(p, new State(Math.max(1, mass), hive, 0, 0, p.getRandom().nextFloat() * 360), true);
        p.serverLevel().playSound(null, p.blockPosition(), VashtaContent.LATCH.get(), SoundSource.HOSTILE, 1, 1);
        say(p, "latched", "Count the shadows. You have two.");
        VashtaContent.award(p, "count_the_shadows");
        return true;
    }

    /** Takes the shadow off a player; returns the mass it had. */
    public static float remove(ServerPlayer p) {
        float mass = get(p).mass();
        set(p, State.NONE, true);
        return mass;
    }

    /** Hard light on the shadow itself: as good as {@code ticks} more of bright light. */
    public static void shine(ServerPlayer p, int ticks) {
        State s = get(p);
        if (!s.none()) {
            set(p, new State(s.mass(), s.hive(), Math.max(0, s.used() - ticks), s.starved() + ticks, s.angle()), false);
            starvedOff(p);
        }
    }

    private static boolean starvedOff(ServerPlayer p) {
        if (get(p).starved() < VashtaTuning.get().latch().starve()) {
            return false;
        }
        remove(p);
        say(p, "starved", "It lets go. One shadow, yours.");
        VashtaContent.award(p, "one_shadow");
        return true;
    }

    static void tick(ServerPlayer p) {
        State s = get(p);
        if (s.none()) {
            // contact fades when nothing touches them
            if (p.tickCount % 10 == 0) {
                CONTACT.computeIfPresent(p.getUUID(), (id, c) -> c > 5 ? c - 5 : null);
            }
            return;
        }
        if (p.level().getDifficulty() == net.minecraft.world.Difficulty.PEACEFUL) {
            remove(p);
            return;
        }
        if (!Prey.edible(p)) {
            return;
        }
        VashtaTuning.Latch t = VashtaTuning.get().latch();
        boolean second = p.tickCount % 20 == 0;
        int used = s.used();
        int starved = s.starved();
        double light = Shade.light(p.level(), p.blockPosition());
        if (light <= VashtaTuning.get().light().shade()) {
            boolean sealed = ExpeditionSuit.sealed(p);
            used += !sealed || p.tickCount % Math.max(1, (int) Math.round(t.suitPatience())) == 0 ? 1 : 0;
            starved = Math.max(0, starved - 1);
            if (used >= t.patience()) {
                used = t.patience();
                if (p.tickCount % t.biteTicks() == 0) {
                    bite(p, t, sealed);
                }
            }
        } else if (light >= t.starveLight()) {
            starved++;
            used = Math.max(0, used - 1);
            set(p, new State(s.mass(), s.hive(), used, starved, s.angle()), false);
            if (starvedOff(p)) {
                return;
            }
        }
        if (second) {
            for (ItemEntity meat : p.level().getEntitiesOfClass(ItemEntity.class, p.getBoundingBox().inflate(2.5),
                    i -> i.getItem().is(Prey.MEAT))) {
                Prey.strip(meat);
                used = Math.max(0, used - t.meatPatience());
                break;
            }
        }
        if (!p.isAlive()) {
            return; // the bite killed them: VashtaContent.devoured has dealt with the shadow
        }
        State now = new State(s.mass(), s.hive(), used, starved, s.angle());
        int stage = stage(now);
        boolean changed = stage != stage(s);
        set(p, now, changed || second);
        if (changed && stage > stage(s)) {
            say(p, "stage." + stage, switch (stage) {
                case 2 -> "Your other shadow moved before you did.";
                case 3 -> "It is hungry. Get into the light!";
                default -> "It feeds!";
            });
            p.serverLevel().playSound(null, p.blockPosition(), VashtaContent.WHISPER.get(), SoundSource.HOSTILE,
                    0.6F + 0.2F * stage, 1.2F - 0.1F * stage);
        }
    }

    private static void bite(ServerPlayer p, VashtaTuning.Latch t, boolean sealed) {
        if (sealed && t.suitWear() > 0) {
            ExpeditionSuit.wear(p, t.suitWear());
        } else {
            p.hurt(Prey.damage(p.level()), t.bite());
        }
        p.serverLevel().playSound(null, p.blockPosition(), VashtaContent.STRIP.get(), SoundSource.HOSTILE, 0.8F, 1);
    }

    static void forget(UUID player) {
        CONTACT.remove(player);
    }

    static void say(ServerPlayer p, String key, String text) {
        p.displayClientMessage(Component.translatableWithFallback("tardis_rb.vashta." + key, text)
                .withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC), true);
    }

    /** The players in {@code level} with an extra shadow within {@code range} of {@code of}, themselves included. */
    public static List<ServerPlayer> near(ServerLevel level, Player of, double range) {
        return level.getPlayers(q -> !get(q).none() && q.distanceToSqr(of) <= range * range);
    }
}
