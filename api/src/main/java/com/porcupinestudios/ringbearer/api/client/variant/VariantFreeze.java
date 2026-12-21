package com.porcupinestudios.ringbearer.api.client.variant;

import com.porcupinestudios.ringbearer.api.variant.MobVariants;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.world.entity.Entity;

/**
 * A frozen variant's pose on the client (a mob in a crystal shell): the model's animation inputs (limb swing, its
 * amount, age, head turn and pitch) as they were the first frame it was drawn frozen, every frame after, until it
 * thaws. Used by {@code LivingEntityRendererVariantMixin}; rigged mobs freeze in {@code RigDriver} instead.
 */
public final class VariantFreeze {
    private static final Map<Entity, float[]> HELD = new WeakHashMap<>();

    private VariantFreeze() {}

    /** The inputs to draw it with: {@code now} while it moves, the held ones while it is frozen. */
    public static float[] inputs(Entity entity, float[] now) {
        if (!MobVariants.get(entity).frozen()) {
            HELD.remove(entity);
            return now;
        }
        return HELD.computeIfAbsent(entity, e -> now.clone());
    }
}
