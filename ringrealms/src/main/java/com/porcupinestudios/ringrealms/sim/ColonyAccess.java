package com.porcupinestudios.ringrealms.sim;

import com.porcupinestudios.ringrealms.def.Defs;
import com.porcupinestudios.ringrealms.net.RRNet;
import com.porcupinestudios.ringrealms.state.Colonies;
import com.porcupinestudios.ringrealms.state.Colony;
import java.util.Comparator;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;

/**
 * Opening the colony screen from anywhere (the Steward's Ledger and the colony key), not only at the Town Hall
 * (Aaron, 2026-12-06: "Im not in love with how we access UIs").
 */
public final class ColonyAccess {
    private ColonyAccess() {}

    /**
     * Which colony to show: the one whose land the player stands in (its Hall within {@code colony_radius}),
     * else the player's own colony nearest them (same world first), else none.
     */
    public static Optional<Colony> which(MinecraftServer server, ResourceKey<Level> dimension, BlockPos pos,
            UUID player) {
        Colonies all = Colonies.get(server);
        Optional<Colony> here = all.near(dimension, pos, Defs.settings().sim().colonyRadius());
        if (here.isPresent()) {
            return here;
        }
        return all.ownedBy(player).stream().min(Comparator
                .comparing((Colony c) -> !c.charter.dimension().equals(dimension))
                .thenComparingDouble(c -> c.hall().distSqr(pos)));
    }

    /** Opens that colony's screen for the player, or tells them they have none. */
    public static void open(ServerPlayer player) {
        Optional<Colony> c = which(player.getServer(), player.level().dimension(), player.blockPosition(),
                player.getUUID());
        if (c.isPresent()) {
            RRNet.open(player, c.get());
        } else {
            player.displayClientMessage(Component.translatable("ringrealms.ledger.none"), true);
        }
    }
}
