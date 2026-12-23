package com.porcupinestudios.tardisrb.creature.teselecta;

import com.porcupinestudios.ringbearer.api.data.MergedJsonLoader;
import com.porcupinestudios.tardisrb.TardisRB;
import java.util.List;
import java.util.function.Supplier;
import javax.annotation.Nullable;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.TagKey;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.DeferredSpawnEggItem;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.AddReloadListenerEvent;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.living.LivingChangeTargetEvent;
import net.neoforged.neoforge.event.entity.living.LivingDropsEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;
import qouteall.imm_ptl.core.portal.Portal;

/** The Teselecta's registrations and events: the one class the mod's start-up calls (docs/plans/teselecta.md). */
public final class TeselectaContent {
    private static final DeferredRegister<EntityType<?>> ENTITIES =
            DeferredRegister.create(Registries.ENTITY_TYPE, TardisRB.MOD_ID);
    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(TardisRB.MOD_ID);
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(TardisRB.MOD_ID);
    private static final DeferredRegister<CreativeModeTab> TABS =
            DeferredRegister.create(Registries.CREATIVE_MODE_TAB, TardisRB.MOD_ID);

    public static final DeferredHolder<EntityType<?>, EntityType<Teselecta>> TESELECTA = ENTITIES.register("teselecta",
            () -> EntityType.Builder.of(Teselecta::new, MobCategory.MISC).sized(0.7F, 1.95F).eyeHeight(1.7F)
                    .clientTrackingRange(10).fireImmune().build("teselecta"));
    public static final DeferredHolder<EntityType<?>, EntityType<Antibody>> ANTIBODY = ENTITIES.register(
            "teselecta_antibody", () -> EntityType.Builder.of(Antibody::new, MobCategory.MISC).sized(0.7F, 1.1F)
                    .eyeHeight(0.75F).clientTrackingRange(8).fireImmune().build("teselecta_antibody"));
    public static final DeferredHolder<EntityType<?>, EntityType<JusticeOfficer>> OFFICER = ENTITIES.register(
            "justice_officer", () -> EntityType.Builder.of(JusticeOfficer::new, MobCategory.MISC).sized(0.6F, 1.8F)
                    .eyeHeight(1.62F).clientTrackingRange(8).build("justice_officer"));

    public static final DeferredHolder<EntityType<?>, EntityType<TractorBeam>> TRACTOR = ENTITIES.register(
            "teselecta_tractor_beam", () -> EntityType.Builder.<TractorBeam>of(TractorBeam::new, MobCategory.MISC)
                    .sized(0.2F, 0.2F).clientTrackingRange(8).updateInterval(Integer.MAX_VALUE).noSave().noSummon()
                    .fireImmune().build("teselecta_tractor_beam"));

    public static final TagKey<EntityType<?>> NOT_MINIATURISED =
            TagKey.create(Registries.ENTITY_TYPE, TardisRB.id("not_miniaturised"));

    /** Who can be hired for a player's own crew: a wristband, used on them aboard. */
    public static final TagKey<EntityType<?>> RECRUITS =
            TagKey.create(Registries.ENTITY_TYPE, TardisRB.id("teselecta_recruits"));
    /** What her crew walk round rather than climb on. */
    static final TagKey<Block> FURNITURE = TagKey.create(Registries.BLOCK, TardisRB.id("teselecta_furniture"));

    public static final ResourceKey<DamageType> HELL =
            ResourceKey.create(Registries.DAMAGE_TYPE, TardisRB.id("teselecta_hell"));
    public static final ResourceKey<DamageType> ANTIBODY_BEAM =
            ResourceKey.create(Registries.DAMAGE_TYPE, TardisRB.id("teselecta_antibody"));

    // ---- the inside: like the TARDIS's rooms, nobody takes it apart
    private static BlockBehaviour.Properties hull(int light) {
        return BlockBehaviour.Properties.of().mapColor(MapColor.METAL).strength(-1.0F, 3600000.0F).noLootTable()
                .pushReaction(PushReaction.BLOCK).sound(SoundType.COPPER).lightLevel(s -> light);
    }

