package com.porcupinestudios.stormlight.entity.fauna;

import com.porcupinestudios.stormlight.SAContent;
import com.porcupinestudios.stormlight.StormlightArchive;
import net.minecraft.core.particles.ParticleType;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.core.registries.Registries;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.SpawnPlacementTypes;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.level.levelgen.Heightmap;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.DeferredSpawnEggItem;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.AddReloadListenerEvent;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.event.entity.RegisterSpawnPlacementsEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * The fauna pass (docs/plans/roshar-fauna.md): axehounds, chasmfiends, skyeels, whitespines and shalebucks, on the API's rigs. Their types,
 * attributes, spawn rules, sounds, spren particles, gemhearts and spawn eggs; tuning {@code fauna/<name>.json}.
 */
public final class Fauna {
    private static final DeferredRegister<EntityType<?>> TYPES =
            DeferredRegister.create(Registries.ENTITY_TYPE, StormlightArchive.MOD_ID);
    private static final DeferredRegister<SoundEvent> SOUNDS =
            DeferredRegister.create(Registries.SOUND_EVENT, StormlightArchive.MOD_ID);
    private static final DeferredRegister<ParticleType<?>> PARTICLES =
            DeferredRegister.create(Registries.PARTICLE_TYPE, StormlightArchive.MOD_ID);
    private static final DeferredRegister<net.minecraft.world.effect.MobEffect> EFFECTS =
            DeferredRegister.create(Registries.MOB_EFFECT, StormlightArchive.MOD_ID);

    // sizes at scale 1: the rig's own scale multiplies them (RigDriver.dimensions)
    public static final DeferredHolder<EntityType<?>, EntityType<Axehound>> AXEHOUND = TYPES.register("axehound",
            () -> EntityType.Builder.of(Axehound::new, MobCategory.CREATURE).sized(1.6f, 1.9f).eyeHeight(1.6f)
                    .clientTrackingRange(10).build("axehound"));
    public static final DeferredHolder<EntityType<?>, EntityType<Chasmfiend>> CHASMFIEND = TYPES.register(
            "chasmfiend", () -> EntityType.Builder.of(Chasmfiend::new, MobCategory.MONSTER).sized(2.0f, 3.0f)
                    .eyeHeight(2.2f).clientTrackingRange(16).fireImmune().build("chasmfiend"));
    public static final DeferredHolder<EntityType<?>, EntityType<Skyeel>> SKYEEL = TYPES.register("skyeel",
            () -> EntityType.Builder.of(Skyeel::new, MobCategory.AMBIENT).sized(1.8f, 0.8f).eyeHeight(0.5f)
                    .clientTrackingRange(10).build("skyeel"));
    public static final DeferredHolder<EntityType<?>, EntityType<Whitespine>> WHITESPINE = TYPES.register("whitespine",
            () -> EntityType.Builder.of(Whitespine::new, MobCategory.CREATURE).sized(2.2f, 2.8f).eyeHeight(1.85f)
                    .clientTrackingRange(10).build("whitespine"));

    public static final DeferredHolder<EntityType<?>, EntityType<Shalebuck>> SHALEBUCK = TYPES.register("shalebuck",
            () -> EntityType.Builder.of(Shalebuck::new, MobCategory.CREATURE).sized(1.25f, 1.8f).eyeHeight(1.6f)
                    .clientTrackingRange(10).build("shalebuck"));

