package com.porcupinestudios.tardisrb.creature.sontaran.war;

import com.porcupinestudios.tardisrb.creature.sontaran.Sontaran;
import com.porcupinestudios.tardisrb.creature.sontaran.Sontarans;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/** Knows whose an emitter is, and reports to {@link EmitterField} while it is loaded. */
public final class EmitterBlockEntity extends BlockEntity {
    @Nullable
    private UUID owner;

    public EmitterBlockEntity(BlockPos pos, BlockState state) {
        super(Sontarans.EMITTER_BE.get(), pos, state);
    }

    public void setOwner(@Nullable UUID owner) {
        this.owner = owner;
        setChanged();
    }

    /** Whether its signal leaves this shooter alone. */
    public boolean spares(Entity shooter) {
        return shooter instanceof Sontaran s ? java.util.Objects.equals(owner, s.ownerId())
                : owner != null && owner.equals(shooter.getUUID());
    }

    public boolean on() {
        return !isRemoved() && getBlockState().getValue(EmitterBlock.LIT);
    }

    @Override
    public void onLoad() {
        super.onLoad();
        EmitterField.add(this);
    }

    @Override
    public void setRemoved() {
        super.setRemoved();
        EmitterField.remove(this);
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        if (owner != null) {
            tag.putUUID("owner", owner);
        }
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        owner = tag.hasUUID("owner") ? tag.getUUID("owner") : null;
    }
}
