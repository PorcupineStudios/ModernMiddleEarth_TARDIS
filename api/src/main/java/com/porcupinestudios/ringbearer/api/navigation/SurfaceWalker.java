package com.porcupinestudios.ringbearer.api.navigation;

import org.joml.Vector3d;

/**
 * Keeps a climbing body on the rock whichever way the rock faces: a floor, a slope, a wall, a ceiling, and the bumps,
 * ledges and steps between them. Each tick it moves the body's middle along the surface, then feels the rock round it
 * with a spread of rays (down under its belly, slanted ahead, behind and to each side, and straight ahead) and turns
 * its up toward the average of the faces they hit, nearer ones counting more, the way wall-walking spiders do it (PhilS94's
 * spider, Sumo Digital's Spyder). A wall ahead turns it up onto the wall, rock falling away under its front turns it
 * over the edge, and a step shallower than the spread reads as a slope, so it flows over ledges instead of jolting.
 * Its middle is held {@code height} off the plane through the points the rays hit.
 *
 * <p>Pure Java (any {@link RoutePlanner.Voxels}), so the game, the offline course tools and tests share it. The body's
 * orientation comes out as Minecraft yaw plus pitch and roll about its tilt centre ({@link #yaw}, {@link #pitch},
 * {@link #roll}), which is how the rig ({@code RigState}, {@code RigPose}) tilts a body; each is kept continuous with
 * the last tick (a body going from a wall onto a ceiling pitches on past 90 degrees rather than flipping its yaw).
 */
public final class SurfaceWalker {
    /** Its middle (the tilt centre), world blocks. */
    public final Vector3d centre = new Vector3d();
    /** Away from the rock it holds (its back faces this way), unit. */
    public final Vector3d up = new Vector3d(0, 1, 0);
    /** Its heading along the rock, unit, square to {@link #up}. */
    public final Vector3d forward = new Vector3d(0, 0, 1);
    /** How far its middle stays off the rock, blocks. */
    public double height;
    /** How far round its middle it feels the rock, blocks (about half its body's length). */
    public double reach;
    /** The most its up turns a tick, radians. */
    public double tiltRate = Math.toRadians(5);
    /** The most its heading turns a tick toward where it is going, radians. */
    public double turnRate = Math.toRadians(4);
    /**
     * Rock rising less than this over the plane it stands on is stepped over (its legs take it), not climbed: the
     * side of a boulder doesn't tip a big body onto its side. Blocks.
     */
    public double step;
    /** How far it has pitched over an edge with nothing under it, radians (it gives up past 150 degrees). */
    private double wrapped;
    /**
     * How far under its middle its body reaches, as a share of {@link #height}: rock that rises above that line anywhere
     * along its length (a step's corner, a boulder under its belly) lifts it off the rock until its body clears it. 0
     * turns that off.
     */
    public double belly = 0.5;
    /** The most that lift changes a tick, blocks. */
    public double liftRate = 0.2;
    /** How far it is held off the rock past its height this tick, blocks. */
    public double lifted;
    /** Rays that hit rock this tick (0: it has nothing to hold). */
    public int held;
    /** Minecraft yaw, pitch (nose up) and roll (its left side over), degrees, continuous tick to tick. */
    public float yaw;
    public float pitch;
    public float roll;

    public SurfaceWalker(double height, double reach) {
        this.height = height;
        this.reach = reach;
    }

    /** Places it at {@code centre} on rock facing {@code up}, heading as near {@code heading} as the rock allows. */
    public void place(Vector3d at, Vector3d upDir, Vector3d heading) {
        centre.set(at);
        up.set(upDir).normalize();
        forward.set(heading).sub(new Vector3d(up).mul(up.dot(heading)));
        if (forward.lengthSquared() < 1e-9) {
            forward.set(perpendicular(up));
        }
        forward.normalize();
        orient(true);
    }

