package com.porcupinestudios.stormlight.entity;

import com.porcupinestudios.stormlight.SAContent;
import com.porcupinestudios.stormlight.StormlightArchive;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.SpawnPlacementTypes;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.levelgen.Heightmap;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.DeferredSpawnEggItem;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.event.entity.RegisterSpawnPlacementsEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Creatures: their types, attributes, where they may spawn, spawn eggs. Which biomes: the biome JSON's spawners. */
public final class SAEntities {
    private static final DeferredRegister<EntityType<?>> TYPES =
            DeferredRegister.create(Registries.ENTITY_TYPE, StormlightArchive.MOD_ID);

    public static final DeferredHolder<EntityType<?>, EntityType<Chull>> CHULL = TYPES.register("chull",
            () -> EntityType.Builder.of(Chull::new, MobCategory.CREATURE).sized(1.7f, 1.6f).eyeHeight(1.0f)
                    .clientTrackingRange(10).build("chull"));
    public static final DeferredHolder<EntityType<?>, EntityType<Cremling>> CREMLING = TYPES.register("cremling",
            () -> EntityType.Builder.of(Cremling::new, MobCategory.AMBIENT).sized(0.35f, 0.2f).eyeHeight(0.12f)
                    .clientTrackingRange(6).build("cremling"));
    public static final DeferredHolder<EntityType<?>, EntityType<Lurg>> LURG = TYPES.register("lurg",
            () -> EntityType.Builder.of(Lurg::new, MobCategory.CREATURE).sized(0.4f, 0.25f).eyeHeight(0.2f)
                    .clientTrackingRange(8).build("lurg"));
    public static final DeferredHolder<EntityType<?>, EntityType<Kurl>> KURL = TYPES.register("kurl",
            () -> EntityType.Builder.of(Kurl::new, MobCategory.CREATURE).sized(0.9f, 0.55f).eyeHeight(0.4f)
                    .clientTrackingRange(8).build("kurl"));
    public static final DeferredHolder<EntityType<?>, EntityType<Prickleshell>> PRICKLESHELL = TYPES.register("prickleshell",
            () -> EntityType.Builder.of(Prickleshell::new, MobCategory.CREATURE).sized(0.7f, 0.45f).eyeHeight(0.3f)
                    .clientTrackingRange(8).build("prickleshell"));
    public static final DeferredHolder<EntityType<?>, EntityType<Mink>> MINK = TYPES.register("mink",
            () -> EntityType.Builder.of(Mink::new, MobCategory.CREATURE).sized(0.45f, 0.35f).eyeHeight(0.28f)
                    .clientTrackingRange(8).build("mink"));
    public static final DeferredHolder<EntityType<?>, EntityType<Whitespine>> WHITESPINE = TYPES.register("whitespine",
            () -> EntityType.Builder.of(Whitespine::new, MobCategory.CREATURE).sized(1.4f, 1.2f).eyeHeight(0.9f)
                    .clientTrackingRange(10).build("whitespine"));
    public static final DeferredHolder<EntityType<?>, EntityType<PurelakeFish>> PURELAKE_FISH = TYPES.register("purelake_fish",
            () -> EntityType.Builder.of(PurelakeFish::new, MobCategory.WATER_AMBIENT).sized(0.35f, 0.25f).eyeHeight(0.15f)
                    .clientTrackingRange(4).build("purelake_fish"));
    public static final DeferredHolder<EntityType<?>, EntityType<Sarpenthyn>> SARPENTHYN = TYPES.register("sarpenthyn",
            () -> EntityType.Builder.of(Sarpenthyn::new, MobCategory.WATER_CREATURE).sized(0.6f, 0.45f).eyeHeight(0.35f)
                    .clientTrackingRange(8).build("sarpenthyn"));
    public static final DeferredHolder<EntityType<?>, EntityType<Santhid>> SANTHID = TYPES.register("santhid",
            () -> EntityType.Builder.of(Santhid::new, MobCategory.WATER_CREATURE).sized(4.5f, 3.0f).eyeHeight(1.4f)
                    .passengerAttachments(2.9f).clientTrackingRange(16).build("santhid"));
    public static final DeferredHolder<EntityType<?>, EntityType<Larkin>> LARKIN = TYPES.register("larkin",
            () -> EntityType.Builder.of(Larkin::new, MobCategory.CREATURE).sized(0.35f, 0.25f).eyeHeight(0.18f)
                    .clientTrackingRange(8).build("larkin"));
    public static final DeferredHolder<EntityType<?>, EntityType<Gumfrem>> GUMFREM = TYPES.register("gumfrem",
            () -> EntityType.Builder.of(Gumfrem::new, MobCategory.CREATURE).sized(1.0f, 0.8f).eyeHeight(0.5f)
                    .clientTrackingRange(10).build("gumfrem"));
    public static final DeferredHolder<EntityType<?>, EntityType<Rat>> RAT = TYPES.register("rat",
            () -> EntityType.Builder.of(Rat::new, MobCategory.CREATURE).sized(0.35f, 0.3f).eyeHeight(0.2f)
                    .clientTrackingRange(8).build("rat"));
    public static final DeferredHolder<EntityType<?>, EntityType<MaratDisc>> MARAT_DISC = TYPES.register("marat_disc",
            () -> EntityType.Builder.of(MaratDisc::new, MobCategory.CREATURE).sized(0.6f, 0.3f).eyeHeight(0.2f)
                    .clientTrackingRange(8).build("marat_disc"));
    /** Debris on a highstorm's wind (weather/Highstorms). */
    public static final DeferredHolder<EntityType<?>, EntityType<StormDebris>> STORM_DEBRIS = TYPES.register(
            "storm_debris", () -> EntityType.Builder.<StormDebris>of(StormDebris::new, MobCategory.MISC)
                    .sized(0.4f, 0.4f).clientTrackingRange(6).updateInterval(5).noSave().build("storm_debris"));
    public static final DeferredItem<Item> CHULL_SPAWN_EGG = SAContent.ITEMS.register("chull_spawn_egg",
            () -> new DeferredSpawnEggItem(CHULL, 0x5C4A42, 0xB8A48C, new Item.Properties()));

