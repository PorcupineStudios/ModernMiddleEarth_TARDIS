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
 * @param regions   named areas written large across the chart (Core Worlds, Outer Rim)
 * @param autoLanes also join each star to this many of its nearest neighbours, then add the shortest lanes that join
 *                  any clusters left apart, so every system is connected (0: only the listed lanes)
 */
public record MapGalaxy(ResourceLocation id, String name, List<Star> stars, List<Lane> lanes, List<Region> regions,
        int autoLanes) {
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
            Region.CODEC.listOf().optionalFieldOf("regions", List.of()).forGetter(MapGalaxy::regions),
            Codec.intRange(0, 8).optionalFieldOf("auto_lanes", 0).forGetter(MapGalaxy::autoLanes))
            .apply(i, (n, s, l, r, a) -> new MapGalaxy(null, n, s, l, r, a)));

    public MapGalaxy withId(ResourceLocation id) {
        return new MapGalaxy(id, name, stars, lanes, regions, autoLanes);
    }

    /** Every lane to draw: the listed ones, then each star to its {@code autoLanes} nearest, each pair once. */
    public List<Lane> allLanes() {
        List<Lane> out = new java.util.ArrayList<>(lanes);
        java.util.Set<String> seen = new java.util.HashSet<>();
        for (Lane l : lanes) {
            seen.add(pair(l.from(), l.to()));
        }
        for (Star a : stars) {
            List<Star> near = stars.stream().filter(b -> b != a)
                    .sorted(java.util.Comparator.comparingDouble(b -> Math.hypot(b.x() - a.x(), b.y() - a.y())))
                    .limit(autoLanes).toList();
            for (Star b : near) {
                if (seen.add(pair(a.id(), b.id()))) {
                    out.add(new Lane(a.id(), b.id(), "auto"));
                }
            }
        }
        if (autoLanes > 0) {
            joinUp(out, seen);
        }
        return out;
    }

    /** Adds the shortest lanes that join separate clusters until every star can reach every other (Kruskal). */
    private void joinUp(List<Lane> out, java.util.Set<String> seen) {
        java.util.Map<String, String> root = new java.util.HashMap<>();
        stars.forEach(st -> root.put(st.id(), st.id()));
        java.util.function.UnaryOperator<String> find = new java.util.function.UnaryOperator<>() {
            @Override
            public String apply(String x) {
                while (!root.get(x).equals(x)) {
                    x = root.get(x);
                }
                return x;
            }
        };
        for (Lane l : out) {
            if (root.containsKey(l.from()) && root.containsKey(l.to())) {
                root.put(find.apply(l.from()), find.apply(l.to()));
            }
        }
        List<Star[]> pairs = new java.util.ArrayList<>();
        for (int i = 0; i < stars.size(); i++) {
            for (int j = i + 1; j < stars.size(); j++) {
                pairs.add(new Star[] {stars.get(i), stars.get(j)});
            }
        }
        pairs.sort(java.util.Comparator.comparingDouble(p -> Math.hypot(p[0].x() - p[1].x(), p[0].y() - p[1].y())));
        for (Star[] p : pairs) {
            String ra = find.apply(p[0].id());
            String rb = find.apply(p[1].id());
            if (!ra.equals(rb)) {
                root.put(ra, rb);
                seen.add(pair(p[0].id(), p[1].id()));
                out.add(new Lane(p[0].id(), p[1].id(), "auto"));
            }
        }
    }

    private static String pair(String a, String b) {
        return a.compareTo(b) < 0 ? a + "\0" + b : b + "\0" + a;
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
