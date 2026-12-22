import com.mojang.serialization.JsonOps;
import com.porcupinestudios.ringbearer.api.navigation.RoutePlanner;
import com.porcupinestudios.ringbearer.api.navigation.RoutePlanner.Kind;
import com.porcupinestudios.ringbearer.api.navigation.RoutePlanner.Move;
import com.porcupinestudios.ringbearer.api.rig.RigDef;
import com.porcupinestudios.ringbearer.api.rig.RigSkeleton;
import java.awt.image.BufferedImage;
import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import javax.imageio.ImageIO;
import org.joml.Vector3f;

/**
 * Random trips across the real Shattered Plains patch: a start and a goal anywhere it can stand (chasm floors,
 * plateaus, ledges), a route from {@link RoutePlanner} (the planner the game uses), then the creature carried along it
 * the way {@code Chasmfiend} does it: walking with pure pursuit, climbing head first and over the top, going head first
 * down and levelling out. Its feet and body are the real rig ({@code RigState}); walking it collides with the rock as
 * the game's box does (it can't step up more than its step or walk into a wall), so a route the body can't follow
 * shows up as stuck.
 *
 * <pre>
 * java ... Roam rig.json skin.png out_dir patch.bin [trips] [seed]
 *   RENDER=3,7   film those trips (frames in out_dir/tripN/)
 * </pre>
 * Prints a line a trip (reached, ticks, stuck, what it did) and the rig's counts by phase (Plains.metrics: knee and
 * foot snaps, head and tail in the rock).
 */
public class Roam {
    static final double SPEED = 0.2;

