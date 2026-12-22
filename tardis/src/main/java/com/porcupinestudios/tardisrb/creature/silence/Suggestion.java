package com.porcupinestudios.tardisrb.creature.silence;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.porcupinestudios.ringbearer.api.data.CodecJsonLoader;
import com.porcupinestudios.tardisrb.TardisRB;
import java.util.Map;
import java.util.Optional;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.AddReloadListenerEvent;

/**
 * One thing a Silent can tell you to do ({@code data/<ns>/tardis/silence_suggestion/*.json}).
 *
 * @param said lang key of what the Silent says, while you look at it
 * @param thought lang key of the thought you have when you obey, with no idea where it came from
 * @param weight how often it is picked against the others (0: only by {@code /silence suggest})
 * @param delayMin fewest ticks after forgetting until it takes hold
 * @param delayMax most
 * @param action what it makes you do ({@link SuggestionAction}, by {@code type})
 */
public record Suggestion(String said, String thought, int weight, int delayMin, int delayMax,
        SuggestionAction action) {
    public static final Codec<Suggestion> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.STRING.fieldOf("said").forGetter(Suggestion::said),
            Codec.STRING.fieldOf("thought").forGetter(Suggestion::thought),
            Codec.intRange(0, 10_000).optionalFieldOf("weight", 10).forGetter(Suggestion::weight),
            Codec.intRange(0, 1_728_000).optionalFieldOf("delay_min", 60).forGetter(Suggestion::delayMin),
            Codec.intRange(0, 1_728_000).optionalFieldOf("delay_max", 400).forGetter(Suggestion::delayMax),
            SuggestionAction.CODEC.fieldOf("action").forGetter(Suggestion::action)).apply(i, Suggestion::new));

    private static final CodecJsonLoader<Suggestion> LOADER = new CodecJsonLoader<>("tardis/silence_suggestion",
            CODEC);

    static void register() {
        NeoForge.EVENT_BUS.addListener((AddReloadListenerEvent e) -> e.addListener(LOADER));
    }

    public static Map<ResourceLocation, Suggestion> all() {
        return LOADER.entries();
    }

    public static Optional<Suggestion> get(ResourceLocation id) {
        return Optional.ofNullable(LOADER.entries().get(id));
    }

    /** One at random by weight (empty if a pack removed them all). */
    public static Optional<ResourceLocation> pick(RandomSource random) {
        int total = all().values().stream().mapToInt(Suggestion::weight).sum();
        if (total <= 0) {
            return Optional.empty();
        }
        int roll = random.nextInt(total);
        for (var e : all().entrySet()) {
            roll -= e.getValue().weight();
            if (roll < 0) {
                return Optional.of(e.getKey());
            }
        }
        return Optional.of(TardisRB.id("leave"));
    }

    public int delay(RandomSource random) {
        return delayMin + (delayMax > delayMin ? random.nextInt(delayMax - delayMin + 1) : 0);
    }
}
