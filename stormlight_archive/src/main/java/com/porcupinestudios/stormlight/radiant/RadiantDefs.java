package com.porcupinestudios.stormlight.radiant;

import com.google.gson.JsonElement;
import com.mojang.serialization.Codec;
import com.mojang.serialization.JsonOps;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.porcupinestudios.ringbearer.api.condition.Condition;
import com.porcupinestudios.ringbearer.api.condition.Conditions;
import com.porcupinestudios.stormlight.StormlightArchive;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import javax.annotation.Nullable;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;

/**
 * The orders, spren peoples, trials and numbers, from {@code data/<ns>/radiant/}: {@code orders/<order>.json},
 * {@code factions/<spren kind>.json}, {@code trials/<name>.json} and {@code settings.json}. All reload with
 * {@code /reload}; a file that can't be read is logged and left out.
 */
public final class RadiantDefs {
    private RadiantDefs() {}

    /**
     * One Ideal: its words, the quest that earns it ({@code condition}, asked about the player) and what it unlocks.
     * {@code truth} Ideals have no set words: they are sworn by owning up to a failure (Lightweavers).
     */
    public record Ideal(Component words, Component quest, Condition condition, List<String> unlocks, boolean truth) {
        static final Codec<Ideal> CODEC = RecordCodecBuilder.create(i -> i.group(
                ComponentSerialization.CODEC.fieldOf("words").forGetter(Ideal::words),
                ComponentSerialization.CODEC.fieldOf("quest").forGetter(Ideal::quest),
                Conditions.CODEC.fieldOf("condition").forGetter(Ideal::condition),
                Codec.STRING.listOf().optionalFieldOf("unlocks", List.of()).forGetter(Ideal::unlocks),
                Codec.BOOL.optionalFieldOf("truth", false).forGetter(Ideal::truth)).apply(i, Ideal::new));
    }

