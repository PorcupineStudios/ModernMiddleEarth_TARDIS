package com.porcupinestudios.lotrport.player;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.UnaryOperator;
import net.minecraft.resources.ResourceLocation;

/**
 * A player's LOTR state, stored on the player as a data attachment (replaces {@code LOTRPlayerData}). Immutable: change
 * it through {@link com.porcupinestudios.lotrport.faction.Alignment}, which fires events and writes history.
 *
 * @param dataVersion saved layout version; bump it and migrate in {@link #CODEC} when the layout changes (2: pledge
 *     state, faction stats and seen messages; version 1 saves read with those empty)
 * @param alignment alignment per faction id; a faction missing from the map is 0
 * @param pledge the faction the player is pledged to, if any
 * @param pledging a broken pledge's cooldown and the pledge-kill grace (LOTR's pledgeBreakCooldown, pledgeKillCooldown)
 * @param stats what the player has done for or against each faction (LOTR's LOTRFactionData), for the Factions screen
 * @param seen one-time messages already shown (the alignment drain's explanation)
 */
public record PlayerLotrData(int dataVersion, Map<ResourceLocation, Float> alignment, Optional<ResourceLocation> pledge,
        Pledging pledging, Map<ResourceLocation, FactionStats> stats, List<String> seen) {
    public static final int DATA_VERSION = 2;
    public static final PlayerLotrData EMPTY = new PlayerLotrData(DATA_VERSION, Map.of(), Optional.empty(),
            Pledging.NONE, Map.of(), List.of());

    /**
     * A broken pledge and the pledge-kill grace, as overworld game times.
     *
     * @param broken the faction whose pledge was broken last, while its cooldown runs
     * @param cooldownUntil game time a new pledge is allowed again
     * @param cooldownLength the whole cooldown in ticks (for the Factions screen's bar)
     * @param killGraceUntil game time until which a second kill of the pledged faction's people breaks the pledge
     */
    public record Pledging(Optional<ResourceLocation> broken, long cooldownUntil, int cooldownLength,
            long killGraceUntil) {
        public static final Pledging NONE = new Pledging(Optional.empty(), 0L, 0, 0L);
        public static final Codec<Pledging> CODEC = RecordCodecBuilder.create(i -> i.group(
                ResourceLocation.CODEC.optionalFieldOf("broken").forGetter(Pledging::broken),
                Codec.LONG.optionalFieldOf("cooldown_until", 0L).forGetter(Pledging::cooldownUntil),
                Codec.INT.optionalFieldOf("cooldown_length", 0).forGetter(Pledging::cooldownLength),
                Codec.LONG.optionalFieldOf("kill_grace_until", 0L).forGetter(Pledging::killGraceUntil))
                .apply(i, Pledging::new));

        /** Ticks left before a new pledge is allowed (0 = free to pledge). */
        public long cooldownLeft(long now) {
            return Math.max(0L, cooldownUntil - now);
        }
    }

    /**
     * LOTR's per-faction record: enemies of the faction killed, its own people killed, trades, hires and mini-quests.
     */
    public record FactionStats(int enemiesKilled, int npcsKilled, int trades, int hires, int miniquests) {
        public static final FactionStats NONE = new FactionStats(0, 0, 0, 0, 0);
        public static final Codec<FactionStats> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.INT.optionalFieldOf("enemies_killed", 0).forGetter(FactionStats::enemiesKilled),
                Codec.INT.optionalFieldOf("npcs_killed", 0).forGetter(FactionStats::npcsKilled),
                Codec.INT.optionalFieldOf("trades", 0).forGetter(FactionStats::trades),
                Codec.INT.optionalFieldOf("hires", 0).forGetter(FactionStats::hires),
                Codec.INT.optionalFieldOf("miniquests", 0).forGetter(FactionStats::miniquests))
                .apply(i, FactionStats::new));

        public FactionStats addEnemyKill() {
            return new FactionStats(enemiesKilled + 1, npcsKilled, trades, hires, miniquests);
        }

        public FactionStats addNpcKill() {
            return new FactionStats(enemiesKilled, npcsKilled + 1, trades, hires, miniquests);
        }

        public FactionStats addTrade() {
            return new FactionStats(enemiesKilled, npcsKilled, trades + 1, hires, miniquests);
        }

        public FactionStats addHire() {
            return new FactionStats(enemiesKilled, npcsKilled, trades, hires + 1, miniquests);
        }

        public FactionStats addMiniquest() {
            return new FactionStats(enemiesKilled, npcsKilled, trades, hires, miniquests + 1);
        }
    }

    public static final Codec<PlayerLotrData> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.INT.optionalFieldOf("dataVersion", DATA_VERSION).forGetter(PlayerLotrData::dataVersion),
            Codec.unboundedMap(ResourceLocation.CODEC, Codec.FLOAT)
                    .optionalFieldOf("alignment", Map.of()).forGetter(PlayerLotrData::alignment),
            ResourceLocation.CODEC.optionalFieldOf("pledge").forGetter(PlayerLotrData::pledge),
            Pledging.CODEC.optionalFieldOf("pledging", Pledging.NONE).forGetter(PlayerLotrData::pledging),
            Codec.unboundedMap(ResourceLocation.CODEC, FactionStats.CODEC)
                    .optionalFieldOf("stats", Map.of()).forGetter(PlayerLotrData::stats),
            Codec.STRING.listOf().optionalFieldOf("seen", List.of()).forGetter(PlayerLotrData::seen))
            // version 1 had only alignment and pledge: the rest reads as empty, so no migration step is needed
            .apply(i, (version, alignment, pledge, pledging, stats, seen) -> new PlayerLotrData(DATA_VERSION,
                    Map.copyOf(alignment), pledge, pledging, Map.copyOf(stats), List.copyOf(seen))));

    public float alignment(ResourceLocation faction) {
        return alignment.getOrDefault(faction, 0f);
    }

    public FactionStats stats(ResourceLocation faction) {
        return stats.getOrDefault(faction, FactionStats.NONE);
    }

    public PlayerLotrData withAlignment(ResourceLocation faction, float value) {
        Map<ResourceLocation, Float> copy = new HashMap<>(alignment);
        if (value == 0f) {
            copy.remove(faction);
        } else {
            copy.put(faction, value);
        }
        return new PlayerLotrData(DATA_VERSION, Map.copyOf(copy), pledge, pledging, stats, seen);
    }

    public PlayerLotrData withPledge(Optional<ResourceLocation> faction) {
        return new PlayerLotrData(DATA_VERSION, alignment, faction, pledging, stats, seen);
    }

    public PlayerLotrData withPledging(Pledging value) {
        return new PlayerLotrData(DATA_VERSION, alignment, pledge, value, stats, seen);
    }

    public PlayerLotrData withStats(ResourceLocation faction, UnaryOperator<FactionStats> change) {
        Map<ResourceLocation, FactionStats> copy = new HashMap<>(stats);
        copy.put(faction, change.apply(stats(faction)));
        return new PlayerLotrData(DATA_VERSION, alignment, pledge, pledging, Map.copyOf(copy), seen);
    }

    public boolean hasSeen(String message) {
        return seen.contains(message);
    }

    public PlayerLotrData withSeen(String message) {
        if (seen.contains(message)) {
            return this;
        }
        List<String> copy = new ArrayList<>(seen);
        copy.add(message);
        return new PlayerLotrData(DATA_VERSION, alignment, pledge, pledging, stats, List.copyOf(copy));
    }
}
