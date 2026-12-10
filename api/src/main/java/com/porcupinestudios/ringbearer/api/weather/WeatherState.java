package com.porcupinestudios.ringbearer.api.weather;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;

/**
 * Writes the weather model's carried state ({@link WeatherSim.State}) to NBT and back, at full precision, for the
 * world's save (so a reload goes on exactly). Time travel stores no grids at all ({@link WeatherRuns}).
 */
public final class WeatherState {
    private static final String[] FIELDS = {"vapour", "cloud", "lift", "ash", "rain"};

    private WeatherState() {}

    public static CompoundTag write(WeatherSim.State st) {
        CompoundTag tag = new CompoundTag();
        tag.putLong("ticks", st.ticks());
        tag.putInt("nextId", st.nextId());
        tag.putLong("darkness", st.darkness());
        float[][] f = {st.vapour(), st.cloud(), st.lift(), st.ash(), st.rain()};
        for (int i = 0; i < FIELDS.length; i++) {
            int[] bits = new int[f[i].length];
            for (int c = 0; c < bits.length; c++) {
                bits[c] = Float.floatToRawIntBits(f[i][c]);
            }
            tag.putIntArray(FIELDS[i], bits);
        }
        Storm.CODEC.listOf().encodeStart(NbtOps.INSTANCE, st.storms()).result().ifPresent(t -> tag.put("storms", t));
        return tag;
    }

    public static WeatherSim.State read(CompoundTag tag) {
        float[][] f = new float[FIELDS.length][];
        for (int i = 0; i < FIELDS.length; i++) {
            int[] bits = tag.getIntArray(FIELDS[i]);
            f[i] = new float[bits.length];
            for (int c = 0; c < bits.length; c++) {
                f[i][c] = Float.intBitsToFloat(bits[c]);
            }
        }
        List<Storm> storms = new ArrayList<>();
        Storm.CODEC.listOf().parse(NbtOps.INSTANCE, tag.get("storms")).result().ifPresent(storms::addAll);
        return new WeatherSim.State(tag.getLong("ticks"), Math.max(1, tag.getInt("nextId")), tag.getLong("darkness"),
                f[0], f[1], f[2], f[3], f[4].length == 0 ? null : f[4], storms);
    }
}
