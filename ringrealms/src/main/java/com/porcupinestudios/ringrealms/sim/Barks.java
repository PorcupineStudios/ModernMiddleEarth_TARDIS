package com.porcupinestudios.ringrealms.sim;

import com.porcupinestudios.ringrealms.RingRealms;
import com.porcupinestudios.ringrealms.body.ColonistEntity;
import com.porcupinestudios.ringrealms.def.BarkDef;
import com.porcupinestudios.ringrealms.def.Defs;
import com.porcupinestudios.ringrealms.def.Settings;
import com.porcupinestudios.ringrealms.rules.Mood;
import com.porcupinestudios.ringrealms.state.Colonies;
import com.porcupinestudios.ringrealms.state.Colonist;
import com.porcupinestudios.ringrealms.state.Colony;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Colonists speak (audit B2): now and then a body near a player says a line picked from its thoughts, traits, race,
 * job and mood ({@code ringrealms/bark/*.json}); a colonist greets the owner coming near; and bodies near a colony
 * event react to it (a death, a newcomer, a new level). Lines show over the head for {@code life.bark_show_ticks}
 * ({@code client/BarkBubbles}). Barks only show: they read the colony and never change it, and use the bodies' own
 * random, never the simulation's, so a watched colony comes out the same as an unwatched one.
 */
public final class Barks {
    /** A line over a body's head: {@code key} with {@code args} (player, other colonist), for {@code ticks}. */
    public record Payload(int entity, String key, List<String> args, int ticks) implements CustomPacketPayload {
        public static final Type<Payload> TYPE = new Type<>(RingRealms.id("bark"));
        public static final StreamCodec<FriendlyByteBuf, Payload> CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, Payload::entity,
                ByteBufCodecs.stringUtf8(128), Payload::key,
                ByteBufCodecs.stringUtf8(64).apply(ByteBufCodecs.list(4)), Payload::args,
                ByteBufCodecs.VAR_INT, Payload::ticks,
                Payload::new);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    /** What was said last, by colonist (tests read it): the lang key and the game time. */
    public record Said(String key, long tick) {}

    private static final Map<UUID, Long> QUIET_UNTIL = new HashMap<>();
    private static final Map<UUID, Long> GREETED = new HashMap<>();
    private static final Map<UUID, Said> LAST = new HashMap<>();

    private Barks() {}

    public static void register() {
        NeoForge.EVENT_BUS.addListener((ServerTickEvent.Post e) -> tick(e.getServer()));
    }

    /** The last line a colonist said, if any. */
    public static Said last(UUID colonist) {
        return LAST.get(colonist);
    }

    public static void forget(Colony colony) {
        for (Colonist c : colony.colonists) {
            QUIET_UNTIL.remove(c.id());
            GREETED.remove(c.id());
            LAST.remove(c.id());
        }
    }

    private static void tick(MinecraftServer server) {
        var life = Defs.settings().life();
        long now = server.overworld().getGameTime();
        if (now % Math.max(1, life.barkTicks()) != 0) {
            return;
        }
        for (Colony colony : new ArrayList<>(Colonies.get(server).all())) {
            if (!colony.seen) {
                continue;
            }
            ServerLevel level = server.getLevel(colony.charter.dimension());
            if (level == null) {
                continue;
            }
            List<Vec3> watchers = new ArrayList<>();
            Vec3 owner = null;
            for (ServerPlayer p : level.players()) {
                if (!p.isSpectator()) {
                    watchers.add(p.position());
                    if (p.getUUID().equals(colony.charter.owner())) {
                        owner = p.position();
                    }
                }
            }
            chatter(level, colony, watchers, owner, ownerName(server, colony));
        }
    }

    private static String ownerName(MinecraftServer server, Colony colony) {
        ServerPlayer p = server.getPlayerList().getPlayer(colony.charter.owner());
        return p == null ? "" : p.getGameProfile().getName();
    }

    /**
     * One round of talk: bodies within {@code bark_radius} of a watcher may speak, the owner within
     * {@code greet_radius} is greeted. Tests call it with their own watchers. Returns how many spoke.
     */
    public static int chatter(ServerLevel level, Colony colony, List<Vec3> watchers, Vec3 owner, String ownerName) {
        var life = Defs.settings().life();
        long now = level.getGameTime();
        long dayTime = level.getServer().overworld().getDayTime();
        int spoke = 0;
        boolean greeted = false;
        for (Colonist c : colony.living()) {
            if (spoke >= Math.max(1, life.maxSpeakers())) {
                break;
            }
            if (!(Bodies.body(level, colony, c.id()) instanceof ColonistEntity body)) {
                continue;
            }
            if (QUIET_UNTIL.getOrDefault(c.id(), Long.MIN_VALUE) > now) {
                continue;
            }
            boolean near = false;
            for (Vec3 w : watchers) {
                near |= w.distanceToSqr(body.position()) <= (double) life.barkRadius() * life.barkRadius();
            }
            if (!near) {
                continue;
            }
            RandomSource random = body.getRandom();
            BarkDef pick = null;
            Colonist odd = Taken.oddNeighbour(colony, c);
            if (!greeted && owner != null
                    && owner.distanceToSqr(body.position()) <= (double) life.greetRadius() * life.greetRadius()
                    && now - GREETED.getOrDefault(c.id(), Long.MIN_VALUE / 2) >= life.greetCooldown()) {
                pick = pick(colony, c, dayTime, now, random, b -> b.greet() && b.event().isEmpty());
                if (pick != null) {
                    // one greeting answers for the whole group around the owner, not a chorus
                    greeted = true;
                    for (Colonist o : colony.living()) {
                        if (Bodies.body(level, colony, o.id()) instanceof ColonistEntity ob
                                && owner.distanceToSqr(ob.position()) <= (double) life.greetRadius() * life.greetRadius()) {
                            GREETED.put(o.id(), now);
                        }
                    }
                }
            }
            if (pick == null && random.nextDouble() < life.barkChance()) {
                pick = pick(colony, c, dayTime, now, random, b -> !b.greet() && (b.event().isEmpty()
                        || odd != null && b.event().get().equals(Events.ODD)));
            }
            if (pick != null) {
                boolean aboutOdd = pick.event().isPresent();
                say(level, body, c, pick, ownerName, aboutOdd ? odd.name() : "", random);
                spoke++;
            }
        }
        return spoke;
    }

    /**
     * Bodies near a colony event react to it: up to three of those within {@code react_radius} of the Hall or of the
     * colonist it is about. Only for a colony being watched; nothing else follows from it.
     */
    static void react(MinecraftServer server, Colony colony, ResourceLocation type, Colonist about) {
        if (!colony.seen || server == null) {
            return;
        }
        ServerLevel level = server.getLevel(colony.charter.dimension());
        if (level == null) {
            return;
        }
        var life = Defs.settings().life();
        long now = level.getGameTime();
        long dayTime = server.overworld().getDayTime();
        Vec3 at = colony.hall().getCenter();
        if (about != null && Bodies.body(level, colony, about.id()) instanceof ColonistEntity b) {
            at = b.position();
        }
        String who = about == null ? "" : about.name();
        final Vec3 centre = at;
        List<ColonistEntity> near = new ArrayList<>();
        for (Colonist c : colony.living()) {
            if (Bodies.body(level, colony, c.id()) instanceof ColonistEntity b
                    && (b.position().distanceToSqr(centre) <= (double) life.reactRadius() * life.reactRadius()
                    || b.position().distanceToSqr(colony.hall().getCenter())
                            <= (double) life.reactRadius() * life.reactRadius())) {
                near.add(b);
            }
        }
        near.sort(Comparator.comparingDouble(b -> b.position().distanceToSqr(centre)));
        int n = 0;
        for (ColonistEntity b : near) {
            if (n >= 3) {
                break;
            }
            Colonist c = b.colonist().orElse(null);
            if (c == null) {
                continue;
            }
            boolean self = about != null && c.id().equals(about.id());
            BarkDef pick = pick(colony, c, dayTime, now, b.getRandom(), d -> d.event().map(type::equals).orElse(false)
                    && d.self().map(s -> s == self).orElse(true));
            if (pick != null) {
                say(level, b, c, pick, ownerName(server, colony), who, b.getRandom());
                n++;
            }
        }
    }

    interface Filter {
        boolean test(BarkDef b);
    }

    /** A bark for this colonist now, by weight among those that fit, or null. */
    static BarkDef pick(Colony colony, Colonist c, long dayTime, long now, RandomSource random, Filter filter) {
        List<BarkDef> fit = new ArrayList<>();
        double total = 0;
        List<String> held = null;
        Settings s = Defs.settings();
        double mood = ColonySim.mood(colony, c, now, s);
        String activity = Schedules.activity(c, dayTime).name().toLowerCase(Locale.ROOT);
        for (BarkDef b : Defs.BARKS.entries().values()) {
            if (b.lines().isEmpty() || b.weight() <= 0 || !filter.test(b)) {
                continue;
            }
            if (!b.races().isEmpty() && !b.races().contains(c.who.race())) {
                continue;
            }
            if (b.trait().isPresent() && !c.traits.contains(b.trait().get())) {
                continue;
            }
            if (b.job().isPresent() && !b.job().get().equals(c.job)) {
                continue;
            }
            if (b.state().isPresent() && !b.state().get().equals(c.state)) {
                continue;
            }
            if (b.activity().isPresent() && !b.activity().get().equals(activity)) {
                continue;
            }
            if (b.moodBelow().isPresent() && mood >= b.moodBelow().get()
                    || b.moodAbove().isPresent() && mood <= b.moodAbove().get()) {
                continue;
            }
            if (b.thought().isPresent()) {
                if (held == null) {
                    held = ColonySim.held(colony, c, now).stream().map(Mood.Held::id).toList();
                }
                if (!held.contains(b.thought().get().toString())) {
                    continue;
                }
            }
            fit.add(b);
            total += b.weight();
        }
        double roll = random.nextDouble() * total;
        for (BarkDef b : fit) {
            roll -= b.weight();
            if (roll <= 0) {
                return b;
            }
        }
        return fit.isEmpty() ? null : fit.get(fit.size() - 1);
    }

    private static void say(ServerLevel level, ColonistEntity body, Colonist c, BarkDef bark, String player,
            String other, RandomSource random) {
        var life = Defs.settings().life();
        String key = bark.lines().get(random.nextInt(bark.lines().size()));
        long now = level.getGameTime();
        QUIET_UNTIL.put(c.id(), now + life.barkCooldown());
        LAST.put(c.id(), new Said(key, now));
        PacketDistributor.sendToPlayersTrackingEntity(body, new Payload(body.getId(), key, List.of(player, other),
                life.barkShowTicks()));
        bark.sound().ifPresent(id -> BuiltInRegistries.SOUND_EVENT.getOptional(id).ifPresent(sound ->
                level.playSound(null, body.getX(), body.getY(), body.getZ(), sound,
                        net.minecraft.sounds.SoundSource.NEUTRAL, 0.6f, 0.9f + random.nextFloat() * 0.2f)));
    }
}
