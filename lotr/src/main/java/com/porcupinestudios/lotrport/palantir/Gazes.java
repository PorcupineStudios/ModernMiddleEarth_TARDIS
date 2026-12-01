package com.porcupinestudios.lotrport.palantir;

import com.porcupinestudios.lotrport.LotrPort;
import com.porcupinestudios.lotrport.faction.Pledges;
import com.porcupinestudios.lotrport.travel.FastTravel;
import com.porcupinestudios.lotrport.travel.Waypoint;
import com.porcupinestudios.lotrport.world.LotrDimensions;
import com.porcupinestudios.ringbearer.api.history.HistoryEntry;
import com.porcupinestudios.ringbearer.api.history.HistoryLog;
import io.netty.buffer.ByteBuf;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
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
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.biome.Biome;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/**
 * Gazing into a stone, on the server. A gaze has a target: a place (a waypoint), a player, or another stone. Places
 * and players who carry no stone are seen vaguely: a coarse, shifting view, nameless figures, a player's view centred
 * somewhere near them. A player who carries a stone (or the stone you name) is linked: you see them clearly, and they
 * are told a stone is turned on them; if they take up their stone they resist, and the two fight a battle of wills
 * ({@link WillBattle}). The winner sees the loser clearly for a while; the loser is thrown out, hurt and can't gaze
 * for a while. In any gaze the Eye may seize the stone (a battle against the server), which makes the stones worth
 * using, and risky, in singleplayer too; beating it makes every vision clear for a while.
 *
 * <p>Sessions and battles live only in memory: they end when the server stops.
 */
public final class Gazes {
    public static final ResourceLocation HISTORY_BATTLE = LotrPort.id("palantir_battle");

    public enum Kind { PLACE, PLAYER, STONE }

    /** What a gaze looks at: a waypoint id, a player's UUID or a stone id. */
    public record Target(Kind kind, String id) {
        public static final StreamCodec<ByteBuf, Target> CODEC = StreamCodec.composite(
                ByteBufCodecs.idMapper(i -> Kind.values()[Math.floorMod(i, Kind.values().length)], Kind::ordinal),
                Target::kind, ByteBufCodecs.stringUtf8(256), Target::id, Target::new);

        public static Target player(UUID id) {
            return new Target(Kind.PLAYER, id.toString());
        }
    }

    /** A battle of wills; {@code attacker} is empty when it is the Eye. */
    static final class Battle {
        final WillBattle will;
        final Optional<UUID> attacker;
        final UUID defender;
        final Where where;
        boolean eyeMissed;

        Battle(WillBattle will, Optional<UUID> attacker, UUID defender, Where where) {
            this.will = will;
            this.attacker = attacker;
            this.defender = defender;
            this.where = where;
        }
    }

    /** Where a battle began, for the history log. */
    record Where(net.minecraft.resources.ResourceKey<net.minecraft.world.level.Level> level, BlockPos pos) {}

    static final class Session {
        final UUID gazer;
        final ResourceLocation stone;
        final Component stoneName;
        Target target;
        long nextRefresh;
        Battle battle;
        WillBattle.Side side;
        long clearUntil;
        boolean announced;
        final int seed;
        final double offX;
        final double offZ;