    public static final DeferredBlock<Block> PLATE = BLOCKS.registerSimpleBlock("teselecta_plate", hull(0));
    public static final DeferredBlock<Block> PLATE_DARK = BLOCKS.registerSimpleBlock("teselecta_plate_dark", hull(0));
    public static final DeferredBlock<Block> FLOOR = BLOCKS.registerSimpleBlock("teselecta_floor", hull(0));
    public static final DeferredBlock<Block> LIGHT = BLOCKS.registerSimpleBlock("teselecta_light", hull(15));
    public static final DeferredBlock<Block> EYE_GLASS = BLOCKS.registerSimpleBlock("teselecta_eye_glass", hull(4));

    public static final DeferredBlock<StationBlock> HELM = station("teselecta_helm",
            Shapes.or(Block.box(2, 0, 2, 14, 9, 14), Block.box(2, 9, 2, 14, 16, 5)), 0, StationBlock::helm);
    public static final DeferredBlock<StationBlock> WARDROBE = station("teselecta_wardrobe", Shapes.block(), 7,
            StationBlock::wardrobe);
    public static final DeferredBlock<StationBlock> RECORDS = station("teselecta_records",
            Block.box(0, 0, 0, 16, 15, 16), 7, StationBlock::records);
    public static final DeferredBlock<StationBlock> SECURITY = station("teselecta_security",
            Block.box(0, 0, 0, 16, 15, 16), 7, StationBlock::security);
    public static final DeferredBlock<StationBlock> REACTOR = station("teselecta_reactor", Shapes.block(), 13,
            StationBlock::reactor);
    public static final DeferredBlock<StationBlock> RECEIVER = station("teselecta_receiver",
            Block.box(0, 0, 0, 16, 2, 16), 10, StationBlock::receiver);

    /** The upper half of the tall ones; only ever placed with the ship. */
    public static final DeferredBlock<StationTop> STATION_TOP = BLOCKS.register("teselecta_station_top",
            () -> new StationTop(hull(0).noOcclusion().noCollission()));

    /** The panels the machine is worked from: a part of the body each, and its systems. */
    public static final List<DeferredBlock<PanelBlock>> PANELS = List.of(panel("legs"), panel("neck"), panel("hands"),
            panel("systems"));

    private static DeferredBlock<PanelBlock> panel(String name) {
        return BLOCKS.register("teselecta_" + name, () -> new PanelBlock(hull(6).noOcclusion(), name));
    }

    /** A desk with nothing of its own to do: it reads out how the ship and her crew stand. */
    public static final DeferredBlock<StationBlock> DESK = station("teselecta_desk", Block.box(0, 0, 0, 16, 15, 16), 5,
            StationBlock::desk);

    private static DeferredBlock<StationBlock> station(String name, VoxelShape shape, int light,
            StationBlock.Station use) {
        return BLOCKS.register(name, () -> new StationBlock(hull(light).noOcclusion(), shape, use));
    }

    public static final DeferredItem<Item> TILE = ITEMS.registerSimpleItem("teselecta_tile");
    public static final DeferredItem<Item> WRISTBAND = ITEMS.registerSimpleItem("teselecta_wristband",
            new Item.Properties().stacksTo(1).rarity(Rarity.UNCOMMON));
    public static final DeferredItem<CoreItem> CORE = ITEMS.registerItem("teselecta_core", CoreItem::new,
            new Item.Properties().stacksTo(1).rarity(Rarity.EPIC).fireResistant());
    private static final List<Supplier<? extends Item>> TAB_ITEMS = new java.util.ArrayList<>(
            List.of(CORE, WRISTBAND, TILE));

    static {
        TAB_ITEMS.add(ITEMS.register("teselecta_antibody_spawn_egg", () -> new DeferredSpawnEggItem(ANTIBODY, 0xB9C2C6,
                0x37D8C8, new Item.Properties())));
        TAB_ITEMS.add(ITEMS.register("justice_officer_spawn_egg", () -> new DeferredSpawnEggItem(OFFICER, 0x2B2F3A,
                0x9BE7C4, new Item.Properties())));
        for (DeferredBlock<? extends Block> b : List.of(PLATE, PLATE_DARK, FLOOR, LIGHT, EYE_GLASS, HELM, WARDROBE,
                RECORDS, SECURITY, REACTOR, RECEIVER, DESK)) {
            TAB_ITEMS.add(ITEMS.registerSimpleBlockItem(b));
        }
        PANELS.forEach(b -> TAB_ITEMS.add(ITEMS.registerSimpleBlockItem(b)));
        TABS.register("teselecta", () -> CreativeModeTab.builder()
                .title(Component.translatable("itemGroup.tardis_rb.teselecta"))
                .icon(() -> new ItemStack(CORE.get()))
                .displayItems((p, out) -> TAB_ITEMS.forEach(i -> out.accept(i.get()))).build());
    }

