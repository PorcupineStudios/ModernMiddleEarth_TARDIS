package com.porcupinestudios.tardisrb.creature.zygon;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/** Which button is which in an Osgood box, and whether it was opened or used. Never sent to clients: nobody knows. */
public class OsgoodBoxBlockEntity extends BlockEntity {
    private boolean swapped;
    private boolean opened;
    private boolean spent;

    public OsgoodBoxBlockEntity(BlockPos pos, BlockState state) {
        super(Zygons.BOX_BE.get(), pos, state);
    }

    void shuffle(RandomSource random) {
        swapped = random.nextBoolean();
        setChanged();
    }

    boolean swapped() {
        return swapped;
    }

    void opened() {
        opened = true;
        setChanged();
    }

    /** Whether it was opened and nothing was pressed: a box that can be part of a treaty. */
    boolean offered() {
        return opened && !spent;
    }

    boolean spent() {
        return spent;
    }

    void spend() {
        spent = true;
        setChanged();
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putBoolean("Swapped", swapped);
        tag.putBoolean("Opened", opened);
        tag.putBoolean("Spent", spent);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        swapped = tag.getBoolean("Swapped");
        opened = tag.getBoolean("Opened");
        spent = tag.getBoolean("Spent");
    }
}
