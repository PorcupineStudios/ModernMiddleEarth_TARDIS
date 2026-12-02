package com.porcupinestudios.ringbearer.api.age;

import com.porcupinestudios.ringbearer.api.RingBearerApi;
import com.porcupinestudios.ringbearer.api.condition.ConditionContext;
import com.porcupinestudios.ringbearer.api.data.CodecJsonLoader;
import com.porcupinestudios.ringbearer.api.history.HistoryEntry;
import com.porcupinestudios.ringbearer.api.history.HistoryLog;
import com.porcupinestudios.ringbearer.api.history.HistoryRewindEvent;
import com.porcupinestudios.ringbearer.api.provider.Providers;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalLong;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.AddReloadListenerEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/**
 * The ages of every timeline: which age a moment is in, when an age begins, and story events that begin or close one.
 * Timelines and ages are data ({@code ringbearer/timelines/}, {@code ringbearer/ages/}); a timeline's clock can also come
 * from code ({@code RegisterProvidersEvent.timelineClock}). No ages ship with the mods: packs add them.
 *
 * <p>Which age a moment is in: of the ages that have begun by then (at their {@code start}, or by the latest {@link
 * #begin} before it) and not ended (their {@code end}, or a {@link #close} since they began), the one that began last;
 * a tie goes to the higher {@code order}. A part of an age that ended leaves its parent as the age again.
 */
public final class Ages {
    /** History log entry type for story events (one per {@link #begin} / {@link #close}). */
    public static final ResourceLocation HISTORY = RingBearerApi.id("age_change");

    private static final CodecJsonLoader<Timeline> TIMELINES = new CodecJsonLoader<>("ringbearer/timelines",
            Timeline.CODEC);
    private static final CodecJsonLoader<Age> AGES = new CodecJsonLoader<>("ringbearer/ages", Age.CODEC) {
        @Override
        protected List<String> validate(Map<ResourceLocation, Age> entries) {
            List<String> problems = new ArrayList<>();
            entries.entrySet().removeIf(e -> {
                Optional<ResourceLocation> parent = e.getValue().parent();
                if (parent.isPresent() && (!entries.containsKey(parent.get()) || parent.get().equals(e.getKey()))) {
                    problems.add(e.getKey() + ": parent " + parent.get() + " is no age");
                    return true;
                }
                return false;
            });
            return problems;
        }
    };

    private Ages() {}

    public static void register(IEventBus gameBus) {
        gameBus.addListener((AddReloadListenerEvent e) -> {
            e.addListener(TIMELINES);
            e.addListener(AGES);
        });
        gameBus.addListener((ServerTickEvent.Post e) -> {
            if (e.getServer().getTickCount() % 20 == 0) {
                watch(e.getServer());
            }
        });
        gameBus.addListener((HistoryRewindEvent e) -> state(e.server()).truncateAfter(e.toTime()));
    }

    // ---------------------------------------------------------------- data

    public static Map<ResourceLocation, Timeline> timelines() {
        return TIMELINES.entries();
    }

    public static Map<ResourceLocation, Age> ages() {
        return AGES.entries();
    }

    public static Optional<Age> age(ResourceLocation id) {
        return Optional.ofNullable(AGES.entries().get(id));
    }

    /** The ages of a timeline, in the order their data starts them (story-begun ones last, by id). */
    public static List<ResourceLocation> agesOf(ResourceLocation timeline) {
        return AGES.entries().entrySet().stream().filter(e -> e.getValue().timeline().equals(timeline))
                .sorted(Comparator.comparing((Map.Entry<ResourceLocation, Age> e) ->
                        e.getValue().start().orElse(Long.MAX_VALUE)).thenComparing(e -> e.getKey().toString()))
                .map(Map.Entry::getKey).toList();
    }

    /** The timeline a dimension belongs to: the one that lists it, else a fallback timeline, if any. */
    public static Optional<ResourceLocation> timelineOf(ResourceKey<Level> dimension) {
        ResourceLocation dim = dimension.location();
        Optional<ResourceLocation> fallback = Optional.empty();
        for (Map.Entry<ResourceLocation, Timeline> e : TIMELINES.entries().entrySet()) {
            if (e.getValue().dimensions().contains(dim)) {
                return Optional.of(e.getKey());
            }
            if (e.getValue().fallback() && fallback.isEmpty()) {
                fallback = Optional.of(e.getKey());
            }
        }
        return fallback;
    }