        Session(UUID gazer, ItemStack stack, Target target, int seed, double offX, double offZ) {
            this.gazer = gazer;
            this.stone = Palantiri.stoneOf(stack).orElseThrow();
            this.stoneName = stack.getHoverName();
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
    private static final Map<UUID, Long> EYE_CLARITY = new HashMap<>();

    private Gazes() {}

    static void register() {
        NeoForge.EVENT_BUS.addListener((ServerTickEvent.Post e) -> tick(e.getServer()));
        NeoForge.EVENT_BUS.addListener((ServerStoppedEvent e) -> {
            SESSIONS.clear();
            BATTLES.clear();
            COOLDOWN.clear();
            EYE_CLARITY.clear();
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

    /** The player used a stone: wake it, then resist a stone turned on them, else open the list of what to see. */
    public static void use(ServerPlayer p, ItemStack stack) {
        long wait = cooldown(p);
        if (wait > 0) {
            p.displayClientMessage(Component.translatableWithFallback("palantir.lotr_port.cooldown",
                    "Your mind is still reeling. The stone is dark to you for %s seconds", (wait + 19) / 20)
                    .withStyle(ChatFormatting.DARK_PURPLE), true);
            return;
        }
        Palantiri.bind(p, stack); // a crafted stone becomes a stone of its own
        if (inBattle(p)) {
            PalantirNet.sendBattle(p);
            return;
        }
        Optional<Session> watcher = linkedWatcher(p);
        if (watcher.isPresent()) {
            ServerPlayer attacker = p.server.getPlayerList().getPlayer(watcher.get().gazer);
            if (attacker != null) {
                resist(attacker, p);
                return;
            }
        }
        PalantirNet.openTargets(p, stack);
    }

    /** A gaze through a stone at this player, linked and not yet fought over. */
    static Optional<Session> linkedWatcher(ServerPlayer p) {
        for (Session s : SESSIONS.values()) {
            if (s.battle == null && !s.gazer.equals(p.getUUID())) {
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

    /** Starts (or retargets) the player's gaze. Returns false if they carry no awake stone or must wait. */
    public static boolean start(ServerPlayer gazer, Target target) {
        Optional<ItemStack> stone = Palantiri.carried(gazer);
        if (stone.isEmpty() || cooldown(gazer) > 0) {
            return false;
        }
        Session old = SESSIONS.get(gazer.getUUID());
        if (old != null && old.battle != null && !old.battle.will.over()) {
            old.target = target; // fighting: the battle goes on, only the view changes
            old.nextRefresh = 0;
            return true;
        }
        PalantirSettings settings = Palantiri.settings();
        var random = gazer.getRandom();
        double angle = random.nextDouble() * Math.PI * 2;
        double off = settings.vagueOffset() * Math.sqrt(random.nextDouble());
        Session s = new Session(gazer.getUUID(), stone.get(), target, random.nextInt(),
                Math.cos(angle) * off, Math.sin(angle) * off);
        SESSIONS.put(gazer.getUUID(), s);
        maybeEye(gazer, s);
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

    /** {@code defender} takes up their stone against {@code attacker}'s gaze: a battle of wills begins. */
    public static void resist(ServerPlayer attacker, ServerPlayer defender) {
        Session a = SESSIONS.get(attacker.getUUID());
        Optional<ItemStack> defStone = Palantiri.carried(defender);
        if (a == null || defStone.isEmpty() || a.battle != null) {
            return;
        }
        long now = now(attacker.server);
        PalantirSettings settings = Palantiri.settings();
        Battle b = new Battle(new WillBattle(settings.battle().rules(), now, will(attacker, a.stone),
                will(defender, Palantiri.stoneOf(defStone.get()).orElseThrow())), Optional.of(attacker.getUUID()), defender.getUUID(),
                new Where(defender.level().dimension(), defender.blockPosition()));
        BATTLES.add(b);
        a.battle = b;
        a.side = WillBattle.Side.ATTACKER;
        Session d = SESSIONS.get(defender.getUUID());
        if (d == null || d.battle != null) {
            d = new Session(defender.getUUID(), defStone.get(), Target.player(attacker.getUUID()),
                    defender.getRandom().nextInt(), 0, 0);
            SESSIONS.put(defender.getUUID(), d);
        }
        d.target = Target.player(attacker.getUUID());
        d.battle = b;
        d.side = WillBattle.Side.DEFENDER;
        Component msg = Component.translatableWithFallback("palantir.lotr_port.battle", "A battle of wills! %s",
                Component.translatableWithFallback("palantir.lotr_port.battle.hint",
                        "Press on the pulse of the stone")).withStyle(ChatFormatting.GOLD);
        attacker.displayClientMessage(msg, true);
        defender.displayClientMessage(msg, true);
        a.nextRefresh = 0;
        d.nextRefresh = 0;
        sendBattle(attacker.server, b);
    }

    /** A player's will: their stone's, raised by their experience. */
    static double will(ServerPlayer p, ResourceLocation stone) {
        PalantirSettings.Battle rules = Palantiri.settings().battle();
        return Palantiri.def(stone).will() * (1 + rules.levelBonus() * Math.min(p.experienceLevel, rules.levelCap()));
    }

    private static void maybeEye(ServerPlayer gazer, Session s) {
        PalantirSettings.Eye eye = Palantiri.settings().eye();
        Optional<ResourceLocation> pledge = Pledges.pledge(gazer);
        if (pledge.isPresent() && eye.spared().contains(pledge.get())) {
            return;
        }
        double chance = eye.chance() * Palantiri.def(s.stone).eyeChance();
        if (gazer.getRandom().nextDouble() < chance) {
            seizeByEye(gazer, s);
        }
    }

    /** The Eye seizes the player's gaze: they must win a battle of wills against it. */
    static void seizeByEye(ServerPlayer gazer, Session s) {
        PalantirSettings settings = Palantiri.settings();
        Battle b = new Battle(new WillBattle(settings.battle().rules(), now(gazer.server), settings.eye().will(),
                will(gazer, s.stone)), Optional.empty(), gazer.getUUID(),
                new Where(gazer.level().dimension(), gazer.blockPosition()));
        BATTLES.add(b);
        s.battle = b;
        s.side = WillBattle.Side.DEFENDER;
        gazer.displayClientMessage(Component.translatableWithFallback("palantir.lotr_port.eye",
                "An Eye turns upon you out of the stone! Press on its pulse to hold your mind")
                .withStyle(ChatFormatting.RED), false);
        sendBattle(gazer.server, b);
    }

    /** Where the session's target is, and whether it is linked; null if it can't be seen at all. */
    static Sight resolve(ServerPlayer gazer, Session s) {
        MinecraftServer server = gazer.server;
        switch (s.target.kind()) {
            case PLACE -> {
                ResourceLocation id = ResourceLocation.tryParse(s.target.id());
                Optional<Waypoint> wp = id == null ? Optional.empty() : FastTravel.waypoint(id);
                ServerLevel me = LotrDimensions.middleEarth(server);
                if (wp.isEmpty() || me == null) {
                    return null;
                }
                return new Sight(me, wp.get().x() + 0.5, wp.get().z() + 0.5, Optional.empty(), false,
                        FastTravel.name(id));
            }
            case PLAYER -> {
                ServerPlayer p;
                try {
                    p = server.getPlayerList().getPlayer(UUID.fromString(s.target.id()));
                } catch (IllegalArgumentException e) {
                    return null;
                }
                if (p == null || p.isSpectator()) {
                    return null;
                }
                boolean linked = Palantiri.carriedStone(p).isPresent();
                return new Sight(p.serverLevel(), p.getX(), p.getZ(), Optional.of(p), linked, p.getDisplayName());
            }
            case STONE -> {
                ResourceLocation id = ResourceLocation.tryParse(s.target.id());
                Optional<ServerPlayer> holder = id == null ? Optional.empty() : Palantiri.holderOf(server, id);
                if (holder.isEmpty() || holder.get().equals(gazer)) {
                    return null;
                }
                ServerPlayer p = holder.get();
                return new Sight(p.serverLevel(), p.getX(), p.getZ(), Optional.of(p), true,
                        Palantiri.carried(p).map(ItemStack::getHoverName).orElse(Palantiri.name(id)));
            }
        }
        return null;
    }

    /** How clearly the gazer sees: clear when linked, won or blessed; in a battle, by who is winning. */
    static float clarity(ServerPlayer gazer, Session s, Sight sight, long now) {
        if (s.battle != null && !s.battle.will.over()) {
            return (float) s.battle.will.clarity(s.side);
        }
        if (sight.linked() || now < s.clearUntil || now < EYE_CLARITY.getOrDefault(gazer.getUUID(), 0L)) {
            return 1f;
        }
        return (float) Palantiri.settings().vagueClarity();
    }

    /** Builds and sends the session's vision now. Returns it (for tests); null if nothing was sent. */
    static Vision refresh(ServerPlayer gazer, Session s, long now) {
        PalantirSettings settings = Palantiri.settings();
        s.nextRefresh = now + settings.refreshTicks();
        int glow = Palantiri.def(s.stone).color();
        Sight sight = resolve(gazer, s);
        Vision v;
        if (sight == null) {
            v = Vision.mist(Component.translatableWithFallback("palantir.lotr_port.nothing",
                    "The stone shows only mist"), glow, s.seed);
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
                label = Component.translatableWithFallback("palantir.lotr_port.seen.clear", "%s · %s · %s %s %s",
                        sight.label(), biome, at.getX(), at.getY(), at.getZ());
            } else if (sight.player().isPresent()) {
                label = Component.translatableWithFallback("palantir.lotr_port.seen.vague_player",
                        "%s, somewhere in %s", sight.label(), biome);
            } else {
                label = Component.translatableWithFallback("palantir.lotr_port.seen.vague_place",
                        "%s, dimly", sight.label());
            }
            v = Vision.sample(sight.level(), x, z, clear ? settings.full() : settings.vague(), clarity, label, glow,
                    s.seed, gazer.getRandom());
            announce(gazer, s, sight, settings);
        }
        PalantirNet.sendVision(gazer, v);
        return v;
    }

    /** The first time a player is seen: a linked one is told a stone looks on them; others may feel watched. */
    private static void announce(ServerPlayer gazer, Session s, Sight sight, PalantirSettings settings) {
        if (s.announced || sight.player().isEmpty()) {
            return;
        }
        s.announced = true;
        ServerPlayer seen = sight.player().get();
        if (sight.linked()) {
            seen.displayClientMessage(Component.translatableWithFallback("palantir.lotr_port.watched",
                    "Your palantír stirs: %s looks upon you. Take up your stone to resist",
                    s.stoneName).withStyle(ChatFormatting.LIGHT_PURPLE), false);
        } else if (gazer.getRandom().nextDouble() < settings.senseChance()) {
            seen.displayClientMessage(Component.translatableWithFallback("palantir.lotr_port.sensed",
                    "You feel a far-off gaze upon you").withStyle(ChatFormatting.DARK_PURPLE, ChatFormatting.ITALIC),
                    true);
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
        PalantirSettings settings = Palantiri.settings();
        for (Battle b : List.copyOf(BATTLES)) {
            if (b.attacker.isEmpty()) {
                eyeAct(b, now, settings.eye(), server);
            }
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
            if (gazer == null || !gazer.isAlive() || Palantiri.carriedStone(gazer).filter(s.stone::equals).isEmpty()) {
                if (gazer != null) {
                    stop(gazer);
                    PalantirNet.sendClosed(gazer, Component.translatableWithFallback("palantir.lotr_port.lost",
                            "The stone is gone from your hands"));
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
                gazer.causeFoodExhaustion(settings.exhaustionPerSecond() * settings.refreshTicks() / 20f);
            }
        }
    }

    /** The Eye pushes on most pulses, and off the pulse when it misses. */
    private static void eyeAct(Battle b, long now, PalantirSettings.Eye eye, MinecraftServer server) {
        int period = Math.max(1, b.will.rules().pulsePeriod());
        long t = Math.floorMod(now - b.will.start(), period);
        if (t == 0) {
            if (server.overworld().random.nextDouble() < eye.accuracy()) {
                b.will.push(WillBattle.Side.ATTACKER, now);
                b.eyeMissed = false;
            } else {
                b.eyeMissed = true;
            }
        } else if (t == period / 2 && b.eyeMissed) {
            b.will.push(WillBattle.Side.ATTACKER, now);
            b.eyeMissed = false;
        }
    }

    /** Ends a battle: the winner sees the loser clearly; the loser is thrown out, hurt, and must wait. */
    static void finish(MinecraftServer server, Battle b) {
        if (!BATTLES.remove(b)) {
            return;
        }
        long now = now(server);
        PalantirSettings settings = Palantiri.settings();
        boolean attackerWon = b.will.outcome() == WillBattle.Outcome.ATTACKER;
        ServerPlayer defender = server.getPlayerList().getPlayer(b.defender);
        ServerPlayer attacker = b.attacker.map(server.getPlayerList()::getPlayer).orElse(null);
        sendBattle(server, b);
        if (b.attacker.isEmpty()) { // the Eye
            if (defender != null) {
                if (attackerWon) {
                    lose(defender, settings, now, Component.translatableWithFallback("palantir.lotr_port.eye.lost",
                            "The Eye overmasters you, and the stone casts you out"));
                } else {
                    EYE_CLARITY.put(defender.getUUID(), now + settings.eye().clarityTicks());
                    Session s = SESSIONS.get(defender.getUUID());
                    if (s != null) {
                        s.battle = null;
                        s.nextRefresh = 0;
                    }
                    defender.displayClientMessage(Component.translatableWithFallback("palantir.lotr_port.eye.won",
                            "The Eye withdraws. For a while the stone shows you all things clearly")
                            .withStyle(ChatFormatting.AQUA), false);
                }
            }
        } else {
            ServerPlayer winner = attackerWon ? attacker : defender;
            ServerPlayer loser = attackerWon ? defender : attacker;
            if (loser != null) {
                lose(loser, settings, now, Component.translatableWithFallback("palantir.lotr_port.battle.lost",
                        "Your will breaks, and the stone casts you out"));
            }
            if (winner != null) {
                Session w = SESSIONS.get(winner.getUUID());
                if (w != null) {
                    w.battle = null;
                    w.clearUntil = now + settings.winViewTicks();
                    if (loser != null) {
                        w.target = Target.player(loser.getUUID());
                    }
                    w.nextRefresh = 0;
                }
                winner.displayClientMessage(Component.translatableWithFallback("palantir.lotr_port.battle.won",
                        "Your will prevails: their mind lies open to you").withStyle(ChatFormatting.GOLD), false);
            }
        }
        CompoundTag tag = new CompoundTag();
        b.attacker.ifPresent(a -> tag.putUUID("attacker", a));
        tag.putUUID("defender", b.defender);
        tag.putBoolean("attacker_won", attackerWon);
        tag.putBoolean("eye", b.attacker.isEmpty());
        HistoryLog.get(server).append(new HistoryEntry(now, HISTORY_BATTLE, b.where.level(),
                Optional.of(b.where.pos()), tag));
    }

    private static void lose(ServerPlayer p, PalantirSettings settings, long now, Component why) {
        SESSIONS.remove(p.getUUID());
        COOLDOWN.put(p.getUUID(), now + settings.loseCooldownTicks());
        for (MobEffectInstance e : settings.loserEffects()) {
            p.addEffect(new MobEffectInstance(e));
        }
        p.displayClientMessage(why.copy().withStyle(ChatFormatting.DARK_RED), false);
        PalantirNet.sendClosed(p, why);
    }

    /** Sends the battle's state to both sides. */
    static void sendBattle(MinecraftServer server, Battle b) {
        b.attacker.map(server.getPlayerList()::getPlayer).ifPresent(p -> PalantirNet.sendBattle(p));
        ServerPlayer d = server.getPlayerList().getPlayer(b.defender);
        if (d != null) {
            PalantirNet.sendBattle(d);
        }
    }

    /** The state of this player's battle, for the screen; null if they aren't in one. */
    static PalantirNet.BattleState battleState(ServerPlayer p) {
        Session s = SESSIONS.get(p.getUUID());
        if (s == null || s.battle == null) {
            return null;
        }
        Battle b = s.battle;
        Component foe;
        if (s.side == WillBattle.Side.DEFENDER && b.attacker.isEmpty()) {
            foe = Component.translatableWithFallback("palantir.lotr_port.the_eye", "The Eye");
        } else {
            UUID other = s.side == WillBattle.Side.ATTACKER ? b.defender : b.attacker.orElse(b.defender);
            ServerPlayer o = p.server.getPlayerList().getPlayer(other);
            foe = o != null ? o.getDisplayName() : Component.literal("?");
        }
        double lead = s.side == WillBattle.Side.ATTACKER ? b.will.balance() : -b.will.balance();
        boolean won = b.will.over() && (b.will.outcome() == WillBattle.Outcome.ATTACKER)
                == (s.side == WillBattle.Side.ATTACKER);
        return new PalantirNet.BattleState(foe, (float) lead, b.will.start(), b.will.rules().pulsePeriod(),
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

    /** For tests: the Eye seizes the player's gaze now. */
    public static void seizeByEyeForTest(ServerPlayer p) {
        Session s = SESSIONS.get(p.getUUID());
        if (s != null && s.battle == null) {
            seizeByEye(p, s);
        }
    }

    /** For tests: forget a player's cooldown and blessing. */
    public static void resetForTest(ServerPlayer p) {
        COOLDOWN.remove(p.getUUID());
        EYE_CLARITY.remove(p.getUUID());
        SESSIONS.remove(p.getUUID());
    }
}
