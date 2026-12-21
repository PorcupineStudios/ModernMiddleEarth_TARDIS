import com.porcupinestudios.ringbearer.api.rig.*;
import com.mojang.serialization.JsonOps;
import org.joml.*;
import java.awt.image.BufferedImage;
import java.io.*;
import java.lang.Math;
import java.nio.file.*;
import java.util.*;
import javax.imageio.ImageIO;

/**
 * Offline demo: the real rig code (RigState, RigPose) walked through a real Shattered Plains chasm (voxelised from the
 * mod's own ShatteredPlains generator by Carve.java), software-rendered.
 */
public class Plains {
    // ---------------------------------------------------------------- the block world
    static int X0 = 0, Y0 = 0, Z0 = 0, NX, NY, NZ;
    static byte[] W;
    static int idx(int x, int y, int z) { return ((x - X0) * NY + (y - Y0)) * NZ + (z - Z0); }
    static byte get(int x, int y, int z) {
        if (x < X0 || y < Y0 || z < Z0 || x >= X0 + NX || y >= Y0 + NY || z >= Z0 + NZ) return 0;
        return W[idx(x, y, z)];
    }
    static void load(String path) throws IOException {
        try (DataInputStream in = new DataInputStream(new BufferedInputStream(new FileInputStream(path)))) {
            NX = in.readInt(); NY = in.readInt(); NZ = in.readInt(); in.readInt(); in.readInt(); in.readInt();
            W = new byte[NX * NY * NZ]; in.readFully(W);
        }
    }
    static boolean solid(int x, int y, int z) { return get(x, y, z) != 0; }

    static final RigState.Ground GROUND = new RigState.Ground() {
        public double height(double x, double z, double top, double bottom) {
            int bx = (int) Math.floor(x), bz = (int) Math.floor(z);
            for (int y = (int) Math.floor(top); y >= (int) Math.floor(bottom); y--) if (solid(bx, y, bz)) return y + 1;
            return Double.NaN;
        }
        public boolean solid(double x, double y, double z) {
            return Plains.solid((int) Math.floor(x), (int) Math.floor(y), (int) Math.floor(z));
        }
        public double wall(double x, double y, double z, double dx, double dz, double max) {
            double len = Math.sqrt(dx * dx + dz * dz);
            dx /= len; dz /= len;
            for (double d = 0.25; d <= max; d += 0.25)
                if (solid((int) Math.floor(x + dx * d), (int) Math.floor(y), (int) Math.floor(z + dz * d))) return Math.max(0, d - 0.2);
            return Double.NaN;
        }
    };

    // ---------------------------------------------------------------- the creature's motion (scripted, as the AI does it)
    static class Fiend {
        final RigSkeleton sk; final RigState state; final RigPose pose; final RigState.Body body = new RigState.Body();
        double x, y, z, px, py, pz, vy; float yaw, pyaw, roll, rollTarget, proll, pitch, pitchTarget, ppitch; float scale; double speedNow;
        boolean gravity = true;
        /** In a leap (Chasmfiend: rigLeaping): its feet let go at once, and its body turns faster in the air. */
        boolean leaping;
        /** The action playing (its name) and how far in, ticks; null none. */
        String act; int actT;
        Fiend(RigSkeleton sk, float scale) { this.sk = sk; state = new RigState(sk); pose = new RigPose(sk); this.scale = scale; }
        double half() { return 2 * 0.55 * scale * sk.def.scale() / 2 / 2 * 2; }   // core half width: 2 (type) x rig 2 x 0.55 x scale / 2
        double groundUnder() {
            double h = 0.55 * 4 * scale / 2, best = Double.NEGATIVE_INFINITY;
            for (double dx = -h; dx <= h; dx += h) for (double dz = -h; dz <= h; dz += h) {
                double g = GROUND.height(x + dx, z + dz, y + 5 * scale, y - 30);
                if (!Double.isNaN(g)) best = Math.max(best, g);
            }
            return best;
        }
        void begin() { px = x; py = y; pz = z; pyaw = yaw; proll = roll; ppitch = pitch; }
        void end() {
            body.airborne = false;
            if (gravity) { double g = groundUnder(); if (y <= g) { y = g; vy = 0; } else { vy = (vy - 0.08) * 0.98; y = Math.max(g, y + vy); if (y <= g) vy = 0; body.airborne = vy < -0.2; } } else vy = 0; // as Minecraft: steps up at once, falls under gravity
            if (leaping) body.airborne = true;
            body.leap = leaping;
            float turn = leaping ? 8 : 3; // as Chasmfiend.tick: leap_turn_rate in the air
            roll += Math.max(-Math.max(4, turn), Math.min(Math.max(4, turn), rollTarget - roll));
            pitch += Math.max(-turn, Math.min(turn, pitchTarget - pitch)); // as Chasmfiend.tick eases TILT
            if (act != null) {
                body.action = sk.action(act); body.actionTime = actT++;
                if (body.action < 0 || actT > sk.actions[body.action].ticks()) act = null;
            } else if (POSE_ACTION == null) body.action = -1;
            double sp = Math.hypot(x - px, z - pz);
            speedNow = sp;
            body.x = x; body.y = y; body.z = z; body.yaw = yaw; body.vx = x - px; body.vz = z - pz; body.scale = sk.def.scale() * scale;
            body.walk = (float) Math.min(1, (sp + Math.abs(y - py) * (gravity ? 0 : 1)) / (0.12 * scale + 0.02));
            body.tiltRoll = (float) Math.toRadians(roll);
            body.tiltPitch = (float) Math.toRadians(pitch);
            body.age++;
            state.tick(body, GROUND, null);
        }
        RigState.Body bodyAt(float partial) {
            RigState.Body b = new RigState.Body();
            b.x = px + (x - px) * partial; b.y = py + (y - py) * partial; b.z = pz + (z - pz) * partial;
            float dy = yaw - pyaw; b.yaw = pyaw + dy * partial;
            b.scale = body.scale; b.walk = body.walk; b.age = body.age - 1 + partial;
            b.tiltRoll = (float) Math.toRadians(proll + (roll - proll) * partial);
            b.tiltPitch = (float) Math.toRadians(ppitch + (pitch - ppitch) * partial);
            b.vx = body.vx; b.vz = body.vz;
            if (POSE_ACTION != null) { b.action = sk.action(POSE_ACTION); b.actionTime = POSE_TIME; } // a still of an action (POSE=name:tick)
            else if (body.action >= 0) { b.action = body.action; b.actionTime = Math.max(0, body.actionTime - 1 + partial); }
            return b;
        }
    }

    interface Step { boolean tick(Fiend f); }   // true when done

    /** Walk toward a point as SteeringMoveControl does: turn at most 4 deg a tick, slow on sharp turns. */
    static Step walkTo(double tx, double tz, double speed) {
        return f -> {
            double dx = tx - f.x, dz = tz - f.z, d = Math.hypot(dx, dz);
            if (d < 0.4) return true;
            float want = (float) Math.toDegrees(Math.atan2(dz, dx)) - 90f;
            float off = wrap(want - f.yaw);
            f.yaw += Math.max(-4, Math.min(4, off));
            float a = Math.abs(off);
            double slow = a <= 30 ? 1 : a >= 100 ? 0.15 : 1 - 0.85 * (a - 30) / 70;
            double v = Math.min(d, speed * slow * Math.min(1, d / 2 + 0.3));
            double r = Math.toRadians(f.yaw);
            f.x += -Math.sin(r) * v; f.z += Math.cos(r) * v;
            return false;
        };
    }
    /** A scripted move (crawling, climbing): this much a tick until the test holds, rolled to {@code roll}. */
    static Step move(double vx, double vy, double vz, float roll, boolean gravity, java.util.function.Predicate<Fiend> until) {
        return f -> {
            f.rollTarget = roll; f.gravity = gravity;
            if (until.test(f)) return true;
            f.x += vx; f.y += vy; f.z += vz;
            return false;
        };
    }
    /**
     * A leap as ChasmfiendLeap flies it: leap_windup (24) ticks of the "leap" action turning to the landing (unless
     * on a wall), then the parabola to (tx, ty, tz) at leap_speed, apex leap_apex + leap_apex_per x distance, pitched
     * 0.6 of the arc's slope; then "land" on the ground, or onto a wall: held there pitched {@code wallPitch}.
     */
    static Step leap(double tx, double ty, double tz, boolean toWall, float wallPitch) {
        double[] st = new double[6]; int[] n = {0};
        return f -> {
            int t = n[0]++;
            double s = f.scale;
            if (t == 0) { f.act = "leap"; f.actT = 0; st[5] = f.gravity ? 0 : 1; }
            float want = (float) Math.toDegrees(Math.atan2(tz - f.z, tx - f.x)) - 90f;
            if (t < 24) {
                if (st[5] == 0) f.yaw += Math.max(-12, Math.min(12, wrap(want - f.yaw)));
                return false;
            }
            if (t == 24) {
                st[0] = f.x; st[1] = f.y; st[2] = f.z;
                double flat = Math.hypot(tx - f.x, tz - f.z);
                st[3] = Math.max(8, Math.ceil(flat / (0.85 * (0.7 + 0.3 * s))));
                st[4] = 2.5 * (0.6 + 0.4 * s) + 0.18 * flat;
                f.gravity = false; f.leaping = true; f.rollTarget = 0;
            }
            double u = Math.min(1, (t - 24) / st[3]);
            f.x = st[0] + (tx - st[0]) * u; f.z = st[2] + (tz - st[2]) * u;
            f.y = st[1] + (ty - st[1]) * u + 4 * st[4] * u * (1 - u);
            double vy = (ty - st[1]) + 4 * st[4] * (1 - 2 * u), fl = Math.hypot(tx - st[0], tz - st[2]);
            f.pitchTarget = (float) Math.max(-40, Math.min(40, Math.toDegrees(Math.atan2(vy, Math.max(fl, 1e-3))) * 0.6));
            if (toWall) { double k = Math.max(0, Math.min(1, (u - 0.25) / 0.55)); k = k * k * (3 - 2 * k); f.pitchTarget = (float) (f.pitchTarget + (wallPitch - f.pitchTarget) * k); }
            f.yaw += Math.max(-12, Math.min(12, wrap(want - f.yaw)));
            if (u >= 1) {
                f.leaping = false;
                if (toWall) { f.pitchTarget = wallPitch; f.gravity = false; }
                else { f.gravity = true; f.pitchTarget = 0; f.act = "land"; f.actT = 0; }
                return true;
            }
            return false;
        };
    }
    static Step turnTo(float yaw) { return f -> { float off = wrap(yaw - f.yaw); f.yaw += Math.max(-4, Math.min(4, off)); return Math.abs(off) < 1; }; }
    static Step idle(int ticks, float roll) { int[] n = {0}; return f -> { f.rollTarget = roll; return ++n[0] > ticks; }; }
    static float wrap(float d) { d %= 360; if (d >= 180) d -= 360; if (d < -180) d += 360; return d; }

    // ---------------------------------------------------------------- rendering
    static final int WIDTH = 1280, HEIGHT = 720;
    static int[] px = new int[WIDTH * HEIGHT]; static float[] zb = new float[WIDTH * HEIGHT];
    static BufferedImage skin;
    static Matrix4f viewProj;
    static Vector3f light = new Vector3f(0.45f, 0.85f, 0.3f).normalize();
    static Vector3f camPos = new Vector3f();

    static void clear() {
        for (int y = 0; y < HEIGHT; y++) {
            float t = y / (float) HEIGHT;
            int r = (int) (150 + 60 * t), g = (int) (175 + 45 * t), b = (int) (215 + 25 * t);
            int c = (r << 16) | (g << 8) | b;
            Arrays.fill(px, y * WIDTH, (y + 1) * WIDTH, c);
        }
        Arrays.fill(zb, Float.MAX_VALUE);
    }

