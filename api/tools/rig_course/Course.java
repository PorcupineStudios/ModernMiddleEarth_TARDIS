import com.porcupinestudios.ringbearer.api.rig.*;
import com.mojang.serialization.JsonOps;
import org.joml.*;
import java.awt.image.BufferedImage;
import java.io.File;
import java.lang.Math;
import java.nio.file.*;
import java.util.*;
import javax.imageio.ImageIO;

/** Offline demo: the real rig code (RigState, RigPose) walked through a block obstacle course, software-rendered. */
public class Course {
    // ---------------------------------------------------------------- the block world
    static final int X0 = -40, Y0 = -2, Z0 = -40, NX = 140, NY = 30, NZ = 130;
    static final byte[] W = new byte[NX * NY * NZ];
    static int idx(int x, int y, int z) { return ((x - X0) * NY + (y - Y0)) * NZ + (z - Z0); }
    static byte get(int x, int y, int z) {
        if (x < X0 || y < Y0 || z < Z0 || x >= X0 + NX || y >= Y0 + NY || z >= Z0 + NZ) return 0;
        return W[idx(x, y, z)];
    }
    static void set(int x, int y, int z, int t) { if (x >= X0 && y >= Y0 && z >= Z0 && x < X0 + NX && y < Y0 + NY && z < Z0 + NZ) W[idx(x, y, z)] = (byte) t; }
    static void fill(int x0, int y0, int z0, int x1, int y1, int z1, int t) {
        for (int x = x0; x <= x1; x++) for (int y = y0; y <= y1; y++) for (int z = z0; z <= z1; z++) set(x, y, z, t);
    }
    static boolean solid(int x, int y, int z) { return get(x, y, z) != 0; }

    static final RigState.Ground GROUND = new RigState.Ground() {
        public double height(double x, double z, double top, double bottom) {
            int bx = (int) Math.floor(x), bz = (int) Math.floor(z);
            for (int y = (int) Math.floor(top); y >= (int) Math.floor(bottom); y--) if (solid(bx, y, bz)) return y + 1;
            return Double.NaN;
        }
        public double wall(double x, double y, double z, double dx, double dz, double max) {
            double len = Math.sqrt(dx * dx + dz * dz);
            dx /= len; dz /= len;
            for (double d = 0.25; d <= max; d += 0.25)
                if (solid((int) Math.floor(x + dx * d), (int) Math.floor(y), (int) Math.floor(z + dz * d))) return Math.max(0, d - 0.2);
            return Double.NaN;
        }
    };

    static void build() {
        fill(-40, -2, -40, 99, -1, 89, 1);               // the plain, top at y 0
        fill(-6, 0, 18, 6, 0, 23, 2);                     // ledges: up one, two, down one
        fill(-6, 0, 24, 6, 1, 29, 2);
        fill(-6, 0, 30, 6, 0, 35, 2);
        fill(14, 0, 28, 99, 9, 62, 3);                    // a plateau, top at y 10 ...
        fill(14, 0, 41, 99, 9, 47, 0);                    // ... cut by a chasm 7 wide (z 41-47)
        fill(34, 0, 41, 35, 4, 47, 4);                    // a rockfall across the chasm floor, 5 high (too high to climb over)
        fill(61, 10, 48, 62, 11, 58, 4);                  // a wall 2 high on the plateau (low enough to climb straight over)
    }

