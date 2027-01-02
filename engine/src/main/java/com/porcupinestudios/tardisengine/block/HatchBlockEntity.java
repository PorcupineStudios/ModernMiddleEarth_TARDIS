package com.porcupinestudios.tardisengine.block;

import com.porcupinestudios.tardisengine.EngineData;
import com.porcupinestudios.tardisengine.EngineRegistry;
import com.porcupinestudios.tardisengine.world.EngineWorld;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.items.IItemHandler;

/** What you see through the open hatch: how thick the gunk lies, and where. Hoppers feed the tank through it too, and take the
 * empty buckets and cells away. */
public final class HatchBlockEntity extends BlockEntity implements IItemHandler {
    /** The tank's inside, and its gunk from 0 (clean) to 1. */
    public long[] cells = {};
    public float gunk;
    /** Empties a hopper's loads left behind. While they lie here, only loads that leave the same go in. */
    public ItemStack empties = ItemStack.EMPTY;

    public HatchBlockEntity(BlockPos pos, BlockState s) {
        super(EngineRegistry.HATCH_BE.get(), pos, s);
    }

    public void show(long[] cells, float gunk) {
        if (Math.abs(gunk - this.gunk) > 0.01 || cells.length != this.cells.length) {
            this.cells = cells;
            this.gunk = gunk;
            if (level != null) {
                level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 2);
            }
        }
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider r) {
        CompoundTag t = new CompoundTag();
        t.putLongArray("cells", cells);
        t.putFloat("gunk", gunk);
        return t;
    }

    @Override
    protected void saveAdditional(CompoundTag t, HolderLookup.Provider r) {
        super.saveAdditional(t, r);
        if (!empties.isEmpty()) {
            t.put("empties", empties.save(r));
        }
    }

    @Override
    protected void loadAdditional(CompoundTag t, HolderLookup.Provider r) {
        super.loadAdditional(t, r);
        empties = t.contains("empties") ? ItemStack.parseOptional(r, t.getCompound("empties")) : ItemStack.EMPTY;
        if (t.contains("cells")) {
            cells = t.getLongArray("cells");
            gunk = t.getFloat("gunk");
        }
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    @Override
    public int getSlots() {
        return 2;
    }

    @Override
    public ItemStack getStackInSlot(int slot) {
        return slot == 1 ? empties : ItemStack.EMPTY;
    }

    @Override
    public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
        EngineData.Load load = EngineData.loadOf(stack);
        if (slot != 0 || load == null || !(level instanceof ServerLevel sl)) {
            return stack;
        }
        ItemStack left = load.leaves() == Items.AIR ? ItemStack.EMPTY : new ItemStack(load.leaves());
        if (!left.isEmpty() && !empties.isEmpty()
                && (!ItemStack.isSameItemSameComponents(left, empties) || empties.getCount() >= empties.getMaxStackSize())) {
            return stack;
        }
        EngineWorld w = EngineWorld.get(sl);
        String problem = simulate ? w.loadProblem(worldPosition, load) : w.load(worldPosition, load);
        if (problem != null) {
            return stack;
        }
        if (!simulate && !left.isEmpty()) {
            left.grow(empties.getCount());
            empties = left;
            setChanged();
        }
        return stack.copyWithCount(stack.getCount() - 1);
    }

    @Override
    public ItemStack extractItem(int slot, int amount, boolean simulate) {
        if (slot != 1 || empties.isEmpty()) {
            return ItemStack.EMPTY;
        }
        if (simulate) {
            return empties.copyWithCount(Math.min(amount, empties.getCount()));
        }
        setChanged();
        return empties.split(amount);
    }

    @Override
    public int getSlotLimit(int slot) {
        return 64;
    }

    @Override
    public boolean isItemValid(int slot, ItemStack stack) {
        return slot == 0 && EngineData.loadOf(stack) != null;
    }
}