    public static final DeferredItem<Item> CREMLING_SPAWN_EGG = SAContent.ITEMS.register("cremling_spawn_egg",
            () -> new DeferredSpawnEggItem(CREMLING, 0x6E3634, 0xC48070, new Item.Properties()));

    public static final DeferredItem<Item> LURG_SPAWN_EGG = SAContent.ITEMS.register("lurg_spawn_egg",
            () -> new DeferredSpawnEggItem(LURG, 0x5A5434, 0x6E8A4A, new Item.Properties()));

    public static final DeferredItem<Item> PRICKLESHELL_SPAWN_EGG = SAContent.ITEMS.register("prickleshell_spawn_egg",
            () -> new DeferredSpawnEggItem(PRICKLESHELL, 0x5C5446, 0xC9B98A, new Item.Properties()));
    public static final DeferredItem<Item> KURL_SPAWN_EGG = SAContent.ITEMS.register("kurl_spawn_egg",
            () -> new DeferredSpawnEggItem(KURL, 0x6A6458, 0xB0905C, new Item.Properties()));

    public static final DeferredItem<Item> MINK_SPAWN_EGG = SAContent.ITEMS.register("mink_spawn_egg",
            () -> new DeferredSpawnEggItem(MINK, 0x4A3426, 0xB89878, new Item.Properties()));

    public static final DeferredItem<Item> WHITESPINE_SPAWN_EGG = SAContent.ITEMS.register("whitespine_spawn_egg",
            () -> new DeferredSpawnEggItem(WHITESPINE, 0x5E5648, 0xEDEAE0, new Item.Properties()));
    /** A whitespine's tusk (canon: prized trophies, engraved or carved by artisans). */
    public static final DeferredItem<Item> WHITESPINE_TUSK = SAContent.ITEMS.register("whitespine_tusk",
            () -> new Item(new Item.Properties()));

    public static final DeferredItem<Item> PURELAKE_FISH_SPAWN_EGG = SAContent.ITEMS.register("purelake_fish_spawn_egg",
            () -> new DeferredSpawnEggItem(PURELAKE_FISH, 0xD8A040, 0x3A9AA8, new Item.Properties()));

    public static final DeferredItem<Item> SARPENTHYN_SPAWN_EGG = SAContent.ITEMS.register("sarpenthyn_spawn_egg",
            () -> new DeferredSpawnEggItem(SARPENTHYN, 0x7A5A6A, 0xE0C8A0, new Item.Properties()));

    public static final DeferredItem<Item> SANTHID_SPAWN_EGG = SAContent.ITEMS.register("santhid_spawn_egg",
            () -> new DeferredSpawnEggItem(SANTHID, 0x5A6470, 0x4A8AD0, new Item.Properties()));

    public static final DeferredItem<Item> LARKIN_SPAWN_EGG = SAContent.ITEMS.register("larkin_spawn_egg",
            () -> new DeferredSpawnEggItem(LARKIN, 0x3E3A48, 0xC8D0DC, new Item.Properties()));

