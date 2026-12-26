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

    private Boxes() {}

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
