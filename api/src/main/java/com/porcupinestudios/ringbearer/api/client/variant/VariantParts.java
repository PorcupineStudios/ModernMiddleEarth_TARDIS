package com.porcupinestudios.ringbearer.api.client.variant;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.vertex.PoseStack;
import com.porcupinestudios.ringbearer.api.RingBearerApi;
import com.porcupinestudios.ringbearer.api.variant.MobVariants;
import com.porcupinestudios.ringbearer.api.variant.VariantMark;
import com.porcupinestudios.ringbearer.api.variant.skin.BoxUv;
import com.porcupinestudios.ringbearer.api.variant.skin.PartSpec;
import com.porcupinestudios.ringbearer.api.variant.skin.SkinRecipe;
import com.porcupinestudios.ringbearer.api.variant.skin.UvFace;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;

/**
 * 3D parts a variant adds to a mob, built as real model boxes from the size of the head they sit on, so a rabbit's
 * handles are small and a troll's big. Each part kind is a builder registered by name; a recipe lists the kinds it
 * wants. The boxes get their own small texture, painted by the variant's recipe like the mob's skin, so they match it.
 */
public final class VariantParts {
    /** Builds boxes (in pixels, head space) for a part on a skull. */
    @FunctionalInterface
    public interface Builder {
        void build(PartSpec spec, Skull head, List<Box> out);
    }

    /** A box: position in pixels, whole-pixel size (so its texture lines up). */
    public record Box(float x, float y, float z, int w, int h, int d) {}

    /** A built set of parts: the model to render and its texture. */
    record Built(ModelPart model, ResourceLocation texture) {
        /** Draws them; {@code pose} is in the head's frame. */
        void draw(LivingEntity entity, PoseStack pose, MultiBufferSource buffers, int light) {
            model.render(pose, buffers.getBuffer(RenderType.entityCutoutNoCull(texture)), light,
                    LivingEntityRenderer.getOverlayCoords(entity, 0));
        }
    }

    private static final Map<String, Builder> BUILDERS = new ConcurrentHashMap<>();
    private static final Map<String, Built> CACHE = new HashMap<>();
    private static final String NONE = "";

    static {
        register("handles", VariantParts::handles);
    }

    private VariantParts() {}

    public static void register(String kind, Builder builder) {
        BUILDERS.put(kind, builder);
    }

    static void clear() {
        CACHE.values().forEach(b -> {
            if (b != null) {
                Minecraft.getInstance().getTextureManager().release(b.texture());
            }
        });
        CACHE.clear();
    }

    /** The parts of a mob's variant on a head of this size; null if it isn't a variant or the variant has none. */
    static Built of(LivingEntity entity, Skull head) {
        VariantMark mark = MobVariants.get(entity);
        return mark.isNone() ? null
                : VariantSkins.recipe(mark.variant()).map(r -> get(mark.variant(), r, head)).orElse(null);
    }

    /** The parts for this variant on a head of this size, built on first use; null if the recipe has none. */
    static Built get(ResourceLocation variant, SkinRecipe recipe, Skull head) {
        if (recipe.parts().isEmpty()) {
            return null;
        }
        String key = variant + head.key();
        if (CACHE.containsKey(key)) {
            return CACHE.get(key);
        }
        Built built = build(variant, recipe, head, Integer.toHexString(key.hashCode()));
        CACHE.put(key, built);
        return built;
    }

