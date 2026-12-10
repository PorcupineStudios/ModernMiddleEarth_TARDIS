package com.porcupinestudios.ringrealms.def;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import java.util.Optional;
import net.minecraft.resources.ResourceLocation;

/**
 * Things colonists say ({@code ringrealms/bark/<id>.json}, audit B2): short lines shown over the head of a colonist
 * near a player, picked by weight among the barks whose conditions all hold. A bark with {@code event} is a reaction
 * to that colony event (said by bodies near it); one with {@code greet} greets the colony's owner; the rest are said
 * now and then. Lines are lang keys, with the player's name as {@code %1$s} and the event's colonist as {@code %2$s}.
 *
 * @param lines lang keys, one picked at random
 * @param weight how often among the barks that fit
 * @param event said in reaction to this event ({@code ringrealms:colonist_died})
 * @param self for an event: true only by the colonist it is about, false only by the others
 * @param greet said to the owner coming near
 * @param thought said while the colonist holds this thought
 * @param trait said by colonists with this trait
 * @param races said only by these races (empty: any)
 * @param activity said only at this activity ({@code work}, {@code eat}, {@code leisure}, {@code sleep})
 * @param job said only by holders of this job
 * @param state said only in this mental state ({@code sulk}, {@code wander}, {@code binge}, {@code inspired}...)
 * @param moodBelow said only with mood under this
 * @param moodAbove said only with mood over this
 * @param sound played where the colonist stands
 */
public record BarkDef(List<String> lines, double weight, Optional<ResourceLocation> event, Optional<Boolean> self,
        boolean greet, Optional<ResourceLocation> thought, Optional<ResourceLocation> trait,
        List<ResourceLocation> races, Optional<String> activity, Optional<ResourceLocation> job,
        Optional<String> state, Optional<Double> moodBelow, Optional<Double> moodAbove,
        Optional<ResourceLocation> sound) {
    public static final Codec<BarkDef> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.STRING.listOf().fieldOf("lines").forGetter(BarkDef::lines),
            Codec.DOUBLE.optionalFieldOf("weight", 1.0).forGetter(BarkDef::weight),
            ResourceLocation.CODEC.optionalFieldOf("event").forGetter(BarkDef::event),
            Codec.BOOL.optionalFieldOf("self").forGetter(BarkDef::self),
            Codec.BOOL.optionalFieldOf("greet", false).forGetter(BarkDef::greet),
            ResourceLocation.CODEC.optionalFieldOf("thought").forGetter(BarkDef::thought),
            ResourceLocation.CODEC.optionalFieldOf("trait").forGetter(BarkDef::trait),
            ResourceLocation.CODEC.listOf().optionalFieldOf("races", List.of()).forGetter(BarkDef::races),
            Codec.STRING.optionalFieldOf("activity").forGetter(BarkDef::activity),
            ResourceLocation.CODEC.optionalFieldOf("job").forGetter(BarkDef::job),
            Codec.STRING.optionalFieldOf("state").forGetter(BarkDef::state),
            Codec.DOUBLE.optionalFieldOf("mood_below").forGetter(BarkDef::moodBelow),
            Codec.DOUBLE.optionalFieldOf("mood_above").forGetter(BarkDef::moodAbove),
            ResourceLocation.CODEC.optionalFieldOf("sound").forGetter(BarkDef::sound))
            .apply(i, BarkDef::new));
}
