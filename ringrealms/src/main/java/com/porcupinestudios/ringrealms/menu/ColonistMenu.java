package com.porcupinestudios.ringrealms.menu;

import com.mojang.datafixers.util.Pair;
import com.porcupinestudios.ringrealms.RingRealms;
import com.porcupinestudios.ringrealms.body.ColonistEntity;
import com.porcupinestudios.ringrealms.net.ColonistView;
import com.porcupinestudios.ringrealms.net.RRNet;
import com.porcupinestudios.ringrealms.state.Colonies;
import com.porcupinestudios.ringrealms.state.Colonist;
import com.porcupinestudios.ringrealms.state.Colony;
import java.util.List;
import java.util.function.Supplier;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.extensions.IMenuTypeExtension;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * A colonist's screen (shift-right-click a colonist): their overview, needs, skills and social standing come as a
 * {@link ColonistView}, refreshed every second while open; the Inventory tab is real slots over the colonist's
 * saved inventory. Armour and the off hand are worn by the body, a tool in the tool hand is the one they work with,
 * and food in the pack is eaten before the stores'. Only the colony's owner (or an operator) may move items.
 */
public class ColonistMenu extends AbstractContainerMenu {
    private static final DeferredRegister<MenuType<?>> MENUS = DeferredRegister.create(Registries.MENU,
            RingRealms.MOD_ID);
    public static final Supplier<MenuType<ColonistMenu>> TYPE = MENUS.register("colonist",
            () -> IMenuTypeExtension.create(ColonistMenu::new));

    /** Where the slots are on the screen (left edge of the panel = 0). */
    public static final int WIDTH = 256;
    public static final int HEIGHT = 222;
    public static final int ARMOR_X = 8;
    public static final int GEAR_Y = 18;
    public static final int HANDS_X = 92;
    public static final int PACK_Y = 104;
    public static final int PLAYER_X = (WIDTH - 162) / 2 + 1;
    public static final int PLAYER_Y = 140;
    public static final int PACK_X = PLAYER_X;

