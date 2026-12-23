package com.porcupinestudios.ringbearer.api.people;

import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.GlobalPos;
import net.minecraft.network.chat.Component;

/**
 * Somebody whose life is kept as data, whatever body walks for them now.
 *
 * @param id theirs for life; a body's own id changes each time the body is made
 * @param leader the player whose people they are (who may give them orders)
 * @param home the middle of the place they belong to
 * @param skills skill name to level
 */
public record Person(UUID id, Component name, Optional<UUID> leader, GlobalPos home, Map<String, Double> skills) {
    /** Their level in a skill, 0 if they have none. */
    public double skill(String name) {
        return skills.getOrDefault(name, 0.0);
    }
}
