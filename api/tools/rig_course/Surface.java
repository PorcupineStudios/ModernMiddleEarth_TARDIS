import com.porcupinestudios.ringbearer.api.navigation.SurfaceWalker;
import com.porcupinestudios.ringbearer.api.rig.*;
import com.mojang.serialization.JsonOps;
import org.joml.*;
import java.awt.image.BufferedImage;
import java.io.File;
import java.lang.Math;
import java.nio.file.*;
import java.util.*;
import javax.imageio.ImageIO;

/**
 * Offline demo: a chasmfiend on rough rock, moved by the api's SurfaceWalker (as the game moves it) with the real rig
 * code (RigState, RigPose), software-rendered by Plains' renderer. The course: a floor strewn with boulders and a
 * ridge (the body flexes over them), a rough cliff with ledges, slopes and big steps, a sideways crawl across it, up
 * under a cave roof that overhangs it, along the roof upside down, round its front edge and on along its top.
 *
 * <pre>
 *   java ... Surface rig.json skin.png out_dir [scale]
 *   env: METRICS=1 (counts, no frames), HALF=1 (one frame a tick), FROM/UPTO (frame range), SEED,
 *   NOISE=p (single-block stones and pits on a share p of the rock's faces)
 * </pre>
 */
public class Surface {
    static String SIZE_NAME;
    // the course (x across, z along, y up)
    static final int TRACE_FROM = Integer.getInteger("trace.from", -1), TRACE_TO = Integer.getInteger("trace.to", -1);
    // the course as designed (for a body of scale 0.6), and as built: COURSE=k scales every block of it by k, so a
    // bigger body gets the same course at its own size (an ancient chasmfiend didn't fit under the roof)
    static final int BX = 70, BY = 60, BZ = 110, BFLOOR = 10, BCLIFF = 60, BROOF = 40, BROOF_FRONT = 44;
    static final double K = Double.parseDouble(System.getenv().getOrDefault("COURSE", "1"));
    static final int NX = (int) Math.round(BX * K), NY = (int) Math.round(BY * K), NZ = (int) Math.round(BZ * K),
            FLOOR = (int) Math.round(BFLOOR * K), CLIFF = (int) Math.round(BCLIFF * K), ROOF = (int) Math.round(BROOF * K),
            ROOF_FRONT = (int) Math.round(BROOF_FRONT * K);

    static void build(long seed) {
        Plains.NX = NX; Plains.NY = NY; Plains.NZ = NZ; // (built at the design's size, each block set as a k-sided cube)
        Plains.W = new byte[NX * NY * NZ];
        java.util.Random rnd = new java.util.Random(seed);
        for (int x = 0; x < BX; x++) for (int z = 0; z < BZ; z++) for (int y = 0; y < BFLOOR; y++) set(x, y, z, 1);
        // boulders, 1 to 3 high, and a ridge across the way (z 26), on the floor before the cliff
        for (int k = 0; k < 26; k++) {
            int bx = 18 + rnd.nextInt(34), bz = 6 + rnd.nextInt(44), r = 1 + rnd.nextInt(2), h = 1 + rnd.nextInt(3);
            for (int x = bx - r; x <= bx + r; x++) for (int z = bz - r; z <= bz + r; z++)
                for (int y = BFLOOR; y < BFLOOR + h - (Math.abs(x - bx) + Math.abs(z - bz) > r ? 1 : 0); y++) set(x, y, z, 3);
        }
        for (int x = 14; x < 56; x++) for (int z = 26; z <= 28; z++) for (int y = BFLOOR; y < BFLOOR + (z == 27 ? 3 : 2); y++) set(x, y, z, 4);
        // the cliff: a face at z BCLIFF, rough (bulges and hollows of a block or two), with ledges sticking out 2 to 3
        // blocks, a sloping buttress, and big steps; BROOF high, on to the back of the course
        for (int x = 0; x < BX; x++) for (int y = BFLOOR; y < BROOF; y++) {
            double n = Math.sin(x * 0.45 + y * 0.3) + Math.sin(x * 0.17 - y * 0.41) * 1.3;
            int face = BCLIFF - (int) Math.round(n * 0.8);
            for (int z = face; z < BZ; z++) set(x, y, z, 2);
        }
        for (int[] l : new int[][] {{14, 30, 16, 3}, {34, 52, 22, 2}, {20, 44, 30, 3}, {40, 60, 33, 2}}) // ledges: x0, x1, y, out
            for (int x = l[0]; x < l[1]; x++) for (int y = l[2]; y < l[2] + 2; y++) for (int z = BCLIFF - l[3]; z < BCLIFF; z++) set(x, y, z, 4);
        for (int x = 46; x < 58; x++) for (int y = BFLOOR; y < BFLOOR + 14; y++) // a buttress sloping back up the face
            for (int z = BCLIFF - 1 - (BFLOOR + 14 - y) / 2; z < BCLIFF; z++) set(x, y, z, 4);
        for (int x = 4; x < 16; x++) for (int s = 0; s < 6; s++) // big steps up the face: 2 out, 3 up each
            for (int y = BFLOOR; y < BFLOOR + 3 * (s + 1); y++) for (int z = BCLIFF - 12 + 2 * s; z < BCLIFF; z++) set(x, y, z, 4);
        // the cave roof: a slab over the floor from the cliff out to BROOF_FRONT, 4 thick, its underside at BROOF
        for (int x = 0; x < BX; x++) for (int z = BROOF_FRONT; z < BCLIFF + 2; z++) for (int y = BROOF; y < BROOF + 4; y++) set(x, y, z, 2);
        for (int x = 0; x < BX; x++) for (int z = BCLIFF; z < BZ; z++) for (int y = BROOF; y < BROOF + 4; y++) set(x, y, z, 2);
        noise(Double.parseDouble(System.getenv().getOrDefault("NOISE", "0")), seed);
    }

