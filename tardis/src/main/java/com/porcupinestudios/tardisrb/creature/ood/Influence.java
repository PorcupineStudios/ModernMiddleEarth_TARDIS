package com.porcupinestudios.tardisrb.creature.ood;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;

/**
 * A will that takes the Ood over ({@code data/<ns>/tardis/ood/influence/<id>.json}): their own shared grief (red-eye),
 * or a mind from outside.
 *
 * @param eyes eye colour, 0xRRGGBB
 * @param grief driven by the telepathic field ({@link OodSong}) instead of a {@code reach}
 * @param reach where an outside mind gets in
 * @param spreads the chance each second that it passes to an Ood in {@code rage.spread} blocks
 * @param sparesKin whether players the Ood count as kin are left alone
 * @param lines what they say (language keys)
 */
public record Influence(int eyes, boolean grief, Optional<Reach> reach, double spreads, boolean sparesKin,
        List<String> lines) {
    /**
     * Where an outside mind gets in: a world (any if missing), at or below a height, perhaps only under a
     * roof of ground ({@code buried}: a flat world's surface lies as deep as a mine), with this chance each second.
     */
    public record Reach(Optional<ResourceKey<Level>> dimension, int maxY, boolean buried, double chance) {
        static final Codec<Reach> CODEC = RecordCodecBuilder.create(i -> i.group(
                ResourceKey.codec(Registries.DIMENSION).optionalFieldOf("dimension").forGetter(Reach::dimension),
                Codec.INT.optionalFieldOf("max_y", Integer.MAX_VALUE).forGetter(Reach::maxY),
                Codec.BOOL.optionalFieldOf("buried", false).forGetter(Reach::buried),
                Codec.doubleRange(0, 1).fieldOf("chance").forGetter(Reach::chance))
                .apply(i, Reach::new));

        boolean covers(Entity e) {
            return e.getY() <= maxY && !(buried && e.level().canSeeSky(e.blockPosition()))
                    && dimension.map(d -> d.equals(e.level().dimension())).orElse(true);
        }
    }

    private static final Codec<Integer> COLOUR = Codec.STRING.comapFlatMap(s -> {
        try {
            return com.mojang.serialization.DataResult.success(Integer.parseInt(s.replace("#", ""), 16));
        } catch (NumberFormatException e) {
            return com.mojang.serialization.DataResult.error(() -> "not a colour: " + s);
        }
    }, c -> String.format("#%06x", c));

    public static final Codec<Influence> CODEC = RecordCodecBuilder.create(i -> i.group(
            COLOUR.fieldOf("eyes").forGetter(Influence::eyes),
            Codec.BOOL.optionalFieldOf("grief", false).forGetter(Influence::grief),
            Reach.CODEC.optionalFieldOf("reach").forGetter(Influence::reach),
            Codec.doubleRange(0, 1).optionalFieldOf("spreads", 0.0).forGetter(Influence::spreads),
            Codec.BOOL.optionalFieldOf("spares_kin", false).forGetter(Influence::sparesKin),
            Codec.STRING.listOf().optionalFieldOf("lines", List.of()).forGetter(Influence::lines))
            .apply(i, Influence::new));
}
