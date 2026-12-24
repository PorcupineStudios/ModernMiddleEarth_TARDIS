package com.porcupinestudios.ringbearer.api.client.variant;

import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.porcupinestudios.ringbearer.api.mixin.client.CompositeRenderTypeAccessor;
import com.porcupinestudios.ringbearer.api.mixin.client.CompositeStateAccessor;
import com.porcupinestudios.ringbearer.api.mixin.client.RenderStateNameAccessor;
import com.porcupinestudios.ringbearer.api.mixin.client.TextureStateInvoker;
import com.porcupinestudios.ringbearer.api.variant.MobVariants;
import it.unimi.dsi.fastutil.objects.Object2ObjectSortedMaps;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.function.Function;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * What a marked mob draws into, so that everything about it follows its variant whatever draws it: a layer that picks
 * its own render type (a slime's jelly, a horse's markings, a saddle) or another model system altogether (GeckoLib). A
 * texture nobody painted yet is drawn as it is once, while its faces are read from the vertices going by, and painted
 * from the next frame on. The face isn't known this way: that needs a model ({@link ModelHeads}) or a renderer calling
 * {@link VariantSkins#skinFor}. A glow (a spider's eyes) isn't drawn on a body whose variant gave it a new face, since
 * it would light up the old eyes.
 */
public final class VariantBuffers extends MultiBufferSource.BufferSource {
    /** Entity render types that take a texture, by name: the ones a skin can be swapped in. */
    private static final Map<String, Function<ResourceLocation, RenderType>> SKINNED = Map.of(
            "entity_solid", RenderType::entitySolid,
            "entity_cutout", RenderType::entityCutout,
            "entity_cutout_no_cull", RenderType::entityCutoutNoCull,
            "entity_cutout_no_cull_z_offset", RenderType::entityCutoutNoCullZOffset,
            "entity_smooth_cutout", RenderType::entitySmoothCutout,
            "entity_translucent", RenderType::entityTranslucent,
            "entity_translucent_cull", RenderType::entityTranslucentCull,
            "item_entity_translucent_cull", RenderType::itemEntityTranslucentCull,
            "armor_cutout_no_cull", RenderType::armorCutoutNoCull);
    private static final List<String> GLOWS = List.of("eyes", "entity_translucent_emissive");
    /** The game only batches into the wrapped source; this one is never written to. */
    private static final ByteBufferBuilder UNUSED = new ByteBufferBuilder(256);
    private static VariantBuffers current;

    private record Reading(ResourceLocation texture, ModelCapture faces) {}

    private final LivingEntity entity;
    private final Object shape;
    private final MultiBufferSource out;
    private final Matrix4f pose;
    private final Matrix3f normal;
    private final List<Reading> readings = new ArrayList<>();
    private boolean newFace;

    private VariantBuffers(LivingEntity entity, Object shape, PoseStack pose, MultiBufferSource out) {
        super(UNUSED, Object2ObjectSortedMaps.emptyMap());
        this.entity = entity;
        this.shape = shape;
        this.out = out;
        this.pose = pose.last().pose().invert(new Matrix4f());
        this.normal = pose.last().normal().invert(new Matrix3f());
    }

    /** Runs {@code render} with the buffers this entity should draw into: its own if it is a variant with a skin. */
    public static void draw(Entity entity, Object renderer, PoseStack pose, MultiBufferSource buffers,
                            Consumer<MultiBufferSource> render) {
        if (!(entity instanceof LivingEntity living) || MobVariants.get(living).isNone()
                || VariantSkins.recipe(MobVariants.get(living).variant()).isEmpty()) {
            render.accept(buffers);
            return;
        }
        VariantBuffers mine = new VariantBuffers(living, renderer.getClass(), pose, buffers);
        VariantBuffers outer = current;
        current = mine;
        try {
            render.accept(mine);
        } finally {
            current = outer;
        }
        for (Reading r : mine.readings) {
            VariantSkins.paintRead(living, r.texture(), mine.shape, r.faces());
        }
    }

    /** The mob being drawn was given a painted face. */
    static void gaveFace(LivingEntity entity) {
        if (current != null && current.entity == entity) {
            current.newFace = true;
        }
    }

    @Override
    public VertexConsumer getBuffer(RenderType type) {
        String name = ((RenderStateNameAccessor) type).ringbearer$name();
        if (newFace && GLOWS.contains(name)) {
            return HeadProbe.NOTHING;
        }
        if (name.equals("eyes")) { // a model glowing with its own skin (GeckoLib) glows with the painted one
            return out.getBuffer(texture(type).flatMap(t -> VariantSkins.readSkin(entity, t, shape))
                    .map(RenderType::eyes).orElse(type));
        }
        Function<ResourceLocation, RenderType> skinned = SKINNED.get(name);
        Optional<ResourceLocation> texture = skinned == null ? Optional.empty() : texture(type);
        if (texture.isEmpty() || VariantSkins.isPainted(texture.get())) {
            return out.getBuffer(type);
        }
        Optional<ResourceLocation> skin = VariantSkins.readSkin(entity, texture.get(), shape);
        if (skin.isPresent()) {
            return out.getBuffer(skin.get().equals(texture.get()) ? type : skinned.apply(skin.get()));
        }
        ModelCapture faces = readings.stream().filter(r -> r.texture().equals(texture.get())).map(Reading::faces)
                .findFirst().orElseGet(() -> {
                    ModelCapture c = new ModelCapture();
                    readings.add(new Reading(texture.get(), c));
                    return c;
                });
        return new Tee(out.getBuffer(type), faces);
    }

    private static Optional<ResourceLocation> texture(RenderType type) {
        return type instanceof CompositeRenderTypeAccessor composite
                ? ((TextureStateInvoker) ((CompositeStateAccessor) (Object) composite.ringbearer$state())
                        .ringbearer$textureState()).ringbearer$texture()
                : Optional.empty();
    }

    @Override
    public void endLastBatch() {
        if (out instanceof BufferSource source) {
            source.endLastBatch();
        }
    }

    @Override
    public void endBatch() {
        if (out instanceof BufferSource source) {
            source.endBatch();
        }
    }

    @Override
    public void endBatch(RenderType type) {
        if (out instanceof BufferSource source) {
            source.endBatch(type);
        }
    }

    /** Draws, and shows the vertices to a {@link ModelCapture} as they lie in the mob's own frame (y down, as models). */
    private final class Tee implements VertexConsumer {
        private final VertexConsumer to;
        private final ModelCapture faces;

        Tee(VertexConsumer to, ModelCapture faces) {
            this.to = to;
            this.faces = faces;
        }

        @Override
        public VertexConsumer addVertex(float x, float y, float z) {
            to.addVertex(x, y, z);
            Vector3f p = pose.transformPosition(new Vector3f(x, y, z));
            faces.addVertex(p.x, -p.y, p.z);
            return this;
        }

        @Override
        public VertexConsumer setColor(int red, int green, int blue, int alpha) {
            to.setColor(red, green, blue, alpha);
            return this;
        }

        @Override
        public VertexConsumer setUv(float u, float v) {
            to.setUv(u, v);
            faces.setUv(u, v);
            return this;
        }

        @Override
        public VertexConsumer setUv1(int u, int v) {
            to.setUv1(u, v);
            return this;
        }

        @Override
        public VertexConsumer setUv2(int u, int v) {
            to.setUv2(u, v);
            return this;
        }

        @Override
        public VertexConsumer setNormal(float x, float y, float z) {
            to.setNormal(x, y, z);
            Vector3f n = normal.transform(new Vector3f(x, y, z));
            faces.setNormal(n.x, -n.y, n.z);
            return this;
        }
    }
}
