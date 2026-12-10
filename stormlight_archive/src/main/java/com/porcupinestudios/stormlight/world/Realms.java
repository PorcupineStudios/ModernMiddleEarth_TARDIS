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
 * Which levels are Roshar and Shadesmar, and how a position crosses between them. Both are always their own dimensions,
 * {@code stormlight_archive:roshar} and {@code stormlight_archive:shadesmar}, and the Overworld stays vanilla (API
 * {@code world/Worlds}, plan {@code docs/plans/world-structure.md}). Roshar is a start world (priority 0: with the
 * LOTR port installed Middle-earth is the default start, and the API config {@code worlds.startWorld} picks Roshar).
 */
public final class Realms {
    public static final ResourceKey<Level> ROSHAR = ResourceKey.create(Registries.DIMENSION, StormlightArchive.id("roshar"));
    public static final ResourceKey<Level> SHADESMAR =
            ResourceKey.create(Registries.DIMENSION, StormlightArchive.id("shadesmar"));

    private Realms() {
    }

    public static boolean isRoshar(Level level) {
        return level.dimension() == ROSHAR;
    }

    public static boolean isShadesmar(Level level) {
        return level.dimension() == SHADESMAR;
    }

    @Nullable
    public static ServerLevel roshar(MinecraftServer server) {
        return server.getLevel(ROSHAR);
    }

    /** Registers Roshar as a start world with the shared API. */
    public static void register(net.neoforged.bus.api.IEventBus modBus) {
        modBus.addListener((com.porcupinestudios.ringbearer.api.provider.RegisterProvidersEvent e) -> e.startWorld(
                new com.porcupinestudios.ringbearer.api.world.StartWorld(ROSHAR, 0, Realms::findSpawn)));
    }

    /**
     * Roshar's spawn: dry land, searched outwards from (0, 0) with the generator's height (no chunks made) for ground
     * above sea level outside the seas. Asked once per world by the API ({@code Worlds.spawn}).
     */
    public static java.util.Optional<BlockPos> findSpawn(ServerLevel level) {
        var generator = level.getChunkSource().getGenerator();
        var random = level.getChunkSource().randomState();
        int sea = level.getSeaLevel();
        for (int r = 0; r <= 2048; r += 16) {
            for (int i = -r; i <= r; i += 16) {
                int[][] spots = r == 0 ? new int[][] {{0, 0}} : new int[][] {{i, -r}, {i, r}, {-r, i}, {r, i}};
                for (int[] xz : spots) {
                    int y = generator.getBaseHeight(xz[0], xz[1], Heightmap.Types.OCEAN_FLOOR_WG, level, random);
                    if (y <= sea) {
                        continue;
                    }
                    String biome = generator.getBiomeSource().getNoiseBiome(net.minecraft.core.QuartPos.fromBlock(xz[0]),
                            net.minecraft.core.QuartPos.fromBlock(y), net.minecraft.core.QuartPos.fromBlock(xz[1]),
                            random.sampler()).unwrapKey().map(k -> k.location().getPath()).orElse("");
                    if (!biome.contains("ocean") && !biome.contains("sea")) {
                        return java.util.Optional.of(new BlockPos(xz[0], y, xz[1]));
                    }
                }
                if (r == 0) {
                    break;
                }
            }
        }
        return java.util.Optional.empty();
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
