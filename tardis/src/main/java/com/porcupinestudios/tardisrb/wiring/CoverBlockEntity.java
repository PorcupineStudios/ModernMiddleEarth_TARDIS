package com.porcupinestudios.tardisrb.wiring;

import java.util.EnumMap;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.client.model.data.ModelData;
import net.neoforged.neoforge.client.model.data.ModelProperty;

/** The block each plate of a {@link CoverBlock} looks like. */
public final class CoverBlockEntity extends BlockEntity {
    public static final ModelProperty<Map<Direction, BlockState>> LOOKS = new ModelProperty<>();
    /** Those the client has now: drawn again when a player takes a wiring tool in hand or puts it away. */
    public static final Set<BlockPos> SHOWN = ConcurrentHashMap.newKeySet();

    private Map<Direction, BlockState> looks = Map.of();

    public CoverBlockEntity(BlockPos pos, BlockState state) {
        super(Wiring.COVER_BE.get(), pos, state);
    }

    public Map<Direction, BlockState> looks() {
        return looks;
    }

    void cover(Direction d, BlockState look) {
        Map<Direction, BlockState> m = new EnumMap<>(Direction.class);
        m.putAll(looks);
        m.put(d, look);
        looks = Map.copyOf(m);
        setChanged();
        level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
    }

    @Override
    public ModelData getModelData() {
        return ModelData.of(LOOKS, looks);
    }

    @Override
    public void onLoad() {
        super.onLoad();
        if (level != null && level.isClientSide) {
            SHOWN.add(worldPosition);
        }
    }

    @Override
    public void setRemoved() {
        super.setRemoved();
        if (level != null && level.isClientSide) {
            SHOWN.remove(worldPosition);
        }
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        CompoundTag t = new CompoundTag();
        looks.forEach((d, s) -> t.put(d.getSerializedName(), NbtUtils.writeBlockState(s)));
        tag.put("looks", t);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        CompoundTag t = tag.getCompound("looks");
        Map<Direction, BlockState> m = new EnumMap<>(Direction.class);
        for (Direction d : Direction.values()) {
            if (t.contains(d.getSerializedName())) {
                BlockState s = NbtUtils.readBlockState(registries.lookupOrThrow(Registries.BLOCK),
                        t.getCompound(d.getSerializedName()));
                if (!s.is(Blocks.AIR)) { // a block of a mod that is gone
                    m.put(d, s);
                }
            }
        }
        looks = Map.copyOf(m);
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

    @Override
    public void onDataPacket(Connection net, ClientboundBlockEntityDataPacket packet, HolderLookup.Provider registries) {
        super.onDataPacket(net, packet, registries);
        redraw();
    }

    @Override
    public void handleUpdateTag(CompoundTag tag, HolderLookup.Provider registries) {
        super.handleUpdateTag(tag, registries);
        redraw();
    }

    private void redraw() {
        requestModelDataUpdate();
        if (level != null) {
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_ALL);
        }
    }
}