    /**
     * One tick: turns toward {@code toward} (world; null keeps its heading) as it lies along the rock, moves
     * {@code speed} blocks along it, then feels the rock and settles onto it. Returns whether it holds any rock.
     */
    public boolean step(RoutePlanner.Voxels v, Vector3d toward, double speed) {
        if (toward != null) {
            Vector3d t = new Vector3d(toward).sub(new Vector3d(up).mul(up.dot(toward)));
            if (t.lengthSquared() > 1e-9) {
                t.normalize();
                double ang = Math.acos(clamp(forward.dot(t), -1, 1));
                if (ang > 1e-6) {
                    Vector3d axis = new Vector3d(forward).cross(t);
                    if (axis.lengthSquared() < 1e-12) {
                        axis.set(up);
                    }
                    forward.rotateAxis(Math.min(ang, turnRate), axis.x, axis.y, axis.z).normalize();
                }
            }
        }
        // a wall right ahead: it doesn't push into it, it turns up onto it (the rays below do the turning)
        // (only a wall: rock still there a step higher up, not a boulder it walks over)
        Hit ahead = cast(v, centre, forward, height + speed + 0.2);
        if (ahead != null && step > 0) {
            Vector3d high = new Vector3d(centre).add(new Vector3d(up).mul(Math.max(0, step - height)));
            Hit over = cast(v, high, forward, height + speed + 0.2 + Math.max(0, step - height));
            if (over == null) {
                ahead = null;
            }
        }
        double go = ahead == null ? speed : Math.max(0, Math.min(speed, ahead.dist - height * 0.6));
        Vector3d was = new Vector3d(centre);
        centre.add(new Vector3d(forward).mul(go));
        settle(v);
        if (held == 0) {
            centre.set(was); // nothing to hold there: it doesn't step off into the air
        }
        orient(false);
        return held > 0;
    }

    /** Feels the rock round its middle and turns and moves onto it. */
    public void settle(RoutePlanner.Voxels v) {
        Vector3d side = new Vector3d(up).cross(forward).normalize(); // its left
        Vector3d down = new Vector3d(up).negate();
        Vector3d normal = new Vector3d();
        Vector3d point = new Vector3d();
        double weight = 0;
        int hits = 0;
        boolean under = false; // rock under its belly or just ahead of it
        boolean lying = false; // lying flat on the rock under its belly (the first ray), so a face across it is a bump
        double len = 2.5 * height + reach;
        for (double[] r : RAYS) {
            Vector3d dir = new Vector3d(down).mul(r[0]).add(new Vector3d(forward).mul(r[1])).add(new Vector3d(side).mul(r[2]))
                    .normalize();
            Hit h = cast(v, centre, dir, len);
            if (h == null) {
                continue;
            }
            double w = r[3] / (0.5 + h.dist);
            // a face standing up out of the plane it is on, but lower than a step: a boulder, a ledge's lip
            Vector3d at = new Vector3d(dir).mul(h.dist).add(centre);
            double rise = up.dot(new Vector3d(at).sub(centre)) + height;
            Vector3d n = h.normal;
            if (r == RAYS[0]) {
                lying = up.dot(h.normal) > 0.9;
            }
            if (lying && rise < step && up.dot(h.normal) < 0.7) {
                // and ending below a step: no rock a step up over the plane, just in from where the ray hit
                Vector3d top = new Vector3d(at).sub(new Vector3d(h.normal).mul(0.5)).add(new Vector3d(up).mul(step - rise));
                if (!v.solid((int) Math.floor(top.x), (int) Math.floor(top.y), (int) Math.floor(top.z))) {
                    n = new Vector3d(up);
                }
            }
            under |= r == RAYS[0] || r == RAYS[1];
            normal.add(new Vector3d(n).mul(r[3]));
            point.add(new Vector3d(dir).mul(h.dist).add(centre).mul(w));
            weight += w;
            hits++;
        }
        if (!under && wrapped < Math.toRadians(150)) {
            // past an edge with the rock fallen away under it (only rock behind, or none) (over the top of a wall, round a roof's lip): it pitches
            // forward over the edge, its up turning toward where it was heading, as it goes on round it
            double turn = tiltRate;
            Vector3d axis = new Vector3d(up).cross(forward).normalize();
            // round the edge under it, not out into the air: the turn pivots about the rock it last stood on
            Vector3d pivot = new Vector3d(centre).sub(new Vector3d(up).mul(height));
            up.rotateAxis(turn, axis.x, axis.y, axis.z).normalize();
            centre.set(pivot).add(new Vector3d(up).mul(height));
            forward.rotateAxis(turn, axis.x, axis.y, axis.z).normalize();
            wrapped += turn;
            held = 1;
            return;
        }
        if (hits > 0) {
            wrapped = 0;
        }
        held = hits;
        if (hits == 0 || normal.lengthSquared() < 1e-9) {
            return; // nothing in reach: the caller lets it fall
        }
        normal.normalize();
        point.div(weight);
        // turn its up toward the rock's, at most tiltRate a tick, carrying its heading with it
        double ang = Math.acos(clamp(up.dot(normal), -1, 1));
        if (ang > 1e-6) {
            Vector3d axis = new Vector3d(up).cross(normal);
            if (axis.lengthSquared() < 1e-12) {
                axis.set(side);
            }
            axis.normalize();
            double turn = Math.min(ang, tiltRate);
            up.rotateAxis(turn, axis.x, axis.y, axis.z).normalize();
            forward.rotateAxis(turn, axis.x, axis.y, axis.z);
        }
        forward.sub(new Vector3d(up).mul(up.dot(forward)));
        if (forward.lengthSquared() < 1e-9) {
            forward.set(perpendicular(up));
        }
        forward.normalize();
        // and to its height off the plane through the points it felt
        double off = up.dot(new Vector3d(centre).sub(point));
        double fix = clamp(height + lifted - off, -0.15, 0.15); // the lift (below) kept, not eased back off
        centre.add(new Vector3d(up).mul(fix));
        if (belly > 0) {
            // its whole length clear of the rock, not just its middle: lifted as far as the highest rock under it
            // reaches past its belly line, easing on and off
            double want = clearance(v, new Vector3d(up).cross(forward).normalize());
            double was = lifted;
            lifted += clamp(want - lifted, -liftRate, liftRate);
            centre.add(new Vector3d(up).mul(lifted - was));
        }
    }

