package com.porcupinestudios.lotrport.halflife;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.porcupinestudios.ringbearer.api.time.Fading;
import net.minecraft.resources.ResourceLocation;

/**
 * One half-life ore ({@code data/<ns>/half_life/<name>.json}, reloads with {@code /reload}): the block, its tier and
 * energy, how its worth fades with the world's played age ({@link Fading}), and how much a cell of that energy holds.
 * Numbers and reasons: docs/plans/half-life-ores.md.
 *
 * @param block the ore block
 * @param tier 1 (Moonlight) to 4 (Song): the TARDIS's costs ask for energy by tier
 * @param energy the energy's name (a lang key part: {@code lotr_port.energy.<energy>})
 * @param fading its worth per block at a played age
 * @param cellCapacity what a cell bound to this energy holds
 */
public record HalfLifeTier(ResourceLocation block, int tier, String energy, Fading fading, long cellCapacity) {
    public static final Codec<HalfLifeTier> CODEC = RecordCodecBuilder.create(i -> i.group(
            ResourceLocation.CODEC.fieldOf("block").forGetter(HalfLifeTier::block),
            Codec.intRange(1, 64).fieldOf("tier").forGetter(HalfLifeTier::tier),
            Codec.STRING.fieldOf("energy").forGetter(HalfLifeTier::energy),
            Fading.CODEC.fieldOf("fading").forGetter(HalfLifeTier::fading),
            Codec.LONG.optionalFieldOf("cell_capacity", 2000L).forGetter(HalfLifeTier::cellCapacity))
            .apply(i, HalfLifeTier::new));
}
