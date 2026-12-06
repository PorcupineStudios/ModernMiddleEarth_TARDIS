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
    public static final DeferredItem<Item> CHULL_SPAWN_EGG = SAContent.ITEMS.register("chull_spawn_egg",
            () -> new DeferredSpawnEggItem(CHULL, 0x5C4A42, 0xB8A48C, new Item.Properties()));

    /** A shed chull shell, left behind by each molt. */
    public static final DeferredItem<Item> CHULL_MOLT = SAContent.ITEMS.register("chull_molt",
            () -> new Item(new Item.Properties()));
    /** Gemhearts, by the size of the chull they came from ({@code growth.gemhearts} in creature/chull.json). */
    public static final DeferredItem<Item> SMALL_GEMHEART = SAContent.ITEMS.register("small_gemheart",
            () -> new Item(new Item.Properties()));
    public static final DeferredItem<Item> GEMHEART = SAContent.ITEMS.register("gemheart",
            () -> new Item(new Item.Properties().rarity(net.minecraft.world.item.Rarity.UNCOMMON)));
    public static final DeferredItem<Item> GREAT_GEMHEART = SAContent.ITEMS.register("great_gemheart",
            () -> new Item(new Item.Properties().rarity(net.minecraft.world.item.Rarity.RARE).stacksTo(16)));

    private SAEntities() {
    }

    public static void register(IEventBus modBus) {
        TYPES.register(modBus);
        SASounds.register(modBus);
        modBus.addListener((EntityAttributeCreationEvent e) -> e.put(CHULL.get(), Chull.createAttributes().build()));
        modBus.addListener((RegisterSpawnPlacementsEvent e) -> e.register(CHULL.get(), SpawnPlacementTypes.ON_GROUND,
                Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, Chull::canSpawn, RegisterSpawnPlacementsEvent.Operation.REPLACE));
    }
}
