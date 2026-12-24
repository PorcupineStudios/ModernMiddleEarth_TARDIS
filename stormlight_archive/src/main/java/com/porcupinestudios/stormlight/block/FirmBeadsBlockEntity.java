package com.porcupinestudios.stormlight.block;

import com.porcupinestudios.stormlight.shadesmar.ShadesmarBeads;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.client.model.data.ModelData;
import net.neoforged.neoforge.client.model.data.ModelProperty;
import org.jetbrains.annotations.Nullable;

/** What a block of firm beads is a part of: the object whose soul was shaped, and which piece of its shape this is. */
public class FirmBeadsBlockEntity extends BlockEntity {
    public static final ModelProperty<Part> PART = new ModelProperty<>();

    /**
     * One block of a shape. {@code across}, {@code along} and {@code up} count from the shape's left, near, bottom
     * corner as its shaper saw it; {@code width}, {@code length} and {@code height} are the whole shape's.
     */
    public record Part(ResourceLocation object, Direction facing, int across, int along, int up, int width, int length,
            int height) {
    }

    @Nullable
    private Part part;

    public FirmBeadsBlockEntity(BlockPos pos, BlockState state) {
        super(ShadesmarBeads.FIRM_BEADS_ENTITY.get(), pos, state);
    }

    public void set(Part part) {
        this.part = part;
        setChanged();
        if (level != null) {
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
        }
    }

    @Nullable
    public Part part() {
        return part;
    }

    @Override
    public ModelData getModelData() {
        return part == null ? ModelData.EMPTY : ModelData.of(PART, part);
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        if (part != null) {
            tag.putString("object", part.object.toString());
            tag.putString("facing", part.facing.getName());
            tag.putIntArray("part", new int[] {part.across, part.along, part.up, part.width, part.length, part.height});
        }
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        ResourceLocation object = ResourceLocation.tryParse(tag.getString("object"));
        Direction facing = Direction.byName(tag.getString("facing"));
        int[] p = tag.getIntArray("part");
        part = tag.contains("object") && object != null && facing != null && p.length == 6
                ? new Part(object, facing, p[0], p[1], p[2], Math.max(1, p[3]), Math.max(1, p[4]), Math.max(1, p[5])) : null;
        if (level != null && level.isClientSide) {
            requestModelDataUpdate();
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_IMMEDIATE);
        }
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        return saveWithoutMetadata(registries);
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    @Override
    public void onDataPacket(Connection connection, ClientboundBlockEntityDataPacket packet, HolderLookup.Provider registries) {
        loadAdditional(packet.getTag(), registries);
    }
}
