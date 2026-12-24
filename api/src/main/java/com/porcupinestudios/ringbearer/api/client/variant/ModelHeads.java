package com.porcupinestudios.ringbearer.api.client.variant;

import com.mojang.blaze3d.vertex.PoseStack;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.WeakHashMap;
import net.minecraft.client.model.AgeableListModel;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.HeadedModel;
import net.minecraft.client.model.HierarchicalModel;
import net.minecraft.client.model.geom.ModelPart;

/**
 * Finds the head of any entity model: what a {@link VariantBody} says, else a {@link VariantMasks} label, else
 * {@link HeadedModel#getHead()}, else a {@code ModelPart} field named {@code head} (NeoForge runs with Mojang's names,
 * so vanilla and most mods' models have one), else a part with one of {@link #NAMES} under a
 * {@link HierarchicalModel}'s root (a ghast is all body). Found once per model.
 */
final class ModelHeads {
    private static final ClassValue<Optional<Field>> HEAD_FIELD = new ClassValue<>() {
        @Override
        protected Optional<Field> computeValue(Class<?> type) {
            for (Class<?> c = type; c != null && c != Object.class; c = c.getSuperclass()) {
                for (Field f : c.getDeclaredFields()) {
                    if (f.getType() == ModelPart.class && f.getName().equals("head")
                            && !Modifier.isStatic(f.getModifiers())) {
                        try {
                            f.setAccessible(true);
                            return Optional.of(f);
                        } catch (RuntimeException e) {
                            return Optional.empty();
                        }
                    }
                }
            }
            return Optional.empty();
        }
    };
    /** Part names tried in order: a model without a head is all body (a ghast, a squid). */
    private static final List<String> NAMES = List.of("head", "skull", "body");
    private static final Field CHILDREN = fieldOfType(Map.class);
    private static final Field CUBES = fieldOfType(List.class);

    private static final Map<EntityModel<?>, Optional<Head>> FOUND = new WeakHashMap<>();
    private static final Map<ModelPart, Optional<Skull>> SKULLS = new WeakHashMap<>();

    /**
     * A model's head.
     *
     * @param faces the parts the face is painted on: the head, then what goes with it
     * @param part  the part 3D pieces hang on: the head, or the part inside it that holds the skull
     * @param chain the parts from the model's root down to {@code part}, which is last
     * @param host  the model, when it places its heads itself ({@link VariantBody}), else null
     * @param name  what the host calls the head, else null
     * @param skull the skull in {@code part}'s frame, with its horns and ears; null if it has none
     */
    record Head(List<ModelPart> faces, ModelPart part, List<ModelPart> chain, VariantBody host, String name, Skull skull) {
        /** Runs {@code draw} with {@code pose} in the head's frame, once per head. */
        void at(EntityModel<?> model, PoseStack pose, Runnable draw) {
            if (host != null) {
                host.atEach(name, pose, draw);
                return;
            }
            // these two draw their parts just as they stand; the others, and young animals, scale or move the head
            boolean plain = (model instanceof HierarchicalModel<?> || model instanceof AgeableListModel<?>)
                    && !model.young;
            if (!plain && HeadProbe.at(model, part, pose, draw)) {
                return;
            }
            pose.pushPose();
            for (ModelPart p : chain) {
                p.translateAndRotate(pose);
            }
            draw.run();
            pose.popPose();
        }
    }

    private ModelHeads() {}

    private static Field fieldOfType(Class<?> type) {
        for (Field f : ModelPart.class.getDeclaredFields()) {
            if (f.getType() == type && !Modifier.isStatic(f.getModifiers())) {
                f.setAccessible(true);
                return f;
            }
        }
        throw new IllegalStateException("ModelPart has no " + type.getSimpleName() + " field");
    }

    static void clear() {
        FOUND.clear();
        SKULLS.clear();
    }

    static Optional<Head> find(EntityModel<?> model) {
        if (model instanceof VariantBody host) { // one model, many bodies: ask every time
            var label = VariantMasks.head(host.variantShape(), null);
            String name = label.map(VariantMasks.Head::part).orElse("head");
            ModelPart part = host.variantPart(name);
            return part == null ? Optional.empty() : Optional.of(new Head(List.of(part), part, List.of(), host, name,
                    skull(part, label.map(l -> l.boxOr(null)).orElse(null))));
        }
        Optional<Head> head = FOUND.get(model);
        if (head == null) {
            head = search(model);
            FOUND.put(model, head);
        }
        return head;
    }

