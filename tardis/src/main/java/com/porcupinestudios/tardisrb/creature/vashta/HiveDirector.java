package com.porcupinestudios.tardisrb.creature.vashta;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.phys.Vec3;

/** Sends swarms out of the hive a player stands in: how often and how big follows its strength and its anger. */
public final class HiveDirector {
    /** The library each player was last found in; counting shelves again every time would be dear. */
    private static final Map<UUID, Found> LIBRARIES = new HashMap<>();
    private static final int LIBRARY_TICKS = 200;

    private record Found(long at, Optional<Hives.Hive> hive) {}

    private HiveDirector() {}

    static void clear() {
        LIBRARIES.clear();
    }

    /** The hive whose ground {@code p} stands on. */
    public static Optional<Hives.Hive> hive(ServerPlayer p) {
        ServerLevel level = p.serverLevel();
        Optional<Hives.Hive> place = Hives.place(level, p.blockPosition());
        if (place.isPresent()) {
            return place.filter(h -> h.strength() > 0);
        }
        Optional<Hives.Hive> forest = Hives.forest(level, p.blockPosition());
        if (forest.isPresent()) {
            return forest;
        }
        long now = level.getGameTime();
        Found f = LIBRARIES.get(p.getUUID());
        if (f == null || now - f.at >= LIBRARY_TICKS || now < f.at) {
            f = new Found(now, Hives.library(level, p.blockPosition()));
            LIBRARIES.put(p.getUUID(), f);
        }
        return f.hive;
    }

    static void tick(ServerPlayer p) {
        VashtaTuning.Hive t = VashtaTuning.get().hive();
        ServerLevel level = p.serverLevel();
        if ((p.tickCount + p.getId() * 37) % t.every() != 0 || p.isSpectator() || level.getDifficulty()
                == Difficulty.PEACEFUL || !level.getGameRules().getBoolean(GameRules.RULE_DOMOBSPAWNING)) {
            return;
        }
        hive(p).ifPresent(h -> send(level, p, h));
    }

    /** Lets one swarm out near a player, if the hive has it in it. */
    static Optional<VashtaSwarm> send(ServerLevel level, ServerPlayer p, Hives.Hive hive) {
        VashtaTuning.Hive t = VashtaTuning.get().hive();
        double anger = HiveMemory.get(p.server).anger(hive.id()) / 100;
        if (level.random.nextDouble() > hive.strength() + anger) {
            return Optional.empty();
        }
        int near = level.getEntitiesOfClass(VashtaSwarm.class, p.getBoundingBox().inflate(t.far() + 8)).size();
        if (near >= Math.ceil(t.most() * Math.min(1, hive.strength() + anger))) {
            return Optional.empty();
        }
        // a hive with a pledge comes out for its enemies: at monsters in its forest, not round its friends
        Vec3 round = p.position();
        if (HiveMemory.get(p.server).spares(hive.id(), p)) {
            List<LivingEntity> foes = level.getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().inflate(t.far()),
                    e -> e instanceof Enemy && !(e instanceof VashtaSwarm) && Prey.edible(e));
            if (foes.isEmpty()) {
                return Optional.empty();
            }
            round = foes.get(level.random.nextInt(foes.size())).position();
        }
        float mass = (float) (VashtaTuning.get().swarm().mass() * (0.5 + hive.strength() + anger));
        return darkSpot(level, round, hive.library() ? 3 : t.near(), hive.library() ? t.shelfRange() : t.far())
                .map(spot -> VashtaSwarm.release(level, Vec3.atBottomCenterOf(spot), mass, hive.id()));
    }

    /** Dark ground between {@code near} and {@code far} blocks off, a few tries. */
    public static Optional<BlockPos> darkSpot(ServerLevel level, Vec3 round, double near, double far) {
        RandomSource random = level.random;
        for (int tries = 0; tries < 24; tries++) {
            double a = random.nextDouble() * Math.PI * 2, d = near + random.nextDouble() * Math.max(0, far - near);
            BlockPos.MutableBlockPos at = BlockPos.containing(round.x + Math.cos(a) * d, round.y + 4,
                    round.z + Math.sin(a) * d).mutable();
            if (!level.hasChunkAt(at)) {
                continue;
            }
            for (int i = 0; i < 10; i++, at.move(0, -1, 0)) {
                if (level.getBlockState(at).getCollisionShape(level, at).isEmpty() && level.getFluidState(at).isEmpty()
                        && level.getBlockState(at.below()).isFaceSturdy(level, at.below(),
                                net.minecraft.core.Direction.UP)) {
                    if (Shade.dark(level, at)) {
                        return Optional.of(at.immutable());
                    }
                    break;
                }
            }
        }
        return Optional.empty();
    }
}
