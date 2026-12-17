package com.porcupinestudios.stormlight.entity.fauna;

import com.porcupinestudios.stormlight.world.Realms;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.LevelTickEvent;

/**
 * Chasmfiends come by their own rule, not the biome lists: rare, one in a wide stretch of chasms, born out of sight on
 * a chasm floor of the Shattered Plains with room for its body. Numbers in {@code fauna/chasmfiend.json}
 * ({@code spawn_*}).
 */
public final class ChasmfiendSpawner {
    private ChasmfiendSpawner() {
    }

    static void register() {
        NeoForge.EVENT_BUS.addListener((LevelTickEvent.Post e) -> {
            if (e.getLevel() instanceof ServerLevel level) {
                tick(level);
            }
        });
    }

    private static void tick(ServerLevel level) {
        FaunaTuning t = Chasmfiend.T;
        int every = t.ticks("spawn_interval", 1200);
        if (level.getGameTime() % every != 0 || !Realms.isRoshar(level)
                || !level.getGameRules().getBoolean(GameRules.RULE_DOMOBSPAWNING)) {
            return;
        }
        for (ServerPlayer p : level.players()) {
            if (p.isSpectator() || level.random.nextDouble() > t.num("spawn_chance", 0.25)) {
                continue;
            }
            double room = t.num("spawn_spacing", 160);
            if (!level.getEntitiesOfClass(Chasmfiend.class, new AABB(p.blockPosition()).inflate(room)).isEmpty()) {
                continue;
            }
            trySpawnNear(level, p.blockPosition(), t);
        }
    }

    /** One try at a chasm floor 48-112 blocks from a place; whether one came. */
    public static boolean trySpawnNear(ServerLevel level, BlockPos near, FaunaTuning t) {
        var rnd = level.random;
        double a = rnd.nextDouble() * Math.PI * 2;
        double r = t.num("spawn_min", 48) + rnd.nextDouble() * (t.num("spawn_max", 112) - t.num("spawn_min", 48));
        int x = Mth.floor(near.getX() + Math.cos(a) * r);
        int z = Mth.floor(near.getZ() + Math.sin(a) * r);
        int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
        BlockPos pos = new BlockPos(x, y, z);
        if (!level.hasChunkAt(pos) || !level.getBiome(pos).unwrapKey()
                .map(k -> k.location().getPath().equals("shattered_plains_chasm")).orElse(false)) {
            return false;
        }
        Chasmfiend fiend = Fauna.CHASMFIEND.get().create(level);
        if (fiend == null) {
            return false;
        }
        boolean young = rnd.nextDouble() < t.num("spawn_young_share", 0.3);
        double scale = young ? 0.45 + rnd.nextDouble() * 0.25 : 0.85 + rnd.nextDouble() * 0.25;
        fiend.moveTo(x + 0.5, y, z + 0.5, rnd.nextFloat() * 360, 0);
        fiend.setSize(scale);
        if (!level.noCollision(fiend) || level.containsAnyLiquid(fiend.getBoundingBox())) {
            return false; // no room for its body here
        }
        fiend.finalizeSpawn(level, level.getCurrentDifficultyAt(pos), MobSpawnType.NATURAL, null);
        level.addFreshEntity(fiend);
        return true;
    }
}
