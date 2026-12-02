package com.porcupinestudios.ringbearer.api.time;

import java.util.OptionalLong;
import net.minecraft.server.level.ServerPlayer;

/**
 * A player moving in time, as each {@link TimeLayer} sees it.
 *
 * @param player who moved
 * @param from the moment they were in (game tick), empty for the present
 * @param to the moment they are in now, empty for the present
 * @param present the present's game tick when it happened
 */
public record TimeShift(ServerPlayer player, OptionalLong from, OptionalLong to, long present) {
    /** They left the present for another moment. */
    public boolean leavesPresent() {
        return from.isEmpty() && to.isPresent();
    }

    /** They came back to the present. */
    public boolean returnsHome() {
        return from.isPresent() && to.isEmpty();
    }

    /** They went from one other moment straight to another. */
    public boolean betweenMoments() {
        return from.isPresent() && to.isPresent();
    }

    /** They arrive in the past (not the present, not the future). */
    public boolean toPast() {
        return to.isPresent() && to.getAsLong() < present;
    }

    /** They arrive in the future. */
    public boolean toFuture() {
        return to.isPresent() && to.getAsLong() > present;
    }
}
