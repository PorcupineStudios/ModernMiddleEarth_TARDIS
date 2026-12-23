package com.porcupinestudios.tardisrb.creature.sontaran;

import com.porcupinestudios.tardisrb.TardisRB;
import com.porcupinestudios.tardisrb.creature.rutan.Rutans;
import com.porcupinestudios.tardisrb.creature.sontaran.gear.BatonItem;
import com.porcupinestudios.tardisrb.creature.sontaran.gear.BlasterBolt;
import com.porcupinestudios.tardisrb.creature.sontaran.gear.BlasterItem;
import com.porcupinestudios.tardisrb.creature.sontaran.gear.Charge;
import com.porcupinestudios.tardisrb.creature.sontaran.gear.Grenade;
import com.porcupinestudios.tardisrb.creature.sontaran.gear.GrenadeItem;
import com.porcupinestudios.tardisrb.creature.sontaran.gear.Suit;
import com.porcupinestudios.tardisrb.creature.sontaran.gear.SuitItem;
import com.porcupinestudios.tardisrb.creature.sontaran.vat.CloneVatBlock;
import com.porcupinestudios.tardisrb.creature.sontaran.vat.CloneVatBlockEntity;
import com.porcupinestudios.tardisrb.creature.sontaran.war.Campaign;
import com.porcupinestudios.tardisrb.creature.sontaran.war.EmitterBlock;
import com.porcupinestudios.tardisrb.creature.sontaran.war.EmitterBlockEntity;
import com.porcupinestudios.tardisrb.creature.sontaran.war.EmitterField;
import com.porcupinestudios.tardisrb.creature.sontaran.war.ScoutSphere;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.TagKey;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ArmorMaterial;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.DoubleHighBlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.SwordItem;
import net.minecraft.world.item.Tiers;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.DeferredSpawnEggItem;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Everything the Sontarans register, and their one way in ({@link #register}). Plan: docs/plans/sontarans.md. */
public final class Sontarans {
    /** The race's own asset folder: its lang file and sounds.json don't clash with the mod's shared ones. */
    private static final String SOUND_NAMESPACE = "tardis_rb_sontaran";
    private static final DeferredRegister<EntityType<?>> ENTITIES = DeferredRegister.create(Registries.ENTITY_TYPE,
            TardisRB.MOD_ID);
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(TardisRB.MOD_ID);
    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(TardisRB.MOD_ID);
    private static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES = DeferredRegister.create(
            Registries.BLOCK_ENTITY_TYPE, TardisRB.MOD_ID);
    private static final DeferredRegister<SoundEvent> SOUNDS = DeferredRegister.create(Registries.SOUND_EVENT,
            SOUND_NAMESPACE);
    private static final DeferredRegister<CreativeModeTab> TABS = DeferredRegister.create(Registries.CREATIVE_MODE_TAB,
            TardisRB.MOD_ID);
    private static final DeferredRegister.DataComponents COMPONENTS = DeferredRegister.createDataComponents(
            Registries.DATA_COMPONENT_TYPE, TardisRB.MOD_ID);

    public static final DeferredHolder<EntityType<?>, EntityType<Sontaran>> SONTARAN = ENTITIES.register("sontaran",
            () -> EntityType.Builder.of(Sontaran::new, MobCategory.MONSTER).sized(0.8f, 1.6f).eyeHeight(1.38f)
                    .clientTrackingRange(8).build("sontaran"));
    public static final DeferredHolder<EntityType<?>, EntityType<BlasterBolt>> BOLT = ENTITIES.register(
            "sontaran_bolt", () -> EntityType.Builder.<BlasterBolt>of(BlasterBolt::new, MobCategory.MISC)
                    .sized(0.2f, 0.2f).clientTrackingRange(5).updateInterval(10).build("sontaran_bolt"));
    public static final DeferredHolder<EntityType<?>, EntityType<Grenade>> GRENADE_ENTITY = ENTITIES.register(
            "sontaran_grenade", () -> EntityType.Builder.<Grenade>of(Grenade::new, MobCategory.MISC)
                    .sized(0.25f, 0.25f).clientTrackingRange(4).updateInterval(2).build("sontaran_grenade"));

    public static final DeferredHolder<EntityType<?>, EntityType<ScoutSphere>> SPHERE = ENTITIES.register(
            "sontaran_scout_sphere", () -> EntityType.Builder.<ScoutSphere>of(ScoutSphere::new, MobCategory.MISC)
                    .sized(3f, 3.1f).clientTrackingRange(12).updateInterval(1).fireImmune()
                    .build("sontaran_scout_sphere"));

    public static final DeferredBlock<EmitterBlock> EMITTER = BLOCKS.registerBlock("cordolaine_emitter",
            EmitterBlock::new, BlockBehaviour.Properties.of().mapColor(MapColor.METAL).strength(2.5f, 6f)
                    .sound(SoundType.NETHERITE_BLOCK).noOcclusion()
                    .lightLevel(s -> s.getValue(EmitterBlock.LIT) ? 9 : 0));
    public static final Supplier<BlockEntityType<EmitterBlockEntity>> EMITTER_BE = BLOCK_ENTITIES.register(
            "cordolaine_emitter", () -> BlockEntityType.Builder.of(EmitterBlockEntity::new, EMITTER.get()).build(null));

    public static final DeferredBlock<CloneVatBlock> VAT = BLOCKS.registerBlock("sontaran_clone_vat",
            CloneVatBlock::new, BlockBehaviour.Properties.of().mapColor(MapColor.METAL).strength(3f, 6f)
                    .sound(SoundType.COPPER).noOcclusion().lightLevel(s -> 7)
                    .pushReaction(PushReaction.BLOCK));
    public static final Supplier<BlockEntityType<CloneVatBlockEntity>> VAT_BE = BLOCK_ENTITIES.register(
            "sontaran_clone_vat", () -> BlockEntityType.Builder.of(CloneVatBlockEntity::new, VAT.get()).build(null));

    public static final Supplier<DataComponentType<Charge>> CHARGE = COMPONENTS.registerComponentType(
            "sontaran_charge", b -> b.persistent(Charge.CODEC).networkSynchronized(Charge.STREAM_CODEC));

    public static final DeferredItem<BlasterItem> BLASTER = ITEMS.registerItem("sontaran_blaster", BlasterItem::new,
            new Item.Properties().stacksTo(1).rarity(Rarity.UNCOMMON));
    public static final DeferredItem<BatonItem> BATON = ITEMS.registerItem("sontaran_baton", BatonItem::new,
            new Item.Properties().stacksTo(1).rarity(Rarity.UNCOMMON)
                    .attributes(SwordItem.createAttributes(Tiers.IRON, 3, -2.2f)));
    public static final DeferredItem<GrenadeItem> GRENADE = ITEMS.registerItem("sontaran_grenade", GrenadeItem::new,
            new Item.Properties().stacksTo(16));
    public static final DeferredItem<Item> CELL = ITEMS.registerSimpleItem("sontaran_cell");
    public static final DeferredItem<Item> PASTE = ITEMS.registerSimpleItem("sontaran_clone_paste");

    private static final DeferredRegister<ArmorMaterial> MATERIALS = DeferredRegister.create(Registries.ARMOR_MATERIAL,
            TardisRB.MOD_ID);
    /** Between iron and diamond, and heavier than either. The layer's name is unused: {@link SuitItem} has the texture. */
    public static final DeferredHolder<ArmorMaterial, ArmorMaterial> SUIT_MATERIAL = MATERIALS.register("sontaran",
            () -> new ArmorMaterial(Map.of(ArmorItem.Type.HELMET, 3, ArmorItem.Type.CHESTPLATE, 7,
                    ArmorItem.Type.LEGGINGS, 5, ArmorItem.Type.BOOTS, 3), 9, SoundEvents.ARMOR_EQUIP_NETHERITE,
                    () -> Ingredient.of(Items.IRON_INGOT), List.of(new ArmorMaterial.Layer(TardisRB.id("sontaran"))),
                    1.5f, 0.05f));
    /** The four pieces of armour. */
    public static final Map<ArmorItem.Type, DeferredItem<SuitItem>> SUIT = suit();

    private static Map<ArmorItem.Type, DeferredItem<SuitItem>> suit() {
        Map<ArmorItem.Type, DeferredItem<SuitItem>> out = new EnumMap<>(ArmorItem.Type.class);
        Map.of(ArmorItem.Type.HELMET, "helmet", ArmorItem.Type.CHESTPLATE, "cuirass", ArmorItem.Type.LEGGINGS,
                "greaves", ArmorItem.Type.BOOTS, "boots").entrySet().stream().sorted(Map.Entry.comparingByKey())
                .forEach(e -> out.put(e.getKey(), ITEMS.registerItem("sontaran_" + e.getValue(),
                        p -> new SuitItem(SUIT_MATERIAL, e.getKey(), p), new Item.Properties().rarity(Rarity.UNCOMMON)
                                .durability(e.getKey().getDurability(28)))));
        return out;
    }

    static {
        ITEMS.registerSimpleBlockItem(EMITTER);
        ITEMS.register("sontaran_clone_vat", () -> new DoubleHighBlockItem(VAT.get(), new Item.Properties()));
    }

    public static final DeferredItem<DeferredSpawnEggItem> EGG = ITEMS.registerItem("sontaran_spawn_egg",
            p -> new DeferredSpawnEggItem(SONTARAN, 0x23282E, 0x9A6A4C, p));

    public static final Supplier<SoundEvent> BLAST = sound("blaster");
    public static final Supplier<SoundEvent> RELOAD = sound("reload");
    public static final Supplier<SoundEvent> VENT = sound("vent");
    public static final Supplier<SoundEvent> WAR_CRY = sound("war_cry");
    public static final Supplier<SoundEvent> GRUNT = sound("grunt");
    public static final Supplier<SoundEvent> HURT = sound("hurt");
    public static final Supplier<SoundEvent> DEATH = sound("death");
    public static final Supplier<SoundEvent> BATON_HIT = sound("baton");
    public static final Supplier<SoundEvent> BEAM = sound("beam");
    public static final Supplier<SoundEvent> SPHERE_FALL = sound("sphere_fall");
    public static final Supplier<SoundEvent> SPHERE_LAND = sound("sphere_land");
    public static final Supplier<SoundEvent> SIGNAL = sound("signal");

    public static final ResourceKey<DamageType> BLASTER_DAMAGE = ResourceKey.create(Registries.DAMAGE_TYPE,
            TardisRB.id("sontaran_blaster"));
    /** Whom Sontarans attack on sight besides players and mob variants. */
    public static final TagKey<EntityType<?>> FOES = TagKey.create(Registries.ENTITY_TYPE,
            TardisRB.id("sontaran_foes"));

    static {
        TABS.register("sontarans", () -> CreativeModeTab.builder().title(Component.translatable(
                "itemGroup.tardis_rb.sontarans")).icon(() -> BLASTER.get().getDefaultInstance())
                .displayItems((params, out) -> {
                    ITEMS.getEntries().forEach(i -> out.accept(i.get()));
                    out.accept(Rutans.EGG.get());
                }).build());
    }

    private Sontarans() {}

    private static Supplier<SoundEvent> sound(String name) {
        return SOUNDS.register(name, SoundEvent::createVariableRangeEvent);
    }

    public static void register(IEventBus modBus) {
        ENTITIES.register(modBus);
        BLOCKS.register(modBus);
        BLOCK_ENTITIES.register(modBus);
        MATERIALS.register(modBus);
        ITEMS.register(modBus);
        SOUNDS.register(modBus);
        TABS.register(modBus);
        COMPONENTS.register(modBus);
        Honour.register(modBus);
        Suit.register();
        SontaranData.register();
        Squads.register();
        Campaign.register();
        EmitterField.register();
        SontaranCommand.register();
        modBus.addListener((EntityAttributeCreationEvent e) -> e.put(SONTARAN.get(), Sontaran.attributes().build()));
    }
}
