package com.porcupinestudios.stormlight.world;

import com.mojang.serialization.MapCodec;
import com.porcupinestudios.stormlight.StormlightArchive;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.levelgen.DensityFunction;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredRegister;

/** World generation types: the two map biome sources and the map terrain density function. */
public final class SAWorldgen {
    private static final DeferredRegister<MapCodec<? extends BiomeSource>> BIOME_SOURCES =
            DeferredRegister.create(Registries.BIOME_SOURCE, StormlightArchive.MOD_ID);
    private static final DeferredRegister<MapCodec<? extends DensityFunction>> DENSITY_FUNCTIONS =
            DeferredRegister.create(Registries.DENSITY_FUNCTION_TYPE, StormlightArchive.MOD_ID);
    private static final DeferredRegister<net.minecraft.world.level.levelgen.feature.Feature<?>> FEATURES =
            DeferredRegister.create(Registries.FEATURE, StormlightArchive.MOD_ID);
    private static final DeferredRegister<net.minecraft.world.level.levelgen.placement.PlacementModifierType<?>> PLACEMENTS =
            DeferredRegister.create(Registries.PLACEMENT_MODIFIER_TYPE, StormlightArchive.MOD_ID);

    static {
        BIOME_SOURCES.register("roshar", () -> MapBiomes.Roshar.CODEC);
        BIOME_SOURCES.register("shadesmar", () -> MapBiomes.Shadesmar.CODEC);
        DENSITY_FUNCTIONS.register("map_terrain", () -> MapTerrain.MAP_CODEC);
        DENSITY_FUNCTIONS.register("roshar_density", () -> RosharDensity.MAP_CODEC);
        DENSITY_FUNCTIONS.register("plains_support", () -> PlainsSupport.MAP_CODEC);
        FEATURES.register("shalebark", ShalebarkFeature::new);
        FEATURES.register("hinge_tree", HingeTreeFeature::new);
        FEATURES.register("greatshell_remains", GreatshellRemainsFeature::new);
        FEATURES.register("leaning_tree", LeaningTreeFeature::new);
        FEATURES.register("storm_ridge", StormRidgeFeature::new);
        FEATURES.register("ripple_field", RippleFieldFeature::new);
        FEATURES.register("hunched_tree", HunchedTreeFeature::new);
        FEATURES.register("lee_tree", LeeTreeFeature::new);
        FEATURES.register("storm_tree", StormTreeFeature::new);
        FEATURES.register("spire_colony", SpireColonyFeature::new);
        FEATURES.register("woven_tree", WovenTreeFeature::new);
        FEATURES.register("drain_crack", DrainCrackFeature::new);
        FEATURES.register("stone_mushroom", StoneMushroomFeature::new);
        FEATURES.register("faced_crust", FacedCrustFeature::new);
        FEATURES.register("windblade", WindbladeFeature::new);
        FEATURES.register("lavis_farm", LavisFarmFeature::new);
        FEATURES.register("nomad_camp", NomadCampFeature::new);
        FEATURES.register("purelake_village", PurelakeVillageFeature::new);
        FEATURES.register("shin_farmstead", ShinFarmsteadFeature::new);
        FEATURES.register("unkalaki_town", UnkalakiTownFeature::new);
        FEATURES.register("yeddaw", YeddawFeature::new);
        FEATURES.register("sesemalex_dar", SesemalexDarFeature::new);
        FEATURES.register("vedenar", VedenarFeature::new);
        FEATURES.register("storm_port", StormPortFeature::new);
        FEATURES.register("thaylen_harbour", ThaylenHarbourFeature::new);
        FEATURES.register("lait_hollow", LaitHollowFeature::new);
        FEATURES.register("akinah", AkinahFeature::new);
        FEATURES.register("alethi_town", AlethiTownFeature::new);
        FEATURES.register("kholinar", KholinarFeature::new);
        FEATURES.register("thaylen_city", ThaylenCityFeature::new);
        FEATURES.register("azimir", AzimirFeature::new);
        FEATURES.register("kasitor", KasitorFeature::new);
        FEATURES.register("shin_monastery", ShinMonasteryFeature::new);
        FEATURES.register("occupation_camp", OccupationCampFeature::new);
        FEATURES.register("urithiru", UrithiruFeature::new);
        FEATURES.register("skybreaker_compound", SkybreakerCompoundFeature::new);
        FEATURES.register("rossen_dar", RossenDarFeature::new);
        FEATURES.register("kharbranth", KharbranthFeature::new);
        FEATURES.register("purelake_grotto", PurelakeGrottoFeature::new);
        FEATURES.register("reshi_village", ReshiVillageFeature::new);
        FEATURES.register("veden_estate", VedenEstateFeature::new);
        FEATURES.register("marble_quarry", MarbleQuarryFeature::new);
        FEATURES.register("lakebed_furrow", LakebedFurrowFeature::new);
        FEATURES.register("shin_pasture", ShinPastureFeature::new);
        FEATURES.register("broken_fabrial", BrokenFabrialFeature::new);
        FEATURES.register("herdaz_ruin", HerdazRuinFeature::new);
        FEATURES.register("steen_harbour", SteenHarbourFeature::new);
        FEATURES.register("vivim_thicket", VivimThicketFeature::new);
        FEATURES.register("mine_head", MineHeadFeature::new);
        FEATURES.register("yu_nerig_pupa", YuNerigPupaFeature::new);
        FEATURES.register("crumbling_coast", CrumblingCoastFeature::new);
        FEATURES.register("watch_post", WatchPostFeature::new);
        PLACEMENTS.register("biome_to_west", () -> {
            BiomeUpwindPlacement.TYPE = () -> BiomeUpwindPlacement.CODEC;
            return BiomeUpwindPlacement.TYPE;
        });
        PLACEMENTS.register("near_point", () -> {
            NearPointPlacement.TYPE = () -> NearPointPlacement.CODEC;
            return NearPointPlacement.TYPE;
        });
    }

    private SAWorldgen() {
    }

    public static void register(IEventBus modBus) {
        BIOME_SOURCES.register(modBus);
        DENSITY_FUNCTIONS.register(modBus);
        FEATURES.register(modBus);
        PLACEMENTS.register(modBus);
    }
}
