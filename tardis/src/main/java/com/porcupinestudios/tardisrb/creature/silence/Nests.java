package com.porcupinestudios.tardisrb.creature.silence;

import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;

/** Nests: the loaded filter cores, filling them with sleepers, and what breaking one does. */
public final class Nests {
    private static final Map<Level, Set<BlockPos>> CORES = new WeakHashMap<>();

    private Nests() {}

    public static void set(Level level, BlockPos pos, boolean there) {
        Set<BlockPos> set = CORES.computeIfAbsent(level, l -> new HashSet<>());
        if (there) {
            set.add(pos.immutable());
        } else {
            set.remove(pos);
        }
    }

    /** Whether a place is within a nest's reach. */
    public static boolean near(Level level, Vec3 at) {
        Set<BlockPos> set = CORES.get(level);
        double r = SilenceTuning.get().nest().reach();
        return set != null && set.stream().anyMatch(p -> p.closerToCenterThan(at, r));
    }

    /** How many Silents a core has. */
    public static int count(ServerLevel level, BlockPos core) {
        return (int) SilentEntity.in(level).stream().filter(s -> s.isAlive() && core.equals(s.nest())).count();
    }

    /** The block a Silent can hang from straight above {@code from}, or null (room to hang, 4 to 12 up). */
    static BlockPos ceilingOver(ServerLevel level, BlockPos from) {
        for (int y = 0; y < 13; y++) {
            BlockPos p = from.above(y);
            if (!level.getBlockState(p).getCollisionShape(level, p).isEmpty()) {
                return y >= 4 && level.getBlockState(p).isFaceSturdy(level, p, Direction.DOWN) ? p : null;
            }
        }
        return null;
    }

    /** Adds one sleeper to a nest, out of everyone's sight. Gives it, or null if there was no room this time. */
    public static SilentEntity addSleeper(ServerLevel level, BlockPos core) {
        RandomSource r = level.random;
        int radius = SilenceTuning.get().nest().radius();
        for (int i = 0; i < 40; i++) {
            BlockPos at = core.offset(r.nextInt(radius * 2 + 1) - radius, r.nextInt(5) - 1,
                    r.nextInt(radius * 2 + 1) - radius);
            if (!level.isLoaded(at) || !level.getBlockState(at).isAir()) {
                continue;
            }
            BlockPos ceiling = ceilingOver(level, at);
            if (ceiling == null) {
                continue;
            }
            Vec3 spot = Vec3.atBottomCenterOf(ceiling.below(3));
            // in the core's own hall, not in a cave beside it
            if (level.clip(new ClipContext(Vec3.atCenterOf(core).add(0, 1.2, 0), spot.add(0, 1, 0),
                    ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, CollisionContext.empty())).getType()
                    != HitResult.Type.MISS) {
                continue;
            }
            SilentEntity s = Silence.SILENT.get().create(level);
            if (s == null) {
                return null;
            }
            s.setYRot(r.nextFloat() * 360);
            s.roost(ceiling);
            if (!level.noCollision(s) || !level.getEntitiesOfClass(SilentEntity.class,
                    s.getBoundingBox().inflate(0.6)).isEmpty() || Perception.spotSeen(level, spot, 48)) {
                continue;
            }
            s.setNest(core);
            s.finalizeSpawn(level, level.getCurrentDifficultyAt(ceiling), MobSpawnType.STRUCTURE, null);
            level.addFreshEntity(s);
            return s;
        }
        return null;
    }

    /** A core was broken: its Silents wake with nowhere to go, and the haunting it caused is over. */
    public static void broken(ServerLevel level, BlockPos core) {
        set(level, core, false);
        double reach = SilenceTuning.get().nest().reach();
        ServerPlayer nearest = null;
        for (ServerPlayer p : level.players()) {
            if (core.closerToCenterThan(p.position(), reach)) {
                SilenceMemory m = Silence.memory(p);
                m.attention = 0;
                if (!p.isCreative() && !p.isSpectator()
                        && (nearest == null || core.distToCenterSqr(p.position())
                                < core.distToCenterSqr(nearest.position()))) {
                    nearest = p;
                }
            }
        }
        for (SilentEntity s : Set.copyOf(SilentEntity.in(level))) {
            if (core.equals(s.nest())) {
                s.setNest(null);
                s.wake();
                if (nearest != null) {
                    s.setTarget(nearest);
                }
            }
        }
    }
}
