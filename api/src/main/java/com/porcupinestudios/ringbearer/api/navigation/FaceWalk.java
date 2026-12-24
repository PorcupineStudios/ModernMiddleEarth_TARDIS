package com.porcupinestudios.ringbearer.api.navigation;

import javax.annotation.Nullable;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;

/**
 * Moves a flat thing over the faces of blocks: across the ground, up a wall it comes to, over its top, down the far
 * side, along a ceiling. For what has no body to speak of and lies against whatever it is on (Stormlight's Cryptics in
 * Roshar); a body with legs uses {@link SurfaceWalker}. The same walk lays the lines of a drawing over corners on the
 * client, so a figure bends round an edge the way the thing itself does.
 *
 * <p>Pure: blocks are cubes that are there or not ({@link Solid}).
 */
public final class FaceWalk {
    /** Which blocks can be lain on; each is taken to fill its cube. */
    @FunctionalInterface
    public interface Solid {
        boolean at(int x, int y, int z);
    }

    /** A place on a face: a point in the face's plane, the way the face looks, and a unit direction along it. */
    public record Spot(Vec3 at, Direction face, Vec3 heading) {
        public Vec3 out() {
            return normal(face);
        }
    }

    private static final double EPS = 1e-5;

    private FaceWalk() {
    }

    public static Vec3 normal(Direction face) {
        return new Vec3(face.getStepX(), face.getStepY(), face.getStepZ());
    }

    private static double part(Vec3 v, int axis) {
        return axis == 0 ? v.x : axis == 1 ? v.y : v.z;
    }

    private static Vec3 with(Vec3 v, int axis, double value) {
        return new Vec3(axis == 0 ? value : v.x, axis == 1 ? value : v.y, axis == 2 ? value : v.z);
    }

    private static Direction toward(int axis, boolean up) {
        return Direction.fromAxisAndDirection(axis == 0 ? Direction.Axis.X : axis == 1 ? Direction.Axis.Y : Direction.Axis.Z,
                up ? Direction.AxisDirection.POSITIVE : Direction.AxisDirection.NEGATIVE);
    }

    private static boolean solid(Solid world, Vec3 p) {
        return world.at((int) Math.floor(p.x), (int) Math.floor(p.y), (int) Math.floor(p.z));
    }

    /** Whether there is a block under it and none over it. */
    public static boolean holds(Solid world, Vec3 at, Direction face) {
        Vec3 n = normal(face);
        return solid(world, at.subtract(n.scale(0.5))) && !solid(world, at.add(n.scale(0.5)));
    }

    /** A direction as it is once what it lies on has turned from one face to another: carried round the edge between them. */
    public static Vec3 turned(Vec3 v, Direction from, Direction to) {
        if (from == to) {
            return v;
        }
        Vec3 a = normal(from);
        Vec3 b = normal(to);
        if (to == from.getOpposite()) {
            return v.subtract(a.scale(2 * v.dot(a))); // no one edge between them: what lies along both stays
        }
        double out = v.dot(a);
        double over = v.dot(b);
        return v.subtract(a.scale(out)).subtract(b.scale(over)).add(b.scale(out)).subtract(a.scale(over));
    }

    /** Along a face, or null where it points straight at it. */
    @Nullable
    public static Vec3 along(Vec3 v, Direction face) {
        Vec3 n = normal(face);
        Vec3 flat = v.subtract(n.scale(v.dot(n)));
        return flat.lengthSqr() < 1e-10 ? null : flat.normalize();
    }

    /** Goes a distance straight on over the faces, up at a wall and down over an edge. The heading must lie along the face. */
    public static Spot go(Solid world, Spot from, double distance) {
        Vec3 at = from.at;
        Direction face = from.face;
        Vec3 way = from.heading;
        double left = distance;
        for (int turns = 0; left > 1e-9 && turns < 64; turns++) {
            int up = face.getAxis().ordinal();
            // the nearest side of the square it is on
            int axis = -1;
            double reach = left;
            for (int a = 0; a < 3; a++) {
                double d = part(way, a);
                if (a == up || Math.abs(d) < 1e-9) {
                    continue;
                }
                double p = part(at, a);
                double edge = d > 0 ? Math.floor(p) + 1 : Math.ceil(p) - 1;
                double t = Math.max(0, (edge - p) / d);
                if (t < reach) {
                    reach = t;
                    axis = a;
                }
            }
            at = at.add(way.scale(reach));
            left -= reach;
            if (axis < 0) {
                break;
            }
            boolean ahead = part(way, axis) > 0;
            at = with(at, axis, Math.rint(part(at, axis)));
            Vec3 over = with(at, axis, part(at, axis) + (ahead ? 0.5 : -0.5));
            // the other way along the face it must be inside its square, not on its side
            int other = 3 - axis - up;
            double q = part(at, other);
            if (Math.abs(q - Math.rint(q)) < EPS) {
                double in = part(way, other) >= 0 ? EPS : -EPS;
                over = with(over, other, Math.rint(q) + in);
            }
            Vec3 n = normal(face);
            Direction next;
            if (solid(world, over.add(n.scale(0.5)))) {
                next = toward(axis, !ahead); // a wall: up it
            } else if (solid(world, over.subtract(n.scale(0.5)))) {
                at = with(at, axis, part(at, axis) + (ahead ? EPS : -EPS)); // the next block, level with this
                continue;
            } else {
                next = toward(axis, ahead); // an edge: over it
            }
            way = turned(way, face, next);
            // onto the new face, clear of the edge
            at = at.add(normal(face).scale(next == toward(axis, !ahead) ? EPS : -EPS));
            face = next;
            Vec3 flat = along(way, face);
            way = flat == null ? way : flat;
        }
        return new Spot(at, face, way);
    }

    /**
     * The nearest place on any face to a point, no farther than {@code reach} (under 2), or null. A face that looks the
     * way of {@code rather} counts as a little nearer, so what is at an edge keeps to the face it is on.
     */
    @Nullable
    public static Spot nearest(Solid world, Vec3 to, double reach, Direction rather) {
        Spot best = null;
        double least = reach;
        int bx = (int) Math.floor(to.x);
        int by = (int) Math.floor(to.y);
        int bz = (int) Math.floor(to.z);
        int r = (int) Math.ceil(reach);
        for (int x = bx - r; x <= bx + r; x++) {
            for (int y = by - r; y <= by + r; y++) {
                for (int z = bz - r; z <= bz + r; z++) {
                    if (!world.at(x, y, z)) {
                        continue;
                    }
                    for (Direction d : Direction.values()) {
                        if (world.at(x + d.getStepX(), y + d.getStepY(), z + d.getStepZ())) {
                            continue;
                        }
                        Vec3 p = new Vec3(inside(to.x, x), inside(to.y, y), inside(to.z, z));
                        int axis = d.getAxis().ordinal();
                        int[] cell = {x, y, z};
                        p = with(p, axis, cell[axis] + (d.getAxisDirection() == Direction.AxisDirection.POSITIVE ? 1 : 0));
                        double far = p.distanceTo(to) - (d == rather ? 0.06 : 0);
                        if (far < least) {
                            least = far;
                            Vec3 way = along(new Vec3(0.3, 0.9, 0.3), d);
                            best = new Spot(p, d, way == null ? new Vec3(1, 0, 0) : way);
                        }
                    }
                }
            }
        }
        return best;
    }

    private static double inside(double v, int cell) {
        return Math.max(cell + EPS, Math.min(cell + 1 - EPS, v));
    }
}