    // ---------------------------------------------------------------- the creature's motion (scripted, as the AI does it)
    static class Fiend {
        final RigSkeleton sk; final RigState state; final RigPose pose; final RigState.Body body = new RigState.Body();
        double x, y, z, px, py, pz, vy; float yaw, pyaw, roll, rollTarget, proll; float scale; double speedNow;
        boolean gravity = true;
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
        void begin() { px = x; py = y; pz = z; pyaw = yaw; proll = roll; }
        void end() {
            body.airborne = false;
            if (gravity) { double g = groundUnder(); if (y <= g) { y = g; vy = 0; } else { vy = (vy - 0.08) * 0.98; y = Math.max(g, y + vy); if (y <= g) vy = 0; body.airborne = vy < -0.2; } } else vy = 0; // as Minecraft: steps up at once, falls under gravity
            roll += Math.max(-4, Math.min(4, rollTarget - roll));
            double sp = Math.hypot(x - px, z - pz);
            speedNow = sp;
            body.x = x; body.y = y; body.z = z; body.yaw = yaw; body.vx = x - px; body.vz = z - pz; body.scale = sk.def.scale() * scale;
            body.walk = (float) Math.min(1, (sp + Math.abs(y - py) * (gravity ? 0 : 1)) / (0.12 * scale + 0.02));
            body.tiltRoll = (float) Math.toRadians(roll);
            body.age++;
            state.tick(body, GROUND, null);
        }
        RigState.Body bodyAt(float partial) {
            RigState.Body b = new RigState.Body();
            b.x = px + (x - px) * partial; b.y = py + (y - py) * partial; b.z = pz + (z - pz) * partial;
            float dy = yaw - pyaw; b.yaw = pyaw + dy * partial;
            b.scale = body.scale; b.walk = body.walk; b.age = body.age - 1 + partial;
            b.tiltRoll = (float) Math.toRadians(proll + (roll - proll) * partial);
            b.vx = body.vx; b.vz = body.vz;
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
            float f = Math.min(1, Math.max(0, (depth - 40) / 140)) * fog;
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
        if (t == 1 && face == 2) base = 0x9a8c7a;
        if (t == 3 && face == 2) base = 0x8e8070;
        int r = Math.max(0, Math.min(255, ((base >> 16) & 255) + n)), g = Math.max(0, Math.min(255, ((base >> 8) & 255) + n)), b = Math.max(0, Math.min(255, (base & 255) + n));
        return (r << 16) | (g << 8) | b;
    }

