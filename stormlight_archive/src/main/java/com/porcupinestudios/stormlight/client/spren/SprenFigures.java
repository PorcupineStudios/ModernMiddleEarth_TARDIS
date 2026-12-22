package com.porcupinestudios.stormlight.client.spren;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.porcupinestudios.stormlight.entity.spren.RadiantSpren;
import com.porcupinestudios.stormlight.entity.spren.SprenTrail;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.Direction;
import net.minecraft.util.FastColor;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/**
 * The spren that have no body in Roshar, drawn as what people there see: a pattern raised on a surface (Cryptics),
 * cracks burning through it (ashspren), a vine with crystals that crumbles behind it (cultivationspren), light from no
 * mirror (mistspren), a comet (Reachers), a slit in the air with stars behind it (highspren). All in the entity's pose:
 * its feet at the origin, the world's axes.
 */
final class SprenFigures {
    private static final RenderType GLOW = RenderType.entityTranslucentEmissive(SprenClient.texture("white"));
    private static final RenderType SOLID = RenderType.entityCutoutNoCull(SprenClient.texture("white"));
    private static final RenderType LIGHT = RenderType.eyes(SprenClient.texture("light"));
    private static final RenderType STARS = RenderType.entityCutoutNoCull(SprenClient.texture("stars"));

    private SprenFigures() {
    }

    // ---------------------------------------------------------------- strokes

    private static int argb(double alpha, int rgb) {
        return FastColor.ARGB32.color((int) (Mth.clamp(alpha, 0, 1) * 255), rgb);
    }

    private static int dim(int rgb, double by) {
        double k = Mth.clamp(by, 0, 1);
        return FastColor.ARGB32.color(255, (int) ((rgb >> 16 & 255) * k), (int) ((rgb >> 8 & 255) * k), (int) ((rgb & 255) * k));
    }

    private static void quad(PoseStack.Pose pose, VertexConsumer to, Vec3 a, Vec3 b, Vec3 c, Vec3 d, int color, int light) {
        corner(pose, to, a, 0, 0, color, light);
        corner(pose, to, b, 1, 0, color, light);
        corner(pose, to, c, 1, 1, color, light);
        corner(pose, to, d, 0, 1, color, light);
    }

    private static void corner(PoseStack.Pose pose, VertexConsumer to, Vec3 p, float u, float v, int color, int light) {
        // the normal points up for all of them, so the light on a figure is even
        to.addVertex(pose, (float) p.x, (float) p.y, (float) p.z).setColor(color).setUv(u, v)
                .setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(0, 1, 0);
    }

    /** A flat stroke from a to b lying across {@code side}, narrowing from one width to the other. */
    private static void stroke(PoseStack.Pose pose, VertexConsumer to, Vec3 a, Vec3 b, Vec3 side, double wa, double wb,
            int color, int light) {
        quad(pose, to, a.add(side.scale(wa)), b.add(side.scale(wb)), b.subtract(side.scale(wb)), a.subtract(side.scale(wa)),
                color, light);
    }

    /** Across a line, seen from the eye. */
    private static Vec3 across(Vec3 a, Vec3 b, Vec3 eye) {
        Vec3 n = b.subtract(a).cross(eye.subtract(a));
        return n.lengthSqr() < 1e-9 ? new Vec3(0, 1, 0) : n.normalize();
    }

