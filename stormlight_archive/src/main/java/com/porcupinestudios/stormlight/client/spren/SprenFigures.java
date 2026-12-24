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
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;

/**
 * Puts the spren's drawn figures into the world: the soft ones ({@link SprenWisps}) and those of boxes ({@link SprenBlocks})
 * through {@link WorldBrush}, and the one that lies on a surface, a Cryptic's pattern.
 */
final class SprenFigures {
    static final RenderType GLOW = RenderType.entityTranslucentEmissive(SprenClient.texture("white"));
    static final RenderType INK = RenderType.entityTranslucent(SprenClient.texture("white"));

    private SprenFigures() {
    }

    private static int argb(double alpha, int rgb) {
        return SoftShapes.argb(alpha, rgb);
    }

    static void corner(PoseStack.Pose pose, VertexConsumer to, Vec3 p, float u, float v, int color, int light, Vec3 out) {
        to.addVertex(pose, (float) p.x, (float) p.y, (float) p.z).setColor(color).setUv(u, v)
                .setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, (float) out.x, (float) out.y, (float) out.z);
    }

    /** Where a walker stands: on the ground, or on the wall it is climbing. */
    static Vec3 footing(RadiantSpren spren, SprenTrail trail) {
        Direction d = trail.surface();
        return d == Direction.UP ? Vec3.ZERO
                : new Vec3(0, spren.getBbHeight() / 2, 0).subtract(Vec3.atLowerCornerOf(d.getNormal()).scale(spren.getBbWidth() / 2 - 0.02));
    }

    // ---------------------------------------------------------------- the figures

    /** One pixel: a square round a point, {@code u} and {@code v} its half sides. */
    private static void pixel(PoseStack.Pose pose, VertexConsumer to, Vec3 at, Vec3 u, Vec3 v, int color, int light) {
        corner(pose, to, at.subtract(u).subtract(v), 0, 0, color, light, SoftShapes.UP);
        corner(pose, to, at.add(u).subtract(v), 1, 0, color, light, SoftShapes.UP);
        corner(pose, to, at.add(u).add(v), 1, 1, color, light, SoftShapes.UP);
        corner(pose, to, at.subtract(u).add(v), 0, 1, color, light, SoftShapes.UP);
    }

    /**
     * A Cryptic: its pattern flat on whatever it is on, each pixel laid over the faces by itself, so it bends round edges
     * and into corners. Dark pixels that take the light of the place, a pale edge to one side as if pressed up from under.
     */
    static void pattern(RadiantSpren spren, SprenTrail trail, SprenLooks.Look look, float age, Vec3 here, PoseStack.Pose pose,
            MultiBufferSource buffers, int light) {
        var level = spren.level();
        Map<Long, Boolean> known = new HashMap<>(); // the few blocks round it, asked for once
        FaceWalk.Solid ask = SprenGlide.solid(level);
        FaceWalk.Solid solid = (x, y, z) -> known.computeIfAbsent(BlockPos.asLong(x, y, z), k -> ask.at(x, y, z));
        FaceWalk.Spot spot = FaceWalk.nearest(solid, here, 0.75, trail.surface());
        Direction face = spot == null ? Direction.UP : spot.face();
        Vec3 middle = spot == null ? here : spot.at();
        Vec3 u = FaceWalk.along(trail.across(face), face);
        u = u == null ? SoftShapes.square(FaceWalk.normal(face)) : u;
        Vec3 v = FaceWalk.normal(face).cross(u);
        Map<Long, Double> lifts = new HashMap<>();
        double[][] on = SprenShapes.pattern(spren.getUUID().getLeastSignificantBits(), age / 20.0);
        int n = on.length;
        double px = look.height() / n;
        VertexConsumer to = buffers.getBuffer(INK);
        for (int j = 0; j < n; j++) {
            for (int i = 0; i < n; i++) {
                double solidity = on[j][i];
                boolean edge = solidity < 0.5 && j > 0 && i > 0 && on[j - 1][i - 1] >= 0.5;
                if (solidity == 0 && !edge) {
                    continue;
                }
                double x = (i + 0.5 - n / 2.0) * px;
                double y = (j + 0.5 - n / 2.0) * px;
                double far = Math.hypot(x, y);
                double c = far < 1e-6 ? 1 : x / far;
                double s = far < 1e-6 ? 0 : y / far;
                FaceWalk.Spot at = new FaceWalk.Spot(middle, face, u.scale(c).add(v.scale(s)));
                at = spot == null ? new FaceWalk.Spot(middle.add(at.heading().scale(far)), face, at.heading()) : FaceWalk.go(solid, at, far);
                // its own two directions, carried round the edges with the way it was laid
                Vec3 side = at.out().cross(at.heading());
                Vec3 pu = at.heading().scale(c).subtract(side.scale(s)).scale(px / 2);
                Vec3 pv = at.heading().scale(s).add(side.scale(c)).scale(px / 2);
                FaceWalk.Spot laid = at;
                BlockPos cell = BlockPos.containing(laid.at().subtract(laid.out().scale(0.5)));
                double lift = spot == null ? 0
                        : lifts.computeIfAbsent(cell.asLong() * 7 + laid.face().ordinal(), k -> SprenGlide.lift(level, laid.at(), laid.face()));
                Vec3 p = laid.at().subtract(here).add(laid.out().scale(lift + 0.008));
                if (solidity > 0) {
                    pixel(pose, to, p, pu, pv, argb(solidity * look.strength(), look.tint().core()), light);
                }
                if (edge) {
                    pixel(pose, to, p.add(laid.out().scale(0.003)), pu, pv, argb(0.30 * look.strength(), look.tint().rim()), light);
                }
            }
        }
    }

    /** A Cryptic's head in Shadesmar: a wheel of thorned arms that always turns its face to you, bending as it goes. */
    static void symbol(RadiantSpren spren, float age, Vec3 at, double r, Vec3 eye, PoseStack.Pose pose, MultiBufferSource buffers) {
        VertexConsumer to = buffers.getBuffer(GLOW);
        long seed = spren.getUUID().getLeastSignificantBits();
        Vec3 out = eye.subtract(at).normalize();
        Vec3 u = SoftShapes.UP.cross(out);
        u = u.lengthSqr() < 1e-6 ? new Vec3(1, 0, 0) : u.normalize();
        Vec3 v = out.cross(u);
        boolean dead = spren.isDeadeye();
        double[][] on = SprenShapes.wheel(seed, dead ? 0 : age / 20.0);
        on = dead ? SprenShapes.broken(seed, on) : on;
        int n = on.length;
        double px = 2 * r / n;
        for (int pass = 0; pass < 2; pass++) { // a dark pixel a little bigger behind each bright one, so it shows on a bright sky too
            double half = px * (pass == 0 ? 0.72 : 0.5);
            for (int j = 0; j < n; j++) {
                for (int i = 0; i < n; i++) {
                    if (on[j][i] > 0) {
                        Vec3 p = at.add(u.scale((i + 0.5 - n / 2.0) * px)).add(v.scale((j + 0.5 - n / 2.0) * px)).add(out.scale(pass * 0.006));
                        pixel(pose, to, p, u.scale(half), v.scale(half), pass == 0 ? argb(0.85, 0x1A1628)
                                : argb(1, SoftShapes.mix(0x4A4470, dead ? 0x77737F : 0xCFC8F2, on[j][i])), LightTexture.FULL_BRIGHT);
                    }
                }
            }
        }
    }
}