    static List<float[]> worldFaces = new ArrayList<>();   // x,y,z,face,type
    static List<float[]> cutFaces = new ArrayList<>();
    static boolean cutaway;
    /** The near side of the plateau (z under 41) left out of the picture, so the camera sees into the chasm. */
    static boolean shown(int x, int y, int z) { return solid(x, y, z) && !(get(x, y, z) == 3 && z < 41); }
    static void collectCut() {
        int[][] dirs = {{1,0,0},{-1,0,0},{0,1,0},{0,-1,0},{0,0,1},{0,0,-1}};
        for (int x = -30; x < 99; x++) for (int y = -1; y < 25; y++) for (int z = -30; z < 70; z++) {
            if (!shown(x, y, z)) continue; int t = get(x, y, z);
            for (int f = 0; f < 6; f++) { if (f == 3) continue; int[] d = dirs[f]; if (!shown(x + d[0], y + d[1], z + d[2])) cutFaces.add(new float[]{x, y, z, f, t}); }
        }
    }
    static void collectFaces() {
        int[][] dirs = {{1,0,0},{-1,0,0},{0,1,0},{0,-1,0},{0,0,1},{0,0,-1}};
        for (int x = -30; x < 99; x++) for (int y = -1; y < 25; y++) for (int z = -30; z < 70; z++) {
            int t = get(x, y, z); if (t == 0) continue;
            for (int f = 0; f < 6; f++) { if (f == 3) continue; int[] d = dirs[f]; if (!solid(x + d[0], y + d[1], z + d[2])) worldFaces.add(new float[]{x, y, z, f, t}); }
        }
    }
    static void drawWorld(Vector3f focus) {
        for (float[] q : cutaway ? cutFaces : worldFaces) {
            int x = (int) q[0], y = (int) q[1], z = (int) q[2], f = (int) q[3], t = (int) q[4];
            if (Math.abs(x + 0.5f - focus.x) > 90 || Math.abs(z + 0.5f - focus.z) > 90) continue;
            Vector3f a, b, c, d;
            switch (f) {
                case 0 -> { a = v(x+1,y,z); b = v(x+1,y+1,z); c = v(x+1,y+1,z+1); d = v(x+1,y,z+1); }
                case 1 -> { a = v(x,y,z); b = v(x,y,z+1); c = v(x,y+1,z+1); d = v(x,y+1,z); }
                case 2 -> { a = v(x,y+1,z); b = v(x,y+1,z+1); c = v(x+1,y+1,z+1); d = v(x+1,y+1,z); }
                case 4 -> { a = v(x,y,z+1); b = v(x+1,y,z+1); c = v(x+1,y+1,z+1); d = v(x,y+1,z+1); }
                default -> { a = v(x,y,z); b = v(x,y+1,z); c = v(x+1,y+1,z); d = v(x+1,y,z); }
            }
            Vector3f toCam = new Vector3f(camPos).sub(a.x * 0.5f + c.x * 0.5f, a.y * 0.5f + c.y * 0.5f, a.z * 0.5f + c.z * 0.5f);
            float[] nn = {f == 0 ? 1 : f == 1 ? -1 : 0, f == 2 ? 1 : 0, f == 4 ? 1 : f == 5 ? -1 : 0};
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
        g.drawString("Offline render of the real rig code (RigState, RigPose); scripted course, not in-game footage", 24, HEIGHT - 18);
        g.dispose();
    }

    // ---------------------------------------------------------------- the film
    record Shot(String title, String sub, Step step, Vector3f camOffset) {
        boolean cut() { return camOffset.y < 0; }
    }

    public static void main(String[] args) throws Exception {
        String rigPath = args[0], skinPath = args[1], out = args[2];
        RigDef def = RigDef.CODEC.parse(JsonOps.INSTANCE, com.google.gson.JsonParser.parseString(Files.readString(Path.of(rigPath)))).getOrThrow();
        RigSkeleton sk = new RigSkeleton(def);
        skin = ImageIO.read(new File(skinPath));
        build();
        collectFaces();
        collectCut();
        Files.createDirectories(Path.of(out));
        Fiend f = new Fiend(sk, 0.6f);
        f.x = 0.5; f.z = -10; f.y = 0;
        f.begin(); f.end(); f.begin(); f.end();
        float walk = 0.16f;
        float heading = -90f; // facing +x
        List<Shot> shots = new ArrayList<>();
        shots.add(new Shot("Walking: gait cycle", "Legs lift in a fixed order, planted feet never slide", walkTo(0.5, 16, walk), v(-14, 9, -12)));
        shots.add(new Shot("Stepping up and down ledges", "Body eases up and down with the feet, no bounce", walkTo(0.5, 40, walk * 0.8f), v(-15, 8, 0)));
        shots.add(new Shot("Turning", "Steering: no faster than its turn rate, slowing for the corner", walkTo(12, 44.5, walk), v(-10, 14, -14)));
        shots.add(new Shot("A narrow chasm", "Middle legs brace on the walls either side", walkTo(27, 44.5, walk), v(-8, 7, -15)));
        shots.add(new Shot("Crawling along the wall, sideways", "A rockfall too high to climb over: belly and legs to the wall",
                move(0, 0, 0.09, -70, false, q -> q.z >= 46.3 && q.roll < -60), v(-2, 8, -16)));
        shots.add(new Shot("Crawling along the wall, sideways", "Up over the rockfall...", move(0, 0.12, 0, -70, false, q -> q.y >= 6.2), v(-2, 8, -16)));
        shots.add(new Shot("Crawling along the wall, sideways", "...along...", move(0.16, 0, 0, -70, false, q -> q.x >= 40), v(-2, 8, -16)));
        shots.add(new Shot("Crawling along the wall, sideways", "...and back down to the floor past it", move(0.16, -0.09, 0, -70, false, q -> q.y <= 0.02), v(-2, 8, -16)));
        shots.add(new Shot("Crawling along the wall, sideways", "...and back down to the floor past it", move(0, 0, -0.09, 0, true, q -> q.z <= 44.6 && Math.abs(q.roll) < 2), v(-2, 8, -16)));
        shots.add(new Shot("Walking on through the chasm", null, walkTo(52, 44.5, walk), v(-8, 7, -15)));
        shots.add(new Shot("Climbing a wall, sideways", "Turned along the wall, belly and legs on the rock, crab-wise up", move(0, 0, 0.09, -75, false, q -> q.z >= 46.3 && q.roll < -65), v(-6, 9, -18)));
        shots.add(new Shot("Climbing a wall, sideways", "Turned along the wall, belly and legs on the rock, crab-wise up", move(0.02, 0.11, 0, -75, false, q -> q.y >= 10.3), v(-4, 12, -19)));
        shots.add(new Shot("Over the lip onto the plateau", null, move(0.02, 0.03, 0.14, 0, false, q -> q.z >= 51.5), v(-12, 14, -14)));
        shots.add(new Shot("Over the lip onto the plateau", null, move(0, 0, 0, 0, true, q -> Math.abs(q.roll) < 2), v(-12, 14, -14)));
        shots.add(new Shot("Over a low wall", "Two blocks high: it climbs straight over, no crawling", walkTo(70, 52.5, walk), v(-14, 10, -10)));
        shots.add(new Shot("Walking on across the plateau", null, idle(30, 0), v(-14, 10, -10)));

        Vector3f cam = null, look = null;
        int frame = 0;
        BufferedImage img = new BufferedImage(WIDTH, HEIGHT, BufferedImage.TYPE_INT_RGB);
        for (Shot s : shots) {
            cutaway = s.title.contains("chasm") || s.title.contains("Crawling") || s.title.contains("Climbing");
            String sub0 = s.sub;
            int guard = 0;
            while (guard++ < 2000) {
                f.begin();
                boolean done = s.step.tick(f);
                f.end();
                for (int sub = 0; sub < 2; sub++) {
                    float partial = sub * 0.5f + 0.5f;
                    Vector3f at = v((float) (f.px + (f.x - f.px) * partial), (float) (f.py + (f.y - f.py) * partial) + 1.5f, (float) (f.pz + (f.z - f.pz) * partial));
                    Vector3f wantCam = new Vector3f(at).add(s.camOffset);
                    if (cam == null) { cam = new Vector3f(wantCam); look = new Vector3f(at); }
                    cam.lerp(wantCam, 0.03f); look.lerp(at, 0.12f);
                    renderFrame(img, cam, look, s.title, (sub0 == null ? "" : sub0) + (cutaway ? "   (near wall cut away)" : ""), () -> { drawWorld(look()); drawFiend(f, partial); });
                    ImageIO.write(img, "png", new File(out, String.format("f%05d.png", frame++)));
                }
                if (done) break;
            }
            System.out.println(s.title + " -> frame " + frame + " at " + String.format("%.1f %.1f %.1f roll %.0f braced %d", f.x, f.y, f.z, f.roll, f.state.braced()));
        }
        // the sizes: young, grown, elder, ancient side by side
        float[] sizes = {0.5f, 1.0f, 1.5f, 2.4f};
        String[] names = {"young 0.5x", "grown 1.0x", "elder 1.5x", "ancient 2.4x"};
        fill(-40, 0, -40, 99, 25, 89, 0);
        worldFaces.clear(); collectFaces();
        List<Fiend> line = new ArrayList<>();
        double xx = 0;
        for (int i = 0; i < 4; i++) {
            Fiend g = new Fiend(sk, sizes[i]);
            xx += 4 + 5 * sizes[i]; g.x = xx; xx += 5 * sizes[i]; g.z = 0; g.y = 0;
            g.begin(); g.end(); line.add(g);
        }
        cutaway = false;
        Vector3f lineLook = v((float) ((line.get(0).x + line.get(3).x) / 2) + 6, 4, 0);
        for (int t = 0; t < 160; t++) {
            for (Fiend g : line) { g.begin(); walkTo(g.x, 200, 0.05 * g.scale + 0.04).tick(g); g.end(); }
            for (int sub = 0; sub < 2; sub++) {
                float partial = sub * 0.5f + 0.5f;
                Vector3f lk = new Vector3f(lineLook).add(0, 0, (float) line.get(0).z);
                Vector3f cm = new Vector3f(lk).add(-4, 30, 100);
                renderFrame(img, cm, lk, "Sizes: young, grown, elder, ancient", String.join("   ", names), () -> {
                    drawWorld(lk);
                    for (Fiend g : line) drawFiend(g, partial);
                });
                ImageIO.write(img, "png", new File(out, String.format("f%05d.png", frame++)));
            }
        }
        System.out.println("frames " + frame);
    }
    static Vector3f lookAt;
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
