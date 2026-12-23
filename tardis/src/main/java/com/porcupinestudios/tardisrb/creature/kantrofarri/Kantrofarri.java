package com.porcupinestudios.tardisrb.creature.kantrofarri;

import com.porcupinestudios.ringbearer.api.provider.RegisterProvidersEvent;
import com.porcupinestudios.tardisrb.TardisRB;
import com.porcupinestudios.tardisrb.creature.kantrofarri.dream.DreamEvents;
import com.porcupinestudios.tardisrb.creature.kantrofarri.dream.Dreams;
import com.porcupinestudios.tardisrb.creature.kantrofarri.dream.FatherChristmas;
import com.porcupinestudios.tardisrb.creature.kantrofarri.dream.Tells;
import com.porcupinestudios.tardisrb.creature.kantrofarri.item.BlankBandItem;
import com.porcupinestudios.tardisrb.creature.kantrofarri.item.CrabJarItem;
import com.porcupinestudios.tardisrb.creature.kantrofarri.item.ManualItem;
import com.porcupinestudios.tardisrb.time.PastWorlds;
import java.util.List;
import java.util.Map;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.SpawnPlacementTypes;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ArmorMaterial;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.DeferredSpawnEggItem;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.event.entity.RegisterSpawnPlacementsEvent;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * The Kantrofarri, or dream crabs: everything they add to the game. The crab hunts by {@link Thoughts}; what it catches
 * lies asleep as a {@link Sleeper}; a caught player goes on in {@link Dreams}. Plan: {@code docs/plans/kantrofarri.md};
 * how it works: {@code tardis/docs/kantrofarri.md}.
 */
public final class Kantrofarri {
    private static final DeferredRegister<EntityType<?>> ENTITIES =
            DeferredRegister.create(Registries.ENTITY_TYPE, TardisRB.MOD_ID);
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(TardisRB.MOD_ID);
    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(TardisRB.MOD_ID);
    private static final DeferredRegister<ArmorMaterial> MATERIALS =
            DeferredRegister.create(Registries.ARMOR_MATERIAL, TardisRB.MOD_ID);

    public static final DeferredHolder<EntityType<?>, EntityType<DreamCrab>> CRAB = ENTITIES.register("kantrofarri",
            () -> EntityType.Builder.of(DreamCrab::new, MobCategory.MONSTER).sized(0.7F, 0.35F).eyeHeight(0.2F)
                    .clientTrackingRange(8).updateInterval(2).build("kantrofarri"));
    public static final DeferredHolder<EntityType<?>, EntityType<Sleeper>> SLEEPER = ENTITIES.register("sleeper",
            () -> EntityType.Builder.of(Sleeper::new, MobCategory.MISC).sized(0.6F, 1.8F).eyeHeight(1.62F)
                    .clientTrackingRange(8).build("sleeper"));
    public static final DeferredHolder<EntityType<?>, EntityType<FatherChristmas>> FATHER_CHRISTMAS =
            ENTITIES.register("father_christmas", () -> EntityType.Builder.of(FatherChristmas::new, MobCategory.MISC)
                    .sized(0.6F, 1.9F).eyeHeight(1.65F).clientTrackingRange(8).noSave().build("father_christmas"));