    /**
     * Single-block noise on every rock face, at the world's own block size whatever the course's scale (real terrain
     * is rough a block at a time, not in the course's k-sided cubes): of the open cells against the rock, a share
     * {@code p} gets a stone (a second on top, half the time), and a share {@code p/2} of the rock's face blocks is
     * dug out as a pit.
     */
    static void noise(double p, long seed) {
        if (p <= 0) return;
        java.util.Random rnd = new java.util.Random(seed * 31 + 7);
        byte[] was = Plains.W.clone();
        int[][] d = {{1, 0, 0}, {-1, 0, 0}, {0, 1, 0}, {0, -1, 0}, {0, 0, 1}, {0, 0, -1}};
        for (int x = 1; x < NX - 1; x++) for (int y = 1; y < NY - 1; y++) for (int z = 1; z < NZ - 1; z++) {
            boolean rock = was[Plains.idx(x, y, z)] != 0;
            int open = -1;
            for (int k = 0; k < 6 && open < 0; k++) {
                boolean o = was[Plains.idx(x + d[k][0], y + d[k][1], z + d[k][2])] == 0;
                if (rock == o) open = k;
            }
            if (open < 0) continue;
            if (!rock && rnd.nextDouble() < p) { // a stone stuck on the rock, out from it
                Plains.W[Plains.idx(x, y, z)] = 3;
                int[] o = d[open]; // (from this open cell, which way the rock is; the second stone goes away from it)
                int ax = x - o[0], ay = y - o[1], az = z - o[2];
                if (rnd.nextBoolean() && ax > 0 && ay > 0 && az > 0 && ax < NX - 1 && ay < NY - 1 && az < NZ - 1
                        && was[Plains.idx(ax, ay, az)] == 0) Plains.W[Plains.idx(ax, ay, az)] = 3;
            } else if (rock && rnd.nextDouble() < p / 2) {
                Plains.W[Plains.idx(x, y, z)] = 0; // a pit
            }
        }
    }

    static void set(int x, int y, int z, int t) {
        for (int a = (int) Math.round(x * K); a < (int) Math.round((x + 1) * K); a++)
            for (int b = (int) Math.round(y * K); b < (int) Math.round((y + 1) * K); b++)
                for (int c = (int) Math.round(z * K); c < (int) Math.round((z + 1) * K); c++)
                    if (a >= 0 && b >= 0 && c >= 0 && a < NX && b < NY && c < NZ) Plains.W[Plains.idx(a, b, c)] = (byte) t;
    }

    /** A leg of the course: where it heads (a world direction the walker lays along the rock) until it is done. */
    record Leg(String title, Vector3d toward, java.util.function.Predicate<SurfaceWalker> done) {}

