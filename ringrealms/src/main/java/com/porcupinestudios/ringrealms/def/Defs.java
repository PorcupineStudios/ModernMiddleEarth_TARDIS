package com.porcupinestudios.ringrealms.def;

import com.mojang.serialization.Codec;
import com.porcupinestudios.ringbearer.api.data.CodecJsonLoader;
import com.porcupinestudios.ringrealms.RingRealms;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.AddReloadListenerEvent;

/**
 * Every Ring Realms data folder, each read by a reload listener so {@code /reload} and KubeJS change them live.
 * Files go under {@code data/<any namespace>/ringrealms/<folder>/}: other mods (the LOTR port, later Narnia) add
 * races, subraces and the rest the same way this mod does.
 */
public final class Defs {
    public static final CodecJsonLoader<RaceDef> RACES = new CodecJsonLoader<>("ringrealms/race", RaceDef.CODEC);
    public static final CodecJsonLoader<SubraceDef> SUBRACES =
            new CodecJsonLoader<>("ringrealms/subrace", SubraceDef.CODEC) {
                @Override
                protected List<String> validate(Map<ResourceLocation, SubraceDef> entries) {
                    return List.of(); // races may come from a pack loaded after; checked where used
                }
            };
    public static final CodecJsonLoader<NeedDef> NEEDS = new CodecJsonLoader<>("ringrealms/need", NeedDef.CODEC);
    public static final CodecJsonLoader<ThoughtDef> THOUGHTS =
            new CodecJsonLoader<>("ringrealms/thought", ThoughtDef.CODEC);
    public static final CodecJsonLoader<JobDef> JOBS = new CodecJsonLoader<>("ringrealms/job", JobDef.CODEC);
    public static final CodecJsonLoader<RoomTypeDef> ROOMS = new CodecJsonLoader<>("ringrealms/room", RoomTypeDef.CODEC);
    public static final CodecJsonLoader<SiteTypeDef> SITES = new CodecJsonLoader<>("ringrealms/site", SiteTypeDef.CODEC);
    public static final CodecJsonLoader<LevelDef> LEVELS = new CodecJsonLoader<>("ringrealms/level", LevelDef.CODEC);
    public static final CodecJsonLoader<PolicyDef> POLICIES =
            new CodecJsonLoader<>("ringrealms/policy", PolicyDef.CODEC);
    public static final CodecJsonLoader<ScheduleDef> SCHEDULES =
            new CodecJsonLoader<>("ringrealms/schedule", ScheduleDef.CODEC);
    public static final CodecJsonLoader<Settings> SETTINGS =
            new CodecJsonLoader<>("ringrealms/settings", Settings.CODEC);
    public static final CodecJsonLoader<ResearchDef> RESEARCH =
            new CodecJsonLoader<>("ringrealms/research", ResearchDef.CODEC);
    public static final CodecJsonLoader<ResearchTierDef> RESEARCH_TIERS =
            new CodecJsonLoader<>("ringrealms/research_tier", ResearchTierDef.CODEC);
    public static final CodecJsonLoader<RelationDef> RELATIONS =
            new CodecJsonLoader<>("ringrealms/relation", RelationDef.CODEC);
    public static final CodecJsonLoader<TraitDef> TRAITS = new CodecJsonLoader<>("ringrealms/trait", TraitDef.CODEC);
    public static final CodecJsonLoader<CategoryDef> CATEGORIES =
            new CodecJsonLoader<>("ringrealms/building_category", CategoryDef.CODEC);
    public static final CodecJsonLoader<QualityDef> QUALITY =
            new CodecJsonLoader<>("ringrealms/room_quality", QualityDef.CODEC);
    public static final CodecJsonLoader<CropDef> CROPS = new CodecJsonLoader<>("ringrealms/crop", CropDef.CODEC);
    /** Item values for prices ({@code ringrealms/value/*.json}: item id or {@code #tag} -> value). */
    public static final CodecJsonLoader<Map<String, Double>> VALUES =
            new CodecJsonLoader<>("ringrealms/value", Codec.unboundedMap(Codec.STRING, Codec.DOUBLE));
    public static final CodecJsonLoader<RegionDef> REGIONS = new CodecJsonLoader<>("ringrealms/region", RegionDef.CODEC);
    public static final CodecJsonLoader<CurrencyDef> CURRENCIES =
            new CodecJsonLoader<>("ringrealms/currency", CurrencyDef.CODEC);
    /** Rule blocks and the colony level each needs ({@code ringrealms/rule_blocks/*.json}: block id -> level). */
    public static final CodecJsonLoader<Map<String, Integer>> RULE_BLOCKS =
            new CodecJsonLoader<>("ringrealms/rule_blocks", Codec.unboundedMap(Codec.STRING, Codec.INT));

