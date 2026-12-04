package com.porcupinestudios.ringrealms.def;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Map;
import net.minecraft.resources.ResourceLocation;

/**
 * A currency ({@code ringrealms/currency/<id>.json}): coin items and how many units each is worth. A colony uses the
 * loaded currency with the highest {@code priority} whose coins all exist (the LOTR port's silver coins over Ring
 * Realms' emeralds).
 *
 * @param name shown name ("Silver coins")
 * @param priority the highest loaded wins
 * @param unitValue what one unit buys, in the value of {@code ringrealms/value} files
 * @param coins coin item -> units it is worth
 */
public record CurrencyDef(String name, int priority, double unitValue, Map<ResourceLocation, Integer> coins) {
    public static final Codec<CurrencyDef> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.STRING.fieldOf("name").forGetter(CurrencyDef::name),
            Codec.INT.optionalFieldOf("priority", 0).forGetter(CurrencyDef::priority),
            Codec.DOUBLE.optionalFieldOf("unit_value", 1.0).forGetter(CurrencyDef::unitValue),
            Codec.unboundedMap(ResourceLocation.CODEC, Codec.INT).fieldOf("coins").forGetter(CurrencyDef::coins))
            .apply(i, CurrencyDef::new));
}
