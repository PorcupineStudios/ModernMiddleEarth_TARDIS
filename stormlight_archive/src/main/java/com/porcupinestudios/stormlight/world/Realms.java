package com.porcupinestudios.stormlight.world;

import com.porcupinestudios.stormlight.StormlightArchive;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import org.jetbrains.annotations.Nullable;

/**
 * Which levels are Roshar and Shadesmar, and how a position crosses between them. In a Roshar world (the
 * {@code stormlight_archive:roshar} world type) the overworld is Roshar; in any other world Roshar is the dimension
 * {@code stormlight_archive:roshar}. Shadesmar is always the dimension {@code stormlight_archive:shadesmar}.
 */
public final class Realms {
    public static final ResourceKey<Level> ROSHAR = ResourceKey.create(Registries.DIMENSION, StormlightArchive.id("roshar"));
    public static final ResourceKey<Level> SHADESMAR =
            ResourceKey.create(Registries.DIMENSION, StormlightArchive.id("shadesmar"));

    private Realms() {
    }

    public static boolean isRoshar(Level level) {
        return level instanceof ServerLevel s
                && s.getChunkSource().getGenerator().getBiomeSource() instanceof MapBiomes.Roshar;
    }

    public static boolean isShadesmar(Level level) {
        return level instanceof ServerLevel s
                && s.getChunkSource().getGenerator().getBiomeSource() instanceof MapBiomes.Shadesmar;
    }

    @Nullable
    public static ServerLevel roshar(MinecraftServer server) {
        ServerLevel overworld = server.overworld();
        return isRoshar(overworld) ? overworld : server.getLevel(ROSHAR);
    }

    @Nullable
    public static ServerLevel shadesmar(MinecraftServer server) {
        return server.getLevel(SHADESMAR);
    }

    /**
     * Sends a player into the other realm at the matching place: x and z through the warp tables, y through
     * {@link HeightMapping}, then up to the first open block above the ground (the top of the beads in Shadesmar).
     */
    public static boolean cross(ServerPlayer player) {
        MinecraftServer server = player.server;
        RosharMap roshar = RosharMap.get();
        ShadesmarMap sm = ShadesmarMap.get();
        double hv = sm.hv();
        int sea = roshar.seaLevel();
        ServerLevel target;
        double x;
        double z;
        double y;
        if (isShadesmar(player.level())) {
            target = roshar(server);
            double[] p = sm.toPhysicalMap(sm.mapX(player.getX()), sm.mapZ(player.getZ()));
            x = roshar.blockX(p[0]);
            z = roshar.blockZ(p[1]);
            y = HeightMapping.toPhysical(player.getY(), sea, hv);
        } else {
            target = shadesmar(server);
            double mx = isRoshar(player.level()) ? roshar.mapX(player.getX()) : roshar.mapX(0);
            double mz = isRoshar(player.level()) ? roshar.mapZ(player.getZ()) : roshar.mapZ(0);
            double[] s = sm.toShadesmarMap(mx, mz);
            x = sm.blockX(s[0]);
            z = sm.blockZ(s[1]);
            y = HeightMapping.toShadesmar(player.getY(), sea, hv);
        }
        if (target == null) {
            return false;
        }
        BlockPos column = BlockPos.containing(x, 0, z);
        target.getChunk(column); // generates it, so the surface is known
        int surface = target.getHeight(Heightmap.Types.WORLD_SURFACE, column.getX(), column.getZ());
        double ty = Math.max(y, surface + 0.1);
        ty = Mth.clamp(ty, target.getMinBuildHeight() + 1, target.getMaxBuildHeight() - 2);
        return player.teleportTo(target, x, ty, z, java.util.Set.of(), player.getYRot(), player.getXRot());
    }
}
