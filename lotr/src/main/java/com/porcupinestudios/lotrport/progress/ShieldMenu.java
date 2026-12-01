package com.porcupinestudios.lotrport.progress;

import com.porcupinestudios.lotrport.content.LotrComponents;
import io.netty.buffer.ByteBuf;
import java.util.List;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/**
 * The shield screen (LOTR's LOTRGuiShields, opened from the LOTR menu): browse LOTR's shields by kind, wear one on
 * your back, and a slot where a real shield can be dropped to stamp the chosen design on it. Only designs the
 * player has unlocked (alignment, achievements; {@link Cosmetics#shieldUnlocked}) can be worn or stamped; the server
 * checks again on every press. A shield left in the slot goes back to the player when the screen closes.
 */
public class ShieldMenu extends AbstractContainerMenu {
    /** Where the design slot sits in the screen (the screen draws its frame there). */
    public static final int SLOT_X = 152;
    public static final int SLOT_Y = 131;
    /** Top of the player's inventory rows. */
    public static final int INV_Y = 158;

    /** One shield as the player sees it. */
    public record Entry(String id, boolean unlocked) {
        public static final StreamCodec<ByteBuf, Entry> CODEC = StreamCodec.composite(
                ByteBufCodecs.STRING_UTF8, Entry::id, ByteBufCodecs.BOOL, Entry::unlocked, Entry::new);
        public static final StreamCodec<ByteBuf, List<Entry>> LIST = CODEC.apply(ByteBufCodecs.list());
    }

    private final Container design = new SimpleContainer(1);
    private final List<Entry> entries;

    /** Client side, from the opening packet. */
    public ShieldMenu(int id, Inventory inventory, RegistryFriendlyByteBuf buf) {
        this(id, inventory, Entry.LIST.decode(buf));
    }

    /** Server side. */
    public ShieldMenu(int id, Inventory inventory, List<Entry> entries) {
        super(ShieldNet.MENU.get(), id);
        this.entries = List.copyOf(entries);
        addSlot(new Slot(design, 0, SLOT_X, SLOT_Y) {
            @Override
            public boolean mayPlace(ItemStack stack) {
                return Cosmetics.designable(stack);
            }

            @Override
            public int getMaxStackSize() {
                return 1;
            }
        });
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                addSlot(new Slot(inventory, col + row * 9 + 9, 8 + col * 18, INV_Y + row * 18));
            }
        }
        for (int col = 0; col < 9; col++) {
            addSlot(new Slot(inventory, col, 8 + col * 18, INV_Y + 58));
        }
    }

    /** The shields the player may see, in LOTR's order, with whether each is unlocked (as of opening). */
    public List<Entry> entries() {
        return entries;
    }

    /** The shield in the design slot (empty if none). */
    public ItemStack shield() {
        return design.getItem(0);
    }

    /** The design on the shield in the slot, "" if none. */
    public String shieldDesign() {
        return shield().getOrDefault(LotrComponents.SHIELD_DESIGN.get(), "");
    }

    /** Server: stamps (or with "" clears) the design on the shield in the slot. */
    boolean stamp(ServerPlayer player, String id) {
        ItemStack stack = shield();
        boolean ok = Cosmetics.stamp(player, stack, id);
        if (ok) {
            design.setChanged();
            broadcastChanges();
        }
        return ok;
    }

    @Override
    public boolean stillValid(Player player) {
        return true;
    }

    @Override
    public void removed(Player player) {
        super.removed(player);
        clearContainer(player, design);
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        Slot from = slots.get(index);
        if (!from.hasItem()) {
            return ItemStack.EMPTY;
        }
        ItemStack stack = from.getItem();
        ItemStack copy = stack.copy();
        if (index == 0) {
            if (!moveItemStackTo(stack, 1, slots.size(), true)) {
                return ItemStack.EMPTY;
            }
        } else if (Cosmetics.designable(stack) && !slots.get(0).hasItem()) {
            if (!moveItemStackTo(stack, 0, 1, false)) {
                return ItemStack.EMPTY;
            }
        } else {
            return ItemStack.EMPTY;
        }
        if (stack.isEmpty()) {
            from.set(ItemStack.EMPTY);
        } else {
            from.setChanged();
        }
        return copy;
    }
}
