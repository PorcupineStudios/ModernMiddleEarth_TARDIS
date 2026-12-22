package com.porcupinestudios.tardisrb.creature.ood;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import java.util.Map;
import net.minecraft.resources.ResourceLocation;

/**
 * A kind of Ood ({@code data/<ns>/tardis/ood/role/<id>.json}).
 *
 * @param weight how often a new Ood is one (0 = only placed on purpose)
 * @param greatBrain an elder's swollen brain
 * @param dreams whether it can be asked for a dream ({@link Dream})
 * @param scale body size
 * @param health most health
 * @param names names this role goes by; empty = a captive's designation, worked out from its UUID
 * @param looks a texture per condition; a missing one uses {@code wild}'s
 */
public record OodRole(int weight, boolean greatBrain, boolean dreams, float scale, double health, List<String> names,
        Map<Condition, ResourceLocation> looks) {
    public static final Codec<OodRole> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.intRange(0, 10000).optionalFieldOf("weight", 1).forGetter(OodRole::weight),
            Codec.BOOL.optionalFieldOf("great_brain", false).forGetter(OodRole::greatBrain),
            Codec.BOOL.optionalFieldOf("dreams", false).forGetter(OodRole::dreams),
            Codec.FLOAT.optionalFieldOf("scale", 1.0f).forGetter(OodRole::scale),
            Codec.DOUBLE.optionalFieldOf("health", 20.0).forGetter(OodRole::health),
            Codec.STRING.listOf().optionalFieldOf("names", List.of()).forGetter(OodRole::names),
            Codec.unboundedMap(Condition.CODEC, ResourceLocation.CODEC).fieldOf("looks").forGetter(OodRole::looks))
            .apply(i, OodRole::new));

    public String look(Condition condition) {
        ResourceLocation l = looks.getOrDefault(condition, looks.get(Condition.WILD));
        return l == null ? "" : l.toString();
    }
}
