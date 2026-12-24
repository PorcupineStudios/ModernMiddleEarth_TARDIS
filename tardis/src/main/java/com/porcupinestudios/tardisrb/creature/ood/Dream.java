package com.porcupinestudios.tardisrb.creature.ood;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.porcupinestudios.ringbearer.api.condition.Condition;
import com.porcupinestudios.ringbearer.api.condition.ConditionContext;
import com.porcupinestudios.ringbearer.api.condition.Conditions;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.TagKey;
import net.minecraft.util.ExtraCodecs;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.storage.ServerLevelData;

/**
 * Something an elder may dream for a friend ({@code data/<ns>/tardis/ood/dream/<id>.json}): a weight, the standing it
 * takes, conditions, and what it tells. New kinds are added to {@link #KINDS} with {@link #kind}.
 */
public record Dream(int weight, Standing standing, Optional<Condition> requirements, Vision vision) {
    /** What a dream tells. Empty when it has nothing to say here (then another is dreamt). */
    public interface Vision {
        MapCodec<? extends Vision> codec();

        Optional<Component> tell(ServerLevel level, ServerPlayer player);
    }

    private static final Map<String, MapCodec<? extends Vision>> KINDS = new HashMap<>();

    /** Adds a kind of dream; call before the first data load. */
    public static void kind(String name, MapCodec<? extends Vision> codec) {
        KINDS.put(name, codec);
    }

    static {
        kind("words", Words.CODEC);
        kind("weather", Weather.CODEC);
        kind("way", Way.CODEC);
    }

    private static final Codec<String> KIND = Codec.STRING.validate(s -> KINDS.containsKey(s)
            ? com.mojang.serialization.DataResult.success(s)
            : com.mojang.serialization.DataResult.error(() -> "no such dream type: " + s));

    public static final Codec<Dream> CODEC = RecordCodecBuilder.create(i -> i.group(
            ExtraCodecs.POSITIVE_INT.optionalFieldOf("weight", 1).forGetter(Dream::weight),
            Standing.CODEC.optionalFieldOf("standing", Standing.FRIEND).forGetter(Dream::standing),
            Conditions.CODEC.optionalFieldOf("requirements").forGetter(Dream::requirements),
            KIND.<Vision>dispatchMap("type", v -> KINDS.entrySet().stream().filter(e -> e.getValue() == v.codec())
                    .map(Map.Entry::getKey).findFirst().orElseThrow(), KINDS::get).forGetter(Dream::vision))
            .apply(i, Dream::new));

    /** A line from a list. */
    public record Words(List<String> lines) implements Vision {
        static final MapCodec<Words> CODEC = ExtraCodecs.nonEmptyList(Codec.STRING.listOf()).fieldOf("lines")
                .xmap(Words::new, Words::lines);

        @Override
        public MapCodec<Words> codec() {
            return CODEC;
        }

        @Override
        public Optional<Component> tell(ServerLevel level, ServerPlayer player) {
            return Optional.of(Component.translatable(lines.get(level.random.nextInt(lines.size()))));
        }
    }

    /** When the rain next comes or goes, from the world's own weather clock. */
    public record Weather() implements Vision {
        static final MapCodec<Weather> CODEC = MapCodec.unit(new Weather());

        @Override
        public MapCodec<Weather> codec() {
            return CODEC;
        }

        @Override
        public Optional<Component> tell(ServerLevel level, ServerPlayer player) {
            // the simulated weather (api/weather) runs its own worlds; there, this clock says nothing
            if (!level.dimensionType().hasSkyLight() || !level.getGameRules().getBoolean(
                    net.minecraft.world.level.GameRules.RULE_WEATHER_CYCLE)
                    || com.porcupinestudios.ringbearer.api.weather.Weathers.simulated(level)
                    || !(level.getServer().overworld().getLevelData() instanceof ServerLevelData data)) {
                return Optional.empty();
            }
            int ticks = data.getClearWeatherTime() > 0 ? data.getClearWeatherTime() + 12000 : data.getRainTime();
            String key = data.isRaining() ? "ood.tardis_rb.dream.rain_ends" : "ood.tardis_rb.dream.rain_comes";
            return Optional.of(Component.translatable(key, Math.max(1, Math.round(ticks / 1200f))));
        }
    }

    /** The way to the nearest structure of a tag: its direction and roughly how far. */
    public record Way(TagKey<Structure> structures, int chunks, String line) implements Vision {
        static final MapCodec<Way> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
                TagKey.codec(Registries.STRUCTURE).fieldOf("structures").forGetter(Way::structures),
                Codec.intRange(1, 100).optionalFieldOf("chunks", 50).forGetter(Way::chunks),
                Codec.STRING.fieldOf("line").forGetter(Way::line))
                .apply(i, Way::new));

        @Override
        public MapCodec<Way> codec() {
            return CODEC;
        }

        @Override
        public Optional<Component> tell(ServerLevel level, ServerPlayer player) {
            BlockPos at = level.findNearestMapStructure(structures, player.blockPosition(), chunks, false);
            if (at == null) {
                return Optional.empty();
            }
            double dx = at.getX() - player.getX(), dz = at.getZ() - player.getZ();
            return Optional.of(Component.translatable(line, Component.translatable("ood.tardis_rb.way."
                    + direction(dx, dz)), Math.max(50, Math.round(Math.sqrt(dx * dx + dz * dz) / 50) * 50)));
        }

        /** One of the eight winds; +x is east, +z south. */
        public static String direction(double dx, double dz) {
            String[] names = {"e", "se", "s", "sw", "w", "nw", "n", "ne"};
            return names[Math.floorMod((int) Math.round(Math.atan2(dz, dx) / (Math.PI / 4)), 8)];
        }
    }

    /** Dreams for a player: tries the dreams they may hear in a weighted random order until one has something to say. */
    static Optional<Component> dream(ServerLevel level, ServerPlayer player, Standing standing) {
        List<Dream> open = new ArrayList<>();
        for (var e : OodData.sorted(OodData.DREAMS)) {
            Dream d = e.getValue();
            if (standing.atLeast(d.standing())
                    && d.requirements().map(c -> c.test(ConditionContext.of(player))).orElse(true)) {
                open.add(d);
            }
        }
        while (!open.isEmpty()) {
            int at = level.random.nextInt(open.stream().mapToInt(Dream::weight).sum());
            Dream pick = open.getFirst();
            for (Dream d : open) {
                at -= d.weight();
                if (at < 0) {
                    pick = d;
                    break;
                }
            }
            Optional<Component> told = pick.vision().tell(level, player);
            if (told.isPresent()) {
                return told;
            }
            open.remove(pick);
        }
        return Optional.empty();
    }
}
