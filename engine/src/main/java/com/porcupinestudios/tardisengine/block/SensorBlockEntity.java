package com.porcupinestudios.tardisengine.block;

import com.porcupinestudios.tardisengine.EngineData;
import com.porcupinestudios.tardisengine.EngineRegistry;
import com.porcupinestudios.tardisengine.SensorHeadItem;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/** The head in a sensor, the number it reads and the signal it makes of it. */
public final class SensorBlockEntity extends BlockEntity {
    public ItemStack head = ItemStack.EMPTY;
    private int range;
    /** The number as it is, or NaN when there is nothing to read. */
    public float reading = Float.NaN;
    public int signal;

    public SensorBlockEntity(BlockPos pos, BlockState s) {
        super(EngineRegistry.SENSOR_BE.get(), pos, s);
    }

    /** {@code temperature}, {@code pressure}, {@code level}, {@code gunk}, {@code grade}, or empty. */
    public String reads() {
        return head.getItem() instanceof SensorHeadItem h ? h.reads : "";
    }

    public void fit(ItemStack stack) {
        head = stack;
        range = 0;
        reading = Float.NaN;
        sync();
    }

    public double[] nextRange() {
        double[][] r = EngineData.ranges(reads());
        range = (range + 1) % r.length;
        setChanged();
        return r[range];
    }

    public void read(double value) {
        float v = (float) value;
        double[][] r = EngineData.ranges(reads());
        double[] x = r[Math.min(range, r.length - 1)];
        int s = Double.isNaN(value) ? 0 : (int) Math.clamp(Math.round((value - x[0]) / (x[1] - x[0]) * 15), 0, 15);
        if (s != signal) {
            signal = s;
            if (level != null) {
                level.updateNeighborsAt(worldPosition, getBlockState().getBlock());
            }
        }
        // the display shows three figures: smaller changes aren't sent
        boolean same = Float.isNaN(v) ? Float.isNaN(reading) : Math.abs(v - reading) < Math.max(0.01f, Math.abs(v) * 0.004f);
        if (!same) {
            reading = v;
            sync();
        }
    }

    private void sync() {
        setChanged();
        if (level != null) {
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 2);
        }
    }

    @Override
    protected void saveAdditional(CompoundTag t, HolderLookup.Provider r) {
        super.saveAdditional(t, r);
        if (!head.isEmpty()) {
            t.put("head", head.save(r));
        }
        t.putInt("range", range);
        t.putInt("signal", signal);
    }

    @Override
    protected void loadAdditional(CompoundTag t, HolderLookup.Provider r) {
        super.loadAdditional(t, r);
        head = t.contains("head") ? ItemStack.parseOptional(r, t.getCompound("head")) : ItemStack.EMPTY;
        range = t.getInt("range");
        signal = t.getInt("signal");
        reading = t.contains("reading") ? t.getFloat("reading") : Float.NaN;
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider r) {
        CompoundTag t = saveWithoutMetadata(r);
        if (!Float.isNaN(reading)) {
            t.putFloat("reading", reading);
        }
        return t;
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }
}
