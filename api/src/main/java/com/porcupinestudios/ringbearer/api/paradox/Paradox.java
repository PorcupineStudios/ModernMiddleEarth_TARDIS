package com.porcupinestudios.ringbearer.api.paradox;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.porcupinestudios.ringbearer.api.RingBearerApi;
import com.porcupinestudios.ringbearer.api.data.CodecJsonLoader;
import com.porcupinestudios.ringbearer.api.provider.Providers;
import com.porcupinestudios.ringbearer.api.time.PlayedClock;
import java.util.Collection;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.UUIDUtil;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.AddReloadListenerEvent;

/**
 * The paradox meter: one per past (a crew's stay in a moment, {@link Past#id}), 0 to {@code max}, and each player's
 * instability (what they carried out of unstable pasts, fading over played time). Actions are priced by every
 * {@link ParadoxRule}, made dearer by heat (recent paradoxes), forgiven up to {@code grace}, and offered to
 * {@link ParadoxEvent} before they count. What the meter does (effects, the escape) is up to the mod that owns the
 * pasts. Saved as {@code data/ringbearer_paradox.dat}; numbers in {@link ParadoxSettings}.
 */
public final class Paradox extends SavedData {
    public static final String FILE = "ringbearer_paradox";
    /** Bump when the saved layout changes, and migrate in {@link #load}. */
    public static final int DATA_VERSION = 1;
    private static final SavedData.Factory<Paradox> FACTORY = new SavedData.Factory<>(Paradox::new, Paradox::load,
            null);
    private static final CodecJsonLoader<ParadoxSettings> SETTINGS = new CodecJsonLoader<>("ringbearer/paradox",
            ParadoxSettings.CODEC);

