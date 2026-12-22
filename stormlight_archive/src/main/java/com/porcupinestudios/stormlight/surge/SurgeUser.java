package com.porcupinestudios.stormlight.surge;

import java.util.Optional;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;

/**
 * What the Surges ask of a player's bond: which Surges they hold, at which order and Ideal, and Stormlight to pay with.
 * The bond itself (oaths, Ideals, Stormlight) is not the Surges' business; this is the only class that touches it.
 */
public final class SurgeUser {
    /** A Surge as a player holds it. {@code lesser}: a squire's, drawn from their Radiant. */
    public record Access(ResourceLocation order, int ideal, boolean lesser) {}

    /** Where the answers come from. */
    public interface Source {
        Optional<Access> access(ServerPlayer player, Surge surge);

        double held(ServerPlayer player);

        /** Takes Stormlight if the player holds that much; whether it was paid. */
        boolean spend(ServerPlayer player, double amount);
    }

    /** Nobody is bonded. */
    private static final Source NONE = new Source() {
        @Override
        public Optional<Access> access(ServerPlayer player, Surge surge) {
            return Optional.empty();
        }

        @Override
        public double held(ServerPlayer player) {
            return 0;
        }

        @Override
        public boolean spend(ServerPlayer player, double amount) {
            return false;
        }
    };

    private static volatile Source source = NONE;

    private SurgeUser() {}

    public static void setSource(Source from) {
        source = from;
    }

    public static Source source() {
        return source;
    }

    public static Optional<Access> access(ServerPlayer player, Surge surge) {
        return source.access(player, surge);
    }

    public static double held(ServerPlayer player) {
        return source.held(player);
    }

    public static boolean spend(ServerPlayer player, double amount) {
        return amount <= 0 || source.spend(player, amount);
    }
}
