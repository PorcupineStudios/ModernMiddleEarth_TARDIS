package com.porcupinestudios.ringrealms.def;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.resources.ResourceLocation;

/**
 * What one people thinks of another ({@code ringrealms/relation/<id>.json}). {@code from} and {@code to} are race or
 * subrace ids; the most specific file wins (subrace to subrace, then subrace to race, race to subrace, race to race).
 * Pairs without a file are neutral (0).
 *
 * @param opinion the home faction's opinion, -100 (hatred) to 100 (love), held by a newcomer
 * @param lasting the part that never fades however long they live in the colony (Elves and Orcs); acclimation moves
 *                the rest of the opinion toward 0, the colony's own neutral view
 */
public record RelationDef(ResourceLocation from, ResourceLocation to, double opinion, double lasting) {
    public static final Codec<RelationDef> CODEC = RecordCodecBuilder.create(i -> i.group(
            ResourceLocation.CODEC.fieldOf("from").forGetter(RelationDef::from),
            ResourceLocation.CODEC.fieldOf("to").forGetter(RelationDef::to),
            Codec.DOUBLE.fieldOf("opinion").forGetter(RelationDef::opinion),
            Codec.DOUBLE.optionalFieldOf("lasting", 0.0).forGetter(RelationDef::lasting))
            .apply(i, RelationDef::new));
}
