package com.porcupinestudios.ringbearer.api.client.map;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.porcupinestudios.ringbearer.api.map.ink.InkStyle;
import java.util.List;
import java.util.Optional;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

/**
 * A galaxy on the map: a flat chart of star systems for hyperdrives and long jumps (a Star Wars or Star Trek mod's
 * galaxy, the Cosmere's shards). Zoom out of a system that is on one to see it; click a star with a system to open it.
 * From code ({@link MapGalaxies#register}) or a client resource {@code assets/<ns>/map_galaxies/<name>.json}.
 *
 * @param stars   the systems, at their places in the galaxy's own units (the screen fits the whole galaxy)
 * @param lanes   routes between stars (hyperspace lanes, warp corridors), drawn as dotted ink
 * @param regions named areas written large across the chart (Core Worlds, Outer Rim)
 */
public record MapGalaxy(ResourceLocation id, String name, List<Star> stars, List<Lane> lanes, List<Region> regions) {
    /**
     * @param system the map system this star is, if it has one (click to open it)
     * @param size   how big its dot is, 1 an ordinary star
     */
    public record Star(String id, String name, double x, double y, int color, double size,
            Optional<ResourceLocation> system) {
        public static final Codec<Star> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.STRING.fieldOf("id").forGetter(Star::id),
                Codec.STRING.optionalFieldOf("name", "").forGetter(Star::name),
                Codec.DOUBLE.fieldOf("x").forGetter(Star::x),
                Codec.DOUBLE.fieldOf("y").forGetter(Star::y),
                InkStyle.COLOR.optionalFieldOf("color", 0xFFFFE9A0).forGetter(Star::color),
                Codec.doubleRange(0.1, 20).optionalFieldOf("size", 1.0).forGetter(Star::size),
                ResourceLocation.CODEC.optionalFieldOf("system").forGetter(Star::system))
                .apply(i, Star::new));

        public Component title() {
            if (!name.isEmpty()) {
                return Component.translatableWithFallback(name, name);
            }
            return system.flatMap(MapSystems::byId).map(MapSystem::title).orElse(Component.literal(id));
        }
    }

    /** A route between two stars, by their ids; {@code kind} is free text a mod may style by (hyperlane, corridor). */
    public record Lane(String from, String to, String kind) {
        public static final Codec<Lane> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.STRING.fieldOf("from").forGetter(Lane::from),
                Codec.STRING.fieldOf("to").forGetter(Lane::to),
                Codec.STRING.optionalFieldOf("kind", "lane").forGetter(Lane::kind))
                .apply(i, Lane::new));
    }

    /** A region's name written across the chart at x, y; {@code scale} 1 is ordinary text. */
    public record Region(String name, double x, double y, double scale) {
        public static final Codec<Region> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.STRING.fieldOf("name").forGetter(Region::name),
                Codec.DOUBLE.fieldOf("x").forGetter(Region::x),
                Codec.DOUBLE.fieldOf("y").forGetter(Region::y),
                Codec.doubleRange(0.5, 8).optionalFieldOf("scale", 2.0).forGetter(Region::scale))
                .apply(i, Region::new));

        public Component title() {
            return Component.translatableWithFallback(name, name);
        }
    }

    public static final Codec<MapGalaxy> FILE = RecordCodecBuilder.create(i -> i.group(
            Codec.STRING.optionalFieldOf("name", "").forGetter(MapGalaxy::name),
            Star.CODEC.listOf().fieldOf("stars").forGetter(MapGalaxy::stars),
            Lane.CODEC.listOf().optionalFieldOf("lanes", List.of()).forGetter(MapGalaxy::lanes),
            Region.CODEC.listOf().optionalFieldOf("regions", List.of()).forGetter(MapGalaxy::regions))
            .apply(i, (n, s, l, r) -> new MapGalaxy(null, n, s, l, r)));

    public MapGalaxy withId(ResourceLocation id) {
        return new MapGalaxy(id, name, stars, lanes, regions);
    }

    public Component title() {
        return name.isEmpty() ? Component.literal(id.getPath().replace('_', ' '))
                : Component.translatableWithFallback(name, name);
    }

    public Optional<Star> star(String id) {
        return stars.stream().filter(s -> s.id().equals(id)).findFirst();
    }

    /** The star that is a given map system. */
    public Optional<Star> starOf(ResourceLocation system) {
        return stars.stream().filter(s -> s.system().filter(system::equals).isPresent()).findFirst();
    }
}
