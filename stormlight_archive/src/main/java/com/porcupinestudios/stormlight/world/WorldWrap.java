package com.porcupinestudios.stormlight.world;

import com.porcupinestudios.stormlight.SAConfig;
import java.util.Set;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

/**
 * Roshar's edges. Roshar is a planet laid on a cube ({@link RosharGlobe}): its equatorial row of faces loops east to
 * west, terrain repeating every circumference, so a player who walks or sails past the seam, or its copy one
 * circumference east, is moved one circumference back onto the first copy, onto ground generated exactly the same.
 * What players build near the seam is not copied: it lies in open sea far from Roshar (map x 0 is 180 degrees from
 * Kholinar).
 *
 * <p>Over the cube's other edges (Aaron 2026-12-21: the cube-sphere in place of flipping over the poles), the ones
 * that meet nothing in the world, a player who steps past ({@link RosharGlobe#seamMove}) is moved onto the face the
 * ground there belongs to, on the same ground, turned so they keep their heading over it. The land past such an edge
 * is that face's plane carried on, so it looks right until they cross.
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
        double[] move = map.globe().seamMove(root.getX(), root.getZ());
        if (move != null) {
            // over an edge of the cube: onto the face beyond, turned to keep the heading over the ground
            float turn = (float) move[2];
            Vec3 v = root.getDeltaMovement();
            double c = Math.cos(Math.toRadians(turn)), s = Math.sin(Math.toRadians(turn));
            root.teleportTo(level, move[0], root.getY(), move[1], Set.of(), root.getYRot() + turn, root.getXRot());
            root.setDeltaMovement(v.x * c - v.z * s, v.y, v.x * s + v.z * c);
            if (root != player) {
                player.setYRot(player.getYRot() + turn);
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
}