    private static Optional<Head> search(EntityModel<?> model) {
        Optional<VariantMasks.Head> label = VariantMasks.head(model.getClass(), null);
        if (label.isPresent()) {
            List<ModelPart> path = resolve(model, label.get().part());
            if (path != null) {
                List<ModelPart> faces = new ArrayList<>(List.of(path.get(path.size() - 1)));
                for (String with : label.get().with()) {
                    List<ModelPart> p = resolve(model, with);
                    if (p != null) {
                        faces.add(p.get(p.size() - 1));
                    }
                }
                return Optional.of(head(faces, path, label.get().boxOr(null)));
            }
        }
        ModelPart head = null;
        if (model instanceof HeadedModel headed) {
            head = headed.getHead();
        } else {
            Optional<Field> f = HEAD_FIELD.get(model.getClass());
            if (f.isPresent()) {
                try {
                    head = (ModelPart) f.get().get(model);
                } catch (IllegalAccessException ignored) {
                    // fall through to the hierarchy search
                }
            }
        }
        if (model instanceof HierarchicalModel<?> h) {
            List<ModelPart> path = new ArrayList<>();
            if (head != null && pathTo(h.root(), head, path)) {
                return Optional.of(head(List.of(head), path, null));
            }
            for (String name : NAMES) {
                path.clear();
                if (pathToNamed(h.root(), name, path)) {
                    return Optional.of(head(List.of(path.get(path.size() - 1)), path, null));
                }
            }
        }
        if (head == null) {
            head = searchFields(model, 0);
        }
        return Optional.ofNullable(head).map(p -> head(List.of(p), List.of(p), null));
    }

    /** With the skull found: the head's own boxes, or those of a part inside it when it has none (a wolf's) or only ears (a goat's). */
    private static Head head(List<ModelPart> faces, List<ModelPart> path, float[] box) {
        List<ModelPart> chain = new ArrayList<>(path);
        ModelPart part = chain.get(chain.size() - 1);
        if (box == null) {
            box = box(part);
            while (!children(part).isEmpty() && volume(part) > 4 * (box == null ? 0 : Skull.volume(box))) {
                part = children(part).values().stream().max(Comparator.comparingDouble(ModelHeads::volume)).get();
                chain.add(part);
                box = box(part);
            }
        }
        return new Head(List.copyOf(faces), part, List.copyOf(chain), null, null, box == null ? null : skull(part, box));
    }

    /** The biggest box on a part or below it. */
    private static double volume(ModelPart part) {
        float[] box = box(part);
        double own = box == null ? 0 : Skull.volume(box);
        return Math.max(own, children(part).values().stream().mapToDouble(ModelHeads::volume).max().orElse(0));
    }

    /** Follows a {@link VariantMasks.Head} path; null if the model has no such part. */
    private static List<ModelPart> resolve(EntityModel<?> model, String path) {
        List<ModelPart> out = new ArrayList<>();
        ModelPart at = model instanceof HierarchicalModel<?> h ? h.root() : null;
        if (at != null) {
            out.add(at);
        }
        for (String step : path.split("/")) {
            at = at == null ? field(model, step) : children(at).get(step);
            if (at == null) {
                return null;
            }
            out.add(at);
        }
        return out;
    }

    private static ModelPart field(EntityModel<?> model, String name) {
        for (Class<?> c = model.getClass(); c != null && c != Object.class; c = c.getSuperclass()) {
            try {
                Field f = c.getDeclaredField(name);
                f.setAccessible(true);
                return f.get(model) instanceof ModelPart part ? part : null;
            } catch (NoSuchFieldException ignored) {
                // maybe on its superclass
            } catch (RuntimeException | IllegalAccessException e) {
                return null;
            }
        }
        return null;
    }

