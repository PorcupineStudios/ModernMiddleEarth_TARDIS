package com.porcupinestudios.ringbearer.api.client.variant;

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
 * Finds the head of any entity model: {@link HeadedModel#getHead()}, else a {@code ModelPart} field named
 * {@code head} (NeoForge runs with Mojang's names, so vanilla and most mods' models have one), else a part named
 * {@code head} under a {@link HierarchicalModel}'s root. Also gives the chain of parts from the root down to it (to
 * place 3D parts on it) and the head's box in pixels. Reflection results are cached per model class.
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

    /** The head and the parts above it, root first; the head is last. */
    record Head(ModelPart part, List<ModelPart> chain) {}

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
        return Optional.ofNullable(head).map(p -> new Head(p, List.of(p)));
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
