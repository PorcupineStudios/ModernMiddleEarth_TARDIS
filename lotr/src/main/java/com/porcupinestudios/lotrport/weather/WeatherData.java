package com.porcupinestudios.lotrport.weather;

import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.world.level.saveddata.SavedData;

/**
 * The weather model's state in the world save (Middle-earth's level, file {@code lotr_port_weather}): everything the
 * model carries from step to step ({@link WeatherSim.State}: its clock in game time, storms, the Darkness, and the
 * vapour, cloud, rising air and ash grids at full precision), so a reloaded world goes on exactly as it would have.
 * {@code dataVersion} 2; version 1 (the clock as a step counter, storms, vapour in 0.01 kg/m² steps) is still read:
 * its clock is put at the level's game time on load ({@link #legacy}).
 */
public final class WeatherData extends SavedData {
    public static final int DATA_VERSION = 2;
    public static final String FILE = "lotr_port_weather";
    static final SavedData.Factory<WeatherData> FACTORY = new SavedData.Factory<>(WeatherData::new, WeatherData::load,
            null);

    /** The saved state, or null for a new world. */
    WeatherSim.State state;
    /** Read from a version 1 save: the clock isn't game time yet. */
    boolean legacy;
    /** The sim this saves (set when it runs). */
    WeatherSim sim;

    static WeatherData load(CompoundTag tag, HolderLookup.Provider registries) {
        WeatherData d = new WeatherData();
        int version = tag.getInt("dataVersion");
        if (version >= 2 && tag.contains("state", Tag.TAG_COMPOUND)) {
            d.state = WeatherState.read(tag.getCompound("state"));
        } else if (tag.contains("vapour", Tag.TAG_BYTE_ARRAY)) { // version 1
            ByteBuffer b = ByteBuffer.wrap(tag.getByteArray("vapour"));
            float[] vapour = new float[b.capacity() / 2];
            for (int i = 0; i < vapour.length; i++) {
                vapour[i] = (b.getShort() & 0xFFFF) / 100f;
            }
            List<Storm> storms = new ArrayList<>();
            Storm.CODEC.listOf().parse(NbtOps.INSTANCE, tag.get("storms")).result().ifPresent(storms::addAll);
            int nextId = 1;
            for (Storm s : storms) {
                nextId = Math.max(nextId, s.id + 1);
            }
            d.state = new WeatherSim.State(0, nextId, tag.getLong("darkness"), vapour, null, null, null, null, storms);
            d.legacy = true;
        }
        return d;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        tag.putInt("dataVersion", DATA_VERSION);
        if (sim != null) {
            state = sim.state();
        }
        if (state != null) {
            tag.put("state", WeatherState.write(state, false));
        }
        return tag;
    }

    @Override
    public boolean isDirty() {
        return sim != null || super.isDirty();
    }
}
