package com.porcupinestudios.ringrealms;

import com.porcupinestudios.ringrealms.body.ColonistEntity;
import com.porcupinestudios.ringrealms.command.RRCommand;
import com.porcupinestudios.ringrealms.net.RRNet;
import com.porcupinestudios.ringrealms.sim.ColonyTicker;
import com.porcupinestudios.ringrealms.sim.Founding;
import com.porcupinestudios.ringrealms.state.Colonies;
import com.porcupinestudios.ringrealms.world.MarkerBlock;
import com.porcupinestudios.ringrealms.world.TownHallBlock;
import java.util.function.Supplier;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Blocks, items, the colonist entity, the creative tab, and the game event hooks. */
public final class RRContent {
    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(RingRealms.MOD_ID);
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(RingRealms.MOD_ID);
    private static final DeferredRegister<EntityType<?>> ENTITIES =
            DeferredRegister.create(Registries.ENTITY_TYPE, RingRealms.MOD_ID);
    private static final DeferredRegister<CreativeModeTab> TABS =
            DeferredRegister.create(Registries.CREATIVE_MODE_TAB, RingRealms.MOD_ID);

    public static final DeferredBlock<TownHallBlock> TOWN_HALL = BLOCKS.register("town_hall",
            () -> new TownHallBlock(BlockBehaviour.Properties.of().mapColor(MapColor.WOOD).strength(3f, 1200f)
                    .sound(SoundType.WOOD)));
    public static final DeferredBlock<MarkerBlock> ROOM_MARKER = BLOCKS.register("room_marker",
            () -> new MarkerBlock(BlockBehaviour.Properties.of().mapColor(MapColor.WOOD).strength(0.5f)
                    .sound(SoundType.WOOD).noOcclusion(), true));
    public static final DeferredBlock<MarkerBlock> SITE_MARKER = BLOCKS.register("site_marker",
            () -> new MarkerBlock(BlockBehaviour.Properties.of().mapColor(MapColor.WOOD).strength(0.5f)
                    .sound(SoundType.WOOD).noOcclusion(), false));
    public static final DeferredBlock<com.porcupinestudios.ringrealms.world.MachinePostBlock> MACHINE_POST =
            BLOCKS.register("machine_post", () -> new com.porcupinestudios.ringrealms.world.MachinePostBlock(
                    BlockBehaviour.Properties.of().mapColor(MapColor.METAL).strength(2f).sound(SoundType.COPPER)));
    public static final Supplier<BlockItem> MACHINE_POST_ITEM = ITEMS.registerSimpleBlockItem(MACHINE_POST);
    public static final Supplier<net.minecraft.world.item.Item> MACHINE_OIL = ITEMS.registerSimpleItem("machine_oil");
    public static final Supplier<BlockItem> TOWN_HALL_ITEM = ITEMS.registerSimpleBlockItem(TOWN_HALL);
    public static final Supplier<BlockItem> ROOM_MARKER_ITEM = ITEMS.registerSimpleBlockItem(ROOM_MARKER);
    public static final Supplier<BlockItem> SITE_MARKER_ITEM = ITEMS.registerSimpleBlockItem(SITE_MARKER);

    public static final Supplier<EntityType<ColonistEntity>> COLONIST = ENTITIES.register("colonist",
            () -> EntityType.Builder.<ColonistEntity>of(ColonistEntity::new, MobCategory.MISC).sized(0.6f, 1.8f)
                    .clientTrackingRange(10).build("ringrealms:colonist"));

    public static final Supplier<CreativeModeTab> TAB = TABS.register("ringrealms", () -> CreativeModeTab.builder()
            .title(Component.translatable("itemGroup.ringrealms"))
            .icon(() -> new ItemStack(TOWN_HALL_ITEM.get()))
            .displayItems((params, out) -> {
                out.accept(TOWN_HALL_ITEM.get());
                out.accept(ROOM_MARKER_ITEM.get());
                out.accept(SITE_MARKER_ITEM.get());
                out.accept(MACHINE_POST_ITEM.get());
                out.accept(MACHINE_OIL.get());
            }).build());

    private RRContent() {}

    public static void register(IEventBus modBus) {
        BLOCKS.register(modBus);
        ITEMS.register(modBus);
        ENTITIES.register(modBus);
        TABS.register(modBus);
        modBus.addListener((EntityAttributeCreationEvent e) -> e.put(COLONIST.get(), ColonistEntity.attributes().build()));
        RRNet.register(modBus);
        com.porcupinestudios.ringrealms.sim.ColonyConditions.register(modBus);
        com.porcupinestudios.ringrealms.sim.CreateCompat.register(modBus);
        ColonyTicker.register();
        RRCommand.register();
        NeoForge.EVENT_BUS.addListener(RRContent::onBreak);
    }

    /** Only a colony's owner (or an operator) breaks its Town Hall, and that ends the colony. */
    private static void onBreak(BlockEvent.BreakEvent e) {
        if (!(e.getLevel() instanceof ServerLevel level) || !e.getState().is(TOWN_HALL.get())) {
            return;
        }
        Colonies.get(level.getServer()).atHall(level.dimension(), e.getPos()).ifPresent(c -> {
            if (!c.charter.owner().equals(e.getPlayer().getUUID()) && !e.getPlayer().hasPermissions(2)) {
                e.setCanceled(true);
                e.getPlayer().displayClientMessage(Component.translatable("ringrealms.hall.not_yours"), true);
                return;
            }
            Founding.disband(level, c);
            e.getPlayer().displayClientMessage(Component.translatable("ringrealms.hall.disbanded", c.name), true);
        });
    }
}