    public static void main(String[] args) throws Exception {
        String rigPath = args[0], skinPath = args[1], out = args[2];
        Plains.load(args[3]);
        int trips = args.length > 4 ? Integer.parseInt(args[4]) : 40;
        long seed = args.length > 5 ? Long.parseLong(args[5]) : 1;
        RigDef def = RigDef.CODEC.parse(JsonOps.INSTANCE,
                com.google.gson.JsonParser.parseString(Files.readString(Path.of(rigPath)))).getOrThrow();
        RigSkeleton sk = new RigSkeleton(def);
        java.util.Set<Integer> render = new java.util.HashSet<>();
        if (System.getenv("RENDER") != null) for (String s : System.getenv("RENDER").split(",")) render.add(Integer.parseInt(s.trim()));
        if (!render.isEmpty()) { Plains.skin = ImageIO.read(new File(skinPath)); Plains.collectFaces(); }
        float scale = Float.parseFloat(System.getenv().getOrDefault("SCALE", "0.8"));
        Random rnd = new Random(seed);
        int ok = 0, stuckN = 0, noRoute = 0, climbsN = 0;
        long ticksAll = 0;
        for (int trip = 0; trip < trips; trip++) {
            Plains.Fiend f = new Plains.Fiend(sk, scale);
            RoutePlanner.Ability ab = ability(f);
            int[] a = spot(rnd, f, ab), b;
            do { b = spot(rnd, f, ab); } while (Math.hypot(a[0] - b[0], a[2] - b[2]) < 25 || Math.hypot(a[0] - b[0], a[2] - b[2]) > 90);
            f.x = a[0] + 0.5; f.z = a[2] + 0.5; f.y = a[1]; f.yaw = rnd.nextFloat() * 360 - 180;
            f.begin(); f.end(); f.begin(); f.end();
            long t0 = System.nanoTime();
            RoutePlanner.Route r = RoutePlanner.plan(Plains::solid, ab, f.x, f.y, f.z, b[0] + 0.5, b[1], b[2] + 0.5, 2.5, 120, 200000);
            double ms = (System.nanoTime() - t0) / 1e6;
            if (r == null || !r.reached()) {
                noRoute++;
                System.out.printf("trip %2d  %3d %2d %3d -> %3d %2d %3d  no route (%s, %d spots, %.0f ms)%n", trip, a[0], a[1], a[2], b[0], b[1], b[2], r == null ? "can't stand" : "nearest only", r == null ? 0 : r.visited(), ms);
                continue;
            }
            if (System.getenv("ONLY") != null && !java.util.Arrays.asList(System.getenv("ONLY").split(",")).contains(String.valueOf(trip))) continue;
            Runner run = new Runner(f, r.moves(), render.contains(trip) ? out + "/trip" + trip : null, "trip " + trip);
            int snapsBefore = Plains.snaps.values().stream().mapToInt(c -> c[0]).sum();
            int headBefore = Plains.clips.values().stream().mapToInt(c -> c[0]).sum();
            run.go(6000);
            run.log.append(String.format("| yjumps %d snaps %d head %d", run.jumpsY, Plains.snaps.values().stream().mapToInt(c -> c[0]).sum() - snapsBefore, Plains.clips.values().stream().mapToInt(c -> c[0]).sum() - headBefore));
            double miss = Math.hypot(f.x - (b[0] + 0.5), f.z - (b[2] + 0.5));
            boolean reached = run.done && miss < 4 && Math.abs(f.y - b[1]) < 3;
            if (reached) ok++;
            if (run.stuck) stuckN++;
            if (r.climbs()) climbsN++;
            ticksAll += run.ticks;
            System.out.printf("trip %2d  %3d %2d %3d -> %3d %2d %3d  %s %5d ticks  %s  plan %.0f ms %d spots  [%s]%s%n", trip, a[0], a[1], a[2], b[0], b[1], b[2],
                    reached ? "REACHED" : run.stuck ? "STUCK  " : "MISSED ", run.ticks, summary(r.moves()), ms, r.visited(), run.log, run.stuck ? "  stuck at " + String.format("%.1f %.1f %.1f in %s", f.x, f.y, f.z, run.phase) : "");
        }
        System.out.printf("%d trips: %d reached, %d stuck, %d without a route; %d climbed or went down; %.0f ticks a trip%n", trips, ok, stuckN, noRoute, climbsN, ticksAll / (double) Math.max(1, trips - noRoute));
        Plains.bad.forEach((t, c) -> System.out.printf("%-14s frames %6d knee snaps %5d (%.1f%%) foot snaps %5d head in rock %4d tail in rock %4d%n", t, c[2],
                Plains.snaps.getOrDefault(t, new int[2])[0], 100.0 * Plains.snaps.getOrDefault(t, new int[2])[0] / Math.max(1, c[2]), Plains.snaps.getOrDefault(t, new int[2])[1],
                Plains.clips.getOrDefault(t, new int[2])[0], Plains.clips.getOrDefault(t, new int[2])[1]));
        Plains.wobble.forEach((t, c) -> System.out.printf("%-14s wobble frames %6d bobs %5d sways %5d steps %5d short %5d back %5d spine pitch flips %5d yaw flips %5d%n", t, c[0], c[1], c[2], c[3], c[4], c[5], c[6], c[7]));
        Plains.feet.forEach((t, c) -> System.out.printf("%-14s leg through rock %5d of %6d leg-frames (%.1f%%), deep %5d, foot in rock %5d%n", t, c[5], c[2], 100.0 * c[5] / Math.max(1, c[2]), c[6], c[4]));
        Plains.printVolume(14);
        Plains.printJerks(14);
        Plains.printFit();
    }

    /** What a chasmfiend of this size can do, as Chasmfiend.ability() gives the game's planner. */
    static RoutePlanner.Ability ability(Plains.Fiend f) {
        double k = f.scale; // the entity's scale (its box is 2 x 3 at 1, it steps 5 at 1)
        double len = 2 * Plains.headReach(f);
        double tall = Math.max(3.0 * k, f.sk.top * f.sk.def.scale() * f.scale + 0.5); // its raised head, not just its box
        return new RoutePlanner.Ability(2.0 * k, tall, 5.0 * k, 5.0 * k, 60, len, 2.5, 1.5);
    }