    private static final EquipmentSlot[] ARMOR = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS,
            EquipmentSlot.FEET};
    private static final ResourceLocation[] EMPTY_ARMOR = {InventoryMenu.EMPTY_ARMOR_SLOT_HELMET,
            InventoryMenu.EMPTY_ARMOR_SLOT_CHESTPLATE, InventoryMenu.EMPTY_ARMOR_SLOT_LEGGINGS,
            InventoryMenu.EMPTY_ARMOR_SLOT_BOOTS};

    public static void register(IEventBus modBus) {
        MENUS.register(modBus);
    }

    public final int entityId;
    public final boolean canEdit;
    /** The data tabs' contents; replaced while the screen is open. */
    public ColonistView view;
    /** Client only: whether the slots are on screen (the Inventory tab). */
    public boolean showSlots = true;
    private final Container gear;
    private final Player player;
    // server side
    private ColonistEntity body;
    private Colony colony;
    private Colonist colonist;
    private int ticks;

    /** The client's copy, from what the server sent on opening. */
    public ColonistMenu(int id, Inventory inv, RegistryFriendlyByteBuf buf) {
        this(id, inv, buf.readVarInt(), buf.readBoolean(), ColonistView.STREAM_CODEC.decode(buf),
                new SimpleContainer(Colonist.INVENTORY_SIZE));
    }

    private ColonistMenu(int id, Inventory inv, int entityId, boolean canEdit, ColonistView view, Container gear) {
        super(TYPE.get(), id);
        this.entityId = entityId;
        this.canEdit = canEdit;
        this.view = view;
        this.gear = gear;
        this.player = inv.player;
        for (int i = 0; i < 4; i++) {
            int a = i;
            addSlot(new GearSlot(gear, Colonist.HEAD + i, ARMOR_X, GEAR_Y + i * 18) {
                @Override
                public boolean mayPlace(ItemStack stack) {
                    return super.mayPlace(stack) && player.getEquipmentSlotForItem(stack) == ARMOR[a];
                }

                @Override
                public int getMaxStackSize() {
                    return 1;
                }

                @Override
                public Pair<ResourceLocation, ResourceLocation> getNoItemIcon() {
                    return Pair.of(InventoryMenu.BLOCK_ATLAS, EMPTY_ARMOR[a]);
                }
            });
        }
        addSlot(new GearSlot(gear, Colonist.MAIN_HAND, HANDS_X, GEAR_Y));
        addSlot(new GearSlot(gear, Colonist.OFF_HAND, HANDS_X, GEAR_Y + 18) {
            @Override
            public Pair<ResourceLocation, ResourceLocation> getNoItemIcon() {
                return Pair.of(InventoryMenu.BLOCK_ATLAS, InventoryMenu.EMPTY_ARMOR_SLOT_SHIELD);
            }
        });
        for (int i = 0; i < Colonist.PACK_SIZE; i++) {
            addSlot(new GearSlot(gear, Colonist.PACK + i, PACK_X + i * 18, PACK_Y));
        }
        for (int r = 0; r < 3; r++) {
            for (int col = 0; col < 9; col++) {
                addSlot(new ShownSlot(inv, col + r * 9 + 9, PLAYER_X + col * 18, PLAYER_Y + r * 18));
            }
        }
        for (int col = 0; col < 9; col++) {
            addSlot(new ShownSlot(inv, col, PLAYER_X + col * 18, PLAYER_Y + 58));
        }
    }

    /** Opens the colonist's screen for a player standing by their body. */
    public static void open(ServerPlayer p, ColonistEntity body) {
        Colony colony = body.colony().orElse(null);
        Colonist c = body.colonist().orElse(null);
        if (colony == null || c == null) {
            return;
        }
        boolean edit = RRNet.mayManage(p, colony);
        ColonistView v = ColonistView.of((ServerLevel) body.level(), colony, c);
        p.openMenu(new SimpleMenuProvider((id, inv, pl) -> server(id, p, body, colony, c, edit, v),
                Component.literal(c.name())), buf -> {
                    buf.writeVarInt(body.getId());
                    buf.writeBoolean(edit);
                    ColonistView.STREAM_CODEC.encode(buf, v);
                });
    }

    /** The server's side of the screen for {@code p} (what {@link #open} opens; tests use it directly). */
    public static ColonistMenu server(int id, ServerPlayer p, ColonistEntity body) {
        Colony colony = body.colony().orElseThrow();
        Colonist c = body.colonist().orElseThrow();
        return server(id, p, body, colony, c, RRNet.mayManage(p, colony),
                ColonistView.of((ServerLevel) body.level(), colony, c));
    }

    private static ColonistMenu server(int id, ServerPlayer p, ColonistEntity body, Colony colony, Colonist c,
            boolean edit, ColonistView v) {
        ColonistMenu m = new ColonistMenu(id, p.getInventory(), body.getId(), edit, v, new Gear(colony, c, body, p));
        m.body = body;
        m.colony = colony;
        m.colonist = c;
        return m;
    }

    @Override
    public void broadcastChanges() {
        super.broadcastChanges();
        if (colony != null && player instanceof ServerPlayer sp && ++ticks % 20 == 0) {
            view = ColonistView.of(sp.serverLevel(), colony, colonist);
            PacketDistributor.sendToPlayer(sp, new RRNet.ColonistViewPayload(containerId, view));
        }
    }

    @Override
    public boolean stillValid(Player p) {
        if (body == null) {
            return true; // the client's copy: the server decides
        }
        return colonist.alive && body.isAlive() && p.distanceToSqr(body) < 64;
    }

    @Override
    public ItemStack quickMoveStack(Player p, int index) {
        Slot slot = slots.get(index);
        if (!canEdit || !slot.hasItem()) {
            return ItemStack.EMPTY;
        }
        ItemStack stack = slot.getItem();
        ItemStack copy = stack.copy();
        int gearEnd = Colonist.INVENTORY_SIZE;
        if (index < gearEnd) {
            if (!moveItemStackTo(stack, gearEnd, slots.size(), true)) {
                return ItemStack.EMPTY;
            }
        } else {
            // armour to its place, then the pack
            boolean moved = false;
            for (int i = 0; i < 4 && !moved; i++) {
                if (slots.get(i).mayPlace(stack) && !slots.get(i).hasItem()) {
                    moved = moveItemStackTo(stack, i, i + 1, false);
                }
            }
            if (!moved && !moveItemStackTo(stack, Colonist.PACK, gearEnd, false)) {
                return ItemStack.EMPTY;
            }
        }
        if (stack.isEmpty()) {
            slot.setByPlayer(ItemStack.EMPTY);
        } else {
            slot.setChanged();
        }
        return copy;
    }

    /** One of the colonist's slots: only the owner moves items, and only while shown. */
    private class GearSlot extends Slot {
        GearSlot(Container c, int i, int x, int y) {
            super(c, i, x, y);
        }

        @Override
        public boolean mayPlace(ItemStack stack) {
            return canEdit;
        }

        @Override
        public boolean mayPickup(Player p) {
            return canEdit;
        }

        @Override
        public boolean isActive() {
            return showSlots;
        }
    }

    private class ShownSlot extends Slot {
        ShownSlot(Container c, int i, int x, int y) {
            super(c, i, x, y);
        }

        @Override
        public boolean isActive() {
            return showSlots;
        }
    }

    /** The colonist's saved inventory as a container: changes are saved and worn at once. */
    private record Gear(Colony colony, Colonist c, ColonistEntity body, ServerPlayer p) implements Container {
        private List<ItemStack> items() {
            return c.inventory;
        }

        @Override
        public int getContainerSize() {
            return Colonist.INVENTORY_SIZE;
        }

        @Override
        public boolean isEmpty() {
            return items().stream().allMatch(ItemStack::isEmpty);
        }

        @Override
        public ItemStack getItem(int slot) {
            return items().get(slot);
        }

        @Override
        public ItemStack removeItem(int slot, int amount) {
            ItemStack out = ContainerHelper.removeItem(items(), slot, amount);
            setChanged();
            return out;
        }

        @Override
        public ItemStack removeItemNoUpdate(int slot) {
            return ContainerHelper.takeItem(items(), slot);
        }

        @Override
        public void setItem(int slot, ItemStack stack) {
            items().set(slot, stack);
            setChanged();
        }

        @Override
        public void setChanged() {
            Colonies.get(p.getServer()).setDirty();
            body.dress(c);
        }

        @Override
        public boolean stillValid(Player player) {
            return true;
        }

        @Override
        public void clearContent() {
            for (int i = 0; i < getContainerSize(); i++) {
                items().set(i, ItemStack.EMPTY);
            }
            setChanged();
        }
    }
}
