package com.porcupinestudios.stormlight;

import com.porcupinestudios.stormlight.block.BeadsBlock;
import com.porcupinestudios.stormlight.block.CremLayerBlock;
import com.porcupinestudios.stormlight.block.RockbudBlock;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Blocks, their items and the creative tab. */
public final class SAContent {
    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(StormlightArchive.MOD_ID);
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(StormlightArchive.MOD_ID);
    private static final DeferredRegister<CreativeModeTab> TABS =
            DeferredRegister.create(Registries.CREATIVE_MODE_TAB, StormlightArchive.MOD_ID);

    /** Bare rock with grass growing out of pinholes; the grass pulls in near movement (renderer: later phase). */
    public static final DeferredBlock<Block> STONEGRASS = BLOCKS.registerSimpleBlock("stonegrass",
            BlockBehaviour.Properties.ofFullCopy(Blocks.STONE).mapColor(MapColor.GRASS));
    /** A full block of dried crem. */
    public static final DeferredBlock<Block> CREM = BLOCKS.registerSimpleBlock("crem",
            BlockBehaviour.Properties.of().mapColor(MapColor.TERRACOTTA_BROWN).strength(0.8f).sound(SoundType.MUD_BRICKS));
    /** One to eight layers of crem, like snow. */
    public static final DeferredBlock<CremLayerBlock> CREM_LAYER = BLOCKS.registerBlock("crem_layer", CremLayerBlock::new,
            BlockBehaviour.Properties.of().mapColor(MapColor.TERRACOTTA_BROWN).strength(0.3f).sound(SoundType.MUD)
                    .forceSolidOff().pushReaction(PushReaction.DESTROY));
    public static final DeferredBlock<RockbudBlock> ROCKBUD = BLOCKS.registerBlock("rockbud", RockbudBlock::new,
            BlockBehaviour.Properties.of().mapColor(MapColor.STONE).strength(0.5f).sound(SoundType.STONE)
                    .noOcclusion().pushReaction(PushReaction.DESTROY));
    /** Shadesmar's glass beads: also the dimension's "fluid" below the bead line. */
    public static final DeferredBlock<BeadsBlock> BEADS = BLOCKS.registerBlock("beads", BeadsBlock::new,
            BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_BLUE).strength(0.2f).sound(SoundType.AMETHYST)
                    .noCollission().noOcclusion().isViewBlocking((s, l, p) -> false)
                    .isSuffocating((s, l, p) -> false).replaceable());

    static {
        ITEMS.registerSimpleBlockItem(STONEGRASS);
        ITEMS.registerSimpleBlockItem(CREM);
        ITEMS.registerSimpleBlockItem(CREM_LAYER);
        ITEMS.registerSimpleBlockItem(ROCKBUD);
        ITEMS.registerSimpleBlockItem(BEADS);
    }

    public static final DeferredHolder<CreativeModeTab, CreativeModeTab> TAB = TABS.register("stormlight_archive",
            () -> CreativeModeTab.builder()
                    .title(Component.translatable("itemGroup.stormlight_archive"))
                    .icon(() -> new ItemStack(STONEGRASS.get()))
                    .displayItems((params, out) -> ITEMS.getEntries().forEach(i -> out.accept(i.get())))
                    .build());

    private SAContent() {
    }

    public static void register(IEventBus modBus) {
        BLOCKS.register(modBus);
        ITEMS.register(modBus);
        TABS.register(modBus);
    }
}
