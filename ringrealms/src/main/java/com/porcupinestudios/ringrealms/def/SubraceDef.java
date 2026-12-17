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
 * @param homes where this people lives (block positions in a dimension): newcomers of it are likelier the nearer
 *     the colony is ({@code Settings.Immigration}, {@code sim/Recruit}); empty = its race's other subraces' homes
 */
public record SubraceDef(ResourceLocation race, String name, double weight, Map<String, Integer> skillBonus,
        List<String> names, Optional<String> homeFaction, List<ResourceLocation> skins, List<Home> homes) {
    /** A place a people lives. */
    public record Home(net.minecraft.resources.ResourceKey<net.minecraft.world.level.Level> dimension, int x, int z) {
        public static final Codec<Home> CODEC = RecordCodecBuilder.create(i -> i.group(
                net.minecraft.resources.ResourceKey.codec(net.minecraft.core.registries.Registries.DIMENSION)
                        .fieldOf("dimension").forGetter(Home::dimension),
                Codec.INT.fieldOf("x").forGetter(Home::x),
                Codec.INT.fieldOf("z").forGetter(Home::z))
                .apply(i, Home::new));
    }

    public static final Codec<SubraceDef> CODEC = RecordCodecBuilder.create(i -> i.group(
            ResourceLocation.CODEC.fieldOf("race").forGetter(SubraceDef::race),
            Codec.STRING.fieldOf("name").forGetter(SubraceDef::name),
            Codec.DOUBLE.optionalFieldOf("weight", 1.0).forGetter(SubraceDef::weight),
            Codec.unboundedMap(Codec.STRING, Codec.INT).optionalFieldOf("skill_bonus", Map.of())
                    .forGetter(SubraceDef::skillBonus),
            Codec.STRING.listOf().optionalFieldOf("names", List.of()).forGetter(SubraceDef::names),
            Codec.STRING.optionalFieldOf("home_faction").forGetter(SubraceDef::homeFaction),
            ResourceLocation.CODEC.listOf().optionalFieldOf("skins", List.of()).forGetter(SubraceDef::skins),
            Home.CODEC.listOf().optionalFieldOf("homes", List.of()).forGetter(SubraceDef::homes))
            .apply(i, SubraceDef::new));
}
