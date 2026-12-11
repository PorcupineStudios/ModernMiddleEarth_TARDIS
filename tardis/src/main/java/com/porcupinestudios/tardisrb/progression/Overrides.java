package com.porcupinestudios.tardisrb.progression;

import com.porcupinestudios.tardisrb.Config;
import java.util.Optional;
import java.util.function.Supplier;
import net.minecraft.server.level.ServerPlayer;

/**
 * Operators and commands skip every requirement and cost (Kayla 2026-12-10: "please make commands and OPs override ALL
 * requirements"): feature unlocks, repair/research/room requirements and caps, destinations, and every energy or item
 * cost. A player counts as an operator at permission level {@code opsOverrideLevel} or above, while
 * {@code opsOverrideRequirements} is on (config); anything run from a command counts while the command runs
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

    /** Whether this player is an operator who skips requirements. */
    public static boolean op(Optional<ServerPlayer> player) {
        return Config.OPS_OVERRIDE.get()
                && player.map(p -> p.hasPermissions(Config.OPS_OVERRIDE_LEVEL.get())).orElse(false);
    }

    /** Whether requirements and costs are skipped for this request: a command is running, or an operator asks. */
    public static boolean free(Optional<ServerPlayer> player) {
        return inCommand() || op(player);
    }
}