    public static final DeferredItem<Item> AXEHOUND_SPAWN_EGG = SAContent.ITEMS.register("axehound_spawn_egg",
            () -> new DeferredSpawnEggItem(AXEHOUND, 0x6E5F55, 0xA8977F, new Item.Properties()));
    public static final DeferredItem<Item> CHASMFIEND_SPAWN_EGG = SAContent.ITEMS.register("chasmfiend_spawn_egg",
            () -> new DeferredSpawnEggItem(CHASMFIEND, 0x3E3248, 0x5AA070, new Item.Properties()));
    public static final DeferredItem<Item> SKYEEL_SPAWN_EGG = SAContent.ITEMS.register("skyeel_spawn_egg",
            () -> new DeferredSpawnEggItem(SKYEEL, 0x6C7880, 0xB89C6C, new Item.Properties()));
    public static final DeferredItem<Item> WHITESPINE_SPAWN_EGG = SAContent.ITEMS.register("whitespine_spawn_egg",
            () -> new DeferredSpawnEggItem(WHITESPINE, 0x7A7262, 0xE6E0D0, new Item.Properties()));
    public static final DeferredItem<Item> SHALEBUCK_SPAWN_EGG = SAContent.ITEMS.register("shalebuck_spawn_egg",
            () -> new DeferredSpawnEggItem(SHALEBUCK, 0x5F6F7D, 0xC9CFC6, new Item.Properties()));
    /** Shalebuck meat, its own item so a colony's food can count it apart. */
    public static final DeferredItem<Item> RAW_SHALEBUCK = SAContent.ITEMS.register("raw_shalebuck",
            () -> new Item(new Item.Properties().food(net.minecraft.world.food.Foods.MUTTON)));
    public static final DeferredItem<Item> COOKED_SHALEBUCK = SAContent.ITEMS.register("cooked_shalebuck",
            () -> new Item(new Item.Properties().food(net.minecraft.world.food.Foods.COOKED_MUTTON)));
    /** A light plate of shalebuck shell, shed along its trail or from a dead one. */
    public static final DeferredItem<Item> SHALEBUCK_PLATE = SAContent.ITEMS.register("shalebuck_plate",
            () -> new Item(new Item.Properties()));
    /** A whitespine's tusk: prized (canon); from a dead one, or worked out of a wound. */
    public static final DeferredItem<Item> WHITESPINE_TUSK = SAContent.ITEMS.register("whitespine_tusk",
            () -> new Item(new Item.Properties().rarity(Rarity.UNCOMMON)));
    /** A whitespine's tusk broken off in a wound (TuskWound). */
    public static final DeferredHolder<net.minecraft.world.effect.MobEffect, TuskWound> TUSK_WOUND =
            EFFECTS.register("tusk_wound", TuskWound::new);
    /** A young chasmfiend's gemheart: already larger than any chull's. */
    public static final DeferredItem<Item> LARGE_GEMHEART = SAContent.ITEMS.register("large_gemheart",
            () -> new Item(new Item.Properties().rarity(Rarity.RARE)));
    /** A grown chasmfiend's: a raw, lumpy emerald as big as a man's head, glowing from within. */
    public static final DeferredItem<Item> GREAT_GEMHEART = SAContent.ITEMS.register("great_gemheart",
            () -> new Item(new Item.Properties().rarity(Rarity.EPIC).stacksTo(16)));

    public static final DeferredHolder<ParticleType<?>, SimpleParticleType> LUCKSPREN =
            PARTICLES.register("luckspren", () -> new SimpleParticleType(false));
    public static final DeferredHolder<ParticleType<?>, SimpleParticleType> SMOKESPREN =
            PARTICLES.register("smokespren", () -> new SimpleParticleType(false));

    /** What axehounds eat, are tamed and bred with (raw meat by default). */
    public static final TagKey<Item> AXEHOUND_FOOD = TagKey.create(Registries.ITEM, StormlightArchive.id("axehound_food"));
    /** What a hungry wild pack hunts. */
    public static final TagKey<EntityType<?>> AXEHOUND_PREY =
            TagKey.create(Registries.ENTITY_TYPE, StormlightArchive.id("axehound_prey"));
    /** What a chasmfiend stops to eat when it lies before it (meat thrown down to it, as Shallan did). */
    public static final TagKey<Item> CHASMFIEND_BAIT = TagKey.create(Registries.ITEM, StormlightArchive.id("chasmfiend_bait"));
    /** What a skyeel dives for, alive... */
    public static final TagKey<EntityType<?>> SKYEEL_PREY =
            TagKey.create(Registries.ENTITY_TYPE, StormlightArchive.id("skyeel_prey"));
    /** ...and lying about (fish on the docks). */
    public static final TagKey<Item> SKYEEL_PREY_ITEMS = TagKey.create(Registries.ITEM, StormlightArchive.id("skyeel_prey_items"));