    /** A random spot it can stand on: a random column, a random one of its floors. */
    static int[] spot(Random rnd, Plains.Fiend f, RoutePlanner.Ability ab) {
        while (true) {
            int x = 4 + rnd.nextInt(Plains.NX - 8), z = 4 + rnd.nextInt(Plains.NZ - 8);
            List<Integer> floors = new ArrayList<>();
            for (int y = 1; y < Plains.NY - 4; y++) {
                if (!Plains.solid(x, y - 1, z)) continue;
                if (standsAt(x, y, z, ab)) floors.add(y);
            }
            if (!floors.isEmpty()) return new int[] {x, floors.get(rnd.nextInt(floors.size())), z};
        }
    }

    static boolean standsAt(int x, int y, int z, RoutePlanner.Ability ab) {
        int r = Math.max(0, (int) Math.ceil(ab.width() / 2 - 0.5)), tall = (int) Math.ceil(ab.height());
        if (!Plains.solid(x, y - 1, z)) return false;
        for (int dx = -r; dx <= r; dx++) for (int dz = -r; dz <= r; dz++) for (int yy = dx == 0 && dz == 0 ? y : y + 1; yy < y + tall; yy++) if (Plains.solid(x + dx, yy, z + dz)) return false;
        return true;
    }

    static String summary(List<Move> moves) {
        StringBuilder sb = new StringBuilder();
        int walk = 0;
        for (Move m : moves) {
            if (m.kind() == Kind.WALK) { walk++; continue; }
            if (walk > 0) { sb.append("walk ").append(walk).append(", "); walk = 0; }
            sb.append(m.kind() == Kind.CLIMB_UP ? "UP" : "DOWN").append(", ");
        }
        if (walk > 0) sb.append("walk ").append(walk);
        return sb.toString();
    }

    /** Carries the creature along a route, as Chasmfiend's route following does. */
    static final class Runner {
        final Plains.Fiend f;
        final List<Move> moves;
        final String frames;
        final String name;
        int i = 0, ticks = 0, frame = 0;
        boolean done, stuck;
        String phase = "walk";
        final StringBuilder log = new StringBuilder();
        Plains.Step step;
        double progressAt; int progressTick;
        Vector3f cam, look;
        final BufferedImage img;

        Runner(Plains.Fiend f, List<Move> moves, String frames, String name) {
            this.f = f; this.moves = moves; this.frames = frames; this.name = name;
            img = frames == null ? null : new BufferedImage(Plains.WIDTH, Plains.HEIGHT, BufferedImage.TYPE_INT_RGB);
        }

        void go(int limit) throws Exception {
            if (frames != null) Files.createDirectories(Path.of(frames));
            progressAt = remaining(); progressTick = 0;
            while (ticks < limit && !done) {
                if (step == null) step = next();
                if (step == null) { done = true; break; }
                f.begin();
                boolean fin = step.tick(f);
                f.end();
                ticks++;
                if (Math.abs(f.y - f.py) > 0.6 && phase.equals("walk")) jumpsY++;
                if (fin) step = null;
                for (int sub = 0; sub < 2; sub++) {
                    float partial = sub * 0.5f + 0.5f;
                    Plains.metrics(f, partial, phase);
                    if (frames != null && (System.getenv("PHASE") == null || phase.equals(System.getenv("PHASE"))) && (sub == 1 || System.getenv("HALF") == null)) draw(partial);
                }
                double rem = remaining();
                if (rem < progressAt - 1.5) { progressAt = rem; progressTick = ticks; }
                if (ticks - progressTick > 400) { stuck = true; break; }
            }
        }

        /** How far it still has to go along the route (blocks, roughly): to the next move's end and on. */
        double remaining() {
            double d = 0; double px = f.x, py = f.y, pz = f.z;
            for (int k = Math.max(0, i - 1); k < moves.size(); k++) { Move m = moves.get(k); d += Math.abs(m.x() + 0.5 - px) + Math.abs(m.z() + 0.5 - pz) + Math.abs(m.y() - py); px = m.x() + 0.5; py = m.y(); pz = m.z() + 0.5; }
            return d;
        }