    public static void main(String[] args) throws Exception {
        String rigPath = args[0], skinPath = args[1], out = args[2];
        float scale = args.length > 3 ? Float.parseFloat(args[3]) : 0.6f;
        SIZE_NAME = System.getenv("SIZE_NAME");
        Plains.FOG_K = (float) K;
        build(Long.parseLong(System.getenv().getOrDefault("SEED", "3")));
        RigDef def = RigDef.CODEC.parse(JsonOps.INSTANCE, com.google.gson.JsonParser.parseString(Files.readString(Path.of(rigPath)))).getOrThrow();
        RigSkeleton sk = new RigSkeleton(def);
        boolean metricsOnly = System.getenv("METRICS") != null;
        if (!metricsOnly) { Plains.skin = ImageIO.read(new File(skinPath)); Plains.BOTTOMS = true; Plains.FOOTER = "Offline render: the real rig code and the mod's surface follower on a made-up rough course; not in-game footage"; Plains.collectFaces(); Files.createDirectories(Path.of(out)); }
        Plains.Fiend f = new Plains.Fiend(sk, scale);
        f.gravity = false;
        double s = sk.def.scale() * scale, cy = sk.tiltCentre.y * s, cz = sk.tiltCentre.z * s;
        SurfaceWalker w = new SurfaceWalker(cy, Plains.headReach(f) * 0.5);
        w.step = Double.parseDouble(System.getProperty("stepk", "2")) * cy;
        System.out.printf("centre height %.2f, reach %.2f, step %.2f%n", w.height, w.reach, w.step);
        w.place(new Vector3d(32.5 * K, FLOOR + cy, 6 * K), new Vector3d(0, 1, 0), new Vector3d(0, 0, 1));
        RoutePlannerVoxels v = new RoutePlannerVoxels();
        w.settle(v);
        List<Leg> legs = List.of(
                new Leg("Over boulders and a ridge, flexing", new Vector3d(0, 0, 1), k -> k.up.y < 0.6),
                new Leg("Up the rough cliff, head first", new Vector3d(0, 1, 0.3), k -> k.centre.y > FLOOR + 12 * K),
                new Leg("Sideways across the face", new Vector3d(-1, 0, 0), k -> k.centre.x < 14 * K),
                new Leg("Up the big steps", new Vector3d(0, 1, 0.3), k -> k.up.y < -0.5),
                new Leg("Upside down under the roof", new Vector3d(0, 0.2, -1), k -> k.centre.z < ROOF_FRONT - K && k.up.z < -0.5),
                new Leg("Round the roof's edge and onto it", new Vector3d(0, 1, -0.4), k -> k.up.y > 0.8),
                new Leg("On along the top", new Vector3d(0, 0, 1), k -> k.centre.z > ROOF_FRONT + 14 * K));
        BufferedImage img = new BufferedImage(Plains.WIDTH, Plains.HEIGHT, BufferedImage.TYPE_INT_RGB);
        int frame = 0, tick = 0;
        Vector3f cam = null, look = null;
        int from = Plains.FROM, upto = Plains.UPTO;
        double maxTurn = 0;
        int lost = 0;
        for (Leg leg : legs) {
            int n = 0;
            while (!leg.done().test(w) && n++ < 1500) {
                f.begin();
                Vector3d upBefore = new Vector3d(w.up);
                if (!w.step(v, leg.toward(), 0.1 * scale + 0.05) && lost++ < 5) System.out.println("lost the rock at tick " + tick + " in " + leg.title());
                if (TRACE_FROM <= tick && tick < TRACE_TO) System.out.printf("  %d c %.2f %.2f %.2f up %.2f %.2f %.2f fw %.2f %.2f %.2f held %d%n", tick, w.centre.x, w.centre.y, w.centre.z, w.up.x, w.up.y, w.up.z, w.forward.x, w.forward.y, w.forward.z, w.held);
                maxTurn = Math.max(maxTurn, Math.toDegrees(Math.acos(Math.min(1, upBefore.dot(w.up)))));
                Vector3d e = w.entity(cy, cz);
                f.x = e.x; f.y = e.y; f.z = e.z; f.yaw = w.yaw; f.pitch = f.pitchTarget = w.pitch; f.roll = f.rollTarget = w.roll;
                f.end();
                tick++;
                for (int sub = 0; sub < 2; sub++) {
                    float partial = sub * 0.5f + 0.5f;
                    Plains.metrics(f, partial, leg.title());
                    if (metricsOnly || sub == 0 && System.getenv("HALF") != null) continue;
                    {
                        // the camera moves every frame, drawn or not, so frames rendered in parts join up
                        Vector3f c3 = new Vector3f((float) w.centre.x, (float) w.centre.y, (float) w.centre.z);
                        // from the open side of the cliff, out and to the side, a little below the roof when under it
                        float zoom = Math.max(1, scale / 0.6f); // bigger bodies, the camera further off
                        Vector3f want = new Vector3f(c3).add(-12 * zoom, (c3.y > ROOF - 6 && w.up.y < 0 ? -9 : 6) * zoom, -15 * zoom);
                        if (Plains.CAMV != null) want.set(c3).add(Plains.CAMV); // a fixed offset, for checking stills from the side
                        want.y = Math.max(FLOOR + 2, Math.min(want.y, w.centre.z < ROOF_FRONT + 2 && w.centre.y < ROOF ? ROOF - 2 : 200));
                        if (cam == null) { cam = new Vector3f(want); look = new Vector3f(c3); }
                        cam.lerp(want, 0.03f); look.lerp(c3, 0.15f);
                    }
                    if (frame >= from && frame <= upto) {
                        Vector3f lk = new Vector3f(look);
                        Plains.renderFrame(img, cam, lk, leg.title(), String.format("%spitch %.0f  roll %.0f", SIZE_NAME == null ? "" : SIZE_NAME + "   ", w.pitch, w.roll), () -> { Plains.drawWorld(lk); Plains.drawFiend(f, partial); });
                        ImageIO.write(img, "png", new File(out, String.format("f%05d.png", frame)));
                    }
                    frame++;
                }
            }
            System.out.printf("%-40s done at tick %d (%d ticks) centre %.1f %.1f %.1f up %.2f %.2f %.2f pitch %.0f roll %.0f%n", leg.title(), tick, n, w.centre.x, w.centre.y, w.centre.z, w.up.x, w.up.y, w.up.z, w.pitch, w.roll);
        }
        System.out.printf("ticks %d, frames %d, sharpest turn of its up in a tick %.1f degrees%n", tick, frame, maxTurn);
        Plains.bad.forEach((t, c) -> System.out.printf("%-40s frames %5d knee snaps %4d foot snaps %4d head in rock %4d tail in rock %4d%n", t, c[2],
                Plains.snaps.getOrDefault(t, new int[2])[0], Plains.snaps.getOrDefault(t, new int[2])[1], Plains.clips.getOrDefault(t, new int[2])[0], Plains.clips.getOrDefault(t, new int[2])[1]));
        Plains.jerks.forEach((t, c) -> System.out.printf("%-40s head jerks %4d tail jerks %4d legs crossing %4d%n", t, c[0], c[1], Plains.crossings.getOrDefault(t, new int[1])[0]));
        if (System.getenv("WOBSPLIT") != null) for (int ch = 0; ch < 16; ch++) if (Plains.wobChain[ch][0] + Plains.wobChain[ch][1] > 0) System.out.printf("chain %d lag flips %d clear flips %d%n", ch, Plains.wobChain[ch][0], Plains.wobChain[ch][1]);
        Plains.wobble.forEach((t, c) -> System.out.printf("%-40s wobble frames %5d bobs %4d sways %4d steps %4d short %4d back %4d spine pitch flips %5d yaw flips %5d (lag %5d clear %5d)%n", t, c[0], c[1], c[2], c[3], c[4], c[5], c[6], c[7], c[8], c[9]));
        Plains.feet.forEach((t, c) -> System.out.printf("%-40s planted feet on air %5d shin in rock 0.25 %5d 0.75 %5d foot in rock %5d leg through rock %5d deep %5d of %6d leg-frames; trunk in rock %4d frames%n", t, c[0], c[1], c[3], c[4], c[5], c[6], c[2], Plains.trunk.getOrDefault(t, new int[1])[0]));
        Plains.printVolume(40);
        Plains.printFit();
    }

    static final class RoutePlannerVoxels implements com.porcupinestudios.ringbearer.api.navigation.RoutePlanner.Voxels {
        public boolean solid(int x, int y, int z) { return Plains.solid(x, y, z); }
    }
}
