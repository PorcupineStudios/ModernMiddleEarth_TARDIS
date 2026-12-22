package com.porcupinestudios.tardisrb.creature.silence;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.ResourceLocation;

/**
 * What a nano recorder holds (an item component): encounters its owner has forgotten, oldest first, and how many of
 * them they have not heard yet.
 */
public record Recordings(List<Entry> entries, int unheard) {
    public static final Recordings EMPTY = new Recordings(List.of(), 0);

    /**
     * One encounter.
     *
     * @param day the world's day time when it ended
     * @param count how many Silents were in sight at most
     * @param distance how near the nearest came, in blocks
     * @param seconds how long it lasted
     * @param wounds health lost
     * @param suggestion what it told the owner to do
     * @param order whether a wounded one said the words that end them
     */
    public record Entry(long day, int count, int distance, int seconds, int wounds,
            Optional<ResourceLocation> suggestion, boolean order) {
        static final Codec<Entry> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.LONG.fieldOf("day").forGetter(Entry::day),
                Codec.INT.fieldOf("count").forGetter(Entry::count),
                Codec.INT.fieldOf("distance").forGetter(Entry::distance),
                Codec.INT.fieldOf("seconds").forGetter(Entry::seconds),
                Codec.INT.optionalFieldOf("wounds", 0).forGetter(Entry::wounds),
                ResourceLocation.CODEC.optionalFieldOf("suggestion").forGetter(Entry::suggestion),
                Codec.BOOL.optionalFieldOf("order", false).forGetter(Entry::order)).apply(i, Entry::new));
    }

    public static final Codec<Recordings> CODEC = RecordCodecBuilder.create(i -> i.group(
            Entry.CODEC.listOf().fieldOf("entries").forGetter(Recordings::entries),
            Codec.INT.optionalFieldOf("unheard", 0).forGetter(Recordings::unheard)).apply(i, Recordings::new));

    public static final StreamCodec<RegistryFriendlyByteBuf, Recordings> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.fromCodec(Entry.CODEC).apply(ByteBufCodecs.list()), Recordings::entries,
            ByteBufCodecs.VAR_INT, Recordings::unheard, Recordings::new);

    public Recordings with(Entry e, int keep) {
        List<Entry> l = new ArrayList<>(entries);
        l.add(e);
        while (l.size() > keep) {
            // the order is worth more than an old night: it goes last
            int drop = 0;
            while (drop < l.size() - 1 && l.get(drop).order) {
                drop++;
            }
            l.remove(drop);
        }
        return new Recordings(List.copyOf(l), Math.min(l.size(), unheard + 1));
    }

    public Recordings heard() {
        return new Recordings(entries, 0);
    }

    public boolean hasOrder() {
        return entries.stream().anyMatch(Entry::order);
    }
}
