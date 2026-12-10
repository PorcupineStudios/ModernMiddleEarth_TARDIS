package com.porcupinestudios.ringbearer.api.weather;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.world.level.saveddata.SavedData;

/**
 * How the weather of any past tick is rebuilt without storing the weather (file {@code lotr_port_weather_runs},
 * {@code dataVersion} 1; it replaced the half-precision keyframes of {@code lotr_port_weather_history}, about 500 KB
 * each, which grew without end).
 *
 * <p>The weather is played in <em>runs</em>. Each run starts from the model's own fresh air (the climate's vapour,
 * cloud and ash: no stored grids) plus only what a fresh start can't know: the storms alive then, the Darkness and the
 * storm counter ({@link Start}, a few hundred bytes). It spins up for {@code spinup_days} beside the run in force, by
 * which time the air has forgotten where it started, then takes over at the next multiple of {@code run_days}. So
 * the weather at tick {@code t} is: the run in force at {@code t} ({@link #covering}), started fresh, given the
 * commands it carried in and the weather commands logged since its start, stepped to {@code t}, the very same steps
 * the live model took. A rebuild costs at most {@code run_days + spinup_days} of steps.
 */
public final class WeatherRuns extends SavedData {
    public static final String FILE = "lotr_port_weather_runs";
    /** Bump when the saved layout changes, and migrate in {@link #load}. */
    public static final int DATA_VERSION = 1;
    static final SavedData.Factory<WeatherRuns> FACTORY = new SavedData.Factory<>(WeatherRuns::new,
            WeatherRuns::load, null);

    /**
     * Where a run starts.
     *
     * @param start the game tick it starts at (fresh air, these storms)
     * @param from the game tick it is the weather from (the previous run's until then); {@code start} for the first
     * @param nextId the storm counter
     * @param darkness ticks of the Darkness left
     * @param storms the storms alive
     * @param carried commands given before {@code start} that were still waiting for a step (the history log holds
     *     the ones from {@code start} on)
     */
    public record Start(long start, long from, int nextId, long darkness, List<Storm> storms,
            List<WeatherSim.Command> carried) {
        static final Codec<WeatherSim.Command> COMMAND = RecordCodecBuilder.create(i -> i.group(
                Codec.LONG.fieldOf("game_time").forGetter(WeatherSim.Command::gameTime),
                Codec.STRING.fieldOf("kind").forGetter(WeatherSim.Command::kind),
                Storm.CODEC.optionalFieldOf("storm").forGetter(c -> java.util.Optional.ofNullable(c.storm())),
                Codec.DOUBLE.optionalFieldOf("x", 0.0).forGetter(WeatherSim.Command::x),
                Codec.DOUBLE.optionalFieldOf("z", 0.0).forGetter(WeatherSim.Command::z),
                Codec.DOUBLE.optionalFieldOf("value", 0.0).forGetter(WeatherSim.Command::value))
                .apply(i, (g, k, st, x, z, v) -> new WeatherSim.Command(g, k, st.orElse(null), x, z, v)));
        static final Codec<Start> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.LONG.fieldOf("start").forGetter(Start::start),
                Codec.LONG.fieldOf("from").forGetter(Start::from),
                Codec.INT.fieldOf("next_id").forGetter(Start::nextId),
                Codec.LONG.fieldOf("darkness").forGetter(Start::darkness),
                Storm.CODEC.listOf().fieldOf("storms").forGetter(Start::storms),
                COMMAND.listOf().optionalFieldOf("carried", List.of()).forGetter(Start::carried))
                .apply(i, Start::new));

        /** The first run of a world: fresh air from {@code start}, nothing carried in. */
        public static Start first(long start) {
            return new Start(start, start, 1, 0, List.of(), List.of());
        }

        /** What a fresh model is given at the start: no grids (it keeps its own fresh air), these storms. */
        public WeatherSim.State state() {
            List<Storm> copy = new ArrayList<>();
            for (Storm s : storms) {
                copy.add(s.copy());
            }
            return new WeatherSim.State(start, nextId, darkness, null, null, null, null, null, copy);
        }

        /**
         * A run starting where a model is now, taking over at {@code from}: its storms and counters, and the commands
         * it has waiting that were given before now.
         */
        public static Start of(WeatherSim.State st, List<WeatherSim.Command> pending, long from) {
            List<Storm> copy = new ArrayList<>();
            for (Storm s : st.storms()) {
                copy.add(s.copy());
            }
            List<WeatherSim.Command> carried = new ArrayList<>();
            for (WeatherSim.Command c : pending) {
                if (c.gameTime() < st.ticks()) {
                    carried.add(c);
                }
            }
            return new Start(st.ticks(), from, st.nextId(), st.darkness(), copy, carried);
        }
    }

    private final List<Start> runs = new ArrayList<>();

    /**
     * Records a run. One taking over at the same tick or later is dropped (a rewound world writes its future anew); a
     * run may start where the one before it took over, so runs are told apart by when they take over.
     */
    public synchronized void add(Start run) {
        runs.removeIf(r -> r.from() >= run.from());
        runs.add(run);
        setDirty();
    }

    /** The run whose weather tick {@code t} is: the latest to take over at or before it that started by then. */
    public synchronized Start covering(long t) {
        Start best = null;
        for (Start r : runs) {
            if (r.from() <= t && r.start() <= t && (best == null || r.from() >= best.from())) {
                best = r;
            }
        }
        return best;
    }

    /** The run that takes over at {@code from}, if one was started. */
    public synchronized Start takingOverAt(long from) {
        for (Start r : runs) {
            if (r.from() == from) {
                return r;
            }
        }
        return null;
    }

    /** Drops the runs that start after {@code t} (the world was rewound). */
    synchronized void dropAfter(long t) {
        if (runs.removeIf(r -> r.start() > t)) {
            setDirty();
        }
    }

    public synchronized int size() {
        return runs.size();
    }

    @Override
    public synchronized CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        tag.putInt("dataVersion", DATA_VERSION);
        Start.CODEC.listOf().encodeStart(NbtOps.INSTANCE, runs).result().ifPresent(t -> tag.put("runs", t));
        return tag;
    }

    static WeatherRuns load(CompoundTag tag, HolderLookup.Provider registries) {
        WeatherRuns w = new WeatherRuns();
        Start.CODEC.listOf().parse(NbtOps.INSTANCE, tag.get("runs")).result().ifPresent(w.runs::addAll);
        return w;
    }
}
