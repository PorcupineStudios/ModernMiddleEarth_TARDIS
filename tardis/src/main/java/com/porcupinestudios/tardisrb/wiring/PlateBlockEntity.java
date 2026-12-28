package com.porcupinestudios.tardisrb.wiring;

import com.porcupinestudios.ringbearer.api.logic.Signal;
import com.porcupinestudios.ringbearer.api.logic.SignalPorts;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/** What a Signal Plate or a Splitter carries ({@link PlateBlock}). */
public final class PlateBlockEntity extends BlockEntity implements SignalPorts {
    private static final double PX = 1 / 16.0;

    /** What the wire into it carries (or, for a plate that reads, the redstone round it). */
    private double value = Signal.NONE;
    private Signal kind = Signal.LEVEL;

    public PlateBlockEntity(BlockPos pos, BlockState state) {
        super(Wiring.PLATE_BE.get(), pos, state);
    }

    private boolean splitter() {
        return ((PlateBlock) getBlockState().getBlock()).splitter();
    }

    private boolean other() {
        return getBlockState().getValue(PlateBlock.OTHER);
    }

    // ------------------------------------------------------------------ ports

    @Override
    public List<Port> ports() {
        if (!splitter()) {
            return List.of(other() ? port("out", "tardis_rb.port.redstone_in", 0, Signal.LEVEL, true, 4, 0)
                    : port("in", "tardis_rb.port.redstone_out", 0, Signal.LEVEL, false, 4, 0));
        }
        List<Port> out = new ArrayList<>();
        out.add(port("in", "tardis_rb.port.split_in", 0, other() ? Signal.LEVEL : Signal.ANY, false, -4, 0));
        for (int i = 0; i < 4; i++) {
            out.add(port("out" + i, other() ? "tardis_rb.port.split_bit" : "tardis_rb.port.split_out",
                    other() ? 1 << i : i + 1, other() ? Signal.SWITCH : kind, true, 4, -3 + 2 * i));
        }
        return out;
    }

    /** {@code u} and {@code v} are pixels from the plate's middle, along its two sides. */
    private Port port(String id, String name, int number, Signal k, boolean output, double u, double v) {
        Direction f = getBlockState().getValue(PlateBlock.FACING);
        Direction a = across(f);
        Vec3 n = Vec3.atLowerCornerOf(f.getNormal());
        Vec3 us = Vec3.atLowerCornerOf(a.getNormal());
        Vec3 vs = n.cross(us);
        Vec3 at = new Vec3(0.5, 0.5, 0.5).add(n.scale(-0.5 + 2 * PX)).add(us.scale(u * PX)).add(vs.scale(v * PX));
        return new Port(id, number == 0 ? Component.translatable(name) : Component.translatable(name, number), k,
                output, at, u < 0 ? a.getOpposite() : a, Direction.getNearest(vs).getAxis());
    }

    /** The way a splitter's strands run over a surface: its input at the start, its outputs at the end. */
    public static Direction across(Direction facing) {
        return switch (facing) {
            case SOUTH -> Direction.WEST;
            case WEST -> Direction.NORTH;
            case EAST -> Direction.SOUTH;
            default -> Direction.EAST;
        };
    }

    @Override
    public double read(String port) {
        if (!splitter() || !other()) {
            return value;
        }
        int bit = port.charAt(port.length() - 1) - '0';
        return Signal.none(value) ? Signal.NONE : (int) value >> bit & 1;
    }

    @Override
    public List<String> onward(String input) {
        return splitter() ? List.of("out0", "out1", "out2", "out3") : List.of();
    }

    @Override
    public void write(String port, double v) {
        if (!Signal.same(v, value)) {
            value = v;
            setChanged();
            if (!splitter()) {
                power(level);
            }
        }
    }

    @Override
    public void wired(String port, Signal strand) {
        if (splitter() && strand != kind) {
            kind = strand;
            setChanged();
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
            refresh();
        }
    }

    // ------------------------------------------------------------------ redstone

    int power() {
        return Signal.none(value) ? 0 : (int) Signal.LEVEL.clean(value);
    }

    private void power(net.minecraft.world.level.Level level) {
        if (level != null) {
            BlockState s = getBlockState();
            level.updateNeighborsAt(worldPosition, s.getBlock());
            level.updateNeighborsAt(worldPosition.relative(s.getValue(PlateBlock.FACING).getOpposite()), s.getBlock());
        }
    }

    /** Reads the redstone round a plate that is set to. */
    void sense() {
        if (!splitter() && other() && level != null) {
            write("out", level.getBestNeighborSignal(worldPosition));
        }
    }

    private void refresh() {
        if (level instanceof net.minecraft.server.level.ServerLevel server) {
            WireNet.get(server).refresh(server, worldPosition);
        }
    }

    /** Clicked over to its other use: it starts from nothing, and wires that no longer fit fall off. */
    void changed() {
        BlockState now = level.getBlockState(worldPosition);
        setBlockState(now);
        if (!splitter()) {
            value = Signal.NONE;
            setChanged();
            power(level);
            sense();
        }
        refresh();
    }

    @Override
    public void onLoad() {
        super.onLoad();
        if (level != null && !level.isClientSide && !splitter() && other()) {
            level.scheduleTick(worldPosition, getBlockState().getBlock(), 1);
        }
    }

    // ------------------------------------------------------------------ saving

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putDouble("value", value);
        tag.putString("kind", kind.getSerializedName());
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        value = tag.contains("value") ? tag.getDouble("value") : Signal.NONE;
        for (Signal s : Signal.values()) {
            if (s.getSerializedName().equals(tag.getString("kind"))) {
                kind = s;
            }
        }
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        CompoundTag tag = new CompoundTag();
        saveAdditional(tag, registries);
        return tag;
    }

    @Override
    public ClientboundBlockEntityDataPacket getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }
}