    private TeselectaContent() {}

    public static void register(IEventBus modBus) {
        ENTITIES.register(modBus);
        BLOCKS.register(modBus);
        ITEMS.register(modBus);
        TABS.register(modBus);
        TeselectaNet.register(modBus);
        TeselectaSounds.register(modBus);
        modBus.addListener((EntityAttributeCreationEvent e) -> {
            e.put(TESELECTA.get(), Teselecta.attributes().build());
            e.put(ANTIBODY.get(), Antibody.attributes().build());
            e.put(OFFICER.get(), JusticeOfficer.attributes().build());
        });
        if (net.neoforged.neoforge.gametest.GameTestHooks.isGametestEnabled()) {
            modBus.addListener((com.porcupinestudios.ringbearer.api.provider.RegisterProvidersEvent e) ->
                    e.people(new TestPeople()));
        }
        com.porcupinestudios.ringbearer.api.people.People.addHolder((server, id) -> Fleet.get(server).holds(id));
        IEventBus game = NeoForge.EVENT_BUS;
        game.addListener((AddReloadListenerEvent e) -> {
            e.addListener(new MergedJsonLoader("tardis/teselecta", "tuning", TeselectaTuning::set));
            e.addListener(Justice.CRIMES);
        });
        // a client works out sizes, times and gauges from the same numbers
        game.addListener((net.neoforged.neoforge.event.OnDatapackSyncEvent e) -> e.getRelevantPlayers()
                .forEach(TeselectaNet::sendTuning));
        game.addListener((RegisterCommandsEvent e) -> TeselectaCommand.register(e.getDispatcher()));
        game.addListener((ServerTickEvent.Post e) -> {
            Fleet.tick(e.getServer());
            Justice.tick(e.getServer());
        });
        game.addListener((net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerLoggedOutEvent e) -> {
            Conn.forget(e.getEntity().getUUID());
            TractorBeam.abort(e.getEntity());
        });
        game.addListener((net.neoforged.neoforge.event.entity.EntityMountEvent e) -> {
            if (e.isDismounting() && !e.getLevel().isClientSide && e.getEntityBeingMounted() instanceof TractorBeam b
                    && b.holds() && e.getEntityMounting().isAlive()) {
                e.setCanceled(true);
            }
        });
        game.addListener((ServerStoppedEvent e) -> Fleet.forgetRun());
        game.addListener(Justice::onDeath);
        game.addListener(TeselectaContent::onDamage);
        game.addListener(TeselectaContent::onTarget);
        game.addListener(TeselectaContent::onDrops);
        game.addListener(TeselectaContent::onJoin);
        game.addListener(TeselectaContent::onHire);
    }

    /** The beam's harm: from the machine, by whoever flies it. */
    static DamageSource hell(Level level, Teselecta machine, @Nullable Entity pilot) {
        return new DamageSource(level.registryAccess().registryOrThrow(Registries.DAMAGE_TYPE)
                .getHolderOrThrow(HELL), machine, pilot == null ? machine : pilot);
    }

    static DamageSource antibody(Level level, Antibody by) {
        return new DamageSource(level.registryAccess().registryOrThrow(Registries.DAMAGE_TYPE)
                .getHolderOrThrow(ANTIBODY_BEAM), by);
    }

    /** Whoever is at the controls is inside the hull: a blow at them lands on it. */
    private static void onDamage(LivingIncomingDamageEvent e) {
        if (TractorBeam.on(e.getEntity()) != null
                && !e.getSource().is(net.minecraft.tags.DamageTypeTags.BYPASSES_INVULNERABILITY)) {
            e.setCanceled(true); // neither here nor there
            return;
        }
        if (!(e.getEntity().getVehicle() instanceof Teselecta m) || m.offline()
                || e.getSource().is(net.minecraft.tags.DamageTypeTags.BYPASSES_INVULNERABILITY)) {
            return;
        }
        e.setCanceled(true);
        if (e.getSource().getEntity() != null) {
            m.hurt(e.getSource(), e.getAmount());
        }
    }

