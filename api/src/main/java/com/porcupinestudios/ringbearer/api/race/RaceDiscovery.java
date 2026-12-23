package com.porcupinestudios.ringbearer.api.race;

import com.porcupinestudios.ringbearer.api.ApiConfig;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Function;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

/**
 * Which races a player has come across: their own, and any they have seen up close (config
 * {@code races.discoverRange}). Other players count as the race they look like. A mod with people of its own says what
 * race they are with {@link #people}.
 */
public final class RaceDiscovery {
    /** Ticks between looks round each player. */
    private static final int EVERY = 40;

    private static final List<Function<LivingEntity, Optional<ResourceLocation>>> PEOPLE = new CopyOnWriteArrayList<>();

    private RaceDiscovery() {}

    static void register() {
        people(e -> e instanceof ServerPlayer p ? Races.shown(p) : Optional.empty());
        NeoForge.EVENT_BUS.addListener((PlayerTickEvent.Post e) -> {
            if (e.getEntity() instanceof ServerPlayer p && (p.tickCount + p.getId()) % EVERY == 0 && !p.isSpectator()) {
                look(p);
            }
        });
    }

    /** Adds a rule for what race a living thing is (empty: none it knows). */
    public static void people(Function<LivingEntity, Optional<ResourceLocation>> rule) {
        PEOPLE.add(rule);
    }

    /** The race of a living thing, if any mod knows it and it is in the data. */
    public static Optional<ResourceLocation> raceOf(LivingEntity entity) {
        for (var rule : PEOPLE) {
            Optional<ResourceLocation> race = rule.apply(entity).filter(Races.all()::containsKey);
            if (race.isPresent()) {
                return race;
            }
        }
        return Optional.empty();
    }

    /** Whether the player has come across this race, or is of it. */
    public static boolean knows(ServerPlayer player, ResourceLocation race) {
        return Races.of(player).filter(race::equals).isPresent() || player.getData(Races.DISCOVERED).contains(race);
    }

    /** The races the player knows, in picker order. */
    public static List<ResourceLocation> known(ServerPlayer player) {
        return Races.sorted().stream().map(java.util.Map.Entry::getKey).filter(id -> knows(player, id)).toList();
    }

    /** The player learns of a race (a book, a quest). False if they already had. */
    public static boolean discover(ServerPlayer player, ResourceLocation race) {
        Set<ResourceLocation> known = new LinkedHashSet<>(player.getData(Races.DISCOVERED));
        if (!known.add(race)) {
            return false;
        }
        player.setData(Races.DISCOVERED, List.copyOf(known));
        return true;
    }

    /** Looks round the player for races they haven't met. */
    static void look(ServerPlayer player) {
        double range = ApiConfig.RACE_DISCOVER_RANGE.get();
        if (range <= 0 || Races.all().isEmpty()) {
            return;
        }
        for (LivingEntity e : player.level().getEntitiesOfClass(LivingEntity.class,
                player.getBoundingBox().inflate(range), e -> e != player && !e.isInvisible())) {
            raceOf(e).filter(race -> !player.getData(Races.DISCOVERED).contains(race))
                    .filter(race -> player.hasLineOfSight(e)).ifPresent(race -> discover(player, race));
        }
    }
}
