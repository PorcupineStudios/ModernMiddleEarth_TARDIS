package com.porcupinestudios.tardisrb.creature.teselecta.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.porcupinestudios.ringbearer.api.client.disguise.DisguiseStyle;
import com.porcupinestudios.ringbearer.api.client.disguise.QuadBuffers;
import com.porcupinestudios.tardisrb.creature.teselecta.Teselecta;
import com.porcupinestudios.tardisrb.creature.teselecta.TeselectaTuning;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import org.joml.Vector3f;

/**
 * The Teselecta's change of shape: its skin is cut into tiles, and each turns over where it is, the old look on one
 * side and the new on the other, in a wave from the feet to the head. Works on any mob's model, because it cuts up the
 * faces the model draws ({@link QuadBuffers}). A damaged machine's tiles turn over by themselves.
 */
public final class TileFlip implements DisguiseStyle {
    /** A tile's edge, in blocks (two texture pixels). */
    private static final float TILE = 0.125F;
    /** The part of the whole change one tile's turn takes. */
    private static final float TURN = 0.22F;
    /** A tile is at most this many to a face's side, so a huge face stays cheap. */
    private static final int MOST = 24;

    @Override
    public int ticks() {
        return TeselectaTuning.get().shape().shiftTicks();
    }

    @Override
    public void draw(LivingEntity wearer, float progress, PoseStack pose, MultiBufferSource buffers, Body before,
            Body after) {
        Vector3f feet = pose.last().pose().transformPosition(0, 0, 0, new Vector3f());
        Vector3f up = pose.last().pose().transformDirection(0, 1, 0, new Vector3f());
        float tall = Math.max(1, wearer.getBbHeight() * 1.1F);
        // each side draws only the tiles showing it: a tile past its half turn shows the new look
        before.draw(new QuadBuffers(buffers, (q, out) -> tiles(q, out, feet, up, tall, progress, false)));
        after.draw(new QuadBuffers(buffers, (q, out) -> tiles(q, out, feet, up, tall, progress, true)));
    }

    @Override
    public void settled(LivingEntity wearer, float partial, PoseStack pose, MultiBufferSource buffers, Body body) {
        float glitch = wearer instanceof Teselecta t ? t.glitch() : 0;
        long beat = (wearer.tickCount + wearer.getId() * 31L) / 12;
        // the tell: once in a long while a few tiles turn over on a sound machine too
        boolean tell = wearer instanceof Teselecta && noise(beat, 17, 3)
                < TeselectaTuning.get().shape().tell() * 12;
        if (glitch <= 0 && !tell) {
            body.draw(buffers);
            return;
        }
        float share = Math.max(glitch * 0.35F, tell ? 0.04F : 0);
        float turn = ((wearer.tickCount + wearer.getId() * 31L) % 12 + partial) / 12;
        body.draw(new QuadBuffers(buffers, (q, out) -> cut(q, (cx, cy, cz, seed) ->
                noise(seed, beat, 5) < share ? turn * Mth.PI : 0, out, 0xFF)));
    }

    private static void tiles(QuadBuffers.Corner[] q, VertexConsumer out, Vector3f feet, Vector3f up, float tall,
            float progress, boolean after) {
        cut(q, (cx, cy, cz, seed) -> {
            float h = ((cx - feet.x) * up.x + (cy - feet.y) * up.y + (cz - feet.z) * up.z) / tall;
            float starts = Mth.clamp(h, 0, 1) * (1 - TURN - 0.08F) + noise(seed, 1, 2) * 0.08F;
            float t = Mth.clamp((progress - starts) / TURN, 0, 1);
            if (t < 0.5F == after) {
                return Float.NaN; // the other look's side is up
            }
            return after ? (t - 1) * Mth.PI : t * Mth.PI;
        }, out, 0xFF);
    }

    /** How far (radians) the tile round this point is turned; NaN: don't draw it. */
    @FunctionalInterface
    private interface Turn {
        float at(float x, float y, float z, long seed);
    }

    /** Cuts a quad into tiles and draws each turned about its middle. */
    private static void cut(QuadBuffers.Corner[] q, Turn turn, VertexConsumer out, int alpha) {
        QuadBuffers.Corner a = q[0];
        QuadBuffers.Corner b = q[1];
        QuadBuffers.Corner c = q[2];
        QuadBuffers.Corner d = q[3];
        float w = length(b.x - a.x, b.y - a.y, b.z - a.z);
        float h = length(d.x - a.x, d.y - a.y, d.z - a.z);
        int nu = Mth.clamp(Math.round(w / TILE), 1, MOST);
        int nv = Mth.clamp(Math.round(h / TILE), 1, MOST);
        // texture place, not world place, seeds a tile, so it doesn't flicker as the creature moves
        long base = Float.floatToIntBits(a.u) * 31L + Float.floatToIntBits(a.v);
        for (int i = 0; i < nu; i++) {
            for (int j = 0; j < nv; j++) {
                float s = (i + 0.5F) / nu;
                float t = (j + 0.5F) / nv;
                float cx = mix(a.x, b.x, c.x, d.x, s, t);
                float cy = mix(a.y, b.y, c.y, d.y, s, t);
                float cz = mix(a.z, b.z, c.z, d.z, s, t);
                float angle = turn.at(cx, cy, cz, base + i * 7919L + j * 104729L);
                if (Float.isNaN(angle)) {
                    continue;
                }
                float cos = Mth.cos(angle);
                float sin = Mth.sin(angle);
                for (int k = 0; k < 4; k++) {
                    float ks = (i + (k == 1 || k == 2 ? 1 : 0)) / (float) nu;
                    float kt = (j + (k >= 2 ? 1 : 0)) / (float) nv;
                    float px = mix(a.x, b.x, c.x, d.x, ks, kt);
                    float py = mix(a.y, b.y, c.y, d.y, ks, kt);
                    float pz = mix(a.z, b.z, c.z, d.z, ks, kt);
                    if (angle != 0) {
                        // along the face's width: the part that turns out of the face
                        float ox = mix(a.x, b.x, c.x, d.x, s, kt);
                        float oy = mix(a.y, b.y, c.y, d.y, s, kt);
                        float oz = mix(a.z, b.z, c.z, d.z, s, kt);
                        float r = length(px - ox, py - oy, pz - oz) * (k == 1 || k == 2 ? 1 : -1);
                        px = ox + (px - ox) * cos + a.nx * r * sin;
                        py = oy + (py - oy) * cos + a.ny * r * sin;
                        pz = oz + (pz - oz) * cos + a.nz * r * sin;
                    }
                    q[k].emit(out, px, py, pz, mix(a.u, b.u, c.u, d.u, ks, kt), mix(a.v, b.v, c.v, d.v, ks, kt));
                }
            }
        }
    }

    private static float length(float x, float y, float z) {
        return Mth.sqrt(x * x + y * y + z * z);
    }

    private static float mix(float a, float b, float c, float d, float s, float t) {
        return (a * (1 - s) + b * s) * (1 - t) + (d * (1 - s) + c * s) * t;
    }

    /** An even 0..1 from whole numbers. */
    static float noise(long a, long b, long c) {
        long n = a * 0x9E3779B97F4A7C15L ^ b * 0xC2B2AE3D27D4EB4FL ^ c * 0x165667B19E3779F9L;
        n = (n ^ n >>> 32) * 0xD6E8FEB86659FD93L;
        n ^= n >>> 32;
        return (n & 0xFFFFFF) / (float) 0x1000000;
    }
}
