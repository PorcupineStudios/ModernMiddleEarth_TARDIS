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