    /** What a hungry whitespine pack hunts. */
    public static final TagKey<EntityType<?>> WHITESPINE_PREY =
            TagKey.create(Registries.ENTITY_TYPE, StormlightArchive.id("whitespine_prey"));
    /** What it eats lying about (the meat of a kill). */
    public static final TagKey<Item> WHITESPINE_FOOD = TagKey.create(Registries.ITEM, StormlightArchive.id("whitespine_food"));

    /** What shalebucks eat, breed with and (tame) follow. */
    public static final TagKey<Item> SHALEBUCK_FOOD = TagKey.create(Registries.ITEM, StormlightArchive.id("shalebuck_food"));
    /** What makes a wild herd wary in a player's hand. */
    public static final TagKey<Item> SHALEBUCK_ALARMING = TagKey.create(Registries.ITEM, StormlightArchive.id("shalebuck_alarming"));
    /** What any herd runs from. */
    public static final TagKey<EntityType<?>> SHALEBUCK_FEARS =
            TagKey.create(Registries.ENTITY_TYPE, StormlightArchive.id("shalebuck_fears"));

    // sounds (the files and subtitles: sounds.json, from tools/fauna.py)
    public static final DeferredHolder<SoundEvent, SoundEvent> AXEHOUND_TRUMPET = sound("axehound.trumpet");
    public static final DeferredHolder<SoundEvent, SoundEvent> AXEHOUND_AMBIENT = sound("axehound.ambient");
    public static final DeferredHolder<SoundEvent, SoundEvent> AXEHOUND_WHINE = sound("axehound.whine");
    public static final DeferredHolder<SoundEvent, SoundEvent> AXEHOUND_GROWL = sound("axehound.growl");
    public static final DeferredHolder<SoundEvent, SoundEvent> AXEHOUND_HURT = sound("axehound.hurt");
    public static final DeferredHolder<SoundEvent, SoundEvent> AXEHOUND_DEATH = sound("axehound.death");
    public static final DeferredHolder<SoundEvent, SoundEvent> AXEHOUND_STEP = sound("axehound.step");
    public static final DeferredHolder<SoundEvent, SoundEvent> CHASMFIEND_TRUMPET = sound("chasmfiend.trumpet");
    public static final DeferredHolder<SoundEvent, SoundEvent> CHASMFIEND_AMBIENT = sound("chasmfiend.ambient");
    public static final DeferredHolder<SoundEvent, SoundEvent> CHASMFIEND_CLICK = sound("chasmfiend.click");
    public static final DeferredHolder<SoundEvent, SoundEvent> CHASMFIEND_HURT = sound("chasmfiend.hurt");
    public static final DeferredHolder<SoundEvent, SoundEvent> CHASMFIEND_DEATH = sound("chasmfiend.death");
    public static final DeferredHolder<SoundEvent, SoundEvent> CHASMFIEND_STEP = sound("chasmfiend.step");
    public static final DeferredHolder<SoundEvent, SoundEvent> CHASMFIEND_FEED = sound("chasmfiend.feed");
    public static final DeferredHolder<SoundEvent, SoundEvent> CHASMFIEND_SLAM = sound("chasmfiend.slam");
    public static final DeferredHolder<SoundEvent, SoundEvent> SKYEEL_CALL = sound("skyeel.call");
    public static final DeferredHolder<SoundEvent, SoundEvent> SKYEEL_HISS = sound("skyeel.hiss");
    public static final DeferredHolder<SoundEvent, SoundEvent> SKYEEL_FILL = sound("skyeel.fill");
    public static final DeferredHolder<SoundEvent, SoundEvent> SKYEEL_FLAP = sound("skyeel.flap");
    public static final DeferredHolder<SoundEvent, SoundEvent> SKYEEL_HURT = sound("skyeel.hurt");
    public static final DeferredHolder<SoundEvent, SoundEvent> SKYEEL_DEATH = sound("skyeel.death");
    public static final DeferredHolder<SoundEvent, SoundEvent> WHITESPINE_ROAR = sound("whitespine.roar");
    public static final DeferredHolder<SoundEvent, SoundEvent> WHITESPINE_AMBIENT = sound("whitespine.ambient");
    public static final DeferredHolder<SoundEvent, SoundEvent> WHITESPINE_SNIFF = sound("whitespine.sniff");
    public static final DeferredHolder<SoundEvent, SoundEvent> WHITESPINE_RATTLE = sound("whitespine.rattle");
    public static final DeferredHolder<SoundEvent, SoundEvent> WHITESPINE_GROWL = sound("whitespine.growl");
    public static final DeferredHolder<SoundEvent, SoundEvent> WHITESPINE_HURT = sound("whitespine.hurt");
    public static final DeferredHolder<SoundEvent, SoundEvent> WHITESPINE_DEATH = sound("whitespine.death");
    public static final DeferredHolder<SoundEvent, SoundEvent> WHITESPINE_STEP = sound("whitespine.step");
    public static final DeferredHolder<SoundEvent, SoundEvent> WHITESPINE_GORE = sound("whitespine.gore");

