package com.porcupinestudios.stormlight.radiant;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.porcupinestudios.stormlight.SAContent;
import com.porcupinestudios.stormlight.StormlightArchive;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlotGroup;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.item.component.Tool;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.ItemAbilities;
import net.neoforged.neoforge.common.ItemAbility;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.item.ItemTossEvent;
import net.neoforged.neoforge.event.entity.living.LivingDropsEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * The Blade a bond gives. A living one comes to the hand at once and changes shape (sneak and use): sword, spear,
 * hammer, shield. A dead one, left by a betrayal, takes ten heartbeats, screams, and has one shape. Either is only ever
 * in its owner's keeping: dropped, left behind or called again, the old one fades. Numbers: {@code radiant/settings.json}.
 */
public final class Blade {
    static final List<String> SHAPES = List.of("sword", "spear", "hammer", "shield");

    /** Whose Blade it is, which calling of it, its shape, and whether its spren is dead. */
    public record Mark(UUID owner, int call, String shape, boolean dead) {
        static final Codec<Mark> CODEC = RecordCodecBuilder.create(i -> i.group(
                UUIDUtil.STRING_CODEC.fieldOf("owner").forGetter(Mark::owner),
                Codec.INT.fieldOf("call").forGetter(Mark::call),
                Codec.STRING.fieldOf("shape").forGetter(Mark::shape),
                Codec.BOOL.optionalFieldOf("dead", false).forGetter(Mark::dead)).apply(i, Mark::new));
        static final StreamCodec<io.netty.buffer.ByteBuf, Mark> STREAM_CODEC = StreamCodec.composite(
                UUIDUtil.STREAM_CODEC, Mark::owner, ByteBufCodecs.VAR_INT, Mark::call,
                ByteBufCodecs.STRING_UTF8, Mark::shape, ByteBufCodecs.BOOL, Mark::dead, Mark::new);
    }

    private static final DeferredRegister<DataComponentType<?>> COMPONENTS =
            DeferredRegister.create(Registries.DATA_COMPONENT_TYPE, StormlightArchive.MOD_ID);
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Mark>> MARK = COMPONENTS.register("blade",
            () -> DataComponentType.<Mark>builder().persistent(Mark.CODEC).networkSynchronized(Mark.STREAM_CODEC).build());
    public static final DeferredItem<BladeItem> ITEM = SAContent.ITEMS.register("oathblade",
            () -> new BladeItem(new Item.Properties().stacksTo(1).rarity(Rarity.EPIC).fireResistant()));

    /** Players calling a dead Blade: the tick it comes. */
    private static final Map<UUID, Integer> CALLING = new HashMap<>();

    private Blade() {}