        Plains.Step next() {
            if (i >= moves.size()) return null;
            Move m = moves.get(i);
            if (m.kind() == Kind.WALK) {
                List<double[]> pts = new ArrayList<>();
                while (i < moves.size() && moves.get(i).kind() == Kind.WALK) { Move w = moves.get(i++); pts.add(new double[] {w.x() + 0.5, w.y(), w.z() + 0.5}); }
                phase = "walk"; log.append("walk ");
                return walk(pts);
            }
            i++;
            if (m.kind() == Kind.CLIMB_UP) { phase = "climb up"; log.append("up "); return climbUp(m); }
            phase = "climb down"; log.append("down ");
            return climbDown(m);
        }

        /** Pure pursuit along the walk's spots (SteeringMoveControl): a point about its length ahead. */
        Plains.Step walk(List<double[]> pts) {
            int[] at = {0};
            return f -> {
                f.gravity = true; f.pitchTarget = 0; f.rollTarget = 0;
                double look = Math.max(2.5, 3.0 * f.scale);
                // the nearest spot ahead of where it got to, then the first one a look-ahead away
                int best = at[0]; double bd = Double.MAX_VALUE;
                for (int k = at[0]; k < Math.min(pts.size(), at[0] + 8); k++) { double d = Math.hypot(pts.get(k)[0] - f.x, pts.get(k)[2] - f.z); if (d < bd) { bd = d; best = k; } }
                at[0] = best;
                int tgt = best;
                while (tgt < pts.size() - 1 && Math.hypot(pts.get(tgt)[0] - f.x, pts.get(tgt)[2] - f.z) < look) tgt++;
                double[] p = pts.get(tgt);
                double dx = p[0] - f.x, dz = p[2] - f.z, d = Math.hypot(dx, dz);
                if (tgt == pts.size() - 1 && d < 0.6) return true;
                float want = (float) Math.toDegrees(Math.atan2(dz, dx)) - 90f;
                float off = Plains.wrap(want - f.yaw);
                // as SteeringMoveControl.ease: in proportion, the rate itself eased
                float w = Math.max(-4, Math.min(4, off * 0.25f));
                rate += Math.max(-1, Math.min(1, w - rate));
                f.yaw += rate;
                float a = Math.abs(off);
                double slow = a <= 30 ? 1 : a >= 100 ? 0.15 : 1 - 0.85 * (a - 30) / 70;
                double v = Math.min(d, SPEED * slow * (tgt == pts.size() - 1 ? Math.min(1, d / 2 + 0.3) : 1));
                double r = Math.toRadians(f.yaw);
                tryMove(f, -Math.sin(r) * v, Math.cos(r) * v);
                return false;
            };
        }

        /** Horizontal move with the game's collision: not up more than its step, not into the rock above its floor. */
        static boolean tryMove(Plains.Fiend f, double mx, double mz) {
            double ox = f.x, oz = f.z;
            f.x += mx; f.z += mz;
            double g = f.groundUnder();
            double step = 5.0 * f.scale;
            if (g > f.y + step + 0.01 || headBlocked(f, Math.max(g, f.y))) { f.x = ox; f.z = oz; return false; }
            return true;
        }

        static boolean headBlocked(Plains.Fiend f, double y) {
            double h = 0.55 * 4 * f.scale / 2;
            int top = (int) Math.floor(y + 3.0 * f.scale - 0.01);
            for (double dx = -h; dx <= h; dx += h) for (double dz = -h; dz <= h; dz += h)
                for (int yy = (int) Math.floor(y + 1); yy <= top; yy++) if (Plains.solid((int) Math.floor(f.x + dx), yy, (int) Math.floor(f.z + dz))) return true;
            return false;
        }

        static float yawOf(int dx, int dz) { return (float) Math.toDegrees(Math.atan2(dz, dx)) - 90f; }

