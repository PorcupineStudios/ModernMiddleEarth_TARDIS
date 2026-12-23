package com.porcupinestudios.stormlight.client.spren;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.porcupinestudios.ringbearer.api.navigation.FaceWalk;
import com.porcupinestudios.stormlight.entity.spren.RadiantSpren;
import com.porcupinestudios.stormlight.entity.spren.SprenGlide;
import com.porcupinestudios.stormlight.entity.spren.SprenTrail;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;

/**
 * Puts the spren's drawn figures into the world: the soft ones ({@link SprenWisps}) through {@link WorldBrush}, and the
 * two that lie on a surface, a Cryptic's pattern and the cracks an ashspren walks over.
 */
final class SprenFigures {
    static final RenderType GLOW = RenderType.entityTranslucentEmissive(SprenClient.texture("white"));
    static final RenderType INK = RenderType.entityTranslucent(SprenClient.texture("white"));

    private SprenFigures() {
    }

    // ---------------------------------------------------------------- strokes

    private static int argb(double alpha, int rgb) {
        return SoftShapes.argb(alpha, rgb);
    }

    static void corner(PoseStack.Pose pose, VertexConsumer to, Vec3 p, float u, float v, int color, int light, Vec3 out) {
        to.addVertex(pose, (float) p.x, (float) p.y, (float) p.z).setColor(color).setUv(u, v)
                .setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, (float) out.x, (float) out.y, (float) out.z);
    }

    /** A flat stroke from a to b lying across {@code side}, narrowing from one width to the other. */
    private static void stroke(PoseStack.Pose pose, VertexConsumer to, Vec3 a, Vec3 b, Vec3 side, double wa, double wb,
            int color, int light) {
        corner(pose, to, a.add(side.scale(wa)), 0, 0, color, light, SoftShapes.UP);
        corner(pose, to, b.add(side.scale(wb)), 1, 0, color, light, SoftShapes.UP);
        corner(pose, to, b.subtract(side.scale(wb)), 1, 1, color, light, SoftShapes.UP);
        corner(pose, to, a.subtract(side.scale(wa)), 0, 1, color, light, SoftShapes.UP);
    }

    /** A surface to draw on: a point on it, two directions along it and one out of it. */
    private record Plane(Vec3 at, Vec3 u, Vec3 v, Vec3 out) {
        Vec3 on(double x, double y, double off) {
            return at.add(u.scale(x)).add(v.scale(y)).add(out.scale(off));
        }
    }

    /** Where a walker stands: on the ground, or on the wall it is climbing. */
    static Vec3 footing(RadiantSpren spren, SprenTrail trail) {
        Direction d = trail.surface();
        return d == Direction.UP ? Vec3.ZERO
                : new Vec3(0, spren.getBbHeight() / 2, 0).subtract(Vec3.atLowerCornerOf(d.getNormal()).scale(spren.getBbWidth() / 2 - 0.02));
    }

    private static Plane under(RadiantSpren spren, SprenTrail trail) {
        Direction d = trail.surface();
        Vec3 out = Vec3.atLowerCornerOf(d.getNormal());
        return d == Direction.UP ? new Plane(Vec3.ZERO, new Vec3(1, 0, 0), new Vec3(0, 0, 1), out)
                : new Plane(footing(spren, trail), new Vec3(0, 1, 0).cross(out), new Vec3(0, 1, 0), out);
    }

    private static Vec3 side(Plane p, double dx, double dy) {
        double l = Math.max(1e-6, Math.sqrt(dx * dx + dy * dy));
        return p.u.scale(-dy / l).add(p.v.scale(dx / l));
    }

    // ---------------------------------------------------------------- the figures

    /** A place on the blocks for a point of the pattern: where, and out of which face. */
    private record Laid(Vec3 at, Vec3 out) {
    }

    /**
     * A Cryptic: its pattern flat on whatever it is on, each line laid over the faces by itself, so it bends round edges
     * and into corners. Dark lines that take the light of the place, with a thin pale edge as if pressed up from under.
     */
    static void pattern(RadiantSpren spren, SprenTrail trail, SprenLooks.Look look, float age, Vec3 here, PoseStack.Pose pose,
            MultiBufferSource buffers, int light) {
        var level = spren.level();
        Map<Long, Boolean> known = new HashMap<>(); // the few blocks round it, asked for once
        FaceWalk.Solid ask = SprenGlide.solid(level);
        FaceWalk.Solid solid = (x, y, z) -> known.computeIfAbsent(net.minecraft.core.BlockPos.asLong(x, y, z), k -> ask.at(x, y, z));
        FaceWalk.Spot spot = FaceWalk.nearest(solid, here, 0.75, trail.surface());
        Direction face = spot == null ? Direction.UP : spot.face();
        Vec3 middle = spot == null ? here : spot.at();
        Vec3 u = FaceWalk.along(trail.across(face), face);
        u = u == null ? SoftShapes.square(FaceWalk.normal(face)) : u;
        Vec3 v = FaceWalk.normal(face).cross(u);
        double r = look.height() / 2;
        Vec3 fu = u;
        Map<Long, Double> lifts = new HashMap<>();
        Map<Long, Laid> laid = new HashMap<>(); // lines share their ends
        java.util.function.BiFunction<Double, Double, Laid> lay = (x, y) -> laid.computeIfAbsent(
                Math.round(x * 4096) << 32 ^ Math.round(y * 4096) & 0xFFFFFFFFL, key -> {
                    double far = Math.hypot(x, y);
                    FaceWalk.Spot at = new FaceWalk.Spot(middle, face, fu);
                    if (far > 1e-4) {
                        Vec3 way = fu.scale(x / far).add(v.scale(y / far));
                        at = new FaceWalk.Spot(middle, face, way);
                        at = spot == null ? new FaceWalk.Spot(middle.add(way.scale(far * r)), face, way) : FaceWalk.go(solid, at, far * r);
                    }
                    FaceWalk.Spot on = at;
                    var cell = net.minecraft.core.BlockPos.containing(on.at().subtract(on.out().scale(0.5)));
                    double lift = spot == null ? 0 : lifts.computeIfAbsent(cell.asLong() * 7 + on.face().ordinal(), k -> SprenGlide.lift(level, on.at(), on.face()));
                    return new Laid(on.at().subtract(here).add(on.out().scale(lift)), on.out());
                });
        VertexConsumer to = buffers.getBuffer(INK);
        for (int pass = 0; pass < 3; pass++) { // the smoke, the pale edges, the dark lines
            int p = pass;
            double off = 0.006 + 0.004 * pass;
            SprenShapes.pattern(spren.getUUID().getLeastSignificantBits(), age / 20.0, (x0, y0, x1, y1, w, s) -> {
                boolean smoke = w > 5;
                if (smoke != (p == 0)) {
                    return;
                }
                Laid a = lay.apply(x0, y0);
                Laid b = lay.apply(x1, y1);
                Vec3 along = b.at.subtract(a.at);
                double flat = Math.hypot(x1 - x0, y1 - y0) * r;
                if (along.length() > flat * 2.5 + 0.02 || along.lengthSqr() < 1e-10) {
                    return; // torn across a corner or a step: that line is hidden in the fold
                }
                Vec3 sa = a.out.cross(along);
                Vec3 sb = b.out.cross(along);
                sa = sa.lengthSqr() < 1e-10 ? Vec3.ZERO : sa.normalize();
                sb = sb.lengthSqr() < 1e-10 ? Vec3.ZERO : sb.normalize();
                double wide = 0.0052 * w * r / 0.36;
                Vec3 pa = a.at.add(a.out.scale(off));
                Vec3 pb = b.at.add(b.out.scale(off));
                int color = p == 0 ? argb(s * look.strength() * 1.3, look.tint().core()) : p == 1 ? argb(0.42 * s * look.strength(), look.tint().rim())
                        : argb(s * look.strength(), look.tint().core());
                if (p == 1) { // to one side of the line, as if lit from there
                    pa = pa.add(sa.scale(wide + 0.004));
                    pb = pb.add(sb.scale(wide + 0.004));
                    wide = 0.004;
                }
                corner(pose, to, pa.add(sa.scale(wide)), 0, 0, color, light, SoftShapes.UP);
                corner(pose, to, pb.add(sb.scale(wide)), 1, 0, color, light, SoftShapes.UP);
                corner(pose, to, pb.subtract(sb.scale(wide)), 1, 1, color, light, SoftShapes.UP);
                corner(pose, to, pa.subtract(sa.scale(wide)), 0, 1, color, light, SoftShapes.UP);
            });
        }
    }

    /** A Cryptic's head in Shadesmar: a wheel of thorned lines that always turns its face to you, bending as it goes. */
    static void symbol(RadiantSpren spren, float age, Vec3 at, double r, Vec3 eye, PoseStack.Pose pose, MultiBufferSource buffers) {
        VertexConsumer to = buffers.getBuffer(GLOW);
        double t = age / 20.0;
        long seed = spren.getUUID().getLeastSignificantBits();
        Vec3 out = eye.subtract(at).normalize();
        Vec3 u = SoftShapes.UP.cross(out);
        u = u.lengthSqr() < 1e-6 ? new Vec3(1, 0, 0) : u.normalize();
        Vec3 v = out.cross(u);
        Vec3 fu = u;
        boolean dead = spren.isDeadeye();
        for (int pass = 0; pass < 2; pass++) {
            boolean dark = pass == 0; // a dark line behind each bright one, so it shows on a bright sky too
            SprenShapes.Lines lines = (x0, y0, x1, y1, w, s) -> {
                double l = Math.max(1e-6, Math.hypot(x1 - x0, y1 - y0));
                Vec3 side = fu.scale(-(y1 - y0) / l).add(v.scale((x1 - x0) / l));
                Vec3 a = at.add(fu.scale(x0 * r)).add(v.scale(y0 * r)).add(out.scale(0.03 * Math.sin(x0 * 4 + t) + (dark ? -0.004 : 0)));
                Vec3 b = at.add(fu.scale(x1 * r)).add(v.scale(y1 * r)).add(out.scale(0.03 * Math.sin(x1 * 4 + t) + (dark ? -0.004 : 0)));
                double wide = 0.0042 * w + (dark ? 0.0045 : 0);
                stroke(pose, to, a, b, side, wide, wide, dark ? argb(0.8 * s, 0x1A1628) : argb(s, dead ? 0x77737F : 0xCFC8F2), LightTexture.FULL_BRIGHT);
            };
            if (dead) {
                SprenShapes.brokenPattern(seed, lines);
            } else {
                SprenShapes.crown(seed, t, lines);
            }
        }
    }

    /** Under an ashspren: cracks that branch out from where it is, burning at the tips, and close again behind it. */
    static void cracks(RadiantSpren spren, SprenTrail trail, float age, Vec3 here, PoseStack.Pose pose, MultiBufferSource buffers) {
        Plane p = under(spren, trail);
        VertexConsumer to = buffers.getBuffer(GLOW);
        for (int half = 0; half < 2; half++) { // a new one grows as the last closes, so it is never gone
            double cycle = age / 90.0 + half * 0.5;
            long turn = (long) Math.floor(cycle);
            double f = cycle - turn;
            double fade = f > 0.6 ? 1 - (f - 0.6) * 2.5 : 1;
            crack(p, spren.getId() * 7L + turn * 2 + half, Math.min(1, 0.1 + f * 1.5), fade, 0.42, pose, to);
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
            crack(q, Math.round(m.at().x * 8) * 31 + Math.round(m.at().z * 8), 0.75, 1 - old, 0.25, pose, to);
        }
    }

    private static void crack(Plane p, long seed, double grown, double fade, double size, PoseStack.Pose pose, VertexConsumer to) {
        if (fade < 0.1) {
            return;
        }
        SprenShapes.cracks(seed, grown, (x0, y0, x1, y1, w, s) -> {
            Vec3 side = side(p, x1 - x0, y1 - y0);
            double wide = 0.014 * w;
            stroke(pose, to, p.on(x0 * size, y0 * size, 0.012), p.on(x1 * size, y1 * size, 0.012), side, wide, wide * 0.8,
                    argb(0.7 * fade, 0x140C0A), LightTexture.FULL_BRIGHT);
            stroke(pose, to, p.on(x0 * size, y0 * size, 0.018), p.on(x1 * size, y1 * size, 0.018), side, wide * 0.45, wide * 0.4,
                    argb((0.55 + 0.45 * s) * fade, s > 0.6 ? 0xFFC060 : 0xF0641E), LightTexture.FULL_BRIGHT);
        });
    }

}