    private static Built build(ResourceLocation variant, SkinRecipe recipe, Skull head, String name) {
        List<Box> boxes = new ArrayList<>();
        for (PartSpec spec : recipe.parts()) {
            Builder b = BUILDERS.get(spec.kind());
            if (b == null) {
                RingBearerApi.LOG.warn("[variant_skins] {}: unknown part kind {}", variant, spec.kind());
                continue;
            }
            b.build(spec, head, boxes);
        }
        if (boxes.isEmpty()) {
            return null;
        }
        // shelf-pack each box's unfolded texture block into a 64-wide atlas
        int atlasW = 64;
        int x = 0;
        int y = 0;
        int row = 0;
        int[][] uv = new int[boxes.size()][];
        for (int i = 0; i < boxes.size(); i++) {
            Box b = boxes.get(i);
            int bw = 2 * (b.w() + b.d());
            int bh = b.d() + b.h();
            if (x + bw > atlasW) {
                x = 0;
                y += row;
                row = 0;
            }
            uv[i] = new int[] {x, y};
            x += bw;
            row = Math.max(row, bh);
        }
        int atlasH = Integer.highestOneBit(Math.max(1, y + row) - 1) << 1;
        atlasH = Math.max(16, atlasH);
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();
        List<UvFace> faces = new ArrayList<>();
        CubeListBuilder cubes = CubeListBuilder.create();
        for (int i = 0; i < boxes.size(); i++) {
            Box b = boxes.get(i);
            cubes.texOffs(uv[i][0], uv[i][1]).addBox(b.x(), b.y(), b.z(), b.w(), b.h(), b.d());
            faces.addAll(BoxUv.faces(uv[i][0], uv[i][1], b.w(), b.h(), b.d(), false));
        }
        root.addOrReplaceChild("parts", cubes, PartPose.ZERO);
        ModelPart model = LayerDefinition.create(mesh, atlasW, atlasH).bakeRoot();

        int[] src = new int[atlasW * atlasH];
        for (UvFace f : faces) {
            for (int py = f.y0(); py < f.y1(); py++) {
                for (int px = f.x0(); px < f.x1(); px++) {
                    src[py * atlasW + px] = 0xFFA8AFB5; // plain steel; the recipe does the rest
                }
            }
        }
        int[] painted = recipe.paint(atlasW, atlasH, src, faces, name.hashCode());
        NativeImage img = new NativeImage(atlasW, atlasH, false);
        for (int py = 0; py < atlasH; py++) {
            for (int px = 0; px < atlasW; px++) {
                img.setPixelRGBA(px, py, VariantSkins.abgrToArgb(painted[py * atlasW + px]));
            }
        }
        ResourceLocation tex = RingBearerApi.id("variant_parts/" + variant.getNamespace() + "/" + variant.getPath()
                + "/" + name);
        Minecraft.getInstance().getTextureManager().register(tex, new DynamicTexture(img));
        return new Built(model, tex);
    }

    /**
     * Cyber ear handles: a disc on each side of the head, a post rising from it past the crown and a short bar
     * turning in over the top. {@code size} sets the disc (fraction of head height), {@code reach} how far above the
     * crown the handles rise. They stand halfway along the head, or as near to that as horns, antlers and ears allow.
     */
    private static void handles(PartSpec spec, Skull skull, List<Box> out) {
        float[] h = skull.box();
        float height = h[4] - h[1];
        int t = Math.max(1, Math.round(height / 8));
        int ear = Math.max(2, Math.round(height * spec.size()));
        float earY = h[1] + height * 0.45f - ear / 2f;
        float midZ = (h[2] + h[5]) / 2;
        int rise = Math.max(1, Math.round(height * spec.reach()));
        float top = h[1] - rise;
        int post = Math.max(1, Math.round(earY - top));
        int hook = Math.max(2, Math.round((h[3] - h[0]) * 0.22f));
        int room = Math.max(0, (int) ((h[5] - h[2] - ear) / 2));
        List<Box> best = List.of();
        int crowding = Integer.MAX_VALUE;
        for (int i = 0; i <= 2 * room && crowding > 0; i++) { // the middle, a pixel back, a pixel forward, two back...
            float z = midZ + (i % 2 == 1 ? (i + 1) / 2 : -i / 2);
            List<Box> boxes = handlesAt(h, z, t, ear, earY, top, post, hook);
            int hits = boxes.stream().mapToInt(skull::crowding).sum();
            if (hits < crowding) {
                crowding = hits;
                best = boxes;
            }
        }
        out.addAll(best);
    }

    private static List<Box> handlesAt(float[] h, float midZ, int t, int ear, float earY, float top, int post,
                                       int hook) {
        List<Box> out = new ArrayList<>();
        for (int s = -1; s <= 1; s += 2) {
            float side = s < 0 ? h[0] - t : h[3];
            out.add(new Box(side, earY, midZ - ear / 2f, t, ear, ear));
            out.add(new Box(side, top, midZ - t / 2f, t, post, t));
            float hx = s < 0 ? h[0] - t : h[3] + t - hook;
            out.add(new Box(hx, top - t, midZ - t / 2f, hook, t, t));
        }
        return out;
    }
}
