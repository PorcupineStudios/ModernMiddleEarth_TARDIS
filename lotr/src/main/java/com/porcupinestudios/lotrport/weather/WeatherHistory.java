package com.porcupinestudios.lotrport.weather;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.level.saveddata.SavedData;

/**
 * Keyframes of the weather for time travel (file {@code lotr_port_weather_history}, {@code dataVersion} 1): the
 * model's carried state at half precision every {@code keyframe_days} game days (the live model is rounded the same
 * way at that moment, so a replay is exact), thinned to one per {@code keyframe_thin_days} once older than
 * {@code keyframe_keep_days}. The weather at any past tick is the keyframe before it stepped forward with the same
 * inputs (the day times from {@link Clock}, the weather commands from the history log, the seed): {@link Weathers#rebuild}.
 */
public final class WeatherHistory extends SavedData {
    public static final int DATA_VERSION = 1;
    public static final String FILE = "lotr_port_weather_history";
    static final SavedData.Factory<WeatherHistory> FACTORY = new SavedData.Factory<>(WeatherHistory::new,
            WeatherHistory::load, null);

    /** Keyframes in time order (their NBT, read when needed). */
    private final List<CompoundTag> frames = new ArrayList<>();

    static WeatherHistory load(CompoundTag tag, HolderLookup.Provider registries) {
        WeatherHistory h = new WeatherHistory();
        for (Tag t : tag.getList("frames", Tag.TAG_COMPOUND)) {
            h.frames.add((CompoundTag) t);
        }
        return h;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        tag.putInt("dataVersion", DATA_VERSION);
        ListTag list = new ListTag();
        list.addAll(frames);
        tag.put("frames", list);
        return tag;
    }

    /** Adds a keyframe (state already rounded to half precision) and thins the old ones. */
    public synchronized void add(WeatherSim.State st, WeatherSettings s) {
        frames.removeIf(f -> f.getLong("ticks") >= st.ticks()); // a rewound world writes its new future
        frames.add(WeatherState.write(st, true));
        long keep = Math.round(s.keyframeKeepDays * 24000);
        long thin = Math.max(1, Math.round(s.keyframeThinDays * 24000));
        long lastOld = Long.MIN_VALUE;
        List<CompoundTag> out = new ArrayList<>();
        for (CompoundTag f : frames) {
            long t = f.getLong("ticks");
            if (t >= st.ticks() - keep) {
                out.add(f);
            } else if (lastOld == Long.MIN_VALUE || t - lastOld >= thin) {
                out.add(f);
                lastOld = t;
            }
        }
        frames.clear();
        frames.addAll(out);
        setDirty();
    }

    /** The latest keyframe at or before game time {@code t}, or null. */
    public synchronized WeatherSim.State before(long t) {
        CompoundTag best = null;
        for (CompoundTag f : frames) {
            if (f.getLong("ticks") <= t) {
                best = f;
            }
        }
        return best == null ? null : WeatherState.read(best);
    }

    /** Drops the keyframes after {@code t} (the world was rewound). */
    synchronized void dropAfter(long t) {
        if (frames.removeIf(f -> f.getLong("ticks") > t)) {
            setDirty();
        }
    }

    public synchronized int size() {
        return frames.size();
    }
}