    public static final DeferredItem<Item> GUMFREM_SPAWN_EGG = SAContent.ITEMS.register("gumfrem_spawn_egg",
            () -> new DeferredSpawnEggItem(GUMFREM, 0x7A7454, 0xC4B48A, new Item.Properties()));

    public static final DeferredItem<Item> RAT_SPAWN_EGG = SAContent.ITEMS.register("rat_spawn_egg",
            () -> new DeferredSpawnEggItem(RAT, 0x4E4844, 0xB09A90, new Item.Properties()));

    public static final DeferredItem<Item> MARAT_DISC_SPAWN_EGG = SAContent.ITEMS.register("marat_disc_spawn_egg",
            () -> new DeferredSpawnEggItem(MARAT_DISC, 0x8A6A3A, 0xD8C08A, new Item.Properties()));

    /** A shed chull shell, left behind by each molt. */
    public static final DeferredItem<Item> CHULL_MOLT = SAContent.ITEMS.register("chull_molt",
            () -> new Item(new Item.Properties()));
    /**
     * Raw gemhearts ({@code growth.gemhearts} in creature/chull.json). Chulls only ever carry the two smallest, however
     * old: the big ones are for greatshells such as chasmfiends, later.
     */
    public static final DeferredItem<Item> TINY_GEMHEART = SAContent.ITEMS.register("tiny_gemheart",
            () -> new Item(new Item.Properties()));
    public static final DeferredItem<Item> SMALL_GEMHEART = SAContent.ITEMS.register("small_gemheart",
            () -> new Item(new Item.Properties().rarity(net.minecraft.world.item.Rarity.UNCOMMON)));

    private SAEntities() {
    }