    static void register(IEventBus modBus) {
        COMPONENTS.register(modBus);
        // cancelling a toss leaves the stack nowhere: a dropped Blade fades
        NeoForge.EVENT_BUS.addListener((ItemTossEvent e) -> {
            if (e.getEntity().getItem().is(ITEM.get())) {
                e.setCanceled(true);
            }
        });
        NeoForge.EVENT_BUS.addListener((LivingDropsEvent e) -> e.getDrops().removeIf(i -> i.getItem().is(ITEM.get())));
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedOutEvent e) -> CALLING.remove(e.getEntity().getUUID()));
        NeoForge.EVENT_BUS.addListener(Blade::tick);
    }

    /** Calls the Blade, or sends it away when it is out. {@code dead}: a dead one, though a living one would come. */
    static void call(ServerPlayer player, boolean dead) {
        if (dismiss(player) || CALLING.remove(player.getUUID()) != null) {
            return;
        }
        boolean living = Radiant.unlocked(player, "shardblade");
        boolean hasDead = !Radiant.data(player).broken.isEmpty();
        if (living && !(dead && hasDead)) {
            summon(player, false);
        } else if (hasDead) {
            CALLING.put(player.getUUID(), player.tickCount + RadiantDefs.settings().blade().deadTicks());
        }
    }

    private static void tick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        Integer comes = CALLING.get(player.getUUID());
        if (comes == null) {
            return;
        }
        int left = comes - player.tickCount;
        int beat = Math.max(1, RadiantDefs.settings().blade().deadTicks() / 10);
        if (!player.isAlive() || left > beat * 10) { // died, or the tick count started again
            CALLING.remove(player.getUUID());
        } else if (left <= 0) {
            CALLING.remove(player.getUUID());
            if (summon(player, true)) {
                player.playNotifySound(SoundEvents.GHAST_SCREAM, SoundSource.PLAYERS, 1, 0.6f);
            }
        } else if (left % beat == 0) {
            player.playNotifySound(SoundEvents.WARDEN_HEARTBEAT, SoundSource.PLAYERS, 1, 1);
        }
    }

    /** Puts the Blade in the player's hand, moving what they hold aside; false with no room. */
    static boolean summon(ServerPlayer player, boolean dead) {
        Inventory inv = player.getInventory();
        ItemStack held = player.getMainHandItem();
        if (!held.isEmpty()) {
            int free = inv.getFreeSlot();
            if (free < 0) {
                player.displayClientMessage(Component.translatable("radiant.stormlight_archive.no_room"), true);
                return false;
            }
            inv.setItem(free, held.copy());
        }
        RadiantData d = Radiant.data(player);
        ItemStack blade = new ItemStack(ITEM.get());
        shape(blade, new Mark(player.getUUID(), ++d.bladeCall, "sword", dead));
        player.setItemInHand(InteractionHand.MAIN_HAND, blade);
        if (!dead) {
            player.level().playSound(null, player.blockPosition(), SoundEvents.AMETHYST_BLOCK_RESONATE, SoundSource.PLAYERS, 1, 1.5f);
        }
        return true;
    }

    /** A dead Blade carried in the hand through Shadesmar takes its deadeye among its own, a second at a time. */
    static void second(ServerPlayer player) {
        Mark m = player.getMainHandItem().get(MARK.get());
        if (m == null || !m.dead() || !com.porcupinestudios.stormlight.world.Realms.isShadesmar(player.level())) {
            return;
        }
        RadiantData d = Radiant.data(player);
        if (d.total.merge("deadeye_walk_ticks", 20, Integer::sum) >= RadiantDefs.settings().deed().walkHomeTicks()) {
            d.total.remove("deadeye_walk_ticks");
            Deeds.done(player, "walked_deadeye_home", UUID.randomUUID());
        }
    }

    /** Sends the Blade away; whether it was out. */
    static boolean dismiss(ServerPlayer player) {
        return player.getInventory().clearOrCountMatchingItems(s -> s.is(ITEM.get()), -1,
                player.inventoryMenu.getCraftSlots()) > 0;
    }

    /** Whether a Blade is still the one its owner called, and the bond still gives it. */
    static boolean real(ServerPlayer holder, ItemStack stack) {
        Mark m = stack.get(MARK.get());
        RadiantData d = Radiant.data(holder);
        return m != null && m.owner().equals(holder.getUUID()) && m.call() == d.bladeCall
                && (m.dead() ? !d.broken.isEmpty() : Radiant.unlocked(holder, "shardblade"));
    }

    /** Gives a Blade a shape: its blows, reach and what it cuts. */
    static void shape(ItemStack stack, Mark mark) {
        var blades = RadiantDefs.settings().blade();
        RadiantSettings.Shape s = mark.dead() ? blades.dead() : blades.shape(mark.shape());
        stack.set(MARK.get(), mark);
        stack.set(DataComponents.ATTRIBUTE_MODIFIERS, ItemAttributeModifiers.builder()
                .add(Attributes.ATTACK_DAMAGE, new AttributeModifier(Item.BASE_ATTACK_DAMAGE_ID, s.damage() - 1,
                        AttributeModifier.Operation.ADD_VALUE), EquipmentSlotGroup.MAINHAND)
                .add(Attributes.ATTACK_SPEED, new AttributeModifier(Item.BASE_ATTACK_SPEED_ID, s.speed() - 4,
                        AttributeModifier.Operation.ADD_VALUE), EquipmentSlotGroup.MAINHAND)
                .add(Attributes.ENTITY_INTERACTION_RANGE, new AttributeModifier(StormlightArchive.id("blade_reach"), s.reach(),
                        AttributeModifier.Operation.ADD_VALUE), EquipmentSlotGroup.MAINHAND)
                .build());
        stack.set(DataComponents.TOOL, new Tool(mark.shape().equals("hammer")
                ? List.of(Tool.Rule.minesAndDrops(BlockTags.MINEABLE_WITH_PICKAXE, 12)) : List.of(), 1.5f, 0));
    }

    /** The item itself. */
    public static final class BladeItem extends Item {
        BladeItem(Properties properties) {
            super(properties);
        }

        private static String shapeOf(ItemStack stack) {
            Mark m = stack.get(MARK.get());
            return m == null ? "sword" : m.shape();
        }

        @Override
        public Component getName(ItemStack stack) {
            Mark m = stack.get(MARK.get());
            return Component.translatable("item.stormlight_archive.oathblade." + (m != null && m.dead() ? "dead" : shapeOf(stack)));
        }

        @Override
        public void inventoryTick(ItemStack stack, Level level, Entity holder, int slot, boolean selected) {
            if (holder instanceof ServerPlayer p && !real(p, stack)) {
                stack.setCount(0);
            }
        }

        @Override
        public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
            ItemStack stack = player.getItemInHand(hand);
            Mark m = stack.get(MARK.get());
            if (m == null || m.dead()) {
                return InteractionResultHolder.pass(stack);
            }
            if (player.isShiftKeyDown()) {
                if (!level.isClientSide) {
                    String next = SHAPES.get((SHAPES.indexOf(m.shape()) + 1) % SHAPES.size());
                    shape(stack, new Mark(m.owner(), m.call(), next, false));
                    level.playSound(null, player.blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 1, 1.2f);
                }
                return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
            }
            if (m.shape().equals("shield")) {
                player.startUsingItem(hand);
                return InteractionResultHolder.consume(stack);
            }
            return InteractionResultHolder.pass(stack);
        }

        @Override
        public UseAnim getUseAnimation(ItemStack stack) {
            return shapeOf(stack).equals("shield") ? UseAnim.BLOCK : UseAnim.NONE;
        }

        @Override
        public int getUseDuration(ItemStack stack, LivingEntity entity) {
            return shapeOf(stack).equals("shield") ? 72000 : 0;
        }

        @Override
        public boolean canPerformAction(ItemStack stack, ItemAbility ability) {
            return switch (shapeOf(stack)) {
                case "shield" -> ItemAbilities.DEFAULT_SHIELD_ACTIONS.contains(ability);
                case "sword" -> ItemAbilities.DEFAULT_SWORD_ACTIONS.contains(ability);
                default -> false;
            };
        }

        @Override
        public boolean canFitInsideContainerItems() {
            return false;
        }

        @Override
        public boolean isEnchantable(ItemStack stack) {
            return false;
        }
    }
}
