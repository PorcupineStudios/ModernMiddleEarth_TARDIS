package com.porcupinestudios.ringbearer.api.scry;

import com.porcupinestudios.ringbearer.api.history.HistoryEntry;
import com.porcupinestudios.ringbearer.api.history.HistoryLog;
import io.netty.buffer.ByteBuf;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.level.biome.Biome;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/**
 * Seeing far places, on the server, for every {@link ScryArt}. A gaze has a target: a place, a player, or another
 * player's focus (a named stone). Places and players who aren't linked are seen vaguely: a coarse, shifting view,
 * nameless figures, a player's view centred somewhere near them. A linked player is seen clearly and told they are
 * looked upon; if they gaze back they resist, and the two fight a battle of wills ({@link WillBattle}). The winner
 * sees the loser clearly for a while; the loser is thrown out, hurt and can't gaze for a while. An art may have a
 * rival that seizes gazes (a battle against the server), which makes it worth using, and risky, in singleplayer too;
 * beating it makes every vision clear for a while.
 *
 * <p>Sessions and battles live only in memory: they end when the server stops. How: {@code api/docs/scrying.md}.
 */
public final class Scrying {
    public enum Kind { PLACE, PLAYER, FOCUS }

    /** What a gaze looks at: a place's id, a player's UUID or a focus's id. */
    public record Target(Kind kind, String id) {
        public static final StreamCodec<ByteBuf, Target> CODEC = StreamCodec.composite(
                ByteBufCodecs.idMapper(i -> Kind.values()[Math.floorMod(i, Kind.values().length)], Kind::ordinal),
                Target::kind, ByteBufCodecs.stringUtf8(256), Target::id, Target::new);

        public static Target player(UUID id) {
            return new Target(Kind.PLAYER, id.toString());
        }
    }

    /** A battle of wills; {@code attacker} is empty when it is a {@link ScryArt.Rival}. */
    static final class Battle {
        final WillBattle will;
        final Optional<UUID> attacker;
        final UUID defender;
        final Where where;
        final ScryArt art;
        final Optional<ScryArt.Rival> rival;
        boolean rivalMissed;

        Battle(WillBattle will, Optional<UUID> attacker, UUID defender, Where where, ScryArt art,
                Optional<ScryArt.Rival> rival) {
            this.will = will;
            this.attacker = attacker;
            this.defender = defender;
            this.where = where;
            this.art = art;
            this.rival = rival;
        }
    }

    /** Where a battle began, for the history log. */
    record Where(net.minecraft.resources.ResourceKey<net.minecraft.world.level.Level> level, BlockPos pos) {}

    static final class Session {
        final UUID gazer;
        final ScryArt art;
        final ScryArt.Focus focus;
        Target target;
        long nextRefresh;
        Battle battle;
        WillBattle.Side side;
        long clearUntil;
        boolean announced;
        final int seed;
        final double offX;
        final double offZ;

        Session(UUID gazer, ScryArt art, ScryArt.Focus focus, Target target, int seed, double offX, double offZ) {
            this.gazer = gazer;
            this.art = art;
            this.focus = focus;
            this.target = target;
            this.seed = seed;
            this.offX = offX;
            this.offZ = offZ;
        }
    }

    /** Where a target is now and whether it is linked (seen clearly). */
    record Sight(ServerLevel level, double x, double z, Optional<ServerPlayer> player, boolean linked,
            Component label) {}

    private static final Map<UUID, Session> SESSIONS = new HashMap<>();
    private static final List<Battle> BATTLES = new ArrayList<>();
    private static final Map<UUID, Long> COOLDOWN = new HashMap<>();
    private static final Map<UUID, Long> CLARITY = new HashMap<>();

    private static final Map<ResourceLocation, ScryArt> ARTS = new ConcurrentHashMap<>();

    private Scrying() {}

    /** Adds an art of scrying (at start-up). */
    public static void register(ScryArt art) {
        ARTS.put(art.id(), art);
    }

    public static Optional<ScryArt> art(ResourceLocation id) {
        return Optional.ofNullable(ARTS.get(id));
    }

