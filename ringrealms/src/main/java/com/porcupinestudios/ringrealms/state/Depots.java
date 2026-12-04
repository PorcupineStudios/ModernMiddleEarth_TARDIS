package com.porcupinestudios.ringrealms.state;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.UUIDUtil;
import net.minecraft.resources.ResourceLocation;

/**
 * Where a colony's goods are besides its stores: each workplace's depot (by place key, {@code room:<id>} or
 * {@code site:<id>}) and the couriers' trips under way, with what they carry, so nothing is lost when a body goes
 * away or the server stops. See {@code sim/Logistics}.
 */
public final class Depots {
    /** One stop of a trip: what is taken from the place's goods and what is left there. */
    public record Stop(String key, Map<ResourceLocation, Integer> take, Map<ResourceLocation, Integer> drop) {
        public static final Codec<Stop> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.STRING.fieldOf("key").forGetter(Stop::key),
                Codec.unboundedMap(ResourceLocation.CODEC, Codec.INT).optionalFieldOf("take", Map.of())
                        .forGetter(Stop::take),
                Codec.unboundedMap(ResourceLocation.CODEC, Codec.INT).optionalFieldOf("drop", Map.of())
                        .forGetter(Stop::drop))
                .apply(i, Stop::new));
    }

    /** A trip a courier has taken on: its stops in order, the next one, and what it carries now. */
    public static final class Trip {
        public static final Codec<Trip> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.INT.fieldOf("id").forGetter(t -> t.id),
                UUIDUtil.CODEC.optionalFieldOf("courier").forGetter(t -> Optional.ofNullable(t.courier)),
                Stop.CODEC.listOf().fieldOf("stops").forGetter(t -> t.stops),
                Codec.INT.optionalFieldOf("at", 0).forGetter(t -> t.at),
                Stock.CODEC.optionalFieldOf("carry", new Stock()).forGetter(t -> t.carry))
                .apply(i, (id, c, s, at, carry) -> new Trip(id, c.orElse(null), s, at, carry)));

        public final int id;
        public final UUID courier;
        public final List<Stop> stops;
        public int at;
        public final Stock carry;

        public Trip(int id, UUID courier, List<Stop> stops, int at, Stock carry) {
            this.id = id;
            this.courier = courier;
            this.stops = List.copyOf(stops);
            this.at = at;
            this.carry = carry;
        }

        public boolean done() {
            return at >= stops.size();
        }

        public Stop next() {
            return done() ? null : stops.get(at);
        }
    }

    public static final Codec<Depots> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.unboundedMap(Codec.STRING, Stock.CODEC).optionalFieldOf("stores", Map.of()).forGetter(d -> d.stores),
            Trip.CODEC.listOf().optionalFieldOf("trips", List.of()).forGetter(d -> d.trips),
            Codec.INT.optionalFieldOf("next_trip", 1).forGetter(d -> d.nextTrip),
            Codec.unboundedMap(Codec.STRING, Stock.CODEC).optionalFieldOf("shown", Map.of()).forGetter(d -> d.shown),
            Codec.unboundedMap(Codec.STRING, Codec.STRING).optionalFieldOf("shown_by", Map.of())
                    .forGetter(d -> d.shownBy))
            .apply(i, Depots::new));

    public final Map<String, Stock> stores;
    public final List<Trip> trips;
    public int nextTrip;
    /** What each chest (by packed position) last showed, and whose goods those were ({@code sim/Chests}). */
    public final Map<String, Stock> shown;
    public final Map<String, String> shownBy;

    public Depots() {
        this(Map.of(), List.of(), 1, Map.of(), Map.of());
    }

    private Depots(Map<String, Stock> stores, List<Trip> trips, int nextTrip, Map<String, Stock> shown,
            Map<String, String> shownBy) {
        this.stores = new HashMap<>(stores);
        this.trips = new ArrayList<>(trips);
        this.nextTrip = nextTrip;
        this.shown = new HashMap<>(shown);
        this.shownBy = new HashMap<>(shownBy);
    }
}