    /** How far rock under its body (along its length, its middle and both sides) rises past its belly line, blocks. */
    private double clearance(RoutePlanner.Voxels v, Vector3d side) {
        double line = -belly * height; // its belly, from its middle along up, at its plain height
        double base = -lifted; // where its middle would be without the lift, along up
        double most = 0;
        int n = Math.max(2, (int) Math.ceil(reach / 0.5));
        for (int i = -n; i <= n; i++) {
            double t = reach * i / n;
            for (double sd : new double[] {0, -0.6 * height, 0.6 * height}) {
                Vector3d top = new Vector3d(centre).add(new Vector3d(forward).mul(t)).add(new Vector3d(side).mul(sd))
                        .add(new Vector3d(up).mul(base + height));
                if (v.solid((int) Math.floor(top.x), (int) Math.floor(top.y), (int) Math.floor(top.z))) {
                    continue; // rock over its back too there (a roof, a wall it heads into): not for a lift to clear
                }
                Hit h = cast(v, top, new Vector3d(up).negate(), 2 * height);
                if (h == null) {
                    continue;
                }
                double rock = base + height - h.dist; // the rock's top there, from its middle along up
                most = Math.max(most, rock - (base + line));
            }
        }
        return Math.min(most, height);
    }

    /**
     * Rays it feels the rock with: {down, ahead, aside, weight} in its own frame. Under its belly counts most; slanted
     * ahead and behind it finds a wall coming or the rock falling away; level ahead it finds a wall to turn up onto.
     */
    private static final double[][] RAYS = {
            {1, 0, 0, 2}, {1, 0.8, 0, 1}, {1, -0.8, 0, 1}, {1, 0, 0.8, 1}, {1, 0, -0.8, 1},
            {1, 2.5, 0, 0.8}, {1, -2.5, 0, 0.8}, {1, 0, 2.5, 0.6}, {1, 0, -2.5, 0.6},
            {1, -0.3, 0, 0.8}, {1, 0.3, 0, 0.8},
            {0.3, 1, 0, 1}, {0, 1, 0, 1.2}, {-0.3, 1, 0, 0.6}, {-0.8, 1, 0, 0.6}};

