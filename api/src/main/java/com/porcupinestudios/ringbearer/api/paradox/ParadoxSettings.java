package com.porcupinestudios.ringbearer.api.paradox;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Map;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.item.ItemStack;

/**
 * The paradox meter's numbers ({@code data/<ns>/ringbearer/paradox/settings.json}; the last pack wins). Points are on
 * a 0-100 meter.
 *
 * @param max where the past collapses
 * @param grace points each past forgives before the meter moves (a few accidents)
 * @param heatStep how much each recent paradoxical action multiplies the next (1 + heat x step)
 * @param heatHalfLife ticks for heat to halve
 * @param carryShare the share of a past's meter each crew member carries out as instability
 * @param instabilityHalfLife played ticks for a player's instability to halve
 * @param instabilityStart how much of the crew's summed instability a new past starts its meter at
 * @param duplicate points for breaking (or emptying) what a player changes later, before the items' value
 * @param contradiction points for building or breaking where a player builds later
 * @param naturalContradiction points for a change the world itself undoes later (water, growth)
 * @param drainPerUnit points per unit of energy drained from ore someone drains later
 * @param itemValues points per item, by item id or {@code #tag}; others are {@code defaultItemValue}
 */
public record ParadoxSettings(double max, double grace, double heatStep, long heatHalfLife, double carryShare,
        long instabilityHalfLife, double instabilityStart, double duplicate, double contradiction,
        double naturalContradiction, double drainPerUnit, double defaultItemValue, Map<String, Double> itemValues) {
    public static final ParadoxSettings DEFAULT = new ParadoxSettings(100, 4, 0.35, 6000, 0.25, 72_000, 0.5, 1, 2,
            0.25, 0.002, 0.05, Map.of());

    public static final Codec<ParadoxSettings> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.DOUBLE.optionalFieldOf("max", DEFAULT.max).forGetter(ParadoxSettings::max),
            Codec.DOUBLE.optionalFieldOf("grace", DEFAULT.grace).forGetter(ParadoxSettings::grace),
            Codec.DOUBLE.optionalFieldOf("heat_step", DEFAULT.heatStep).forGetter(ParadoxSettings::heatStep),
            Codec.LONG.optionalFieldOf("heat_half_life", DEFAULT.heatHalfLife).forGetter(ParadoxSettings::heatHalfLife),
            Codec.DOUBLE.optionalFieldOf("carry_share", DEFAULT.carryShare).forGetter(ParadoxSettings::carryShare),
            Codec.LONG.optionalFieldOf("instability_half_life", DEFAULT.instabilityHalfLife)
                    .forGetter(ParadoxSettings::instabilityHalfLife),
            Codec.DOUBLE.optionalFieldOf("instability_start", DEFAULT.instabilityStart)
                    .forGetter(ParadoxSettings::instabilityStart),
            Codec.DOUBLE.optionalFieldOf("duplicate", DEFAULT.duplicate).forGetter(ParadoxSettings::duplicate),
            Codec.DOUBLE.optionalFieldOf("contradiction", DEFAULT.contradiction)
                    .forGetter(ParadoxSettings::contradiction),
            Codec.DOUBLE.optionalFieldOf("natural_contradiction", DEFAULT.naturalContradiction)
                    .forGetter(ParadoxSettings::naturalContradiction),
            Codec.DOUBLE.optionalFieldOf("drain_per_unit", DEFAULT.drainPerUnit)
                    .forGetter(ParadoxSettings::drainPerUnit),
            Codec.DOUBLE.optionalFieldOf("default_item_value", DEFAULT.defaultItemValue)
                    .forGetter(ParadoxSettings::defaultItemValue),
            Codec.unboundedMap(Codec.STRING, Codec.DOUBLE).optionalFieldOf("item_values", Map.of())
                    .forGetter(ParadoxSettings::itemValues))
            .apply(i, ParadoxSettings::new));

    /** Points one stack is worth: its item's value (by id, else the first matching tag) times its count. */
    public double value(ItemStack stack) {
        if (stack.isEmpty()) {
            return 0;
        }
        ResourceLocation id = BuiltInRegistries.ITEM.getKey(stack.getItem());
        Double each = itemValues.get(id.toString());
        if (each == null) {
            for (Map.Entry<String, Double> e : itemValues.entrySet()) {
                if (e.getKey().startsWith("#")) {
                    ResourceLocation tag = ResourceLocation.tryParse(e.getKey().substring(1));
                    if (tag != null && stack.is(TagKey.create(Registries.ITEM, tag))) {
                        each = e.getValue();
                        break;
                    }
                }
            }
        }
        return (each == null ? defaultItemValue : each) * stack.getCount();
    }
}