    /**
     * One past's meter.
     *
     * @param value the meter
     * @param heat recent paradoxical actions (decays)
     * @param heatAt the game tick heat was last worked out
     * @param forgiven grace used
     */
    public record Meter(double value, double heat, long heatAt, double forgiven) {
        static final Codec<Meter> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.DOUBLE.fieldOf("value").forGetter(Meter::value),
                Codec.DOUBLE.optionalFieldOf("heat", 0.0).forGetter(Meter::heat),
                Codec.LONG.optionalFieldOf("heat_at", 0L).forGetter(Meter::heatAt),
                Codec.DOUBLE.optionalFieldOf("forgiven", 0.0).forGetter(Meter::forgiven))
                .apply(i, Meter::new));
    }

    /** A player's instability: {@code value} at played age {@code playedAt}, halving every {@code
     * instabilityHalfLife} played ticks. */
    public record Instability(double value, long playedAt) {
        static final Codec<Instability> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.DOUBLE.fieldOf("value").forGetter(Instability::value),
                Codec.LONG.fieldOf("played_at").forGetter(Instability::playedAt))
                .apply(i, Instability::new));

        double at(long played, long halfLife) {
            return value * Math.pow(0.5, Math.max(0, played - playedAt) / (double) Math.max(1, halfLife));
        }
    }

    /**
     * What came of an action.
     *
     * @param points what it added to the meter
     * @param refused a listener refused it: it must not happen
     * @param why what it contradicts (empty when free)
     */
    public record Outcome(double points, boolean refused, String why) {
        public static final Outcome FREE = new Outcome(0, false, "");

        public boolean paradoxical() {
            return !why.isEmpty();
        }
    }

    private static final Codec<Map<String, Meter>> METERS = Codec.unboundedMap(Codec.STRING, Meter.CODEC);
    private static final Codec<Map<UUID, Instability>> INSTABILITY = Codec.unboundedMap(UUIDUtil.STRING_CODEC,
            Instability.CODEC);

    private final Map<String, Meter> meters = new HashMap<>();
    private final Map<UUID, Instability> instability = new HashMap<>();

    public static void register(IEventBus gameBus) {
        gameBus.addListener((AddReloadListenerEvent e) -> e.addListener(SETTINGS));
    }

    public static Paradox get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(FACTORY, FILE);
    }

    /** The numbers in force: {@code ringbearer_api:settings} as packs leave it, else the defaults. */
    public static ParadoxSettings settings() {
        ParadoxSettings s = SETTINGS.entries().get(RingBearerApi.id("settings"));
        return s != null ? s : SETTINGS.entries().values().stream().reduce((a, b) -> b)
                .orElse(ParadoxSettings.DEFAULT);
    }

    // ---------------------------------------------------------------- the meter

    public double meter(String past) {
        Meter m = meters.get(past);
        return m == null ? 0 : m.value();
    }

    /** The meter as a share of {@code max} (0-1). */
    public double fraction(String past) {
        return Math.min(1, meter(past) / Math.max(1, settings().max()));
    }

    /** Adds points straight to a past's meter (effects that feed it, commands). Gives the new value. */
    public double add(String past, double points) {
        Meter m = meters.getOrDefault(past, new Meter(0, 0, 0, 0));
        double v = Math.max(0, Math.min(settings().max(), m.value() + points));
        meters.put(past, new Meter(v, m.heat(), m.heatAt(), m.forgiven()));
        setDirty();
        return v;
    }

    public void set(String past, double value) {
        add(past, value - meter(past));
    }

    /**
     * Prices an action and, unless a listener refused it, adds it to the meter. Free actions (no rule priced them)
     * cost nothing and don't heat the meter.
     */
    public Outcome judge(MinecraftServer server, ParadoxAction action) {
        ParadoxSettings s = settings();
        double points = 0;
        String why = "";
        for (ParadoxRule rule : Providers.paradoxRules()) {
            ParadoxRule.Verdict v = rule.judge(action, s);
            if (!v.free()) {
                points += v.points();
                if (why.isEmpty()) {
                    why = v.why();
                }
            }
        }
        if (points <= 0) {
            return Outcome.FREE;
        }
        String past = action.past().id();
        long now = server.overworld().getGameTime();
        Meter m = meters.getOrDefault(past, new Meter(0, 0, now, 0));
        double heat = m.heat() * Math.pow(0.5, Math.max(0, now - m.heatAt()) / (double) Math.max(1, s.heatHalfLife()));
        points *= 1 + heat * s.heatStep();
        double forgive = Math.min(points, Math.max(0, s.grace() - m.forgiven()));
        ParadoxEvent event = NeoForge.EVENT_BUS.post(new ParadoxEvent(action, m.value(), points - forgive,
                why.isEmpty() ? "ringbearer_api.paradox.changed" : why));
        if (event.isCanceled()) {
            return new Outcome(0, true, event.why());
        }
        double v = Math.max(0, Math.min(s.max(), m.value() + event.points()));
        meters.put(past, new Meter(v, heat + 1, now, m.forgiven() + forgive));
        setDirty();
        return new Outcome(event.points(), false, event.why());
    }

    // ---------------------------------------------------------------- pasts opening and closing

    /**
     * A past opens with this crew in it: its meter starts at {@code instabilityStart} x the crew's summed
     * instability (unstable travellers bring trouble with them). Nothing happens if it is already open.
     */
    public double open(MinecraftServer server, String past, Collection<UUID> crew) {
        if (meters.containsKey(past)) {
            return meter(past);
        }
        double total = 0;
        for (UUID p : crew) {
            total += instability(server, p);
        }
        double start = Math.min(settings().max() * 0.5, total * settings().instabilityStart());
        meters.put(past, new Meter(start, 0, server.overworld().getGameTime(), 0));
        setDirty();
        return start;
    }

    /** A player leaves a past: they carry {@code carryShare} of its meter as instability. Gives what they carry. */
    public double leave(MinecraftServer server, UUID player, String past) {
        double carried = meter(past) * settings().carryShare();
        if (carried > 0) {
            long played = PlayedClock.playedAt(server, server.overworld().getGameTime());
            double now = instability(server, player);
            instability.put(player, new Instability(now + carried, played));
            setDirty();
        }
        return carried;
    }

    /** The past closed (everyone left, or it collapsed): its meter goes. */
    public void close(String past) {
        if (meters.remove(past) != null) {
            setDirty();
        }
    }

    public double instability(MinecraftServer server, UUID player) {
        Instability i = instability.get(player);
        if (i == null) {
            return 0;
        }
        long played = PlayedClock.playedAt(server, server.overworld().getGameTime());
        return i.at(played, settings().instabilityHalfLife());
    }

    public void setInstability(MinecraftServer server, UUID player, double value) {
        instability.put(player, new Instability(Math.max(0, value),
                PlayedClock.playedAt(server, server.overworld().getGameTime())));
        setDirty();
    }

    public Map<String, Meter> meters() {
        return Map.copyOf(meters);
    }

    /** A translation key for a rule's reason, in this API's namespace. */
    public static String why(ResourceLocation id) {
        return id.getNamespace() + ".paradox." + id.getPath();
    }

    // ---------------------------------------------------------------- saving

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        tag.putInt("dataVersion", DATA_VERSION);
        METERS.encodeStart(NbtOps.INSTANCE, meters).result().ifPresent(t -> tag.put("meters", t));
        INSTABILITY.encodeStart(NbtOps.INSTANCE, instability).result().ifPresent(t -> tag.put("instability", t));
        return tag;
    }

    public static Paradox load(CompoundTag tag, HolderLookup.Provider registries) {
        Paradox p = new Paradox();
        if (tag.contains("meters")) {
            METERS.parse(NbtOps.INSTANCE, tag.get("meters")).resultOrPartial(RingBearerApi.LOG::error)
                    .ifPresent(p.meters::putAll);
        }
        if (tag.contains("instability")) {
            INSTABILITY.parse(NbtOps.INSTANCE, tag.get("instability")).resultOrPartial(RingBearerApi.LOG::error)
                    .ifPresent(p.instability::putAll);
        }
        return p;
    }
}