    /** What a dream makes of anything the crab can't picture: machines, portals, the world's underside. */
    public static final DeferredBlock<Block> HAZE = BLOCKS.registerSimpleBlock("dream_haze",
            BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_LIGHT_GRAY).strength(-1, 3_600_000).noLootTable()
                    .sound(SoundType.WOOL).lightLevel(s -> 3).isValidSpawn((s, l, p, t) -> false));

    private static final DeferredHolder<ArmorMaterial, ArmorMaterial> BAND = MATERIALS.register("blank_band",
            () -> new ArmorMaterial(Map.of(ArmorItem.Type.HELMET, 1), 5, SoundEvents.ARMOR_EQUIP_LEATHER,
                    () -> Ingredient.EMPTY, List.of(new ArmorMaterial.Layer(TardisRB.id("blank_band"))), 0, 0));

    public static final DeferredItem<Item> EGG = ITEMS.register("kantrofarri_spawn_egg",
            () -> new DeferredSpawnEggItem(CRAB, 0x6B4A44, 0xC9A28C, new Item.Properties()));
    public static final DeferredItem<CrabJarItem> JAR = ITEMS.register("crab_jar",
            () -> new CrabJarItem(new Item.Properties().stacksTo(1)));
    public static final DeferredItem<Item> GLAND = ITEMS.registerSimpleItem("telepathic_gland");
    public static final DeferredItem<Item> ASH = ITEMS.registerSimpleItem("kantrofarri_ash");
    public static final DeferredItem<Item> TANGERINE = ITEMS.registerSimpleItem("tangerine", new Item.Properties()
            .food(new FoodProperties.Builder().nutrition(3).saturationModifier(0.4F).fast().build()));
    public static final DeferredItem<Item> SALTS = ITEMS.registerSimpleItem("waking_salts",
            new Item.Properties().stacksTo(16));
    public static final DeferredItem<ManualItem> MANUAL = ITEMS.register("dreamers_manual",
            () -> new ManualItem(new Item.Properties().stacksTo(1)));
    public static final DeferredItem<BlankBandItem> BLANK_BAND = ITEMS.register("blank_band",
            () -> new BlankBandItem(BAND, new Item.Properties().durability(240)));

    /** Creatures a crab can take besides players. */
    public static final TagKey<EntityType<?>> HOSTS = TagKey.create(Registries.ENTITY_TYPE, TardisRB.id("dream_hosts"));
    /** Creatures that turn up in the copy of a place a dream makes. */
    public static final TagKey<EntityType<?>> COPIED = TagKey.create(Registries.ENTITY_TYPE,
            TardisRB.id("dream_copies"));
    /** Blocks a dream shows as haze though it could copy them. */
    public static final TagKey<Block> UNDREAMABLE = TagKey.create(Registries.BLOCK, TardisRB.id("undreamable"));
    /** Blocks of mods with something inside them that a dream copies as they are (the rest show as haze). */
    public static final TagKey<Block> DREAM_COPIED = TagKey.create(Registries.BLOCK, TardisRB.id("dream_copied"));
    /** Worn on the head, these hide most of the wearer's thoughts. */
    public static final TagKey<Item> HIDES_THOUGHTS = TagKey.create(Registries.ITEM, TardisRB.id("hides_thoughts"));

    private Kantrofarri() {}

    public static void register(IEventBus modBus) {
        ENTITIES.register(modBus);
        BLOCKS.register(modBus);
        ITEMS.register(modBus);
        MATERIALS.register(modBus);
        KantrofarriTuning.register();
        Tells.register();
        DreamNet.register(modBus);
        Thoughts.register();
        DreamEvents.register();
        NightCrabs.register();
        NeoForge.EVENT_BUS.addListener(DreamCommand::register);
        PastWorlds.addTimeless(Dreams.DIMENSION::equals);
        modBus.addListener((RegisterProvidersEvent e) -> e.unrecorded(Dreams.DIMENSION::equals));
        modBus.addListener((EntityAttributeCreationEvent e) -> {
            e.put(CRAB.get(), DreamCrab.attributes().build());
            e.put(SLEEPER.get(), Sleeper.attributes().build());
            e.put(FATHER_CHRISTMAS.get(), FatherChristmas.attributes().build());
        });
        modBus.addListener((RegisterSpawnPlacementsEvent e) -> e.register(CRAB.get(),
                SpawnPlacementTypes.NO_RESTRICTIONS, Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                DreamCrab::maySpawn, RegisterSpawnPlacementsEvent.Operation.REPLACE));
        modBus.addListener((BuildCreativeModeTabContentsEvent e) -> {
            ResourceKey<CreativeModeTab> tab = ResourceKey.create(Registries.CREATIVE_MODE_TAB, TardisRB.id("tardis"));
            if (e.getTabKey().equals(tab)) {
                ITEMS.getEntries().forEach(i -> e.accept(i.get()));
            }
        });
    }

    /** Whether a dream would try to copy this block, or shows haze. Nothing a dreamer takes out of it can leak. */
    public static boolean dreamable(net.minecraft.world.level.block.state.BlockState state) {
        return !state.is(UNDREAMABLE) && (!state.hasBlockEntity() || state.is(DREAM_COPIED)
                || BuiltInRegistries.BLOCK.getKey(state.getBlock()).getNamespace().equals("minecraft"));
    }
}
