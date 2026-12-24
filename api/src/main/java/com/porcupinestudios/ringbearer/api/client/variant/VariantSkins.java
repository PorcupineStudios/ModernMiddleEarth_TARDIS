package com.porcupinestudios.ringbearer.api.client.variant;

import com.google.gson.JsonElement;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.serialization.JsonOps;
import com.porcupinestudios.ringbearer.api.RingBearerApi;
import com.porcupinestudios.ringbearer.api.mixin.client.HttpTextureAccessor;
import com.porcupinestudios.ringbearer.api.variant.MobVariants;
import com.porcupinestudios.ringbearer.api.variant.VariantMark;
import com.porcupinestudios.ringbearer.api.variant.skin.SkinRecipe;
import com.porcupinestudios.ringbearer.api.variant.skin.UvFace;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Consumer;
import java.util.stream.Collectors;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.Model;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.renderer.texture.MissingTextureAtlasSprite;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraft.world.entity.LivingEntity;
import org.lwjgl.opengl.GL11;

/**
 * Variant skins made at runtime: for a marked mob, its renderer's texture is swapped for one painted from that texture
 * by the variant's {@link SkinRecipe}, over the faces read from the mob's own model. Each (variant, texture, model
 * class) is painted once, the first time it is drawn, and kept until resources reload. Recipes are loaded from
 * {@code assets/<ns>/ringbearer/variant_skins/<variant>.json}.
 */
public final class VariantSkins extends SimpleJsonResourceReloadListener {
    static final VariantSkins INSTANCE = new VariantSkins();
    /** The biggest texture read back from the graphics card, in pixels a side: anything above isn't a mob's skin. */
    private static final int MAX_READ = 2048;

    private record Key(ResourceLocation variant, ResourceLocation texture, Object model) {
        Key source() {
            return new Key(variant, texture, null);
        }
    }

    private record Painted(ResourceLocation skin, Set<List<Integer>> faces) {}

    private record Pixels(int width, int height, int[] argb) {}