    /** A timeline's clock: a mod's, else its data's straight line ({@link TimelineClock.Linear#SAME} if unknown). */
    public static TimelineClock clock(ResourceLocation timeline) {
        Optional<TimelineClock> fromCode = Providers.timelineClock(timeline);
        if (fromCode.isPresent()) {
            return fromCode.get();
        }
        Timeline t = TIMELINES.entries().get(timeline);
        return t == null ? TimelineClock.Linear.SAME : t.linearClock();
    }

    // ---------------------------------------------------------------- which age

    /** The age a dimension is in at a game tick (the dimension's timeline's), if any. */
    public static Optional<ResourceLocation> at(MinecraftServer server, ResourceKey<Level> dimension, long gameTick) {
        return timelineOf(dimension).flatMap(t -> at(server, t, gameTick));
    }

    /** The age a timeline is in at a game tick, if any. */
    public static Optional<ResourceLocation> at(MinecraftServer server, ResourceLocation timeline, long gameTick) {
        return pick(server, AGES.entries(), timeline, clock(timeline), state(server).marks, gameTick);
    }

    /** The rule of {@link #at}, on given data (unit tests pass a null server with a {@link TimelineClock.Linear}). */
    static Optional<ResourceLocation> pick(@org.jetbrains.annotations.Nullable MinecraftServer server,
            Map<ResourceLocation, Age> ages, ResourceLocation timeline, TimelineClock clock, List<AgeState.Mark> marks,
            long gameTick) {
        long time = clock.timelineTime(server, gameTick);
        ResourceLocation best = null;
        long bestBegan = Long.MIN_VALUE;
        int bestOrder = Integer.MIN_VALUE;
        for (Map.Entry<ResourceLocation, Age> e : ages.entrySet()) {
            Age age = e.getValue();
            if (!age.timeline().equals(timeline)) {
                continue;
            }
            OptionalLong began = began(server, clock, e.getKey(), age, marks, gameTick);
            if (began.isEmpty() || ended(clock, server, e.getKey(), age, marks, began.getAsLong(), gameTick, time)) {
                continue;
            }
            long b = began.getAsLong();
            if (best == null || b > bestBegan || (b == bestBegan && age.order() > bestOrder)) {
                best = e.getKey();
                bestBegan = b;
                bestOrder = age.order();
            }
        }
        return Optional.ofNullable(best);
    }

    /** The age a player is in: of the dimension they stand in (the source of a past world), at their moment. */
    public static Optional<ResourceLocation> of(ServerPlayer player) {
        ResourceKey<Level> dim = Providers.pastOf(player)
                .map(com.porcupinestudios.ringbearer.api.paradox.Past::source).orElse(player.level().dimension());
        long tick = Providers.timeOf(player).orElse(player.server.overworld().getGameTime());
        return at(player.server, dim, tick);
    }

    /** The age and its parents, innermost first ("The Long Winter", "The Reign of the Witch"). */
    public static List<ResourceLocation> chain(ResourceLocation age) {
        List<ResourceLocation> out = new ArrayList<>();
        Optional<ResourceLocation> at = Optional.of(age);
        while (at.isPresent() && !out.contains(at.get()) && out.size() < 32) {
            out.add(at.get());
            at = age(at.get()).flatMap(Age::parent);
        }
        return out;
    }

    /** Whether {@code age} is {@code ancestor} or a part of it. */
    public static boolean within(ResourceLocation age, ResourceLocation ancestor) {
        return chain(age).contains(ancestor);
    }

    /**
     * The game tick an age (last) began by, at or before {@code gameTick}: its data start, or the latest {@link #begin}.
     * Empty when it hasn't begun by then. Time travel aims at this to visit an age.
     */
    public static OptionalLong beganBy(MinecraftServer server, ResourceLocation id, long gameTick) {
        Age age = AGES.entries().get(id);
        if (age == null) {
            return OptionalLong.empty();
        }
        return began(server, clock(age.timeline()), id, age, state(server).marks, gameTick);
    }

    /** The game tick an age first began (its data start, else its first story begin), if it has. */
    public static OptionalLong firstBegan(MinecraftServer server, ResourceLocation id) {
        Age age = AGES.entries().get(id);
        if (age == null) {
            return OptionalLong.empty();
        }
        if (age.start().isPresent()) {
            return OptionalLong.of(clock(age.timeline()).gameTick(server, age.start().getAsLong()));
        }
        for (AgeState.Mark m : state(server).marks) {
            if (m.begin() && m.age().equals(id)) {
                return OptionalLong.of(m.tick());
            }
        }
        return OptionalLong.empty();
    }

    /** Whether a player may travel into an age (its {@code reachable} condition; default yes). */
    public static boolean reachable(ServerPlayer player, ResourceLocation id) {
        return age(id).map(a -> a.reachable().map(c -> c.test(ConditionContext.of(player))).orElse(true))
                .orElse(false);
    }

