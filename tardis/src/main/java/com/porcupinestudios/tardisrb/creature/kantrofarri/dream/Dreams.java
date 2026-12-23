package com.porcupinestudios.tardisrb.creature.kantrofarri.dream;

import com.porcupinestudios.tardisrb.TardisRB;
import com.porcupinestudios.tardisrb.creature.kantrofarri.DreamCrab;
import com.porcupinestudios.tardisrb.creature.kantrofarri.DreamNet;
import com.porcupinestudios.tardisrb.creature.kantrofarri.Kantrofarri;
import com.porcupinestudios.tardisrb.creature.kantrofarri.KantrofarriTuning;
import com.porcupinestudios.tardisrb.creature.kantrofarri.Sleeper;
import com.porcupinestudios.tardisrb.creature.kantrofarri.Thoughts;
import com.porcupinestudios.tardisrb.time.PastWorlds;
import com.porcupinestudios.tardisrb.time.TimeTravel;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.Vec3i;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Every dream and dreamer. A caught player's body stays behind as a {@link Sleeper}; they go to a copy of the place in
 * {@link #DIMENSION} while the crab eats, notice what is wrong with it ({@link Tells}), shut their eyes and wake, into
 * another dream until there are none left. The player as they were is kept whole and put back at every waking.
 * Saved as {@code data/tardis_rb_dreams.dat}.
 */
public final class Dreams extends SavedData {
    public static final ResourceKey<Level> DIMENSION = ResourceKey.create(Registries.DIMENSION, TardisRB.id("dream"));
    public static final String FILE = "tardis_rb_dreams";
    /** Bump when the saved layout changes, and migrate in {@link #load}. */
    public static final int DATA_VERSION = 1;
    private static final SavedData.Factory<Dreams> FACTORY = new SavedData.Factory<>(Dreams::new, Dreams::load, null);
    /** Dreamers wake together within this many blocks of each other. */
    private static final double HANDS = 6;
    private static final int WARY = 12_000;
    /** In an entity's own data: the dream it is part of. */
    private static final String MARK = "tardis_rb:dream";

    private final Map<Integer, Dream> dreams = new LinkedHashMap<>();
    private final Map<UUID, Dreamer> dreamers = new LinkedHashMap<>();
    /** Dreams nobody is in, being cleared away. */
    private final Set<Integer> clearing = new HashSet<>();
    private int nextId;

    private final DreamPlaces places = new DreamPlaces();
    private final Set<Integer> ready = new HashSet<>();
    /** Caught but not gone yet: the dream isn't ready. Player to what will become of them. */
    private final Map<UUID, Dreamer> falling = new HashMap<>();
    /** Players not long awake, to when they stop wondering whether they are. */
    private final Map<UUID, Integer> wary = new HashMap<>();
    private boolean resumed;
    /** Set while this class moves a player, so {@link DreamEvents} lets them through. */
    private boolean moving;

    public static Dreams get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(FACTORY, FILE);
    }

    // ---------------------------------------------------------------- asking

    /** Whether a player is dreaming, or about to be. */
    public boolean asleep(ServerPlayer p) {
        return dreamers.containsKey(p.getUUID()) || falling.containsKey(p.getUUID());
    }

    public Optional<Dreamer> dreamer(UUID player) {
        return Optional.ofNullable(dreamers.get(player));
    }

    public Optional<Dream> dreamOf(UUID player) {
        return dreamer(player).map(d -> dreams.get(d.dream));
    }

    /** Eyes shut on the way into a dream: they can't act or be hurt. */
    public boolean between(ServerPlayer p) {
        Dreamer d = dreamers.get(p.getUUID());
        return falling.containsKey(p.getUUID()) || d != null && d.entering >= 0;
    }

    /** Whether a player has reason to doubt what they see: dreaming, or lately awake. */
    boolean wary(ServerPlayer p) {
        return dreamers.containsKey(p.getUUID()) || wary.getOrDefault(p.getUUID(), 0) > p.server.getTickCount();
    }

    boolean moving() {
        return moving;
    }

    /** Whether a body left lying about still has its player asleep elsewhere. */
    public boolean bodyWanted(Sleeper body) {
        return body.owner().map(dreamers::get).filter(d -> body.getUUID().equals(d.body)).isPresent();
    }

    // ---------------------------------------------------------------- what is in a dream

    /**
     * Whether something about to be in the dream dimension belongs there. It is marked with its dream's id: a chunk may
     * be unloaded, creatures and all, before its dream is cleared, and they must not turn up in the next one there.
     */
    boolean belongs(Entity e, boolean fromDisk) {
        var kept = e.getPersistentData();
        if (kept.contains(MARK)) {
            int id = kept.getInt(MARK);
            return dreams.containsKey(id) && !clearing.contains(id);
        }
        if (fromDisk) {
            return false;
        }
        dreams.values().stream().filter(d -> d.bounds(8).contains(e.position())).findFirst()
                .ifPresent(d -> kept.putInt(MARK, d.id()));
        return true;
    }

    // ---------------------------------------------------------------- falling asleep

    /**
     * A player falls asleep where they are: a dream is made of the place (or, if somebody near is dreaming of it
     * already, shared) and they go into it when it is ready.
     *
     * @param crab whether a crab has them (else they followed a friend in)
     * @param join a dream to go into, or null
     */
    public boolean fallAsleep(ServerPlayer p, boolean crab, @Nullable Integer join) {
        return fallAsleep(p, crab, join, false);
    }

    /** Caught in bed: they wake as on any morning, in a dream. */
    public boolean caughtInBed(ServerPlayer p) {
        return fallAsleep(p, true, null, true);
    }

    private boolean fallAsleep(ServerPlayer p, boolean crab, @Nullable Integer join, boolean quiet) {
        ServerLevel level = p.serverLevel();
        if (asleep(p) || level.dimension().equals(DIMENSION) || p.server.getLevel(DIMENSION) == null) {
            return false;
        }
        KantrofarriTuning.Dreaming t = KantrofarriTuning.get().dream();
        Dreamer d = new Dreamer(p.getUUID());
        d.visitor = !crab;
        d.quiet = quiet;
        d.layers = t.minLayers() + p.getRandom().nextInt(Math.max(1, t.maxLayers() - t.minLayers() + 1));
        if (join == null) {
            join = dreams.values().stream().filter(x -> x.layer() == 0 && had(x.id())
                    && x.source().equals(level.dimension())
                    && x.centre().closerThan(p.blockPosition(), Math.min(t.shared(), x.radius() - 8))).map(Dream::id)
                    .findFirst().orElse(null);
        }
        d.entering = join != null ? join : make(p.server, level.dimension(), p.blockPosition(), 0, level.getDayTime(),
                p.getRandom()).id();
        falling.put(p.getUUID(), d);
        p.stopUsingItem();
        p.closeContainer();
        sync(p);
        return true;
    }

    /** Whether somebody is in a dream, or on their way (one left empty is out of date). */
    private boolean had(int dream) {
        return dreamers.values().stream().anyMatch(d -> d.dream == dream || d.entering == dream)
                || falling.values().stream().anyMatch(d -> d.entering == dream);
    }

    private Dream make(MinecraftServer server, ResourceKey<Level> source, BlockPos centre, int layer, long sun,
            net.minecraft.util.RandomSource random) {
        KantrofarriTuning.Dreaming t = KantrofarriTuning.get().dream();
        ServerLevel from = server.getLevel(source);
        ServerLevel to = server.getLevel(DIMENSION);
        // the real coordinates, unless another dream is there, or the height doesn't fit
        int y = Math.clamp(centre.getY(), to.getMinBuildHeight() + t.down() + 2, to.getMaxBuildHeight() - t.up() - 2)
                - centre.getY();
        int x = 0;
        while (taken(centre.offset(x, 0, 0), t.radius())) {
            x += 1024;
        }
        Dream d = new Dream(nextId++, source, centre.immutable(), new Vec3i(x, y, 0), layer, sun,
                Tells.pick(layer, random), -1, t.radius(), t.down());
        dreams.put(d.id(), d);
        places.make(from, to, d, () -> ready.add(d.id()));
        setDirty();
        return d;
    }

    private boolean taken(BlockPos at, int radius) {
        return dreams.values().stream().anyMatch(d -> d.near(at, radius));
    }

    // ---------------------------------------------------------------- moving between waking and dreams

    /** The dream is ready: in they go. The first time, their body is left behind. */
    private void enter(ServerPlayer p, Dreamer d, Dream dream) {
        ServerLevel to = p.server.getLevel(DIMENSION);
        boolean first = d.real == null;
        if (first) {
            p.stopRiding();
            p.ejectPassengers();
            d.since = p.server.overworld().getGameTime();
            d.bodyAt = GlobalPos.of(p.level().dimension(), p.blockPosition());
            d.real = p.saveWithoutId(new CompoundTag());
            Sleeper body = Sleeper.body(p, !d.visitor);
            d.body = body == null ? null : body.getUUID();
            dreamers.put(p.getUUID(), d);
        } else {
            putBack(p, d.real);
        }
        // where they lay down, whatever they did in the last dream
        ListTag pos = d.real.getList("Pos", Tag.TAG_DOUBLE);
        ListTag rot = d.real.getList("Rotation", Tag.TAG_FLOAT);
        Vec3 at = dream.in(new Vec3(pos.getDouble(0), pos.getDouble(1), pos.getDouble(2)));
        d.fresh(dream.id());
        move(p, to, at, dream.in(rot.getFloat(0)), rot.getFloat(1));
        if (!d.quiet) {
            wokenUp(p, d, to, at);
        }
        d.quiet = false; // the next waking is out of a dream, and looks it
        setDirty();
        sync(p);
    }

    /**
     * What waking up is like: the crab is ash on the floor. The same, to the letter, whether it is true or not.
     */
    private void wokenUp(ServerPlayer p, Dreamer d, ServerLevel level, Vec3 at) {
        if (d.visitor) {
            return;
        }
        Vec3 ash = at.add(p.getViewVector(1).multiply(1, 0, 1).normalize().scale(0.8)).add(0, 0.3, 0);
        DreamCrab.crumble(level, ash);
        level.addFreshEntity(new net.minecraft.world.entity.item.ItemEntity(level, ash.x, ash.y, ash.z,
                new ItemStack(Kantrofarri.ASH.get()), 0, 0.1, 0));
        p.displayClientMessage(Component.translatable("tardis_rb.kantrofarri.torn_off"), true);
        wasted(p, d);
        if (p.getRandom().nextDouble() < KantrofarriTuning.get().feeding().tangerine()) {
            p.addItem(new ItemStack(Kantrofarri.TANGERINE.get()));
        }
    }

    /** What being asleep cost them: the time, and everything they did with it. */
    private void wasted(ServerPlayer p, Dreamer d) {
        long minutes = (p.server.overworld().getGameTime() - d.since) / 1200;
        if (minutes > 0 || d.work > 0) {
            p.displayClientMessage(Component.translatable("tardis_rb.dream.wasted." + (d.work > 0 ? "work" : "time"),
                    minutes, d.work), false);
        }
    }

    /** A block placed or broken in a dream. */
    void worked(ServerPlayer p) {
        Dreamer d = dreamers.get(p.getUUID());
        if (d != null) {
            d.work++;
            setDirty();
        }
    }

    /** Awake, for real, where their body is. */
    private void wake(ServerPlayer p, Dreamer d, boolean ownWay) {
        dreamers.remove(p.getUUID());
        wary.put(p.getUUID(), p.server.getTickCount() + WARY);
        setDirty();
        ServerLevel level = p.server.getLevel(d.bodyAt.dimension());
        if (level == null) {
            level = p.server.overworld();
        }
        level.getChunk(d.bodyAt.pos());
        Entity body = d.body == null ? null : level.getEntity(d.body);
        ListTag pos = d.real.getList("Pos", Tag.TAG_DOUBLE);
        ListTag rot = d.real.getList("Rotation", Tag.TAG_FLOAT);
        Vec3 at = body != null ? body.position() : new Vec3(pos.getDouble(0), pos.getDouble(1), pos.getDouble(2));
        putBack(p, d.real);
        move(p, level, at, rot.getFloat(0), rot.getFloat(1));
        if (body instanceof Sleeper s) {
            p.setHealth(Math.clamp(s.getHealth(), 1, p.getMaxHealth()));
            s.discard();
        }
        if (!ownWay && !d.visitor) {
            wasted(p, d);
        }
        if (ownWay) {
            wokenUp(p, d, level, at);
        }
        PacketDistributor.sendToPlayer(p, DreamNet.State.AWAKE);
    }

    /** The player as they were, all of it: inventory, ender chest, experience, health, what other mods keep on them. */
    private static void putBack(ServerPlayer p, CompoundTag real) {
        p.closeContainer();
        p.stopRiding();
        p.removeAllEffects();
        p.setRespawnPosition(Level.OVERWORLD, null, 0, false, false);
        p.load(real);
        p.setDeltaMovement(Vec3.ZERO);
        p.fallDistance = 0;
    }

    private void move(ServerPlayer p, ServerLevel to, Vec3 at, float yaw, float pitch) {
        boolean was = moving;
        moving = true;
        try {
            to.getChunk(BlockPos.containing(at));
            PastWorlds.unmapped(() -> p.teleportTo(to, at.x, at.y, at.z, yaw, pitch));
        } finally {
            moving = was;
        }
        p.server.getPlayerList().sendAllPlayerInfo(p);
        p.server.getPlayerList().sendActivePlayerEffects(p);
        p.onUpdateAbilities();
    }

    /** On to the next dream, or out of the last one. */
    private void rise(ServerPlayer p, Dreamer d) {
        Dream here = dreams.get(d.dream);
        if (here == null || d.visitor) {
            wake(p, d, true);
            return;
        }
        List<ServerPlayer> together = new ArrayList<>();
        for (Asleep o : inDream(p.server, d.dream)) {
            if (o.dreamer != d && o.dreamer.lucid() && o.dreamer.entering < 0
                    && o.player.distanceToSqr(p) <= HANDS * HANDS) {
                together.add(o.player);
            }
        }
        boolean out = d.layers <= 1;
        riseAlone(p, d, here);
        int to = d.entering;
        for (ServerPlayer o : together) {
            Dreamer od = dreamers.get(o.getUUID());
            if (!od.visitor) {
                riseAlone(o, od, here);
            } else if (out) {
                wake(o, od, true);
            } else {
                od.entering = to;
                sync(o);
            }
        }
    }

    private void riseAlone(ServerPlayer p, Dreamer d, Dream here) {
        if (--d.layers <= 0) {
            wake(p, d, true);
        } else {
            toNext(p, d, here);
        }
    }

    /** Eyes shut until the dream after {@code here} is ready. Those who wake from one dream share the next. */
    private void toNext(ServerPlayer p, Dreamer d, Dream here) {
        Dream base = dreams.get(here.id()); // as it is now: a friend may have gone on just before
        Dream next = dreams.get(base.next());
        if (next == null || clearing.contains(next.id())) {
            next = make(p.server, base.source(), base.centre(), base.layer() + 1, base.sun(), p.getRandom());
            dreams.put(base.id(), base.withNext(next.id()));
        }
        d.entering = next.id();
        d.waking = 0;
        setDirty();
        sync(p);
    }

    // ---------------------------------------------------------------- what happens to a dreamer

    /** Something is wrong here, and they have seen it. */
    public boolean notice(ServerPlayer p, Tells.Type type) {
        Dreamer d = dreamers.get(p.getUUID());
        Dream dream = d == null ? null : dreams.get(d.dream);
        if (dream == null || d.entering >= 0) {
            return false;
        }
        Optional<Tells.Tell> tell = Tells.of(dream).filter(t -> t.type() == type).findFirst();
        if (tell.isEmpty() || !d.noticed.add(type.getSerializedName())) {
            return false;
        }
        p.displayClientMessage(Component.translatable("tardis_rb.dream.notice." + type.getSerializedName()), false);
        lucidity(p, d, tell.get().lucidity());
        return true;
    }

    private void lucidity(ServerPlayer p, Dreamer d, double by) {
        boolean was = d.lucid();
        d.lucidity = Math.clamp(d.lucidity + by, 0, 1);
        setDirty();
        if (!was && d.lucid()) {
            p.displayClientMessage(Component.translatable("tardis_rb.dream.lucid", Component.keybind("key.sneak")),
                    false);
            p.playNotifySound(SoundEvents.BELL_RESONATE, SoundSource.AMBIENT, 1, 0.6F);
        }
    }

    /** They doubted something that was as it should be. */
    void wrongDoubt(ServerPlayer p) {
        Dreamer d = dreamers.get(p.getUUID());
        if (d != null && !d.lucid()) {
            d.lucidity = Math.max(0, d.lucidity - KantrofarriTuning.get().dream().doubt());
        }
    }

    /** A sleeper laid hands on them. */
    public void touched(ServerPlayer p) {
        Dreamer d = dreamers.get(p.getUUID());
        if (d != null) {
            d.waking = 0;
            eat(d, KantrofarriTuning.get().dream().touch());
        }
    }

    /** Any blow breaks off waking. */
    void struck(ServerPlayer p) {
        Dreamer d = dreamers.get(p.getUUID());
        if (d != null) {
            d.waking = 0;
        }
    }

    private void eat(Dreamer d, double share) {
        if (!d.visitor) {
            d.memory = Math.max(0, d.memory - share);
            setDirty();
        }
    }

    /** They died in the dream: they start awake, one dream further down. */
    void diedInDream(ServerPlayer p) {
        Dreamer d = dreamers.get(p.getUUID());
        if (d == null) {
            return;
        }
        p.setHealth(p.getMaxHealth());
        p.removeAllEffects();
        p.clearFire();
        if (d.entering >= 0) {
            return;
        }
        if (d.visitor) {
            wake(p, d, true);
            return;
        }
        eat(d, KantrofarriTuning.get().dream().death());
        d.layers++;
        toNext(p, d, dreams.get(d.dream));
    }

    // ---------------------------------------------------------------- what happens to a body

    /** A friend shakes the body. */
    public void shaken(UUID who, ServerPlayer by) {
        Dreamer d = dreamers.get(who);
        ServerPlayer p = by.server.getPlayerList().getPlayer(who);
        if (d != null && p != null && d.entering < 0) {
            p.displayClientMessage(Component.translatable("tardis_rb.dream.called", by.getName()), false);
            p.playNotifySound(SoundEvents.AMBIENT_CAVE.value(), SoundSource.AMBIENT, 1, 1.4F);
            lucidity(p, d, KantrofarriTuning.get().dream().shaken());
        }
    }

    /** Waking salts under the nose: one dream fewer. */
    public boolean salts(UUID who) {
        Dreamer d = dreamers.get(who);
        if (d == null || d.visitor) {
            return false;
        }
        d.layers = Math.max(1, d.layers - 1);
        d.lucidity = Math.min(1, d.lucidity + 0.5);
        setDirty();
        return true;
    }

    /** A friend lies down beside a sleeper and goes in after them. */
    public boolean goInAfter(ServerPlayer friend, UUID who) {
        Dreamer d = dreamers.get(who);
        return d != null && dreams.containsKey(d.dream) && !clearing.contains(d.dream)
                && fallAsleep(friend, false, d.entering >= 0 ? d.entering : d.dream);
    }

    /** The crab on a player's body was killed: they are awake at once, however deep they were. */
    public void pulledOut(UUID who) {
        Dreamer d = dreamers.get(who);
        ServerPlayer p = online(who);
        if (d != null && p != null) {
            wake(p, d, false);
        } else if (d != null) {
            d.layers = 0; // they'll wake when they come back
            setDirty();
        }
    }

    /** A player's body was killed while they dreamt. */
    public void bodyDied(UUID who, DamageSource source) {
        Dreamer d = dreamers.get(who);
        if (d == null) {
            return;
        }
        ServerPlayer p = online(who);
        if (p == null) {
            d.bodyDead = true;
            setDirty();
        } else {
            wake(p, d, false);
            die(p, source);
        }
    }

    /** Straight to death: a player who has just changed dimension can't be hurt until their client says it has. */
    private static void die(ServerPlayer p, DamageSource source) {
        p.setHealth(0);
        p.die(source);
    }

    @Nullable
    private ServerPlayer online(UUID who) {
        MinecraftServer s = net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer();
        return s == null ? null : s.getPlayerList().getPlayer(who);
    }

    // ---------------------------------------------------------------- for commands and tests

    /** Out of every dream at once, unharmed. */
    public boolean rescue(ServerPlayer p) {
        falling.remove(p.getUUID());
        Dreamer d = dreamers.get(p.getUUID());
        PacketDistributor.sendToPlayer(p, DreamNet.State.AWAKE);
        if (d == null) {
            return false;
        }
        wake(p, d, false);
        return true;
    }

    /** Makes a dreamer sure (commands override everything). */
    public void makeLucid(ServerPlayer p) {
        Dreamer d = dreamers.get(p.getUUID());
        if (d != null) {
            lucidity(p, d, 1);
        }
    }

    public Component describe(ServerPlayer p) {
        Dreamer d = dreamers.get(p.getUUID());
        if (d == null) {
            return Component.translatable("tardis_rb.dream.awake", p.getName());
        }
        Dream dream = dreams.get(d.dream);
        return Component.translatable("tardis_rb.dream.describe", p.getName(), d.layers,
                Math.round(d.memory * 100), Math.round(d.lucidity * 100), dream == null ? "-"
                        : String.join(", ", dream.tells().stream().map(ResourceLocation::getPath).toList()));
    }

    // ---------------------------------------------------------------- every tick

    /** A player and their dream. */
    private record Asleep(ServerPlayer player, Dreamer dreamer) {}

    private List<Asleep> inDream(MinecraftServer server, int dream) {
        List<Asleep> out = new ArrayList<>();
        for (Dreamer d : dreamers.values()) {
            ServerPlayer p = d.dream == dream ? server.getPlayerList().getPlayer(d.player) : null;
            if (p != null) {
                out.add(new Asleep(p, d));
            }
        }
        return out;
    }

    void tick(MinecraftServer server) {
        ServerLevel level = server.getLevel(DIMENSION);
        if (level == null) {
            return;
        }
        if (!resumed) {
            resumed = true;
            resume(server, level);
        }
        places.tick();
        for (Dreamer d : List.copyOf(falling.values())) {
            ServerPlayer p = server.getPlayerList().getPlayer(d.player);
            if (p == null || !p.isAlive()) {
                falling.remove(d.player);
            } else if (ready.contains(d.entering)) {
                falling.remove(d.player);
                enter(p, d, dreams.get(d.entering));
            }
        }
        for (Dreamer d : List.copyOf(dreamers.values())) {
            ServerPlayer p = server.getPlayerList().getPlayer(d.player);
            if (p != null) {
                tick(level, p, d);
            }
        }
        if (server.getTickCount() % 100 == 0) {
            tidy(server, level);
        }
    }

    private void tick(ServerLevel level, ServerPlayer p, Dreamer d) {
        KantrofarriTuning t = KantrofarriTuning.get();
        if (d.entering >= 0) {
            if (ready.contains(d.entering)) {
                enter(p, d, dreams.get(d.entering));
            }
            return;
        }
        Dream dream = dreams.get(d.dream);
        if (d.bodyDead) {
            wake(p, d, false);
            die(p, p.damageSources().genericKill());
            return;
        }
        if (dream == null || d.layers <= 0 || d.visitor && inDream(p.server, d.dream).stream()
                .allMatch(o -> o.dreamer.visitor)) {
            wake(p, d, d.layers > 0);
            return;
        }
        eat(d, 1.0 / t.feeding().ticks());
        edge(level, p, dream);
        waking(p, d, t.dream());
        if (!dreamers.containsKey(p.getUUID()) || d.entering >= 0) {
            return;
        }
        company(level, p, d, t.dream());
        if (!d.hinted && d.memory < 0.85 && !d.visitor) {
            d.hinted = true;
            p.displayClientMessage(Component.translatable("tardis_rb.dream.ache", Component.keybind("key.sneak"),
                    Component.keybind("key.use")), false);
        }
        if (p.server.getTickCount() % 5 == 0) {
            sync(p);
        }
    }

    /** The dream has no outside: whoever walks out of it walks in at the other side. */
    private void edge(ServerLevel level, ServerPlayer p, Dream dream) {
        BlockPos m = dream.middle();
        double dx = p.getX() - m.getX() - 0.5;
        double dz = p.getZ() - m.getZ() - 0.5;
        double r = dream.radius() - 1.5;
        boolean under = p.getY() < m.getY() - dream.down() - 4;
        if (Math.abs(dx) <= r && Math.abs(dz) <= r && !under) {
            return;
        }
        double x = under ? 0 : Math.abs(dx) > r ? -Math.signum(dx) * (r - 2) : dx;
        double z = under ? 0 : Math.abs(dz) > r ? -Math.signum(dz) * (r - 2) : dz;
        BlockPos to = BlockPos.containing(m.getX() + 0.5 + x, p.getY(), m.getZ() + 0.5 + z);
        int y = level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, to.getX(),
                to.getZ());
        boolean fits = !under && level.noCollision(p, p.getDimensions(p.getPose()).makeBoundingBox(to.getX() + 0.5,
                p.getY(), to.getZ() + 0.5)) && !level.noCollision(p, p.getDimensions(p.getPose())
                        .makeBoundingBox(to.getX() + 0.5, p.getY() - 0.5, to.getZ() + 0.5));
        p.teleportTo(level, to.getX() + 0.5, fits ? p.getY() : y, to.getZ() + 0.5, p.getYRot(), p.getXRot());
        p.fallDistance = 0;
        notice(p, Tells.Type.EDGE);
    }

    /** Eyes shut and still: nearer to waking each tick. */
    private void waking(ServerPlayer p, Dreamer d, KantrofarriTuning.Dreaming t) {
        boolean still = p.getKnownMovement().horizontalDistanceSqr() < 0.0025;
        if (d.lucid() && p.isShiftKeyDown() && still) {
            if (++d.waking >= t.wakeTicks()) {
                rise(p, d);
            }
        } else if (d.waking > 0) {
            d.waking = Math.max(0, d.waking - 3);
        }
    }

    /** Sleepers come for a dreamer, faster the nearer they are to waking; and somebody comes to help. */
    private void company(ServerLevel level, ServerPlayer p, Dreamer d, KantrofarriTuning.Dreaming t) {
        if (d.nextSleeper < 0) {
            d.nextSleeper = t.sleeperEvery();
        }
        // nothing disturbs a dreamer who suspects nothing: a sleeper would only give the dream away
        if (d.lucidity <= 0 && Thoughts.of(p) < KantrofarriTuning.get().mind().notice()) {
            rescuer(level, p, d);
            return;
        }
        // thinking of the crabs brings them on
        d.nextSleeper -= 1 + (int) (Thoughts.of(p) * 3);
        if (d.waking > 0) {
            d.nextSleeper = Math.min(d.nextSleeper, t.sleeperWaking());
        }
        if (d.nextSleeper <= 0) {
            d.nextSleeper = d.waking > 0 ? t.sleeperWaking() : t.sleeperEvery();
            int about = level.getEntitiesOfClass(Sleeper.class, p.getBoundingBox().inflate(40)).size();
            Vec3 at = about >= t.sleepers() ? null : DreamPlaces.standing(level, p.blockPosition(), p.getRandom(), 7, 14);
            if (at != null) {
                Sleeper.twin(p, at);
            }
        }
        rescuer(level, p, d);
    }

    /** Father Christmas, once in a dream, when it is going badly or they have begun to doubt it. */
    private void rescuer(ServerLevel level, ServerPlayer p, Dreamer d) {
        if (!d.visited && !d.visitor && (d.memory < 0.5 || d.lucidity >= 0.4) && p.tickCount % 40 == 0) {
            Vec3 at = DreamPlaces.standing(level, p.blockPosition(), p.getRandom(), 4, 9);
            if (at != null) {
                d.visited = true;
                FatherChristmas.arrive(level, at, p);
            }
        }
    }

    /** Clears away dreams nobody is in, and moves a past along that somebody's body is lying in. */
    private void tidy(MinecraftServer server, ServerLevel level) {
        List<Entity> strays = new ArrayList<>();
        level.getAllEntities().forEach(e -> {
            if (!(e instanceof Player) && !belongs(e, false)) {
                strays.add(e);
            }
        });
        strays.forEach(Entity::discard);
        Set<Integer> wanted = new HashSet<>();
        for (Dreamer d : falling.values()) {
            wanted.add(d.entering);
        }
        for (Dreamer d : dreamers.values()) {
            wanted.add(d.dream);
            wanted.add(d.entering);
            if (PastWorlds.isPast(d.bodyAt.dimension())) {
                PastWorlds.hold(d.bodyAt.dimension(), TimeTravel.now(server) + 400);
            }
        }
        for (Dream d : List.copyOf(dreams.values())) {
            if (!wanted.contains(d.id()) && ready.contains(d.id()) && clearing.add(d.id())) {
                clear(level, d);
            }
        }
    }

    private void clear(ServerLevel level, Dream d) {
        ready.remove(d.id());
        setDirty();
        places.clear(level, d, () -> {
            clearing.remove(d.id());
            dreams.remove(d.id());
            setDirty();
        });
    }

    /** After a restart: half-made dreams are cleared, the ones with dreamers in them stand. */
    private void resume(MinecraftServer server, ServerLevel level) {
        Set<Integer> held = new HashSet<>();
        dreamers.values().forEach(d -> held.add(d.dream));
        for (Dream d : List.copyOf(dreams.values())) {
            if (held.contains(d.id())) {
                clearing.remove(d.id());
                ready.add(d.id());
            } else {
                clearing.add(d.id());
                clear(level, d);
            }
        }
    }

    // ---------------------------------------------------------------- coming and going

    void loggedIn(ServerPlayer p) {
        Dreamer d = dreamers.get(p.getUUID());
        boolean there = p.level().dimension().equals(DIMENSION);
        if (d != null && !there) {
            // their file is older than this one: they never fell asleep
            dreamers.remove(p.getUUID());
            setDirty();
        } else if (d == null && there) {
            TardisRB.LOG.warn("{} was in a dream nobody remembers: sent to the spawn", p.getGameProfile().getName());
            ServerLevel to = com.porcupinestudios.ringbearer.api.world.Worlds.startLevel(p.server);
            move(p, to, com.porcupinestudios.ringbearer.api.world.Worlds.spawn(to).getBottomCenter(), 0, 0);
        }
        sync(p);
    }

    void loggedOut(ServerPlayer p) {
        falling.remove(p.getUUID());
    }

    /** Something else took a dreamer out of the dream (a command): they are awake there, as they were. */
    void leftBy(ServerPlayer p) {
        Dreamer d = dreamers.remove(p.getUUID());
        if (d == null) {
            return;
        }
        setDirty();
        Vec3 at = p.position();
        ServerLevel level = p.serverLevel();
        float yaw = p.getYRot();
        float pitch = p.getXRot();
        putBack(p, d.real);
        move(p, level, at, yaw, pitch);
        PacketDistributor.sendToPlayer(p, DreamNet.State.AWAKE);
    }

    /** What the place a dream copies is like: its light, sky and time. */
    private static DimensionType type(MinecraftServer server, Dream dream) {
        ServerLevel from = server.getLevel(dream.source());
        return (from == null ? server.overworld() : from).dimensionType();
    }

    void sync(ServerPlayer p) {
        Dreamer d = dreamers.get(p.getUUID());
        DreamNet.State s = DreamNet.State.AWAKE;
        if (between(p)) {
            s = DreamNet.State.blind(DreamNet.State.SHUT);
        } else if (d != null && dreams.get(d.dream) instanceof Dream dream) {
            DimensionType like = type(p.server, dream);
            boolean stopped = like.hasFixedTime() || Tells.of(dream).anyMatch(t -> t.type() == Tells.Type.STOPPED_SUN);
            s = new DreamNet.State(DreamNet.State.OPEN, d.visitor ? 0 : (float) Math.clamp(1.15 - d.memory * 1.3, 0, 1),
                    (float) d.waking / KantrofarriTuning.get().dream().wakeTicks(), dream.radius(),
                    dream.middle(), stopped ? like.fixedTime().orElse(dream.sun()) : -1,
                    p.server.registryAccess().registryOrThrow(Registries.DIMENSION_TYPE).getKey(like));
        }
        PacketDistributor.sendToPlayer(p, s);
    }

    // ---------------------------------------------------------------- saving

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        tag.putInt("dataVersion", DATA_VERSION);
        tag.putInt("next", nextId);
        Dream.CODEC.listOf().encodeStart(NbtOps.INSTANCE, List.copyOf(dreams.values()))
                .resultOrPartial(err -> TardisRB.LOG.error("Dreams not saved: {}", err))
                .ifPresent(t -> tag.put("dreams", t));
        ListTag asleep = new ListTag();
        dreamers.values().forEach(d -> asleep.add(d.save()));
        tag.put("dreamers", asleep);
        return tag;
    }

    private static Dreams load(CompoundTag tag, HolderLookup.Provider registries) {
        Dreams out = new Dreams();
        out.nextId = tag.getInt("next");
        if (tag.contains("dreams")) {
            Dream.CODEC.listOf().parse(NbtOps.INSTANCE, tag.get("dreams"))
                    .resultOrPartial(err -> TardisRB.LOG.error("Some dreams could not be read: {}", err))
                    .ifPresent(l -> l.forEach(d -> out.dreams.put(d.id(), d)));
        }
        for (Tag t : tag.getList("dreamers", Tag.TAG_COMPOUND)) {
            Dreamer d = Dreamer.load((CompoundTag) t);
            out.dreamers.put(d.player, d);
        }
        return out;
    }

    /** Living things a dream made near a player (Father Christmas sends them away). */
    static List<Sleeper> sleepersNear(Entity e, double range) {
        return e.level().getEntitiesOfClass(Sleeper.class, new AABB(e.blockPosition()).inflate(range));
    }
}
