package com.porcupinestudios.stormlight.entity;

import com.porcupinestudios.stormlight.weather.Highstorms;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

/**
 * Cremlings pour out after a highstorm (canon: they are called "storm's leavings", hide in cracks and burrows, and Kaladin
 * sees one come out after a highstorm, TWoK 2; the swarms are our guess). In the riddens, when the storm itself has passed and only its thinning rain is left, cremlings come up out of the
 * rock round players in country cremlings live in, until there are swarm_cap of them about. Numbers:
 * creature/cremling_swarm.json.
 */
public final class CremlingSwarms {
    private static final CreatureStats STATS = CreatureStats.load("cremling_swarm");

    private CremlingSwarms() {
    }

    public static void register() {
        NeoForge.EVENT_BUS.addListener(CremlingSwarms::playerTick);
    }

    private static void playerTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || player.isSpectator()
                || (player.tickCount >> 1) % (int) STATS.get("check_ticks") != 0) {
            return;
        }
        ServerLevel level = player.serverLevel();
        var p = Highstorms.at(level, player.getX(), player.getZ());
        var walls = p == null ? null : com.porcupinestudios.ringbearer.api.weather.Weathers.settings(level).stormWalls;
        if (p != null && walls != null && !p.inStorm(walls)) {
            swarm(level, player.blockPosition(), player.getRandom());
        }
    }

    /** Whether cremlings live where {@code pos} is (its biome spawns them). */
    public static boolean cremlingCountry(ServerLevel level, BlockPos pos) {
        return level.getBiome(pos).value().getMobSettings().getMobs(MobCategory.AMBIENT).unwrap().stream()
                .anyMatch(d -> d.type == SAEntities.CREMLING.get());
    }

    /** Brings cremlings up out of the rock round {@code centre}, up to the cap; how many came. */
    public static int swarm(ServerLevel level, BlockPos centre, RandomSource random) {
        return cremlingCountry(level, centre) ? spawnAround(level, centre, random) : 0;
    }

    /** Cremlings up out of the rock round {@code centre} (wherever it is), up to the cap; how many came. */
    public static int spawnAround(ServerLevel level, BlockPos centre, RandomSource random) {
        double r = STATS.get("radius");
        int about = level.getEntitiesOfClass(Cremling.class, new AABB(centre).inflate(r, 8, r)).size();
        int room = (int) STATS.get("swarm_cap") - about;
        int spawned = 0;
        for (int i = 0; i < Math.min(room, (int) STATS.get("batch")); i++) {
            double a = random.nextDouble() * Math.PI * 2, d = STATS.get("min_distance") + random.nextDouble() * (r - STATS.get("min_distance"));
            BlockPos col = centre.offset((int) Math.round(Math.cos(a) * d), 0, (int) Math.round(Math.sin(a) * d));
            if (!level.hasChunkAt(col)) {
                continue;
            }
            BlockPos at = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, col);
            if (Math.abs(at.getY() - centre.getY()) > 8 || !level.getBlockState(at.below()).isFaceSturdy(level, at.below(), Direction.UP)
                    || !level.getFluidState(at).isEmpty()) {
                continue;
            }
            Cremling c = SAEntities.CREMLING.get().create(level);
            if (c != null) {
                c.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, random.nextFloat() * 360, 0);
                c.finalizeSpawn(level, level.getCurrentDifficultyAt(at), MobSpawnType.EVENT, null);
                level.addFreshEntity(c);
                spawned++;
            }
        }
        return spawned;
    }
}