    public static void register(IEventBus modBus) {
        TYPES.register(modBus);
        SASounds.register(modBus);
        modBus.addListener((EntityAttributeCreationEvent e) -> e.put(CHULL.get(), Chull.createAttributes().build()));
        modBus.addListener((EntityAttributeCreationEvent e) -> e.put(CREMLING.get(), Cremling.createAttributes().build()));
        modBus.addListener((EntityAttributeCreationEvent e) -> e.put(LURG.get(), Lurg.createAttributes().build()));
        modBus.addListener((EntityAttributeCreationEvent e) -> e.put(KURL.get(), Kurl.createAttributes().build()));
        modBus.addListener((EntityAttributeCreationEvent e) -> e.put(PRICKLESHELL.get(), Prickleshell.createAttributes().build()));
        modBus.addListener((EntityAttributeCreationEvent e) -> e.put(MINK.get(), Mink.createAttributes().build()));
        modBus.addListener((EntityAttributeCreationEvent e) -> e.put(WHITESPINE.get(), Whitespine.createAttributes().build()));
        modBus.addListener((EntityAttributeCreationEvent e) -> e.put(PURELAKE_FISH.get(), PurelakeFish.createAttributes().build()));
        modBus.addListener((EntityAttributeCreationEvent e) -> e.put(SARPENTHYN.get(), Sarpenthyn.createAttributes().build()));
        modBus.addListener((EntityAttributeCreationEvent e) -> e.put(SANTHID.get(), Santhid.createAttributes().build()));
        modBus.addListener((EntityAttributeCreationEvent e) -> e.put(LARKIN.get(), Larkin.createAttributes().build()));
        modBus.addListener((EntityAttributeCreationEvent e) -> e.put(GUMFREM.get(), Gumfrem.createAttributes().build()));
        modBus.addListener((EntityAttributeCreationEvent e) -> e.put(RAT.get(), Rat.createAttributes().build()));
        modBus.addListener((EntityAttributeCreationEvent e) -> e.put(MARAT_DISC.get(), MaratDisc.createAttributes().build()));
        modBus.addListener((RegisterSpawnPlacementsEvent e) -> e.register(CHULL.get(), SpawnPlacementTypes.ON_GROUND,
                Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, Chull::canSpawn, RegisterSpawnPlacementsEvent.Operation.REPLACE));
        modBus.addListener((RegisterSpawnPlacementsEvent e) -> e.register(CREMLING.get(), SpawnPlacementTypes.ON_GROUND,
                Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, Cremling::canSpawn, RegisterSpawnPlacementsEvent.Operation.REPLACE));
        modBus.addListener((RegisterSpawnPlacementsEvent e) -> e.register(LURG.get(), SpawnPlacementTypes.ON_GROUND,
                Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, Lurg::canSpawn, RegisterSpawnPlacementsEvent.Operation.REPLACE));
        modBus.addListener((RegisterSpawnPlacementsEvent e) -> e.register(KURL.get(), SpawnPlacementTypes.ON_GROUND,
                Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, Kurl::canSpawn, RegisterSpawnPlacementsEvent.Operation.REPLACE));
        modBus.addListener((RegisterSpawnPlacementsEvent e) -> e.register(PRICKLESHELL.get(), SpawnPlacementTypes.ON_GROUND,
                Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, Prickleshell::canSpawn, RegisterSpawnPlacementsEvent.Operation.REPLACE));
        modBus.addListener((RegisterSpawnPlacementsEvent e) -> e.register(MINK.get(), SpawnPlacementTypes.ON_GROUND,
                Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, Mink::canSpawn, RegisterSpawnPlacementsEvent.Operation.REPLACE));
        modBus.addListener((RegisterSpawnPlacementsEvent e) -> e.register(WHITESPINE.get(), SpawnPlacementTypes.ON_GROUND,
                Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, Whitespine::canSpawn, RegisterSpawnPlacementsEvent.Operation.REPLACE));
        modBus.addListener((RegisterSpawnPlacementsEvent e) -> e.register(PURELAKE_FISH.get(), SpawnPlacementTypes.IN_WATER,
                Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, PurelakeFish::canSpawn, RegisterSpawnPlacementsEvent.Operation.REPLACE));
        modBus.addListener((RegisterSpawnPlacementsEvent e) -> e.register(SARPENTHYN.get(), SpawnPlacementTypes.IN_WATER,
                Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, Sarpenthyn::canSpawn, RegisterSpawnPlacementsEvent.Operation.REPLACE));
        modBus.addListener((RegisterSpawnPlacementsEvent e) -> e.register(SANTHID.get(), SpawnPlacementTypes.IN_WATER,
                Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, Santhid::canSpawn, RegisterSpawnPlacementsEvent.Operation.REPLACE));
        modBus.addListener((RegisterSpawnPlacementsEvent e) -> e.register(LARKIN.get(), SpawnPlacementTypes.ON_GROUND,
                Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, Larkin::canSpawn, RegisterSpawnPlacementsEvent.Operation.REPLACE));
        // pigs in Roshar's farm country stand on stone and crem, not grass: let them spawn on any sturdy ground there
        modBus.addListener((RegisterSpawnPlacementsEvent e) -> e.register(net.minecraft.world.entity.EntityType.PIG,
                (net.minecraft.world.entity.SpawnPlacementType) null, null,
                (type, level, reason, pos, random) -> level.getLevel().dimension().location().getNamespace().equals("stormlight_archive")
                        && level.getBlockState(pos.below()).isFaceSturdy(level, pos.below(), net.minecraft.core.Direction.UP)
                        && level.getRawBrightness(pos, 0) > 8,
                RegisterSpawnPlacementsEvent.Operation.OR));
        // the LOTR port's wild boars (spawned in the farm country by biome modifier lotr_boars, only with lotr_port
        // loaded) get the same rule; looked up by id so this mod never needs lotr
        modBus.addListener((RegisterSpawnPlacementsEvent e) -> net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE
                .getOptional(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("lotr_port", "wild_boar"))
                .ifPresent(type -> registerFarmGround(e, type)));
        modBus.addListener((RegisterSpawnPlacementsEvent e) -> e.register(RAT.get(), SpawnPlacementTypes.ON_GROUND,
                Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, Rat::canSpawn, RegisterSpawnPlacementsEvent.Operation.REPLACE));
        modBus.addListener((RegisterSpawnPlacementsEvent e) -> e.register(GUMFREM.get(), SpawnPlacementTypes.ON_GROUND,
                Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, Gumfrem::canSpawn, RegisterSpawnPlacementsEvent.Operation.REPLACE));
        modBus.addListener((RegisterSpawnPlacementsEvent e) -> e.register(MARAT_DISC.get(), SpawnPlacementTypes.ON_GROUND,
                Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, MaratDisc::canSpawn, RegisterSpawnPlacementsEvent.Operation.REPLACE));
    }

    @SuppressWarnings("unchecked")
    private static <T extends net.minecraft.world.entity.Entity> void registerFarmGround(RegisterSpawnPlacementsEvent e,
            net.minecraft.world.entity.EntityType<T> type) {
        e.register(type, (net.minecraft.world.entity.SpawnPlacementType) null, null,
                (t, level, reason, pos, random) -> level.getLevel().dimension().location().getNamespace().equals("stormlight_archive")
                        && level.getBlockState(pos.below()).isFaceSturdy(level, pos.below(), net.minecraft.core.Direction.UP)
                        && level.getRawBrightness(pos, 0) > 8,
                RegisterSpawnPlacementsEvent.Operation.OR);
    }
}
