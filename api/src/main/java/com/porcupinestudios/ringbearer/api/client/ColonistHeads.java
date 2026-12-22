package com.porcupinestudios.ringbearer.api.client;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.resources.ResourceLocation;

/**
 * Heads for colonist races that aren't shaped like people. A colonist is drawn with the player model and its race's
 * skin, so its work animations and armour fit every race; a race registered here also gets its own head part (an
 * Ood's tendrils, a crest, a dome), which turns with the head. Register on the client before renderers are made, e.g.
 * where the layer's definition is registered.
 */
public final class ColonistHeads {
    /**
     * @param layer the baked model: its root is drawn at the head's pivot (the neck), in the head's place
     * @param texture its texture
     * @param replaces whether the player model's own head and hat are hidden
     */
    public record Head(ModelLayerLocation layer, ResourceLocation texture, boolean replaces) {}

    private static final Map<ResourceLocation, Head> HEADS = new ConcurrentHashMap<>();

    private ColonistHeads() {}

    /** @param race the race's id, as in its {@code ringrealms/race} file */
    public static void register(ResourceLocation race, Head head) {
        HEADS.put(race, head);
    }

    public static Map<ResourceLocation, Head> all() {
        return Map.copyOf(HEADS);
    }
}
