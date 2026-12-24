package com.porcupinestudios.ringbearer.api.client.variant;

import com.mojang.blaze3d.vertex.PoseStack;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.HeadedModel;
import net.minecraft.client.model.HierarchicalModel;
import net.minecraft.client.model.geom.ModelPart;

/**
 * Finds the head of any entity model: what a {@link VariantBody} says, else {@link HeadedModel#getHead()}, else a
 * {@code ModelPart} field named {@code head} (NeoForge runs with Mojang's names, so vanilla and most mods' models have
 * one), else a part named {@code head} under a {@link HierarchicalModel}'s root. Also gives the chain of parts from the
 * root down to it (to place 3D parts on it) and the head's box in pixels. Reflection results are cached per model class.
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
    private static final Field CHILDREN = fieldOfType(Map.class);
    private static final Field CUBES = fieldOfType(List.class);

    /**
     * The head and the parts above it, root first; the head is last. {@code chain} is empty when the head was found
     * but the model places it in its own way (a model built from a file): its faces still get the face pass, but no
     * 3D parts are hung on it. Such a model can place them itself: {@code host} is it when it is a
     * {@link VariantBody}, else null.
     */
    record Head(ModelPart part, List<ModelPart> chain, VariantBody host) {
        Head(ModelPart part, List<ModelPart> chain) {
            this(part, chain, null);
        }

        /** Whether 3D parts can be hung on it. */
        boolean placed() {
            return host != null || !chain.isEmpty();
        }

        /** Runs {@code draw} with {@code pose} in the head's frame, once per head. */
        void at(PoseStack pose, Runnable draw) {
            if (host != null) {
                host.atEachHead(pose, draw);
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

    static Optional<Head> find(EntityModel<?> model) {
        if (model instanceof VariantBody host) {
            return Optional.ofNullable(host.variantHead()).map(p -> new Head(p, List.of(), host));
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
            ModelPart root = h.root();
            List<ModelPart> path = new ArrayList<>();
            if (head != null ? pathTo(root, head, path) : pathToNamed(root, "head", path)) {
                return Optional.of(new Head(path.get(path.size() - 1), List.copyOf(path)));
            }
            return Optional.empty();
        }
        if (head != null && model instanceof net.minecraft.client.model.AgeableListModel<?>) {
            return Optional.of(new Head(head, List.of(head)));
        }
        if (head == null) {
            head = searchFields(model, 0);
        }
        return Optional.ofNullable(head).map(p -> new Head(p, List.of()));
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

    /** The head's own cubes' box in pixels {minX, minY, minZ, maxX, maxY, maxZ}, or empty if it has none. */
    static Optional<float[]> box(ModelPart head) {
        Collection<?> cubes;
        try {
            cubes = (Collection<?>) CUBES.get(head);
        } catch (IllegalAccessException e) {
            return Optional.empty();
        }
        float[] b = {Float.MAX_VALUE, Float.MAX_VALUE, Float.MAX_VALUE, -Float.MAX_VALUE, -Float.MAX_VALUE,
                -Float.MAX_VALUE};
        for (Object o : cubes) {
            ModelPart.Cube c = (ModelPart.Cube) o;
            b[0] = Math.min(b[0], c.minX);
            b[1] = Math.min(b[1], c.minY);
            b[2] = Math.min(b[2], c.minZ);
            b[3] = Math.max(b[3], c.maxX);
            b[4] = Math.max(b[4], c.maxY);
            b[5] = Math.max(b[5], c.maxZ);
        }
        return cubes.isEmpty() ? Optional.empty() : Optional.of(b);
    }
}
