package com.porcupinestudios.tardisrb.creature.ood;

import com.porcupinestudios.ringbearer.api.provider.ColonistRaceProvider;
import com.porcupinestudios.ringbearer.api.provider.RegisterProvidersEvent;
import com.porcupinestudios.tardisrb.TardisRB;
import com.porcupinestudios.tardisrb.creature.ood.task.OodTask;
import com.porcupinestudios.tardisrb.creature.ood.world.OodStructure;
import java.util.List;
import java.util.OptionalDouble;
import java.util.Set;
import java.util.function.Supplier;
import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.tags.TagKey;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.SpawnPlacementTypes;
import net.minecraft.world.entity.ai.village.poi.PoiType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.StructureType;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceType;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.DeferredSpawnEggItem;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.event.entity.RegisterSpawnPlacementsEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Everything the Ood register (docs/plans/ood.md, docs/ood.md); {@link #register} is the race's one hook in the mod. */
public final class OodContent {
    /** The race's own asset namespace (lang and sounds), so the shared files aren't edited by every race at once. */
    public static final String ASSETS = "tardis_rb_ood";

    private static final DeferredRegister<EntityType<?>> ENTITIES =
            DeferredRegister.create(Registries.ENTITY_TYPE, TardisRB.MOD_ID);
    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(TardisRB.MOD_ID);
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(TardisRB.MOD_ID);
    private static final DeferredRegister<PoiType> POIS =
            DeferredRegister.create(Registries.POINT_OF_INTEREST_TYPE, TardisRB.MOD_ID);
    private static final DeferredRegister<MobEffect> EFFECTS =
            DeferredRegister.create(Registries.MOB_EFFECT, TardisRB.MOD_ID);
    private static final DeferredRegister<SoundEvent> SOUNDS = DeferredRegister.create(Registries.SOUND_EVENT, ASSETS);
    private static final DeferredRegister<CreativeModeTab> TABS =
            DeferredRegister.create(Registries.CREATIVE_MODE_TAB, TardisRB.MOD_ID);
    private static final DeferredRegister<StructureType<?>> STRUCTURES =
            DeferredRegister.create(Registries.STRUCTURE_TYPE, TardisRB.MOD_ID);
    private static final DeferredRegister<StructurePieceType> PIECES =
            DeferredRegister.create(Registries.STRUCTURE_PIECE, TardisRB.MOD_ID);

    public static final DeferredHolder<EntityType<?>, EntityType<Ood>> OOD = ENTITIES.register("ood",
            () -> EntityType.Builder.of(Ood::new, MobCategory.CREATURE).sized(0.6f, 1.9f).eyeHeight(1.68f)
                    .clientTrackingRange(10).build("ood"));

    public static final DeferredBlock<DamperBlock> DAMPER = BLOCKS.register("telepathic_damper",
            () -> new DamperBlock(BlockBehaviour.Properties.of().mapColor(MapColor.METAL).strength(4, 8)
                    .sound(SoundType.METAL).requiresCorrectToolForDrops().noOcclusion()
                    .lightLevel(s -> s.getValue(DamperBlock.POWERED) ? 0 : 7)));
    public static final DeferredBlock<OodBrainBlock> BRAIN = BLOCKS.register("ood_brain",
            () -> new OodBrainBlock(BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_PINK).strength(6, 30)
                    .sound(SoundType.SLIME_BLOCK).lightLevel(s -> 5)));

    public static final DeferredItem<Item> SPHERE = ITEMS.register("translator_sphere",
            () -> new TipItem(new Item.Properties().stacksTo(16)));
    public static final DeferredItem<Item> GAUGE = ITEMS.register("telepathic_gauge",
            () -> new GaugeItem(new Item.Properties().stacksTo(1)));
    public static final DeferredItem<Item> EGG = ITEMS.register("ood_spawn_egg",
            () -> new DeferredSpawnEggItem(OOD, 0xC98F84, 0x4A4A4E, new Item.Properties()));
    public static final DeferredItem<Item> CAPTIVE_EGG = ITEMS.register("captive_ood_spawn_egg",
            () -> new DeferredSpawnEggItem(OOD, 0x4A4A4E, 0xE8F0F2, new Item.Properties().component(
                    DataComponents.ENTITY_DATA, CustomData.of(eggData()))));

    static {
        ITEMS.registerSimpleBlockItem(DAMPER);
        ITEMS.registerSimpleBlockItem(BRAIN);
        TABS.register("ood", () -> CreativeModeTab.builder().title(Component.translatable("itemGroup.tardis_rb.ood"))
                .icon(() -> SPHERE.get().getDefaultInstance())
                .displayItems((p, out) -> List.<net.minecraft.world.level.ItemLike>of(SPHERE, GAUGE, DAMPER, BRAIN, EGG, CAPTIVE_EGG)
                        .forEach(i -> out.accept(i))).build());
    }

    /** Running dampers and the Ood Brain are found through the game's points of interest. */
    public static final DeferredHolder<PoiType, PoiType> DAMPER_POI = POIS.register("telepathic_damper",
            () -> new PoiType(Set.of(DAMPER.get().defaultBlockState()), 0, 1));
    public static final DeferredHolder<PoiType, PoiType> BRAIN_POI = POIS.register("ood_brain",
            () -> new PoiType(Set.copyOf(BRAIN.get().getStateDefinition().getPossibleStates()), 0, 1));

    /** Those who shared a communion see minds as lights, through walls too (client {@code MindLights}). */
    public static final DeferredHolder<MobEffect, MobEffect> SONG_SIGHT = EFFECTS.register("song_sight",
            () -> new MobEffect(MobEffectCategory.BENEFICIAL, 0xBFE8F2) {});

    public static final DeferredHolder<SoundEvent, SoundEvent> SONG = sound("song");
    public static final DeferredHolder<SoundEvent, SoundEvent> FREEDOM = sound("freedom");
    public static final DeferredHolder<SoundEvent, SoundEvent> MURMUR = sound("murmur");
    public static final DeferredHolder<SoundEvent, SoundEvent> HURT = sound("hurt");
    public static final DeferredHolder<SoundEvent, SoundEvent> RED_EYE = sound("red_eye");
    public static final DeferredHolder<SoundEvent, SoundEvent> ZAP = sound("zap");
    public static final DeferredHolder<SoundEvent, SoundEvent> DAMPER_OFF = sound("damper_off");
    public static final DeferredHolder<SoundEvent, SoundEvent> DAMPER_ON = sound("damper_on");

    public static final Supplier<StructureType<OodStructure>> STRUCTURE = STRUCTURES.register("ood",
            () -> () -> OodStructure.CODEC);
    public static final Supplier<StructurePieceType> PIECE = PIECES.register("ood",
            () -> (StructurePieceType.ContextlessType) OodStructure.Piece::new);

    public static final ResourceKey<DamageType> SHOCK = ResourceKey.create(Registries.DAMAGE_TYPE,
            TardisRB.id("ood_shock"));
    public static final ResourceKey<DamageType> PSYCHIC = ResourceKey.create(Registries.DAMAGE_TYPE,
            TardisRB.id("ood_psychic"));

    /** What a possessed Ood hunts, players aside. */
    public static final TagKey<EntityType<?>> PREY = TagKey.create(Registries.ENTITY_TYPE, TardisRB.id("ood_prey"));
    /** Monsters the song doesn't reach. */
    public static final TagKey<EntityType<?>> DEAF = TagKey.create(Registries.ENTITY_TYPE, TardisRB.id("ood_song_deaf"));
    /** Containers a working Ood uses. */
    public static final TagKey<Block> STORES = TagKey.create(Registries.BLOCK, TardisRB.id("ood_stores"));

    public static final ResourceLocation RACE = TardisRB.id("ood");

    private OodContent() {}

    private static DeferredHolder<SoundEvent, SoundEvent> sound(String name) {
        return SOUNDS.register(name, () -> SoundEvent.createVariableRangeEvent(
                ResourceLocation.fromNamespaceAndPath(ASSETS, name)));
    }

    private static CompoundTag eggData() {
        CompoundTag tag = new CompoundTag();
        tag.putString("id", TardisRB.id("ood").toString());
        tag.putString("Condition", Condition.CAPTIVE.getSerializedName());
        return tag;
    }

    public static void register(IEventBus modBus) {
        for (DeferredRegister<?> r : List.of(ENTITIES, BLOCKS, ITEMS, POIS, EFFECTS, SOUNDS, TABS, STRUCTURES, PIECES)) {
            r.register(modBus);
        }
        OodTask.register(modBus);
        OodNet.register(modBus);
        OodData.register();
        Communion.register();
        OodCommand.register();
        modBus.addListener((EntityAttributeCreationEvent e) -> e.put(OOD.get(), Ood.attributes().build()));
        modBus.addListener((RegisterSpawnPlacementsEvent e) -> e.register(OOD.get(), SpawnPlacementTypes.ON_GROUND,
                Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, Mob::checkMobSpawnRules,
                RegisterSpawnPlacementsEvent.Operation.REPLACE));
        // Ood settle where the owner is liked: none for someone they fear, twice as willingly with kin
        ColonistRaceProvider race = (level, owner, id) -> !id.equals(RACE) ? OptionalDouble.empty()
                : OptionalDouble.of(switch (OodData.tuning().regard().of(OodSong.score(level, owner))) {
                    case FEARED -> 0;
                    case STRANGER -> 0.25;
                    case FRIEND -> 1;
                    case KIN -> 2;
                });
        modBus.addListener((RegisterProvidersEvent e) -> e.colonistRace(race));
        NeoForge.EVENT_BUS.addListener(OodContent::psychic);
        NeoForge.EVENT_BUS.addListener((BlockEvent.BreakEvent e) -> {
            if (e.getState().is(BRAIN) && e.getLevel() instanceof ServerLevel level) {
                OodSong.grieve(level, e.getPos(), OodData.tuning().grief().brain());
                OodSong.tell(level, e.getPos(), e.getPlayer(), OodData.tuning().regard().brain());
            }
        });
    }

    /** Past its {@code psychic} level the field itself hurts people. Kin have learned to listen to it. */
    private static void psychic(PlayerTickEvent.Post event) {
        Player player = event.getEntity();
        if (player.tickCount % 40 != 0 || player.isCreative() || player.isSpectator()
                || !(player.level() instanceof ServerLevel level)) {
            return;
        }
        OodTuning.Field f = OodData.tuning().field();
        if (OodSong.pent(level, player.blockPosition()) >= f.psychic()
                && OodSong.standing(level, player) != Standing.KIN && !OodSong.damped(level, player.blockPosition())) {
            player.hurt(level.damageSources().source(PSYCHIC), f.psychicDamage());
            player.displayClientMessage(Component.translatable("ood.tardis_rb.psychic"), true);
        }
    }

    /** Grants one of the Ood advancements ({@code advancement/ood/<name>.json}). */
    static void award(ServerPlayer player, String name) {
        AdvancementHolder a = player.server.getAdvancements().get(TardisRB.id("ood/" + name));
        if (a != null) {
            for (String c : player.getAdvancements().getOrStartProgress(a).getRemainingCriteria()) {
                player.getAdvancements().award(a, c);
            }
        }
    }
}