    /**
     * Models built from data (LOTR's creature and mount models) keep their parts in a name map, or wrap another
     * model: look for a {@code "head"} entry in any {@code Map} field, and inside model fields, two levels deep.
     */
    private static ModelPart searchFields(Object model, int depth) {
        for (Class<?> c = model.getClass(); c != null && c != Object.class; c = c.getSuperclass()) {
            for (Field f : c.getDeclaredFields()) {
                if (Modifier.isStatic(f.getModifiers())) {
                    continue;
                }
                boolean map = Map.class.isAssignableFrom(f.getType());
                boolean nested = EntityModel.class.isAssignableFrom(f.getType());
                if (!map && !(nested && depth < 2)) {
                    continue;
                }
                try {
                    f.setAccessible(true);
                    Object value = f.get(model);
                    if (value instanceof Map<?, ?> m && m.get("head") instanceof ModelPart part) {
                        return part;
                    }
                    if (value instanceof EntityModel<?> inner) {
                        ModelPart part = searchFields(inner, depth + 1);
                        if (part != null) {
                            return part;
                        }
                    }
                } catch (RuntimeException | IllegalAccessException ignored) {
                    // a field we may not open: skip it
                }
            }
        }
        return null;
    }

    @SuppressWarnings("unchecked")
    private static Map<String, ModelPart> children(ModelPart part) {
        try {
            return (Map<String, ModelPart>) CHILDREN.get(part);
        } catch (IllegalAccessException e) {
            return Map.of();
        }
    }

    private static boolean pathTo(ModelPart from, ModelPart target, List<ModelPart> path) {
        path.add(from);
        if (from == target) {
            return true;
        }
        for (ModelPart child : children(from).values()) {
            if (pathTo(child, target, path)) {
                return true;
            }
        }
        path.remove(path.size() - 1);
        return false;
    }

    private static boolean pathToNamed(ModelPart from, String name, List<ModelPart> path) {
        path.add(from);
        for (Map.Entry<String, ModelPart> e : children(from).entrySet()) {
            if (e.getKey().equals(name)) {
                path.add(e.getValue());
                return true;
            }
            if (pathToNamed(e.getValue(), name, path)) {
                return true;
            }
        }
        path.remove(path.size() - 1);
        return false;
    }

    /** The biggest of a part's own boxes, in pixels {minX, minY, minZ, maxX, maxY, maxZ}; null if it has none. */
    private static float[] box(ModelPart part) {
        List<ModelPart.Cube> cubes = cubes(part);
        return cubes.isEmpty() ? null : Skull.biggest(cubes.stream()
                .map(c -> new float[] {c.minX, c.minY, c.minZ, c.maxX, c.maxY, c.maxZ}).toList());
    }

    @SuppressWarnings("unchecked")
    private static List<ModelPart.Cube> cubes(ModelPart part) {
        try {
            return (List<ModelPart.Cube>) CUBES.get(part);
        } catch (IllegalAccessException e) {
            return List.of();
        }
    }

    /** A part's skull ({@code labelled}, or its biggest box) and all else on it and below it, as it is posed now. */
    private static Skull skull(ModelPart part, float[] labelled) {
        return SKULLS.computeIfAbsent(part, p -> {
            float[] box = labelled != null ? labelled : box(p);
            if (box == null) {
                return Optional.empty();
            }
            Skull.Builder b = new Skull.Builder(box);
            bumps(p, new PoseStack(), b, labelled == null ? box : null);
            return Optional.of(b.build());
        }).orElse(null);
    }

    private static void bumps(ModelPart part, PoseStack pose, Skull.Builder out, float[] skull) {
        for (ModelPart.Cube c : cubes(part)) {
            boolean itself = skull != null && c.minX == skull[0] && c.minY == skull[1] && c.minZ == skull[2]
                    && c.maxX == skull[3] && c.maxY == skull[4] && c.maxZ == skull[5];
            if (!itself) {
                out.add(pose.last(), c.minX, c.minY, c.minZ, c.maxX, c.maxY, c.maxZ);
            }
        }
        for (ModelPart child : children(part).values()) {
            if (child.visible) {
                pose.pushPose();
                child.translateAndRotate(pose);
                bumps(child, pose, out, null);
                pose.popPose();
            }
        }
    }
}
