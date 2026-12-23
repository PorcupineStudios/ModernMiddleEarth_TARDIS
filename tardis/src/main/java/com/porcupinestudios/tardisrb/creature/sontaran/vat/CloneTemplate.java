package com.porcupinestudios.tardisrb.creature.sontaran.vat;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.ExtraCodecs;
import net.minecraft.world.item.crafting.Ingredient;

/**
 * What a vat can grow: one file in {@code data/<ns>/tardis/sontaran/clone/}. Use the {@code pattern} item on a vat to
 * choose it (the item isn't used up).
 *
 * @param paste clone paste it takes
 * @param cells blaster cells it takes
 * @param ticks how long it grows
 */
public record CloneTemplate(ResourceLocation rank, Ingredient pattern, int paste, int cells, int ticks) {
    public static final Codec<CloneTemplate> CODEC = RecordCodecBuilder.create(i -> i.group(
            ResourceLocation.CODEC.fieldOf("rank").forGetter(CloneTemplate::rank),
            Ingredient.CODEC_NONEMPTY.fieldOf("pattern").forGetter(CloneTemplate::pattern),
            ExtraCodecs.POSITIVE_INT.fieldOf("paste").forGetter(CloneTemplate::paste),
            ExtraCodecs.NON_NEGATIVE_INT.fieldOf("cells").forGetter(CloneTemplate::cells),
            ExtraCodecs.POSITIVE_INT.fieldOf("ticks").forGetter(CloneTemplate::ticks)).apply(i, CloneTemplate::new));
}
