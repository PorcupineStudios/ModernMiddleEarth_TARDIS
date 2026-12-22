package com.porcupinestudios.stormlight.entity.spren;

import com.porcupinestudios.stormlight.SAContent;
import com.porcupinestudios.stormlight.StormlightArchive;
import java.util.EnumMap;
import java.util.Map;
import net.minecraft.core.registries.Registries;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.SpawnPlacementTypes;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.levelgen.Heightmap;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.DeferredSpawnEggItem;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.AddReloadListenerEvent;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.event.entity.RegisterSpawnPlacementsEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Registers the intelligent spren: a type and a spawn egg for each {@link SprenKind}, their tuning and companions. */
public final class RadiantSprens {
    /** Every kind that bonds Radiants. */
    public static final TagKey<EntityType<?>> TAG =
            TagKey.create(Registries.ENTITY_TYPE, StormlightArchive.id("radiant_spren"));

    private static final DeferredRegister<EntityType<?>> TYPES =
            DeferredRegister.create(Registries.ENTITY_TYPE, StormlightArchive.MOD_ID);
    private static final Map<SprenKind, DeferredHolder<EntityType<?>, EntityType<RadiantSpren>>> BY_KIND =
            new EnumMap<>(SprenKind.class);

    static {
        for (SprenKind kind : SprenKind.values()) {
            // ambient: they fill their own small cap in Shadesmar and wander off when nobody is near
            var type = TYPES.<EntityType<RadiantSpren>>register(kind.id(), () -> EntityType.Builder
                    .<RadiantSpren>of(RadiantSpren::new, MobCategory.AMBIENT).sized(0.6f, 1.8f).fireImmune()
                    .clientTrackingRange(8).updateInterval(2).build(kind.id()));
            BY_KIND.put(kind, type);
            SAContent.ITEMS.register(kind.id() + "_spawn_egg",
                    () -> new DeferredSpawnEggItem(type, kind.eggBack, kind.eggSpots, new Item.Properties()));
        }
    }

    private RadiantSprens() {
    }

    public static EntityType<RadiantSpren> type(SprenKind kind) {
        return BY_KIND.get(kind).get();
    }

    public static void register(IEventBus modBus) {
        TYPES.register(modBus);
        modBus.addListener((EntityAttributeCreationEvent e) -> {
            for (SprenKind kind : SprenKind.values()) {
                e.put(type(kind), RadiantSpren.createAttributes().build());
            }
        });
        modBus.addListener((RegisterSpawnPlacementsEvent e) -> {
            for (SprenKind kind : SprenKind.values()) {
                e.register(type(kind), SpawnPlacementTypes.ON_GROUND, Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                        RadiantSpren::canSpawn, RegisterSpawnPlacementsEvent.Operation.REPLACE);
            }
        });
        NeoForge.EVENT_BUS.addListener((AddReloadListenerEvent e) -> e.addListener(new SprenTuning.Loader()));
        SprenCompanions.register();
    }
}
