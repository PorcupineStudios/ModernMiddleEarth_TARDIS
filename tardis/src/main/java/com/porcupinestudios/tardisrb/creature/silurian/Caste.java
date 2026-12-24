package com.porcupinestudios.tardisrb.creature.silurian;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Optional;
import net.minecraft.resources.ResourceLocation;

/**
 * What a kind of Silurian is, {@code data/<ns>/tardis/silurian/caste/*.json}. Its skin is
 * {@code assets/<ns>/textures/entity/silurian/<caste>.png}. {@code fights}: goes for enemies ({@code ray}, {@code tongue}: with what); {@code eye}: has the third eye;
 * {@code speaks}: opens the talk screen; {@code wakes}: the phase that opens its pod (stirring or awake).
 */
public record Caste(float health, float armour, float damage, float speed, boolean masked,
        boolean fights, boolean ray, boolean tongue, boolean eye, boolean speaks, ShelterPhase wakes,
        Optional<ResourceLocation> loot) {
    public static final Codec<Caste> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.FLOAT.optionalFieldOf("health", 24F).forGetter(Caste::health),
            Codec.FLOAT.optionalFieldOf("armour", 0F).forGetter(Caste::armour),
            Codec.FLOAT.optionalFieldOf("damage", 4F).forGetter(Caste::damage),
            Codec.FLOAT.optionalFieldOf("speed", 0.3F).forGetter(Caste::speed),
            Codec.BOOL.optionalFieldOf("masked", false).forGetter(Caste::masked),
            Codec.BOOL.optionalFieldOf("fights", false).forGetter(Caste::fights),
            Codec.BOOL.optionalFieldOf("ray", false).forGetter(Caste::ray),
            Codec.BOOL.optionalFieldOf("tongue", false).forGetter(Caste::tongue),
            Codec.BOOL.optionalFieldOf("eye", false).forGetter(Caste::eye),
            Codec.BOOL.optionalFieldOf("speaks", false).forGetter(Caste::speaks),
            ShelterPhase.CODEC.optionalFieldOf("wakes", ShelterPhase.AWAKE).forGetter(Caste::wakes),
            ResourceLocation.CODEC.optionalFieldOf("loot").forGetter(Caste::loot)
    ).apply(i, Caste::new));

    /** A trade an elder offers, {@code tardis/silurian/trade/*.json}. */
    public record Trade(net.minecraft.world.item.trading.ItemCost cost, net.minecraft.world.item.ItemStack result,
            int uses, int standing) {
        public static final Codec<Trade> CODEC = RecordCodecBuilder.create(i -> i.group(
                net.minecraft.world.item.trading.ItemCost.CODEC.fieldOf("cost").forGetter(Trade::cost),
                net.minecraft.world.item.ItemStack.CODEC.fieldOf("result").forGetter(Trade::result),
                Codec.INT.optionalFieldOf("uses", 4).forGetter(Trade::uses),
                Codec.INT.optionalFieldOf("standing", 0).forGetter(Trade::standing)
        ).apply(i, Trade::new));
    }
}
