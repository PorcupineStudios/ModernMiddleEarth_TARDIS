package com.porcupinestudios.tardisrb.creature.silence.client;

import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/** Jagged lightning from one point to another: a bright core in a blue glow. */
final class Arcs {
    private Arcs() {}

    static void arc(VertexConsumer vc, Matrix4f m, Vector3f cam, Vector3f from, Vector3f to, long seed, float jitter,
            float width, float alpha) {
        RandomSource r = RandomSource.create(seed);
        int n = Mth.clamp((int) (from.distance(to) / 0.35F), 3, 40);
        Vector3f prev = new Vector3f(from);
        for (int i = 1; i <= n; i++) {
            Vector3f p = new Vector3f(from).lerp(to, i / (float) n);
            if (i < n) {
                p.add((float) r.nextGaussian() * jitter * 0.5F, (float) r.nextGaussian() * jitter * 0.5F,
                        (float) r.nextGaussian() * jitter * 0.5F);
            }
            ribbon(vc, m, cam, prev, p, width * 4, 0.35F, 0.5F, 1, alpha * 0.35F);
            ribbon(vc, m, cam, prev, p, width, 0.9F, 0.95F, 1, alpha);
            prev = p;
        }
    }

    private static void ribbon(VertexConsumer vc, Matrix4f m, Vector3f cam, Vector3f a, Vector3f b, float width,
            float red, float green, float blue, float alpha) {
        Vector3f side = new Vector3f(b).sub(a).cross(new Vector3f(a).add(b).mul(0.5F).sub(cam));
        if (side.lengthSquared() < 1.0E-9F) {
            return;
        }
        side.normalize().mul(width / 2);
        Vector3f[] q = {new Vector3f(a).sub(side), new Vector3f(a).add(side), new Vector3f(b).add(side),
                new Vector3f(b).sub(side)};
        for (int k : new int[] {0, 1, 2, 3, 3, 2, 1, 0}) {
            vc.addVertex(m, q[k].x, q[k].y, q[k].z).setColor(red, green, blue, alpha);
        }
    }
}
