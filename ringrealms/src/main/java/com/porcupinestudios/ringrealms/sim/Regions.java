package com.porcupinestudios.ringrealms.sim;

import com.porcupinestudios.ringrealms.def.CropDef;
import com.porcupinestudios.ringrealms.def.Defs;
import com.porcupinestudios.ringrealms.def.JobDef;
import com.porcupinestudios.ringrealms.def.RegionDef;
import com.porcupinestudios.ringrealms.state.Colony;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.biome.Biome;

/**
 * Lands and their goods ({@code docs/plans/ring-realms-trade.md}, part 2): which land a colony is in, which crops it
 * may sow, which extra recipes its jobs run, and how a land's goods are priced at home and away.
 */
public final class Regions {
    /** For GameTests: lands used besides the loaded ones (a test land over vanilla biomes). */
    public static final Map<ResourceLocation, RegionDef> TEST = new LinkedHashMap<>();
    /** For GameTests: crop block -> lands, in place of the crop file's {@code regions}. */
    public static final Map<ResourceLocation, List<ResourceLocation>> TEST_CROPS = new LinkedHashMap<>();

    private Regions() {}

    public static Map<ResourceLocation, RegionDef> all() {
        if (TEST.isEmpty()) {
            return Defs.REGIONS.entries();
        }
        Map<ResourceLocation, RegionDef> m = new LinkedHashMap<>(Defs.REGIONS.entries());
        m.putAll(TEST);
        return m;
    }

    /** Finds the biome at the Town Hall once. */
    public static void locate(ServerLevel level, Colony colony) {
        if (colony.biome == null) {
            colony.biome = level.getBiome(colony.hall());
        }
    }

    /** The land the colony is in, if any. */
    public static Optional<ResourceLocation> of(Colony colony) {
        if (colony.biome == null) {
            return Optional.empty();
        }
        for (Map.Entry<ResourceLocation, RegionDef> e : all().entrySet()) {
            if (contains(e.getValue(), colony.biome)) {
                return Optional.of(e.getKey());
            }
        }
        return Optional.empty();
    }

    public static boolean contains(RegionDef r, Holder<Biome> biome) {
        for (String b : r.biomes()) {
            if (b.startsWith("#")) {
                ResourceLocation tag = ResourceLocation.tryParse(b.substring(1));
                if (tag != null && biome.is(TagKey.create(Registries.BIOME, tag))) {
                    return true;
                }
            } else {
                ResourceLocation id = ResourceLocation.tryParse(b);
                if (id != null && biome.is(id)) {
                    return true;
                }
            }
        }
        return false;
    }

    public static Optional<RegionDef> def(Colony colony) {
        return of(colony).map(id -> all().get(id));
    }

    /** Whether the colony may sow this crop: it names no lands, or the colony is in one of them. */
    public static boolean sows(Colony colony, CropDef crop) {
        List<ResourceLocation> lands = TEST_CROPS.getOrDefault(crop.block(), crop.regions());
        if (lands.isEmpty()) {
            return true;
        }
        if (colony == null) {
            return false;
        }
        return of(colony).map(lands::contains).orElse(false);
    }

    /** The job's recipes in this colony: its own, then its land's. */
    public static List<JobDef.Recipe> recipes(Colony colony, ResourceLocation jobId, JobDef job) {
        Optional<RegionDef> r = colony == null ? Optional.empty() : def(colony);
        List<JobDef.Recipe> extra = r.map(d -> d.recipes().getOrDefault(jobId, List.of())).orElse(List.of());
        if (extra.isEmpty()) {
            return job.recipes();
        }
        List<JobDef.Recipe> out = new ArrayList<>(job.recipes());
        out.addAll(extra);
        return out;
    }

    /** The price factor for a land's good: cheap at home, dear away; 1 for goods of no land. */
    public static double priceFactor(Colony colony, ResourceLocation item) {
        ResourceLocation home = of(colony).orElse(null);
        double away = 0;
        for (Map.Entry<ResourceLocation, RegionDef> e : all().entrySet()) {
            if (e.getValue().goods().contains(item)) {
                if (e.getKey().equals(home)) {
                    return e.getValue().homeFactor();
                }
                away = Math.max(away, e.getValue().awayFactor());
            }
        }
        return away > 0 ? away : 1;
    }

    /** The fishing loot table of the colony's land, if it has its own. */
    public static Optional<ResourceLocation> fishingLoot(Colony colony) {
        return def(colony).flatMap(RegionDef::fishingLoot);
    }
}
