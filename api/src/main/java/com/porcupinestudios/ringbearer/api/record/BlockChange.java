package com.porcupinestudios.ringbearer.api.record;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

/**
 * One recorded block change, as {@link BlockLog} answers it.
 *
 * @param tick the overworld game tick it happened at
 * @param pos where
 * @param before the block before
 * @param after the block after
 * @param actor who did it: {@link BlockLog#NATURAL} ({@code ""}), {@code "p:<uuid>"} for a player, {@code "e:<type>"}
 *     for another entity, or a mod's own id
 * @param beforeData the block entity's data before (a chest's contents), when it had one worth keeping
 */
public record BlockChange(long tick, BlockPos pos, BlockState before, BlockState after, String actor,
        @Nullable CompoundTag beforeData) {
    /** Whether a player made it. */
    public boolean byPlayer() {
        return actor.startsWith("p:");
    }
}