        /** Face the wall, close in, up head first keeping its gap, then over the top (Chasmfiend.climbUp, overTop). */
        Plains.Step climbUp(Move m) {
            double dx = m.dx(), dz = m.dz(), len = Math.hypot(dx, dz); double ux = dx / len, uz = dz / len;
            float yaw = yawOf(m.dx(), m.dz());
            double s = f.sk.def.scale() * f.scale, cy = f.sk.tiltCentre.y * s;
            double feet = 0.55 * Plains.headReach(f);
            double[] st = {0, 0, 0, Double.NaN}; // stage, face distance base, lip, u
            return f -> {
                f.rollTarget = 0;
                float off = Plains.wrap(yaw - f.yaw);
                if (st[0] == 0) { // turn to the wall and walk up to it, its head short of the rock
                    f.gravity = true;
                    // too little room to swing its head round (a narrow chasm): it rears as it turns, head up the rock
                    float need = rearToTurn(f, cy);
                    if (need < 0) { double r = Math.toRadians(f.yaw); tryMove(f, Math.sin(r) * 0.08, -Math.cos(r) * 0.08); f.pitchTarget = 0; return false; }
                    f.pitchTarget = need;
                    if (f.pitch < need - 5) return false;
                    f.yaw += Math.max(-8, Math.min(8, off));
                    if (Math.abs(off) > 3) return false;
                    if (need > 5) { st[0] = 1; phase = "climb up"; return false; }
                    double wall = Plains.GROUND.wall(f.x, f.y + 1, f.z, ux, uz, 30);
                    double head = Math.max(f.half(), Plains.headReach(f) * 0.5);
                    if (!Double.isNaN(wall) && wall > head + 0.8) { tryMove(f, ux * SPEED * 0.6, uz * SPEED * 0.6); return false; }
                    st[0] = 1;
                }
                f.yaw += Math.max(-8, Math.min(8, off));
                if (st[0] == 1) { // up the face, nose up, closing on the rock as it rears
                    f.gravity = false; f.pitchTarget = 85;
                    double reared = Math.max(0, Math.min(1, f.pitch / 85));
                    if (reared < 0.95 && (headHits(f, cy, ux, uz, f.pitch) || headHits(f, cy, ux, uz, Math.min(85, f.pitch + 12)))) { // rock over it: back off, then rear
                        f.pitchTarget = f.pitch; tryMove(f, -ux * 0.08, -uz * 0.08); return false;
                    }
                    double wall = Plains.GROUND.wall(f.x, f.y + 0.5 * f.scale, f.z, ux, uz, 30);
                    double want = Plains.WALL_GAP * f.scale;
                    if (!Double.isNaN(wall)) { double in = wall - want > 0.3 ? 0.1 * reared : 0.03; double mv = Math.max(-0.15, Math.min(in, wall - want)); f.x += ux * mv; f.z += uz * mv; }
                    f.y += 0.15 * reared;
                    // the rock ends at its front feet' height: over the edge from here
                    double cyW = f.y + cy;
                    if (reared > 0.95 && Double.isNaN(Plains.GROUND.wall(f.x, cyW + feet, f.z, ux, uz, f.half() + 3)) && !Double.isNaN(wall)) {
                        double face = wall; // from its middle
                        int lip = (int) Math.floor(cyW);
                        int fx = (int) Math.floor(f.x + ux * (face + 0.5)), fz = (int) Math.floor(f.z + uz * (face + 0.5));
                        for (int k = 0; k < 16 && Plains.solid(fx, lip, fz); k++) lip++;
                        st[1] = face; st[2] = lip; st[3] = cyW - lip;
                        faceX = f.x + ux * face; faceZ = f.z + uz * face; gap0 = face;
                        st[0] = 2; phase = "over the top";
                    }
                    if (f.y > m.y() + 8) return true; // lost: past the top it planned
                    return false;
                }
                // over the top: the slope from its back feet on the face to its front feet on top
                double u = st[3];
                if (u >= feet + 0.5 && Math.abs(f.pitch) < 2) { f.gravity = true; f.pitchTarget = 0; phase = "walk"; return true; }
                u = st[3] = u + (Math.abs(f.pitch - f.pitchTarget) > 6 ? 0.03 : 0.1);
                double lip = st[2];
                double[] fr = rock(lip, u + feet), bk = rock(lip, u - feet);
                double pitch = Math.toDegrees(Math.atan2(fr[1] - bk[1], fr[0] - bk[0]));
                f.pitchTarget = (float) Math.min(85, pitch);
                double t = Math.max(0, Math.min(1, pitch / 90)), gap = gap0 * t + cy * (1 - t), rr = Math.toRadians(pitch);
                double[] on = rock(lip, u);
                double out = on[0] - Math.sin(rr) * gap, wantY = on[1] + Math.cos(rr) * gap - cy;
                double wx = faceX + ux * out, wz = faceZ + uz * out;
                f.x += Math.max(-0.2, Math.min(0.2, wx - f.x)); f.z += Math.max(-0.2, Math.min(0.2, wz - f.z));
                f.y += Math.max(-0.2, Math.min(0.2, wantY - f.y));
                return false;
            };
        }
        double faceX, faceZ, gap0;
        float rate;
        int jumpsY;
        static double[] rock(double lip, double u) { return u < 0 ? new double[] {0, lip + u} : new double[] {u, lip}; }

