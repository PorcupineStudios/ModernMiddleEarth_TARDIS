package com.porcupinestudios.ringbearer.api.provider;

import net.neoforged.bus.api.Event;
import net.neoforged.fml.event.IModBusEvent;

/** Fired once on the mod bus during common setup. Mods add their providers here. */
public final class RegisterProvidersEvent extends Event implements IModBusEvent {
    private final Providers.Builder builder;

    RegisterProvidersEvent(Providers.Builder builder) {
        this.builder = builder;
    }

    public void crashSite(CrashSiteProvider provider) {
        builder.crashSites.add(provider);
    }

    /**
     * A world players can start in (its dimension, priority and how to find its spawn): the highest priority is the
     * default start world ({@link com.porcupinestudios.ringbearer.api.world.Worlds}).
     */
    public void startWorld(com.porcupinestudios.ringbearer.api.world.StartWorld world) {
        builder.startWorlds.add(world);
    }

    public void researchers(ResearcherProvider provider) {
        builder.researchers.add(provider);
    }

    public void planet(PlanetProvider provider) {
        builder.planets.add(provider);
    }

    /** The season at a place: colours, snow, crops ({@link Providers#season}). */
    public void season(SeasonProvider provider) {
        builder.seasons.add(provider);
    }

    /** Roads for caravans and other unseen travellers ({@link Providers#road}). */
    public void road(RoadProvider provider) {
        builder.roads.add(provider);
    }

    /** Where people live together ({@link Providers#town}, {@link Providers#stranger}). */
    public void towns(TownsProvider provider) {
        builder.towns.add(provider);
    }

    /** People whose lives are data (colonists): {@code api/docs/people.md}. */
    public void people(com.porcupinestudios.ringbearer.api.people.PeopleProvider provider) {
        builder.people.add(provider);
    }

    /** The air temperature at a place, for colonists, crops and the like ({@link Providers#temperature}). */
    public void temperature(TemperatureProvider provider) {
        builder.temperatures.add(provider);
    }

    /** The wind at a place, for sails, windmills and the like ({@link Providers#wind}). */
    public void wind(WindProvider provider) {
        builder.winds.add(provider);
    }

    /** Time travel: which tick each player is visiting. */
    public void time(TimeProvider provider) {
        builder.times.add(provider);
    }

    /** How the world's days and years run: day length, seasons, daylight ({@link Providers#dayModel}). */
    public void dayModel(DayModelProvider provider) {
        builder.dayModels.add(provider);
    }

    /**
     * Something that is different at another moment and must change for a time traveller (the sky, the weather,
     * alignment...): see {@code api/docs/time-layers.md}. Layers run in {@link
     * com.porcupinestudios.ringbearer.api.time.TimeLayer#order} order.
     */
    public void timeLayer(com.porcupinestudios.ringbearer.api.time.TimeLayer layer) {
        builder.timeLayers.add(layer);
    }

    /**
     * Dimensions whose block changes the block recorder must not record (a TARDIS interior, past worlds): the test
     * returns true for those.
     */
    public void unrecorded(java.util.function.Predicate<net.minecraft.resources.ResourceKey<net.minecraft.world.level.Level>> test) {
        builder.unrecorded.add(test);
    }

    /** A rule that prices a paradoxical action ({@code paradox/ParadoxRule}). */
    public void paradoxRule(com.porcupinestudios.ringbearer.api.paradox.ParadoxRule rule) {
        builder.paradoxRules.add(rule);
    }

    /** Where in the past a player stands (the mod that makes past worlds). */
    public void past(PastProvider provider) {
        builder.pasts.add(provider);
    }

    /**
     * How a timeline's time runs, for a world that keeps time its own way (replaces the timeline data's straight line;
     * {@code age/TimelineClock}). The last one registered for a timeline wins.
     */
    public void timelineClock(net.minecraft.resources.ResourceLocation timeline,
            com.porcupinestudios.ringbearer.api.age.TimelineClock clock) {
        builder.timelineClocks.put(timeline, clock);
    }

    /** A world map the shared map key opens where it fits ({@link MapProvider}, {@link Providers#mapFor}). */
    public void map(MapProvider provider) {
        builder.maps.add(provider);
    }

    /** Asks the entity recorder to also keep entities that aren't living (vehicles, displays...): {@code record/EntityLog}. */
    public void recordedEntity(java.util.function.Predicate<net.minecraft.world.entity.Entity> test) {
        builder.recordedEntities.add(test);
    }
}
