package com.porcupinestudios.tardisrb.creature.silurian;

import com.mojang.serialization.Codec;
import com.porcupinestudios.tardisrb.TardisRB;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import net.minecraft.Util;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ArmorMaterial;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.levelgen.structure.StructureType;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceType;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.DeferredSpawnEggItem;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * Silurians: sleepers under the ground who wake to noise and live by warmth (docs/plans/silurians.md). Everything they
 * add is registered here; {@code TardisRB} only calls {@link #register}.
 */
public final class Silurians {
    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(TardisRB.MOD_ID);
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(TardisRB.MOD_ID);
    private static final DeferredRegister<EntityType<?>> ENTITIES = DeferredRegister.create(Registries.ENTITY_TYPE, TardisRB.MOD_ID);
    private static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES = DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, TardisRB.MOD_ID);
    private static final DeferredRegister<MobEffect> EFFECTS = DeferredRegister.create(Registries.MOB_EFFECT, TardisRB.MOD_ID);
    private static final DeferredRegister<ArmorMaterial> MATERIALS = DeferredRegister.create(Registries.ARMOR_MATERIAL, TardisRB.MOD_ID);
    private static final DeferredRegister.DataComponents COMPONENTS = DeferredRegister.createDataComponents(Registries.DATA_COMPONENT_TYPE, TardisRB.MOD_ID);
    private static final DeferredRegister<CreativeModeTab> TABS = DeferredRegister.create(Registries.CREATIVE_MODE_TAB, TardisRB.MOD_ID);
    private static final DeferredRegister<StructureType<?>> STRUCTURES = DeferredRegister.create(Registries.STRUCTURE_TYPE, TardisRB.MOD_ID);
    private static final DeferredRegister<StructurePieceType> PIECES = DeferredRegister.create(Registries.STRUCTURE_PIECE, TardisRB.MOD_ID);

    public static final ResourceLocation WARRIOR = TardisRB.id("warrior");
    public static final ResourceLocation SCHOLAR = TardisRB.id("scholar");
    public static final ResourceLocation ELDER = TardisRB.id("elder");

    // ---- creatures
    public static final DeferredHolder<EntityType<?>, EntityType<Silurian>> SILURIAN = ENTITIES.register("silurian",
            () -> EntityType.Builder.of(Silurian::new, MobCategory.MISC).sized(0.6F, 1.95F).eyeHeight(1.72F).ridingOffset(-0.65F)
                    .clientTrackingRange(10).build("silurian"));
    public static final DeferredHolder<EntityType<?>, EntityType<ShelterRaptor>> RAPTOR = ENTITIES.register("shelter_raptor",
            () -> EntityType.Builder.of(ShelterRaptor::new, MobCategory.CREATURE).sized(1.1F, 1.8F).eyeHeight(1.7F)
                    .passengerAttachments(1.45F).clientTrackingRange(10).build("shelter_raptor"));
    public static final DeferredHolder<EntityType<?>, EntityType<EarthSnare>> SNARE = ENTITIES.register("earth_snare",
            () -> EntityType.Builder.<EarthSnare>of(EarthSnare::new, MobCategory.MISC).sized(1.6F, 0.4F)
                    .clientTrackingRange(6).updateInterval(5).fireImmune().noSave().build("earth_snare"));

    // ---- effects
    public static final DeferredHolder<MobEffect, MobEffect> VENOM = EFFECTS.register("silurian_venom", Venom.Effect::new);
    public static final DeferredHolder<MobEffect, MobEffect> BLOOD = EFFECTS.register("silurian_blood", Venom.Blood::new);

    // ---- the shelter
    private static BlockBehaviour.Properties stone() {
        return BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_CYAN).strength(1.5F, 6).sound(SoundType.DEEPSLATE_TILES)
                .requiresCorrectToolForDrops();
    }

    public static final DeferredBlock<Block> STONE = BLOCKS.register("silurian_stone", () -> new Block(stone()));
    public static final DeferredBlock<Block> TILES = BLOCKS.register("silurian_tiles", () -> new Block(stone()));
    public static final DeferredBlock<RotatedPillarBlock> PILLAR = BLOCKS.register("silurian_pillar",
            () -> new RotatedPillarBlock(stone()));
    public static final DeferredBlock<StairBlock> STAIRS = BLOCKS.register("silurian_stairs",
            () -> new StairBlock(STONE.get().defaultBlockState(), stone()));
    public static final DeferredBlock<SlabBlock> SLAB = BLOCKS.register("silurian_slab", () -> new SlabBlock(stone()));
    public static final DeferredBlock<Block> LAMP = BLOCKS.register("silurian_lamp",
            () -> new Block(stone().mapColor(MapColor.COLOR_ORANGE).lightLevel(s -> 15)));
    public static final DeferredBlock<Block> BLUE_GRASS = BLOCKS.register("blue_grass",
            () -> new Block(BlockBehaviour.Properties.of().mapColor(MapColor.WARPED_NYLIUM).strength(0.6F).sound(SoundType.GRASS)));
    public static final DeferredBlock<ShelterCoreBlock> CORE = BLOCKS.register("shelter_core",
            () -> new ShelterCoreBlock(stone().strength(30, 1200).pushReaction(PushReaction.BLOCK).noOcclusion()
                    .lightLevel(s -> 6 + 3 * s.getValue(ShelterCoreBlock.PHASE).ordinal())));
    public static final DeferredBlock<PodBlock> POD = BLOCKS.register("hibernation_pod",
            () -> new PodBlock(stone().strength(3, 6).noOcclusion().pushReaction(PushReaction.BLOCK)
                    .lightLevel(s -> s.getValue(PodBlock.OCCUPIED) ? 7 : 3)));
    public static final DeferredBlock<RestraintBlock> RESTRAINT = BLOCKS.register("restraint_slab",
            () -> new RestraintBlock(stone().strength(2).noOcclusion().pushReaction(PushReaction.BLOCK)));
    public static final DeferredBlock<BarrierBlock> BARRIER = BLOCKS.register("energy_barricade",
            () -> new BarrierBlock(BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_LIGHT_GREEN).strength(12, 1200)
                    .sound(SoundType.GLASS).noOcclusion().lightLevel(s -> 8).pushReaction(PushReaction.BLOCK)
                    .isViewBlocking((s, l, p) -> false).isSuffocating((s, l, p) -> false).isRedstoneConductor((s, l, p) -> false)));
    public static final DeferredBlock<LiftBlock> LIFT = BLOCKS.register("gravity_lift",
            () -> new LiftBlock(stone().strength(3).noOcclusion().lightLevel(s -> 10)));
    public static final DeferredBlock<RaptorEggBlock> EGG = BLOCKS.register("raptor_egg",
            () -> new RaptorEggBlock(BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_GREEN).strength(0.5F)
                    .sound(SoundType.METAL).noOcclusion().randomTicks().pushReaction(PushReaction.DESTROY)));

    public static final List<DeferredItem<BlockItem>> BLOCK_ITEMS = java.util.stream.Stream.of(STONE, TILES, PILLAR, STAIRS,
            SLAB, LAMP, BLUE_GRASS, CORE, POD, RESTRAINT, BARRIER, LIFT).map(b -> ITEMS.registerSimpleBlockItem(b)).toList();
    public static final DeferredItem<BlockItem> RAPTOR_EGG = ITEMS.registerSimpleBlockItem(EGG);

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<ShelterCoreEntity>> CORE_BE = BLOCK_ENTITIES.register(
            "shelter_core", () -> BlockEntityType.Builder.of(ShelterCoreEntity::new, CORE.get()).build(null));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<PodEntity>> POD_BE = BLOCK_ENTITIES.register(
            "hibernation_pod", () -> BlockEntityType.Builder.of(PodEntity::new, POD.get(), RESTRAINT.get()).build(null));

    // ---- things to carry
    /** Shots left in a heat ray; absent on one never fired. */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Integer>> SHOTS = COMPONENTS.registerComponentType(
            "heat_ray_shots", b -> b.persistent(Codec.INT).networkSynchronized(ByteBufCodecs.VAR_INT));

    private static final DeferredHolder<ArmorMaterial, ArmorMaterial> MASK_MATERIAL = MATERIALS.register("silurian_mask",
            () -> new ArmorMaterial(Util.make(new java.util.EnumMap<>(ArmorItem.Type.class), m -> m.put(ArmorItem.Type.HELMET, 3)),
                    12, SoundEvents.ARMOR_EQUIP_IRON, () -> Ingredient.of(net.minecraft.world.item.Items.IRON_INGOT),
                    List.of(new ArmorMaterial.Layer(TardisRB.id("silurian_mask"))), 1, 0));

    public static final DeferredItem<Item> HEAT_RAY = ITEMS.register("heat_ray",
            () -> new HeatRayItem(new Item.Properties().stacksTo(1).rarity(Rarity.UNCOMMON)));
    /** Worn: sees warmth through walls, opens barricades, and passes for one of them from a distance. */
    public static final DeferredItem<Item> MASK = ITEMS.register("warrior_mask",
            () -> new ArmorItem(MASK_MATERIAL, ArmorItem.Type.HELMET, tip("warrior_mask", new Item.Properties()
                    .durability(ArmorItem.Type.HELMET.getDurability(18)).rarity(Rarity.UNCOMMON))));
    public static final DeferredItem<Item> SEAL = ITEMS.register("treaty_seal",
            () -> new Item(tip("treaty_seal", new Item.Properties().stacksTo(1).rarity(Rarity.RARE))));
    public static final DeferredItem<Item> VENOM_SAC = ITEMS.registerSimpleItem("venom_sac");
    public static final DeferredItem<Item> ANTIDOTE = ITEMS.register("silurian_antidote",
            () -> new AntidoteItem(tip("silurian_antidote", new Item.Properties().stacksTo(16))));
    public static final Map<ResourceLocation, DeferredItem<Item>> EGGS = eggs();
    public static final DeferredItem<Item> RAPTOR_SPAWN_EGG = ITEMS.register("shelter_raptor_spawn_egg",
            () -> new DeferredSpawnEggItem(RAPTOR, 0x5B6B3A, 0xC98A3C, new Item.Properties()));

    private static Item.Properties tip(String name, Item.Properties properties) {
        return properties.component(DataComponents.LORE, new net.minecraft.world.item.component.ItemLore(List.of(
                Component.translatable("item.tardis_rb." + name + ".tip").withStyle(s -> s.withItalic(false)
                        .withColor(net.minecraft.ChatFormatting.GRAY)))));
    }

    /** An egg for each built-in caste: the same creature with its caste already chosen. */
    private static Map<ResourceLocation, DeferredItem<Item>> eggs() {
        Map<ResourceLocation, DeferredItem<Item>> eggs = new java.util.LinkedHashMap<>();
        int[] spots = {0x8C2F23, 0xD8C9A0, 0xC79A3A};
        int i = 0;
        for (ResourceLocation caste : List.of(WARRIOR, SCHOLAR, ELDER)) {
            int spot = spots[i++];
            eggs.put(caste, ITEMS.register("silurian_" + caste.getPath() + "_spawn_egg",
                    () -> new DeferredSpawnEggItem(SILURIAN, 0x4F7A45, spot, new Item.Properties().component(
                            DataComponents.ENTITY_DATA, CustomData.of(Util.make(new CompoundTag(), t -> {
                                t.putString("id", TardisRB.id("silurian").toString());
                                t.putString("Caste", caste.toString());
                            }))))));
        }
        return Map.copyOf(eggs);
    }

    // ---- the structure
    public static final DeferredHolder<StructureType<?>, StructureType<ShelterStructure>> SHELTER = STRUCTURES.register(
            "silurian_shelter", () -> () -> ShelterStructure.CODEC);
    public static final DeferredHolder<StructurePieceType, StructurePieceType> SHELTER_PIECE = PIECES.register(
            "silurian_shelter", () -> (StructurePieceType.ContextlessType) ShelterPiece::new);

    static {
        TABS.register("silurians", () -> CreativeModeTab.builder()
                .title(Component.translatable("itemGroup.tardis_rb.silurians"))
                .icon(() -> new ItemStack(MASK.get()))
                .displayItems((params, out) -> ITEMS.getEntries().forEach(i -> out.accept(i.get())))
                .build());
    }

    private Silurians() {}

    public static void register(IEventBus modBus) {
        for (DeferredRegister<?> r : List.of(BLOCKS, ITEMS, ENTITIES, BLOCK_ENTITIES, EFFECTS, MATERIALS, COMPONENTS, TABS,
                STRUCTURES, PIECES)) {
            r.register(modBus);
        }
        modBus.addListener((EntityAttributeCreationEvent event) -> {
            event.put(SILURIAN.get(), Silurian.attributes().build());
            event.put(RAPTOR.get(), ShelterRaptor.attributes().build());
        });
        SilurianData.register();
        SilurianNet.register(modBus);
        Shelters.register();
        Venom.register();
        SilurianCommand.register();
    }
}
