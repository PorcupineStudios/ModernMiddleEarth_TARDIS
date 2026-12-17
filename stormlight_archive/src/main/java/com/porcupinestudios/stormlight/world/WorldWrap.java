package com.porcupinestudios.stormlight.world;

import com.porcupinestudios.stormlight.SAConfig;
import java.util.Set;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

/**
 * Roshar and Shadesmar loop round their globes. Terrain repeats every circumference (the maps and the hills' noise
 * wrap), so a player who walks or sails past the seam, or its copy one circumference east, is moved one circumference
 * back onto the first copy, onto ground generated exactly the same. What players build near the seam is not copied: it
 * lies in open sea far from Roshar (map x 0 is 180 degrees from Kholinar).
 */
public final class WorldWrap {
    private WorldWrap() {
    }

    public static void onPlayerTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || !SAConfig.WRAP_WORLD.get()) {
            return;
        }
        ServerLevel level = player.serverLevel();
        double seam;
        int circumference;
        if (Realms.isRoshar(level)) {
            seam = RosharMap.get().seamX();
            circumference = RosharMap.get().circumference();
        } else if (Realms.isShadesmar(level)) {
            seam = ShadesmarMap.get().seamX();
            circumference = ShadesmarMap.get().circumference();
        } else {
            return;
        }
        double shift = wrapShift(player.getX(), seam, circumference);
        if (shift == 0) {
            return;
        }
        Entity root = player.getRootVehicle();
        root.teleportTo(level, root.getX() + shift, root.getY(), root.getZ(), Set.of(), root.getYRot(), root.getXRot());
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
