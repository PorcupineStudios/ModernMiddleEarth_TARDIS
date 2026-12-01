package com.porcupinestudios.lotrport.weather;

import com.mojang.serialization.Codec;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.world.level.saveddata.SavedData;

/**
 * The weather model's state in the world save (Middle-earth's level, file {@code lotr_port_weather}): the model's
 * clock, its storms and the water vapour grid (as 0.01 kg/m² steps in two bytes). The wind and the rest are worked
 * out again. {@code dataVersion} 1.
 */
public final class WeatherData extends SavedData {
    public static final int DATA_VERSION = 1;
    public static final String FILE = "lotr_port_weather";
    static final SavedData.Factory<WeatherData> FACTORY = new SavedData.Factory<>(WeatherData::new, WeatherData::load,
            null);

    long ticks;
    List<Storm> storms = new ArrayList<>();
    float[] vapour;
    /** Ticks the Darkness out of Mordor has left. */
    long darkness;
    /** The sim this saves (set when it runs). */
    WeatherSim sim;

    static WeatherData load(CompoundTag tag, HolderLookup.Provider registries) {
        WeatherData d = new WeatherData();
        d.ticks = tag.getLong("ticks");
        d.darkness = tag.getLong("darkness");
        Storm.CODEC.listOf().parse(NbtOps.INSTANCE, tag.get("storms")).result().ifPresent(l -> d.storms = new ArrayList<>(l));
        if (tag.contains("vapour", Tag.TAG_BYTE_ARRAY)) {
            ByteBuffer b = ByteBuffer.wrap(tag.getByteArray("vapour"));
            d.vapour = new float[b.capacity() / 2];
            for (int i = 0; i < d.vapour.length; i++) {
                d.vapour[i] = (b.getShort() & 0xFFFF) / 100f;
            }
        }
        return d;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        tag.putInt("dataVersion", DATA_VERSION);
        if (sim != null) {
            synchronized (sim) {
                ticks = sim.ticks();
                storms = new ArrayList<>();
                for (Storm s : sim.storms()) {
                    storms.add(s.copy());
                }
                vapour = sim.vapour().clone();
                darkness = sim.darkness();
            }
        }
        tag.putLong("ticks", ticks);
        tag.putLong("darkness", darkness);
        Storm.CODEC.listOf().encodeStart(NbtOps.INSTANCE, storms).result().ifPresent(t -> tag.put("storms", t));
        if (vapour != null) {
            ByteBuffer b = ByteBuffer.allocate(vapour.length * 2);
            for (float f : vapour) {
                b.putShort((short) Math.clamp(Math.round(f * 100), 0, 65535));
            }
            tag.putByteArray("vapour", b.array());
        }
        return tag;
    }

    @Override
    public boolean isDirty() {
        return sim != null || super.isDirty();
    }

    static Codec<List<Storm>> stormList() {
        return Storm.CODEC.listOf();
    }
}
