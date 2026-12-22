package com.porcupinestudios.ringbearer.api.race;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

/**
 * One race a player can be, or be disguised as: {@code data/<ns>/ringbearer/races/<id>.json}, reloaded with
 * {@code /reload}. A mod may keep fields of its own in the same file and read them with a loader of its own (LOTR:
 * factions, starting alignment, home), since each side ignores fields it doesn't know.
 *
 * @param name shown in pickers (a lang key {@code race.<ns>.<id>} wins when present)
 * @param description one line in the picker
 * @param scale body size, 1 = a human player (hitbox, eye height and camera follow it)
 * @param attributes attribute id -> amount added (reach, health, speed...)
 * @param skin texture drawn on the player in place of their own skin (64x64 layout), if any
 * @param order place in the picker, lowest first
 * @param model body the player is drawn on, registered on the client with {@code client/race/RaceBodies}
 *     ({@code lotr_port:dwarf}); empty: the vanilla player model
 * @param crouchHeight extra factor on the crouching hitbox and eyes (hobbit 0.99: fits a 1-block gap)
 * @param hunger how fast hunger drains (multiplies the player's exhaustion), 1 = vanilla
 * @param ownSkin draw the player's own skin, converted to the race body's layout ({@code client/race/RaceSkins}), in
 *     place of {@code skin}; {@code skin} is then only the fallback while their skin loads or can't be converted
 * @param maxHeight tallest the standing hitbox may be, in blocks (0: no cap); elves (scale 1.05, 1.89 blocks) are
 *     capped at a Man's 1.8 so they walk wherever Men do, under two-block ceilings on carpet or a path block
 * @param femaleSkin fallback skin for women ({@code skin} for men), with the chest at (24, 0); without it women fall
 *     back to {@code skin}
 * @param climate how warm the race likes it
 */
public record Race(String name, String description, double scale, Map<ResourceLocation, Double> attributes,
        Optional<ResourceLocation> skin, int order, Optional<ResourceLocation> model, double crouchHeight,
        double hunger, boolean ownSkin, double maxHeight, Optional<ResourceLocation> femaleSkin, Climate climate) {
    static final ResourceLocation BLOCK_REACH = ResourceLocation.withDefaultNamespace("player.block_interaction_range");
    static final ResourceLocation ENTITY_REACH =
            ResourceLocation.withDefaultNamespace("player.entity_interaction_range");
    static final ResourceLocation MAX_HEALTH = ResourceLocation.withDefaultNamespace("generic.max_health");
    static final ResourceLocation SPEED = ResourceLocation.withDefaultNamespace("generic.movement_speed");

    public static final Codec<Race> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.STRING.fieldOf("name").forGetter(Race::name),
            Codec.STRING.optionalFieldOf("description", "").forGetter(Race::description),
            Codec.doubleRange(0.0625, 16).optionalFieldOf("scale", 1.0).forGetter(Race::scale),
            Codec.unboundedMap(ResourceLocation.CODEC, Codec.DOUBLE).optionalFieldOf("attributes", Map.of())
                    .forGetter(Race::attributes),
            ResourceLocation.CODEC.optionalFieldOf("skin").forGetter(Race::skin),
            Codec.INT.optionalFieldOf("order", 0).forGetter(Race::order),
            ResourceLocation.CODEC.optionalFieldOf("model").forGetter(Race::model),
            Codec.doubleRange(0.1, 2).optionalFieldOf("crouch_height", 1.0).forGetter(Race::crouchHeight),
            Codec.doubleRange(0, 10).optionalFieldOf("hunger", 1.0).forGetter(Race::hunger),
            Codec.BOOL.optionalFieldOf("own_skin", true).forGetter(Race::ownSkin),
            Codec.doubleRange(0, 64).optionalFieldOf("max_height", 0.0).forGetter(Race::maxHeight),
            ResourceLocation.CODEC.optionalFieldOf("female_skin").forGetter(Race::femaleSkin),
            Climate.CODEC.optionalFieldOf("temperature", Climate.DEFAULT).forGetter(Race::climate))
            .apply(i, Race::new));

    /** The race's name as players see it. */
    public static Component name(ResourceLocation id, Race race) {
        return Component.translatableWithFallback("race." + id.getNamespace() + "." + id.getPath(), race.name());
    }

    /** Blocks added to how far the race reaches to use and break blocks. */
    public double blockReach() {
        return attributes.getOrDefault(BLOCK_REACH, 0.0);
    }

    /** Blocks added to how far the race reaches to hit. */
    public double entityReach() {
        return attributes.getOrDefault(ENTITY_REACH, 0.0);
    }

    /** This race's numbers as an admin tune. */
    public RaceTunes.Tune asTune() {
        return new RaceTunes.Tune(scale, blockReach(), entityReach(), attributes.getOrDefault(MAX_HEALTH, 0.0),
                attributes.getOrDefault(SPEED, 0.0), hunger, Optional.of(climate));
    }

    /** This race with an admin's tune over its file's numbers. */
    Race with(RaceTunes.Tune t) {
        Map<ResourceLocation, Double> attrs = new java.util.HashMap<>(attributes);
        attrs.put(BLOCK_REACH, t.blockReach());
        attrs.put(ENTITY_REACH, t.entityReach());
        attrs.put(MAX_HEALTH, t.health());
        attrs.put(SPEED, t.speed());
        return new Race(name, description, t.scale(), Map.copyOf(attrs), skin, order, model, crouchHeight, t.hunger(),
                ownSkin, maxHeight, femaleSkin, t.climate().orElse(climate));
    }

    /** Races in picker order. */
    static List<Map.Entry<ResourceLocation, Race>> sorted(Map<ResourceLocation, Race> all) {
        return all.entrySet().stream()
                .sorted(java.util.Comparator.comparingInt((Map.Entry<ResourceLocation, Race> e) -> e.getValue().order())
                        .thenComparing(e -> e.getKey().toString()))
                .toList();
    }
}
