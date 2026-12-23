package com.porcupinestudios.tardisrb.creature.zygon;

import com.porcupinestudios.ringbearer.api.people.People;
import com.porcupinestudios.tardisrb.TardisRB;
import java.util.function.Supplier;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.tags.TagKey;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.SpawnPlacementTypes;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.DeferredSpawnEggItem;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.AddReloadListenerEvent;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.event.entity.RegisterSpawnPlacementsEvent;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

/** The Zygons: everything they register, in one place. Plan: {@code docs/plans/zygons.md}. */
public final class Zygons {
    /** Language and sounds have their own namespace, so the race's files stand apart from the mod's big ones. */
    public static final String ASSETS = "tardis_rb_zygon";

    private static final DeferredRegister<EntityType<?>> ENTITIES =
            DeferredRegister.create(Registries.ENTITY_TYPE, TardisRB.MOD_ID);
    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(TardisRB.MOD_ID);
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(TardisRB.MOD_ID);
    private static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES =
            DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, TardisRB.MOD_ID);
    private static final DeferredRegister<MobEffect> EFFECTS =
            DeferredRegister.create(Registries.MOB_EFFECT, TardisRB.MOD_ID);
    private static final DeferredRegister.DataComponents COMPONENTS =
            DeferredRegister.createDataComponents(Registries.DATA_COMPONENT_TYPE, TardisRB.MOD_ID);
    private static final DeferredRegister<Feature<?>> FEATURES =
            DeferredRegister.create(Registries.FEATURE, TardisRB.MOD_ID);
    private static final DeferredRegister<CreativeModeTab> TABS =
            DeferredRegister.create(Registries.CREATIVE_MODE_TAB, TardisRB.MOD_ID);
    private static final DeferredRegister<SoundEvent> SOUNDS =
            DeferredRegister.create(Registries.SOUND_EVENT, ASSETS);

    // ---- tags
    /** Who a Zygon takes and copies. */
    public static final TagKey<EntityType<?>> SPECIMENS =
            TagKey.create(Registries.ENTITY_TYPE, TardisRB.id("zygon_specimens"));
    /** Taken only where no installed mod has people of its own ({@link People#exist}). */
    public static final TagKey<EntityType<?>> STAND_INS =
            TagKey.create(Registries.ENTITY_TYPE, TardisRB.id("zygon_stand_ins"));

    /** Whether a Zygon would take and copy this creature. */
    public static boolean isSpecimen(LivingEntity e) {
        return e.getType().is(SPECIMENS) || !People.exist() && e.getType().is(STAND_INS);
    }

    /** Animals that aren't fooled. */
    public static final TagKey<EntityType<?>> SENSITIVE =
            TagKey.create(Registries.ENTITY_TYPE, TardisRB.id("senses_zygons"));
    /** Held or worn, it keeps Zygons back. */
    public static final TagKey<Item> FIRE = TagKey.create(Registries.ITEM, TardisRB.id("zygons_fear"));
    /** Put into the vat, it poisons their milk. */
    public static final TagKey<Item> VAT_POISON = TagKey.create(Registries.ITEM, TardisRB.id("poisons_zygon_vat"));

    // ---- sounds (assets/tardis_rb_zygon/sounds.json)
    public static final Supplier<SoundEvent> AMBIENT = sound("ambient");
    public static final Supplier<SoundEvent> HURT = sound("hurt");
    public static final Supplier<SoundEvent> DEATH = sound("death");
    public static final Supplier<SoundEvent> STING = sound("sting");
    public static final Supplier<SoundEvent> CHARGE = sound("charge");
    public static final Supplier<SoundEvent> DISCHARGE = sound("discharge");
    public static final Supplier<SoundEvent> MORPH = sound("morph");
    public static final Supplier<SoundEvent> POD_SEAL = sound("pod_seal");
    public static final Supplier<SoundEvent> POD_OPEN = sound("pod_open");
    public static final Supplier<SoundEvent> SKARASEN_AMBIENT = sound("skarasen_ambient");
    public static final Supplier<SoundEvent> SKARASEN_HURT = sound("skarasen_hurt");
    public static final Supplier<SoundEvent> SKARASEN_ROAR = sound("skarasen_roar");
    public static final Supplier<SoundEvent> SIGNAL = sound("signal");

    private static Supplier<SoundEvent> sound(String name) {
        return SOUNDS.register(name, SoundEvent::createVariableRangeEvent);
    }

    // ---- creatures
    public static final DeferredHolder<EntityType<?>, EntityType<Zygon>> ZYGON = ENTITIES.register("zygon",
            () -> EntityType.Builder.of(Zygon::new, MobCategory.MONSTER).sized(0.75f, 2.05f).eyeHeight(1.6f)
                    .clientTrackingRange(10).build("zygon"));
    public static final DeferredHolder<EntityType<?>, EntityType<Skarasen>> SKARASEN = ENTITIES.register("skarasen",
            () -> EntityType.Builder.of(Skarasen::new, MobCategory.WATER_CREATURE).sized(3.4f, 2.8f).eyeHeight(2.4f)
                    .clientTrackingRange(12).fireImmune().build("skarasen"));

    // ---- effects
    /** The stun: a Zygon's sting. Mobs can hardly move, players are slow and weak for a moment. */
    public static final DeferredHolder<MobEffect, MobEffect> VENOM = EFFECTS.register("zygon_venom",
            () -> new Effect(MobEffectCategory.HARMFUL, 0xC2562B)
                    .addAttributeModifier(Attributes.MOVEMENT_SPEED, TardisRB.id("zygon_venom_speed"), -0.85,
                            AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL)
                    .addAttributeModifier(Attributes.JUMP_STRENGTH, TardisRB.id("zygon_venom_jump"), -0.7,
                            AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL)
                    .addAttributeModifier(Attributes.ATTACK_DAMAGE, TardisRB.id("zygon_venom_attack"), -0.6,
                            AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
    /** The trilanic signal: whoever carries it, the Skarasen comes for. */
    public static final DeferredHolder<MobEffect, MobEffect> SIGNALLED = EFFECTS.register("trilanic_signal",
            () -> new Effect(MobEffectCategory.HARMFUL, 0x7BE0B0));

    private static final class Effect extends MobEffect {
        Effect(MobEffectCategory category, int color) {
            super(category, color);
        }
    }

    // ---- blocks
    private static BlockBehaviour.Properties flesh() {
        return BlockBehaviour.Properties.of().mapColor(MapColor.TERRACOTTA_ORANGE).strength(1.8f, 6f)
                .sound(SoundType.SLIME_BLOCK);
    }

    public static final DeferredBlock<Block> FLESH = BLOCKS.registerSimpleBlock("zygon_flesh", flesh());
    public static final DeferredBlock<Block> RIBBED_FLESH = BLOCKS.registerSimpleBlock("zygon_ribbed_flesh", flesh());
    public static final DeferredBlock<Block> NODULE = BLOCKS.registerSimpleBlock("zygon_nodule",
            flesh().mapColor(MapColor.COLOR_ORANGE).lightLevel(s -> 13));
    public static final DeferredBlock<MembraneBlock> MEMBRANE = BLOCKS.register("zygon_membrane",
            () -> new MembraneBlock(flesh().noOcclusion().noCollission().forceSolidOn().lightLevel(s -> 5)
                    .isViewBlocking((s, l, p) -> false).isSuffocating((s, l, p) -> false)));
    public static final DeferredBlock<SpecimenPodBlock> POD = BLOCKS.register("zygon_pod",
            () -> new SpecimenPodBlock(flesh().noOcclusion().lightLevel(s -> 7).pushReaction(PushReaction.BLOCK)
                    .isViewBlocking((s, l, p) -> false).isSuffocating((s, l, p) -> false)));
    public static final DeferredBlock<LactoVatBlock> VAT = BLOCKS.register("zygon_vat",
            () -> new LactoVatBlock(flesh().noOcclusion()));
    public static final DeferredBlock<OsgoodBoxBlock> RED_BOX = BLOCKS.register("osgood_box_red",
            () -> new OsgoodBoxBlock(OsgoodBoxBlock.Kind.RED, box(MapColor.COLOR_RED)));
    public static final DeferredBlock<OsgoodBoxBlock> BLUE_BOX = BLOCKS.register("osgood_box_blue",
            () -> new OsgoodBoxBlock(OsgoodBoxBlock.Kind.BLUE, box(MapColor.COLOR_BLUE)));

    private static BlockBehaviour.Properties box(MapColor color) {
        return BlockBehaviour.Properties.of().mapColor(color).strength(2.5f, 1200f).sound(SoundType.METAL)
                .noOcclusion().pushReaction(PushReaction.BLOCK);
    }

    @SuppressWarnings("DataFlowIssue") // block entity types here have no data fixer
    public static final Supplier<BlockEntityType<SpecimenPodBlockEntity>> POD_BE = BLOCK_ENTITIES.register("zygon_pod",
            () -> BlockEntityType.Builder.of(SpecimenPodBlockEntity::new, POD.get()).build(null));
    @SuppressWarnings("DataFlowIssue")
    public static final Supplier<BlockEntityType<OsgoodBoxBlockEntity>> BOX_BE = BLOCK_ENTITIES.register("osgood_box",
            () -> BlockEntityType.Builder.of(OsgoodBoxBlockEntity::new, RED_BOX.get(), BLUE_BOX.get()).build(null));

    // ---- items
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<BodyPrint>> PRINT =
            COMPONENTS.registerComponentType("body_print", b -> b.persistent(BodyPrint.CODEC).cacheEncoding());

    static {
        for (DeferredBlock<?> b : new DeferredBlock<?>[] {FLESH, RIBBED_FLESH, NODULE, MEMBRANE, POD, VAT}) {
            ITEMS.registerSimpleBlockItem(b);
        }
        for (DeferredBlock<?> b : new DeferredBlock<?>[] {RED_BOX, BLUE_BOX}) {
            ITEMS.register(b.getId().getPath(), () -> new BlockItem(b.get(),
                    new Item.Properties().stacksTo(1).rarity(Rarity.RARE)));
        }
    }

    public static final DeferredItem<Item> TISSUE = ITEMS.registerSimpleItem("zygon_tissue");
    public static final DeferredItem<Item> HAIR_BALL = ITEMS.registerSimpleItem("hair_ball");
    public static final DeferredItem<Item> MILK = ITEMS.register("lactic_fluid",
            () -> new LacticFluidItem(new Item.Properties().stacksTo(16).food(new FoodProperties.Builder().nutrition(4)
                    .saturationModifier(0.8f).alwaysEdible().usingConvertsTo(net.minecraft.world.item.Items.GLASS_BOTTLE)
                    .build())));
    public static final DeferredItem<PrintReceptorItem> RECEPTOR = ITEMS.register("body_print_receptor",
            () -> new PrintReceptorItem(new Item.Properties().stacksTo(1).rarity(Rarity.UNCOMMON)));
    public static final DeferredItem<ZygonScannerItem> SCANNER = ITEMS.register("zygon_scanner",
            () -> new ZygonScannerItem(new Item.Properties().stacksTo(1)));
    public static final DeferredItem<TrilanicActivatorItem> ACTIVATOR = ITEMS.register("trilanic_activator",
            () -> new TrilanicActivatorItem(new Item.Properties().durability(16).rarity(Rarity.UNCOMMON)));
    public static final DeferredItem<Item> ZYGON_EGG = ITEMS.register("zygon_spawn_egg",
            () -> new DeferredSpawnEggItem(ZYGON, 0xB8522A, 0xF0B070, new Item.Properties()));
    public static final DeferredItem<Item> SKARASEN_EGG = ITEMS.register("skarasen_spawn_egg",
            () -> new DeferredSpawnEggItem(SKARASEN, 0x4A5A48, 0x9AA39A, new Item.Properties()));

    public static final DeferredHolder<Feature<?>, ZygonShipFeature> SHIP =
            FEATURES.register("zygon_ship", () -> new ZygonShipFeature(NoneFeatureConfiguration.CODEC));

    static {
        TABS.register("zygons", () -> CreativeModeTab.builder().title(Component.translatable("itemGroup.tardis_rb.zygons"))
                .icon(() -> new ItemStack(RECEPTOR.get()))
                .displayItems((params, out) -> ITEMS.getEntries().forEach(i -> out.accept(i.get()))).build());
    }

    private Zygons() {}

    public static void register(IEventBus modBus) {
        ENTITIES.register(modBus);
        BLOCKS.register(modBus);
        ITEMS.register(modBus);
        BLOCK_ENTITIES.register(modBus);
        EFFECTS.register(modBus);
        COMPONENTS.register(modBus);
        FEATURES.register(modBus);
        TABS.register(modBus);
        SOUNDS.register(modBus);
        modBus.addListener((EntityAttributeCreationEvent e) -> {
            e.put(ZYGON.get(), Zygon.attributes().build());
            e.put(SKARASEN.get(), Skarasen.attributes().build());
        });
        modBus.addListener((RegisterSpawnPlacementsEvent e) -> e.register(ZYGON.get(), SpawnPlacementTypes.ON_GROUND,
                Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, Monster::checkMonsterSpawnRules,
                RegisterSpawnPlacementsEvent.Operation.REPLACE));
        NeoForge.EVENT_BUS.addListener((AddReloadListenerEvent e) -> {
            e.addListener(ZygonRules.LOADER);
            e.addListener(ZygonCaste.LOADER);
        });
        People.addHolder((server, who) -> ZygonWorld.get(server).inPod(who));
        ZygonEvents.register(modBus, NeoForge.EVENT_BUS);
    }
}
