package com.porcupinestudios.stormlight.shadesmar;

import com.porcupinestudios.stormlight.SAContent;
import com.porcupinestudios.stormlight.StormlightArchive;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Shadesmar's bead sea, put together ({@code docs/plans/bead-ocean.md}). */
public final class ShadesmarBeads {
    private static final DeferredRegister<DataComponentType<?>> COMPONENTS =
            DeferredRegister.create(Registries.DATA_COMPONENT_TYPE, StormlightArchive.MOD_ID);

    /** The block a bead is the soul of. */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<ResourceLocation>> SOUL =
            COMPONENTS.register("bead_soul", () -> DataComponentType.<ResourceLocation>builder()
                    .persistent(ResourceLocation.CODEC).networkSynchronized(ResourceLocation.STREAM_CODEC).build());

    public static final DeferredItem<Item> SOUL_BEAD = SAContent.ITEMS.register("soul_bead",
            () -> new SoulBeadItem(new Item.Properties().stacksTo(16)));

    private ShadesmarBeads() {
    }

    public static void register(IEventBus modBus) {
        COMPONENTS.register(modBus);
        BeadSettings.register(modBus);
        BeadSouls.register();
        BeadSea.register();
    }
}
