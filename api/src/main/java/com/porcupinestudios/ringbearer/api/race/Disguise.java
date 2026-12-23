package com.porcupinestudios.ringbearer.api.race;

import java.util.Optional;
import net.minecraft.resources.ResourceLocation;

/**
 * What a player is made to look like, over their real race ({@link Disguises}). It changes the body, skin and size
 * others see and nothing else: health, reach, speed, hunger and temperature stay the real race's.
 *
 * @param source what put it on ({@code stormlight_archive:lightweaving}); only the same source takes it off again
 * @param race the race to look like; empty: the player's own
 * @param female the body to show; empty: the player's own
 * @param scale size, 1 = a human player; 0: the shown race's size. The hitbox, eyes and camera follow it, so a
 *     disguise really does fit through (or bump into) what its size does
 */
public record Disguise(ResourceLocation source, Optional<ResourceLocation> race, Optional<Boolean> female,
        float scale) {
    /** Smallest and largest a disguise may make someone. */
    public static final float MIN_SCALE = 0.1f;
    public static final float MAX_SCALE = 4f;

    public Disguise {
        scale = scale <= 0 ? 0 : Math.max(MIN_SCALE, Math.min(MAX_SCALE, scale));
    }

    /** Looks like {@code race}, at that race's size, with the player's own gender. */
    public static Disguise as(ResourceLocation source, ResourceLocation race) {
        return new Disguise(source, Optional.of(race), Optional.empty(), 0);
    }

    /** This disguise at another size. */
    public Disguise sized(float size) {
        return new Disguise(source, race, female, size);
    }
}
