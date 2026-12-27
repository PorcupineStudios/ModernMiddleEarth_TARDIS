package com.porcupinestudios.tardisrb.client.wiring;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.porcupinestudios.tardisrb.TardisRB;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.world.inventory.InventoryMenu;

/** Plain boxes in the block vertex format, coloured and shaded as blocks are, textured by where they stand. */
final class Boxes {
    static final int BRIGHT = LightTexture.FULL_BRIGHT;
    /** Down, up, north, south, west, east: as vanilla shades a block's sides. */
    private static final float[] SHADE = {0.5F, 1, 0.8F, 0.8F, 0.6F, 0.6F};

    /** What bigger boxes are made of: a block texture laid on by where they stand, so it runs on from one to the next. */
    enum Skin {
        PLAIN("strand"), CASE("case"), BACK("back"), BRACKET("bracket"), COPPER("copper"), FRAME("frame"), GLASS("glass"),
        BOARD("board"), KNOB("knob");

        private final String name;

        Skin(String name) {
            this.name = name;
        }

        TextureAtlasSprite sprite() {
            return Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS)
                    .apply(TardisRB.id("block/wiring/" + name));
        }
    }

    private Boxes() {}

    /** Adds a textured box no bigger than a block. */
    static void skin(VertexConsumer out, PoseStack.Pose pose, Skin skin, double x0, double y0, double z0, double x1,
            double y1, double z1, int argb, int light, boolean glows) {
        skin(out, pose, skin.sprite(), x0, y0, z0, x1, y1, z1, argb, light, glows, SHADE);
    }

    /** @param shade how bright each side is (down, up, north, south, west, east), for boxes that are turned in the world */
    static void skin(VertexConsumer out, PoseStack.Pose pose, TextureAtlasSprite tex, double x0, double y0, double z0,
            double x1, double y1, double z1, int argb, int light, boolean glows, float[] shade) {
        double[] lo = {x0, y0, z0};
        double[] hi = {x1, y1, z1};
        for (net.minecraft.core.Direction d : net.minecraft.core.Direction.values()) {
            int n = d.getAxis().ordinal();
            int u = n == 0 ? 2 : 0;
            int v = n == 1 ? 2 : 1;
            double at = d.getAxisDirection() == net.minecraft.core.Direction.AxisDirection.POSITIVE ? hi[n] : lo[n];
            float s = glows ? 0.75F + 0.25F * shade[d.ordinal()] : shade[d.ordinal()];
            int col = argb & 0xFF000000 | (int) ((argb >> 16 & 255) * s) << 16 | (int) ((argb >> 8 & 255) * s) << 8
                    | (int) ((argb & 255) * s);
            // round the face so that its front is outside
            boolean flip = d == net.minecraft.core.Direction.UP || d == net.minecraft.core.Direction.WEST
                    || d == net.minecraft.core.Direction.SOUTH;
            double[][] c = {{lo[u], hi[v]}, {lo[u], lo[v]}, {hi[u], lo[v]}, {hi[u], hi[v]}};
            double bu = Math.floor(lo[u] + 1e-4);
            double bv = Math.floor(lo[v] + 1e-4);
            for (int k = 0; k < 4; k++) {
                double[] q = c[flip ? k : 3 - k];
                double[] p = new double[3];
                p[n] = at;
                p[u] = q[0];
                p[v] = q[1];
                float tu = (float) net.minecraft.util.Mth.clamp(q[0] - bu, 0, 1);
                float tv = (float) net.minecraft.util.Mth.clamp(q[1] - bv, 0, 1);
                out.addVertex(pose, (float) p[0], (float) p[1], (float) p[2]).setColor(col)
                        .setUv(tex.getU(tu), tex.getV(1 - tv)).setLight(light)
                        .setNormal(pose, d.getStepX(), d.getStepY(), d.getStepZ());
            }
        }
    }

    static TextureAtlasSprite sprite() {
        return Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS)
                .apply(TardisRB.id("block/wiring/strand"));
    }

    /**
     * Adds a box. {@code u} and {@code v} pick the 1 x 1 pixel of the strand texture that gives it its grain;
     * {@code glows} leaves the shading off.
     */
    static void box(VertexConsumer out, PoseStack.Pose pose, TextureAtlasSprite tex, double x0, double y0, double z0,
            double x1, double y1, double z1, int argb, int light, boolean glows, int grain) {
        float u0 = tex.getU((grain & 15) / 16F + 0.01F);
        float u1 = tex.getU((grain & 15) / 16F + 0.05F);
        float v0 = tex.getV((grain >> 4 & 15) / 16F + 0.01F);
        float v1 = tex.getV((grain >> 4 & 15) / 16F + 0.05F);
        float a = (float) x0;
        float b = (float) y0;
        float c = (float) z0;
        float d = (float) x1;
        float e = (float) y1;
        float f = (float) z1;
        float[][] q = {
            {a, b, f, a, b, c, d, b, c, d, b, f}, {a, e, c, a, e, f, d, e, f, d, e, c},
            {d, e, c, d, b, c, a, b, c, a, e, c}, {a, e, f, a, b, f, d, b, f, d, e, f},
            {a, e, c, a, b, c, a, b, f, a, e, f}, {d, e, f, d, b, f, d, b, c, d, e, c}};
        int[][] n = {{0, -1, 0}, {0, 1, 0}, {0, 0, -1}, {0, 0, 1}, {-1, 0, 0}, {1, 0, 0}};
        for (int i = 0; i < 6; i++) {
            float s = glows ? 0.75F + 0.25F * SHADE[i] : SHADE[i];
            int col = argb & 0xFF000000 | (int) ((argb >> 16 & 255) * s) << 16 | (int) ((argb >> 8 & 255) * s) << 8
                    | (int) ((argb & 255) * s);
            for (int k = 0; k < 4; k++) {
                out.addVertex(pose, q[i][k * 3], q[i][k * 3 + 1], q[i][k * 3 + 2]).setColor(col)
                        .setUv(k < 2 ? u0 : u1, k == 0 || k == 3 ? v0 : v1).setLight(light)
                        .setNormal(pose, n[i][0], n[i][1], n[i][2]);
            }
        }
    }
}
