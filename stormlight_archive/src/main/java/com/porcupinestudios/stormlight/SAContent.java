package com.porcupinestudios.stormlight;

import com.porcupinestudios.stormlight.block.BeadsBlock;
import com.porcupinestudios.stormlight.block.CremLayerBlock;
import com.porcupinestudios.stormlight.block.HangingVineBlock;
import com.porcupinestudios.stormlight.block.RockDoublePlantBlock;
import com.porcupinestudios.stormlight.block.RockPlantBlock;
import com.porcupinestudios.stormlight.block.RockbudBlock;
import com.porcupinestudios.stormlight.block.ShalebarkCrustBlock;
import com.porcupinestudios.stormlight.block.StonegrassBlock;
import com.porcupinestudios.stormlight.block.StrawberryPlantBlock;
import com.porcupinestudios.stormlight.block.UnderwaterPlantBlock;
import com.porcupinestudios.stormlight.block.WaterDecorBlock;
import java.util.ArrayList;
import java.util.List;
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
    /** Items (public: creature spawn eggs register here too, so they join the creative tab). */
    public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(StormlightArchive.MOD_ID);
    private static final DeferredRegister<CreativeModeTab> TABS =
            DeferredRegister.create(Registries.CREATIVE_MODE_TAB, StormlightArchive.MOD_ID);

    /**
     * Stonegrass: tufts that grow from rock or crem and pull in near movement (renderer: later phase). Tinted by the
     * biome's grass colour, like vanilla grass, so it suits every region; walk-through and replaceable.
     */
    public static final DeferredBlock<StonegrassBlock> STONEGRASS = BLOCKS.registerBlock("stonegrass", StonegrassBlock::new,
            BlockBehaviour.Properties.of().mapColor(MapColor.PLANT).replaceable().instabreak().noCollission()
                    .noOcclusion().sound(SoundType.GRASS).offsetType(BlockBehaviour.OffsetType.XYZ)
                    .pushReaction(PushReaction.DESTROY));
    /** Vinebud: a ringed stalk, a cup of leaves, and long pale tendrils; two blocks tall, on rock or crem. */
    public static final DeferredBlock<RockDoublePlantBlock> VINEBUD = BLOCKS.registerBlock("vinebud",
            RockDoublePlantBlock::new, BlockBehaviour.Properties.of().mapColor(MapColor.PLANT).instabreak()
                    .noCollission().noOcclusion().sound(SoundType.GRASS).offsetType(BlockBehaviour.OffsetType.XZ)
                    .pushReaction(PushReaction.DESTROY));
    /** Prickletac ("twisted spine"): a colony whose stem is the old shells each generation of buds builds upon. */
    public static final DeferredBlock<Block> PRICKLETAC_STEM = BLOCKS.registerSimpleBlock("prickletac_stem",
            BlockBehaviour.Properties.of().mapColor(MapColor.TERRACOTTA_WHITE).strength(1.5f).sound(SoundType.BONE_BLOCK));
    /** The prickletac's living tips: spiny tufts at the ends of its branches. */
    public static final DeferredBlock<Block> PRICKLETAC_SPINES = BLOCKS.registerSimpleBlock("prickletac_spines",
            BlockBehaviour.Properties.of().mapColor(MapColor.PLANT).strength(0.3f).sound(SoundType.AZALEA_LEAVES)
                    .noOcclusion().isViewBlocking((s, l, p) -> false).isSuffocating((s, l, p) -> false));
    /** A full block of fresh crem: the darkest stage, as highstorms lay it down. */
    public static final DeferredBlock<Block> CREM = BLOCKS.registerSimpleBlock("crem",
            BlockBehaviour.Properties.of().mapColor(MapColor.TERRACOTTA_BROWN).strength(0.8f).sound(SoundType.MUD_BRICKS));
    /** Crem that has dried out: lighter and firmer, like mud turned to dirt. */
    public static final DeferredBlock<Block> DRIED_CREM = BLOCKS.registerSimpleBlock("dried_crem",
            BlockBehaviour.Properties.of().mapColor(MapColor.TERRACOTTA_PINK).strength(1.0f).sound(SoundType.PACKED_MUD));
    /** Old crem, dried hard and pale: nearly rock, and most of the Shattered Plains' ground. */
    public static final DeferredBlock<Block> HARDENED_CREM = BLOCKS.registerSimpleBlock("hardened_crem",
            BlockBehaviour.Properties.of().mapColor(MapColor.TERRACOTTA_WHITE).strength(1.25f, 4.2f)
                    .requiresCorrectToolForDrops().sound(SoundType.STONE));
    /** Loess: crem dust and sand carried and laid down again by the wind, the tan ground of Roshar's dry lands. */
    public static final DeferredBlock<Block> LOESS = BLOCKS.registerSimpleBlock("loess",
            BlockBehaviour.Properties.of().mapColor(MapColor.SAND).strength(0.9f).sound(SoundType.PACKED_MUD));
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

    // ---- blocks with textures from free texture packs (Minetest Game, Pixel Perfection CE), recoloured for Roshar by
    // tools/export_mod_data.py; credits in assets/stormlight_archive/credits.md

    /** Building stone and natural rock, by region: Azir's red stone, the Frostlands' pale shale, Alethi masonry. */
    public static final List<DeferredBlock<Block>> STONES = new ArrayList<>();
    /** Shalebark: the stony, coral-like plant that crusts eastern rock, as blocks. */
    public static final List<DeferredBlock<Block>> SHALEBARK = new ArrayList<>();
    /** Shalebark as it grows: low crusts of stacked plates, one per colour. */
    public static final List<DeferredBlock<ShalebarkCrustBlock>> SHALEBARK_CRUSTS = new ArrayList<>();
    /** Small plants on bare rock: shalebark fans, Azish scrub. */
    public static final List<DeferredBlock<RockPlantBlock>> PLANTS = new ArrayList<>();

    private static DeferredBlock<Block> stone(String name, MapColor colour, float hardness) {
        DeferredBlock<Block> b = BLOCKS.registerSimpleBlock(name, BlockBehaviour.Properties.ofFullCopy(Blocks.STONE)
                .mapColor(colour).strength(hardness, 6f));
        STONES.add(b);
        return b;
    }

    static {
        stone("azish_stone", MapColor.TERRACOTTA_RED, 1.5f);
        stone("azish_stone_bricks", MapColor.TERRACOTTA_RED, 1.5f);
        stone("azish_sandstone_bricks", MapColor.SAND, 0.8f);
        stone("redrock", MapColor.COLOR_ORANGE, 0.8f);
        stone("cut_redrock", MapColor.COLOR_ORANGE, 0.8f);
        stone("glyph_redrock", MapColor.COLOR_ORANGE, 0.8f);
        stone("frostland_shale", MapColor.QUARTZ, 1.2f);
        stone("frostland_shale_bricks", MapColor.QUARTZ, 1.2f);
        stone("alethi_stone_bricks", MapColor.STONE, 1.5f);
        stone("lakebed_stone", MapColor.SAND, 1.2f);
        stone("greatshell_carapace", MapColor.TERRACOTTA_BLACK, 2.0f);
        stone("horneater_slate", MapColor.DEEPSLATE, 1.8f);
        stone("thaylen_marble", MapColor.QUARTZ, 1.6f);
        stone("veden_marble", MapColor.TERRACOTTA_WHITE, 1.6f);
        stone("dead_carapace", MapColor.TERRACOTTA_WHITE, 1.4f);
        // storm-hardened moss crusting the rock (pass 73: Roshar's ground patches in place of the Overworld's bright moss)
        STONES.add(BLOCKS.registerSimpleBlock("rock_moss", BlockBehaviour.Properties.ofFullCopy(Blocks.STONE)
                .mapColor(MapColor.COLOR_GREEN).strength(1.0f, 4f).sound(SoundType.MOSS)));
        // Urithiru's strata (docs/plans/roshar-regions/urithiru.md): smooth, hard, too hard to scratch with a knife
        stone("strata_brown", MapColor.TERRACOTTA_BROWN, 2.2f);
        stone("strata_yellow", MapColor.TERRACOTTA_YELLOW, 2.2f);
        stone("strata_red", MapColor.TERRACOTTA_RED, 2.2f);
        stone("strata_orange", MapColor.TERRACOTTA_ORANGE, 2.2f);
        stone("strata_emerald", MapColor.EMERALD, 2.2f);
        for (String c : new String[] {"ochre", "ember", "rose", "teal", "bleached"}) {
            SHALEBARK.add(BLOCKS.registerSimpleBlock("shalebark_" + c, BlockBehaviour.Properties.of()
                    .mapColor(MapColor.TERRACOTTA_PINK).strength(1.0f).sound(SoundType.CORAL_BLOCK)
                    .requiresCorrectToolForDrops()));
        }
        for (String c : new String[] {"bleached", "ochre", "rose", "ember", "teal"}) {
            SHALEBARK_CRUSTS.add(BLOCKS.registerBlock("shalebark_crust_" + c, ShalebarkCrustBlock::new,
                    BlockBehaviour.Properties.of().mapColor(MapColor.TERRACOTTA_PINK).strength(0.8f)
                            .sound(SoundType.CORAL_BLOCK).noOcclusion().pushReaction(PushReaction.DESTROY)));
        }
        for (String p : new String[] {"shalebark_fan_rose", "shalebark_fan_ember", "shalebark_fan_gold",
                "shalebark_fan_blue", "azish_scrub", "dead_prickletac"}) {
            PLANTS.add(BLOCKS.registerBlock(p, RockPlantBlock::new, BlockBehaviour.Properties.of()
                    .mapColor(MapColor.PLANT).instabreak().noCollission().noOcclusion()
                    .sound(p.startsWith("shalebark") ? SoundType.CORAL_BLOCK : SoundType.GRASS)
                    .offsetType(BlockBehaviour.OffsetType.XZ).pushReaction(PushReaction.DESTROY)));
        }
    }

    /** Vines hanging in the chasms of the Shattered Plains. */
    public static final DeferredBlock<HangingVineBlock> CHASMVINE = BLOCKS.registerBlock("chasmvine",
            HangingVineBlock::new, BlockBehaviour.Properties.of().mapColor(MapColor.PLANT).instabreak().noCollission()
                    .noOcclusion().sound(SoundType.WEEPING_VINES).pushReaction(PushReaction.DESTROY));
    /** The Purelake (docs/plans/roshar-regions/purelake.md): gnarlroot trees standing in the shallows. */
    public static final DeferredBlock<net.minecraft.world.level.block.RotatedPillarBlock> GNARLROOT_LOG =
            BLOCKS.registerBlock("gnarlroot_log", net.minecraft.world.level.block.RotatedPillarBlock::new,
                    BlockBehaviour.Properties.ofFullCopy(Blocks.MANGROVE_LOG).mapColor(MapColor.TERRACOTTA_GRAY));
    public static final DeferredBlock<com.porcupinestudios.stormlight.block.FoliageBlock> GNARLROOT_FRONDS =
            BLOCKS.registerBlock("gnarlroot_fronds", p -> new com.porcupinestudios.stormlight.block.FoliageBlock(com.porcupinestudios.stormlight.block.FoliageBlock.Form.FROND, p),
                    BlockBehaviour.Properties.ofFullCopy(Blocks.MANGROVE_LEAVES).mapColor(MapColor.WARPED_STEM));
    /** Ribbons swaying in the Purelake's clear water. */
    public static final DeferredBlock<com.porcupinestudios.stormlight.block.RetractingWaterPlantBlock> RIBBONFROND = BLOCKS.registerBlock("ribbonfrond",
            com.porcupinestudios.stormlight.block.RetractingWaterPlantBlock::new, BlockBehaviour.Properties.ofFullCopy(Blocks.SEAGRASS).mapColor(MapColor.COLOR_ORANGE));
    /** Stagm, the brownish tuber that grows in puddles and shallows. */
    public static final DeferredBlock<WaterDecorBlock> STAGM = BLOCKS.registerBlock("stagm", WaterDecorBlock::new,
            BlockBehaviour.Properties.of().mapColor(MapColor.DIRT).instabreak().noCollission().noOcclusion()
                    .sound(SoundType.ROOTED_DIRT).pushReaction(PushReaction.DESTROY));
    /** Pale pebbles on the Purelake's bed. */
    public static final DeferredBlock<WaterDecorBlock> LAKEBED_PEBBLES = BLOCKS.registerBlock("lakebed_pebbles",
            WaterDecorBlock::new, BlockBehaviour.Properties.of().mapColor(MapColor.SAND).instabreak().noCollission()
                    .noOcclusion().sound(SoundType.STONE).pushReaction(PushReaction.DESTROY));
    /** Shinovar (docs/plans/roshar-regions/shinovar.md): wild strawberries, and the berries, which plant it. */
    public static final DeferredBlock<StrawberryPlantBlock> STRAWBERRY_PLANT = BLOCKS.registerBlock("strawberry_plant",
            p -> new StrawberryPlantBlock(SAContent.STRAWBERRIES, p), BlockBehaviour.Properties.ofFullCopy(Blocks.SWEET_BERRY_BUSH)
                    .mapColor(MapColor.PLANT));
    public static final net.neoforged.neoforge.registries.DeferredItem<net.minecraft.world.item.ItemNameBlockItem> STRAWBERRIES =
            ITEMS.register("strawberries", () -> new net.minecraft.world.item.ItemNameBlockItem(STRAWBERRY_PLANT.get(),
                    new net.minecraft.world.item.Item.Properties().food(new net.minecraft.world.food.FoodProperties.Builder()
                            .nutrition(2).saturationModifier(0.3f).build())));
    /** The Reshi Isles (docs/plans/roshar-regions/reshi.md): frondtrees, and tidecup rosettes. */
    public static final DeferredBlock<net.minecraft.world.level.block.RotatedPillarBlock> FRONDTREE_LOG =
            BLOCKS.registerBlock("frondtree_log", net.minecraft.world.level.block.RotatedPillarBlock::new,
                    BlockBehaviour.Properties.ofFullCopy(Blocks.JUNGLE_LOG).mapColor(MapColor.TERRACOTTA_BROWN));
    public static final DeferredBlock<com.porcupinestudios.stormlight.block.FoliageBlock> FRONDTREE_FRONDS =
            BLOCKS.registerBlock("frondtree_fronds", p -> new com.porcupinestudios.stormlight.block.FoliageBlock(com.porcupinestudios.stormlight.block.FoliageBlock.Form.FROND, p),
                    BlockBehaviour.Properties.ofFullCopy(Blocks.JUNGLE_LEAVES).mapColor(MapColor.TERRACOTTA_GREEN));
    public static final DeferredBlock<RockPlantBlock> TIDECUP = BLOCKS.registerBlock("tidecup", RockPlantBlock::new,
            BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_ORANGE).instabreak().noCollission().noOcclusion()
                    .sound(SoundType.GRASS).pushReaction(PushReaction.DESTROY));
    /** The Frostlands (docs/plans/roshar-regions/frostlands.md): rime on the shale's north and shaded faces. */
    public static final DeferredBlock<net.minecraft.world.level.block.GlowLichenBlock> RIMEFROST =
            BLOCKS.registerBlock("rimefrost", net.minecraft.world.level.block.GlowLichenBlock::new,
                    BlockBehaviour.Properties.ofFullCopy(Blocks.GLOW_LICHEN).lightLevel(st -> 0).mapColor(MapColor.ICE)
                            .sound(SoundType.POWDER_SNOW));
    /** Alethkar and the Unclaimed Hills (docs/plans/roshar-regions/alethkar.md): markel trees, stone-barked, and the
     *  snarlbrush that grows in thickets round them. */
    public static final DeferredBlock<net.minecraft.world.level.block.RotatedPillarBlock> MARKEL_LOG =
            BLOCKS.registerBlock("markel_log", net.minecraft.world.level.block.RotatedPillarBlock::new,
                    BlockBehaviour.Properties.ofFullCopy(Blocks.DARK_OAK_LOG).mapColor(MapColor.STONE).strength(3.0f)
                            .sound(SoundType.STONE));
    public static final DeferredBlock<com.porcupinestudios.stormlight.block.StormFoldingLeavesBlock> MARKEL_LEAVES =
            BLOCKS.registerBlock("markel_leaves", p -> new com.porcupinestudios.stormlight.block.StormFoldingLeavesBlock(com.porcupinestudios.stormlight.block.FoliageBlock.Form.PAD, p),
                    BlockBehaviour.Properties.ofFullCopy(Blocks.DARK_OAK_LEAVES).mapColor(MapColor.TERRACOTTA_GREEN));
    public static final DeferredBlock<com.porcupinestudios.stormlight.block.WettingPlantBlock> SNARLBRUSH = BLOCKS.registerBlock("snarlbrush", com.porcupinestudios.stormlight.block.WettingPlantBlock::new,
            BlockBehaviour.Properties.of().mapColor(MapColor.SAND).instabreak().noCollission().noOcclusion()
                    .sound(SoundType.GRASS).offsetType(BlockBehaviour.OffsetType.XZ).pushReaction(PushReaction.DESTROY));
    /** Thaylenah (docs/plans/roshar-regions/thaylenah.md): tall straight mastwood, and soft plants of a mild-storm land. */
    public static final DeferredBlock<net.minecraft.world.level.block.RotatedPillarBlock> MASTWOOD_LOG =
            BLOCKS.registerBlock("mastwood_log", net.minecraft.world.level.block.RotatedPillarBlock::new,
                    BlockBehaviour.Properties.ofFullCopy(Blocks.SPRUCE_LOG).mapColor(MapColor.COLOR_GRAY));
    public static final DeferredBlock<com.porcupinestudios.stormlight.block.FoliageBlock> MASTWOOD_NEEDLES =
            BLOCKS.registerBlock("mastwood_needles", p -> new com.porcupinestudios.stormlight.block.FoliageBlock(com.porcupinestudios.stormlight.block.FoliageBlock.Form.TENDRIL, p),
                    BlockBehaviour.Properties.ofFullCopy(Blocks.SPRUCE_LEAVES).mapColor(MapColor.WARPED_NYLIUM));
    public static final DeferredBlock<com.porcupinestudios.stormlight.block.RetractingPlantBlock> FINGERMOSS = BLOCKS.registerBlock("fingermoss", com.porcupinestudios.stormlight.block.RetractingPlantBlock::new,
            BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_MAGENTA).instabreak().noCollission().noOcclusion()
                    .sound(SoundType.MOSS).offsetType(BlockBehaviour.OffsetType.XZ).pushReaction(PushReaction.DESTROY));
    public static final DeferredBlock<com.porcupinestudios.stormlight.block.RetractingPlantBlock> FRILLBLOOM = BLOCKS.registerBlock("frillbloom", com.porcupinestudios.stormlight.block.RetractingPlantBlock::new,
            BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_ORANGE).instabreak().noCollission().noOcclusion()
                    .sound(SoundType.GRASS).offsetType(BlockBehaviour.OffsetType.XZ).pushReaction(PushReaction.DESTROY));
    /** Jah Keved (docs/plans/roshar-regions/jahkeved.md): jella trees, crem-crusted, with fiery needle leaves. */
    public static final DeferredBlock<net.minecraft.world.level.block.RotatedPillarBlock> JELLA_LOG =
            BLOCKS.registerBlock("jella_log", net.minecraft.world.level.block.RotatedPillarBlock::new,
                    BlockBehaviour.Properties.ofFullCopy(Blocks.OAK_LOG).mapColor(MapColor.TERRACOTTA_BROWN));
    public static final DeferredBlock<com.porcupinestudios.stormlight.block.StormFoldingLeavesBlock> JELLA_LEAVES_GOLD =
            BLOCKS.registerBlock("jella_leaves_gold", p -> new com.porcupinestudios.stormlight.block.StormFoldingLeavesBlock(com.porcupinestudios.stormlight.block.FoliageBlock.Form.TENDRIL, p),
                    BlockBehaviour.Properties.ofFullCopy(Blocks.BIRCH_LEAVES).mapColor(MapColor.COLOR_ORANGE));
    public static final DeferredBlock<com.porcupinestudios.stormlight.block.StormFoldingLeavesBlock> JELLA_LEAVES_ROSE =
            BLOCKS.registerBlock("jella_leaves_rose", p -> new com.porcupinestudios.stormlight.block.StormFoldingLeavesBlock(com.porcupinestudios.stormlight.block.FoliageBlock.Form.TENDRIL, p),
                    BlockBehaviour.Properties.ofFullCopy(Blocks.BIRCH_LEAVES).mapColor(MapColor.COLOR_RED));
    /** Jah Keved: valaplumes (a tree with thin red leaves) and Eyes of Ishi (a spiky bush with big yellow flowers). */
    public static final DeferredBlock<net.minecraft.world.level.block.RotatedPillarBlock> VALAPLUME_LOG =
            BLOCKS.registerBlock("valaplume_log", net.minecraft.world.level.block.RotatedPillarBlock::new,
                    BlockBehaviour.Properties.ofFullCopy(Blocks.BIRCH_LOG).mapColor(MapColor.TERRACOTTA_GRAY));
    public static final DeferredBlock<com.porcupinestudios.stormlight.block.FoliageBlock> VALAPLUME_LEAVES =
            BLOCKS.registerBlock("valaplume_leaves", p -> new com.porcupinestudios.stormlight.block.FoliageBlock(com.porcupinestudios.stormlight.block.FoliageBlock.Form.TENDRIL, p),
                    BlockBehaviour.Properties.ofFullCopy(Blocks.SPRUCE_LEAVES).mapColor(MapColor.COLOR_RED));
    public static final DeferredBlock<RockPlantBlock> EYES_OF_ISHI = BLOCKS.registerBlock("eyes_of_ishi", RockPlantBlock::new,
            BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_YELLOW).instabreak().noCollission().noOcclusion()
                    .sound(SoundType.SWEET_BERRY_BUSH).offsetType(BlockBehaviour.OffsetType.XZ).pushReaction(PushReaction.DESTROY));
    public static final DeferredBlock<RockPlantBlock> EMBERBLOOM = BLOCKS.registerBlock("emberbloom", RockPlantBlock::new,
            BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_RED).instabreak().noCollission().noOcclusion()
                    .sound(SoundType.GRASS).offsetType(BlockBehaviour.OffsetType.XZ).pushReaction(PushReaction.DESTROY));
    /** Herdaz (docs/plans/roshar-regions/herdaz.md): wild lavis polyps, the grainbud the farms of Roshar grow. */
    public static final DeferredBlock<WaterDecorBlock> LAVIS_POLYP = BLOCKS.registerBlock("lavis_polyp", WaterDecorBlock::new,
            BlockBehaviour.Properties.of().mapColor(MapColor.SAND).strength(0.4f).noOcclusion()
                    .sound(SoundType.CORAL_BLOCK).pushReaction(PushReaction.DESTROY));
    /** Kharbranth (docs/plans/roshar-regions/kharbranth.md): bellblooms, pale nodding cups of a mild-storm coast. */
    public static final DeferredBlock<RockPlantBlock> BELLBLOOM = BLOCKS.registerBlock("bellbloom", RockPlantBlock::new,
            BlockBehaviour.Properties.of().mapColor(MapColor.SNOW).instabreak().noCollission().noOcclusion()
                    .sound(SoundType.GRASS).offsetType(BlockBehaviour.OffsetType.XZ).pushReaction(PushReaction.DESTROY));
    /** Rira (docs/plans/roshar-regions/rira.md): sinkwood, the trees of the sunken forests. */
    public static final DeferredBlock<net.minecraft.world.level.block.RotatedPillarBlock> SINKWOOD_LOG =
            BLOCKS.registerBlock("sinkwood_log", net.minecraft.world.level.block.RotatedPillarBlock::new,
                    BlockBehaviour.Properties.ofFullCopy(Blocks.BIRCH_LOG).mapColor(MapColor.COLOR_LIGHT_GRAY));
    public static final DeferredBlock<com.porcupinestudios.stormlight.block.FoliageBlock> SINKWOOD_LEAVES =
            BLOCKS.registerBlock("sinkwood_leaves", p -> new com.porcupinestudios.stormlight.block.FoliageBlock(com.porcupinestudios.stormlight.block.FoliageBlock.Form.PAD, p),
                    BlockBehaviour.Properties.ofFullCopy(Blocks.DARK_OAK_LEAVES).mapColor(MapColor.COLOR_GREEN));
    /** Babatharnam (docs/plans/roshar-regions/babatharnam.md): hinge trees that lie down for storms, and its snails. */
    public static final DeferredBlock<net.minecraft.world.level.block.RotatedPillarBlock> HINGETREE_LOG =
            BLOCKS.registerBlock("hingetree_log", net.minecraft.world.level.block.RotatedPillarBlock::new,
                    BlockBehaviour.Properties.ofFullCopy(Blocks.JUNGLE_LOG).mapColor(MapColor.TERRACOTTA_BROWN));
    public static final DeferredBlock<com.porcupinestudios.stormlight.block.StormFoldingLeavesBlock> HINGETREE_FRONDS =
            BLOCKS.registerBlock("hingetree_fronds", p -> new com.porcupinestudios.stormlight.block.StormFoldingLeavesBlock(com.porcupinestudios.stormlight.block.FoliageBlock.Form.FROND, p),
                    BlockBehaviour.Properties.ofFullCopy(Blocks.JUNGLE_LEAVES).mapColor(MapColor.PLANT));
    public static final DeferredBlock<com.porcupinestudios.stormlight.block.HingeFootBlock> HINGETREE_FOOT =
            BLOCKS.registerBlock("hingetree_foot", com.porcupinestudios.stormlight.block.HingeFootBlock::new,
                    BlockBehaviour.Properties.ofFullCopy(Blocks.JUNGLE_LOG).mapColor(MapColor.TERRACOTTA_BROWN));
    public static final DeferredBlock<WaterDecorBlock> BABATH_SNAIL = BLOCKS.registerBlock("babath_snail", WaterDecorBlock::new,
            BlockBehaviour.Properties.of().mapColor(MapColor.TERRACOTTA_BROWN).instabreak().noCollission().noOcclusion()
                    .sound(SoundType.DECORATED_POT).pushReaction(PushReaction.DESTROY));
    /** Iri (docs/plans/roshar-regions/iri.md): goldgrass, tall and golden on the warm plains. */
    public static final DeferredBlock<RockPlantBlock> GOLDGRASS = BLOCKS.registerBlock("goldgrass", RockPlantBlock::new,
            BlockBehaviour.Properties.of().mapColor(MapColor.GOLD).instabreak().noCollission().noOcclusion().replaceable()
                    .sound(SoundType.GRASS).offsetType(BlockBehaviour.OffsetType.XZ).pushReaction(PushReaction.DESTROY));
    /** Leetail (ours; docs/plans/roshar-regions/highlands.md): pale plumed grass that only grows in the lee of rock,
     *  streaming west from every boulder and step like a tail, where the highstorm wind can't reach it. */
    public static final DeferredBlock<RockPlantBlock> LEETAIL = BLOCKS.registerBlock("leetail", RockPlantBlock::new,
            BlockBehaviour.Properties.of().mapColor(MapColor.TERRACOTTA_LIGHT_GREEN).instabreak().noCollission().noOcclusion().replaceable()
                    .sound(SoundType.GRASS).offsetType(BlockBehaviour.OffsetType.XZ).pushReaction(PushReaction.DESTROY));
    /** Mistcup (ours; docs/plans/roshar-regions/misted.md): squat stone-skinned stalks topped with cups that catch the
     *  Misted Mountains' mist and hold the water, low enough to sit out the storms. */
    /** Nookwort (ours; docs/plans/roshar-regions/highlands.md): a squat fleshy rosette that only takes hold in a nook,
     *  where rock shelters it on two sides at once, so storms from any quarter pass over it. */
    /** Stormlichen (ours; docs/plans/roshar-regions/highlands.md): a crust of rust and gold rosettes pressed flat to the
     *  rock, with nothing for the wind to catch; it colours the grey highlands. */
    public static final DeferredBlock<net.minecraft.world.level.block.CarpetBlock> STORMLICHEN = BLOCKS.registerBlock("stormlichen",
            net.minecraft.world.level.block.CarpetBlock::new,
            BlockBehaviour.Properties.of().mapColor(MapColor.TERRACOTTA_ORANGE).strength(0.1f).noOcclusion().replaceable()
                    .sound(SoundType.MOSS_CARPET).pushReaction(PushReaction.DESTROY));
    /** Rock moss as a carpet, greener where water reaches it: chasm floors, warm pools, mines. */
    public static final DeferredBlock<net.minecraft.world.level.block.CarpetBlock> ROCK_MOSS_CARPET = BLOCKS.registerBlock("rock_moss_carpet",
            net.minecraft.world.level.block.CarpetBlock::new, BlockBehaviour.Properties.ofFullCopy(Blocks.MOSS_CARPET));
    /** Fulgurite (ours; docs/plans/roshar-regions/stormbarrens.md): glassy tubes of fused rock where the storms'
     *  lightning struck, branching up out of the ground; the Storm Barrens take more strikes than anywhere. */
    public static final DeferredBlock<RockPlantBlock> FULGURITE = BLOCKS.registerBlock("fulgurite", RockPlantBlock::new,
            BlockBehaviour.Properties.of().mapColor(MapColor.QUARTZ).strength(0.3f).noCollission().noOcclusion()
                    .sound(SoundType.GLASS).offsetType(BlockBehaviour.OffsetType.XZ).pushReaction(PushReaction.DESTROY)
                    .lightLevel(s -> 2));
    public static final DeferredBlock<RockPlantBlock> NOOKWORT = BLOCKS.registerBlock("nookwort", RockPlantBlock::new,
            BlockBehaviour.Properties.of().mapColor(MapColor.TERRACOTTA_RED).instabreak().noCollission().noOcclusion().replaceable()
                    .sound(SoundType.WET_GRASS).pushReaction(PushReaction.DESTROY));
    public static final DeferredBlock<RockPlantBlock> MISTCUP = BLOCKS.registerBlock("mistcup", RockPlantBlock::new,
            BlockBehaviour.Properties.of().mapColor(MapColor.TERRACOTTA_CYAN).instabreak().noCollission().noOcclusion().replaceable()
                    .sound(SoundType.DECORATED_POT).offsetType(BlockBehaviour.OffsetType.XZ).pushReaction(PushReaction.DESTROY));
    /** Rimeknot (ours; docs/plans/roshar-regions/urithiru.md): a fist-sized knot of thick grey-violet leaves on the bare
     *  rock of the high peaks, where the wind keeps the snow off; it pulls its leaves in tight and sits out the storms. */
    public static final DeferredBlock<RockPlantBlock> RIMEKNOT = BLOCKS.registerBlock("rimeknot", RockPlantBlock::new,
            BlockBehaviour.Properties.of().mapColor(MapColor.TERRACOTTA_PURPLE).instabreak().noCollission().noOcclusion().replaceable()
                    .sound(SoundType.AZALEA_LEAVES).offsetType(BlockBehaviour.OffsetType.XZ).pushReaction(PushReaction.DESTROY));
    /** Rustcup (ours; docs/plans/roshar-regions/makabak.md): a squat cup of leathery rust-red leaves in Emul's dry red rock
     *  country; it drinks the storm water caught in its cup and shuts into a hard knot while the storm passes. */
    public static final DeferredBlock<RockPlantBlock> RUSTCUP = BLOCKS.registerBlock("rustcup", RockPlantBlock::new,
            BlockBehaviour.Properties.of().mapColor(MapColor.TERRACOTTA_RED).instabreak().noCollission().noOcclusion().replaceable()
                    .sound(SoundType.AZALEA_LEAVES).offsetType(BlockBehaviour.OffsetType.XZ).pushReaction(PushReaction.DESTROY));
    /** Stonefist (ours; docs/plans/roshar-regions/stormbarrens.md): a shut bulb of shell plates in the Storm Barrens, only
     *  hard in the lee of rock; it opens a crack between storms and seldom more. */
    /** Barnaclebud (ours; docs/plans/roshar-regions/isles.md): a clump of small ribbed cones on the Uncharted isles' bare
     *  sea rock; each cone opens a fringe of feeding fronds in calm air and clamps its lid shut before a storm. */
    public static final DeferredBlock<RockPlantBlock> BARNACLEBUD = BLOCKS.registerBlock("barnaclebud", RockPlantBlock::new,
            BlockBehaviour.Properties.of().mapColor(MapColor.TERRACOTTA_WHITE).instabreak().noCollission().noOcclusion().replaceable()
                    .sound(SoundType.AZALEA_LEAVES).offsetType(BlockBehaviour.OffsetType.XZ).pushReaction(PushReaction.DESTROY));
    /** Shellcap (ours; docs/plans/roshar-regions/reshi.md): a rosette of flat overlapping scale-leaves on the Reshi isles'
     *  shell ridges, the colour of the greatshell it grows on; before a storm the scales close down flat like roof tiles. */
    public static final DeferredBlock<RockPlantBlock> SHELLCAP = BLOCKS.registerBlock("shellcap", RockPlantBlock::new,
            BlockBehaviour.Properties.of().mapColor(MapColor.TERRACOTTA_ORANGE).instabreak().noCollission().noOcclusion().replaceable()
                    .sound(SoundType.AZALEA_LEAVES).offsetType(BlockBehaviour.OffsetType.XZ).pushReaction(PushReaction.DESTROY));
    /** Clasproot (ours; docs/plans/roshar-regions/hexi.md): a flat leathery disc pressed to the bare rock of the Hexi
     *  scoured slopes, rooted all round its rim so the storms find no edge to lift; a ring of buds at its centre. */
    public static final DeferredBlock<RockPlantBlock> CLASPROOT = BLOCKS.registerBlock("clasproot", RockPlantBlock::new,
            BlockBehaviour.Properties.of().mapColor(MapColor.TERRACOTTA_GREEN).instabreak().noCollission().noOcclusion().replaceable()
                    .sound(SoundType.AZALEA_LEAVES).offsetType(BlockBehaviour.OffsetType.XZ).pushReaction(PushReaction.DESTROY));
    /** Boltcress (ours; docs/plans/roshar-regions/stormbarrens.md): a pale blue-grey fan of strap leaves pressed flat to
     *  the Storm Barrens' fulgurite flats, every leaf combed the same way, away from the Origin the storms blow out of. */
    public static final DeferredBlock<RockPlantBlock> BOLTCRESS = BLOCKS.registerBlock("boltcress", RockPlantBlock::new,
            BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_LIGHT_BLUE).instabreak().noCollission().noOcclusion().replaceable()
                    .sound(SoundType.AZALEA_LEAVES).offsetType(BlockBehaviour.OffsetType.XZ).pushReaction(PushReaction.DESTROY));
    /** Cremwort (ours; docs/plans/roshar-regions/highlands.md, Marat): a squat knob of thick leaves on the Marat crem pans
     *  that lets the crem the storms drop set over it into a shell, leaving only green slits open on top. */
    public static final DeferredBlock<RockPlantBlock> CREMWORT = BLOCKS.registerBlock("cremwort", RockPlantBlock::new,
            BlockBehaviour.Properties.of().mapColor(MapColor.TERRACOTTA_WHITE).instabreak().noCollission().noOcclusion().replaceable()
                    .sound(SoundType.AZALEA_LEAVES).offsetType(BlockBehaviour.OffsetType.XZ).pushReaction(PushReaction.DESTROY));
    /** Pikeleaf (ours; docs/plans/roshar-regions/variants.md, Emul): a tight sheaf of stiff red-brown blades on Emul's
     *  war marches, every blade turned edge-on to the storms so the wind slides past instead of tearing it. */
    public static final DeferredBlock<RockPlantBlock> PIKELEAF = BLOCKS.registerBlock("pikeleaf", RockPlantBlock::new,
            BlockBehaviour.Properties.of().mapColor(MapColor.TERRACOTTA_RED).instabreak().noCollission().noOcclusion().replaceable()
                    .sound(SoundType.AZALEA_LEAVES).offsetType(BlockBehaviour.OffsetType.XZ).pushReaction(PushReaction.DESTROY));
    /** Gritwort (ours; docs/plans/roshar-regions/rira.md): a low grey-green cushion rooted in the gravel round Rira's
     *  mines, its leaves pulled down under the loose grit when a storm comes. */
    public static final DeferredBlock<RockPlantBlock> GRITWORT = BLOCKS.registerBlock("gritwort", RockPlantBlock::new,
            BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_GRAY).instabreak().noCollission().noOcclusion().replaceable()
                    .sound(SoundType.AZALEA_LEAVES).offsetType(BlockBehaviour.OffsetType.XZ).pushReaction(PushReaction.DESTROY));
    /** Foldbell (ours; docs/plans/roshar-regions/steen.md): a low stem bowed under one hanging bell of soft petals on
     *  Steen's town country; before a storm the petals fold up round the stem into a hard pale husk. */
    public static final DeferredBlock<RockPlantBlock> FOLDBELL = BLOCKS.registerBlock("foldbell", RockPlantBlock::new,
            BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_PINK).instabreak().noCollission().noOcclusion().replaceable()
                    .sound(SoundType.AZALEA_LEAVES).offsetType(BlockBehaviour.OffsetType.XZ).pushReaction(PushReaction.DESTROY));
    /** Fancomb (ours; docs/plans/roshar-regions/makabak.md): a stiff open fan of grey-green blades on the Makabak ridge
     *  lanes; before a storm the fan snaps shut and lies flat along the rock, pointing downwind. */
    public static final DeferredBlock<RockPlantBlock> FANCOMB = BLOCKS.registerBlock("fancomb", RockPlantBlock::new,
            BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_GREEN).instabreak().noCollission().noOcclusion().replaceable()
                    .sound(SoundType.AZALEA_LEAVES).offsetType(BlockBehaviour.OffsetType.XZ).pushReaction(PushReaction.DESTROY));
    /** Crestwort (ours; docs/plans/roshar-regions/herdaz.md): a rust-red comb of upright scales tucked against the
     *  Herdaz boulders; before a storm the scales fold down over each other into a flat, hard pile. */
    public static final DeferredBlock<RockPlantBlock> CRESTWORT = BLOCKS.registerBlock("crestwort", RockPlantBlock::new,
            BlockBehaviour.Properties.of().mapColor(MapColor.TERRACOTTA_RED).instabreak().noCollission().noOcclusion().replaceable()
                    .sound(SoundType.AZALEA_LEAVES).offsetType(BlockBehaviour.OffsetType.XZ).pushReaction(PushReaction.DESTROY));
    /** Knucklewort (ours; docs/plans/roshar-regions/stormbarrens.md): stubby grey-violet fingers on a dark knuckle among the
     *  Storm Barrens pillars, where the storms hit hardest; before a storm the fingers curl in into a tight stone-hard fist. */
    public static final DeferredBlock<RockPlantBlock> KNUCKLEWORT = BLOCKS.registerBlock("knucklewort", RockPlantBlock::new,
            BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_PURPLE).instabreak().noCollission().noOcclusion().replaceable()
                    .sound(SoundType.AZALEA_LEAVES).offsetType(BlockBehaviour.OffsetType.XZ).pushReaction(PushReaction.DESTROY));
    /** Rimebulb (ours; docs/plans/roshar-regions/aimia.md): a glassy blue-green bulb crowned with fine whiskers on Aimia's
     *  frozen scour; before a storm the whiskers draw in and the bulb sits sealed like a pebble of ice. */
    public static final DeferredBlock<RockPlantBlock> RIMEBULB = BLOCKS.registerBlock("rimebulb", RockPlantBlock::new,
            BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_CYAN).instabreak().noCollission().noOcclusion().replaceable()
                    .sound(SoundType.AZALEA_LEAVES).offsetType(BlockBehaviour.OffsetType.XZ).pushReaction(PushReaction.DESTROY));
    /** Shellcoil (ours; docs/plans/roshar-regions/jahkeved.md): a single olive frond uncurled over the floor of Jah Keved's
     *  jella woods; before a storm it rolls up from the tip into a hard spiral like a snail's shell. */
    public static final DeferredBlock<RockPlantBlock> SHELLCOIL = BLOCKS.registerBlock("shellcoil", RockPlantBlock::new,
            BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_LIGHT_GREEN).instabreak().noCollission().noOcclusion().replaceable()
                    .sound(SoundType.AZALEA_LEAVES).offsetType(BlockBehaviour.OffsetType.XZ).pushReaction(PushReaction.DESTROY));
    /** Dustplume (ours; docs/plans/roshar-regions/jahkeved.md): ochre feathery plumes on Jah Keved's quarry hills; before a
     *  storm they fold down and seal under a chalky crust, so a patch looks like spilled quarry dust. */
    public static final DeferredBlock<RockPlantBlock> DUSTPLUME = BLOCKS.registerBlock("dustplume", RockPlantBlock::new,
            BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_ORANGE).instabreak().noCollission().noOcclusion().replaceable()
                    .sound(SoundType.AZALEA_LEAVES).offsetType(BlockBehaviour.OffsetType.XZ).pushReaction(PushReaction.DESTROY));
    /** Lanternwort (ours; docs/plans/roshar-regions/thaylenah.md): a ribbed red-orange cage on a short stalk under the Thaylen
     *  mastwoods; before a storm the ribs clamp together into a hard closed pod. */
    public static final DeferredBlock<RockPlantBlock> LANTERNWORT = BLOCKS.registerBlock("lanternwort", RockPlantBlock::new,
            BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_ORANGE).instabreak().noCollission().noOcclusion().replaceable()
                    .sound(SoundType.AZALEA_LEAVES).offsetType(BlockBehaviour.OffsetType.XZ).pushReaction(PushReaction.DESTROY));
    /** Spoolwort (ours; docs/plans/roshar-regions/iri.md): copper-red ribbon leaves loose about a short stem among Iri's
     *  goldgrass; before a storm the ribbons wind round the stem into a tight hard spool. */
    public static final DeferredBlock<RockPlantBlock> SPOOLWORT = BLOCKS.registerBlock("spoolwort", RockPlantBlock::new,
            BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_RED).instabreak().noCollission().noOcclusion().replaceable()
                    .sound(SoundType.AZALEA_LEAVES).offsetType(BlockBehaviour.OffsetType.XZ).pushReaction(PushReaction.DESTROY));
    /** Clampleaf (ours; docs/plans/roshar-regions/alethkar.md): pairs of thick blue-grey leaves lying open like a book along
     *  the Alethi field margins; before a storm each pair snaps shut into a hard clamshell. */
    public static final DeferredBlock<RockPlantBlock> CLAMPLEAF = BLOCKS.registerBlock("clampleaf", RockPlantBlock::new,
            BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_LIGHT_BLUE).instabreak().noCollission().noOcclusion().replaceable()
                    .sound(SoundType.AZALEA_LEAVES).offsetType(BlockBehaviour.OffsetType.XZ).pushReaction(PushReaction.DESTROY));
    /** Tufthorn (ours; docs/plans/roshar-regions/highlands.md): a hard dark knob among Marat's tors with a tuft of stiff
     *  cream bristles; before a storm the bristles pull back inside and the knob sits like a pebble. */
    public static final DeferredBlock<RockPlantBlock> TUFTHORN = BLOCKS.registerBlock("tufthorn", RockPlantBlock::new,
            BlockBehaviour.Properties.of().mapColor(MapColor.SAND).instabreak().noCollission().noOcclusion().replaceable()
                    .sound(SoundType.AZALEA_LEAVES).offsetType(BlockBehaviour.OffsetType.XZ).pushReaction(PushReaction.DESTROY));
    /** Funnelwort (ours; docs/plans/roshar-regions/makabak.md): a flat rosette of grooved leaves on Emul's runoff flats that
     *  runs the storm water to its heart; before a storm the leaves fold up round the heart into a hard cone. */
    public static final DeferredBlock<RockPlantBlock> FUNNELWORT = BLOCKS.registerBlock("funnelwort", RockPlantBlock::new,
            BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_YELLOW).instabreak().noCollission().noOcclusion().replaceable()
                    .sound(SoundType.AZALEA_LEAVES).offsetType(BlockBehaviour.OffsetType.XZ).pushReaction(PushReaction.DESTROY));
    /** Beadwort (ours; docs/plans/roshar-regions/highlands.md): a spray of coral bead-pods on thin stalks in the Hexi
     *  ripples; before a storm the stalks pull in and the beads press together into one hard knot. */
    public static final DeferredBlock<RockPlantBlock> BEADWORT = BLOCKS.registerBlock("beadwort", RockPlantBlock::new,
            BlockBehaviour.Properties.of().mapColor(MapColor.TERRACOTTA_PINK).instabreak().noCollission().noOcclusion().replaceable()
                    .sound(SoundType.AZALEA_LEAVES).offsetType(BlockBehaviour.OffsetType.XZ).pushReaction(PushReaction.DESTROY));
    /** Plateleaf (ours; docs/plans/roshar-regions/aimia.md): wine-red leaf plates tiered up a short stem among the dead
     *  greatshells of Aimia; before a storm the plates stack down flat into a hard column, like a shell's plates. */
    public static final DeferredBlock<RockPlantBlock> PLATELEAF = BLOCKS.registerBlock("plateleaf", RockPlantBlock::new,
            BlockBehaviour.Properties.of().mapColor(MapColor.CRIMSON_STEM).instabreak().noCollission().noOcclusion().replaceable()
                    .sound(SoundType.AZALEA_LEAVES).offsetType(BlockBehaviour.OffsetType.XZ).pushReaction(PushReaction.DESTROY));
    /** Rollpad (ours; docs/plans/roshar-regions/steen.md): broad leathery bronze-green pads held up on short stalks over
     *  Steen's wet longroot flats; before a storm each pad rolls its edges in into a tight hard tube. */
    public static final DeferredBlock<RockPlantBlock> ROLLPAD = BLOCKS.registerBlock("rollpad", RockPlantBlock::new,
            BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_GREEN).instabreak().noCollission().noOcclusion().replaceable()
                    .sound(SoundType.AZALEA_LEAVES).offsetType(BlockBehaviour.OffsetType.XZ).pushReaction(PushReaction.DESTROY));
    /** Spearwort (ours; docs/plans/roshar-regions/herdaz.md): an upright green stem crowned with pale bracts in Herdaz's
     *  broken, abandoned fields; before a storm the bracts clamp into a hard point and the stem lies flat downwind. */
    public static final DeferredBlock<RockPlantBlock> SPEARWORT = BLOCKS.registerBlock("spearwort", RockPlantBlock::new,
            BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_YELLOW).instabreak().noCollission().noOcclusion().replaceable()
                    .sound(SoundType.AZALEA_LEAVES).offsetType(BlockBehaviour.OffsetType.XZ).pushReaction(PushReaction.DESTROY));
    /** Dewspire (ours; docs/plans/roshar-regions/misted.md): a slim spire of silvery leaf cups on the Misted open slopes
     *  that drink the mist; before a storm the cups telescope down into each other, leaving a hard stub. */
    public static final DeferredBlock<RockPlantBlock> DEWSPIRE = BLOCKS.registerBlock("dewspire", RockPlantBlock::new,
            BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_LIGHT_GRAY).instabreak().noCollission().noOcclusion().replaceable()
                    .sound(SoundType.AZALEA_LEAVES).offsetType(BlockBehaviour.OffsetType.XZ).pushReaction(PushReaction.DESTROY));
    /** Flaresprig (ours; docs/plans/roshar-regions/horneater.md): an upright forked sprig with magenta tips on the Horneater
     *  slate ridges; before a storm the forks fold together into one hard prong. */
    public static final DeferredBlock<RockPlantBlock> FLARESPRIG = BLOCKS.registerBlock("flaresprig", RockPlantBlock::new,
            BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_MAGENTA).instabreak().noCollission().noOcclusion().replaceable()
                    .sound(SoundType.AZALEA_LEAVES).offsetType(BlockBehaviour.OffsetType.XZ).pushReaction(PushReaction.DESTROY));
    /** Crookstem (ours; docs/plans/roshar-regions/urithiru.md): a pale chartreuse stalk bent over in a crook on the scree
     *  below Urithiru; before a storm the crook curls down into a tight hard coil against the stones. */
    public static final DeferredBlock<RockPlantBlock> CROOKSTEM = BLOCKS.registerBlock("crookstem", RockPlantBlock::new,
            BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_LIGHT_GREEN).instabreak().noCollission().noOcclusion().replaceable()
                    .sound(SoundType.AZALEA_LEAVES).offsetType(BlockBehaviour.OffsetType.XZ).pushReaction(PushReaction.DESTROY));
    /** Bonewort (ours; docs/plans/roshar-regions/stormbarrens.md): a bone-pale upright rib with paired spines in the lee of
     *  the Storm Barrens ridges; before a storm the spines fold flat along the rib and it leans into its crack. */
    public static final DeferredBlock<RockPlantBlock> BONEWORT = BLOCKS.registerBlock("bonewort", RockPlantBlock::new,
            BlockBehaviour.Properties.of().mapColor(MapColor.SNOW).instabreak().noCollission().noOcclusion().replaceable()
                    .sound(SoundType.AZALEA_LEAVES).offsetType(BlockBehaviour.OffsetType.XZ).pushReaction(PushReaction.DESTROY));
    /** Floodwrack (ours; docs/plans/roshar-regions/shattered-plains.md): a low mat of strap leaves on the Shattered Plains'
     *  chasm floors, hooked into the rock by its roots; when a storm floods the chasms it lies flat with the current. */
    public static final DeferredBlock<RockPlantBlock> FLOODWRACK = BLOCKS.registerBlock("floodwrack", RockPlantBlock::new,
            BlockBehaviour.Properties.of().mapColor(MapColor.TERRACOTTA_GREEN).instabreak().noCollission().noOcclusion().replaceable()
                    .sound(SoundType.AZALEA_LEAVES).offsetType(BlockBehaviour.OffsetType.XZ).pushReaction(PushReaction.DESTROY));
    public static final DeferredBlock<RockPlantBlock> STONEFIST = BLOCKS.registerBlock("stonefist", RockPlantBlock::new,
            BlockBehaviour.Properties.of().mapColor(MapColor.TERRACOTTA_GRAY).instabreak().noCollission().noOcclusion().replaceable()
                    .sound(SoundType.DECORATED_POT).offsetType(BlockBehaviour.OffsetType.XZ).pushReaction(PushReaction.DESTROY));
    public static final DeferredBlock<UnderwaterPlantBlock> DRIPGRASS = BLOCKS.registerBlock("dripgrass", UnderwaterPlantBlock::new,
            BlockBehaviour.Properties.ofFullCopy(Blocks.SEAGRASS).mapColor(MapColor.PLANT));
    /** Natanatan (docs/plans/roshar-regions/natanatan.md): stormbent trees, combed west by the storms. */
    public static final DeferredBlock<net.minecraft.world.level.block.RotatedPillarBlock> STORMBENT_LOG =
            BLOCKS.registerBlock("stormbent_log", net.minecraft.world.level.block.RotatedPillarBlock::new,
                    BlockBehaviour.Properties.ofFullCopy(Blocks.DARK_OAK_LOG).mapColor(MapColor.TERRACOTTA_GRAY));
    public static final DeferredBlock<com.porcupinestudios.stormlight.block.FoliageBlock> STORMBENT_LEAVES =
            BLOCKS.registerBlock("stormbent_leaves", p -> new com.porcupinestudios.stormlight.block.FoliageBlock(com.porcupinestudios.stormlight.block.FoliageBlock.Form.FROND, p),
                    BlockBehaviour.Properties.ofFullCopy(Blocks.ACACIA_LEAVES).mapColor(MapColor.TERRACOTTA_GREEN));
    /** The Storm Barrens (docs/plans/roshar-regions/stormbarrens.md): stonebiters, crimson rockbuds that eat stone. */
    public static final DeferredBlock<RockPlantBlock> STONEBITER = BLOCKS.registerBlock("stonebiter", RockPlantBlock::new,
            BlockBehaviour.Properties.of().mapColor(MapColor.CRIMSON_STEM).instabreak().noCollission().noOcclusion()
                    .sound(SoundType.CORAL_BLOCK).offsetType(BlockBehaviour.OffsetType.XZ).pushReaction(PushReaction.DESTROY));
    /** Greater Hexi (docs/plans/roshar-regions/hexi.md): storm ripples (lichen stormward, flat grass leeward), hunched thistle-leaved trees. */
    public static final DeferredBlock<com.porcupinestudios.stormlight.block.RippleCrustBlock> HEXI_RIPPLE =
            BLOCKS.registerBlock("hexi_ripple", com.porcupinestudios.stormlight.block.RippleCrustBlock::new,
                    BlockBehaviour.Properties.of().mapColor(MapColor.TERRACOTTA_GREEN).strength(0.4f).noOcclusion()
                            .sound(SoundType.MOSS_CARPET).pushReaction(PushReaction.DESTROY));
    public static final DeferredBlock<net.minecraft.world.level.block.RotatedPillarBlock> HUNCHWOOD_LOG =
            BLOCKS.registerBlock("hunchwood_log", net.minecraft.world.level.block.RotatedPillarBlock::new,
                    BlockBehaviour.Properties.ofFullCopy(Blocks.ACACIA_LOG).mapColor(MapColor.TERRACOTTA_BROWN));
    public static final DeferredBlock<com.porcupinestudios.stormlight.block.FoliageBlock> THISTLE_LEAVES =
            BLOCKS.registerBlock("thistle_leaves", p -> new com.porcupinestudios.stormlight.block.FoliageBlock(com.porcupinestudios.stormlight.block.FoliageBlock.Form.TENDRIL, p),
                    BlockBehaviour.Properties.ofFullCopy(Blocks.SPRUCE_LEAVES).mapColor(MapColor.TERRACOTTA_PURPLE));
    /** Marat (docs/plans/roshar-regions/hexi.md): brushgrass, the steppe's tall brown grass. */
    public static final DeferredBlock<RockPlantBlock> BRUSHGRASS = BLOCKS.registerBlock("brushgrass", RockPlantBlock::new,
            BlockBehaviour.Properties.of().mapColor(MapColor.TERRACOTTA_BROWN).instabreak().noCollission().noOcclusion().replaceable()
                    .sound(SoundType.GRASS).offsetType(BlockBehaviour.OffsetType.XZ).pushReaction(PushReaction.DESTROY));
    /** Marat: its wheat-like grain (canon, Oathbringer 106), which grows from burrows. */
    /** Marat grain pulls down into its burrows when something comes near (canon), as fingermoss does (drawn state). */
    public static final DeferredBlock<com.porcupinestudios.stormlight.block.RetractingPlantBlock> MARAT_GRAIN = BLOCKS.registerBlock("marat_grain", com.porcupinestudios.stormlight.block.RetractingPlantBlock::new,
            BlockBehaviour.Properties.of().mapColor(MapColor.SAND).instabreak().noCollission().noOcclusion().replaceable()
                    .sound(SoundType.CROP).offsetType(BlockBehaviour.OffsetType.XZ).pushReaction(PushReaction.DESTROY));
    /** Marat polyps: grow from the seeds disc creatures leave to the east and creep back west to become grain (canon). */
    public static final DeferredBlock<com.porcupinestudios.stormlight.block.MaratPolypBlock> MARAT_POLYP = BLOCKS.registerBlock("marat_polyp", com.porcupinestudios.stormlight.block.MaratPolypBlock::new,
            BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_YELLOW).instabreak().noCollission().noOcclusion().replaceable()
                    .sound(SoundType.SLIME_BLOCK).offsetType(BlockBehaviour.OffsetType.XZ).pushReaction(PushReaction.DESTROY).randomTicks());
    /** Frostleaf (our name), the Frostlands' hardy shrub whose shed leaves root as new shoots (WoR 17), and a fallen leaf. */
    /** Crustspine: brittle, sandstone-like stalks in the southern Frostlands whose green tips pull in (canon, WoR). */
    public static final DeferredBlock<com.porcupinestudios.stormlight.block.CrustspineBlock> CRUSTSPINE = BLOCKS.registerBlock("crustspine", com.porcupinestudios.stormlight.block.CrustspineBlock::new,
            BlockBehaviour.Properties.of().mapColor(MapColor.SAND).strength(0.2f).noCollission().noOcclusion()
                    .sound(SoundType.DRIPSTONE_BLOCK).offsetType(BlockBehaviour.OffsetType.XZ).pushReaction(PushReaction.DESTROY));
    public static final DeferredBlock<com.porcupinestudios.stormlight.block.FrostleafBlock> FROSTLEAF = BLOCKS.registerBlock("frostleaf", com.porcupinestudios.stormlight.block.FrostleafBlock::new,
            BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_LIGHT_GREEN).instabreak().noCollission().noOcclusion()
                    .sound(SoundType.AZALEA).offsetType(BlockBehaviour.OffsetType.XZ).pushReaction(PushReaction.DESTROY).randomTicks());
    public static final DeferredBlock<com.porcupinestudios.stormlight.block.FrostleafBlock> FROSTLEAF_FALLEN = BLOCKS.registerBlock("frostleaf_fallen", com.porcupinestudios.stormlight.block.FrostleafBlock::new,
            BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_LIGHT_GREEN).instabreak().noCollission().noOcclusion().replaceable()
                    .sound(SoundType.AZALEA_LEAVES).offsetType(BlockBehaviour.OffsetType.XZ).pushReaction(PushReaction.DESTROY).randomTicks());
    /** The central highlands (docs/plans/roshar-regions/highlands.md): stumpweight, scalespray and dendrolith trees (canon). */
    public static final DeferredBlock<net.minecraft.world.level.block.RotatedPillarBlock> STUMPWEIGHT_LOG =
            BLOCKS.registerBlock("stumpweight_log", net.minecraft.world.level.block.RotatedPillarBlock::new,
                    BlockBehaviour.Properties.ofFullCopy(Blocks.JUNGLE_LOG).mapColor(MapColor.TERRACOTTA_BROWN));
    public static final DeferredBlock<com.porcupinestudios.stormlight.block.StormFoldingLeavesBlock> STUMPWEIGHT_LEAVES =
            BLOCKS.registerBlock("stumpweight_leaves", p -> new com.porcupinestudios.stormlight.block.StormFoldingLeavesBlock(com.porcupinestudios.stormlight.block.FoliageBlock.Form.BANNER, p),
                    BlockBehaviour.Properties.ofFullCopy(Blocks.JUNGLE_LEAVES).mapColor(MapColor.PLANT));
    public static final DeferredBlock<com.porcupinestudios.stormlight.block.ScalesprayLogBlock> SCALESPRAY_LOG =
            BLOCKS.registerBlock("scalespray_log", com.porcupinestudios.stormlight.block.ScalesprayLogBlock::new,
                    BlockBehaviour.Properties.ofFullCopy(Blocks.ACACIA_LOG).mapColor(MapColor.TERRACOTTA_ORANGE));
    public static final DeferredBlock<com.porcupinestudios.stormlight.block.StormFoldingLeavesBlock> SCALESPRAY_FRONDS =
            BLOCKS.registerBlock("scalespray_fronds", p -> new com.porcupinestudios.stormlight.block.StormFoldingLeavesBlock(com.porcupinestudios.stormlight.block.FoliageBlock.Form.FROND, p),
                    BlockBehaviour.Properties.ofFullCopy(Blocks.BIRCH_LEAVES).mapColor(MapColor.COLOR_CYAN));
    /** Horneater Peaks: lakefruit trees in the warm ring round the emerald pools (canon fruit trees; the kind is ours). */
    public static final DeferredBlock<net.minecraft.world.level.block.RotatedPillarBlock> LAKEFRUIT_LOG =
            BLOCKS.registerBlock("lakefruit_log", net.minecraft.world.level.block.RotatedPillarBlock::new,
                    BlockBehaviour.Properties.ofFullCopy(Blocks.JUNGLE_LOG).mapColor(MapColor.TERRACOTTA_GRAY));
    public static final DeferredBlock<com.porcupinestudios.stormlight.block.FoliageBlock> LAKEFRUIT_LEAVES =
            BLOCKS.registerBlock("lakefruit_leaves", p -> new com.porcupinestudios.stormlight.block.FoliageBlock(com.porcupinestudios.stormlight.block.FoliageBlock.Form.PAD, p),
                    BlockBehaviour.Properties.ofFullCopy(Blocks.OAK_LEAVES).mapColor(MapColor.PLANT));
    public static final DeferredBlock<HangingVineBlock> LAKEFRUIT = BLOCKS.registerBlock("lakefruit", HangingVineBlock::new,
            BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_PURPLE).instabreak().noCollission().noOcclusion()
                    .sound(SoundType.SWEET_BERRY_BUSH).pushReaction(PushReaction.DESTROY));
    public static final DeferredBlock<HangingVineBlock> SCALESPRAY_FRUIT = BLOCKS.registerBlock("scalespray_fruit", HangingVineBlock::new,
            BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_ORANGE).instabreak().noCollission().noOcclusion()
                    .sound(SoundType.SWEET_BERRY_BUSH).pushReaction(PushReaction.DESTROY));
    public static final DeferredBlock<net.minecraft.world.level.block.RotatedPillarBlock> DENDROLITH_LOG =
            BLOCKS.registerBlock("dendrolith_log", net.minecraft.world.level.block.RotatedPillarBlock::new,
                    BlockBehaviour.Properties.ofFullCopy(Blocks.STONE).strength(2.0f).mapColor(MapColor.STONE));
    public static final DeferredBlock<com.porcupinestudios.stormlight.block.FoliageBlock> DENDROLITH_FRONDS =
            BLOCKS.registerBlock("dendrolith_fronds", p -> new com.porcupinestudios.stormlight.block.FoliageBlock(com.porcupinestudios.stormlight.block.FoliageBlock.Form.FROND, p),
                    BlockBehaviour.Properties.ofFullCopy(Blocks.DARK_OAK_LEAVES).mapColor(MapColor.GRASS));
    /** The northern highlands: knobweed in the lee of rocks, blackbane, firemoss and ridgebark (canon plants). */
    public static final DeferredBlock<com.porcupinestudios.stormlight.block.RetractingPlantBlock> KNOBWEED = BLOCKS.registerBlock("knobweed", com.porcupinestudios.stormlight.block.RetractingPlantBlock::new,
            BlockBehaviour.Properties.of().mapColor(MapColor.PLANT).instabreak().noCollission().noOcclusion()
                    .sound(SoundType.GRASS).offsetType(BlockBehaviour.OffsetType.XZ).pushReaction(PushReaction.DESTROY));
    public static final DeferredBlock<RockPlantBlock> BLACKBANE = BLOCKS.registerBlock("blackbane", RockPlantBlock::new,
            BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_GREEN).instabreak().noCollission().noOcclusion()
                    .sound(SoundType.GRASS).offsetType(BlockBehaviour.OffsetType.XZ).pushReaction(PushReaction.DESTROY));
    public static final DeferredBlock<RockPlantBlock> FIREMOSS = BLOCKS.registerBlock("firemoss", RockPlantBlock::new,
            BlockBehaviour.Properties.of().mapColor(MapColor.TERRACOTTA_RED).instabreak().noCollission().noOcclusion()
                    .sound(SoundType.MOSS).offsetType(BlockBehaviour.OffsetType.XZ).pushReaction(PushReaction.DESTROY));
    public static final DeferredBlock<RockPlantBlock> RIDGEBARK = BLOCKS.registerBlock("ridgebark", RockPlantBlock::new,
            BlockBehaviour.Properties.of().mapColor(MapColor.TERRACOTTA_BROWN).instabreak().noCollission().noOcclusion()
                    .sound(SoundType.GRASS).offsetType(BlockBehaviour.OffsetType.XZ).pushReaction(PushReaction.DESTROY));
    /** Steen (docs/plans/roshar-regions/steen.md): breachtrees (cotton), longroot in stormwater cracks, fourleaf, winterwort. */
    public static final DeferredBlock<net.minecraft.world.level.block.RotatedPillarBlock> BREACHTREE_LOG =
            BLOCKS.registerBlock("breachtree_log", net.minecraft.world.level.block.RotatedPillarBlock::new,
                    BlockBehaviour.Properties.ofFullCopy(Blocks.BIRCH_LOG).mapColor(MapColor.TERRACOTTA_LIGHT_GRAY));
    public static final DeferredBlock<com.porcupinestudios.stormlight.block.FoliageBlock> BREACHTREE_LEAVES =
            BLOCKS.registerBlock("breachtree_leaves", p -> new com.porcupinestudios.stormlight.block.FoliageBlock(com.porcupinestudios.stormlight.block.FoliageBlock.Form.PAD, p),
                    BlockBehaviour.Properties.ofFullCopy(Blocks.OAK_LEAVES).mapColor(MapColor.WOOL));
    public static final DeferredBlock<UnderwaterPlantBlock> LONGROOT = BLOCKS.registerBlock("longroot", UnderwaterPlantBlock::new,
            BlockBehaviour.Properties.ofFullCopy(Blocks.SEAGRASS).mapColor(MapColor.PLANT));
    public static final DeferredBlock<RockPlantBlock> FOURLEAF = BLOCKS.registerBlock("fourleaf", RockPlantBlock::new,
            BlockBehaviour.Properties.of().mapColor(MapColor.PLANT).instabreak().noCollission().noOcclusion()
                    .sound(SoundType.GRASS).offsetType(BlockBehaviour.OffsetType.XZ).pushReaction(PushReaction.DESTROY));
    public static final DeferredBlock<RockPlantBlock> WINTERWORT = BLOCKS.registerBlock("winterwort", RockPlantBlock::new,
            BlockBehaviour.Properties.of().mapColor(MapColor.SNOW).instabreak().noCollission().noOcclusion()
                    .sound(SoundType.GRASS).offsetType(BlockBehaviour.OffsetType.XZ).pushReaction(PushReaction.DESTROY));
    /** The uncharted isles (docs/plans/roshar-regions/isles.md): spirebud colonies, shell grown like coral, with living tips. */
    public static final DeferredBlock<Block> SPIREBUD = BLOCKS.registerSimpleBlock("spirebud",
            BlockBehaviour.Properties.of().mapColor(MapColor.TERRACOTTA_PINK).strength(1.2f).requiresCorrectToolForDrops().sound(SoundType.CORAL_BLOCK));
    public static final DeferredBlock<Block> SPIREBUD_OCHRE = BLOCKS.registerSimpleBlock("spirebud_ochre",
            BlockBehaviour.Properties.of().mapColor(MapColor.TERRACOTTA_YELLOW).strength(1.2f).requiresCorrectToolForDrops().sound(SoundType.CORAL_BLOCK));
    public static final DeferredBlock<RockPlantBlock> SPIREBUD_TIP = BLOCKS.registerBlock("spirebud_tip", RockPlantBlock::new,
            BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_PINK).instabreak().noCollission().noOcclusion()
                    .sound(SoundType.CORAL_BLOCK).pushReaction(PushReaction.DESTROY));
    /** Makabak (docs/plans/roshar-regions/makabak.md): drop-dead trees (Tashikk) and truthberries (Azir), canon. */
    public static final DeferredBlock<net.minecraft.world.level.block.RotatedPillarBlock> DROPDEAD_LOG =
            BLOCKS.registerBlock("dropdead_log", net.minecraft.world.level.block.RotatedPillarBlock::new,
                    BlockBehaviour.Properties.ofFullCopy(Blocks.JUNGLE_LOG).mapColor(MapColor.TERRACOTTA_BROWN));
    public static final DeferredBlock<com.porcupinestudios.stormlight.block.FoliageBlock> DROPDEAD_LEAVES =
            BLOCKS.registerBlock("dropdead_leaves", p -> new com.porcupinestudios.stormlight.block.FoliageBlock(com.porcupinestudios.stormlight.block.FoliageBlock.Form.TENDRIL, p),
                    BlockBehaviour.Properties.ofFullCopy(Blocks.ACACIA_LEAVES).mapColor(MapColor.TERRACOTTA_GREEN));
    public static final DeferredBlock<RockPlantBlock> TRUTHBERRY_BUSH = BLOCKS.registerBlock("truthberry_bush", RockPlantBlock::new,
            BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_PURPLE).instabreak().noCollission().noOcclusion()
                    .sound(SoundType.SWEET_BERRY_BUSH).offsetType(BlockBehaviour.OffsetType.XZ).pushReaction(PushReaction.DESTROY));
    /** The seas (docs/plans/roshar-regions/seas.md): sea fronds, the dark weed that crusts santhid shells (canon) on the shallow floor. */
    public static final DeferredBlock<UnderwaterPlantBlock> SEA_FROND = BLOCKS.registerBlock("sea_frond", UnderwaterPlantBlock::new,
            BlockBehaviour.Properties.ofFullCopy(Blocks.SEAGRASS).mapColor(MapColor.TERRACOTTA_BROWN));
    /** Crystal flecks in the shell beds (seas.md; canon: santhid shells crust with small crystals, WoR 1): a small
     *  cluster on broken carapace, faintly glowing under water. */
    public static final DeferredBlock<net.minecraft.world.level.block.AmethystClusterBlock> SHELL_CRYSTALS = BLOCKS.registerBlock("shell_crystals",
            p -> new net.minecraft.world.level.block.AmethystClusterBlock(3.0f, 4.0f, p),
            BlockBehaviour.Properties.of().mapColor(MapColor.QUARTZ).noOcclusion().strength(0.8f).lightLevel(s -> 3)
                    .sound(SoundType.SMALL_AMETHYST_BUD).pushReaction(PushReaction.DESTROY));
    /** Shellfood beds (herdaz.md; canon: Herdazian food is mostly shellfood): a knot of small shellfish on rock under
     *  shallow water, to be prised off for food. */
    public static final DeferredBlock<net.minecraft.world.level.block.AmethystClusterBlock> SHELLFOOD_BED = BLOCKS.registerBlock("shellfood_bed",
            p -> new net.minecraft.world.level.block.AmethystClusterBlock(4.0f, 2.0f, p),
            BlockBehaviour.Properties.of().mapColor(MapColor.TERRACOTTA_GRAY).noOcclusion().strength(0.4f)
                    .sound(SoundType.BONE_BLOCK).pushReaction(PushReaction.DESTROY));
    public static final net.neoforged.neoforge.registries.DeferredItem<net.minecraft.world.item.Item> SHELLFOOD = ITEMS.register("shellfood",
            () -> new net.minecraft.world.item.Item(new net.minecraft.world.item.Item.Properties()
                    .food(new net.minecraft.world.food.FoodProperties.Builder().nutrition(2).saturationModifier(0.2f).build())));
    public static final net.neoforged.neoforge.registries.DeferredItem<net.minecraft.world.item.Item> COOKED_SHELLFOOD = ITEMS.register("cooked_shellfood",
            () -> new net.minecraft.world.item.Item(new net.minecraft.world.item.Item.Properties()
                    .food(new net.minecraft.world.food.FoodProperties.Builder().nutrition(6).saturationModifier(0.7f).build())));
    /** Fake gemhearts on Akinah's beach (aimia.md; canon, Dawnshard): lumps of coloured glass among the dead greatshells. */
    public static final DeferredBlock<com.porcupinestudios.stormlight.block.FakeGemheartBlock> FAKE_GEMHEART = BLOCKS.registerBlock("fake_gemheart",
            com.porcupinestudios.stormlight.block.FakeGemheartBlock::new,
            BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_RED).noOcclusion().strength(0.3f).sound(SoundType.GLASS)
                    .pushReaction(PushReaction.DESTROY));
    /** Shadesmar (docs/plans/roshar-regions/shadesmar.md): glass ferns, brittle plants of glass (canon: Shadesmar's glassy flora). */
    public static final DeferredBlock<com.porcupinestudios.stormlight.block.ShatteringPlantBlock> GLASSFERN = BLOCKS.registerBlock("glassfern", com.porcupinestudios.stormlight.block.ShatteringPlantBlock::new,
            BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_LIGHT_BLUE).instabreak().noCollission().noOcclusion()
                    .sound(SoundType.GLASS).offsetType(BlockBehaviour.OffsetType.XZ).pushReaction(PushReaction.DESTROY).lightLevel(s -> 3));
    /** More of Shadesmar's ferns (canon: many are black, some bright and blending like stained glass). */
    public static final DeferredBlock<com.porcupinestudios.stormlight.block.ShatteringPlantBlock> GLASSFERN_BLACK = BLOCKS.registerBlock("glassfern_black", com.porcupinestudios.stormlight.block.ShatteringPlantBlock::new,
            BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_BLACK).instabreak().noCollission().noOcclusion()
                    .sound(SoundType.GLASS).offsetType(BlockBehaviour.OffsetType.XZ).pushReaction(PushReaction.DESTROY));
    public static final DeferredBlock<com.porcupinestudios.stormlight.block.ShatteringPlantBlock> GLASSFERN_ROSE = BLOCKS.registerBlock("glassfern_rose", com.porcupinestudios.stormlight.block.ShatteringPlantBlock::new,
            BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_MAGENTA).instabreak().noCollission().noOcclusion()
                    .sound(SoundType.GLASS).offsetType(BlockBehaviour.OffsetType.XZ).pushReaction(PushReaction.DESTROY).lightLevel(s -> 3));
    public static final DeferredBlock<com.porcupinestudios.stormlight.block.ShatteringPlantBlock> GLASSFERN_AMBER = BLOCKS.registerBlock("glassfern_amber", com.porcupinestudios.stormlight.block.ShatteringPlantBlock::new,
            BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_ORANGE).instabreak().noCollission().noOcclusion()
                    .sound(SoundType.GLASS).offsetType(BlockBehaviour.OffsetType.XZ).pushReaction(PushReaction.DESTROY).lightLevel(s -> 3));
    /** Lee vines and brittles (docs/plans/roshar-regions/makabak.md): canon, vines on a wall's lee side, brittles on its storm side. */
    /** Knobweed sap and blackbane leaf (docs/plans/roshar-regions/highlands.md): a remedy and a poison. */
    public static final net.neoforged.neoforge.registries.DeferredItem<com.porcupinestudios.stormlight.block.HerbItem> KNOBWEED_SAP =
            ITEMS.register("knobweed_sap", () -> new com.porcupinestudios.stormlight.block.HerbItem(com.porcupinestudios.stormlight.block.HerbItem.Kind.SAP));
    public static final net.neoforged.neoforge.registries.DeferredItem<com.porcupinestudios.stormlight.block.HerbItem> BLACKBANE_LEAF =
            ITEMS.register("blackbane_leaf", () -> new com.porcupinestudios.stormlight.block.HerbItem(com.porcupinestudios.stormlight.block.HerbItem.Kind.POISON));
    public static final net.neoforged.neoforge.registries.DeferredItem<com.porcupinestudios.stormlight.block.HerbItem> FIREMOSS_PINCH =
            ITEMS.register("firemoss_pinch", () -> new com.porcupinestudios.stormlight.block.HerbItem(com.porcupinestudios.stormlight.block.HerbItem.Kind.MOSS));
    public static final net.neoforged.neoforge.registries.DeferredItem<com.porcupinestudios.stormlight.block.HerbItem> RIDGEBARK_STRIP =
            ITEMS.register("ridgebark_strip", () -> new com.porcupinestudios.stormlight.block.HerbItem(com.porcupinestudios.stormlight.block.HerbItem.Kind.BARK));
    /** Breachtree cotton (docs/plans/roshar-regions/steen.md): spun into scratchy cloth; four make white wool. */
    public static final net.neoforged.neoforge.registries.DeferredItem<net.minecraft.world.item.Item> BREACHTREE_COTTON =
            ITEMS.registerSimpleItem("breachtree_cotton");
    /** Steen and Azir: fourleaf sap (antiseptic), winterwort oil (sedative), truthberries and their smoking sprigs. */
    public static final net.neoforged.neoforge.registries.DeferredItem<com.porcupinestudios.stormlight.block.HerbItem> FOURLEAF_SAP =
            ITEMS.register("fourleaf_sap", () -> new com.porcupinestudios.stormlight.block.HerbItem(com.porcupinestudios.stormlight.block.HerbItem.Kind.SAP));
    public static final net.neoforged.neoforge.registries.DeferredItem<com.porcupinestudios.stormlight.block.HerbItem> WINTERWORT_OIL =
            ITEMS.register("winterwort_oil", () -> new com.porcupinestudios.stormlight.block.HerbItem(com.porcupinestudios.stormlight.block.HerbItem.Kind.SEDATIVE));
    public static final net.neoforged.neoforge.registries.DeferredItem<net.minecraft.world.item.Item> TRUTHBERRIES =
            ITEMS.registerSimpleItem("truthberries", new net.minecraft.world.item.Item.Properties()
                    .food(new net.minecraft.world.food.FoodProperties.Builder().nutrition(2).saturationModifier(0.2f).build()));
    public static final net.neoforged.neoforge.registries.DeferredItem<com.porcupinestudios.stormlight.block.TruthberrySprigItem> TRUTHBERRY_SPRIG =
            ITEMS.register("truthberry_sprig", com.porcupinestudios.stormlight.block.TruthberrySprigItem::new);
    /** Lurg cocoons (docs/plans/roshar-regions/alethkar.md): silk lumps lurgs spin into the cracks of rocks. */
    /** Hasper clusters (block/HasperBlock): two-shelled creatures clinging to stone, spreading in the rain. */
    public static final DeferredBlock<com.porcupinestudios.stormlight.block.HasperBlock> HASPER_CLUSTER =
            BLOCKS.registerBlock("hasper_cluster", com.porcupinestudios.stormlight.block.HasperBlock::new,
                    BlockBehaviour.Properties.ofFullCopy(Blocks.GLOW_LICHEN).lightLevel(st -> 0).mapColor(MapColor.TERRACOTTA_BROWN)
                            .sound(SoundType.BASALT));
    /** Songlings (block/SonglingBlock): small shelled creatures on rock walls that scrape rhythms on their shells. */
    public static final DeferredBlock<com.porcupinestudios.stormlight.block.SonglingBlock> SONGLING =
            BLOCKS.registerBlock("songling", com.porcupinestudios.stormlight.block.SonglingBlock::new,
                    BlockBehaviour.Properties.ofFullCopy(Blocks.GLOW_LICHEN).lightLevel(st -> 0).mapColor(MapColor.TERRACOTTA_YELLOW)
                            .sound(SoundType.BASALT));
    /** A grasper in its hole (block/GrasperBlock): a hole on the ground's rock, it eats cremlings. */
    public static final DeferredBlock<com.porcupinestudios.stormlight.block.GrasperBlock> GRASPER =
            BLOCKS.registerBlock("grasper", com.porcupinestudios.stormlight.block.GrasperBlock::new,
                    BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_BLACK).noCollission().noOcclusion()
                            .strength(0.5f).sound(SoundType.SLIME_BLOCK).pushReaction(net.minecraft.world.level.material.PushReaction.DESTROY));
    /** Vivim: spindly branches that tangle into a near-impenetrable wall (block/VivimBlock), and its small leaves. */
    public static final DeferredBlock<com.porcupinestudios.stormlight.block.VivimBlock> VIVIM =
            BLOCKS.registerBlock("vivim", com.porcupinestudios.stormlight.block.VivimBlock::new,
                    BlockBehaviour.Properties.of().mapColor(MapColor.TERRACOTTA_BROWN).strength(1.5f).noOcclusion()
                            .sound(SoundType.WOOD).ignitedByLava());
    public static final DeferredBlock<com.porcupinestudios.stormlight.block.FoliageBlock> VIVIM_LEAVES =
            BLOCKS.registerBlock("vivim_leaves", p -> new com.porcupinestudios.stormlight.block.FoliageBlock(com.porcupinestudios.stormlight.block.FoliageBlock.Form.TENDRIL, p),
                    BlockBehaviour.Properties.ofFullCopy(Blocks.AZALEA_LEAVES).mapColor(MapColor.TERRACOTTA_GREEN));
    /** Haspers out of the shell cluster (canon OB 13: steamed in the shell and eaten). */
    public static final net.neoforged.neoforge.registries.DeferredItem<net.minecraft.world.item.Item> HASPER = ITEMS.register("hasper",
            () -> new net.minecraft.world.item.Item(new net.minecraft.world.item.Item.Properties()
                    .food(new net.minecraft.world.food.FoodProperties.Builder().nutrition(1).saturationModifier(0.1f).build())));
    public static final net.neoforged.neoforge.registries.DeferredItem<net.minecraft.world.item.Item> STEAMED_HASPER = ITEMS.register("steamed_hasper",
            () -> new net.minecraft.world.item.Item(new net.minecraft.world.item.Item.Properties()
                    .food(new net.minecraft.world.food.FoodProperties.Builder().nutrition(4).saturationModifier(0.5f).build())));
    /** The Purelake's tiny fish (entity/PurelakeFish): netted raw, cooked whole. */
    public static final net.neoforged.neoforge.registries.DeferredItem<net.minecraft.world.item.Item> PURELAKE_FISH = ITEMS.register("purelake_fish",
            () -> new net.minecraft.world.item.Item(new net.minecraft.world.item.Item.Properties()
                    .food(new net.minecraft.world.food.FoodProperties.Builder().nutrition(1).saturationModifier(0.1f).build())));
    public static final net.neoforged.neoforge.registries.DeferredItem<net.minecraft.world.item.Item> COOKED_PURELAKE_FISH = ITEMS.register("cooked_purelake_fish",
            () -> new net.minecraft.world.item.Item(new net.minecraft.world.item.Item.Properties()
                    .food(new net.minecraft.world.food.FoodProperties.Builder().nutrition(3).saturationModifier(0.5f).build())));
    /** Kolgril (canon, TWoK Interlude 1): a lucky Purelake fish said to ease aching joints. Eaten: luck, and a short ease. */
    public static final net.neoforged.neoforge.registries.DeferredItem<net.minecraft.world.item.Item> KOLGRIL = ITEMS.register("kolgril",
            () -> new net.minecraft.world.item.Item(new net.minecraft.world.item.Item.Properties()
                    .food(new net.minecraft.world.food.FoodProperties.Builder().nutrition(2).saturationModifier(0.3f)
                            .effect(() -> new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.LUCK, 3600), 1f)
                            .effect(() -> new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.REGENERATION, 100), 1f)
                            .build())));
    /** Stumpy cort (canon, TWoK Interlude 1): an elusive Purelake fish, a fine catch. */
    public static final net.neoforged.neoforge.registries.DeferredItem<net.minecraft.world.item.Item> STUMPY_CORT = ITEMS.register("stumpy_cort",
            () -> new net.minecraft.world.item.Item(new net.minecraft.world.item.Item.Properties()
                    .food(new net.minecraft.world.food.FoodProperties.Builder().nutrition(6).saturationModifier(0.8f).build())));
    public static final net.neoforged.neoforge.registries.DeferredItem<net.minecraft.world.item.Item> PURELAKE_FISH_BUCKET = ITEMS.register("purelake_fish_bucket",
            () -> new net.minecraft.world.item.MobBucketItem(com.porcupinestudios.stormlight.entity.SAEntities.PURELAKE_FISH.get(),
                    net.minecraft.world.level.material.Fluids.WATER, net.minecraft.sounds.SoundEvents.BUCKET_EMPTY_FISH,
                    new net.minecraft.world.item.Item.Properties().stacksTo(1)
                            .component(net.minecraft.core.component.DataComponents.BUCKET_ENTITY_DATA, net.minecraft.world.item.component.CustomData.EMPTY)));
    /** A kurl clutch (entity/Kurl): the father keeps near it until it hatches. */
    public static final DeferredBlock<com.porcupinestudios.stormlight.block.KurlEggsBlock> KURL_EGGS =
            BLOCKS.registerBlock("kurl_eggs", com.porcupinestudios.stormlight.block.KurlEggsBlock::new,
                    BlockBehaviour.Properties.ofFullCopy(Blocks.TURTLE_EGG).mapColor(MapColor.TERRACOTTA_LIGHT_GRAY).noOcclusion());
    public static final DeferredBlock<com.porcupinestudios.stormlight.block.LurgCocoonBlock> LURG_COCOON =
            BLOCKS.registerBlock("lurg_cocoon", com.porcupinestudios.stormlight.block.LurgCocoonBlock::new,
                    BlockBehaviour.Properties.ofFullCopy(Blocks.GLOW_LICHEN).lightLevel(st -> 0).mapColor(MapColor.WOOL).sound(SoundType.WOOL));
    public static final DeferredBlock<net.minecraft.world.level.block.GlowLichenBlock> LEE_VINES =
            BLOCKS.registerBlock("lee_vines", net.minecraft.world.level.block.GlowLichenBlock::new,
                    BlockBehaviour.Properties.ofFullCopy(Blocks.GLOW_LICHEN).lightLevel(st -> 0).mapColor(MapColor.PLANT).sound(SoundType.VINE));
    /** Brittles: canon, plants shaped like a flat stone for protection, stems creeping out round the sides (Edgedancer 11). */
    public static final DeferredBlock<WaterDecorBlock> BRITTLES = BLOCKS.registerBlock("brittles", WaterDecorBlock::new,
            BlockBehaviour.Properties.of().mapColor(MapColor.TERRACOTTA_WHITE).strength(0.3f).noOcclusion()
                    .sound(SoundType.CORAL_BLOCK).pushReaction(PushReaction.DESTROY));
    /** A lamp of gemstone spheres holding Stormlight: cool, bright light. */
    public static final DeferredBlock<Block> SPHERE_LAMP = BLOCKS.registerSimpleBlock("sphere_lamp",
            BlockBehaviour.Properties.of().mapColor(MapColor.DIAMOND).strength(0.3f).sound(SoundType.GLASS)
                    .lightLevel(s -> 15));
    /** Dark glass, as Shadesmar's obsidian looks up close. */
    public static final DeferredBlock<net.minecraft.world.level.block.TransparentBlock> SHADESMAR_GLASS =
            BLOCKS.registerBlock("shadesmar_glass", net.minecraft.world.level.block.TransparentBlock::new,
                    BlockBehaviour.Properties.ofFullCopy(Blocks.GLASS).mapColor(MapColor.COLOR_BLACK).strength(0.6f));

    static {
        STONES.forEach(ITEMS::registerSimpleBlockItem);
        SHALEBARK.forEach(ITEMS::registerSimpleBlockItem);
        PLANTS.forEach(ITEMS::registerSimpleBlockItem);
        SHALEBARK_CRUSTS.forEach(ITEMS::registerSimpleBlockItem);
        ITEMS.registerSimpleBlockItem(CHASMVINE);
        ITEMS.registerSimpleBlockItem(SPHERE_LAMP);
        ITEMS.registerSimpleBlockItem(GNARLROOT_LOG);
        ITEMS.registerSimpleBlockItem(GNARLROOT_FRONDS);
        ITEMS.registerSimpleBlockItem(RIBBONFROND);
        ITEMS.registerSimpleBlockItem(STAGM);
        ITEMS.registerSimpleBlockItem(LAKEBED_PEBBLES);
        ITEMS.registerSimpleBlockItem(FRONDTREE_LOG);
        ITEMS.registerSimpleBlockItem(FRONDTREE_FRONDS);
        ITEMS.registerSimpleBlockItem(TIDECUP);
        ITEMS.registerSimpleBlockItem(RIMEFROST);
        ITEMS.registerSimpleBlockItem(MARKEL_LOG);
        ITEMS.registerSimpleBlockItem(MARKEL_LEAVES);
        ITEMS.registerSimpleBlockItem(SNARLBRUSH);
        ITEMS.registerSimpleBlockItem(MASTWOOD_LOG);
        ITEMS.registerSimpleBlockItem(MASTWOOD_NEEDLES);
        ITEMS.registerSimpleBlockItem(FINGERMOSS);
        ITEMS.registerSimpleBlockItem(FRILLBLOOM);
        ITEMS.registerSimpleBlockItem(JELLA_LOG);
        ITEMS.registerSimpleBlockItem(JELLA_LEAVES_GOLD);
        ITEMS.registerSimpleBlockItem(JELLA_LEAVES_ROSE);
        ITEMS.registerSimpleBlockItem(VALAPLUME_LOG);
        ITEMS.registerSimpleBlockItem(VALAPLUME_LEAVES);
        ITEMS.registerSimpleBlockItem(EYES_OF_ISHI);
        ITEMS.registerSimpleBlockItem(LAKEFRUIT_LOG);
        ITEMS.registerSimpleBlockItem(LAKEFRUIT_LEAVES);
        ITEMS.registerSimpleBlockItem(LAKEFRUIT);
        ITEMS.registerSimpleBlockItem(EMBERBLOOM);
        ITEMS.registerSimpleBlockItem(LAVIS_POLYP);
        ITEMS.registerSimpleBlockItem(BELLBLOOM);
        ITEMS.registerSimpleBlockItem(SINKWOOD_LOG);
        ITEMS.registerSimpleBlockItem(SINKWOOD_LEAVES);
        ITEMS.registerSimpleBlockItem(HINGETREE_LOG);
        ITEMS.registerSimpleBlockItem(HINGETREE_FRONDS);
        ITEMS.registerSimpleBlockItem(BABATH_SNAIL);
        ITEMS.registerSimpleBlockItem(GOLDGRASS);
        ITEMS.registerSimpleBlockItem(LEETAIL);
        ITEMS.registerSimpleBlockItem(MISTCUP);
        ITEMS.registerSimpleBlockItem(RIMEKNOT);
        ITEMS.registerSimpleBlockItem(RUSTCUP);
        ITEMS.registerSimpleBlockItem(BARNACLEBUD);
        ITEMS.registerSimpleBlockItem(SHELLCAP);
        ITEMS.registerSimpleBlockItem(CLASPROOT);
        ITEMS.registerSimpleBlockItem(BOLTCRESS);
        ITEMS.registerSimpleBlockItem(CREMWORT);
        ITEMS.registerSimpleBlockItem(PIKELEAF);
        ITEMS.registerSimpleBlockItem(GRITWORT);
        ITEMS.registerSimpleBlockItem(FOLDBELL);
        ITEMS.registerSimpleBlockItem(FANCOMB);
        ITEMS.registerSimpleBlockItem(CRESTWORT);
        ITEMS.registerSimpleBlockItem(KNUCKLEWORT);
        ITEMS.registerSimpleBlockItem(RIMEBULB);
        ITEMS.registerSimpleBlockItem(SHELLCOIL);
        ITEMS.registerSimpleBlockItem(DUSTPLUME);
        ITEMS.registerSimpleBlockItem(LANTERNWORT);
        ITEMS.registerSimpleBlockItem(SPOOLWORT);
        ITEMS.registerSimpleBlockItem(CLAMPLEAF);
        ITEMS.registerSimpleBlockItem(TUFTHORN);
        ITEMS.registerSimpleBlockItem(FUNNELWORT);
        ITEMS.registerSimpleBlockItem(BEADWORT);
        ITEMS.registerSimpleBlockItem(PLATELEAF);
        ITEMS.registerSimpleBlockItem(ROLLPAD);
        ITEMS.registerSimpleBlockItem(SPEARWORT);
        ITEMS.registerSimpleBlockItem(DEWSPIRE);
        ITEMS.registerSimpleBlockItem(FLARESPRIG);
        ITEMS.registerSimpleBlockItem(CROOKSTEM);
        ITEMS.registerSimpleBlockItem(BONEWORT);
        ITEMS.registerSimpleBlockItem(FLOODWRACK);
        ITEMS.registerSimpleBlockItem(STONEFIST);
        ITEMS.registerSimpleBlockItem(NOOKWORT);
        ITEMS.registerSimpleBlockItem(STORMLICHEN);
        ITEMS.registerSimpleBlockItem(ROCK_MOSS_CARPET);
        ITEMS.registerSimpleBlockItem(FULGURITE);
        ITEMS.registerSimpleBlockItem(DRIPGRASS);
        ITEMS.registerSimpleBlockItem(STORMBENT_LOG);
        ITEMS.registerSimpleBlockItem(STORMBENT_LEAVES);
        ITEMS.registerSimpleBlockItem(STONEBITER);
        ITEMS.registerSimpleBlockItem(HEXI_RIPPLE);
        ITEMS.registerSimpleBlockItem(HUNCHWOOD_LOG);
        ITEMS.registerSimpleBlockItem(THISTLE_LEAVES);
        ITEMS.registerSimpleBlockItem(BRUSHGRASS);
        ITEMS.registerSimpleBlockItem(MARAT_GRAIN);
        ITEMS.registerSimpleBlockItem(MARAT_POLYP);
        ITEMS.registerSimpleBlockItem(FROSTLEAF);
        ITEMS.registerSimpleBlockItem(CRUSTSPINE);
        ITEMS.registerSimpleBlockItem(FROSTLEAF_FALLEN);
        ITEMS.registerSimpleBlockItem(STUMPWEIGHT_LOG);
        ITEMS.registerSimpleBlockItem(STUMPWEIGHT_LEAVES);
        ITEMS.registerSimpleBlockItem(SCALESPRAY_LOG);
        ITEMS.registerSimpleBlockItem(SCALESPRAY_FRONDS);
        ITEMS.registerSimpleBlockItem(SCALESPRAY_FRUIT);
        ITEMS.registerSimpleBlockItem(DENDROLITH_LOG);
        ITEMS.registerSimpleBlockItem(DENDROLITH_FRONDS);
        ITEMS.registerSimpleBlockItem(KNOBWEED);
        ITEMS.registerSimpleBlockItem(BLACKBANE);
        ITEMS.registerSimpleBlockItem(FIREMOSS);
        ITEMS.registerSimpleBlockItem(RIDGEBARK);
        ITEMS.registerSimpleBlockItem(BREACHTREE_LOG);
        ITEMS.registerSimpleBlockItem(BREACHTREE_LEAVES);
        ITEMS.registerSimpleBlockItem(LONGROOT);
        ITEMS.registerSimpleBlockItem(FOURLEAF);
        ITEMS.registerSimpleBlockItem(WINTERWORT);
        ITEMS.registerSimpleBlockItem(SPIREBUD);
        ITEMS.registerSimpleBlockItem(SPIREBUD_OCHRE);
        ITEMS.registerSimpleBlockItem(SPIREBUD_TIP);
        ITEMS.registerSimpleBlockItem(DROPDEAD_LOG);
        ITEMS.registerSimpleBlockItem(DROPDEAD_LEAVES);
        ITEMS.registerSimpleBlockItem(TRUTHBERRY_BUSH);
        ITEMS.registerSimpleBlockItem(SEA_FROND);
        ITEMS.registerSimpleBlockItem(SHELL_CRYSTALS);
        ITEMS.registerSimpleBlockItem(SHELLFOOD_BED);
        ITEMS.registerSimpleBlockItem(FAKE_GEMHEART);
        ITEMS.registerSimpleBlockItem(GLASSFERN);
        ITEMS.registerSimpleBlockItem(GLASSFERN_BLACK);
        ITEMS.registerSimpleBlockItem(GLASSFERN_ROSE);
        ITEMS.registerSimpleBlockItem(GLASSFERN_AMBER);
        ITEMS.registerSimpleBlockItem(LEE_VINES);
        ITEMS.registerSimpleBlockItem(BRITTLES);
        ITEMS.registerSimpleBlockItem(LURG_COCOON);
        ITEMS.registerSimpleBlockItem(HASPER_CLUSTER);
        ITEMS.registerSimpleBlockItem(SONGLING);
        ITEMS.registerSimpleBlockItem(GRASPER);
        ITEMS.registerSimpleBlockItem(VIVIM);
        ITEMS.registerSimpleBlockItem(VIVIM_LEAVES);
        ITEMS.registerSimpleBlockItem(KURL_EGGS);
        ITEMS.registerSimpleBlockItem(SHADESMAR_GLASS);
        ITEMS.registerSimpleBlockItem(STONEGRASS);
        ITEMS.registerSimpleBlockItem(CREM);
        ITEMS.registerSimpleBlockItem(DRIED_CREM);
        ITEMS.registerSimpleBlockItem(HARDENED_CREM);
        ITEMS.registerSimpleBlockItem(LOESS);
        ITEMS.registerSimpleBlockItem(CREM_LAYER);
        ITEMS.registerSimpleBlockItem(ROCKBUD);
        ITEMS.registerSimpleBlockItem(VINEBUD);
        ITEMS.registerSimpleBlockItem(PRICKLETAC_STEM);
        ITEMS.registerSimpleBlockItem(PRICKLETAC_SPINES);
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