    /**
     * Its yaw, pitch and roll from its up and heading. The rig turns a body by yaw, then pitch (nose up) about its side,
     * then roll about its length: R = Ry(-yaw) Rx(-pitch) Rz(roll). Of the two angle sets that give the same turn, the
     * one nearer last tick's is kept.
     */
    private void orient(boolean fresh) {
        // its heading's own yaw, but straight up or down a wall (no heading to speak of) the yaw it had: any yaw
        // gives that turn exactly with the right roll, and keeping it stops the yaw spinning on rounding noise
        double flat = Math.hypot(forward.x, forward.z);
        double a = flat > 0.05 || fresh ? Math.atan2(forward.x, forward.z) : Math.toRadians(-yaw);
        Vector3d f = new Vector3d(forward).rotateY(-a); // in the yz plane: (0, -sin b, cos b)
        double b = Math.atan2(-f.y, f.z);
        Vector3d u = new Vector3d(up).rotateY(-a).rotateX(-b); // (-sin c, cos c, 0)
        double c = Math.atan2(-u.x, u.y);
        float y1 = (float) -Math.toDegrees(a);
        float p1 = (float) -Math.toDegrees(b);
        float r1 = (float) Math.toDegrees(c);
        // the same turn: yaw + 180, pitch 180 - pitch, roll + 180
        float y2 = y1 + 180;
        float p2 = 180 - p1;
        float r2 = r1 + 180;
        if (fresh) {
            yaw = y1;
            pitch = p1;
            roll = r1;
            return;
        }
        float d1 = Math.abs(wrap(y1 - yaw)) + Math.abs(wrap(p1 - pitch)) + Math.abs(wrap(r1 - roll));
        float d2 = Math.abs(wrap(y2 - yaw)) + Math.abs(wrap(p2 - pitch)) + Math.abs(wrap(r2 - roll));
        if (d2 < d1) {
            y1 = y2;
            p1 = p2;
            r1 = r2;
        }
        yaw += wrap(y1 - yaw);
        pitch += wrap(p1 - pitch);
        roll += wrap(r1 - roll);
    }

    /** Where the entity stands for this middle: its tilt centre sits {@code (0, cy, cz)} blocks off it before the tilt. */
    public Vector3d entity(double cy, double cz) {
        double r = Math.toRadians(-yaw);
        // the rig turns its yaw about the entity's origin, then tilts about the tilt centre (which the tilt leaves put)
        return new Vector3d(centre).sub(new Vector3d(0, cy, cz).rotateY(r));
    }

    /** A ray hit: how far, and the face it came through. */
    public record Hit(double dist, Vector3d normal) {}

    /** The first solid block along a ray (voxel walk, Amanatides and Woo), or null within {@code max}. */
    public static Hit cast(RoutePlanner.Voxels v, Vector3d from, Vector3d dir, double max) {
        int x = (int) Math.floor(from.x);
        int y = (int) Math.floor(from.y);
        int z = (int) Math.floor(from.z);
        if (v.solid(x, y, z)) {
            return new Hit(0, new Vector3d(dir).negate().normalize());
        }
        int sx = dir.x > 0 ? 1 : -1;
        int sy = dir.y > 0 ? 1 : -1;
        int sz = dir.z > 0 ? 1 : -1;
        double tdx = Math.abs(dir.x) < 1e-12 ? Double.MAX_VALUE : Math.abs(1 / dir.x);
        double tdy = Math.abs(dir.y) < 1e-12 ? Double.MAX_VALUE : Math.abs(1 / dir.y);
        double tdz = Math.abs(dir.z) < 1e-12 ? Double.MAX_VALUE : Math.abs(1 / dir.z);
        double tx = Math.abs(dir.x) < 1e-12 ? Double.MAX_VALUE : (sx > 0 ? x + 1 - from.x : from.x - x) * tdx;
        double ty = Math.abs(dir.y) < 1e-12 ? Double.MAX_VALUE : (sy > 0 ? y + 1 - from.y : from.y - y) * tdy;
        double tz = Math.abs(dir.z) < 1e-12 ? Double.MAX_VALUE : (sz > 0 ? z + 1 - from.z : from.z - z) * tdz;
        while (true) {
            double t;
            Vector3d n;
            if (tx <= ty && tx <= tz) {
                t = tx;
                x += sx;
                tx += tdx;
                n = new Vector3d(-sx, 0, 0);
            } else if (ty <= tz) {
                t = ty;
                y += sy;
                ty += tdy;
                n = new Vector3d(0, -sy, 0);
            } else {
                t = tz;
                z += sz;
                tz += tdz;
                n = new Vector3d(0, 0, -sz);
            }
            if (t > max) {
                return null;
            }
            if (v.solid(x, y, z)) {
                return new Hit(t, n);
            }
        }
    }

    private static Vector3d perpendicular(Vector3d n) {
        Vector3d a = Math.abs(n.y) < 0.9 ? new Vector3d(0, 1, 0) : new Vector3d(1, 0, 0);
        return a.cross(n).normalize();
    }

    private static float wrap(float d) {
        d %= 360;
        if (d >= 180) {
            d -= 360;
        }
        if (d < -180) {
            d += 360;
        }
        return d;
    }

    private static double clamp(double v, double lo, double hi) {
        return Math.max(lo, Math.min(hi, v));
    }
}
