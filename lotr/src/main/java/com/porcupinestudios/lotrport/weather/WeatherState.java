package com.porcupinestudios.lotrport.weather;

import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;

/**
 * Writes the weather model's carried state ({@link WeatherSim.State}) to NBT and back: at full precision for the
 * world's save (so a reload goes on exactly), or at half precision for keyframes ({@link WeatherHistory}; the live
 * model is rounded the same way at each keyframe, so a replay from one is exact too).
 */
public final class WeatherState {
    private static final String[] FIELDS = {"vapour", "cloud", "lift", "ash", "rain"};

    private WeatherState() {}

    public static CompoundTag write(WeatherSim.State st, boolean half) {
        CompoundTag tag = new CompoundTag();
        tag.putLong("ticks", st.ticks());
        tag.putInt("nextId", st.nextId());
        tag.putLong("darkness", st.darkness());
        tag.putBoolean("half", half);
        float[][] f = {st.vapour(), st.cloud(), st.lift(), st.ash(), st.rain()};
        for (int i = 0; i < FIELDS.length; i++) {
            if (half) {
                ByteBuffer b = ByteBuffer.allocate(f[i].length * 2);
                for (float v : f[i]) {
                    b.putShort(Float.floatToFloat16(v));
                }
                tag.putByteArray(FIELDS[i], b.array());
            } else {
                int[] bits = new int[f[i].length];
                for (int c = 0; c < bits.length; c++) {
                    bits[c] = Float.floatToRawIntBits(f[i][c]);
                }
                tag.putIntArray(FIELDS[i], bits);
            }
        }
        Storm.CODEC.listOf().encodeStart(NbtOps.INSTANCE, st.storms()).result().ifPresent(t -> tag.put("storms", t));
        return tag;
    }

    public static WeatherSim.State read(CompoundTag tag) {
        boolean half = tag.getBoolean("half");
        float[][] f = new float[FIELDS.length][];
        for (int i = 0; i < FIELDS.length; i++) {
            if (half) {
                ByteBuffer b = ByteBuffer.wrap(tag.getByteArray(FIELDS[i]));
                f[i] = new float[b.capacity() / 2];
                for (int c = 0; c < f[i].length; c++) {
                    f[i][c] = Float.float16ToFloat(b.getShort());
                }
            } else {
                int[] bits = tag.getIntArray(FIELDS[i]);
                f[i] = new float[bits.length];
                for (int c = 0; c < bits.length; c++) {
                    f[i][c] = Float.intBitsToFloat(bits[c]);
                }
            }
        }
        List<Storm> storms = new ArrayList<>();
        Storm.CODEC.listOf().parse(NbtOps.INSTANCE, tag.get("storms")).result().ifPresent(storms::addAll);
        return new WeatherSim.State(tag.getLong("ticks"), Math.max(1, tag.getInt("nextId")), tag.getLong("darkness"),
                f[0], f[1], f[2], f[3], f[4].length == 0 ? null : f[4], storms);
    }
}