    /** A round patch of light turned to the eye, added to what is behind it. */
    static void glow(PoseStack.Pose pose, MultiBufferSource buffers, Vec3 at, double size, int rgb, double bright, Vec3 eye) {
        Vec3 to = eye.subtract(at).normalize();
        Vec3 right = Math.abs(to.y) > 0.99 ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0).cross(to).normalize();
        Vec3 up = to.cross(right);
        flat(pose, buffers, at, right.scale(size), up.scale(size), rgb, bright);
    }

    private static void flat(PoseStack.Pose pose, MultiBufferSource buffers, Vec3 at, Vec3 u, Vec3 v, int rgb, double bright) {
        quad(pose, buffers.getBuffer(LIGHT), at.subtract(u).subtract(v), at.add(u).subtract(v), at.add(u).add(v),
                at.subtract(u).add(v), dim(rgb, bright), LightTexture.FULL_BRIGHT);
    }

    /** A surface to draw on: a point on it, two directions along it and one out of it. */
    private record Plane(Vec3 at, Vec3 u, Vec3 v, Vec3 out) {
        Vec3 on(double x, double y, double off) {
            return at.add(u.scale(x)).add(v.scale(y)).add(out.scale(off));
        }

        static Plane under(RadiantSpren spren, SprenTrail trail) {
            Direction d = trail.surface();
            Vec3 out = Vec3.atLowerCornerOf(d.getNormal());
            if (d == Direction.UP) {
                return new Plane(Vec3.ZERO, new Vec3(1, 0, 0), new Vec3(0, 0, 1), out);
            }
            // on the wall it is climbing: from its middle back to the wall
            Vec3 at = new Vec3(0, spren.getBbHeight() / 2, 0).subtract(out.scale(spren.getBbWidth() / 2 - 0.02));
            return new Plane(at, new Vec3(0, 1, 0).cross(out), new Vec3(0, 1, 0), out);
        }
    }

    // ---------------------------------------------------------------- the figures

    /** A Cryptic: its pattern, embossed on the surface. */
    static void pattern(RadiantSpren spren, SprenTrail trail, float age, PoseStack.Pose pose, MultiBufferSource buffers) {
        Plane p = Plane.under(spren, trail);
        VertexConsumer to = buffers.getBuffer(GLOW);
        double r = 0.42;
        long seed = spren.getId();
        // a pale edge a little off each dark line makes it stand up from the surface
        for (int pass = 0; pass < 2; pass++) {
            boolean lit = pass == 0;
            double shift = lit ? -0.012 : 0;
            double off = lit ? 0.016 : 0.022;
            SprenShapes.pattern(seed, age / 20.0, (x0, y0, x1, y1, w, s) -> stroke(pose, to,
                    p.on(x0 * r + shift, y0 * r + shift, off), p.on(x1 * r + shift, y1 * r + shift, off),
                    side(p, x1 - x0, y1 - y0), 0.008 * w, 0.008 * w,
                    lit ? argb(0.45 * s, 0xE6E2F2) : argb(0.9 * s, 0x17151F), LightTexture.FULL_BRIGHT));
        }
    }

    private static Vec3 side(Plane p, double dx, double dy) {
        double l = Math.max(1e-6, Math.sqrt(dx * dx + dy * dy));
        return p.u.scale(-dy / l).add(p.v.scale(dx / l));
    }

    /** A Cryptic's head in Shadesmar: the same pattern in the round, its planes crossing. In the head's pose, blocks. */
    static void symbol(RadiantSpren spren, float age, PoseStack pose, MultiBufferSource buffers) {
        VertexConsumer to = buffers.getBuffer(GLOW);
        double r = 0.42;
        for (int plane = 0; plane < 3; plane++) {
            pose.pushPose();
            pose.mulPose(com.mojang.math.Axis.YP.rotationDegrees(plane * 60 + (plane == 0 || spren.isDeadeye() ? 0 : age * 0.8f)));
            pose.mulPose(com.mojang.math.Axis.XP.rotationDegrees(plane * 25));
            PoseStack.Pose at = pose.last();
            double t = age / 20.0;
            double size = plane == 0 ? r : r * 0.8;
            boolean whole = plane == 0; // the one that faces you; the others are only its great lines, crossing it
            for (int pass = 0; pass < 2; pass++) {
                boolean halo = pass == 0;
                SprenShapes.Lines lines = (x0, y0, x1, y1, w, full) -> {
                    if (!whole && w < 0.85) {
                        return;
                    }
                    double s = whole ? full : full * 0.5;
                    // bent out of its plane, differently as it turns
                    Vec3 a = new Vec3(x0 * size, y0 * size, Math.sin(x0 * 4 + t) * Math.cos(y0 * 4) * 0.03);
                    Vec3 b = new Vec3(x1 * size, y1 * size, Math.sin(x1 * 4 + t) * Math.cos(y1 * 4) * 0.03);
                    double l = Math.max(1e-6, Math.hypot(x1 - x0, y1 - y0));
                    Vec3 side = new Vec3(-(y1 - y0) / l, (x1 - x0) / l, 0);
                    double wide = (halo ? 0.017 : 0.0085) * w;
                    stroke(at, to, a, b, side, wide, wide, halo ? argb(0.55 * s, 0x3A3458)
                            : argb(s, spren.isDeadeye() ? 0x77737F : 0xC9C2EE), LightTexture.FULL_BRIGHT);
                };
                if (spren.isDeadeye()) {
                    SprenShapes.brokenPattern(spren.getUUID().getLeastSignificantBits(), lines);
                } else {
                    SprenShapes.pattern(spren.getUUID().getLeastSignificantBits() + plane, t, lines);
                }
            }
            pose.popPose();
        }
    }

    /** An ashspren: cracks that branch out from where it is, burning at the tips, and close again behind it. */
    static void cracks(RadiantSpren spren, SprenTrail trail, float age, Vec3 here, PoseStack.Pose pose, MultiBufferSource buffers) {
        Plane p = Plane.under(spren, trail);
        VertexConsumer to = buffers.getBuffer(GLOW);
        for (int half = 0; half < 2; half++) { // a new one grows as the last closes, so it is never gone
            double cycle = age / 90.0 + half * 0.5;
            long turn = (long) Math.floor(cycle);
            double f = cycle - turn;
            double fade = f > 0.6 ? 1 - (f - 0.6) * 2.5 : 1;
            crack(p, spren.getId() * 7L + turn * 2 + half, Math.min(1, 0.1 + f * 1.5), fade, 0.75, pose, to);
        }
        // where it has just been
        Vec3 last = null;
        for (SprenTrail.Mark m : trail.marks()) {
            double old = (spren.tickCount - m.tick()) / 30.0;
            if (old >= 1 || last != null && last.distanceToSqr(m.at()) < 0.35 * 0.35) {
                continue;
            }
            last = m.at();
            Vec3 rel = m.at().subtract(here);
            Plane q = new Plane(p.at.add(rel), p.u, p.v, p.out);
            crack(q, Math.round(m.at().x * 8) * 31 + Math.round(m.at().z * 8), 0.75, 1 - old, 0.4, pose, to);
        }
    }

    private static void crack(Plane p, long seed, double grown, double fade, double size, PoseStack.Pose pose, VertexConsumer to) {
        if (fade < 0.1) {
            return;
        }
        SprenShapes.cracks(seed, grown, (x0, y0, x1, y1, w, s) -> {
            Vec3 side = side(p, x1 - x0, y1 - y0);
            double wide = 0.022 * w;
            stroke(pose, to, p.on(x0 * size, y0 * size, 0.012), p.on(x1 * size, y1 * size, 0.012), side, wide, wide * 0.8,
                    argb(0.9 * fade, 0x140C0A), LightTexture.FULL_BRIGHT);
            stroke(pose, to, p.on(x0 * size, y0 * size, 0.018), p.on(x1 * size, y1 * size, 0.018), side, wide * 0.45, wide * 0.4,
                    argb((0.25 + 0.75 * s) * fade, s > 0.6 ? 0xFFC060 : 0xF0641E), LightTexture.FULL_BRIGHT);
        });
    }

    /**
     * A cultivationspren: a vine growing over the ground after itself, set with quartz; behind it the vine turns to
     * crystal and crumbles. At rest it coils up and looks out with two crystal eyes.
     */
    static void vine(RadiantSpren spren, SprenTrail trail, float age, float partial, Vec3 here, Vec3 eye, PoseStack.Pose pose,
            MultiBufferSource buffers, int light) {
        VertexConsumer solid = buffers.getBuffer(SOLID);
        Vec3 before = new Vec3(0, 0.04, 0);
        int i = 0;
        for (SprenTrail.Mark m : trail.marks()) {
            double old = (spren.tickCount + partial - m.tick()) / 50.0;
            if (old >= 1) {
                break;
            }
            // weaving from side to side as it goes
            Vec3 at = m.at().subtract(here).add(Math.sin(m.tick() * 0.9) * 0.05, 0.04, Math.cos(m.tick() * 1.1) * 0.05);
            boolean crystal = old > 0.55;
            double crumble = crystal ? 1 - (old - 0.55) / 0.45 : 1;
            if (!crystal || SprenShapes.hash(m.tick(), 3) < crumble) { // bits of it have gone already
                stroke(pose, solid, before, at, across(before, at, eye), 0.03 * crumble, 0.03 * crumble,
                        argb(1, crystal ? 0xD8EEEA : i % 2 == 0 ? 0x4E8A36 : 0x5E9C42), light);
                if (i % 3 == 1 && !crystal) {
                    leaf(pose, solid, at, m.tick(), light);
                }
                if (i % 4 == 2) {
                    fleck(pose, solid, at.add(0, 0.03, 0), 0.028 * crumble, light);
                }
            }
            before = at;
            i++;
        }
        double up = trail.still(partial);
        if (up < 0.05) {
            return;
        }
        for (int s = 0; s < 3; s++) { // three cords winding up round each other
            Vec3 last = null;
            int n = 18;
            for (int k = 0; k <= n * up; k++) {
                double f = k / (double) n;
                double a = f * 9 + s * Math.PI * 2 / 3 + Math.sin(age * 0.03) * 0.3;
                double r = 0.19 * (1 - f * 0.45);
                Vec3 at = new Vec3(Math.cos(a) * r, f * 0.42, Math.sin(a) * r);
                if (last != null) {
                    stroke(pose, solid, last, at, across(last, at, eye), 0.017, 0.014, argb(1, s == 1 ? 0x6AAA4C : 0x4E8A36), light);
                    if (k % 7 == s) {
                        leaf(pose, solid, at, k * 7 + s, light);
                    }
                    if (k % 6 == s) {
                        fleck(pose, solid, at, 0.018, light);
                    }
                }
                last = at;
            }
        }
        if (up > 0.9) { // the face in the vines, turned to whoever looks
            Vec3 to = new Vec3(eye.x, 0, eye.z).normalize();
            Vec3 right = new Vec3(0, 1, 0).cross(to);
            Vec3 face = to.scale(0.2).add(0, 0.33, 0);
            fleck(pose, solid, face.add(right.scale(0.055)), 0.026, light);
            fleck(pose, solid, face.subtract(right.scale(0.055)), 0.026, light);
        }
    }

    private static void leaf(PoseStack.Pose pose, VertexConsumer to, Vec3 at, int seed, int light) {
        double a = SprenShapes.hash(seed, 1) * Math.PI * 2;
        Vec3 out = new Vec3(Math.cos(a), 0.5, Math.sin(a)).scale(0.09);
        Vec3 side = new Vec3(-Math.sin(a), 0, Math.cos(a)).scale(0.035);
        Vec3 mid = at.add(out.scale(0.5));
        quad(pose, to, at, mid.add(side), at.add(out), mid.subtract(side), argb(1, seed % 2 == 0 ? 0x7CBC58 : 0x68A84A), light);
    }

    /** A small crystal: two crossed diamonds, bright whatever the light. */
    private static void fleck(PoseStack.Pose pose, VertexConsumer to, Vec3 at, double r, int light) {
        int bright = LightTexture.pack(Math.max(LightTexture.block(light), 11), LightTexture.sky(light));
        Vec3 up = new Vec3(0, r * 1.5, 0);
        for (Vec3 s : new Vec3[] {new Vec3(r, 0, 0), new Vec3(0, 0, r)}) {
            quad(pose, to, at.subtract(up), at.add(s), at.add(up), at.subtract(s), argb(1, 0xE6F7F4), bright);
        }
    }

    /** A mistspren: light on a surface as if off a crystal; when it rests, light grows up from it like plants. */
    static void shimmer(RadiantSpren spren, SprenTrail trail, float age, float partial, Vec3 eye, PoseStack.Pose pose,
            MultiBufferSource buffers) {
        Plane p = Plane.under(spren, trail);
        int[] tints = {0xF2F6FF, 0xCFE4FF, 0xFFF0D8, 0xE4D8FF, 0xD8FFF2};
        for (int i = 0; i < 6; i++) { // facets of light sliding over one another
            double a = i * 1.05 + Math.sin(age * 0.021 + i * 2.1) * 0.8;
            double r = 0.13 + 0.07 * Math.sin(age * 0.05 + i * 1.7);
            double turn = age * 0.015 * (i % 2 == 0 ? 1 : -1) + i;
            Vec3 u = p.u.scale(Math.cos(turn)).add(p.v.scale(Math.sin(turn))).scale(0.30);
            Vec3 v = p.v.scale(Math.cos(turn)).subtract(p.u.scale(Math.sin(turn))).scale(0.11);
            flat(pose, buffers, p.on(Math.cos(a) * r, Math.sin(a) * r, 0.02 + i * 0.002), u, v, tints[i % tints.length],
                    0.55 + 0.35 * Math.sin(age * 0.09 + i * 2.6));
        }
        double up = trail.still(partial);
        if (up < 0.05) {
            return;
        }
        VertexConsumer to = buffers.getBuffer(GLOW);
        for (int i = 0; i < 7; i++) {
            double a = i * 2.4;
            double r = 0.05 + 0.032 * i;
            double h = up * (0.22 + 0.26 * SprenShapes.hash(spren.getId(), i)) * (0.9 + 0.1 * Math.sin(age * 0.06 + i));
            Vec3 last = p.on(Math.cos(a) * r, Math.sin(a) * r, 0.02);
            for (int k = 1; k <= 5; k++) {
                double f = k / 5.0;
                double sway = Math.sin(age * 0.05 + i + f * 2) * 0.05 * f;
                Vec3 at = p.on(Math.cos(a) * r * (1 + f * 0.7) + sway, Math.sin(a) * r * (1 + f * 0.7) - sway, 0.02 + h * f);
                stroke(pose, to, last, at, across(last, at, eye), 0.014 * (1.25 - f), 0.014 * (1.05 - f),
                        argb(0.8 - 0.45 * f, tints[i % tints.length]), LightTexture.FULL_BRIGHT);
                if (k == 2 || k == 4) { // a leaf of light
                    double b = a + k + i;
                    Vec3 tip = at.add(p.u.scale(Math.cos(b) * 0.07)).add(p.v.scale(Math.sin(b) * 0.07)).add(p.out.scale(0.05));
                    stroke(pose, to, at, tip, across(at, tip, eye), 0.014, 0.002, argb(0.55, tints[(i + k) % tints.length]),
                            LightTexture.FULL_BRIGHT);
                }
                last = at;
            }
        }
    }

    /** A Reacher: a ball of light that would fit in a palm, a comet when it moves, brighter and dimmer with its mood. */
    static void comet(RadiantSpren spren, SprenTrail trail, float age, float partial, Vec3 here, Vec3 eye, PoseStack.Pose pose,
            MultiBufferSource buffers) {
        Vec3 c = new Vec3(0, spren.getBbHeight() / 2, 0);
        double mood = 0.8 + 0.2 * Math.sin(age * 0.07 + Math.sin(age * 0.023) * 2);
        tail(spren, trail, partial, here, eye, c, 16, 0.075, 0xFFE2A0, 0.85, pose, buffers);
        glow(pose, buffers, c, 0.42, 0xE8A850, 0.5 * mood, eye);
        glow(pose, buffers, c, 0.17, 0xFFF4D8, mood, eye);
        glow(pose, buffers, c, 0.10, 0xFFFFFF, 1, eye);
    }

    /** Light left behind along the way it came, thinning out. */
    static void tail(RadiantSpren spren, SprenTrail trail, float partial, Vec3 here, Vec3 eye, Vec3 from, int ticks, double wide,
            int rgb, double strength, PoseStack.Pose pose, MultiBufferSource buffers) {
        VertexConsumer to = buffers.getBuffer(GLOW);
        Vec3 last = from;
        double before = 0;
        for (SprenTrail.Mark m : trail.marks()) {
            double old = (spren.tickCount + partial - m.tick()) / ticks;
            if (old >= 1) {
                break;
            }
            Vec3 at = m.at().subtract(here).add(from);
            if (at.distanceToSqr(last) > 1e-4) {
                stroke(pose, to, last, at, across(last, at, eye), wide * (1 - before), wide * (1 - old),
                        argb(strength * (1 - old), rgb), LightTexture.FULL_BRIGHT);
            }
            last = at;
            before = old;
        }
    }

    /**
     * A highspren: a black slit in the air that draws open on stars when it is at rest. What is round it bends a little:
     * faint lines curving past the edges.
     */
    static void slit(RadiantSpren spren, SprenTrail trail, float age, float partial, Vec3 eye, PoseStack.Pose pose,
            MultiBufferSource buffers) {
        double h = spren.getBbHeight() / 2;
        Vec3 c = new Vec3(0, h, 0);
        Vec3 to = eye.subtract(c);
        Vec3 right = new Vec3(0, 1, 0).cross(new Vec3(to.x, 0, to.z));
        right = right.lengthSqr() < 1e-6 ? new Vec3(1, 0, 0) : right.normalize();
        double open = 0.018 + 0.15 * trail.still(partial) * (0.75 + 0.25 * Math.sin(age * 0.05));
        int n = 12;
        SprenSkins.Stars stars = new SprenSkins.Stars(buffers.getBuffer(STARS));
        for (int i = 0; i < n; i++) {
            double y0 = -1 + 2.0 * i / n;
            double y1 = -1 + 2.0 * (i + 1) / n;
            Vec3 w0 = right.scale(open * (1 - y0 * y0));
            Vec3 w1 = right.scale(open * (1 - y1 * y1));
            Vec3 a = c.add(0, y0 * h, 0);
            Vec3 b = c.add(0, y1 * h, 0);
            for (Vec3 v : new Vec3[] {a.subtract(w0), a.add(w0), b.add(w1), b.subtract(w1)}) {
                org.joml.Vector3f p = pose.pose().transformPosition((float) v.x, (float) v.y, (float) v.z, new org.joml.Vector3f());
                stars.addVertex(p.x, p.y, p.z, -1, 0, 0, OverlayTexture.NO_OVERLAY, LightTexture.FULL_BRIGHT, 0, 1, 0);
            }
        }
        VertexConsumer line = buffers.getBuffer(GLOW);
        for (int ring = 0; ring < 3; ring++) {
            double off = 0.02 + ring * 0.035;
            double alpha = 0.55 - ring * 0.17;
            for (int s = -1; s <= 1; s += 2) {
                for (int i = 0; i < n; i++) {
                    double y0 = -1 + 2.0 * i / n;
                    double y1 = -1 + 2.0 * (i + 1) / n;
                    Vec3 a = c.add(right.scale(s * (open + off) * (1 - y0 * y0))).add(0, y0 * h * (1 + off), 0);
                    Vec3 b = c.add(right.scale(s * (open + off) * (1 - y1 * y1))).add(0, y1 * h * (1 + off), 0);
                    stroke(pose, line, a, b, right, 0.005, 0.005, argb(alpha, ring == 0 ? 0xFFFFFF : 0x8A90B8), LightTexture.FULL_BRIGHT);
                }
            }
        }
    }
}