    /** Things colonists say ({@code sim/Barks}). */
    public static final CodecJsonLoader<BarkDef> BARKS = new CodecJsonLoader<>("ringrealms/bark", BarkDef.CODEC);
    /** The colony's first-steps list ({@code ringrealms/first_step/*.json}). */
    public static final CodecJsonLoader<FirstStepDef> FIRST_STEPS =
            new CodecJsonLoader<>("ringrealms/first_step", FirstStepDef.CODEC);

    /** Settings used when no file is loaded (tests may set their own). */
    private static Settings override;

    private Defs() {}

    public static void register() {
        NeoForge.EVENT_BUS.addListener((AddReloadListenerEvent e) -> {
            e.addListener(RACES);
            e.addListener(SUBRACES);
            e.addListener(NEEDS);
            e.addListener(THOUGHTS);
            e.addListener(JOBS);
            e.addListener(ROOMS);
            e.addListener(SITES);
            e.addListener(CATEGORIES);
            e.addListener(QUALITY);
            e.addListener(LEVELS);
            e.addListener(POLICIES);
            e.addListener(SCHEDULES);
            e.addListener(SETTINGS);
            e.addListener(RULE_BLOCKS);
            e.addListener(CROPS);
            e.addListener(RESEARCH);
            e.addListener(RESEARCH_TIERS);
            e.addListener(RELATIONS);
            e.addListener(TRAITS);
            e.addListener(VALUES);
            e.addListener(CURRENCIES);
            e.addListener(REGIONS);
            e.addListener(BARKS);
            e.addListener(FIRST_STEPS);
        });
    }

    /** How room quality is scored ({@code ringrealms:default}). */
    public static QualityDef quality() {
        QualityDef q = QUALITY.entries().get(RingRealms.id("default"));
        return q == null ? QualityDef.DEFAULT : q;
    }

    public static Settings settings() {
        if (override != null) {
            return override;
        }
        Settings s = SETTINGS.entries().get(RingRealms.id("colony"));
        return s == null ? Settings.DEFAULT : s;
    }

    /** For GameTests: use these settings until set back to null. */
    public static void overrideSettings(Settings s) {
        override = s;
    }

    public static Optional<RaceDef> race(ResourceLocation id) {
        return Optional.ofNullable(RACES.entries().get(id));
    }

    /** The subraces of a race with a weight above 0, in id order. */
    public static List<Map.Entry<ResourceLocation, SubraceDef>> subracesOf(ResourceLocation race) {
        List<Map.Entry<ResourceLocation, SubraceDef>> out = new ArrayList<>();
        for (Map.Entry<ResourceLocation, SubraceDef> e : SUBRACES.entries().entrySet()) {
            if (e.getValue().race().equals(race) && e.getValue().weight() > 0) {
                out.add(e);
            }
        }
        out.sort(Map.Entry.comparingByKey(Comparator.comparing(ResourceLocation::toString)));
        return out;
    }

    public static ScheduleDef schedule(RaceDef race) {
        ResourceLocation id = race.extra().schedule().orElse(RingRealms.id("default"));
        ScheduleDef s = SCHEDULES.entries().get(id);
        return s == null ? ScheduleDef.FALLBACK : s;
    }

    /** The crop grown from this block, if any. */
    public static Optional<CropDef> crop(ResourceLocation block) {
        return CROPS.entries().values().stream().filter(c -> c.block().equals(block)).findFirst();
    }

    /** What a point costs at a tier (nothing when the tier has no file). */
    public static Map<ResourceLocation, Double> researchCost(int tier) {
        for (ResearchTierDef t : RESEARCH_TIERS.entries().values()) {
            if (t.tier() == tier) {
                return t.perPoint();
            }
        }
        return Map.of();
    }

    /** Levels from lowest. */
    public static List<LevelDef> levels() {
        List<LevelDef> out = new ArrayList<>(LEVELS.entries().values());
        out.sort(Comparator.comparingInt(LevelDef::level));
        return out;
    }

    /** The colony level a rule block needs (1 when not listed). */
    public static int ruleBlockLevel(String block) {
        int level = 1;
        for (Map<String, Integer> m : RULE_BLOCKS.entries().values()) {
            level = Math.max(level, m.getOrDefault(block, 1));
        }
        return level;
    }
}
