package com.porcupinestudios.tardisrb.creature.silence;

import com.porcupinestudios.tardisrb.TardisRB;
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * Where somebody comes round after losing time. It has to be a place they could have gone to by themselves, so the
 * search walks: from their feet over every floor, stair, ladder and through every door they can open, and only what it
 * reaches counts. Of those places it takes the likeliest one: in front of something a person would stand at, where
 * they were a few minutes ago, on along the way they were going, under a roof if they were under one, in the light;
 * and never in view of a Silent. They face what they stand at, or the way they would have come walking.
 *
 * <p>What makes a place likely is a list of {@link Taste}s; other systems add theirs with {@link #prefer}.
 */
public final class WakeSpots {
    /** Things people stand in front of: chests, crafting tables, beds, doors... */
    public static final TagKey<Block> STOPS = TagKey.create(Registries.BLOCK, TardisRB.id("silence/stops_at"));
    /** Things that stand in the way but that hands open. */
    public static final TagKey<Block> OPENS = TagKey.create(Registries.BLOCK, TardisRB.id("silence/walks_through"));

    /** One place to come round. {@code steps}: how far a walk it was. */
    public record Spot(Vec3 at, float yaw, float pitch, int steps) {}

    /** What is known about the player the search is for. {@code heading}: the way they were going, or zero. */
    public record Going(ServerPlayer player, List<BlockPos> trail, Vec3 heading, boolean roofed) {}

    /** How likely a place is, for one reason. Usually 0 to 1 times a weight from the settings. */
    @FunctionalInterface
    public interface Taste {
        double of(ServerLevel level, BlockPos at, Going going, SilenceTuning.Wake t);
    }

    private static final int CRUMBS = 24;
    /** The best places that are looked at closely (lines of sight, monsters) before it settles for less. */
    private static final int CLOSE_LOOKS = 48;
    private static final Map<UUID, Deque<BlockPos>> TRAILS = new HashMap<>();
    private static final Map<UUID, ResourceKey<Level>> TRAIL_IN = new HashMap<>();
    private static final List<Taste> TASTES = new CopyOnWriteArrayList<>(List.of(
            (level, at, g, t) -> stop(level, at) != null ? t.weights().stops() : 0,
            (level, at, g, t) -> g.trail.stream().anyMatch(c -> c.distSqr(at) < 9) ? t.weights().familiar() : 0,
            (level, at, g, t) -> t.weights().ahead() * Vec3.atBottomCenterOf(at).subtract(g.player.position()).multiply(1, 0, 1)
                    .normalize().dot(g.heading),
            (level, at, g, t) -> level.canSeeSky(at) != g.roofed ? t.weights().shelter() : 0,
            (level, at, g, t) -> t.weights().light() * level.getMaxLocalRawBrightness(at) / 15));

    private WakeSpots() {}

    /** Adds a reason for a place to be likely, or unlikely (below 0). */
    public static void prefer(Taste taste) {
        TASTES.add(taste);
    }

    // ------------------------------------------------------------------ where they have been

    /** Remembers where players walk, roughly: a few minutes of it, never saved. */
    static void track(ServerPlayer p) {
        if ((p.tickCount + p.getId()) % 40 != 0 || !p.onGround() || LostTime.gone(p)) {
            return;
        }
        Deque<BlockPos> trail = TRAILS.computeIfAbsent(p.getUUID(), u -> new ArrayDeque<>());
        if (TRAIL_IN.put(p.getUUID(), p.level().dimension()) != p.level().dimension()) {
            trail.clear();
        }
        BlockPos at = p.blockPosition();
        if (trail.isEmpty() || trail.getLast().distSqr(at) > 16) {
            trail.add(at);
            if (trail.size() > CRUMBS) {
                trail.removeFirst();
            }
        }
    }

    private static Going going(ServerPlayer p) {
        List<BlockPos> trail = TRAIL_IN.get(p.getUUID()) == p.level().dimension()
                ? List.copyOf(TRAILS.get(p.getUUID())) : List.of();
        Vec3 heading = Vec3.ZERO;
        if (trail.size() > 1) {
            BlockPos before = trail.get(Math.max(0, trail.size() - 3));
            Vec3 way = p.position().subtract(Vec3.atBottomCenterOf(before)).multiply(1, 0, 1);
            heading = way.lengthSqr() < 9 ? Vec3.ZERO : way.normalize();
        }
        return new Going(p, trail, heading, !p.level().canSeeSky(p.blockPosition()));
    }

    static void drop(ServerPlayer p) {
        TRAILS.remove(p.getUUID());
        TRAIL_IN.remove(p.getUUID());
    }

    static void clear() {
        TRAILS.clear();
        TRAIL_IN.clear();
    }

    // ------------------------------------------------------------------ the search

    /** Every place in walking reach, in the order it is reached; {@code from} is the index of the step before. */
    private static final class Walk {
        final List<BlockPos> at = new ArrayList<>();
        final List<Integer> from = new ArrayList<>();
        final List<Integer> steps = new ArrayList<>();
        final Long2IntOpenHashMap known = new Long2IntOpenHashMap();

        void add(BlockPos pos, int before) {
            if (known.putIfAbsent(pos.asLong(), at.size()) == known.defaultReturnValue()) {
                at.add(pos);
                from.add(before);
                steps.add(before < 0 ? 0 : steps.get(before) + 1);
            }
        }
    }

    private static Walk walk(ServerLevel level, BlockPos start, SilenceTuning.Wake t) {
        Walk w = new Walk();
        w.known.defaultReturnValue(-1);
        for (int y = 1; y >= -4 && w.at.isEmpty(); y--) {
            if (stands(level, start.above(y))) {
                w.add(start.above(y), -1);
            }
        }
        double most = t.maxDistance() * t.maxDistance();
        for (int i = 0; i < w.at.size() && i < t.search(); i++) {
            BlockPos a = w.at.get(i);
            for (Direction d : Direction.Plane.HORIZONTAL) {
                BlockPos side = a.relative(d);
                if (side.distSqr(start) > most || !level.isLoaded(side)) {
                    continue;
                }
                if (stands(level, side)) {
                    w.add(side, i);
                } else if (open(level, a.above(2)) && stands(level, side.above())) {
                    w.add(side.above(), i);
                } else if (open(level, side) && open(level, side.above())) {
                    for (int y = 1; y <= 3; y++) {
                        BlockPos down = side.below(y);
                        if (stands(level, down)) {
                            w.add(down, i);
                        }
                        if (!open(level, down)) {
                            break;
                        }
                    }
                }
            }
            for (BlockPos rung : List.of(a.above(), a.below())) {
                if ((climbs(level, rung) || climbs(level, a)) && stands(level, rung) && rung.distSqr(start) <= most) {
                    w.add(rung, i);
                }
            }
        }
        return w;
    }

    private static boolean climbs(ServerLevel level, BlockPos pos) {
        return level.getBlockState(pos).is(BlockTags.CLIMBABLE);
    }

    /** Whether a body fits through a block's space. */
    private static boolean open(ServerLevel level, BlockPos pos) {
        BlockState s = level.getBlockState(pos);
        if (!s.getFluidState().isEmpty() || s.is(BlockTags.FIRE)) {
            return false;
        }
        if (s.is(OPENS) || s.is(BlockTags.CLIMBABLE)) {
            return true;
        }
        VoxelShape shape = s.getCollisionShape(level, pos);
        // a carpet or a layer of snow is no obstacle
        return shape.isEmpty() || shape.max(Direction.Axis.Y) <= 0.2;
    }

    /** Whether somebody can be here on foot: room for them, and a floor or a rung under them. */
    private static boolean stands(ServerLevel level, BlockPos pos) {
        return open(level, pos) && open(level, pos.above())
                && (floor(level, pos) >= 0 || climbs(level, pos) || climbs(level, pos.below()));
    }

    /** How high above the block below its floor is (0 to 1), or -1 with none to stand on. */
    private static double floor(ServerLevel level, BlockPos pos) {
        BlockState s = level.getBlockState(pos.below());
        VoxelShape shape = s.getCollisionShape(level, pos.below());
        if (shape.isEmpty() || s.is(OPENS) || s.is(BlockTags.CLIMBABLE) || hot(s)) {
            return -1;
        }
        double top = shape.max(Direction.Axis.Y);
        return top <= 0.2 || top > 1 ? -1 : top;
    }

    private static boolean hot(BlockState s) {
        return s.is(BlockTags.CAMPFIRES) || s.is(net.minecraft.world.level.block.Blocks.MAGMA_BLOCK)
                || s.is(net.minecraft.world.level.block.Blocks.CACTUS);
    }

    /** What somebody standing here stands at, or null. */
    private static BlockPos stop(ServerLevel level, BlockPos at) {
        for (Direction d : Direction.Plane.HORIZONTAL) {
            for (int y = 0; y <= 1; y++) {
                BlockPos b = at.relative(d).above(y);
                if (level.getBlockState(b).is(STOPS)) {
                    return b;
                }
            }
        }
        return null;
    }

    /** Finds a player a place to come round, out of sight of all these Silents, or null if they are shut in. */
    public static Spot find(ServerPlayer p, Collection<SilentEntity> silents) {
        ServerLevel level = p.serverLevel();
        SilenceTuning.Wake t = SilenceTuning.get().wake();
        List<SilentEntity> avoid = silents.stream().filter(s -> s.isAlive()
                && s.distanceToSqr(p) < Mth.square(t.maxDistance() + SilenceTuning.get().sight().range())).toList();
        Going going = going(p);
        Walk w = walk(level, p.blockPosition(), t);
        double[] score = new double[w.at.size()];
        List<Integer> far = new ArrayList<>();
        List<Integer> near = new ArrayList<>();
        for (int i = 1; i < score.length; i++) {
            BlockPos at = w.at.get(i);
            double d = at.distToCenterSqr(p.position());
            // never on a rung, in a doorway or where a step would be a fall
            if (d < 9 || floor(level, at) < 0 || !level.getBlockState(at).getCollisionShape(level, at).isEmpty()
                    || !level.getBlockState(at.above()).getCollisionShape(level, at.above()).isEmpty()) {
                continue;
            }
            score[i] = p.getRandom().nextDouble() * t.weights().chance();
            for (Taste taste : TASTES) {
                score[i] += taste.of(level, at, going, t);
            }
            (d >= t.minDistance() * t.minDistance() ? far : near).add(i);
        }
        Comparator<Integer> best = Comparator.comparingDouble(i -> -score[i]);
        far.sort(best);
        // shut in a small place: as far off as it goes
        near.sort(Comparator.comparingDouble(i -> -w.at.get(i).distToCenterSqr(p.position())));
        for (List<Integer> places : List.of(far, near)) {
            int looks = 0;
            for (int i : places) {
                if (looks++ >= CLOSE_LOOKS) {
                    break;
                }
                if (quiet(level, w.at.get(i), avoid, t)) {
                    return spot(level, w, i);
                }
            }
        }
        return null;
    }

    /** Whether nothing there would spoil it: no Silent near or in sight, no monster about. */
    private static boolean quiet(ServerLevel level, BlockPos at, List<SilentEntity> avoid, SilenceTuning.Wake t) {
        Vec3 eye = Vec3.atBottomCenterOf(at).add(0, 1.62, 0);
        for (SilentEntity s : avoid) {
            for (double h : new double[] {0.9, 0.5}) {
                if (level.clip(new ClipContext(eye, s.position().add(0, s.getBbHeight() * h, 0),
                        ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, s)).getType() == HitResult.Type.MISS) {
                    return false;
                }
            }
        }
        return level.getEntitiesOfClass(Monster.class, new AABB(at).inflate(t.apart()), Monster::isAlive).isEmpty();
    }

    private static Spot spot(ServerLevel level, Walk w, int i) {
        BlockPos at = w.at.get(i);
        Vec3 feet = Vec3.atBottomCenterOf(at).add(0, floor(level, at) - 1, 0);
        BlockPos stop = stop(level, at);
        Vec3 look;
        float pitch = 0;
        if (stop != null) {
            look = Vec3.atCenterOf(stop).subtract(feet);
            pitch = stop.getY() == at.getY() ? 35 : 5;
        } else {
            int before = i;
            for (int n = 0; n < 4 && w.from.get(before) >= 0; n++) {
                before = w.from.get(before);
            }
            look = Vec3.atBottomCenterOf(at).subtract(Vec3.atBottomCenterOf(w.at.get(before)));
        }
        return new Spot(feet, (float) (Mth.atan2(look.z, look.x) * Mth.RAD_TO_DEG) - 90, pitch, w.steps.get(i));
    }
}
