package com.porcupinestudios.tardisrb.creature.silence.block;

import com.porcupinestudios.tardisrb.creature.silence.Nests;
import com.porcupinestudios.tardisrb.creature.silence.Silence;
import com.porcupinestudios.tardisrb.creature.silence.SilenceTuning;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/** Keeps a nest: fills it the first time it is near anyone, then replaces what it loses. */
public class FilterCoreBlockEntity extends BlockEntity {
    private int sent;
    /** Game time it may add the next sleeper. */
    private long nextAt;
    private int ticks;

    public FilterCoreBlockEntity(BlockPos pos, BlockState state) {
        super(Silence.FILTER_CORE_BE.get(), pos, state);
    }

    @Override
    public void onLoad() {
        super.onLoad();
        if (level != null && !level.isClientSide) {
            Nests.set(level, worldPosition, true);
        }
    }

    @Override
    public void setRemoved() {
        if (level != null && !level.isClientSide) {
            Nests.set(level, worldPosition, false);
        }
        super.setRemoved();
    }

    void tick() {
        if (++ticks % 20 != 0 || !(level instanceof ServerLevel sl) || sl.getDifficulty() == Difficulty.PEACEFUL) {
            return;
        }
        SilenceTuning.Nest t = SilenceTuning.get().nest();
        boolean filling = sent < t.size();
        if (!filling && sl.getGameTime() < nextAt) {
            return;
        }
        if (Nests.count(sl, worldPosition) >= t.size()) {
            nextAt = sl.getGameTime() + t.refillTicks();
            sent = Math.max(sent, t.size());
            setChanged();
        } else if (Nests.addSleeper(sl, worldPosition) != null) {
            sent++;
            nextAt = sl.getGameTime() + t.refillTicks();
            setChanged();
        }
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putInt("sent", sent);
        tag.putLong("next_at", nextAt);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        sent = tag.getInt("sent");
        nextAt = tag.getLong("next_at");
    }
}
