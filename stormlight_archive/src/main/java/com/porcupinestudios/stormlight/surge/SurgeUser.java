package com.porcupinestudios.stormlight.surge;

import com.porcupinestudios.stormlight.radiant.Radiant;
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

    /** The player's bond ({@code radiant/}): a full Radiant's, or a squire's borrowed one. */
    private static final Source BOND = new Source() {
        @Override
        public Optional<Access> access(ServerPlayer player, Surge surge) {
            return Radiant.surge(player, surge.key).map(a -> new Access(a.order(), a.ideal(), a.lesser()));
        }

        @Override
        public double held(ServerPlayer player) {
            return player.isCreative() ? Double.MAX_VALUE : Radiant.stormlight(player); // creative never pays
        }

        @Override
        public boolean spend(ServerPlayer player, double amount) {
            return Radiant.spend(player, amount);
        }
    };

    private static volatile Source source = BOND;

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
