package com.porcupinestudios.tardisrb.progression;

import com.porcupinestudios.tardisrb.Config;
import java.util.Optional;
import java.util.function.Supplier;
import net.minecraft.server.level.ServerPlayer;

/**
 * Creative players and commands skip every requirement and cost (Kayla 2026-12-10: "please make commands and OPs override ALL
 * requirements"): feature unlocks, repair/research/room requirements and caps, destinations, and every energy or item
 * cost. Since 2026-12-17 (Kayla: "make it for creative rather than OPs so admins on a server can play normally in
 * survival") that is a player in creative mode, while {@code creativeOverridesRequirements} is on (config), not an
 * operator; anything run from a command counts while the command runs
 * ({@code time/mixin/CommandsMixin}), from a player or the server console alike.
 */
public final class Overrides {
    private static final ThreadLocal<int[]> COMMANDS = ThreadLocal.withInitial(() -> new int[1]);

    private Overrides() {}

    /** Whether a command is running on this thread. */
    public static boolean inCommand() {
        return COMMANDS.get()[0] > 0;
    }

    /** Runs {@code body} as a command would (everything free). */
    public static <T> T asCommand(Supplier<T> body) {
        enter();
        try {
            return body.get();
        } finally {
            leave();
        }
    }

    public static void enter() {
        COMMANDS.get()[0]++;
    }

    public static void leave() {
        COMMANDS.get()[0] = Math.max(0, COMMANDS.get()[0] - 1);
    }

    /**
     * Whether this player skips requirements: one in creative mode (until 2026-12-17 it was operators; an operator
     * in survival now plays by the rules).
     */
    public static boolean creative(Optional<ServerPlayer> player) {
        return Config.CREATIVE_OVERRIDE.get() && player.map(p -> p.isCreative()).orElse(false);
    }

    /** Whether requirements and costs are skipped for this request: a command is running, or a creative player asks. */
    public static boolean free(Optional<ServerPlayer> player) {
        return inCommand() || creative(player);
    }
}
