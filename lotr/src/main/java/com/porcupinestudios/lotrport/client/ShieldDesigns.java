package com.porcupinestudios.lotrport.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.porcupinestudios.lotrport.LotrPort;
import com.porcupinestudios.lotrport.content.LotrComponents;
import com.porcupinestudios.lotrport.progress.ShieldNet;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

/**
 * LOTR's shields drawn in 1.21.1: a shield texture (64x32 from LOTR's jar: the front on the left half, the back on
 * the right) as a flat plate one texel deep with its edges filled in, the way LOTRRenderShield drew it. Used on
 * players' backs ({@link ShieldLayer}) and for a real shield with a design stamped on it (in place of vanilla's
 * banner shield, through {@code mixin/ShieldItemMixin}). Also remembers which shield each player wears.
 */
public final class ShieldDesigns {
    /** LOTR's shield sprite is 32 texels square (each half of the 64x32 texture). */
    private static final int TEXELS = 32;
    /** Players' worn shields by entity id, from the server. */
    private static final Map<Integer, String> WORN = new HashMap<>();
    /** Players' worn capes by entity id, from the server. */
    private static final Map<Integer, String> CAPES = new HashMap<>();

    private ShieldDesigns() {}

    public static void init() {
        ShieldNet.wornHandler = w -> {
            put(WORN, w.entity(), w.shield());
            put(CAPES, w.entity(), w.cape());
        };
    }

    private static void put(Map<Integer, String> map, int entity, String id) {
        if (id.isEmpty()) {
            map.remove(entity);
        } else {
            map.put(entity, id);
        }
    }

    /**
     * The LOTR cape texture a player wears, if any: LOTR's capes are 64x32 in the same layout as vanilla's, so they
     * are drawn as the player's vanilla cape (through {@code mixin/PlayerSkinMixin}).
     */
    public static ResourceLocation capeTexture(int entityId) {
        String cape = CAPES.get(entityId);
        return cape == null ? null : capeTexture(cape);
    }

    public static ResourceLocation capeTexture(String id) {
        return LotrPort.id("textures/entity/cape/" + id + ".png");
    }

    public static Optional<String> worn(int entityId) {
        return Optional.ofNullable(WORN.get(entityId));
    }

    /** The texture for a shield id ({@code shields.json}). */
    public static ResourceLocation texture(String id) {
        return LotrPort.id("textures/entity/shield/" + id + ".png");
    }

    /**
     * A real shield with a stamped design, in the pose vanilla's shield renderer gets (after its own
     * {@code scale(1, -1, -1)}): the design covers the plate, the front facing where the banner would. False if the
     * stack has no design, so vanilla draws it.
     */
    public static boolean renderItem(ItemStack stack, PoseStack pose, MultiBufferSource buffers, int light,
            int overlay) {
        String design = stack.get(LotrComponents.SHIELD_DESIGN.get());
        if (design == null || design.isEmpty()) {
            return false;
        }
        pose.pushPose();
        pose.scale(1f, -1f, -1f);
        // vanilla's plate is 12 x 22 texels from z = -2 to -1; LOTR's 32-texel sprite has margins round its art
        float size = 1.5f;
        pose.translate(-size / 2, -size / 2, -2f / 16f);
        pose.scale(size, size, 1f);
        RenderType type = RenderType.entityCutoutNoCull(texture(design));
        VertexConsumer vc = ItemRenderer.getFoilBufferDirect(buffers, type, true, stack.hasFoil());
        draw(pose.last(), vc, 1f / 16f, light, overlay);
        pose.popPose();
        return true;
    }

    /**
     * A shield on a player's back, in the body's pose: centred, from 0.3 above the shoulders down past the hips, as
     * LOTR placed it (1.5 blocks square, its art about half that), standing off the back by {@code offset}.
     */
    public static void renderOnBack(String id, PoseStack pose, MultiBufferSource buffers, int light, int overlay,
            float offset) {
        pose.pushPose();
        pose.translate(0f, -0.3f, offset);
        pose.mulPose(Axis.YP.rotationDegrees(180f)); // the front faces out from the back
        pose.translate(-0.75f, 0f, 0f);
        pose.scale(1.5f, 1.5f, 1f);
        draw(pose.last(), buffers.getBuffer(RenderType.entityCutoutNoCull(texture(id))), 1f / 24f, light, overlay);
        pose.popPose();
    }

    /**
     * The plate in a unit square (x right, y down), front face at z = 0 looking towards -z (the texture's left half),
     * back face at z = {@code depth} (the right half, mirrored so it reads right from behind), and one strip per
     * texel column and row on the edges, coloured by that column or row of the front.
     */
    static void draw(PoseStack.Pose pose, VertexConsumer vc, float depth, int light, int overlay) {
        // front: normal -z
        quad(pose, vc, light, overlay, 0, 0, -1,
                0, 0, 0, 0f, 0f,
                0, 1, 0, 0f, 1f,
                1, 1, 0, 0.5f, 1f,
                1, 0, 0, 0.5f, 0f);
        // back: normal +z, seen from behind its right is -x
        quad(pose, vc, light, overlay, 0, 0, 1,
                1, 0, depth, 0.5f, 0f,
                1, 1, depth, 0.5f, 1f,
                0, 1, depth, 1f, 1f,
                0, 0, depth, 1f, 0f);
        for (int k = 0; k < TEXELS; k++) {
            float x0 = (float) k / TEXELS;
            float x1 = (float) (k + 1) / TEXELS;
            float u = (k + 0.5f) / TEXELS * 0.5f;
            // left-facing side of column k, at its left edge
            quad(pose, vc, light, overlay, -1, 0, 0,
                    x0, 0, depth, u, 0f,
                    x0, 1, depth, u, 1f,
                    x0, 1, 0, u, 1f,
                    x0, 0, 0, u, 0f);
            // right-facing side, at its right edge
            quad(pose, vc, light, overlay, 1, 0, 0,
                    x1, 0, 0, u, 0f,
                    x1, 1, 0, u, 1f,
                    x1, 1, depth, u, 1f,
                    x1, 0, depth, u, 0f);
            float y0 = x0;
            float y1 = x1;
            float v = (k + 0.5f) / TEXELS;
            // up-facing side of row k (y down, so up is -y), at its top edge
            quad(pose, vc, light, overlay, 0, -1, 0,
                    0, y0, depth, 0f, v,
                    0, y0, 0, 0f, v,
                    1, y0, 0, 0.5f, v,
                    1, y0, depth, 0.5f, v);
            // down-facing side, at its bottom edge
            quad(pose, vc, light, overlay, 0, 1, 0,
                    0, y1, 0, 0f, v,
                    0, y1, depth, 0f, v,
                    1, y1, depth, 0.5f, v,
                    1, y1, 0, 0.5f, v);
        }
    }

    private static void quad(PoseStack.Pose pose, VertexConsumer vc, int light, int overlay, float nx, float ny,
            float nz, float... v) {
        for (int i = 0; i < 4; i++) {
            int o = i * 5;
            vc.addVertex(pose, v[o], v[o + 1], v[o + 2]).setColor(-1).setUv(v[o + 3], v[o + 4])
                    .setOverlay(overlay).setLight(light).setNormal(pose, nx, ny, nz);
        }
    }
}