    /** A deed that strains the bond, once {@code from_ideal} is sworn; {@code off_at_fifth}: forgiven at the Fifth. */
    public record Lapse(String deed, double strain, int fromIdeal, boolean offAtFifth, Component reproach) {
        static final Codec<Lapse> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.STRING.fieldOf("deed").forGetter(Lapse::deed),
                Codec.DOUBLE.optionalFieldOf("strain", 1d).forGetter(Lapse::strain),
                Codec.INT.optionalFieldOf("from_ideal", 1).forGetter(Lapse::fromIdeal),
                Codec.BOOL.optionalFieldOf("off_at_fifth", true).forGetter(Lapse::offAtFifth),
                ComponentSerialization.CODEC.fieldOf("reproach").forGetter(Lapse::reproach)).apply(i, Lapse::new));
    }

    /**
     * What betrayal costs: the deeds that are one, the standing the dead spren's own people is set to, and what every
     * other people takes away.
     */
    public record Betrayal(List<String> deeds, int own, int others) {
        static final Betrayal DEFAULT = new Betrayal(List.of("killed_charge"), -1000, -400);
        static final Codec<Betrayal> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.STRING.listOf().optionalFieldOf("deeds", DEFAULT.deeds).forGetter(Betrayal::deeds),
                Codec.INT.optionalFieldOf("own_kind_set_to", DEFAULT.own).forGetter(Betrayal::own),
                Codec.INT.optionalFieldOf("others", DEFAULT.others).forGetter(Betrayal::others))
                .apply(i, Betrayal::new));
    }

    /**
     * @param drawnBy how much each deed draws this order's spren to a player with no bond
     * @param capacity the Stormlight held at each Ideal, First to Fifth
     * @param amends how much strain each deed makes good
     * @param squireSurges the Surges a squire of this order borrows, weakly
     */
    public record Order(Component name, ResourceLocation spren, int color, List<String> surges, List<Ideal> ideals,
            Map<String, Double> drawnBy, List<Float> capacity, List<Lapse> lapses, Map<String, Double> amends,
            Betrayal betrayal, List<String> squireSurges) {
        static final Codec<Order> CODEC = RecordCodecBuilder.<Order>create(i -> i.group(
                ComponentSerialization.CODEC.fieldOf("name").forGetter(Order::name),
                ResourceLocation.CODEC.fieldOf("spren").forGetter(Order::spren),
                Codec.STRING.xmap(s -> Integer.parseInt(s, 16), Integer::toHexString).fieldOf("color").forGetter(Order::color),
                Codec.STRING.listOf().fieldOf("surges").forGetter(Order::surges),
                Ideal.CODEC.listOf(1, 5).fieldOf("ideals").forGetter(Order::ideals),
                Codec.unboundedMap(Codec.STRING, Codec.DOUBLE).fieldOf("drawn_by").forGetter(Order::drawnBy),
                Codec.FLOAT.listOf(1, 5).fieldOf("stormlight").forGetter(Order::capacity),
                Lapse.CODEC.listOf().optionalFieldOf("lapses", List.of()).forGetter(Order::lapses),
                Codec.unboundedMap(Codec.STRING, Codec.DOUBLE).optionalFieldOf("amends", Map.of()).forGetter(Order::amends),
                Betrayal.CODEC.optionalFieldOf("betrayal", Betrayal.DEFAULT).forGetter(Order::betrayal),
                Codec.STRING.listOf().optionalFieldOf("squire_surges", List.of()).forGetter(Order::squireSurges))
                .apply(i, Order::new));

        /** How much Stormlight a player at an Ideal can hold. */
        public float capacityAt(int ideal) {
            return ideal <= 0 ? 0 : capacity.get(Math.min(ideal, capacity.size()) - 1);
        }

        /** Everything unlocked by the Ideals up to this one. */
        public List<String> unlocksAt(int ideal) {
            return ideals.stream().limit(Math.max(0, ideal)).flatMap(x -> x.unlocks().stream()).distinct().toList();
        }
    }

    /** One step of the way back to a people's trust: a deed done so many times. */
    public record WayStep(String deed, int count, Component text) {
        static final Codec<WayStep> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.STRING.fieldOf("deed").forGetter(WayStep::deed),
                Codec.INT.optionalFieldOf("count", 1).forGetter(WayStep::count),
                ComponentSerialization.CODEC.fieldOf("text").forGetter(WayStep::text)).apply(i, WayStep::new));
    }

    /**
     * A people of spren. Standing runs from -1000 to 1000. At {@code pit} or under, ordinary deeds change nothing: only
     * {@code way_back}, in order, climbs out, to {@code way_back_to}.
     */
    public record Faction(Component name, Map<String, Integer> deeds, int refuse, int pit, List<WayStep> wayBack,
            int wayBackTo) {
        static final Codec<Faction> CODEC = RecordCodecBuilder.create(i -> i.group(
                ComponentSerialization.CODEC.fieldOf("name").forGetter(Faction::name),
                Codec.unboundedMap(Codec.STRING, Codec.INT).optionalFieldOf("deeds", Map.of()).forGetter(Faction::deeds),
                Codec.INT.optionalFieldOf("refuse_bond_at", -500).forGetter(Faction::refuse),
                Codec.INT.optionalFieldOf("pit", -800).forGetter(Faction::pit),
                WayStep.CODEC.listOf().optionalFieldOf("way_back", List.of()).forGetter(Faction::wayBack),
                Codec.INT.optionalFieldOf("way_back_to", -150).forGetter(Faction::wayBackTo)).apply(i, Faction::new));
    }

    /**
     * A situation the world sets up for a player who needs {@code deed}: someone hurt, perhaps set upon, perhaps past
     * saving ({@code doomed}).
     */
    public record Trial(String deed, ResourceLocation person, double maxHealth, float health, boolean doomed, int doomedTicks,
            List<ResourceLocation> foes, Component call) {
        static final Codec<Trial> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.STRING.fieldOf("deed").forGetter(Trial::deed),
                ResourceLocation.CODEC.fieldOf("person").forGetter(Trial::person),
                Codec.DOUBLE.optionalFieldOf("max_health", 20d).forGetter(Trial::maxHealth),
                Codec.FLOAT.optionalFieldOf("health", 1f).forGetter(Trial::health),
                Codec.BOOL.optionalFieldOf("doomed", false).forGetter(Trial::doomed),
                Codec.INT.optionalFieldOf("doomed_ticks", 2400).forGetter(Trial::doomedTicks),
                ResourceLocation.CODEC.listOf().optionalFieldOf("foes", List.of()).forGetter(Trial::foes),
                ComponentSerialization.CODEC.fieldOf("call").forGetter(Trial::call)).apply(i, Trial::new));
    }

    private static volatile Map<ResourceLocation, Order> orders = Map.of();
    private static volatile Map<ResourceLocation, Faction> factions = Map.of();
    private static volatile Map<ResourceLocation, Trial> trials = Map.of();
    private static volatile RadiantSettings settings = RadiantSettings.DEFAULT;

    public static Map<ResourceLocation, Order> orders() {
        return orders;
    }

    @Nullable
    public static Order order(@Nullable ResourceLocation id) {
        return id == null ? null : orders.get(id);
    }

    static Optional<Order> order(Optional<ResourceLocation> id) {
        return id.map(orders::get);
    }

    /** The order a kind of spren bonds into, or null when it isn't designed yet. */
    @Nullable
    public static ResourceLocation orderOf(ResourceLocation spren) {
        for (var e : orders.entrySet()) {
            if (e.getValue().spren().equals(spren)) {
                return e.getKey();
            }
        }
        return null;
    }

    public static Map<ResourceLocation, Faction> factions() {
        return factions;
    }

    public static Map<ResourceLocation, Trial> trials() {
        return trials;
    }

    public static RadiantSettings settings() {
        return settings;
    }

    static final class Loader extends SimpleJsonResourceReloadListener {
        Loader() {
            super(new com.google.gson.Gson(), "radiant");
        }

        @Override
        protected void apply(Map<ResourceLocation, JsonElement> files, ResourceManager manager, ProfilerFiller profiler) {
            orders = read(files, "orders/", Order.CODEC);
            factions = read(files, "factions/", Faction.CODEC);
            trials = read(files, "trials/", Trial.CODEC);
            RadiantSettings s = read(files, "settings", RadiantSettings.CODEC).get(StormlightArchive.id(""));
            settings = s != null ? s : RadiantSettings.DEFAULT;
        }

        private static <T> Map<ResourceLocation, T> read(Map<ResourceLocation, JsonElement> files, String folder,
                Codec<T> codec) {
            Map<ResourceLocation, T> out = new HashMap<>();
            files.forEach((id, json) -> {
                if (id.getPath().startsWith(folder)) {
                    codec.parse(JsonOps.INSTANCE, json)
                            .resultOrPartial(e -> StormlightArchive.LOG.error("[radiant] can't read {}: {}", id, e))
                            .ifPresent(v -> out.put(id.withPath(id.getPath().substring(folder.length())), v));
                }
            });
            return Map.copyOf(out);
        }
    }
}
