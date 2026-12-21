package com.porcupinestudios.stormlight.world;

import com.porcupinestudios.stormlight.SAConfig;
import java.util.Set;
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
 * <p>Over a pole it works as a globe does (Aaron 2026-12-20, in place of a barrier): a player who passes
 * {@link RosharMap#northPoleZ()} or {@link RosharMap#southPoleZ()} comes out on the far side of the pole, half a
 * circumference round, as far back from the pole as they went past it, turned round (so heading away from the pole).
 * The two sides of the pole line are the same ice (the map's edge row is one point on a globe).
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
        Entity root = player.getRootVehicle();
        double[] over = overPole(root.getX(), root.getZ(), map.northPoleZ(), map.southPoleZ(), map.circumference());
        if (over != null) {
            // round the pole: half a world on, facing back the way you came
            float yaw = root.getYRot() + 180;
            Vec3 v = root.getDeltaMovement();
            root.teleportTo(level, over[0], root.getY(), over[1], Set.of(), yaw, root.getXRot());
            root.setDeltaMovement(-v.x, v.y, -v.z);
            if (root != player) {
                player.setYRot(player.getYRot() + 180);
            }
            return;
        }
        double shift = SAConfig.WRAP_WORLD.get() ? wrapShift(root.getX(), map.seamX(), map.circumference()) : 0;
        if (shift != 0) {
            root.teleportTo(level, root.getX() + shift, root.getY(), root.getZ(), Set.of(), root.getYRot(), root.getXRot());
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

    /**
     * Where a position past a pole comes out: half a circumference round, mirrored back over the pole line ({x, z}), or
     * null between the poles. The x isn't wrapped here; the seam's own move does that on a later tick.
     */
    public static double[] overPole(double x, double z, double north, double south, int circumference) {
        if (z < north) {
            return new double[] {x + circumference / 2.0, 2 * north - z};
        }
        if (z > south) {
            return new double[] {x + circumference / 2.0, 2 * south - z};
        }
        return null;
    }
}
