package com.porcupinestudios.stormlight.shadesmar;

import com.porcupinestudios.stormlight.SAContent;
import com.porcupinestudios.stormlight.StormlightArchive;
import com.porcupinestudios.stormlight.block.FirmBeadsBlockEntity;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.entity.BlockEntityType;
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

    private static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES =
            DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, StormlightArchive.MOD_ID);
    /** Remembers which object a shape is, so it can look like it. */
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<FirmBeadsBlockEntity>> FIRM_BEADS_ENTITY =
            BLOCK_ENTITIES.register("firm_beads", () -> BlockEntityType.Builder
                    .of(FirmBeadsBlockEntity::new, SAContent.FIRM_BEADS.get()).build(null));

    private ShadesmarBeads() {
    }

    public static void register(IEventBus modBus) {
        COMPONENTS.register(modBus);
        BLOCK_ENTITIES.register(modBus);
        BeadSettings.register(modBus);
        BeadSouls.register();
        BeadSea.register();
    }
}