    /** A textured (or flat) triangle, z-buffered, affine UVs, lit by {@code shade}. */
    static void tri(Vector3f a, Vector3f b, Vector3f c, float[] uv, int flat, float shade, float fog) {
        Vector4f pa = viewProj.transform(new Vector4f(a, 1)), pb = viewProj.transform(new Vector4f(b, 1)), pc = viewProj.transform(new Vector4f(c, 1));
        if (pa.w < 0.1f || pb.w < 0.1f || pc.w < 0.1f) return;
        float ax = (pa.x / pa.w * 0.5f + 0.5f) * WIDTH, ay = (0.5f - pa.y / pa.w * 0.5f) * HEIGHT;
        float bx = (pb.x / pb.w * 0.5f + 0.5f) * WIDTH, by = (0.5f - pb.y / pb.w * 0.5f) * HEIGHT;
        float cx = (pc.x / pc.w * 0.5f + 0.5f) * WIDTH, cy = (0.5f - pc.y / pc.w * 0.5f) * HEIGHT;
        float area = (bx - ax) * (cy - ay) - (cx - ax) * (by - ay);
        if (Math.abs(area) < 1e-6f) return;
        int minX = Math.max(0, (int) Math.floor(Math.min(ax, Math.min(bx, cx)))), maxX = Math.min(WIDTH - 1, (int) Math.ceil(Math.max(ax, Math.max(bx, cx))));
        int minY = Math.max(0, (int) Math.floor(Math.min(ay, Math.min(by, cy)))), maxY = Math.min(HEIGHT - 1, (int) Math.ceil(Math.max(ay, Math.max(by, cy))));
        if (maxX - minX > 4 * WIDTH) return;
        float ia = 1 / pa.w, ib = 1 / pb.w, ic = 1 / pc.w;
        for (int y = minY; y <= maxY; y++) for (int x = minX; x <= maxX; x++) {
            float qx = x + 0.5f, qy = y + 0.5f;
            float w0 = ((bx - qx) * (cy - qy) - (cx - qx) * (by - qy)) / area;
            float w1 = ((cx - qx) * (ay - qy) - (ax - qx) * (cy - qy)) / area;
            float w2 = 1 - w0 - w1;
            if (w0 < 0 || w1 < 0 || w2 < 0) continue;
            float iw = w0 * ia + w1 * ib + w2 * ic;
            float depth = 1 / iw;
            int i = y * WIDTH + x;
            if (depth >= zb[i]) continue;
            int col = flat;
            if (uv != null) {
                float u = (w0 * uv[0] * ia + w1 * uv[2] * ib + w2 * uv[4] * ic) / iw;
                float v = (w0 * uv[1] * ia + w1 * uv[3] * ib + w2 * uv[5] * ic) / iw;
                int tu = Math.max(0, Math.min(skin.getWidth() - 1, (int) u)), tv = Math.max(0, Math.min(skin.getHeight() - 1, (int) v));
                int argb = skin.getRGB(tu, tv);
                if ((argb >>> 24) < 128) continue;
                col = argb & 0xFFFFFF;
            }
            float f = Math.min(1, Math.max(0, (depth - 40 * FOG_K) / (140 * FOG_K))) * fog;
            int r = (int) (((col >> 16) & 255) * shade), g = (int) (((col >> 8) & 255) * shade), bl = (int) ((col & 255) * shade);
            r = (int) (r * (1 - f) + 185 * f); g = (int) (g * (1 - f) + 200 * f); bl = (int) (bl * (1 - f) + 225 * f);
            px[i] = (Math.min(255, r) << 16) | (Math.min(255, g) << 8) | Math.min(255, bl);
            zb[i] = depth;
        }
    }

    static void quad(Vector3f a, Vector3f b, Vector3f c, Vector3f d, float[] uv4, int flat, float fog) {
        Vector3f n = new Vector3f(b).sub(a).cross(new Vector3f(d).sub(a)).normalize();
        Vector3f toCam = new Vector3f(camPos).sub(a);
        if (n.dot(toCam) < 0) { n.negate(); }
        float shade = 0.45f + 0.6f * Math.max(0, n.dot(light));
        if (uv4 == null) { tri(a, b, c, null, flat, shade, fog); tri(a, c, d, null, flat, shade, fog); return; }
        tri(a, b, c, new float[] {uv4[0], uv4[1], uv4[2], uv4[3], uv4[4], uv4[5]}, flat, shade, fog);
        tri(a, c, d, new float[] {uv4[0], uv4[1], uv4[4], uv4[5], uv4[6], uv4[7]}, flat, shade, fog);
    }

    static int blockColor(int t, int x, int y, int z, int face) {
        int h = (x * 73856093) ^ (y * 19349663) ^ (z * 83492791);
        int n = (h >>> 3) % 18 - 9;
        int base = switch (t) { case 1 -> 0x8a7f73; case 2 -> 0x9c8f80; case 3 -> 0x7d6f66; case 4 -> 0x6e6259; default -> 0x777777; };
        if (t == 1 && face == 2) base = 0x9a8c7a; // chasm floor: crem
        if (t == 2) base = face == 2 ? 0x9a9078 : 0x857868; // plateau top
        float k = 0.72f + 0.28f * Math.max(0, Math.min(1, (y - 12) / 48f)); // darker down in the chasm, less light reaches
        int r = Math.max(0, Math.min(255, (int) ((((base >> 16) & 255) + n) * k))), g = Math.max(0, Math.min(255, (int) ((((base >> 8) & 255) + n) * k))), b = Math.max(0, Math.min(255, (int) (((base & 255) + n) * k)));
        return (r << 16) | (g << 8) | b;
    }

    static List<float[]> worldFaces = new ArrayList<>();   // x,y,z,face,type
    static List<float[]> cutFaces = new ArrayList<>();
    static List<float[]> sideFaces = new ArrayList<>(); // the cliff shot: the chasm's bends between it and the camera cut
    static boolean cutaway, sideCut;
    interface Cut { boolean hide(int x, int y, int z); }
    static Cut cut = (x, y, z) -> false;
    static boolean shown(int x, int y, int z) { return solid(x, y, z) && !cut.hide(x, y, z); }
    static void collectCut() { collectCut(cutFaces); }
    static void collectCut(List<float[]> cutFaces) {
        cutFaces.clear();
        int[][] dirs = {{1,0,0},{-1,0,0},{0,1,0},{0,-1,0},{0,0,1},{0,0,-1}};
        for (int x = 0; x < NX; x++) for (int y = 0; y < NY; y++) for (int z = 0; z < NZ; z++) {
            if (!shown(x, y, z)) continue; int t = get(x, y, z);
            for (int f = 0; f < 6; f++) { if (f == 3 && !BOTTOMS) continue; int[] d = dirs[f]; if (!shown(x + d[0], y + d[1], z + d[2])) cutFaces.add(new float[]{x, y, z, f, t}); }
        }
    }
    /** Draw blocks' undersides too (a cave roof seen from below); the chasm shots never look up at one. */
    static boolean BOTTOMS = false;
    static String FOOTER = "Offline render: the real rig code and the real Shattered Plains generator; scripted route, not in-game footage";
    static void collectFaces() {
        int[][] dirs = {{1,0,0},{-1,0,0},{0,1,0},{0,-1,0},{0,0,1},{0,0,-1}};
        for (int x = 0; x < NX; x++) for (int y = 0; y < NY; y++) for (int z = 0; z < NZ; z++) {
            int t = get(x, y, z); if (t == 0) continue;
            for (int f = 0; f < 6; f++) { if (f == 3 && !BOTTOMS) continue; int[] d = dirs[f]; if (!solid(x + d[0], y + d[1], z + d[2])) worldFaces.add(new float[]{x, y, z, f, t}); }
        }
    }
    static void drawWorld(Vector3f focus) {
        for (float[] q : sideCut ? sideFaces : cutaway ? cutFaces : worldFaces) {
            int x = (int) q[0], y = (int) q[1], z = (int) q[2], f = (int) q[3], t = (int) q[4];
            if (Math.abs(x + 0.5f - focus.x) > 110 || Math.abs(z + 0.5f - focus.z) > 110) continue;
            Vector3f a, b, c, d;
            switch (f) {
                case 0 -> { a = v(x+1,y,z); b = v(x+1,y+1,z); c = v(x+1,y+1,z+1); d = v(x+1,y,z+1); }
                case 1 -> { a = v(x,y,z); b = v(x,y,z+1); c = v(x,y+1,z+1); d = v(x,y+1,z); }
                case 2 -> { a = v(x,y+1,z); b = v(x,y+1,z+1); c = v(x+1,y+1,z+1); d = v(x+1,y+1,z); }
                case 3 -> { a = v(x,y,z); b = v(x+1,y,z); c = v(x+1,y,z+1); d = v(x,y,z+1); }
                case 4 -> { a = v(x,y,z+1); b = v(x+1,y,z+1); c = v(x+1,y+1,z+1); d = v(x,y+1,z+1); }
                default -> { a = v(x,y,z); b = v(x,y+1,z); c = v(x+1,y+1,z); d = v(x+1,y,z); }
            }
            Vector3f toCam = new Vector3f(camPos).sub(a.x * 0.5f + c.x * 0.5f, a.y * 0.5f + c.y * 0.5f, a.z * 0.5f + c.z * 0.5f);
            float[] nn = {f == 0 ? 1 : f == 1 ? -1 : 0, f == 2 ? 1 : f == 3 ? -1 : 0, f == 4 ? 1 : f == 5 ? -1 : 0};
            if (toCam.x * nn[0] + toCam.y * nn[1] + toCam.z * nn[2] <= 0) continue;
            quad(a, b, c, d, null, blockColor(t, x, y, z, f), 1);
        }
    }
    static Vector3f v(float x, float y, float z) { return new Vector3f(x, y, z); }

    static void drawFiend(Fiend f, float partial) {
        RigState.Body b = f.bodyAt(partial);
        f.pose.pose(f.state, b, partial, true);
        Matrix4d w = RigState.toWorld(b);
        Matrix4f world = new Matrix4f(w);
        int tw = f.sk.def.texture().get(0), th = f.sk.def.texture().get(1);
        float su = skin.getWidth() / (float) tw, sv = skin.getHeight() / (float) th;
        for (int bi = 0; bi < f.sk.count; bi++) {
            if (HIDE != null && f.sk.names[bi].matches(HIDE)) continue;
            if (f.state.cut[bi]) continue; // a severed bone (a limb, a carapace plate) isn't drawn, as RigRenderer
            Matrix4f m = new Matrix4f(world).mul(f.pose.bones[bi]).scale(1 / 16f, -1 / 16f, -1 / 16f);
            for (RigDef.Cube c : f.sk.bones[bi].cubes()) {
                float g = c.inflate();
                float x0 = c.origin().get(0) - g, y0 = c.origin().get(1) - g, z0 = c.origin().get(2) - g;
                float x1 = c.origin().get(0) + c.size().get(0) + g, y1 = c.origin().get(1) + c.size().get(1) + g, z1 = c.origin().get(2) + c.size().get(2) + g;
                float W_ = c.size().get(0), H = c.size().get(1), D = c.size().get(2);
                float u = c.uv().get(0), vv = c.uv().get(1);
                Vector3f[] p = new Vector3f[8];
                for (int k = 0; k < 8; k++) p[k] = m.transformPosition(new Vector3f((k & 1) != 0 ? x1 : x0, (k & 2) != 0 ? y1 : y0, (k & 4) != 0 ? z1 : z0));
                // faces (model space: y down, -z the head): top = y0, bottom = y1, north = z0, south = z1, west = x0, east = x1
                face(p[0], p[1], p[5], p[4], rect(u + D, vv, u + D + W_, vv + D, su, sv));             // top (y0)
                face(p[2], p[3], p[7], p[6], rect(u + D + W_, vv, u + D + 2 * W_, vv + D, su, sv));    // bottom (y1)
                face(p[0], p[1], p[3], p[2], rect(u + D, vv + D, u + D + W_, vv + D + H, su, sv));     // north (z0)
                face(p[5], p[4], p[6], p[7], rect(u + 2 * D + W_, vv + D, u + 2 * D + 2 * W_, vv + D + H, su, sv)); // south (z1)
                face(p[4], p[0], p[2], p[6], rect(u, vv + D, u + D, vv + D + H, su, sv));             // west (x0)
                face(p[1], p[5], p[7], p[3], rect(u + D + W_, vv + D, u + 2 * D + W_, vv + D + H, su, sv)); // east (x1)
            }
        }
    }
    static float[] rect(float u0, float v0, float u1, float v1, float su, float sv) { return new float[]{u0 * su, v0 * sv, u1 * su, v0 * sv, u1 * su, v1 * sv, u0 * su, v1 * sv}; }
    /** a, b along the top edge; c, d the bottom edge (d under a). */
    static void face(Vector3f a, Vector3f b, Vector3f c, Vector3f d, float[] uv) {
        // quad order a,b,c(=under b),d(=under a)
        quad(a, b, c, d, uv, 0, 1);
    }