    public static void register(IEventBus modBus) {
        ScryNet.register(modBus);
        NeoForge.EVENT_BUS.addListener((ServerTickEvent.Post e) -> tick(e.getServer()));
        NeoForge.EVENT_BUS.addListener((ServerStoppedEvent e) -> {
            SESSIONS.clear();
            BATTLES.clear();
            COOLDOWN.clear();
            CLARITY.clear();
        });
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedOutEvent e) -> {
            if (e.getEntity() instanceof ServerPlayer p) {
                stop(p);
            }
        });
    }

    private static long now(MinecraftServer server) {
        return server.overworld().getGameTime();
    }

    static Optional<Session> session(ServerPlayer p) {
        return Optional.ofNullable(SESSIONS.get(p.getUUID()));
    }

    /** Whether this player is in a battle of wills now. */
    public static boolean inBattle(ServerPlayer p) {
        return session(p).map(s -> s.battle != null && !s.battle.will.over()).orElse(false);
    }

    /** How the battle stands for this player: their lead from -1 (losing) to 1 (winning); empty if not battling. */
    public static Optional<Double> lead(ServerPlayer p) {
        return session(p).filter(s -> s.battle != null).map(s -> s.side == WillBattle.Side.ATTACKER
                ? s.battle.will.balance() : -s.battle.will.balance());
    }

    /** Ticks before the player may use a stone again. */
    public static long cooldown(ServerPlayer p) {
        return Math.max(0, COOLDOWN.getOrDefault(p.getUUID(), 0L) - now(p.server));
    }

    /**
     * The player takes up an art: resists a gaze turned on them, else opens the list of what to see.
     *
     * @param with readies what they gaze with, called only if they may gaze now (a crafted stone is bound here)
     */
    public static void use(ServerPlayer p, ScryArt art, Supplier<Optional<ScryArt.Focus>> with) {
        long wait = cooldown(p);
        if (wait > 0) {
            p.displayClientMessage(art.say(ScryArt.Line.COOLDOWN, (wait + 19) / 20).copy()
                    .withStyle(ChatFormatting.DARK_PURPLE), true);
            return;
        }
        Optional<ScryArt.Focus> focus = with.get();
        if (focus.isEmpty()) {
            return;
        }
        if (inBattle(p)) {
            ScryNet.sendBattle(p);
            return;
        }
        Optional<Session> watcher = linkedWatcher(p, art);
        if (watcher.isPresent()) {
            ServerPlayer attacker = p.server.getPlayerList().getPlayer(watcher.get().gazer);
            if (attacker != null) {
                resist(attacker, p);
                return;
            }
        }
        ScryNet.openTargets(p, art, focus.get());
    }

    /** {@link #use(ServerPlayer, ScryArt, Supplier)} with whatever the player's focus is. */
    public static void use(ServerPlayer p, ScryArt art) {
        use(p, art, () -> art.focus(p));
    }

    /** A gaze of this art at this player, linked and not yet fought over. */
    static Optional<Session> linkedWatcher(ServerPlayer p, ScryArt art) {
        for (Session s : SESSIONS.values()) {
            if (s.battle == null && s.art == art && !s.gazer.equals(p.getUUID())) {
                ServerPlayer gazer = p.server.getPlayerList().getPlayer(s.gazer);
                if (gazer != null) {
                    Sight sight = resolve(gazer, s);
                    if (sight != null && sight.linked() && sight.player().filter(p::equals).isPresent()) {
                        return Optional.of(s);
                    }
                }
            }
        }
        return Optional.empty();
    }

    /** Starts (or retargets) the player's gaze. Returns false if they can't use this art, or must wait. */
    public static boolean start(ServerPlayer gazer, ResourceLocation artId, Target target) {
        ScryArt art = ARTS.get(artId);
        Optional<ScryArt.Focus> focus = art == null ? Optional.empty() : art.focus(gazer);
        if (focus.isEmpty() || cooldown(gazer) > 0) {
            return false;
        }
        Session old = SESSIONS.get(gazer.getUUID());
        if (old != null && old.battle != null && !old.battle.will.over()) {
            old.target = target; // fighting: the battle goes on, only the view changes
            old.nextRefresh = 0;
            return true;
        }
        ScrySettings settings = art.settings(gazer);
        var random = gazer.getRandom();
        double angle = random.nextDouble() * Math.PI * 2;
        double off = settings.vagueOffset() * Math.sqrt(random.nextDouble());
        Session s = new Session(gazer.getUUID(), art, focus.get(), target, random.nextInt(),
                Math.cos(angle) * off, Math.sin(angle) * off);
        SESSIONS.put(gazer.getUUID(), s);
        art.rival(gazer, s.focus).ifPresent(rival -> seize(gazer, s, rival));
        refresh(gazer, s, now(gazer.server));
        return true;
    }

    /** Ends the player's gaze; a battle they are in is lost. */
    public static void stop(ServerPlayer gazer) {
        Session s = SESSIONS.remove(gazer.getUUID());
        if (s != null && s.battle != null && !s.battle.will.over()) {
            s.battle.will.forfeit(s.side);
            finish(gazer.server, s.battle);
        }
    }

    /** The player pushes in their battle (on the pulse to count). */
    public static void push(ServerPlayer p) {
        Session s = SESSIONS.get(p.getUUID());
        if (s == null || s.battle == null || s.battle.will.over()) {
            return;
        }
        s.battle.will.push(s.side, now(p.server));
        sendBattle(p.server, s.battle);
        if (s.battle.will.over()) {
            finish(p.server, s.battle);
        }
    }

    /** {@code defender} gazes back against {@code attacker}'s gaze: a battle of wills begins. */
    public static void resist(ServerPlayer attacker, ServerPlayer defender) {
        Session a = SESSIONS.get(attacker.getUUID());
        Optional<ScryArt.Focus> focus = a == null ? Optional.empty() : a.art.focus(defender);
        if (focus.isEmpty() || a.battle != null) {
            return;
        }
        long now = now(attacker.server);
        ScryArt art = a.art;
        Battle b = new Battle(new WillBattle(art.settings(attacker).battle().rules(), now, will(attacker, art, a.focus),
                will(defender, art, focus.get())), Optional.of(attacker.getUUID()), defender.getUUID(),
                new Where(defender.level().dimension(), defender.blockPosition()), art, Optional.empty());
        BATTLES.add(b);
        a.battle = b;
        a.side = WillBattle.Side.ATTACKER;
        Session d = SESSIONS.get(defender.getUUID());
        if (d == null || d.battle != null || d.art != art) {
            d = new Session(defender.getUUID(), art, focus.get(), Target.player(attacker.getUUID()),
                    defender.getRandom().nextInt(), 0, 0);
            SESSIONS.put(defender.getUUID(), d);
        }
        d.target = Target.player(attacker.getUUID());
        d.battle = b;
        d.side = WillBattle.Side.DEFENDER;
        Component msg = art.say(ScryArt.Line.BATTLE, art.say(ScryArt.Line.BATTLE_HINT)).copy()
                .withStyle(ChatFormatting.GOLD);
        attacker.displayClientMessage(msg, true);
        defender.displayClientMessage(msg, true);
        a.nextRefresh = 0;
        d.nextRefresh = 0;
        sendBattle(attacker.server, b);
    }

    /** A player's will: their focus's, raised by their experience. */
    static double will(ServerPlayer p, ScryArt art, ScryArt.Focus focus) {
        ScrySettings.Battle rules = art.settings(p).battle();
        return focus.will() * (1 + rules.levelBonus() * Math.min(p.experienceLevel, rules.levelCap()));
    }

    /** A rival seizes the player's gaze: they must win a battle of wills against it. */
    static void seize(ServerPlayer gazer, Session s, ScryArt.Rival rival) {
        Battle b = new Battle(new WillBattle(s.art.settings(gazer).battle().rules(), now(gazer.server), rival.will(),
                will(gazer, s.art, s.focus)), Optional.empty(), gazer.getUUID(),
                new Where(gazer.level().dimension(), gazer.blockPosition()), s.art, Optional.of(rival));
        BATTLES.add(b);
        s.battle = b;
        s.side = WillBattle.Side.DEFENDER;
        gazer.displayClientMessage(s.art.say(ScryArt.Line.RIVAL).copy().withStyle(ChatFormatting.RED), false);
        sendBattle(gazer.server, b);
    }

    /** Where the session's target is, and whether it is linked; null if it can't be seen at all. */
    static Sight resolve(ServerPlayer gazer, Session s) {
        MinecraftServer server = gazer.server;
        switch (s.target.kind()) {
            case PLACE -> {
                return s.art.place(gazer, s.target.id()).map(p -> new Sight(p.level(), p.x(), p.z(), Optional.empty(),
                        false, p.name())).orElse(null);
            }
            case PLAYER -> {
                ServerPlayer p;
                try {
                    p = server.getPlayerList().getPlayer(UUID.fromString(s.target.id()));
                } catch (IllegalArgumentException e) {
                    return null;
                }
                if (p == null || p.isSpectator() || !s.art.maySee(gazer, p)) {
                    return null;
                }
                return new Sight(p.serverLevel(), p.getX(), p.getZ(), Optional.of(p), s.art.linked(gazer, p),
                        p.getDisplayName());
            }
            case FOCUS -> {
                ResourceLocation id = ResourceLocation.tryParse(s.target.id());
                ServerPlayer p = id == null || !s.art.listsFoci() ? null : s.art.holder(server, id).orElse(null);
                if (p == null || p.equals(gazer) || !s.art.maySee(gazer, p)) {
                    return null;
                }
                return new Sight(p.serverLevel(), p.getX(), p.getZ(), Optional.of(p), true,
                        s.art.focus(p).map(ScryArt.Focus::name).orElseGet(p::getDisplayName));
            }
        }
        return null;
    }

    /** How clearly the gazer sees: clear when linked, won or blessed; in a battle, by who is winning. */
    static float clarity(ServerPlayer gazer, Session s, Sight sight, long now) {
        if (s.battle != null && !s.battle.will.over()) {
            return (float) s.battle.will.clarity(s.side);
        }
        if (sight.linked() || now < s.clearUntil || now < CLARITY.getOrDefault(gazer.getUUID(), 0L)) {
            return 1f;
        }
        return (float) s.art.settings(gazer).vagueClarity();
    }

    /** Builds and sends the session's vision now. Returns it (for tests); null if nothing was sent. */
    static Vision refresh(ServerPlayer gazer, Session s, long now) {
        ScrySettings settings = s.art.settings(gazer);
        s.nextRefresh = now + settings.refreshTicks();
        int glow = s.focus.color();
        Sight sight = resolve(gazer, s);
        Vision v;
        if (sight == null) {
            v = Vision.mist(s.art.say(ScryArt.Line.NOTHING), glow, s.seed);
        } else {
            float clarity = clarity(gazer, s, sight, now);
            boolean clear = clarity >= 0.75f;
            double x = sight.x();
            double z = sight.z();
            if (!clear && sight.player().isPresent()) { // somewhere near them, not where they stand
                x += s.offX;
                z += s.offZ;
            }
            Component biome = biomeName(sight.level().getBiome(BlockPos.containing(x, 64, z)));
            Component label;
            if (clear) {
                BlockPos at = sight.player().map(ServerPlayer::blockPosition).orElse(BlockPos.containing(x, 64, z));
                label = Component.translatableWithFallback("scry.ringbearer_api.seen.clear", "%s · %s · %s %s %s",
                        sight.label(), biome, at.getX(), at.getY(), at.getZ());
            } else if (sight.player().isPresent()) {
                label = Component.translatableWithFallback("scry.ringbearer_api.seen.vague_player",
                        "%s, somewhere in %s", sight.label(), biome);
            } else {
                label = Component.translatableWithFallback("scry.ringbearer_api.seen.vague_place",
                        "%s, dimly", sight.label());
            }
            v = Vision.sample(sight.level(), x, z, clear ? settings.full() : settings.vague(), clarity, label, glow,
                    s.seed, gazer.getRandom());
            announce(gazer, s, sight, settings);
        }
        ScryNet.sendVision(gazer, v);
        return v;
    }

    /** The first time a player is seen: a linked one is told who looks on them; others may feel watched. */
    private static void announce(ServerPlayer gazer, Session s, Sight sight, ScrySettings settings) {
        if (s.announced || sight.player().isEmpty()) {
            return;
        }
        s.announced = true;
        ServerPlayer seen = sight.player().get();
        if (sight.linked()) {
            seen.displayClientMessage(s.art.say(ScryArt.Line.WATCHED, s.focus.name()).copy()
                    .withStyle(ChatFormatting.LIGHT_PURPLE), false);
        } else if (gazer.getRandom().nextDouble() < settings.senseChance()) {
            seen.displayClientMessage(s.art.say(ScryArt.Line.SENSED).copy()
                    .withStyle(ChatFormatting.DARK_PURPLE, ChatFormatting.ITALIC), true);
        }
    }

    private static Component biomeName(Holder<Biome> biome) {
        return biome.unwrapKey().map(k -> (Component) Component.translatableWithFallback(
                "biome." + k.location().getNamespace() + "." + k.location().getPath(), k.location().getPath()))
                .orElse(Component.literal("?"));
    }

    private static void tick(MinecraftServer server) {
        if (SESSIONS.isEmpty() && BATTLES.isEmpty()) {
            return;
        }
        long now = now(server);
        for (Battle b : List.copyOf(BATTLES)) {
            b.rival.ifPresent(rival -> rivalAct(b, now, rival, server));
            b.will.tick(now);
            if ((now - b.will.start()) % 10 == 0) {
                sendBattle(server, b);
            }
            if (b.will.over()) {
                finish(server, b);
            }
        }
        for (Session s : List.copyOf(SESSIONS.values())) {
            ServerPlayer gazer = server.getPlayerList().getPlayer(s.gazer);
            if (gazer == null || !gazer.isAlive() || s.art.focus(gazer)
                    .filter(f -> f.id().equals(s.focus.id())).isEmpty()) {
                if (gazer != null) {
                    stop(gazer);
                    ScryNet.sendClosed(gazer, s.art.say(ScryArt.Line.LOST));
                } else {
                    SESSIONS.remove(s.gazer);
                    if (s.battle != null && !s.battle.will.over()) {
                        s.battle.will.forfeit(s.side);
                        finish(server, s.battle);
                    }
                }
                continue;
            }
            if (now >= s.nextRefresh && SESSIONS.get(s.gazer) == s) {
                refresh(gazer, s, now);
                if (!s.art.upkeep(gazer, s.art.settings(gazer).refreshTicks())) { // spent: the gaze ends
                    stop(gazer);
                    ScryNet.sendClosed(gazer, s.art.say(ScryArt.Line.LOST));
                }
            }
        }
    }

    /** A rival pushes on most pulses, and off the pulse when it misses. */
    private static void rivalAct(Battle b, long now, ScryArt.Rival rival, MinecraftServer server) {
        int period = Math.max(1, b.will.rules().pulsePeriod());
        long t = Math.floorMod(now - b.will.start(), period);
        if (t == 0) {
            if (server.overworld().random.nextDouble() < rival.accuracy()) {
                b.will.push(WillBattle.Side.ATTACKER, now);
                b.rivalMissed = false;
            } else {
                b.rivalMissed = true;
            }
        } else if (t == period / 2 && b.rivalMissed) {
            b.will.push(WillBattle.Side.ATTACKER, now);
            b.rivalMissed = false;
        }
    }

    /** Ends a battle: the winner sees the loser clearly; the loser is thrown out, hurt, and must wait. */
    static void finish(MinecraftServer server, Battle b) {
        if (!BATTLES.remove(b)) {
            return;
        }
        long now = now(server);
        boolean attackerWon = b.will.outcome() == WillBattle.Outcome.ATTACKER;
        ServerPlayer defender = server.getPlayerList().getPlayer(b.defender);
        ServerPlayer attacker = b.attacker.map(server.getPlayerList()::getPlayer).orElse(null);
        sendBattle(server, b);
        if (b.rival.isPresent()) {
            if (defender != null) {
                if (attackerWon) {
                    lose(defender, b.art, now, b.art.say(ScryArt.Line.RIVAL_LOST));
                } else {
                    CLARITY.put(defender.getUUID(), now + b.rival.get().clarityTicks());
                    Session s = SESSIONS.get(defender.getUUID());
                    if (s != null) {
                        s.battle = null;
                        s.nextRefresh = 0;
                    }
                    defender.displayClientMessage(b.art.say(ScryArt.Line.RIVAL_WON).copy()
                            .withStyle(ChatFormatting.AQUA), false);
                }
            }
        } else {
            ServerPlayer winner = attackerWon ? attacker : defender;
            ServerPlayer loser = attackerWon ? defender : attacker;
            if (loser != null) {
                lose(loser, b.art, now, b.art.say(ScryArt.Line.BATTLE_LOST));
            }
            if (winner != null) {
                Session w = SESSIONS.get(winner.getUUID());
                if (w != null) {
                    w.battle = null;
                    w.clearUntil = now + b.art.settings(winner).winViewTicks();
                    if (loser != null) {
                        w.target = Target.player(loser.getUUID());
                    }
                    w.nextRefresh = 0;
                }
                winner.displayClientMessage(b.art.say(ScryArt.Line.BATTLE_WON).copy()
                        .withStyle(ChatFormatting.GOLD), false);
            }
        }
        CompoundTag tag = new CompoundTag();
        b.attacker.ifPresent(a -> tag.putUUID("attacker", a));
        tag.putUUID("defender", b.defender);
        tag.putBoolean("attacker_won", attackerWon);
        tag.putBoolean("rival", b.rival.isPresent());
        HistoryLog.get(server).append(new HistoryEntry(now, b.art.historyBattle(), b.where.level(),
                Optional.of(b.where.pos()), tag));
    }

    private static void lose(ServerPlayer p, ScryArt art, long now, Component why) {
        ScrySettings settings = art.settings(p);
        SESSIONS.remove(p.getUUID());
        COOLDOWN.put(p.getUUID(), now + settings.loseCooldownTicks());
        for (MobEffectInstance e : settings.loserEffects()) {
            p.addEffect(new MobEffectInstance(e));
        }
        p.displayClientMessage(why.copy().withStyle(ChatFormatting.DARK_RED), false);
        ScryNet.sendClosed(p, why);
    }

    /** Sends the battle's state to both sides. */
    static void sendBattle(MinecraftServer server, Battle b) {
        b.attacker.map(server.getPlayerList()::getPlayer).ifPresent(p -> ScryNet.sendBattle(p));
        ServerPlayer d = server.getPlayerList().getPlayer(b.defender);
        if (d != null) {
            ScryNet.sendBattle(d);
        }
    }

    /** The state of this player's battle, for the screen; null if they aren't in one. */
    static ScryNet.BattleState battleState(ServerPlayer p) {
        Session s = SESSIONS.get(p.getUUID());
        if (s == null || s.battle == null) {
            return null;
        }
        Battle b = s.battle;
        Component foe;
        if (b.rival.isPresent()) {
            foe = b.rival.get().name();
        } else {
            UUID other = s.side == WillBattle.Side.ATTACKER ? b.defender : b.attacker.orElse(b.defender);
            ServerPlayer o = p.server.getPlayerList().getPlayer(other);
            foe = o != null ? o.getDisplayName() : Component.literal("?");
        }
        double lead = s.side == WillBattle.Side.ATTACKER ? b.will.balance() : -b.will.balance();
        boolean won = b.will.over() && (b.will.outcome() == WillBattle.Outcome.ATTACKER)
                == (s.side == WillBattle.Side.ATTACKER);
        return new ScryNet.BattleState(s.focus.name(), s.focus.color(), foe, (float) lead, b.will.start(), b.will.rules().pulsePeriod(),
                (float) b.will.rules().beatWindow(), b.will.over(), won);
    }

    /** For tests: the session's battle balance (attacker's lead), or empty. */
    public static Optional<WillBattle> battleOf(ServerPlayer p) {
        return session(p).map(s -> s.battle).map(b -> b.will);
    }

    /** For tests: rebuild the player's vision now and return it. */
    public static Optional<Vision> visionNow(ServerPlayer p) {
        Session s = SESSIONS.get(p.getUUID());
        return s == null ? Optional.empty() : Optional.ofNullable(refresh(p, s, now(p.server)));
    }

    /** For tests: ends the player's battle as if {@code side} had won, and settles it. */
    public static void settleForTest(ServerPlayer p, WillBattle.Side winner) {
        Session s = SESSIONS.get(p.getUUID());
        if (s != null && s.battle != null) {
            s.battle.will.forfeit(winner == WillBattle.Side.ATTACKER ? WillBattle.Side.DEFENDER
                    : WillBattle.Side.ATTACKER);
            finish(p.server, s.battle);
        }
    }

    /** For tests: a rival seizes the player's gaze now. */
    public static void seizeForTest(ServerPlayer p, ScryArt.Rival rival) {
        Session s = SESSIONS.get(p.getUUID());
        if (s != null && s.battle == null) {
            seize(p, s, rival);
        }
    }

    /** For tests: forget a player's cooldown and blessing. */
    public static void resetForTest(ServerPlayer p) {
        COOLDOWN.remove(p.getUUID());
        CLARITY.remove(p.getUUID());
        SESSIONS.remove(p.getUUID());
    }
}