    private final Map<ResourceLocation, SkinRecipe> recipes = new HashMap<>();
    private final Map<Key, ResourceLocation> skins = new HashMap<>();
    /** Painted skins by what they were painted from (their key without the model), with the faces each one covers. */
    private final Map<Key, List<Painted>> painted = new HashMap<>();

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
            painted.values().forEach(all -> all.forEach(p -> mc.getTextureManager().release(p.skin())));
            painted.clear();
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
        if (MobVariants.get(entity).isNone()) {
            return original;
        }
        List<ModelPart> head = model instanceof EntityModel<?> em
                ? ModelHeads.find(em).map(ModelHeads.Head::faces).orElse(List.of()) : List.of();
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
        return skinFor(entity, original, modelKey, draw, head.map(List::of).orElse(List.of()));
    }

    private static ResourceLocation skinFor(LivingEntity entity, ResourceLocation original, Object modelKey,
                                            Consumer<VertexConsumer> draw, List<ModelPart> head) {
        VariantMark mark = MobVariants.get(entity);
        SkinRecipe recipe = mark.isNone() ? null : INSTANCE.recipes.get(mark.variant());
        if (recipe == null || isPainted(original)) {
            return original;
        }
        if (recipe.givesFace() && (!head.isEmpty() || VariantMasks.hasEyes(modelKey, original))) {
            VariantBuffers.gaveFace(entity);
        }
        Key key = new Key(mark.variant(), original, modelKey);
        ResourceLocation skin = INSTANCE.skins.get(key);
        return skin != null ? skin
                : INSTANCE.paint(key, recipe, (w, h) -> ModelCapture.faces(draw, head, w, h)).orElse(original);
    }

    /** Whether this is a texture made here, for a mob or its 3D parts. */
    static boolean isPainted(ResourceLocation texture) {
        return texture.getNamespace().equals(RingBearerApi.MOD_ID) && texture.getPath().startsWith("variant_");
    }

    /** The skin painted by {@link #paintRead}, if it has been. */
    static Optional<ResourceLocation> readSkin(LivingEntity entity, ResourceLocation original, Object shape) {
        return Optional.ofNullable(INSTANCE.skins.get(new Key(MobVariants.get(entity).variant(), original, shape)));
    }

    /** Paints a texture over faces read from what a renderer drew ({@link VariantBuffers}). */
    static void paintRead(LivingEntity entity, ResourceLocation original, Object shape, ModelCapture faces) {
        ResourceLocation variant = MobVariants.get(entity).variant();
        recipe(variant).ifPresent(r -> INSTANCE.paint(new Key(variant, original, shape), r, faces::faces));
    }

    @FunctionalInterface
    private interface Faces {
        List<UvFace> on(int width, int height);
    }

    /** Paints and keeps a skin; empty when its texture hasn't been downloaded yet, to be asked for again. */
    private Optional<ResourceLocation> paint(Key key, SkinRecipe recipe, Faces model) {
        ResourceLocation skin = key.texture();
        try {
            if (Minecraft.getInstance().getTextureManager().getTexture(key.texture(), null)
                    instanceof HttpTextureAccessor http && !http.ringbearer$uploaded()) {
                return Optional.empty();
            }
            Pixels src = pixels(key.texture());
            if (src != null) {
                List<UvFace> faces = model.on(src.width(), src.height());
                if (faces.isEmpty()) {
                    return Optional.empty(); // drew nothing this time (hidden, or not set up yet)
                }
                skin = paint(key, recipe, src, faces);
            }
        } catch (Exception e) {
            RingBearerApi.LOG.warn("[variant_skins] could not paint {} for {}", key.texture(), key.variant(), e);
        }
        skins.put(key, skin);
        return Optional.of(skin);
    }

    private ResourceLocation paint(Key key, SkinRecipe recipe, Pixels src, List<UvFace> faces) {
        Set<List<Integer>> rects = faces.stream().map(f -> List.of(f.x0(), f.y0(), f.x1(), f.y1()))
                .collect(Collectors.toSet());
        List<Painted> same = painted.computeIfAbsent(key.source(), k -> new ArrayList<>());
        for (Painted p : same) {
            if (p.faces().containsAll(rects)) { // a layer drawing part of the body again (a shulker's head)
                return p.skin();
            }
        }
        int w = src.width();
        int h = src.height();
        int[] argb = recipe.paint(w, h, src.argb(), faces, key.texture().hashCode() * 31L + key.variant().hashCode(),
                VariantMasks.masks(key.model(), key.texture(), w, h));
        NativeImage out = new NativeImage(w, h, false);
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                out.setPixelRGBA(x, y, abgrToArgb(argb[y * w + x])); // the swap is its own inverse
            }
        }
        ResourceLocation id = RingBearerApi.id("variant_skin/" + key.variant().getNamespace() + "/"
                + key.variant().getPath() + "/" + key.texture().getNamespace() + "/"
                + key.texture().getPath().replace(".png", "") + "/" + skins.size());
        Minecraft.getInstance().getTextureManager().register(id, new DynamicTexture(out));
        same.add(new Painted(id, rects));
        return id;
    }

    /** A texture's pixels: from its file, else (a downloaded player skin, one made at runtime) from the graphics card. */
    private static Pixels pixels(ResourceLocation texture) throws IOException {
        Minecraft mc = Minecraft.getInstance();
        Optional<Resource> file = mc.getResourceManager().getResource(texture);
        if (file.isPresent()) {
            try (InputStream in = file.get().open(); NativeImage image = NativeImage.read(in)) {
                return pixels(image);
            }
        }
        AbstractTexture loaded = mc.getTextureManager().getTexture(texture, null);
        if (loaded == null || loaded instanceof TextureAtlas || loaded == MissingTextureAtlasSprite.getTexture()) {
            return null;
        }
        RenderSystem.bindTexture(loaded.getId());
        int w = GlStateManager._getTexLevelParameter(GL11.GL_TEXTURE_2D, 0, GL11.GL_TEXTURE_WIDTH);
        int h = GlStateManager._getTexLevelParameter(GL11.GL_TEXTURE_2D, 0, GL11.GL_TEXTURE_HEIGHT);
        if (w <= 0 || h <= 0 || w > MAX_READ || h > MAX_READ) {
            return null;
        }
        try (NativeImage image = new NativeImage(w, h, false)) {
            image.downloadTexture(0, false);
            return pixels(image);
        }
    }

    private static Pixels pixels(NativeImage image) {
        int w = image.getWidth();
        int h = image.getHeight();
        int[] argb = new int[w * h];
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                argb[y * w + x] = abgrToArgb(image.getPixelRGBA(x, y));
            }
        }
        return new Pixels(w, h, argb);
    }

    static int abgrToArgb(int c) {
        return (c & 0xFF00FF00) | (c & 0xFF) << 16 | (c >> 16 & 0xFF);
    }
}
