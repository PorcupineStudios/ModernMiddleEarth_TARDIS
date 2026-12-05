package com.porcupinestudios.ringrealms.state;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.UUIDUtil;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;

/**
 * A caravan prefab ({@code sim/Caravans}): a named group the owner formed from colonists and pack animals, which
 * rules name to send it. While it is out, {@code trip} holds its orders, its cargo and the coin it carries.
 */
public final class Caravan {
    /** What to sell (all over {@code keep}) and buy ({@code count}). */
    public record Order(ResourceLocation item, int count) {
        public static final Codec<Order> CODEC = RecordCodecBuilder.create(i -> i.group(
                ResourceLocation.CODEC.fieldOf("item").forGetter(Order::item),
                Codec.INT.fieldOf("count").forGetter(Order::count))
                .apply(i, Order::new));
    }

    /** A journey: out to {@code to}, trading, and back. */
    public static final class Trip {
        public static final Codec<Trip> CODEC = RecordCodecBuilder.create(i -> i.group(
                UUIDUtil.CODEC.fieldOf("to").forGetter(t -> t.to),
                Codec.STRING.optionalFieldOf("to_name", "").forGetter(t -> t.toName),
                Order.CODEC.listOf().optionalFieldOf("buy", List.of()).forGetter(t -> t.buy),
                Stock.CODEC.optionalFieldOf("cargo", new Stock()).forGetter(t -> t.cargo),
                Codec.LONG.optionalFieldOf("coins", 0L).forGetter(t -> t.coins),
                Codec.DOUBLE.optionalFieldOf("value_out", 0.0).forGetter(t -> t.valueOut),
                Codec.LONG.fieldOf("left").forGetter(t -> t.left),
                Codec.LONG.fieldOf("arrive").forGetter(t -> t.arrive),
                Codec.LONG.optionalFieldOf("home", 0L).forGetter(t -> t.home),
                Codec.BOOL.optionalFieldOf("back", false).forGetter(t -> t.back),
                CompoundTag.CODEC.listOf().optionalFieldOf("animals", List.of()).forGetter(t -> t.animals),
                Codec.STRING.optionalFieldOf("report", "").forGetter(t -> t.report),
                Codec.LONG.optionalFieldOf("depart", -1L).forGetter(t -> t.depart),
                net.minecraft.core.BlockPos.CODEC.listOf().optionalFieldOf("route", List.of()).forGetter(t -> t.route))
                .apply(i, Trip::new));

        public final UUID to;
        public final String toName;
        public final List<Order> buy;
        public final Stock cargo;
        /** Coin carried, in the home colony's units. */
        public long coins;
        /** What it set out with (cargo and coin), valued at home. */
        public double valueOut;
        public final long left;
        public final long arrive;
        /** When it gets home (set once it has traded). */
        public long home;
        public boolean back;
        /** The pack animals, taken out of the world while away. */
        public final List<CompoundTag> animals;
        public String report;
        /** When it sets off from the Town Hall, the members having gathered there since {@code left}. */
        public final long depart;
        /**
         * The way, from the home Hall to the far one (the way back runs it backwards): where the caravan is at any
         * tick follows from this and the trip's times alone, watched or not.
         */
        public final List<net.minecraft.core.BlockPos> route;

        public Trip(UUID to, String toName, List<Order> buy, Stock cargo, long coins, double valueOut, long left,
                long arrive, long home, boolean back, List<CompoundTag> animals, String report, long depart,
                List<net.minecraft.core.BlockPos> route) {
            this.depart = depart < 0 ? left : depart;
            this.route = List.copyOf(route);
            this.to = to;
            this.toName = toName;
            this.buy = List.copyOf(buy);
            this.cargo = cargo;
            this.coins = coins;
            this.valueOut = valueOut;
            this.left = left;
            this.arrive = arrive;
            this.home = home;
            this.back = back;
            this.animals = new ArrayList<>(animals);
            this.report = report;
        }
    }

    public static final Codec<Caravan> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.STRING.fieldOf("name").forGetter(c -> c.name),
            Codec.unboundedMap(Codec.STRING, Codec.STRING).optionalFieldOf("members", Map.of())
                    .forGetter(c -> toStrings(c.members)),
            UUIDUtil.CODEC.listOf().optionalFieldOf("animals", List.of()).forGetter(c -> c.animals),
            Trip.CODEC.optionalFieldOf("trip").forGetter(c -> Optional.ofNullable(c.trip)),
            Codec.DOUBLE.optionalFieldOf("last_profit", 0.0).forGetter(c -> c.lastProfit),
            Codec.INT.optionalFieldOf("trips", 0).forGetter(c -> c.trips),
            Codec.STRING.optionalFieldOf("last_report", "").forGetter(c -> c.lastReport))
            .apply(i, (n, m, a, t, p, k, r) -> new Caravan(n, fromStrings(m), a, t.orElse(null), p, k, r)));

    public static final String MERCHANT = "merchant";
    public static final String GUARD = "guard";
    public static final String DROVER = "drover";

    public final String name;
    /** Colonist id -> role (merchant, guard, drover). */
    public final Map<UUID, String> members;
    /** Pack animals' entity ids. */
    public final List<UUID> animals;
    public Trip trip;
    public double lastProfit;
    public int trips;
    public String lastReport;

    public Caravan(String name, Map<UUID, String> members, List<UUID> animals, Trip trip, double lastProfit,
            int trips, String lastReport) {
        this.name = name;
        this.members = new java.util.LinkedHashMap<>(members);
        this.animals = new ArrayList<>(animals);
        this.trip = trip;
        this.lastProfit = lastProfit;
        this.trips = trips;
        this.lastReport = lastReport;
    }

    private static Map<String, String> toStrings(Map<UUID, String> m) {
        Map<String, String> out = new java.util.LinkedHashMap<>();
        m.forEach((k, v) -> out.put(k.toString(), v));
        return out;
    }

    private static Map<UUID, String> fromStrings(Map<String, String> m) {
        Map<UUID, String> out = new java.util.LinkedHashMap<>();
        m.forEach((k, v) -> {
            try {
                out.put(UUID.fromString(k), v);
            } catch (IllegalArgumentException ignored) {
                // a bad id in a hand-edited save: dropped
            }
        });
        return out;
    }

    public boolean home() {
        return trip == null;
    }
}