    /** Nobody can see a pilot. */
    private static void onTarget(LivingChangeTargetEvent e) {
        if (e.getNewAboutToBeSetTarget() instanceof Player p && p.getVehicle() instanceof Teselecta) {
            e.setCanceled(true);
        }
    }

    private static void onDrops(LivingDropsEvent e) {
        if (e.getEntity() instanceof Player p && !p.level().isClientSide
                && p.level().dimension().equals(Fleet.DIMENSION) && Fleet.dropOutside(p, e.getDrops())) {
            e.setCanceled(true);
        }
    }

    /** A wristband held out to somebody: aboard, or outside within reach of a ship of the player's. */
    private static void onHire(net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.EntityInteract e) {
        if (!e.getItemStack().is(WRISTBAND.get()) || !(e.getTarget() instanceof Mob mob)
                || mob instanceof JusticeOfficer || !(e.getEntity() instanceof ServerPlayer p) || !Fleet.hireable(mob)) {
            return;
        }
        boolean aboard = e.getLevel().dimension().equals(Fleet.DIMENSION);
        java.util.Optional<Fleet.Vessel> ship = aboard ? Fleet.at(e.getLevel(), mob.blockPosition())
                : mob.level().getEntitiesOfClass(Teselecta.class,
                        mob.getBoundingBox().inflate(TeselectaTuning.get().crew().hireRange()),
                        m -> !m.offline() && m.vessel().allows(p.getUUID())).stream()
                        .min(java.util.Comparator.comparingDouble(mob::distanceToSqr)).map(Teselecta::vessel);
        if (!aboard && ship.isEmpty()) {
            return; // nothing to do with a ship
        }
        e.setCanceled(true);
        e.setCancellationResult(net.minecraft.world.InteractionResult.SUCCESS);
        ship.filter(v -> v.allows(p.getUUID()) && v.captain() != null).ifPresentOrElse(
                v -> hire(p, v, mob, e.getItemStack()),
                () -> p.displayClientMessage(Component.translatable("teselecta.not_yours"), true));
    }

    static void hire(ServerPlayer p, Fleet.Vessel v, Mob mob, ItemStack band) {
        if (!Fleet.follows(com.porcupinestudios.ringbearer.api.people.People.of(mob), p)) {
            p.displayClientMessage(Component.translatable("teselecta.not_your_people", mob.getDisplayName()), true);
            return;
        }
        String post = Fleet.freePost(v).map(TeselectaTuning.Post::id).orElse(null);
        if (post == null || mob.isBaby() || TractorBeam.on(mob) != null) {
            p.displayClientMessage(Component.translatable("teselecta.no_post"), true);
            return;
        }
        Fleet fleet = Fleet.get(p.server);
        Teselecta ship = mob.level().dimension().equals(Fleet.DIMENSION) ? null : v.machine(p.server).orElse(null);
        if (ship == null ? fleet.hire(v, mob) == null : !TractorBeam.in(ship, mob, 1, () -> fleet.hire(v, mob))) {
            p.displayClientMessage(Component.translatable("teselecta.no_post"), true);
            return;
        }
        band.consume(1, p);
        p.displayClientMessage(Component.translatable("teselecta.hired",
                Component.translatable("teselecta.post." + post)), true);
    }

    private static void onJoin(EntityJoinLevelEvent e) {
        if (e.getLevel().isClientSide()) {
            return;
        }
        if (e.getEntity() instanceof Teselecta m) {
            m.tune();
        } else if (e.loadedFromDisk() && e.getEntity() instanceof JusticeOfficer o
                && e.getLevel().dimension().equals(Fleet.DIMENSION)
                && Fleet.at(e.getLevel(), o.blockPosition()).map(v -> v.postOf(o.getUUID()) == null
                        && !v.captives().containsKey(o.getUUID())).orElse(true)) {
            e.setCanceled(true); // sent home, or left from the plot's last machine, while the inside wasn't loaded
        } else if (e.loadedFromDisk() && e.getEntity() instanceof Portal p && EyeWindows.TAG.equals(p.portalTag)
                && !EyeWindows.ours(p)) {
            e.setCanceled(true); // from before a restart
        }
    }
}