    public static final DeferredHolder<SoundEvent, SoundEvent> SHALEBUCK_AMBIENT = sound("shalebuck.ambient");
    public static final DeferredHolder<SoundEvent, SoundEvent> SHALEBUCK_CLICK = sound("shalebuck.click");
    public static final DeferredHolder<SoundEvent, SoundEvent> SHALEBUCK_LOCK = sound("shalebuck.lock");
    public static final DeferredHolder<SoundEvent, SoundEvent> SHALEBUCK_GRAZE = sound("shalebuck.graze");
    public static final DeferredHolder<SoundEvent, SoundEvent> SHALEBUCK_HURT = sound("shalebuck.hurt");
    public static final DeferredHolder<SoundEvent, SoundEvent> SHALEBUCK_DEATH = sound("shalebuck.death");
    public static final DeferredHolder<SoundEvent, SoundEvent> SHALEBUCK_STEP = sound("shalebuck.step");

    private Fauna() {
    }

    private static DeferredHolder<SoundEvent, SoundEvent> sound(String name) {
        String id = "entity." + name;
        return SOUNDS.register(id, () -> SoundEvent.createVariableRangeEvent(StormlightArchive.id(id)));
    }

    public static void register(IEventBus modBus) {
        TYPES.register(modBus);
        SOUNDS.register(modBus);
        PARTICLES.register(modBus);
        EFFECTS.register(modBus);
        modBus.addListener((EntityAttributeCreationEvent e) -> {
            e.put(AXEHOUND.get(), Axehound.createAttributes().build());
            e.put(CHASMFIEND.get(), Chasmfiend.createAttributes().build());
            e.put(SKYEEL.get(), Skyeel.createAttributes().build());
            e.put(WHITESPINE.get(), Whitespine.createAttributes().build());
            e.put(SHALEBUCK.get(), Shalebuck.createAttributes().build());
        });
        modBus.addListener((RegisterSpawnPlacementsEvent e) -> {
            e.register(AXEHOUND.get(), SpawnPlacementTypes.ON_GROUND, Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                    Axehound::canSpawn, RegisterSpawnPlacementsEvent.Operation.REPLACE);
            e.register(SKYEEL.get(), SpawnPlacementTypes.NO_RESTRICTIONS, Heightmap.Types.MOTION_BLOCKING,
                    Skyeel::canSpawn, RegisterSpawnPlacementsEvent.Operation.REPLACE);
            e.register(CHASMFIEND.get(), SpawnPlacementTypes.ON_GROUND, Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                    Chasmfiend::canSpawn, RegisterSpawnPlacementsEvent.Operation.REPLACE);
            e.register(WHITESPINE.get(), SpawnPlacementTypes.ON_GROUND, Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                    Whitespine::canSpawn, RegisterSpawnPlacementsEvent.Operation.REPLACE);
            e.register(SHALEBUCK.get(), SpawnPlacementTypes.ON_GROUND, Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                    Shalebuck::canSpawn, RegisterSpawnPlacementsEvent.Operation.REPLACE);
        });
        NeoForge.EVENT_BUS.addListener((AddReloadListenerEvent e) -> e.addListener(new FaunaTuning.Loader()));
        Chasmfiend.registerEvents();
        ChasmfiendSpawner.register();
        ScentTrails.register();
        TuskWound.register();
    }
}