    static void label(BufferedImage img, String text, String sub) {
        var g = img.createGraphics();
        g.setRenderingHint(java.awt.RenderingHints.KEY_TEXT_ANTIALIASING, java.awt.RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setColor(new java.awt.Color(0, 0, 0, 140));
        g.fillRoundRect(24, 22, Math.max(380, text.length() * 15 + 40), sub == null ? 50 : 78, 14, 14);
        g.setColor(java.awt.Color.WHITE);
        g.setFont(new java.awt.Font(java.awt.Font.SANS_SERIF, java.awt.Font.BOLD, 26));
        g.drawString(text, 42, 56);
        if (sub != null) { g.setFont(new java.awt.Font(java.awt.Font.SANS_SERIF, java.awt.Font.PLAIN, 18)); g.drawString(sub, 42, 86); }
        g.setFont(new java.awt.Font(java.awt.Font.SANS_SERIF, java.awt.Font.PLAIN, 14));
        g.setColor(new java.awt.Color(255, 255, 255, 200));
        g.drawString(FOOTER, 24, HEIGHT - 18);
        g.dispose();
    }

    // ---------------------------------------------------------------- the film
    /** Shots filmed from a fixed point (by title) rather than following at an offset. */
    static final java.util.Map<String, Vector3f> FIXED = new java.util.HashMap<>();
    record Shot(String title, String sub, Step step, Vector3f camOffset, boolean cutaway, boolean side) {
        Shot(String title, String sub, Step step, Vector3f camOffset, boolean cutaway) { this(title, sub, step, camOffset, cutaway, false); }
    }

    /** Climbs straight up a wall on its right (+x), keeping its belly a little off the rock as the wall goes in and out. */
    static Step climbWall(double speed, float roll, double untilY) {
        return f -> {
            f.rollTarget = roll; f.gravity = false;
            if (f.y >= untilY) return true;
            f.y += speed;
            int yy = (int) Math.floor(f.y + 1.2 * f.scale), zz = (int) Math.floor(f.z);
            int face = (int) Math.floor(f.x);
            while (face < NX && !solid(face, yy, zz)) face++;
            double want = face - 2.0 * f.scale;
            f.x += Math.max(-0.15, Math.min(0.15, want - f.x));
            return false;
        };
    }


    /** Turns to face +x (the wall) at 8 degrees a tick, as Chasmfiend.turnToward, inching to the wall's foot. */
    static Step faceWall() {
        return f -> {
            f.gravity = true; f.rollTarget = 0;
            float off = wrap(-90 - f.yaw);
            f.yaw += Math.max(-8, Math.min(8, off));
            return Math.abs(off) < 1;
        };
    }
    /** Head first up a wall ahead (+x): pitched nose up, pressing into the rock as Chasmfiend.climbUp does. */
    static Step climbHeadFirst(double speed, float pitch, double untilY) {
        return f -> {
            f.pitchTarget = pitch; f.rollTarget = 0; f.gravity = false;
            if (f.y >= untilY) return true;
            double reared = Math.max(0, Math.min(1, f.pitch / pitch)); // as climbUp: up as it rears, closing on the wall
            f.y += speed * reared;
            int yy = (int) Math.floor(f.y + 0.5 * f.scale), zz = (int) Math.floor(f.z);
            int face = (int) Math.floor(f.x);
            while (face < NX && !solid(face, yy, zz)) face++;
            double want = face - WALL_GAP * f.scale;
            double in = want - f.x > 0.3 ? 0.1 * reared : 0.03;
            f.x += Math.max(-0.15, Math.min(in, want - f.x)); // off a ledge at once
            return false;
        };
    }
    static final double WALL_GAP = Double.parseDouble(System.getenv().getOrDefault("WALL_GAP", "1.1"));
    /**
     * Over the top of the wall ahead (+x), as Chasmfiend.climbUp's last part: its middle goes on round the edge (up the
     * face, then on along the top), and its pitch is the slope from its back feet to its front feet as they follow the
     * rock (the back ones still on the face while the front ones are on top), so it bends over the edge a little at a
     * time instead of tipping over at the top. Its middle keeps its height off the rock, the wall's gap turning into its
     * standing height as it comes level.
     */
    static Step overTop(double speed) {
        double[] st = new double[5]; // face x, lip y, gap off the face at the start, whether set, how far along
        return f -> {
            f.rollTarget = 0; f.gravity = false;
            double s = f.sk.def.scale() * f.scale, cy = f.sk.tiltCentre.y * s;
            double cx = f.x, cyW = f.y + cy; // the tilt centre (the pivot the tilt turns about)
            int zz = (int) Math.floor(f.z);
            if (st[3] == 0) {
                int face = (int) Math.floor(f.x);
                while (face < NX && !solid(face, (int) Math.floor(cyW), zz)) face++;
                int top = (int) Math.floor(cyW);
                while (top < NY && solid(face, top, zz)) top++;
                st[0] = face; st[1] = top; st[2] = face - cx; st[3] = 1; st[4] = cyW - top;
            }
            double face = st[0], lip = st[1];
            double reach = 0.55 * headReach(f); // its front and back feet either side of its middle
            // where along the rock its middle is: under the lip (negative, up the face) or past it (on top)
            double u = st[4];
            if (u >= reach + 0.5 && Math.abs(f.pitch) < 2) return true;
            // on as fast as the pitch can follow (it eases 3 degrees a tick)
            u = st[4] = u + (Math.abs(f.pitch - f.pitchTarget) > 6 ? speed * 0.3 : speed);
            double[] fr = rock(face, lip, u + reach), bk = rock(face, lip, u - reach);
            double pitch = Math.toDegrees(Math.atan2(fr[1] - bk[1], fr[0] - bk[0]));
            f.pitchTarget = (float) Math.min(85, pitch);
            // off the rock: the wall's gap on the face, its standing height on top, along the body's own up
            double t = Math.max(0, Math.min(1, pitch / 90)), gap = st[2] * t + cy * (1 - t);
            double r = Math.toRadians(pitch);
            double[] at = rock(face, lip, u);
            double wantX = at[0] - Math.sin(r) * gap, wantY = at[1] + Math.cos(r) * gap;
            f.x += Math.max(-0.2, Math.min(0.2, wantX - cx));
            f.y += Math.max(-0.2, Math.min(0.2, wantY - cyW));
            return false;
        };
    }
    /** The point {@code u} along the rock from the edge: up the face below it (negative), along the top past it. */
    static double[] rock(double face, double lip, double u) { return u < 0 ? new double[] {face, lip + u} : new double[] {face + u, lip}; }
    /** Over the lip, as climbUp's last tick: forward and up, nose coming down. */
    static Step lip() {
        return f -> { f.pitchTarget = 0; f.gravity = false; if (f.x >= 47) return true; f.x += 0.14; f.y += 0.02; return false; };
    }

    /**
     * Head first down the cliff ahead (+z), as Chasmfiend.climbDown does: to the edge, nose down (pitched -{@code pitch})
     * once its middle is over it, then down the face with its belly on the rock behind it, following the face in
     * under an overhang.
     */
    static Step headFirstDown(double speed, float pitch, double untilY) {
        return f -> {
            f.rollTarget = 0; f.gravity = false;
            if (f.y <= untilY) return true;
            int bx = (int) Math.floor(f.x), yy = (int) Math.floor(f.y - 0.5), zz = (int) Math.floor(f.z);
            boolean over = !solid(bx, yy, zz);
            f.pitchTarget = over ? -pitch : 0;
            // the face behind it at its feet: back from where it is to the rock, or on top, forward to the edge
            int face = zz;
            if (over) { while (face > 0 && !solid(bx, yy, face - 1)) face--; } else { while (face < NZ && solid(bx, yy, face)) face++; }
            double dipped = Math.max(0, Math.min(1, -f.pitch / pitch));
            double want = face + WALL_GAP * f.scale;
            double in = over ? 0.1 * dipped + 0.02 : 0.1;
            f.z += Math.max(-in, Math.min(0.15, want - f.z));
            f.y -= speed * dipped;
            return false;
        };
    }
    /**
     * At the foot of the cliff, as climbDown's last part: walks out onto the floor head first, the pitch easing off as
     * its middle comes down to the floor (at its front's length above the floor, still nose down; on it, level).
     */
    /** How far its jaws reach ahead of the tilt centre (blocks). */
    static double headReach(Fiend f) { return (f.sk.front - f.sk.tiltCentre.z) * 1.15 * f.sk.def.scale() * f.scale; }
    static Step levelOut(float pitch) {
        return f -> {
            double floor = GROUND.height(f.x, f.z, f.y, f.y - 40);
            double reach = headReach(f);
            double up = Double.isNaN(floor) ? 0 : f.y - floor;
            // nose down only as far as keeps its jaws a block off the floor
            double sin = Math.max(0, Math.min(Math.sin(Math.toRadians(pitch)), (up - 1) / reach));
            f.pitchTarget = (float) -Math.toDegrees(Math.asin(sin));
            f.gravity = up < 0.3;
            // the chasm is narrower than it is long: it turns along it (west, yaw 90) as it comes level
            float off = wrap(90 - f.yaw);
            f.yaw += Math.max(-3, Math.min(3, off)) * (float) Math.max(0, Math.min(1, (88 - Math.abs(f.pitch)) / 25));
            if (f.gravity && Math.abs(f.pitch) < 2 && Math.abs(off) < 5) return true;
            double r = Math.toRadians(f.yaw);
            double fwd = 0.02 + 0.08 * (1 - Math.abs(f.pitch) / 85); // steep, it comes down more than out
            f.x += -Math.sin(r) * fwd; f.z += Math.cos(r) * fwd;
            // off the foot of the cliff toward the middle of the chasm, so the long body has room to turn along it
            int yy = (int) Math.floor((Double.isNaN(floor) ? f.y : floor) + 2), bx = (int) Math.floor(f.x), zz = (int) Math.floor(f.z);
            int lo = zz, hi = zz;
            while (lo > 0 && !solid(bx, yy, lo - 1)) lo--;
            while (hi < NZ - 1 && !solid(bx, yy, hi + 1)) hi++;
            double mid = (lo + hi + 1) / 2.0;
            f.z += Math.max(-0.08, Math.min(0.08, mid - f.z));
            if (!f.gravity) f.y -= Math.min(up, 0.08);
            return false;
        };
    }

    /** Cuts limbs off (as Chasmfiend's fight does, through the rig's cut bones), then walks on: one tick. */
    static Step sever(String... bones) {
        return f -> {
            for (String b : bones) f.state.setCut(f.sk.bone(b), true);
            int lost = 0;
            for (int i = 0; i < f.sk.legs.length; i++) lost += f.state.legLost(i) ? (f.sk.legs[i].home().x > 0 ? -1 : 1) : 0;
            f.rollTarget = Math.max(-14, Math.min(14, lost * 5)); // it lists toward the side that lost more (+x is its left)
            return true;
        };
    }

    public static void main(String[] args) throws Exception {
        String rigPath = args[0], skinPath = args[1], out = args[2];
        load(args[3]);
        RigDef def = RigDef.CODEC.parse(JsonOps.INSTANCE, com.google.gson.JsonParser.parseString(Files.readString(Path.of(rigPath)))).getOrThrow();
        RigSkeleton sk = new RigSkeleton(def);
        skin = ImageIO.read(new File(skinPath));
        collectFaces();
        // the near wall of each chasm left out of the chasm shots: the north wall of the long chasm, the west wall of the side one
        boolean curve = "curve".equals(System.getenv("ROUTE")); // a bending chasm (patch at 11160, 11120), seen from above
        cut = curve ? (x, y, z) -> y > CURVE_CUT : (x, y, z) -> y > 16 && ((z < 66 && z >= 54 && x >= 45) || (x < 35 && x >= 20 && z < 66));
        collectCut();
        if (!curve) { // the cliff shot, seen along the long chasm from the east (its bulges east of the cliff cut away), and the walk after it from the south (the south wall cut)
            Cut main = cut;
            cut = (x, y, z) -> y > 15 && ((x >= 76 && z >= 58 && z < 84) || (x >= 36 && x < 76 && z >= 74 && z < 90));
            collectCut(sideFaces);
            cut = main;
        }
        Files.createDirectories(Path.of(out));
        Fiend f = new Fiend(sk, 0.8f);
        if (curve) { f.x = 24; f.z = 29; f.yaw = -68; } else if (System.getenv("LEAP") != null) { f.x = 60; f.z = 54; f.yaw = 0; f.y = 70; } else if (System.getenv("PLATES") != null) { f.x = 60; f.z = 54; f.yaw = 180; f.y = 70; } else { f.x = 122; f.z = 70; f.yaw = 90; }
        f.y = f.groundUnder();
        f.begin(); f.end(); f.begin(); f.end();
        float walk = 0.2f;
        List<Shot> shots = new ArrayList<>();
        String gen = "Terrain: the mod's own Shattered Plains generator, seed 1173";
        shots.add(new Shot("Down a chasm on the Shattered Plains", gen, walkTo(96, 70, walk), v(4, 13, -15), true));
        shots.add(new Shot("Legs braced on both walls", "The chasm is narrower than its legs' span", walkTo(52, 69.5, walk), v(4, 13, -15), true));
        shots.add(new Shot("Turning into a side chasm", null, walkTo(39, 58, walk), v(-12, 13, 8), true));
        shots.add(new Shot("Up the side chasm", null, walkTo(36, 22, walk), v(-14, 12, 4), true));
        shots.add(new Shot("Climbing the chasm wall, head first", "Facing the rock, nose up, belly and legs on the wall", faceWall(), v(-8, 6, 15), true));
        shots.add(new Shot("Climbing the chasm wall, head first", "Facing the rock, nose up, belly and legs on the wall", climbHeadFirst(0.12, 85, 24), v(-8, 6, 15), true));
        shots.add(new Shot("Climbing the chasm wall, head first", "45 blocks up, past the strata ledges", climbHeadFirst(0.2, 85, 60.3 - 0.55 * headReach(f) - 4), CAMV != null ? CAMV : v(-13, 3, 12), true));
        shots.add(new Shot("Over the top, bending round the edge", "Front feet on top, back feet on the face: it curls over a little at a time", overTop(0.12), v(-4, 8, 18), true));
        shots.add(new Shot("Over the top, bending round the edge", null, move(0, 0, 0, 0, true, q -> Math.abs(q.pitch) < 2), v(-4, 8, 18), false));
        shots.add(new Shot("Across the plateau", null, walkTo(66, 34, walk), v(-14, 10, -10), false));
        shots.add(new Shot("Head first down a cliff", "To the edge of the long chasm", walkTo(70, 60, walk), v(20, 10, 4), false));
        if (System.getenv("FALL") != null) { // walks off the cliff edge instead of climbing down it, and lands on the chasm floor
            shots.add(new Shot("Off the edge", "Walking off the cliff: legs reach down, then take the landing", walkTo(70, 72, walk), CAMV != null ? CAMV : v(22, 4, 4), false, true));
            shots.add(new Shot("After the landing", "Walking on along the chasm floor", walkTo(62, 70, walk), CAMV != null ? CAMV : v(22, 4, 4), false, true));
        } else {
        String down = "Nose down, belly on the rock, in under the overhang";
        shots.add(new Shot("Head first down a cliff", down, headFirstDown(0.15, 85, 14 + headReach(f)), CAMV != null ? CAMV : v(26, 3, 3), false, true));
        shots.add(new Shot("Head first down a cliff", "Levelling out on the chasm floor", levelOut(85), v(24, 4, 6), false, true));
        if (System.getenv("NO_CUTS") == null) {
            String cutSub = "Two left legs and its left great claw cut off: stumps tucked, it lists and walks on slower";
            shots.add(new Shot("Limbs cut off", cutSub, sever("shin2_left", "shin3_left", "forearm_upper_left"), CAMV != null ? CAMV : v(-2, 10, 21), false, true));
            shots.add(new Shot("Limbs cut off", cutSub, move(0, 0, 0.05, -10, false, q -> { if (q.z < 69.5) return false; q.gravity = true; return true; }), CAMV != null ? CAMV : v(-2, 10, 21), false, true)); // off the cliff's foot first
            shots.add(new Shot("Limbs cut off", cutSub, walkTo(58, 69.5, walk * 0.75f), CAMV != null ? CAMV : v(-2, 10, 21), false, true));
            shots.add(new Shot("Limbs cut off", cutSub, walkTo(47, 69.5, walk * 0.75f), CAMV != null ? CAMV : v(-2, 10, 21), false, true));
        }
        }

        if (System.getenv("PLATES") != null) { // its carapace whole, then plates torn off, then burned away: the flesh under
            shots.clear();
            Vector3f near = CAMV != null ? CAMV : v(9, 7, 9);
            shots.add(new Shot("Carapace whole", "Nine plates over its body segments, each with its own health", walkTo(60, 47, walk * 0.5f), near, false));
            shots.add(new Shot("Plates torn off", "Shell, back and head plates cracked off: the soft flesh under is its weak spot (3x damage)", sever("plate_thorax", "plate_midbody", "plate_head"), near, false));
            shots.add(new Shot("Plates torn off", "Shell, back and head plates cracked off: the soft flesh under is its weak spot (3x damage)", walkTo(60, 40, walk * 0.5f), near, false));
            shots.add(new Shot("Burned away", "Fire chars every plate: the whole carapace gone", sever("plate_forebody", "plate_hindbody", "plate_abdomen1", "plate_abdomen2", "plate_abdomen3", "plate_abdomen4"), near, false));
            shots.add(new Shot("Burned away", "Fire chars every plate: the whole carapace gone", walkTo(60, 33, walk * 0.5f), near, false));
        }
        if (System.getenv("LEAP") != null) { // across the long chasm, back onto its far wall, and off the wall onto the floor
            shots.clear();
            double gapS = WALL_GAP * f.scale;
            int face = 0; // the north wall's face (its furthest bulge) over the body's height at y 36, along x 58..62
            for (int yy = 34; yy <= 46; yy++) for (int xx = 58; xx <= 62; xx++) { int fz = 75; while (fz > 0 && !solid(xx, yy, fz - 1)) fz--; face = Math.max(face, fz); }
            FIXED.put("The tell", v(40, 66, 74)); FIXED.put("Across the chasm", v(40, 66, 74));
            FIXED.put("Onto the wall", v(44, 56, 74)); FIXED.put("Off the wall onto the floor", v(46, 52, 73));
            Vector3f side = CAMV != null ? CAMV : v(-24, 4, 0);
            shots.add(new Shot("The tell", "It sinks and coils, claws up, mandibles wide: a low trumpet, then the rattle", walkTo(60, 61, walk), side, false));
            shots.add(new Shot("The tell", "It sinks and coils, claws up, mandibles wide: a low trumpet, then the rattle", turnTo(0), side, false));
            shots.add(new Shot("Across the chasm", "20 blocks over a 45-deep chasm: legs drawn up, then reaching for the far rim", leap(60, 50, 82, false, 0), side, false));
            shots.add(new Shot("Across the chasm", "It lands claws first and comes up out of the crouch", idle(34, 0), side, false));
            shots.add(new Shot("Onto the wall", "Back at the chasm's far wall: it strikes the rock and holds on, nose up", turnTo(180), side, false));
            shots.add(new Shot("Onto the wall", "Back at the chasm's far wall: it strikes the rock and holds on, nose up", leap(60, 36, face + gapS, true, 85), side, false));
            shots.add(new Shot("Onto the wall", "Back at the chasm's far wall: it strikes the rock and holds on, nose up", idle(30, 0), side, false));
            shots.add(new Shot("Off the wall onto the floor", "Prey on the chasm floor below: it coils on the wall, then drops on them", leap(72, 14, 72, false, 0), side, false));
            shots.add(new Shot("Off the wall onto the floor", "It lands claws first and comes up out of the crouch", idle(40, 0), side, false));
        }
        if (curve) {
            shots.clear();
            String what = System.getenv().getOrDefault("CURVE_TITLE", "Round a bend in a narrow chasm");
            String sub = System.getenv().getOrDefault("CURVE_SUB", "The body follows the path its head took");
            double[][] way = {{45, 36}, {57, 46}, {71, 54}, {80, 62}, {92, 70}, {98, 80}, {98, 92}, {96, 108}, {92, 126}, {88, 140}};
            for (double[] w : way) shots.add(new Shot(what, sub, walkTo(w[0], w[1], walk), CAMV != null ? CAMV : v(0, 38, -3), true));
        }
        Vector3f cam = null, look = null;
        int frame = 0;
        BufferedImage img = new BufferedImage(WIDTH, HEIGHT, BufferedImage.TYPE_INT_RGB);
        if (System.getenv("LINEUP_AT") != null) { frame = Integer.parseInt(System.getenv("LINEUP_AT")); shots.clear(); }
        for (Shot s : shots) {
            cutaway = s.cutaway; sideCut = s.side;
            String sub0 = s.sub;
            int guard = 0;
            while (guard++ < 3000) {
                f.begin();
                boolean done = s.step.tick(f);
                f.end();
                for (int sub = 0; sub < 2; sub++) {
                    float partial = sub * 0.5f + 0.5f;
                    Vector3f at = v((float) (f.px + (f.x - f.px) * partial), (float) (f.py + (f.y - f.py) * partial) + 1.5f, (float) (f.pz + (f.z - f.pz) * partial));
                    Vector3f wantCam = FIXED.containsKey(s.title) ? new Vector3f(FIXED.get(s.title)) : new Vector3f(at).add(s.camOffset);
                    // a new title is a cut: the camera jumps there (eased from the last shot's spot, the creature walked into it)
                    if (cam == null || !s.title.equals(lastTitle)) { cam = new Vector3f(wantCam); look = new Vector3f(at); lastTitle = s.title; }
                    cam.lerp(wantCam, 0.03f); look.lerp(at, 0.12f);
                    if (System.getenv("FALLDBG") != null && (s.title.startsWith("Off") || s.title.startsWith("After"))) { StringBuilder fy = new StringBuilder(); for (var l : f.state.legs) fy.append(String.format(" %.1f", l.foot.y - f.y)); System.out.printf("fall frame %d y %.2f air %b lift %.2f pitch %.0f roll %.0f tilt %.0f/%.0f feet%s%n", frame, f.y, f.body.airborne, f.state.lift, Math.toDegrees(f.state.pitch), Math.toDegrees(f.state.roll), Math.toDegrees(f.body.tiltPitch), Math.toDegrees(f.body.tiltRoll), fy); }
                    if (System.getenv("SURGEDBG") != null && s.title.startsWith("Climbing")) System.out.printf("surge frame %d %.3f%n", frame, f.state.surge);
                    if (METRICS) { metrics(f, partial, s.title); frame++; continue; }
                    if (frame < FROM || frame > UPTO) { frame++; continue; }
                    renderFrame(img, cam, look, s.title, (sub0 == null ? "" : sub0) + (sideCut ? "   (chasm walls cut away)" : cutaway ? (curve ? "   (rock above the chasm cut away)" : "   (near wall cut away)") : ""), () -> { drawWorld(look()); drawFiend(f, partial); });
                    ImageIO.write(img, "png", new File(out, String.format("f%05d.png", frame++)));
                }
                if (done) break;
            }
            System.out.println(s.title + " -> frame " + frame + " at " + String.format("%.1f %.1f %.1f roll %.0f braced %d", f.x, f.y, f.z, f.roll, f.state.braced()));
        }
        if (METRICS) { bad.forEach((t, c) -> System.out.printf("%-40s frames %5d knee jumps %4d foot jumps %4d knee snaps %4d foot snaps %4d%n", t, c[2], c[0], c[1], snaps.getOrDefault(t, new int[2])[0], snaps.getOrDefault(t, new int[2])[1])); clips.forEach((t, c) -> System.out.printf("%-40s head in rock %4d tail in rock %4d%n", t, c[0], c[1])); crossings.forEach((t, c) -> System.out.printf("%-40s legs crossing %4d%n", t, c[0])); printJerks(40); printVolume(40); feet.forEach((t, c) -> System.out.printf("%-40s planted feet on air %5d shin in rock 0.25 %5d 0.75 %5d foot in rock %5d leg through rock %5d deep %5d of %6d leg-frames; trunk in rock %4d frames%n", t, c[0], c[1], c[3], c[4], c[5], c[6], c[2], trunk.getOrDefault(t, new int[1])[0])); return; }
        if (curve) { System.out.println("frames " + frame); return; }
        if (frame > UPTO && System.getenv("SIZES") == null) { System.out.println("frames " + frame); return; }
        // the sizes on the plateau: young, grown, elder, ancient side by side
        float[] sizes = {0.5f, 1.0f, 1.5f, 2.4f};
        String[] names = {"young 0.5x", "grown 1.0x", "elder 1.5x", "ancient 2.4x"};
        List<Fiend> line = new ArrayList<>();
        double xx = 42;
        for (int i = 0; i < 4; i++) {
            Fiend g = new Fiend(sk, sizes[i]);
            xx += 3 + 8 * sizes[i]; g.x = xx; xx += 8 * sizes[i]; g.z = 22; g.y = NY; g.y = g.groundUnder(); // (from the top: from 0 it found the rock under the plateau)
            g.begin(); g.end(); line.add(g);
            System.out.printf("size %.1f at %.1f %.1f %.1f%n", sizes[i], g.x, g.y, g.z);
        }
        cutaway = false;
        Vector3f lineLook = v((float) ((line.get(0).x - 4 + line.get(3).x + 10) / 2), 64, 0);
        for (int t = 0; t < 160; t++) {
            for (Fiend g : line) { g.begin(); walkTo(g.x, 200, 0.02 * g.scale + 0.03).tick(g); g.end(); }
            for (int sub = 0; sub < 2; sub++) {
                float partial = sub * 0.5f + 0.5f;
                Vector3f lk = new Vector3f(lineLook).add(0, 0, (float) line.get(0).z);
                Vector3f cm = new Vector3f(lk).add(0, 34, 92);
                renderFrame(img, cm, lk, "Sizes: young, grown, elder, ancient", String.join("   ", names), () -> {
                    drawWorld(lk);
                    for (Fiend g : line) drawFiend(g, partial);
                });
                ImageIO.write(img, "png", new File(out, String.format("f%05d.png", frame++)));
            }
        }
        System.out.println("frames " + frame);
    }
    static final boolean METRICS = System.getenv("METRICS") != null;
    static final int CURVE_CUT = Integer.parseInt(System.getenv().getOrDefault("CURVE_CUT", "21"));
    static final Vector3f CAMV = System.getenv("CAMV") == null ? null : parseV(System.getenv("CAMV"));
    static Vector3f parseV(String s) { String[] a = s.split(","); return new Vector3f(Float.parseFloat(a[0]), Float.parseFloat(a[1]), Float.parseFloat(a[2])); }
    static final int FROM = Integer.parseInt(System.getenv().getOrDefault("FROM", "0")), UPTO = Integer.parseInt(System.getenv().getOrDefault("UPTO", "999999"));
    static Vector3d[] lastKnee, lastFoot; static double lastBx, lastBy, lastBz;
    static java.util.Map<String, int[]> bad = new java.util.LinkedHashMap<>();
    /** Per drawn frame: how far each knee and foot moved beyond the body's own motion; counts jumps over 0.35 x scale. */
    static final java.util.Map<String, int[]> jerks = new java.util.LinkedHashMap<>();
    static final java.util.Map<String, int[]> crossings = new java.util.LinkedHashMap<>();
    static final java.util.Map<String, int[]> feet = new java.util.LinkedHashMap<>();
    static final java.util.Map<String, int[]> trunk = new java.util.LinkedHashMap<>();
    /** Per shot: frames, body bobs (its height turning back), body pitch/roll wobbles (turning back), steps, short steps, steps back to where the foot just was. */
    static final java.util.Map<String, int[]> wobble = new java.util.LinkedHashMap<>();
    static double wobH = Double.NaN, wobVH, wobP = Double.NaN, wobVP, wobR = Double.NaN, wobVR;
    static boolean[] wobStep; static Vector3d[] wobFrom, wobPrevFrom; static double[][] wobA, wobV; static java.util.Map<String, double[]> wobSplit; static int[][] wobChain = new int[16][2];
    static final boolean FEETLOG = System.getenv("FEETLOG") != null;
    static int brCount;
    /** Fog starts this many times further off (a course scaled up for a big body). */
    static float FOG_K = 1;
    static final boolean CROSSLOG = System.getenv("CROSSLOG") != null;
    /** The closest distance between segments p1-q1 and p2-q2 (Ericson, Real-Time Collision Detection, 5.1.9). */
    static double segDist(Vector3d p1, Vector3d q1, Vector3d p2, Vector3d q2) {
        Vector3d d1 = new Vector3d(q1).sub(p1), d2 = new Vector3d(q2).sub(p2), r = new Vector3d(p1).sub(p2);
        double a = d1.dot(d1), e = d2.dot(d2), f2 = d2.dot(r), s, t;
        if (a < 1e-9 && e < 1e-9) return p1.distance(p2);
        if (a < 1e-9) { s = 0; t = Math.max(0, Math.min(1, f2 / e)); }
        else { double c = d1.dot(r);
            if (e < 1e-9) { t = 0; s = Math.max(0, Math.min(1, -c / a)); }
            else { double bq = d1.dot(d2), den = a * e - bq * bq;
                s = den > 1e-12 ? Math.max(0, Math.min(1, (bq * f2 - c * e) / den)) : 0;
                t = (bq * s + f2) / e;
                if (t < 0) { t = 0; s = Math.max(0, Math.min(1, -c / a)); } else if (t > 1) { t = 1; s = Math.max(0, Math.min(1, (bq - c) / a)); } } }
        Vector3d c1 = new Vector3d(d1).mul(s).add(p1), c2 = new Vector3d(d2).mul(t).add(p2);
        return c1.distance(c2);
    }
    static final Vector3d[][] jerkHist = new Vector3d[2][2];
    static final java.util.Map<String, int[]> shakes = new java.util.LinkedHashMap<>();
    static void printJerks(int width) { jerks.forEach((t, c) -> System.out.printf("%-" + width + "s head jerks %4d head shakes %4d tail jerks %4d%n", t, c[0], shakes.getOrDefault(t, new int[1])[0], c[1])); }
    static void metrics(Fiend f, float partial, String title) {
        RigState.Body b = f.bodyAt(partial);
        f.pose.pose(f.state, b, partial, true);
        Matrix4d w = RigState.toWorld(b);
        int n = f.sk.legs.length;
        Vector3d[] knee = new Vector3d[n], foot = new Vector3d[n];
        for (int i = 0; i < n; i++) {
            Vector3f k = f.pose.point(f.sk.legs[i].lower(), new Vector3f());
            knee[i] = w.transformPosition(new Vector3d(k.x, k.y, k.z));
            foot[i] = f.state.foot(i, partial, b.scale);
        }
        if (lastKnee != null) {
            double dx = b.x - lastBx, dy = b.y - lastBy, dz = b.z - lastBz;
            int[] c = bad.computeIfAbsent(title, t -> new int[3]);
            c[2]++;
            for (int i = 0; i < n; i++) {
                double kj = knee[i].distance(lastKnee[i].x + dx, lastKnee[i].y + dy, lastKnee[i].z + dz);
                double fj = foot[i].distance(lastFoot[i]);
                if (kj > 0.35 * b.scale) { c[0]++; if (title.startsWith("Climbing") && c[0] % 100 == 5 || c[0] < 2) System.out.printf("  knee jump %s leg %d %.2f braced %b stepping %b foot moved %.2f hipToFoot %.2f%n", title, i, kj, f.state.legs[i].braced, f.state.legs[i].stepping, fj, foot[i].distance(knee[i])); }
                if (fj > 0.6 * b.scale) { c[1]++; if (c[1] < 4) System.out.printf("  foot jump %s leg %d %.2f braced %b stepping %b%n", title, i, fj, f.state.legs[i].braced, f.state.legs[i].stepping); }
            }
        }
        if (System.getenv("YAWLOG") != null && partial == 1f) { float sum = 0; for (float y : f.state.chainYaw[0]) sum += y; float fore = 0; for (float y : f.state.chainYaw[1]) fore += y; System.out.printf("  tailyaw %.1f %.1f %.1f %.2f fore %.2f bend %.2f %.2f%n", b.x, b.y, b.z, sum, fore, f.state.chainClear[1][0], f.state.chainClear[1][1]); }
        if (TRACE >= 0 && title.startsWith(TRACE_SHOT)) { Vector3d ft = foot[TRACE]; float tt = 0, dd = 0; try { var fl = RigState.LegState.class.getDeclaredField("t"); fl.setAccessible(true); tt = fl.getFloat(f.state.legs[TRACE]); var fd = RigState.LegState.class.getDeclaredField("dt"); fd.setAccessible(true); dd = fd.getFloat(f.state.legs[TRACE]); } catch (Exception e) {} System.out.printf("  trace t %.2f dt %.2f %.2f %.2f %.2f braced %b stepping %b body %.2f %.2f %.2f%n", tt, dd, ft.x, ft.y, ft.z, f.state.legs[TRACE].braced, f.state.legs[TRACE].stepping, b.x, b.y, b.z); }
        if (WALLLOG && partial == 1f && f.body.age % 10 == 0) { // how stretched the legs are and how far the spine is off the rock
            double str = 0; int m = 0; double kneeOut = 0;
            for (int i = 0; i < n; i++) { if (f.state.legLost(i)) continue; Vector3f h = f.pose.point(f.sk.legs[i].upper(), new Vector3f()); Vector3d hw = w.transformPosition(new Vector3d(h.x, h.y, h.z));
                str += hw.distance(foot[i]) / ((f.sk.legs[i].l1() + f.sk.legs[i].l2()) * b.scale); m++; }
            Vector3f c = f.sk.tiltCentre; Vector3d cw = w.transformPosition(new Vector3d(c.x, c.y, c.z));
            Vector3d dd = w.transformDirection(new Vector3d(0, 0, Math.signum(b.tiltPitch))); dd.y = 0; double gapc = dd.lengthSquared() < 1e-6 ? Double.NaN : GROUND.wall(cw.x, cw.y, cw.z, dd.normalize().x, dd.z, 20);
            if (System.getenv("LEGLOG") != null) for (int i = 4; i < 6; i++) { Vector3f h = f.pose.point(f.sk.legs[i].upper(), new Vector3f()); Vector3f kk = f.pose.point(f.sk.legs[i].lower(), new Vector3f()); Vector3d hw = w.transformPosition(new Vector3d(h.x, h.y, h.z)); Vector3d kw = w.transformPosition(new Vector3d(kk.x, kk.y, kk.z));
                System.out.printf("    leg %d hip %.2f %.2f %.2f knee %.2f %.2f %.2f foot %.2f %.2f %.2f L %.2f%n", i, hw.x, hw.y, hw.z, kw.x, kw.y, kw.z, foot[i].x, foot[i].y, foot[i].z, (f.sk.legs[i].l1() + f.sk.legs[i].l2()) * b.scale); }
            System.out.printf("  wall %s y %.1f pitch %.0f stretch %.2f centre %.2f %.2f %.2f toWall %.2f hipY %.2f s %.2f standoff %.2f braced %d%n", title, b.y, Math.toDegrees(b.tiltPitch), str / m, cw.x, cw.y, cw.z, gapc, f.sk.legs[2].hip().y * b.scale, b.scale, f.state.standoff, f.state.braced());
        }
        { // jerks: a head or tail point (in the body's own frame) whose speed changes by more than 0.12 blocks a frame
            // a frame, scaled: a sudden start or stop of a bend, which reads as a jolt on screen
            int[] c = jerks.computeIfAbsent(title, t -> new int[2]);
            String[] pts = {"head", "telson"};
            for (int k = 0; k < 2; k++) {
                Vector3f p = f.pose.point(f.sk.bone(pts[k]), new Vector3f());
                Vector3d now = new Vector3d(p.x, p.y, p.z).mul(b.scale);
                Vector3d[] h = jerkHist[k];
                if (h[0] != null && h[1] != null) {
                    double acc = new Vector3d(now).sub(new Vector3d(h[0]).mul(2)).add(h[1]).length();
                    if (acc > 0.12 * b.scale) c[k]++;
                    // shakes: the point turns back on itself (moving more than 0.01 blocks a frame, scaled, both
                    // frames): a head knocked back and forth by the rock
                    Vector3d v1 = new Vector3d(now).sub(h[0]), v0 = new Vector3d(h[0]).sub(h[1]);
                    if (k == 0 && v1.length() > 0.01 * b.scale && v0.length() > 0.01 * b.scale && v1.dot(v0) < -0.5 * v1.length() * v0.length()) { shakes.computeIfAbsent(title, t -> new int[1])[0]++; if (System.getenv("SHAKELOG") != null) System.out.printf("  SHAKE %s%n", title); }
                }
                h[1] = h[0]; h[0] = now;
            }
            if (System.getenv("SHAKELOG") != null && title.startsWith(System.getenv("SHAKELOG"))) {
                RigState st = f.state; int hc = 1;
                System.out.printf("  H pitch %.3f %.3f clear %.3f %.3f yaw %.3f %.3f cyaw %.3f %.3f lift %.3f pitchB %.3f%n", st.chainPitch[hc][0], st.chainPitch[hc][1], st.chainClear[hc][0], st.chainClear[hc][1], st.chainYaw[hc][0], st.chainYaw[hc][1], st.chainClearYaw[hc][0], st.chainClearYaw[hc][1], st.lift, st.pitch);
            }
            if (System.getenv("JERKLOG") != null) {
                float cl = 0, pi = 0, ya = 0; for (int i = 0; i < f.state.chainClear[0].length; i++) { cl += Math.abs(f.state.chainClear[0][i]); pi += f.state.chainPitch[0][i]; ya += f.state.chainYaw[0][i]; }
                float hc = f.state.chainClear[1][0] + f.state.chainClear[1][1];
                System.out.printf("  J %s clear %.3f pitch %.3f yaw %.3f headclear %.3f y %.2f%n", title.substring(0, 6), cl, pi, ya, hc, b.y);
            }
        }
        if (System.getenv("BRLOG") != null && title.startsWith(System.getenv("BRLOG")) && (brCount++ % 20) == 0) {
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < n; i++) { Vector3f h = f.pose.point(f.sk.legs[i].upper(), new Vector3f()); Vector3d hw = w.transformPosition(new Vector3d(h.x, h.y, h.z));
                sb.append(String.format(" %d:%s%s d%.1f dy%.1f", i, f.state.legs[i].braced ? "B" : "-", f.state.legs[i].stepping ? "s" : "p", foot[i].distance(hw), foot[i].y - hw.y)); }
            System.out.printf("  BR age %.0f roll %.0f%s%n", f.body.age, Math.toDegrees(b.tiltRoll), sb);
        }
        if (System.getenv("SIDELOG") != null) { // feet on the wrong side of the body from their hips
            Matrix4d iw = new Matrix4d(w).invert(); StringBuilder sb = new StringBuilder();
            for (int i = 0; i + 1 < n; i += 2) { Vector3f hl = f.pose.point(f.sk.legs[i].upper(), new Vector3f()), hr = f.pose.point(f.sk.legs[i + 1].upper(), new Vector3f());
                Vector3f lat = new Vector3f(hl).sub(hr); Vector3f mid = new Vector3f(hl).add(hr).mul(0.5f); lat.normalize();
                for (int k = i; k <= i + 1; k++) { Vector3d fr = iw.transformPosition(new Vector3d(foot[k])); float side = new Vector3f((float) fr.x, (float) fr.y, (float) fr.z).sub(mid).dot(lat);
                    if ((k == i ? side : -side) < -0.3f) sb.append(String.format(" %d(%.1f st %b br %b)", k, side, f.state.legs[k].stepping, f.state.legs[k].braced)); } }
            { Vector3f c = f.sk.tiltCentre; Matrix4d tl = new Matrix4d(w).translate(c.x, c.y, c.z).rotateX(-b.tiltPitch).rotateZ(b.tiltRoll).translate(-c.x, -c.y, -c.z);
              Vector3f h = f.pose.point(f.sk.legs[0].upper(), new Vector3f()); Vector3d hw = w.transformPosition(new Vector3d(h.x, h.y, h.z)); Vector3d tw = tl.transformPosition(new Vector3d(f.sk.legs[0].hip()));
              Vector3d bel = tl.transformDirection(new Vector3d(0, -1, 0)).normalize(); Vector3d ctr = tl.transformPosition(new Vector3d(c.x, c.y, c.z)); int hitB = -1, hitA = -1;
              for (int k = 1; k <= 24; k++) { double t = k * 0.5; if (hitB < 0 && solid((int) Math.floor(ctr.x + bel.x * t), (int) Math.floor(ctr.y + bel.y * t), (int) Math.floor(ctr.z + bel.z * t))) hitB = k; if (hitA < 0 && solid((int) Math.floor(ctr.x - bel.x * t), (int) Math.floor(ctr.y - bel.y * t), (int) Math.floor(ctr.z - bel.z * t))) hitA = k; }
              if (sb.length() > 0) sb.append(String.format(" | belly %.2f %.2f %.2f rock at belly %.1f at back %.1f", bel.x, bel.y, bel.z, hitB * 0.5, hitA * 0.5));
              if (sb.length() > 0) sb.append(String.format(" | hip0 pose %.1f %.1f %.1f state %.1f %.1f %.1f statePitch %.0f roll %.0f", hw.x, hw.y, hw.z, tw.x, tw.y, tw.z, Math.toDegrees(f.state.pitch), Math.toDegrees(f.state.roll))); }
            if (sb.length() > 0) System.out.printf("  SIDE %s age %.0f pitch %.0f roll %.0f:%s%n", title.substring(0, 6), f.body.age, Math.toDegrees(b.tiltPitch), Math.toDegrees(b.tiltRoll), sb);
        }
        { // legs through legs: the closest approach of two legs' segments (hip-knee, knee-foot), any pair, under a
            // leg's own thickness (0.25 blocks a scale) counts as one leg passing through another
            int[] c = crossings.computeIfAbsent(title, t -> new int[1]);
            Vector3d[] hip = new Vector3d[n];
            for (int i = 0; i < n; i++) {
                Vector3f h = f.pose.point(f.sk.legs[i].upper(), new Vector3f());
                hip[i] = w.transformPosition(new Vector3d(h.x, h.y, h.z));
            }
            boolean any = false;
            for (int i = 0; i < n && !any; i++) for (int j = i + 1; j < n && !any; j++) {
                if (f.state.legLost(i) || f.state.legLost(j)) continue;
                Vector3d[][] si = {{hip[i], knee[i]}, {knee[i], foot[i]}}, sj = {{hip[j], knee[j]}, {knee[j], foot[j]}};
                for (Vector3d[] a : si) for (Vector3d[] bb : sj) {
                    if (a == si[0] && bb == sj[0]) continue; // hip to knee of two legs side by side meet at the body
                    double sd = segDist(a[0], a[1], bb[0], bb[1]);
                    if (CROSSLOG && f.body.age < 3) System.out.printf("  rest dist legs %d %d %.2f (scale %.2f)%n", i, j, sd, b.scale);
                    if (sd < 0.25 * b.scale) { any = true; if (CROSSLOG) { Matrix4d iw = new Matrix4d(w).invert(); Vector3d[] q = {hip[i], knee[i], foot[i], hip[j], knee[j], foot[j]}; StringBuilder sb = new StringBuilder(); for (Vector3d v : q) { Vector3d r = iw.transformPosition(new Vector3d(v)); sb.append(String.format(" (%.2f %.2f %.2f)", r.x, r.y, r.z)); } System.out.printf("  cross %s legs %d %d %s %s d %.2f step %b %b%s%n", title.substring(0, Math.min(6, title.length())).replace(' ', '_'), i, j, a == si[0] ? "U" : "L", bb == sj[0] ? "U" : "L", sd, f.state.legs[i].stepping, f.state.legs[j].stepping, sb); } }
                }
            }
            if (any) c[0]++;
        }
        { // wobble: the drawn body's height, pitch and roll turning back and forth, and legs stepping to and fro
            int[] c = wobble.computeIfAbsent(title, t -> new int[10]);
            c[0]++;
            double hh = b.y + RigState.lerp(partial, f.state.prevLift, f.state.lift) * b.scale;
            double pp = Math.toDegrees(RigState.lerp(partial, f.state.prevPitch, f.state.pitch) + b.tiltPitch);
            double rr = Math.toDegrees(RigState.lerp(partial, f.state.prevRoll, f.state.roll) + b.tiltRoll);
            if (!Double.isNaN(wobH)) {
                double vh = hh - wobH, vp = pp - wobP, vr = rr - wobR;
                if (Math.abs(vh) > 0.01 * b.scale && Math.abs(wobVH) > 0.01 * b.scale && Math.signum(vh) != Math.signum(wobVH)) c[1]++;
                if (Math.abs(vp) > 0.3 && Math.abs(wobVP) > 0.3 && Math.signum(vp) != Math.signum(wobVP) || Math.abs(vr) > 0.3 && Math.abs(wobVR) > 0.3 && Math.signum(vr) != Math.signum(wobVR)) c[2]++;
                if (Math.abs(vh) > 0.01 * b.scale) wobVH = vh;
                if (Math.abs(vp) > 0.3) wobVP = vp;
                if (Math.abs(vr) > 0.3) wobVR = vr;
            }
            wobH = hh; wobP = pp; wobR = rr;
            { // the spine: a joint's bend (pitch and clearance; yaw and its clearance) turning back at more than half a degree a frame
                int nc = f.state.chainPitch.length;
                if (wobA == null || wobA.length != nc * 2) { wobA = new double[nc * 2][]; wobV = new double[nc * 2][]; }
                for (int ch = 0; ch < nc; ch++) for (int ax = 0; ax < 2; ax++) {
                    int m = f.state.chainPitch[ch].length, key = ch * 2 + ax;
                    if (wobA[key] == null || wobA[key].length != m) { wobA[key] = new double[m]; wobV[key] = new double[m]; java.util.Arrays.fill(wobA[key], Double.NaN); }
                    for (int j = 0; j < m; j++) {
                        double a = Math.toDegrees(ax == 0 ? RigState.lerp(partial, f.state.prevChainPitch[ch][j], f.state.chainPitch[ch][j]) + RigState.lerp(partial, f.state.prevChainClear[ch][j], f.state.chainClear[ch][j])
                                : RigState.lerp(partial, f.state.prevChainYaw[ch][j], f.state.chainYaw[ch][j]) + RigState.lerp(partial, f.state.prevChainClearYaw[ch][j], f.state.chainClearYaw[ch][j]));
                        if (ax == 0 && System.getenv("WOBSPLIT") != null) { // which part flips: the lag (chainPitch) or the clearance
                            double[] parts = {Math.toDegrees(RigState.lerp(partial, f.state.prevChainPitch[ch][j], f.state.chainPitch[ch][j])), Math.toDegrees(RigState.lerp(partial, f.state.prevChainClear[ch][j], f.state.chainClear[ch][j]))};
                            if (wobSplit == null) wobSplit = new java.util.HashMap<>();
                            for (int q = 0; q < 2; q++) {
                                String kk = ch + ":" + j + ":" + q; double[] st = wobSplit.computeIfAbsent(kk, z -> new double[] {Double.NaN, 0});
                                if (!Double.isNaN(st[0])) { double v = parts[q] - st[0]; if (Math.abs(v) > 0.5 && Math.abs(st[1]) > 0.5 && Math.signum(v) != Math.signum(st[1])) { c[8 + q]++; wobChain[ch][q]++; } if (Math.abs(v) > 0.5) st[1] = v; }
                                st[0] = parts[q];
                            }
                        }
                        if (!Double.isNaN(wobA[key][j])) {
                            double v = a - wobA[key][j];
                            if (Math.abs(v) > 0.5 && Math.abs(wobV[key][j]) > 0.5 && Math.signum(v) != Math.signum(wobV[key][j])) c[6 + ax]++;
                            if (Math.abs(v) > 0.5) wobV[key][j] = v;
                        }
                        wobA[key][j] = a;
                    }
                }
            }
            if (wobStep == null || wobStep.length != n) { wobStep = new boolean[n]; wobFrom = new Vector3d[n]; wobPrevFrom = new Vector3d[n]; }
            for (int i = 0; i < n; i++) {
                boolean st = f.state.legs[i].stepping;
                if (st && !wobStep[i]) {
                    Vector3d at = new Vector3d(f.state.legs[i].foot);
                    c[3]++;
                    wobPrevFrom[i] = wobFrom[i];
                    wobFrom[i] = at;
                } else if (!st && wobStep[i] && wobFrom[i] != null) {
                    double len = wobFrom[i].distance(f.state.legs[i].foot);
                    if (len < 0.35 * b.scale) c[4]++;
                    if (wobPrevFrom[i] != null && wobPrevFrom[i].distance(f.state.legs[i].foot) < 0.3 * b.scale && len > 0.3 * b.scale) c[5]++;
                }
                wobStep[i] = st;
            }
        }
        { // feet: a planted foot further than half a block from any rock is holding air; a foot point inside a
            // solid block is sunk in it (the foot, and a point a quarter block up its shin)
            int[] c = feet.computeIfAbsent(title, t -> new int[7]);
            for (int i = 0; i < n; i++) {
                if (f.state.legLost(i)) continue;
                Vector3d q = foot[i];
                boolean near = false;
                for (int dx = -1; dx <= 1 && !near; dx++) for (int dy = -1; dy <= 1 && !near; dy++) for (int dz = -1; dz <= 1 && !near; dz++)
                    near = solid((int) Math.floor(q.x + dx * 0.5 * b.scale), (int) Math.floor(q.y + dy * 0.5 * b.scale), (int) Math.floor(q.z + dz * 0.5 * b.scale));
                if (!f.state.legs[i].stepping && !near) { c[0]++; if (FEETLOG) System.out.printf("  air foot %s leg %d braced %b at %.1f %.1f %.1f%n", title, i, f.state.legs[i].braced, q.x, q.y, q.z); }
                Vector3d up = new Vector3d(knee[i]).sub(q); if (up.length() > 1e-6) up.normalize(0.25 * b.scale);
                Vector3d q2 = new Vector3d(q).add(up);
                if (solid((int) Math.floor(q2.x), (int) Math.floor(q2.y), (int) Math.floor(q2.z))) c[1]++;
                Vector3d q3 = new Vector3d(q).add(new Vector3d(up).mul(3)); // three quarters of a block up the shin
                if (solid((int) Math.floor(q3.x), (int) Math.floor(q3.y), (int) Math.floor(q3.z))) { c[3]++; if (FEETLOG) { boolean fin = solid((int) Math.floor(q.x), (int) Math.floor(q.y + 0.05), (int) Math.floor(q.z)); boolean kin = solid((int) Math.floor(knee[i].x), (int) Math.floor(knee[i].y), (int) Math.floor(knee[i].z)); Vector3d target = f.state.legs[i].stepping ? null : null; System.out.printf("  sunk %s leg %d braced %b stepping %b footIn %b kneeIn %b foot %.2f %.2f %.2f knee %.2f %.2f %.2f%n", title.substring(0, Math.min(8, title.length())), i, f.state.legs[i].braced, f.state.legs[i].stepping, fin, kin, q.x, q.y, q.z, knee[i].x, knee[i].y, knee[i].z); } }
                if (solid((int) Math.floor(q.x), (int) Math.floor(q.y + 0.05), (int) Math.floor(q.z))) c[4]++;
                { // the leg through rock: any point along the thigh, or the shin above its last third of a block a scale
                    Vector3f hp = f.pose.point(f.sk.legs[i].upper(), new Vector3f());
                    Vector3d hw = w.transformPosition(new Vector3d(hp.x, hp.y, hp.z));
                    double shin = knee[i].distance(q), keep = shin < 1e-6 ? 0 : Math.max(0, 1 - 0.35 * b.scale / shin);
                    boolean thigh = false, shinIn = false;
                    for (int k = 2; k <= 10 && !thigh; k++) { Vector3d p = new Vector3d(hw).lerp(knee[i], k / 10.0); thigh = solid((int) Math.floor(p.x), (int) Math.floor(p.y), (int) Math.floor(p.z)); }
                    for (int k = 0; k <= 10 && !shinIn; k++) { Vector3d p = new Vector3d(knee[i]).lerp(q, keep * k / 10.0); shinIn = solid((int) Math.floor(p.x), (int) Math.floor(p.y), (int) Math.floor(p.z)); }
                    boolean thru = thigh || shinIn;
                    { // deep: a block's length or more of the leg inside rock (not a corner grazed)
                        double lenAll = hw.distance(knee[i]) + shin * keep; int inside = 0, all = 0;
                        for (int k = 1; k <= 20; k++) { Vector3d p = new Vector3d(hw).lerp(knee[i], 0.2 + 0.8 * k / 20.0); all++; if (solid((int) Math.floor(p.x), (int) Math.floor(p.y), (int) Math.floor(p.z))) inside++; }
                        for (int k = 0; k <= 20; k++) { Vector3d p = new Vector3d(knee[i]).lerp(q, keep * k / 20.0); all++; if (solid((int) Math.floor(p.x), (int) Math.floor(p.y), (int) Math.floor(p.z))) inside++; }
                        if (lenAll * inside / all >= 1.0) c[6]++;
                    }
                    if (thru) { c[5]++; if (System.getenv("THRULOG") != null) { boolean hipIn = solid((int) Math.floor(hw.x), (int) Math.floor(hw.y), (int) Math.floor(hw.z)); System.out.printf("  thru %s leg=%d step=%b thigh=%b shin=%b hipIn=%b pred=%d%n", title.substring(0, Math.min(8, title.length())).replace(' ', '_'), i, f.state.legs[i].stepping, thigh, shinIn, hipIn, f.state.blocked(i, q) > 0 ? 1 : 0); } }
                }
                c[2]++;
            }
        }
        { // the share of each part's drawn volume inside solid blocks: a grid of points in every cube of its bones
            Matrix4f world = new Matrix4f(w);
            double[] v = vol.computeIfAbsent(title, t -> new double[REGIONS.length * 2 + REGIONS.length + 1]);
            double[] in = new double[REGIONS.length], all = new double[REGIONS.length];
            for (int bi = 0; bi < f.sk.count; bi++) {
                int r = region(f.sk.names[bi]);
                if (r < 0) continue;
                Matrix4f m = new Matrix4f(world).mul(f.pose.bones[bi]).scale(1 / 16f, -1 / 16f, -1 / 16f);
                Vector3f q = new Vector3f();
                for (RigDef.Cube c : f.sk.bones[bi].cubes()) {
                    float g = c.inflate();
                    float sx = c.size().get(0) + 2 * g, sy = c.size().get(1) + 2 * g, sz = c.size().get(2) + 2 * g;
                    double cell = Math.abs(sx * sy * sz) / (VG * VG * VG) * b.scale * b.scale * b.scale / 4096.0; // blocks^3 a sample
                    if (cell <= 0) continue;
                    for (int ix = 0; ix < VG; ix++) for (int iy = 0; iy < VG; iy++) for (int iz = 0; iz < VG; iz++) {
                        m.transformPosition(c.origin().get(0) - g + sx * (ix + 0.5f) / VG, c.origin().get(1) - g + sy * (iy + 0.5f) / VG,
                                c.origin().get(2) - g + sz * (iz + 0.5f) / VG, q);
                        all[r] += cell;
                        if (solid((int) Math.floor(q.x), (int) Math.floor(q.y), (int) Math.floor(q.z))) in[r] += cell;
                    }
                }
            }
            int R = REGIONS.length;
            for (int r = 0; r < R; r++) {
                v[r] += in[r]; v[R + r] += all[r];
                if (all[r] > 0 && in[r] / all[r] > VOL_OVER) v[2 * R + r]++;
            }
            v[3 * R]++;
        }
        if (PARTFIT && (fitFrame++ % 10) == 0) { // how well the hitboxes (part boxes, as the server places them) fit the drawn body
            Matrix4f world = new Matrix4f(w);
            int np = f.sk.parts.length;
            double[][] box = new double[np][6];
            for (int i = 0; i < np; i++) {
                RigSkeleton.Part pt = f.sk.parts[i];
                Vector3f c = f.pose.point(pt.bone(), pt.local());
                Vector3d q = w.transformPosition(new Vector3d(c.x, c.y, c.z));
                double hw = pt.width() * b.scale / 2, hh = pt.height() * b.scale / 2;
                box[i] = new double[] {q.x - hw, q.y - hh, q.z - hw, q.x + hw, q.y + hh, q.z + hw};
            }
            java.util.List<Matrix4f> inv = new java.util.ArrayList<>();
            java.util.List<float[]> cub = new java.util.ArrayList<>();
            double[] cov = fitCov.computeIfAbsent(title, t -> new double[REGIONS.length * 2]);
            Vector3f q = new Vector3f();
            for (int bi = 0; bi < f.sk.count; bi++) {
                int r = region(f.sk.names[bi]);
                Matrix4f m = new Matrix4f(world).mul(f.pose.bones[bi]).scale(1 / 16f, -1 / 16f, -1 / 16f);
                for (RigDef.Cube c : f.sk.bones[bi].cubes()) {
                    float g = c.inflate();
                    float x0 = c.origin().get(0) - g, y0 = c.origin().get(1) - g, z0 = c.origin().get(2) - g;
                    float sx = c.size().get(0) + 2 * g, sy = c.size().get(1) + 2 * g, sz = c.size().get(2) + 2 * g;
                    if (sx * sy * sz <= 0) continue;
                    inv.add(new Matrix4f(m).invert()); cub.add(new float[] {x0, y0, z0, x0 + sx, y0 + sy, z0 + sz});
                    if (r < 0) continue;
                    double cell = sx * sy * sz / (VG * VG * VG);
                    for (int ix = 0; ix < VG; ix++) for (int iy = 0; iy < VG; iy++) for (int iz = 0; iz < VG; iz++) {
                        m.transformPosition(x0 + sx * (ix + 0.5f) / VG, y0 + sy * (iy + 0.5f) / VG, z0 + sz * (iz + 0.5f) / VG, q);
                        boolean hit = false;
                        for (double[] bx : box) if (q.x >= bx[0] && q.x <= bx[3] && q.y >= bx[1] && q.y <= bx[4] && q.z >= bx[2] && q.z <= bx[5]) { hit = true; break; }
                        cov[REGIONS.length + r] += cell; if (hit) cov[r] += cell;
                    }
                }
            }
            for (int i = 0; i < np; i++) { // how much of each box is empty air, not body
                double[] bx = box[i]; int inside = 0, all = 0;
                for (int ix = 0; ix < VG; ix++) for (int iy = 0; iy < VG; iy++) for (int iz = 0; iz < VG; iz++) {
                    Vector3f pq = new Vector3f((float) (bx[0] + (bx[3] - bx[0]) * (ix + 0.5) / VG), (float) (bx[1] + (bx[4] - bx[1]) * (iy + 0.5) / VG), (float) (bx[2] + (bx[5] - bx[2]) * (iz + 0.5) / VG));
                    all++;
                    for (int k = 0; k < inv.size(); k++) {
                        Vector3f l = inv.get(k).transformPosition(new Vector3f(pq)); float[] cb = cub.get(k);
                        if (l.x >= cb[0] && l.x <= cb[3] && l.y >= cb[1] && l.y <= cb[4] && l.z >= cb[2] && l.z <= cb[5]) { inside++; break; }
                    }
                }
                double[] e = fitFill.computeIfAbsent(f.sk.parts[i].name(), t -> new double[2]);
                e[0] += inside / (double) all; e[1]++;
            }
        }
        { // the body's own trunk (not head or tail) inside a solid block
            int[] c = trunk.computeIfAbsent(title, t -> new int[1]);
            boolean in = false;
            for (String nm : new String[] {"thorax", "forebody", "midbody", "hindbody", "abdomen1", "abdomen2"}) {
                int bi = f.sk.bone(nm); if (bi < 0) continue;
                Vector3f p = f.pose.point(bi, new Vector3f()); Vector3d q = w.transformPosition(new Vector3d(p.x, p.y, p.z));
                in |= solid((int) Math.floor(q.x), (int) Math.floor(q.y), (int) Math.floor(q.z));
            }
            if (in) c[0]++;
        }
        { // head and tail in the rock: posed points that are inside a solid block
            int[] c = clips.computeIfAbsent(title, t -> new int[2]);
            boolean headIn = false, tailIn = false;
            for (String nm : new String[] {"head", "mandible_left", "mandible_right", "brow"}) {
                Vector3f p = f.pose.point(f.sk.bone(nm), new Vector3f()); Vector3d q = w.transformPosition(new Vector3d(p.x, p.y, p.z));
                boolean in = solid((int) Math.floor(q.x), (int) Math.floor(q.y), (int) Math.floor(q.z)); headIn |= in;
                if (in && SNAPLOG) System.out.printf("  in rock %s %s y %.1f pitch %.0f clear %.2f aside %.2f lag %.2f off %.2f x %.2f q %.2f %.2f %.2f%n", title, nm, b.y, Math.toDegrees(b.tiltPitch), f.state.chainClear[1][0], f.state.chainClearYaw[1][0], f.state.chainYaw[1][0], f.state.standoff, f.x, q.x, q.y, q.z);
            }
            for (String nm : new String[] {"abdomen3", "abdomen4", "abdomen5", "telson", "uropod_left", "uropod_right"}) {
                Vector3f p = f.pose.point(f.sk.bone(nm), new Vector3f()); Vector3d q = w.transformPosition(new Vector3d(p.x, p.y, p.z));
                boolean tin = solid((int) Math.floor(q.x), (int) Math.floor(q.y), (int) Math.floor(q.z)); tailIn |= tin;
                if (tin && SNAPLOG) System.out.printf("  tail rock %s %s y %.1f pitch %.0f clear %s off %.2f%n", title, nm, b.y, Math.toDegrees(b.tiltPitch), java.util.Arrays.toString(f.state.chainClear[0]), f.state.standoff);
            }
            if (headIn) c[0]++;
            if (tailIn) c[1]++;
        }
        // snaps: a change of velocity (second difference) in the body's frame, so fast but smooth swings don't count
        Vector3d bp = new Vector3d(b.x, b.y + (f.state.prevLift + (f.state.lift - f.state.prevLift) * partial) * b.scale, b.z); // the drawn body, lift included
        if (prevKnee2 != null) {
            int[] c = snaps.computeIfAbsent(title, t -> new int[2]);
            for (int i = 0; i < n; i++) {
                Vector3d k0 = new Vector3d(knee[i]).sub(bp), k1 = new Vector3d(prevKnee1[i]).sub(prevB1), k2 = new Vector3d(prevKnee2[i]).sub(prevB2);
                Vector3d f0 = new Vector3d(foot[i]), f1 = new Vector3d(prevFoot1[i]), f2 = new Vector3d(prevFoot2[i]);
                double ks = new Vector3d(k0).sub(k1).sub(new Vector3d(k1).sub(k2)).length();
                double fs = new Vector3d(f0).sub(f1).sub(new Vector3d(f1).sub(f2)).length();
                if (ks > 0.25 * b.scale) { c[0]++; if (SNAPLOG) System.out.printf("  knee snap %s leg %d %.2f braced %b stepping %b footsnap %.2f%n", title, i, ks, f.state.legs[i].braced, f.state.legs[i].stepping, fs); }
                if (fs > 0.25 * b.scale) { c[1]++; if (SNAPLOG) System.out.printf("  foot snap %s leg %d %.2f braced %b stepping %b t %.2f y %.1f%n", title, i, fs, f.state.legs[i].braced, f.state.legs[i].stepping, 0f, b.y); }
            }
        }
        Vector3d[] hipNow = new Vector3d[n];
        for (int i = 0; i < n; i++) { Vector3f h = f.pose.point(f.sk.legs[i].upper(), new Vector3f()); hipNow[i] = w.transformPosition(new Vector3d(h.x, h.y, h.z)); }
        if (SNAPLOG && prevHip2 != null) for (int i = 0; i < n; i++) {
            double hs = new Vector3d(hipNow[i]).sub(prevHip1[i]).sub(new Vector3d(prevHip1[i]).sub(prevHip2[i])).length();
            double ks = new Vector3d(knee[i]).sub(prevKnee1[i]).sub(new Vector3d(prevKnee1[i]).sub(prevKnee2[i])).length();
            double fs = new Vector3d(foot[i]).sub(prevFoot1[i]).sub(new Vector3d(prevFoot1[i]).sub(prevFoot2[i])).length();
            double reach = hipNow[i].distance(foot[i]) / (f.sk.legs[i].l1() + f.sk.legs[i].l2()) / b.scale;
            if (ks > 0.5 * b.scale) System.out.printf("  KK %s leg %d knee %.2f hip %.2f foot %.2f reach %.2f stepping %b%n", title.substring(0, Math.min(6, title.length())), i, ks, hs, fs, reach, f.state.legs[i].stepping);
            if (ks > 0.5 * b.scale && System.getenv("KKV") != null) { for (Vector3d[] tr : new Vector3d[][] {{prevHip2[i], prevKnee2[i], prevFoot2[i]}, {prevHip1[i], prevKnee1[i], prevFoot1[i]}, {hipNow[i], knee[i], foot[i]}}) System.out.printf("     hip %6.2f %6.2f %6.2f knee-hip %6.2f %6.2f %6.2f foot-hip %6.2f %6.2f %6.2f%n", tr[0].x, tr[0].y, tr[0].z, tr[1].x - tr[0].x, tr[1].y - tr[0].y, tr[1].z - tr[0].z, tr[2].x - tr[0].x, tr[2].y - tr[0].y, tr[2].z - tr[0].z); }
        }
        prevHip2 = prevHip1; prevHip1 = hipNow;
        prevKnee2 = prevKnee1; prevFoot2 = prevFoot1; prevB2 = prevB1; prevKnee1 = knee; prevFoot1 = foot; prevB1 = bp;
        lastKnee = knee; lastFoot = foot; lastBx = b.x; lastBy = b.y; lastBz = b.z;
    }
    static Vector3d[] prevKnee1, prevKnee2, prevFoot1, prevFoot2, prevHip1, prevHip2; static Vector3d prevB1, prevB2;
    /** Volume in rock by body region: per title, inside volume, all volume (block^3 summed over frames), frames over VOL_OVER, frames. */
    static java.util.Map<String, double[]> vol = new java.util.LinkedHashMap<>();
    static final boolean PARTFIT = System.getenv("PARTFIT") != null; static int fitFrame;
    static java.util.Map<String, double[]> fitCov = new java.util.LinkedHashMap<>(), fitFill = new java.util.TreeMap<>();
    static void printFit() {
        if (!PARTFIT) return;
        double[] t = new double[REGIONS.length * 2];
        fitCov.values().forEach(v -> { for (int k = 0; k < t.length; k++) t[k] += v[k]; });
        StringBuilder sb = new StringBuilder("hitbox coverage of the drawn body:");
        for (int r = 0; r < REGIONS.length; r++) sb.append(String.format("  %s %.0f%%", REGIONS[r], 100 * t[r] / Math.max(1e-9, t[REGIONS.length + r])));
        System.out.println(sb);
        fitFill.forEach((n, e) -> System.out.printf("  box %-16s %3.0f%% body%n", n, 100 * e[0] / Math.max(1, e[1])));
    }
    static final String[] REGIONS = {"head", "trunk", "tail", "arms", "claws", "legs"};
    static final int VG = 4;
    static final double VOL_OVER = 0.05;
    static int region(String n) {
        if (n.startsWith("head") || n.equals("brow") || n.startsWith("mandible") || n.startsWith("palp") || n.startsWith("feeder")) return 0;
        if (n.equals("thorax") || n.endsWith("body") || n.equals("abdomen1") || n.equals("abdomen2")) return 1;
        if (n.startsWith("abdomen") || n.equals("telson") || n.startsWith("uropod")) return 2;
        if (n.startsWith("arm_") || n.startsWith("forearm_")) return 3;
        if (n.startsWith("claw_") || n.startsWith("finger_")) return 4;
        if (n.startsWith("leg") || n.startsWith("shin")) return 5;
        return -1; // antennae: whips through the air, not counted
    }
    /** One line a title: each region's mean share of its volume in rock, and the share of frames with over 5% in. */
    static void printVolume(int width) {
        int R = REGIONS.length;
        vol.forEach((t, v) -> {
            StringBuilder sb = new StringBuilder(String.format("%-" + width + "s volume in rock", t));
            for (int r = 0; r < R; r++) sb.append(String.format("  %s %.2f%% (%.1f%% of frames >5%%)", REGIONS[r], 100 * v[r] / Math.max(1e-9, v[R + r]), 100 * v[2 * R + r] / Math.max(1, v[3 * R])));
            System.out.println(sb);
        });
        double[] tot = new double[3 * R + 1];
        vol.values().forEach(v -> { for (int k = 0; k < tot.length; k++) tot[k] += v[k]; });
        StringBuilder sb = new StringBuilder(String.format("%-" + width + "s volume in rock", "ALL"));
        for (int r = 0; r < R; r++) sb.append(String.format("  %s %.2f%% (%.1f%% of frames >5%%)", REGIONS[r], 100 * tot[r] / Math.max(1e-9, tot[R + r]), 100 * tot[2 * R + r] / Math.max(1, tot[3 * R])));
        System.out.println(sb);
    }
    static java.util.Map<String, int[]> clips = new java.util.LinkedHashMap<>();
    static java.util.Map<String, int[]> snaps = new java.util.LinkedHashMap<>();
    static final int TRACE = Integer.parseInt(System.getenv().getOrDefault("TRACE", "-1")); static final String TRACE_SHOT = System.getenv().getOrDefault("TRACE_SHOT", "Up");
    static final String HIDE = System.getenv("HIDEBONE");
    static final String POSE_ACTION = System.getenv("POSE") == null ? null : System.getenv("POSE").split(":")[0];
    static final float POSE_TIME = System.getenv("POSE") == null ? 0 : Float.parseFloat(System.getenv("POSE").split(":")[1]);
    static final boolean SNAPLOG = System.getenv("SNAPLOG") != null;
    static final boolean WALLLOG = System.getenv("WALLLOG") != null;
    static Vector3f lookAt;
    static String lastTitle;
    static Vector3f look() { return lookAt; }

    static void renderFrame(BufferedImage img, Vector3f cam, Vector3f look, String title, String sub, Runnable draw) {
        camPos.set(cam); lookAt = new Vector3f(look);
        Matrix4f view = new Matrix4f().lookAt(cam, look, new Vector3f(0, 1, 0));
        Matrix4f proj = new Matrix4f().perspective((float) Math.toRadians(55), WIDTH / (float) HEIGHT, 0.2f, 400f);
        viewProj = proj.mul(view);
        clear();
        draw.run();
        img.setRGB(0, 0, WIDTH, HEIGHT, px, 0, WIDTH);
        label(img, title, sub);
    }
}
