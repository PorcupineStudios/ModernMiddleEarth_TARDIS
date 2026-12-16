package com.porcupinestudios.stormlight.weather;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.porcupinestudios.stormlight.StormlightArchive;
import java.util.Map;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.minecraft.util.GsonHelper;
import net.minecraft.util.profiling.ProfilerFiller;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.AddReloadListenerEvent;

/**
 * Tuning for how Roshar's and Shadesmar's plants behave in play ({@code data/stormlight_archive/stormlight/plants.json},
 * a reload listener): how fast shattered glass plants grow back, whether sneaking spares them, and how long poured water keeps
 * snarlbrush green. (Storm folding is
 * in highstorms.json, with the storms.)
 */
public record PlantSettings(double shatterRegrowChance, boolean shatterSpareSneaking, int snarlbrushWetTicks) {
    private static volatile PlantSettings settings = of(new JsonObject());

    static PlantSettings of(JsonObject o) {
        return new PlantSettings(GsonHelper.getAsDouble(o, "shatter_regrow_chance", 0.05),
                GsonHelper.getAsBoolean(o, "shatter_spare_sneaking", true),
                Math.max(1, GsonHelper.getAsInt(o, "snarlbrush_wet_ticks", 400)));
    }

    public static PlantSettings get() {
        return settings;
    }

    public static void register() {
        NeoForge.EVENT_BUS.addListener((AddReloadListenerEvent e) -> e.addListener(new SimpleJsonResourceReloadListener(
                new com.google.gson.Gson(), "stormlight") {
            @Override
            protected void apply(Map<ResourceLocation, JsonElement> files, ResourceManager manager, ProfilerFiller profiler) {
                JsonElement e = files.get(StormlightArchive.id("plants"));
                settings = of(e != null && e.isJsonObject() ? e.getAsJsonObject() : new JsonObject());
            }
        }));
    }
}
