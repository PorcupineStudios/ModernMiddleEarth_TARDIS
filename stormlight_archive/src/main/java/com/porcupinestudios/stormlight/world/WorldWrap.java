package com.porcupinestudios.stormlight.world;

import com.porcupinestudios.stormlight.SAConfig;
import java.util.Set;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

/**
 * Roshar's edges. Roshar loops round its globe east to west: terrain repeats every circumference (the maps and the
 * hills' noise wrap), so a player who walks or sails past the seam, or its copy one circumference east, is moved one
 * circumference back onto the first copy, onto ground generated exactly the same. What players build near the seam is
 * not copied: it lies in open sea far from Roshar (map x 0 is 180 degrees from Kholinar).
 *
 * <p>North and south it does not loop: the poles are impassable (Aaron 2026-12-19). A player who reaches
 * {@link RosharMap#northLimitZ()} or {@link RosharMap#southLimitZ()} is held there, with a line on the action bar. What
 * the barrier looks like is still open (the Shadesmar design notes).
 *
 * <p>Shadesmar has no edges to handle here: it is flat and doesn't wrap, and its edges open onto the Expanses
 * ({@link ShadesmarMap}).
 */
public final class WorldWrap {
    private WorldWrap() {
    }

    public static void onPlayerTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        ServerLevel level = player.serverLevel();
        if (!Realms.isRoshar(level)) {
            return;
        }
        RosharMap map = RosharMap.get();
        double shift = SAConfig.WRAP_WORLD.get() ? wrapShift(player.getX(), map.seamX(), map.circumference()) : 0;
        double z = player.getZ();
        double held = poleHold(z, map.northLimitZ(), map.southLimitZ());
        if (shift == 0 && held == z) {
            return;
        }
        Entity root = player.getRootVehicle();
        double dz = held - z;
        root.teleportTo(level, root.getX() + shift, root.getY(), root.getZ() + dz, Set.of(), root.getYRot(), root.getXRot());
        if (dz != 0) {
            Vec3 v = root.getDeltaMovement();
            root.setDeltaMovement(v.x, v.y, 0);
            player.displayClientMessage(Component.translatableWithFallback("message.stormlight_archive.pole_barrier",
                    "The ice goes on past any end, and the cold drives you back."), true);
        }
    }

    /** How far to move an x to bring it back into [seam, seam + circumference). */
    public static double wrapShift(double x, double seam, int circumference) {
        if (x < seam) {
            return circumference * Math.ceil((seam - x) / circumference);
        }
        if (x >= seam + circumference) {
            return -circumference * Math.floor((x - seam) / circumference);
        }
        return 0;
    }

    /** A z held between the pole barriers: unchanged between them, else the barrier it passed (a little inside). */
    public static double poleHold(double z, double north, double south) {
        if (z < north) {
            return north + 0.5;
        }
        if (z > south) {
            return south - 0.5;
        }
        return z;
    }
}
