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
 * a reload listener): how fast shattered glass plants grow back, whether sneaking spares them, how long poured water keeps
 * snarlbrush green, and what knobweed sap and blackbane do to whoever takes them. (Storm folding is
 * in highstorms.json, with the storms.)
 */
public record PlantSettings(double shatterRegrowChance, boolean shatterSpareSneaking, int snarlbrushWetTicks,
        int sapRegenTicks, int blackbaneTicks, int blackbaneWither, int firemossTicks, int ridgebarkTicks, int winterwortTicks,
        int truthSmokeTicks, float truthSmokeRadius, double lurgHatchChance, double lurgSpinChance, int lurgMinOutTicks,
        double maratPolypCreepChance, double maratPolypRootChance, double maratPolypFullWind,
        double frostleafShedChance, double frostleafFullWind, double frostleafRootChance, double frostleafWitherChance, int frostleafCrowd,
        double crustspineSnapSpeed) {
    private static volatile PlantSettings settings = of(new JsonObject());

    static PlantSettings of(JsonObject o) {
        return new PlantSettings(GsonHelper.getAsDouble(o, "shatter_regrow_chance", 0.05),
                GsonHelper.getAsBoolean(o, "shatter_spare_sneaking", true),
                Math.max(1, GsonHelper.getAsInt(o, "snarlbrush_wet_ticks", 400)),
                Math.max(1, GsonHelper.getAsInt(o, "knobweed_sap_regen_ticks", 120)),
                Math.max(1, GsonHelper.getAsInt(o, "blackbane_ticks", 300)),
                Math.max(0, GsonHelper.getAsInt(o, "blackbane_wither_level", 1)),
                Math.max(1, GsonHelper.getAsInt(o, "firemoss_ticks", 400)),
                Math.max(1, GsonHelper.getAsInt(o, "ridgebark_ticks", 1200)),
                Math.max(1, GsonHelper.getAsInt(o, "winterwort_ticks", 300)),
                Math.max(1, GsonHelper.getAsInt(o, "truthberry_smoke_ticks", 300)),
                Math.max(0.5f, GsonHelper.getAsFloat(o, "truthberry_smoke_radius", 3f)),
                GsonHelper.getAsDouble(o, "lurg_hatch_chance", 0.3),
                GsonHelper.getAsDouble(o, "lurg_spin_chance", 0.002),
                Math.max(0, GsonHelper.getAsInt(o, "lurg_min_out_ticks", 2400)),
                GsonHelper.getAsDouble(o, "marat_polyp_creep_chance", 0.6),
                GsonHelper.getAsDouble(o, "marat_polyp_root_chance", 0.05),
                Math.max(0.1, GsonHelper.getAsDouble(o, "marat_polyp_full_wind", 6.0)),
                GsonHelper.getAsDouble(o, "frostleaf_shed_chance", 0.1),
                Math.max(0.1, GsonHelper.getAsDouble(o, "frostleaf_full_wind", 8.0)),
                GsonHelper.getAsDouble(o, "frostleaf_root_chance", 0.12),
                GsonHelper.getAsDouble(o, "frostleaf_wither_chance", 0.08),
                Math.max(1, GsonHelper.getAsInt(o, "frostleaf_crowd", 4)),
                Math.max(0.0, GsonHelper.getAsDouble(o, "crustspine_snap_speed", 0.24)));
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
