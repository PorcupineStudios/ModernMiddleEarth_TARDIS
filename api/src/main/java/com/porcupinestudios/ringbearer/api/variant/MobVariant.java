package com.porcupinestudios.ringbearer.api.variant;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.tags.TagKey;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.item.Item;

/**
 * A version of every mob: Cyber, and later others. Loaded from {@code data/<ns>/ringbearer/mob_variants/<id>.json}
 * and reloaded by {@code /reload}. The look comes from the skin recipe of the same id in resource packs; the name from
 * the lang key {@code variant.<ns>.<id>} with the mob's own name as {@code %s} ("Cyber-%s").
 *
 * @param appliesTo     only these entity types may be marked (empty: any living entity not in
 *                      {@code #ringbearer_api:variant_immune})
 * @param stats         attribute changes, worked out again on every load (never saved on the mob)
 * @param behaviour     how a marked mob acts
 * @param immuneTo      damage it ignores
 * @param weakness      held items that hurt it more
 * @param naturalChance chance that a naturally spawned mob comes in marked (0: never)
 */
public record MobVariant(Optional<TagKey<EntityType<?>>> appliesTo, List<StatChange> stats, Behaviour behaviour,
                         Optional<TagKey<DamageType>> immuneTo, Optional<Weakness> weakness, float naturalChance) {
    public static final Codec<MobVariant> CODEC = RecordCodecBuilder.create(i -> i.group(
            TagKey.hashedCodec(Registries.ENTITY_TYPE).optionalFieldOf("applies_to").forGetter(MobVariant::appliesTo),
            StatChange.CODEC.listOf().optionalFieldOf("stats", List.of()).forGetter(MobVariant::stats),
            Behaviour.CODEC.optionalFieldOf("behaviour", Behaviour.NONE).forGetter(MobVariant::behaviour),
            TagKey.hashedCodec(Registries.DAMAGE_TYPE).optionalFieldOf("immune_to").forGetter(MobVariant::immuneTo),
            Weakness.CODEC.optionalFieldOf("weakness").forGetter(MobVariant::weakness),
            Codec.floatRange(0, 1).optionalFieldOf("natural_chance", 0f).forGetter(MobVariant::naturalChance))
            .apply(i, MobVariant::new));

    /** One attribute change, as an attribute modifier on the marked mob. */
    public record StatChange(Holder<Attribute> attribute, double amount, AttributeModifier.Operation operation) {
        public static final Codec<StatChange> CODEC = RecordCodecBuilder.create(i -> i.group(
                Attribute.CODEC.fieldOf("attribute").forGetter(StatChange::attribute),
                Codec.DOUBLE.fieldOf("amount").forGetter(StatChange::amount),
                AttributeModifier.Operation.CODEC.optionalFieldOf("operation", AttributeModifier.Operation.ADD_VALUE)
                        .forGetter(StatChange::operation))
                .apply(i, StatChange::new));
    }

    /**
     * @param fearless       drops fleeing, panicking, breeding and tempting goals
     * @param hostile        hunts every living thing not of its own variant, players included
     * @param attackDamage   melee damage for mobs that had none (a cow), plus {@code attackPerHealth} per point of
     *                       the mob's max health, so big mobs hit harder
     * @param convertsOnKill a mob it kills gets back up marked with the same variant (never players)
     * @param shedsArmour    worn armour (and horse or wolf armour) falls off when the mob is marked
     * @param shedsHeld      whatever is in its hands (weapons, tools, shields) falls when the mob is marked
     * @param frozen         it stops where it is, in the pose it had: no AI, no movement, no animation (a crystal
     *                       shell); the mark carries it to clients ({@link VariantMark#frozen})
     */
    public record Behaviour(boolean fearless, boolean hostile, float attackDamage, float attackPerHealth,
                            boolean convertsOnKill, boolean shedsArmour, boolean shedsHeld, boolean frozen) {
        public static final Behaviour NONE = new Behaviour(false, false, 0, 0, false, false, false, false);
        public static final Codec<Behaviour> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.BOOL.optionalFieldOf("fearless", false).forGetter(Behaviour::fearless),
                Codec.BOOL.optionalFieldOf("hostile", false).forGetter(Behaviour::hostile),
                Codec.floatRange(0, 1000).optionalFieldOf("attack_damage", 2f).forGetter(Behaviour::attackDamage),
                Codec.floatRange(0, 10).optionalFieldOf("attack_per_health", 0.1f)
                        .forGetter(Behaviour::attackPerHealth),
                Codec.BOOL.optionalFieldOf("converts_on_kill", false).forGetter(Behaviour::convertsOnKill),
                Codec.BOOL.optionalFieldOf("sheds_armour", false).forGetter(Behaviour::shedsArmour),
                Codec.BOOL.optionalFieldOf("sheds_held", false).forGetter(Behaviour::shedsHeld),
                Codec.BOOL.optionalFieldOf("frozen", false).forGetter(Behaviour::frozen))
                .apply(i, Behaviour::new));
    }

    /** Damage from an attacker holding one of {@code items} is multiplied by {@code multiplier}. */
    public record Weakness(TagKey<Item> items, float multiplier) {
        public static final Codec<Weakness> CODEC = RecordCodecBuilder.create(i -> i.group(
                TagKey.hashedCodec(Registries.ITEM).fieldOf("items").forGetter(Weakness::items),
                Codec.floatRange(0, 1000).fieldOf("multiplier").forGetter(Weakness::multiplier))
                .apply(i, Weakness::new));
    }
}
