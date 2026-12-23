package com.porcupinestudios.stormlight.entity.spren;

import com.porcupinestudios.ringbearer.api.navigation.FaceWalk;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * How a Cryptic gets about in Roshar: flat on the faces of blocks ({@link FaceWalk}), over the ground, up walls, over
 * their tops and along ceilings, after its companion or from place to place. Steers on the server; the static parts are
 * also what the client lays its pattern on.
 */
public final class SprenGlide {
    private static final double REACH = 0.7; // how far off a face it still takes hold of it

    private final RadiantSpren spren;
    private boolean holding;
    private boolean following;
    private Vec3 way = new Vec3(1, 0, 0);
    private double speed;
    @Nullable
    private Vec3 goal;
    private int until;

    SprenGlide(RadiantSpren spren) {
        this.spren = spren;
    }

    /** Whether it is on something; if not, it falls. */
    boolean holding() {
        return holding;
    }

    void letGo() {
        holding = false;
    }

    /** The blocks a pattern can lie on: those that nearly fill their cube. Slabs and stairs count, fences and snow don't. */
    public static FaceWalk.Solid solid(Level level) {
        BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
        return (x, y, z) -> {
            at.set(x, y, z);
            if (!level.isLoaded(at)) {
                return false;
            }
            BlockState state = level.getBlockState(at);
            if (state.isAir()) {
                return false;
            }
            if (state.isCollisionShapeFullBlock(level, at)) {
                return true;
            }
            VoxelShape shape = state.getCollisionShape(level, at);
            if (shape.isEmpty()) {
                return false;
            }
            var box = shape.bounds();
            return box.getXsize() >= 0.5 && box.getYsize() >= 0.5 && box.getZsize() >= 0.5;
        };
    }

    /**
     * How far the real surface is from the cube's face there, along the way it looks: under it on a slab, over it where a
     * carpet or a little snow lies on the block.
     */
    public static double lift(Level level, Vec3 at, Direction face) {
        Vec3 n = FaceWalk.normal(face);
        BlockPos under = BlockPos.containing(at.subtract(n.scale(0.5)));
        BlockState block = level.getBlockState(under);
        double off = 0;
        if (!block.isCollisionShapeFullBlock(level, under)) {
            VoxelShape shape = block.getCollisionShape(level, under);
            if (!shape.isEmpty()) {
                off = face.getAxisDirection() == Direction.AxisDirection.POSITIVE ? shape.max(face.getAxis()) - 1 : -shape.min(face.getAxis());
            }
        }
        if (face == Direction.UP && off == 0) {
            BlockPos on = under.above();
            BlockState layer = level.getBlockState(on);
            if (!layer.isAir() && layer.getFluidState().isEmpty()) {
                VoxelShape shape = layer.getShape(level, on);
                if (!shape.isEmpty() && shape.bounds().getXsize() == 1 && shape.bounds().getZsize() == 1 && shape.max(Direction.Axis.Y) < 0.5) {
                    off = shape.max(Direction.Axis.Y);
                }
            }
        }
        return off;
    }

    void tick() {
        Level level = spren.level();
        FaceWalk.Solid solid = solid(level);
        Direction face = spren.face();
        if (!holding || !FaceWalk.holds(solid, spren.position(), face)) {
            var spot = FaceWalk.nearest(solid, spren.position(), REACH, face);
            holding = spot != null;
            if (spot == null) {
                spren.lie(spren.position(), Direction.UP);
                return;
            }
            spren.lie(spot.at(), spot.face());
            Vec3 along = FaceWalk.along(way, spot.face());
            way = along == null ? spot.heading() : along;
            face = spot.face();
        }
        spren.setDeltaMovement(Vec3.ZERO);
        double fast = steer(solid);
        speed += (fast - speed) * 0.2;
        if (goal != null && speed > 0.002) {
            way = heading(goal.subtract(spren.position()), face);
        }
        if (speed > 0.002) {
            var to = FaceWalk.go(solid, new FaceWalk.Spot(spren.position(), face, way), speed);
            way = to.heading();
            spren.lie(to.at(), to.face());
        }
    }

    /** Picks where to go, and returns how fast. */
    private double steer(FaceWalk.Solid solid) {
        Player player = spren.companion();
        if (player != null) {
            double gap = spren.position().distanceTo(player.position());
            if (gap > SprenTuning.num("follow_far", 5)) {
                following = true;
            } else if (gap < SprenTuning.num("follow_near", 2.5)) {
                following = false;
            }
            if (following) {
                goal = player.position();
                until = 0;
                return SprenTuning.num("glide_speed", 0.14) * Math.max(1, Math.min(2.2, gap / 5));
            }
        }
        if (--until <= 0) { // a while still, a while on the move
            boolean rest = goal != null;
            until = (int) SprenTuning.num("wander_ticks", 60) / 2 + spren.getRandom().nextInt((int) SprenTuning.num("wander_ticks", 60) + 1);
            double r = player != null ? 1.5 : SprenTuning.num("wander_radius", 6);
            Vec3 round = player != null ? player.position() : spren.home();
            goal = rest ? null : round.add((spren.getRandom().nextDouble() * 2 - 1) * r, (spren.getRandom().nextDouble() * 2 - 0.6) * r * 0.5,
                    (spren.getRandom().nextDouble() * 2 - 1) * r);
        }
        return goal == null || goal.distanceToSqr(spren.position()) < 0.3 ? 0 : SprenTuning.num("glide_wander_speed", 0.05);
    }

    /** The way to turn toward something: along the face; on a wall, up when it lies behind the wall and down when it is before it. */
    private Vec3 heading(Vec3 to, Direction face) {
        Vec3 want = to;
        if (face.getAxis().isHorizontal()) {
            want = want.add(0, -to.dot(FaceWalk.normal(face)) * 1.5, 0);
        }
        Vec3 along = FaceWalk.along(want, face);
        if (along == null) {
            return way;
        }
        Vec3 eased = FaceWalk.along(way.add(along.subtract(way).scale(0.25)), face);
        return eased == null ? along : eased;
    }
}
