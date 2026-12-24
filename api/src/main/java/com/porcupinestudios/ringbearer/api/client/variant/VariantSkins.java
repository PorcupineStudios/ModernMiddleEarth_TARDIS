package com.porcupinestudios.ringbearer.api.client.variant;

import com.google.gson.JsonElement;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.serialization.JsonOps;
import com.porcupinestudios.ringbearer.api.RingBearerApi;
import com.porcupinestudios.ringbearer.api.variant.MobVariants;
import com.porcupinestudios.ringbearer.api.variant.VariantMark;
import com.porcupinestudios.ringbearer.api.variant.skin.SkinRecipe;
import com.porcupinestudios.ringbearer.api.variant.skin.UvFace;
import java.io.InputStream;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.Model;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraft.world.entity.LivingEntity;

/**
 * Variant skins made at runtime: for a marked mob, its renderer's texture is swapped for one painted from that texture
 * by the variant's {@link SkinRecipe}, over the faces read from the mob's own model. Each (variant, texture, model
 * class) is painted once, the first time it is drawn, and kept until resources reload. Recipes are loaded from
 * {@code assets/<ns>/ringbearer/variant_skins/<variant>.json}.
 */
public final class VariantSkins extends SimpleJsonResourceReloadListener {
    static final VariantSkins INSTANCE = new VariantSkins();

    private record Key(ResourceLocation variant, ResourceLocation texture, Object model) {}

    private final Map<ResourceLocation, SkinRecipe> recipes = new HashMap<>();
    private final Map<Key, ResourceLocation> skins = new HashMap<>();

    private VariantSkins() {
        super(new com.google.gson.Gson(), "ringbearer/variant_skins");
    }

    @Override
    protected void apply(Map<ResourceLocation, JsonElement> files, ResourceManager manager, ProfilerFiller profiler) {
        recipes.clear();
        files.forEach((id, json) -> SkinRecipe.CODEC.parse(JsonOps.INSTANCE, json)
                .ifSuccess(r -> recipes.put(id, r))
                .ifError(e -> RingBearerApi.LOG.error("[variant_skins] {}: {}", id, e.message())));
        Minecraft mc = Minecraft.getInstance();
        mc.execute(() -> {
            skins.values().forEach(skin -> {
                if (skin.getNamespace().equals(RingBearerApi.MOD_ID)) {
                    mc.getTextureManager().release(skin);
                }
            });
            skins.clear();
            VariantParts.clear();
        });
        RingBearerApi.LOG.info("[variant_skins] loaded {} recipes", recipes.size());
    }

    static Optional<SkinRecipe> recipe(ResourceLocation variant) {
        return Optional.ofNullable(INSTANCE.recipes.get(variant));
    }

    /**
     * The texture to draw {@code entity} with through {@code model} (its body, a layer such as a villager's
     * clothes or a sheep's wool, or its armour): the variant skin, or {@code original} if it has none.
     */
    public static ResourceLocation skinFor(Model model, LivingEntity entity, ResourceLocation original) {
        Optional<ModelPart> head = model instanceof EntityModel<?> em
                ? ModelHeads.find(em).map(ModelHeads.Head::part) : Optional.empty();
        // one class can draw many bodies: a troll's shirt and trousers share a texture, but not their boxes
        Object shape = model instanceof VariantBody body ? body.variantShape() : model.getClass();
        return skinFor(entity, original, shape,
                vc -> model.renderToBuffer(new PoseStack(), vc, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, -1),
                head);
    }

    /**
     * For renderers that don't draw through a {@link Model} (procedural rigs, other model systems): the variant skin
     * of {@code original}, with the faces read by calling {@code draw}, which must draw the whole body into the given
     * consumer as it would to the screen. {@code modelKey} names the body's shape (the same key, the same faces);
     * {@code head}, if known, gets the face.
     */
    public static ResourceLocation skinFor(LivingEntity entity, ResourceLocation original, Object modelKey,
                                           Consumer<VertexConsumer> draw, Optional<ModelPart> head) {
        VariantMark mark = MobVariants.get(entity);
        if (mark.isNone()) {
            return original;
        }
        SkinRecipe recipe = INSTANCE.recipes.get(mark.variant());
        if (recipe == null) {
            return original;
        }
        Key key = new Key(mark.variant(), original, modelKey);
        ResourceLocation skin = INSTANCE.skins.get(key);
        if (skin == null) {
            skin = INSTANCE.paint(key, draw, head, recipe);
            INSTANCE.skins.put(key, skin);
        }
        return skin;
    }

    private ResourceLocation paint(Key key, Consumer<VertexConsumer> draw, Optional<ModelPart> head,
                                   SkinRecipe recipe) {
        Minecraft mc = Minecraft.getInstance();
        Optional<Resource> resource = mc.getResourceManager().getResource(key.texture());
        if (resource.isEmpty()) {
            RingBearerApi.LOG.warn("[variant_skins] {} has no texture file to paint {} from", key.texture(),
                    key.variant());
            return key.texture();
        }
        try (InputStream in = resource.get().open(); NativeImage src = NativeImage.read(in)) {
            int w = src.getWidth();
            int h = src.getHeight();
            int[] argb = new int[w * h];
            for (int y = 0; y < h; y++) {
                for (int x = 0; x < w; x++) {
                    argb[y * w + x] = abgrToArgb(src.getPixelRGBA(x, y));
                }
            }
            List<UvFace> faces = ModelCapture.faces(draw, head, w, h);
            int[] painted = recipe.paint(w, h, argb, faces, key.texture().hashCode() * 31L + key.variant().hashCode());
            NativeImage out = new NativeImage(w, h, false);
            for (int y = 0; y < h; y++) {
                for (int x = 0; x < w; x++) {
                    out.setPixelRGBA(x, y, abgrToArgb(painted[y * w + x])); // the swap is its own inverse
                }
            }
            ResourceLocation id = RingBearerApi.id("variant_skin/" + key.variant().getNamespace() + "/"
                    + key.variant().getPath() + "/" + key.texture().getNamespace() + "/"
                    + key.texture().getPath().replace(".png", "") + "/"
                    + skins.size());
            mc.getTextureManager().register(id, new DynamicTexture(out));
            return id;
        } catch (Exception e) {
            RingBearerApi.LOG.warn("[variant_skins] could not paint {} for {}", key.texture(), key.variant(), e);
            return key.texture();
        }
    }

    static int abgrToArgb(int c) {
        return (c & 0xFF00FF00) | (c & 0xFF) << 16 | (c >> 16 & 0xFF);
    }
}
