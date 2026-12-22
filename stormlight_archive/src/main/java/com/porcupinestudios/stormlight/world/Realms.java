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

    /** Why a crossing failed, for the command's message. */
    public enum CrossResult {
        CROSSED, NO_REALM, NOTHING_MATCHES
    }

    /**
     * Sends a player into the other realm at the matching place, through the one mapping ({@link ShadesmarMap#toShadesmar}
     * and {@link ShadesmarMap#toRoshar}), then up to the first open block above the ground (the top of the beads in
     * Shadesmar). From any other level a player crosses into Shadesmar at Kholinar's match. Off Roshar's Shadesmar (the
     * Expanses' band and the plain between worlds) nothing in the Physical matches, so nobody crosses.
     */
    public static CrossResult cross(ServerPlayer player) {
        MinecraftServer server = player.server;
        ShadesmarMap sm = ShadesmarMap.get();
        ServerLevel target;
        net.minecraft.world.phys.Vec3 to;
        if (isShadesmar(player.level())) {
            target = roshar(server);
            to = sm.toRoshar(player.getX(), player.getY(), player.getZ());
            if (to == null) {
                return CrossResult.NOTHING_MATCHES;
            }
        } else {
            target = shadesmar(server);
            to = isRoshar(player.level()) ? sm.toShadesmar(player.getX(), player.getY(), player.getZ())
                    : sm.toShadesmar(0, player.getY(), 0);
        }
        if (target == null) {
            return CrossResult.NO_REALM;
        }
        BlockPos column = BlockPos.containing(to.x, 0, to.z);
        target.getChunk(column); // generates it, so the surface is known
        int surface = target.getHeight(Heightmap.Types.WORLD_SURFACE, column.getX(), column.getZ());
        double ty = Math.max(to.y, surface + 0.1);
        ty = Mth.clamp(ty, target.getMinBuildHeight() + 1, target.getMaxBuildHeight() - 2);
        if (!player.teleportTo(target, to.x, ty, to.z, java.util.Set.of(), player.getYRot(), player.getXRot())) {
            return CrossResult.NO_REALM;
        }
        com.porcupinestudios.stormlight.shadesmar.BeadSea.arrived(player);
        return CrossResult.CROSSED;
    }
}