    /** "The Long Winter, year 12" (year of the age when its timeline counts years). */
    public static Component describe(MinecraftServer server, ResourceLocation id, long gameTick) {
        Age age = AGES.entries().get(id);
        if (age == null) {
            return Component.literal(id.toString());
        }
        Component name = Age.name(id, age);
        Timeline t = TIMELINES.entries().get(age.timeline());
        OptionalLong began = beganBy(server, id, gameTick);
        if (t == null || t.yearTicks() <= 0 || began.isEmpty()) {
            return name;
        }
        TimelineClock clock = clock(age.timeline());
        long into = clock.timelineTime(server, gameTick) - clock.timelineTime(server, began.getAsLong());
        return Component.translatableWithFallback("ringbearer_api.age.year", "%s, year %s", name,
                Math.floorDiv(into, t.yearTicks()) + 1);
    }

    // ---------------------------------------------------------------- story events

    /** Begins an age now (a story event: a quest done, a ruler fallen, a command). Its timeline moves into it. */
    public static void begin(MinecraftServer server, ResourceLocation age) {
        mark(server, age, true);
    }

    /** Closes an age now: the age before it (or its parent) is the age again, or none. */
    public static void close(MinecraftServer server, ResourceLocation age) {
        mark(server, age, false);
    }

    private static void mark(MinecraftServer server, ResourceLocation age, boolean begin) {
        long now = server.overworld().getGameTime();
        state(server).mark(new AgeState.Mark(now, age, begin));
        CompoundTag tag = new CompoundTag();
        tag.putString("age", age.toString());
        tag.putBoolean("begin", begin);
        HistoryLog.get(server).append(new HistoryEntry(now, HISTORY, Level.OVERWORLD, Optional.empty(), tag));
        watch(server);
    }

    // ---------------------------------------------------------------- inside

    private static OptionalLong began(MinecraftServer server, TimelineClock clock, ResourceLocation id, Age age,
            List<AgeState.Mark> marks, long gameTick) {
        long best = Long.MIN_VALUE;
        boolean any = false;
        if (age.start().isPresent()) {
            long t = clock.gameTick(server, age.start().getAsLong());
            if (t <= gameTick) {
                best = t;
                any = true;
            }
        }
        for (AgeState.Mark m : marks) {
            if (m.tick() > gameTick) {
                break;
            }
            if (m.begin() && m.age().equals(id) && m.tick() >= best) {
                best = m.tick();
                any = true;
            }
        }
        return any ? OptionalLong.of(best) : OptionalLong.empty();
    }

    private static boolean ended(TimelineClock clock, MinecraftServer server, ResourceLocation id, Age age,
            List<AgeState.Mark> marks, long began, long gameTick, long time) {
        if (age.end().isPresent() && time >= age.end().getAsLong()
                && clock.gameTick(server, age.end().getAsLong()) > began) {
            return true;
        }
        for (AgeState.Mark m : marks) {
            if (m.tick() > gameTick) {
                break;
            }
            if (!m.begin() && m.age().equals(id) && m.tick() >= began) {
                return true;
            }
        }
        return false;
    }

    /** Posts {@link AgeChangeEvent} (and tells the players there) for every timeline whose present changed age. */
    private static void watch(MinecraftServer server) {
        if (TIMELINES.entries().isEmpty()) {
            return;
        }
        AgeState st = state(server);
        long now = server.overworld().getGameTime();
        for (ResourceLocation timeline : TIMELINES.entries().keySet()) {
            Optional<ResourceLocation> age = at(server, timeline, now);
            String was = st.announced.getOrDefault(timeline, "");
            String is = age.map(ResourceLocation::toString).orElse("");
            if (was.equals(is)) {
                continue;
            }
            st.announced.put(timeline, is);
            st.setDirty();
            NeoForge.EVENT_BUS.post(new AgeChangeEvent(server, timeline, Optional.ofNullable(
                    ResourceLocation.tryParse(was)).filter(r -> !was.isEmpty()), age));
            age.filter(a -> age(a).map(Age::announce).orElse(false)).ifPresent(a -> {
                Component text = Component.translatableWithFallback("ringbearer_api.age.begins",
                        "A new age begins: %s", describe(server, a, now)).withStyle(ChatFormatting.GOLD);
                for (ServerPlayer p : server.getPlayerList().getPlayers()) {
                    if (Providers.timeOf(p).isEmpty() && timelineOf(p.level().dimension()).equals(Optional.of(
                            timeline))) {
                        p.sendSystemMessage(text);
                    }
                }
            });
        }
    }

    private static AgeState state(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(AgeState.FACTORY, AgeState.FILE);
    }
}