        /**
         * Whether its jaws (head, brow, mandibles at rest, turned about its tilt centre), reared to {@code pitch} facing
         * (ux, uz), would be in the rock (Chasmfiend.headHits).
         */
        static boolean headHits(Plains.Fiend f, double cy, double ux, double uz, double pitch) {
            double s = f.sk.def.scale() * f.scale, p = Math.toRadians(pitch), cos = Math.cos(p), sin = Math.sin(p);
            org.joml.Vector3f c = f.sk.tiltCentre;
            for (String nm : new String[] {"head", "brow", "mandible_left", "mandible_right"}) {
                org.joml.Vector3f q = f.sk.pivot[f.sk.bone(nm)];
                double fz = (q.z - c.z) * s, fy = (q.y - c.y) * s, side = q.x * s;
                double ahead = fz * cos - fy * sin, up = c.y * s + fz * sin + fy * cos;
                double hx = f.x + ux * ahead + uz * side, hz = f.z + uz * ahead - ux * side;
                if (Plains.solid((int) Math.floor(hx), (int) Math.floor(f.y + up), (int) Math.floor(hz))) return true;
            }
            return false;
        }

        /**
         * How far it must rear (degrees) to keep its jaws out of the rock ahead as it faces now, or -1 if even reared
         * right up they would be in it (Chasmfiend.rearToTurn).
         */
        static float rearToTurn(Plains.Fiend f, double cy) {
            double r = Math.toRadians(f.yaw);
            for (int p = 0; p <= 85; p += 5) if (!headHits(f, cy, -Math.sin(r), Math.cos(r), p)) return p;
            return -1;
        }

