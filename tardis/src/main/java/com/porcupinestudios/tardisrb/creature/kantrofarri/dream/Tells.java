package com.porcupinestudios.tardisrb.creature.kantrofarri.dream;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.porcupinestudios.ringbearer.api.data.CodecJsonLoader;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.AddReloadListenerEvent;

/**
 * What can be wrong with a dream: {@code data/<ns>/tardis/kantrofarri/tell/*.json}. Each dream takes the ones that
 * come up for it; noticing one ({@code Dreams.notice}) raises the dreamer's lucidity by what it is worth.
 */
public final class Tells {
    /** The kinds of thing that can be wrong; how each is noticed is in {@link DreamEvents}. */
    public enum Type implements StringRepresentable {
        /** One material is another ({@code swaps}). Noticed by doubting a changed block. */
        SWAP,
        /** The place is the wrong way round. Noticed by doubting a block that should be on the other side. */
        MIRROR,
        /** Every container holds one tangerine. Noticed by opening one. */
        TANGERINES,
        /** The sun stands still. Noticed by doubting the sky. */
        STOPPED_SUN,
        /** Signs and people have the same non-answer. Noticed by asking one. */
        LONG_STORY,
        /** Walking out leads back in. Noticed by doing it. */
        EDGE,
        /** A Dreamer's Manual never reads the same twice. Noticed by reading it twice. */
        MANUAL,
        /** Father Christmas. Noticed by talking to him. */
        FATHER_CHRISTMAS;

        static final Codec<Type> CODEC = StringRepresentable.fromEnum(Type::values);

        @Override
        public String getSerializedName() {
            return name().toLowerCase(java.util.Locale.ROOT);
        }
    }

    /**
     * @param lucidity what noticing it is worth (1 is sure)
     * @param chance how often a dream has it
     * @param minLayer the first layer it can turn up in (0 is the first dream)
     * @param maxLayer the last
     * @param swaps for {@link Type#SWAP}: block to block
     * @param share how many of those blocks are changed: 1 is all, 0.1 one here and there (not for doors and the like)
     */
    public record Tell(Type type, double lucidity, double chance, int minLayer, int maxLayer,
            Map<Block, Block> swaps, double share) {
        static final Codec<Tell> CODEC = RecordCodecBuilder.create(i -> i.group(
                Type.CODEC.fieldOf("type").forGetter(Tell::type),
                Codec.doubleRange(0, 1).fieldOf("lucidity").forGetter(Tell::lucidity),
                Codec.doubleRange(0, 1).optionalFieldOf("chance", 1D).forGetter(Tell::chance),
                Codec.INT.optionalFieldOf("min_layer", 0).forGetter(Tell::minLayer),
                Codec.INT.optionalFieldOf("max_layer", 99).forGetter(Tell::maxLayer),
                Codec.unboundedMap(BuiltInRegistries.BLOCK.byNameCodec(), BuiltInRegistries.BLOCK.byNameCodec())
                        .optionalFieldOf("swaps", Map.of()).forGetter(Tell::swaps),
                Codec.doubleRange(0, 1).optionalFieldOf("share", 1D).forGetter(Tell::share))
                .apply(i, Tell::new));
    }

    private static final CodecJsonLoader<Tell> LOADER = new CodecJsonLoader<>("tardis/kantrofarri/tell", Tell.CODEC);

    private Tells() {}

    public static void register() {
        NeoForge.EVENT_BUS.addListener((AddReloadListenerEvent e) -> e.addListener(LOADER));
    }

    public static Map<ResourceLocation, Tell> all() {
        return LOADER.entries();
    }

    /** What is wrong with a dream. */
    public static Stream<Tell> of(Dream d) {
        return d.tells().stream().map(LOADER.entries()::get).filter(java.util.Objects::nonNull);
    }

    /** What will be wrong with a new one. */
    static List<ResourceLocation> pick(int layer, RandomSource random) {
        List<ResourceLocation> ids = new ArrayList<>(LOADER.entries().keySet());
        ids.sort(null);
        ids.removeIf(id -> {
            Tell t = LOADER.entries().get(id);
            return random.nextDouble() >= t.chance() || layer < t.minLayer() || layer > t.maxLayer();
        });
        return List.copyOf(ids);
    }

    /** A block as the dream has it. {@code seed} is the block's own, the same each time it is asked about. */
    static BlockState change(List<Tell> swaps, BlockState real, long seed) {
        for (Tell t : swaps) {
            Block to = t.swaps().get(real.getBlock());
            if (to != null && (t.share() >= 1 || RandomSource.create(seed).nextDouble() < t.share())) {
                BlockState out = to.defaultBlockState();
                for (Property<?> p : real.getProperties()) {
                    out = copy(real, out, p);
                }
                return out;
            }
        }
        return real;
    }

    private static <T extends Comparable<T>> BlockState copy(BlockState from, BlockState to, Property<T> p) {
        return to.hasProperty(p) ? to.setValue(p, from.getValue(p)) : to;
    }
}
