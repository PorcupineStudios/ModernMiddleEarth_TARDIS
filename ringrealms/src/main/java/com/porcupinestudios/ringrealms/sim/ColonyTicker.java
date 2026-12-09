package com.porcupinestudios.ringrealms.sim;

import com.porcupinestudios.ringrealms.RRConfig;
import com.porcupinestudios.ringrealms.def.Defs;
import com.porcupinestudios.ringrealms.state.Colonies;
import com.porcupinestudios.ringrealms.state.Colony;
import java.util.ArrayList;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/**
 * Runs colonies: once a second it checks who is seen (a player within {@code observe_radius} of the Hall, same
 * dimension); a colony coming into sight is caught up ({@link CatchUp}) and gets bodies, one going out of sight loses
 * them. Each colony steps its simulation every {@code period_ticks}, colonies spread over different ticks.
 */
public final class ColonyTicker {
    private ColonyTicker() {}

    public static void register() {
        NeoForge.EVENT_BUS.addListener((ServerTickEvent.Post e) -> tick(e.getServer()));
        NeoForge.EVENT_BUS.addListener((ServerStoppingEvent e) -> Bodies.clear());
        FieldClock.register();
        CaravanBodies.register();
    }

    private static void tick(MinecraftServer server) {
        long now = server.overworld().getGameTime();
        if (now % 20 != 0) {
            return;
        }
        Colonies all = Colonies.get(server);
        long period = Math.max(20, Defs.settings().sim().periodTicks());
        int observe = Defs.settings().sim().observeRadius();
        for (Colony colony : new ArrayList<>(all.all())) {
            ServerLevel level = server.getLevel(colony.charter.dimension());
            if (level == null) {
                continue;
            }
            boolean seen = seen(level, colony, observe);
            if (seen && !colony.seen) {
                colony.seen = true;
                CatchUp.arrive(level, colony, now);
                all.setDirty();
            } else if (!seen && colony.seen) {
                colony.seen = false;
                colony.lastSeen = now;
                Bodies.remove(level, colony);
                all.setDirty();
            }
            if (now - colony.lastStep >= period) {
                ColonySim.advance(level, colony, now);
                all.setDirty();
            }
            // a watched colony's chests show its goods, and what players put in or take out is counted
            if (colony.seen && now % Math.max(20, Defs.settings().logistics().syncTicks()) == 0) {
                Chests.sync(level, colony);
            }
            CaravanBodies.tick(level, colony, now);
            if (colony.seen && RRConfig.BODIES.get()) {
                Bodies.sync(level, colony);
            } else if (colony.seen) {
                Bodies.remove(level, colony);
            }
        }
    }

    public static boolean seen(ServerLevel level, Colony colony, int radius) {
        double r2 = (double) radius * radius;
        for (ServerPlayer p : level.players()) {
            if (!p.isSpectator() && p.distanceToSqr(colony.hall().getCenter()) <= r2) {
                return true;
            }
        }
        return false;
    }
}
