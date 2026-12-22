package com.porcupinestudios.tardisrb.creature.sontaran;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.phys.Vec3;

/** Puts soldiers into the world. */
public final class Mustering {
    private Mustering() {}

    @Nullable
    public static Sontaran soldier(ServerLevel level, Vec3 at, ResourceLocation rank, UUID squad) {
        Sontaran s = Sontarans.SONTARAN.get().create(level);
        if (s == null) {
            return null;
        }
        s.moveTo(at.x, at.y, at.z, level.random.nextFloat() * 360, 0);
        s.finalizeSpawn(level, level.getCurrentDifficultyAt(s.blockPosition()), MobSpawnType.MOB_SUMMONED, null);
        s.setRank(rank);
        s.setSquad(squad);
        level.addFreshEntity(s);
        return s;
    }

    /** Soldiers of these ranks in a ring round a place, one squad. */
    public static List<Sontaran> squad(ServerLevel level, Vec3 at, List<ResourceLocation> ranks, UUID squad) {
        List<Sontaran> made = new ArrayList<>();
        for (int i = 0; i < ranks.size(); i++) {
            double a = 2 * Math.PI * i / ranks.size();
            double r = ranks.size() == 1 ? 0 : 1.2 + ranks.size() * 0.15;
            Vec3 spot = at.add(Mth.cos((float) a) * r, 0, Mth.sin((float) a) * r);
            Sontaran s = soldier(level, level.noCollision(Sontarans.SONTARAN.get().getSpawnAABB(spot.x, spot.y, spot.z))
                    ? spot : at, ranks.get(i), squad);
            if (s != null) {
                made.add(s);
            }
        }
        return made;
    }

    /** A squad led by the rank with the most authority that is picked at random at all, the rest drawn by weight. */
    public static List<Sontaran> squad(ServerLevel level, Vec3 at, int size, UUID squad) {
        List<ResourceLocation> ranks = new ArrayList<>();
        SontaranData.ranks().entrySet().stream().filter(e -> e.getValue().weight() > 0)
                .max(java.util.Comparator.comparingInt(e -> e.getValue().authority()))
                .ifPresent(e -> ranks.add(e.getKey()));
        while (ranks.size() < size) {
            var next = SontaranData.randomRank(level.random);
            if (next.isEmpty()) {
                break;
            }
            ranks.add(next.get());
        }
        return squad(level, at, ranks, squad);
    }
}
