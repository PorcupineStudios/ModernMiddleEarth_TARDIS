package com.porcupinestudios.ringrealms.def;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.resources.ResourceLocation;

/**
 * A subrace ({@code ringrealms/subrace/<id>.json}): a people of a race (Gondorians of Men). It inherits everything
 * from its race. It is rolled after the race, so a race with ten subraces is not ten times as likely to come.
 *
 * @param race the race it belongs to
 * @param name shown name ("Gondorian")
 * @param weight weight in the second roll, among the race's subraces; 0 turns it off (a pack replacing it)
 * @param skillBonus per skill, levels added at birth (small)
 * @param names first names; empty = the race's
 * @param homeFaction the faction whose grudges and opinions newcomers bring until acclimated (any id; LOTR's)
 * @param skins textures; empty = the race's
 */
public record SubraceDef(ResourceLocation race, String name, double weight, Map<String, Integer> skillBonus,
        List<String> names, Optional<String> homeFaction, List<ResourceLocation> skins) {
    public static final Codec<SubraceDef> CODEC = RecordCodecBuilder.create(i -> i.group(
            ResourceLocation.CODEC.fieldOf("race").forGetter(SubraceDef::race),
            Codec.STRING.fieldOf("name").forGetter(SubraceDef::name),
            Codec.DOUBLE.optionalFieldOf("weight", 1.0).forGetter(SubraceDef::weight),
            Codec.unboundedMap(Codec.STRING, Codec.INT).optionalFieldOf("skill_bonus", Map.of())
                    .forGetter(SubraceDef::skillBonus),
            Codec.STRING.listOf().optionalFieldOf("names", List.of()).forGetter(SubraceDef::names),
            Codec.STRING.optionalFieldOf("home_faction").forGetter(SubraceDef::homeFaction),
            ResourceLocation.CODEC.listOf().optionalFieldOf("skins", List.of()).forGetter(SubraceDef::skins))
            .apply(i, SubraceDef::new));
}