        /**
         * Head first down (Chasmfiend.climbDown): turn to the drop, on to the edge till its middle is over it, nose down
         * with its belly on the face behind it, then level out near the floor as far as keeps its jaws off it.
         */
        Plains.Step climbDown(Move m) {
            double dx = m.dx(), dz = m.dz(), len = Math.hypot(dx, dz); double ux = dx / len, uz = dz / len;
            float yaw = yawOf(m.dx(), m.dz());
            int[] stage = {0};
            // where it heads once down: the next walk's direction, if any
            float[] after = {yaw};
            if (i < moves.size()) { Move n = moves.get(Math.min(moves.size() - 1, i + 3)); double ax = n.x() + 0.5 - (m.x() + 0.5), az = n.z() + 0.5 - (m.z() + 0.5); if (Math.hypot(ax, az) > 1) after[0] = (float) Math.toDegrees(Math.atan2(az, ax)) - 90f; }
            return f -> {
                f.rollTarget = 0;
                if (stage[0] == 0) {
                    f.gravity = true; f.pitchTarget = 0;
                    float off = Plains.wrap(yaw - f.yaw);
                    f.yaw += Math.max(-8, Math.min(8, off));
                    if (Math.abs(off) > 3) return false;
                    stage[0] = 1; phase = "to the edge";
                }
                if (stage[0] == 1) { // to the edge till nothing is under its middle
                    f.gravity = false;
                    int bx = (int) Math.floor(f.x), bz = (int) Math.floor(f.z);
                    boolean over = !Plains.solid(bx, (int) Math.floor(f.y - 0.5), bz) && !Plains.solid(bx, (int) Math.floor(f.y - 1.5), bz);
                    if (!over) { f.pitchTarget = 0; f.x += ux * 0.1; f.z += uz * 0.1; return false; }
                    stage[0] = 2; phase = "climb down";
                }
                // the floor it planned to reach (a scan down from its middle finds the strata ledges on the way)
                double floor = m.y();
                double up = f.y - floor;
                double reach = Plains.headReach(f);
                if (stage[0] == 2 && up > reach + 1) { // down the face, belly on the rock behind it
                    f.pitchTarget = -85;
                    double dipped = Math.max(0, Math.min(1, -f.pitch / 85));
                    double wall = Plains.GROUND.wall(f.x, f.y + 0.5, f.z, -ux, -uz, 30);
                    double gap = Double.isNaN(wall) ? 0 : wall - Plains.WALL_GAP * f.scale;
                    double back = Math.max(-0.15, Math.min(gap, 0.1 * dipped + 0.02));
                    f.x -= ux * back; f.z -= uz * back;
                    f.y -= 0.15 * dipped;
                    return false;
                }
                stage[0] = 3; phase = "level out";
                double sin = Math.max(0, Math.min(Math.sin(Math.toRadians(85)), (up - 1) / reach));
                f.pitchTarget = (float) -Math.toDegrees(Math.asin(sin));
                f.gravity = up < 0.3;
                // straight out (the planner left room): turning nose down would swing its belly off the rock
                if (f.gravity && Math.abs(f.pitch) < 2) return true;
                double r = Math.toRadians(f.yaw);
                double fwd = 0.02 + 0.08 * (1 - Math.abs(f.pitch) / 85);
                f.x += -Math.sin(r) * fwd; f.z += Math.cos(r) * fwd;
                if (!f.gravity) f.y -= Math.min(up, 0.08);
                return false;
            };
        }

        void draw(float partial) throws Exception {
            Vector3f at = new Vector3f((float) (f.px + (f.x - f.px) * partial), (float) (f.py + (f.y - f.py) * partial) + 1.5f, (float) (f.pz + (f.z - f.pz) * partial));
            double r = Math.toRadians(f.yaw);
            // from its side and above, the rock above it cut away round it so the chasm's walls don't hide it
            Vector3f want = new Vector3f(at).add((float) Math.cos(r) * 18, 16, (float) Math.sin(r) * 18);
            if (cam == null) { cam = new Vector3f(want); look = new Vector3f(at); }
            cam.lerp(want, 0.02f); look.lerp(at, 0.1f);
            int cutY = (int) Math.floor(f.y + 6 * f.scale);
            Plains.cut = (x, y, z) -> y > cutY && Math.abs(x + 0.5 - f.x) < 30 && Math.abs(z + 0.5 - f.z) < 30;
            if (frame % 20 == 0) { Plains.collectCut(); }
            Plains.cutaway = true; Plains.sideCut = false;
            Vector3f lk = look;
            Plains.renderFrame(img, cam, lk, name + ": " + phase, log.toString(), () -> { Plains.drawWorld(lk); Plains.drawFiend(f, partial); });
            ImageIO.write(img, "png", new File(frames, String.format("f%05d.png", frame++)));
        }
    }
}
