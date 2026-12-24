package com.porcupinestudios.ringbearer.api.client.variant;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.mojang.serialization.Codec;
import com.mojang.serialization.JsonOps;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.porcupinestudios.ringbearer.api.RingBearerApi;
import com.porcupinestudios.ringbearer.api.variant.skin.Masks;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;

/**
 * Masks labelled by hand, for mobs whose head or face can't be found automatically, or is found wrong:
 * {@code assets/<ns>/ringbearer/variant_masks/*.json}, one file a mob. They serve every variant: a mob without a file is
 * masked automatically, and one with a file only for what the file leaves out. A mod labels its own mobs, or another's,
 * without code; a resource pack can replace a file.
 */
public final class VariantMasks extends SimpleJsonResourceReloadListener {
    static final VariantMasks INSTANCE = new VariantMasks();

    /**
     * The head as a 3D part. A part's path starts under the model's root, or at a {@code ModelPart} field of a model
     * that doesn't show its root, and goes down through child parts: {@code "headParts/head"}. On a rig it is a bone, on
     * a {@link VariantBody} whatever it names its parts.
     *
     * @param part the part 3D pieces hang on and an automatic face is painted on
     * @param with other parts of the face beside it, under the same parent (a horse's muzzle)
     * @param box  the skull in the part's own frame, in pixels {minX, minY, minZ, maxX, maxY, maxZ}, where the
     *             part's boxes say it wrong (a llama's take in its neck)
     */
    public record Head(String part, List<String> with, Optional<List<Float>> box) {
        static final Codec<Head> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.STRING.fieldOf("part").forGetter(Head::part),
                Codec.STRING.listOf().optionalFieldOf("with", List.of()).forGetter(Head::with),
                Codec.FLOAT.listOf(6, 6).optionalFieldOf("box").forGetter(Head::box))
                .apply(i, Head::new));

        /** The labelled skull, or {@code found} if there is none. */
        public float[] boxOr(float[] found) {
            if (box.isEmpty()) {
                return found;
            }
            float[] out = new float[6];
            for (int i = 0; i < 6; i++) {
                out[i] = box.get().get(i);
            }
            return out;
        }
    }

    /**
     * @param mobs        what it is for: model class names (subclasses too), names a {@link VariantBody} gives its
     *                    bodies, renderer class names (other model systems), or textures
     *                    ({@code "ns:textures/entity/x.png"}, which come first)
     * @param textureSize the texture's size the regions are measured on; a pack's bigger one is scaled to
     * @param masks       regions by name ({@link Masks})
     */
    private record Label(List<String> mobs, Optional<Head> head, List<Integer> textureSize,
                         Map<String, List<Masks.Rect>> masks) {
        static final Codec<Label> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.STRING.listOf().fieldOf("for").forGetter(Label::mobs),
                Head.CODEC.optionalFieldOf("head").forGetter(Label::head),
                Codec.INT.listOf(2, 2).optionalFieldOf("texture_size", List.of(64, 64)).forGetter(Label::textureSize),
                Masks.CODEC.optionalFieldOf("masks", Map.of()).forGetter(Label::masks))
                .apply(i, Label::new));
    }

    private final Map<String, Label> labels = new HashMap<>();

    private VariantMasks() {
        super(new Gson(), "ringbearer/variant_masks");
    }

    @Override
    protected void apply(Map<ResourceLocation, JsonElement> files, ResourceManager manager, ProfilerFiller profiler) {
        labels.clear();
        files.forEach((id, json) -> Label.CODEC.parse(JsonOps.INSTANCE, json)
                .ifSuccess(l -> l.mobs().forEach(m -> labels.put(m, l)))
                .ifError(e -> RingBearerApi.LOG.error("[variant_masks] {}: {}", id, e.message())));
        ModelHeads.clear();
        RingBearerApi.LOG.info("[variant_masks] loaded {} hand-made labels", files.size());
    }

    private Optional<Label> label(Object model, ResourceLocation texture) {
        Label found = texture == null ? null : labels.get(texture.toString());
        if (found == null && model instanceof Class<?> type) {
            for (Class<?> c = type; c != null && found == null; c = c.getSuperclass()) {
                found = labels.get(c.getName());
            }
        } else if (found == null) {
            found = labels.get(model.toString());
        }
        return Optional.ofNullable(found);
    }

    /**
     * The labelled head of a body, by its model (a class, or the name of its shape) or its texture; empty when it is to
     * be found automatically.
     */
    public static Optional<Head> head(Object model, ResourceLocation texture) {
        return INSTANCE.label(model, texture).flatMap(Label::head);
    }

    /** A body's regions on its texture, at the texture's real size; {@link Masks#AUTO} without a label. */
    static Masks masks(Object model, ResourceLocation texture, int width, int height) {
        return INSTANCE.label(model, texture).map(l -> new Masks(l.masks())
                .scaled(width / (float) l.textureSize().get(0), height / (float) l.textureSize().get(1)))
                .orElse(Masks.AUTO);
    }

    /** Whether its eyes are labelled, so it gets a face even where no head is known. */
    static boolean hasEyes(Object model, ResourceLocation texture) {
        return INSTANCE.label(model, texture).filter(l -> l.masks().containsKey(Masks.EYES)).isPresent();
    }
}
