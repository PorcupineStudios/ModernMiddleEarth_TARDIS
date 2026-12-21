package com.porcupinestudios.ringbearer.api.client.map;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.porcupinestudios.ringbearer.api.map.ink.InkStyle;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;

/**
 * A star system on the map: a star (or none) and the bodies round it, seen from above like an orrery. A body may be a
 * dimension (click it to open its globe and map) or only a picture. Positions are in the system's own units, laid out
 * on screen to fit; a body with an {@code orbit_days} goes round its parent star (or {@code around} another body) as
 * the world's days pass. From code ({@link MapSystems#register}: the TARDIS mod's flyable systems) or a client resource
 * {@code assets/<ns>/map_systems/<name>.json} (a mod that only wants its planets on the map: Tatooine and its suns).
 *
 * @param stars several for binaries; each at its own position
 * @param space a dimension that is the system itself (the TARDIS mod's space), where the map opens on the orrery
 */
public record MapSystem(ResourceLocation id, String name, Optional<ResourceKey<Level>> space, List<Star> stars,
        List<Body> bodies) {
    public record Star(String name, double x, double z, double radius, int color, double y) {
        public static final Codec<Star> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.STRING.optionalFieldOf("name", "").forGetter(Star::name),
                Codec.DOUBLE.optionalFieldOf("x", 0.0).forGetter(Star::x),
                Codec.DOUBLE.optionalFieldOf("z", 0.0).forGetter(Star::z),
                Codec.doubleRange(0, 1e9).optionalFieldOf("radius", 600.0).forGetter(Star::radius),
                InkStyle.COLOR.optionalFieldOf("color", 0xFFFFE9A0).forGetter(Star::color),
                Codec.DOUBLE.optionalFieldOf("y", 0.0).forGetter(Star::y))
                .apply(i, Star::new));
    }

    /**
     * @param dimension the world this body is, if any
     * @param x         where it is (from its parent body's centre if it has one), in the system's units
     * @param around    a body it circles (a moon), else the system's centre
     * @param orbitDays days for one orbit; 0 stays where x, z put it
     * @param y         height above (or below) the system's plane, from its parent like x and z; the tilted view shows it
     * @param kind      what it is: {@code planet}, {@code moon} (drawn as globes) or {@code station} (an inked marker)
     * @param phase     degrees it has already gone round at day 0 (so bodies don't all start in a line)
     * @param texture   a picture to wrap round it; none: the dimension's globe, else its colour
     */
    public record Body(String id, String name, Optional<ResourceKey<Level>> dimension, double x, double z,
            double radius, int color, Optional<String> around, double orbitDays, double phase,
            Optional<ResourceLocation> texture, String kind, double y) {
        public static final Codec<Body> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.STRING.fieldOf("id").forGetter(Body::id),
                Codec.STRING.optionalFieldOf("name", "").forGetter(Body::name),
                ResourceKey.codec(Registries.DIMENSION).optionalFieldOf("dimension").forGetter(Body::dimension),
                Codec.DOUBLE.optionalFieldOf("x", 0.0).forGetter(Body::x),
                Codec.DOUBLE.optionalFieldOf("z", 0.0).forGetter(Body::z),
                Codec.doubleRange(0, 1e9).optionalFieldOf("radius", 160.0).forGetter(Body::radius),
                InkStyle.COLOR.optionalFieldOf("color", 0xFF8A9AA8).forGetter(Body::color),
                Codec.STRING.optionalFieldOf("around").forGetter(Body::around),
                Codec.DOUBLE.optionalFieldOf("orbit_days", 0.0).forGetter(Body::orbitDays),
                Codec.DOUBLE.optionalFieldOf("phase", 0.0).forGetter(Body::phase),
                ResourceLocation.CODEC.optionalFieldOf("texture").forGetter(Body::texture),
                Codec.STRING.optionalFieldOf("kind", "planet").forGetter(Body::kind),
                Codec.DOUBLE.optionalFieldOf("y", 0.0).forGetter(Body::y))
                .apply(i, Body::new));

        public boolean station() {
            return "station".equals(kind);
        }

        public Component title() {
            if (!name.isEmpty()) {
                return Component.translatableWithFallback(name, name);
            }
            if (dimension.isPresent()) {
                return MapAtlases.of(dimension.get()).title();
            }
            return Component.literal(id);
        }
    }

    public static final Codec<MapSystem> FILE = RecordCodecBuilder.create(i -> i.group(
            Codec.STRING.optionalFieldOf("name", "").forGetter(MapSystem::name),
            ResourceKey.codec(Registries.DIMENSION).optionalFieldOf("space").forGetter(MapSystem::space),
            Star.CODEC.listOf().optionalFieldOf("stars", List.of()).forGetter(MapSystem::stars),
            Body.CODEC.listOf().fieldOf("bodies").forGetter(MapSystem::bodies))
            .apply(i, (n, sp, s, b) -> new MapSystem(null, n, sp, s, b)));

    public MapSystem withId(ResourceLocation id) {
        return new MapSystem(id, name, space, stars, bodies);
    }

    public Component title() {
        return name.isEmpty() ? Component.literal(id.getPath().replace('_', ' '))
                : Component.translatableWithFallback(name, name);
    }

    public Optional<Body> bodyOf(ResourceKey<Level> dimension) {
        return bodies.stream().filter(b -> b.dimension().filter(dimension::equals).isPresent()).findFirst();
    }

    /** Where a body is on a given day (orbits turned by the days), in the system's units: x, z, then height y. */
    public double[] position(Body b, double day) {
        return position(b, day, 0);
    }

    private double[] position(Body b, double day, int depth) {
        double[] r = turn(b.x(), b.z(), b.orbitDays(), b.phase(), day);
        if (b.around().isPresent() && depth < 8) {
            Optional<Body> parent = bodies.stream().filter(p -> p.id().equals(b.around().get())).findFirst();
            if (parent.isPresent()) {
                double[] p = position(parent.get(), day, depth + 1);
                return new double[] {p[0] + r[0], p[1] + r[1], p[2] + b.y()};
            }
        }
        return new double[] {r[0], r[1], b.y()};
    }

    /** Where a body's orbit is centred on a given day: its parent body, else the system's centre. */
    public double[] orbitCenter(Body b, double day) {
        if (b.around().isPresent()) {
            Optional<Body> parent = bodies.stream().filter(p -> p.id().equals(b.around().get())).findFirst();
            if (parent.isPresent()) {
                return position(parent.get(), day);
            }
        }
        return new double[] {0, 0, 0};
    }

    private static double[] turn(double x, double z, double orbitDays, double phase, double day) {
        double a = Math.toRadians(phase) + (orbitDays > 0 ? day / orbitDays * 2 * Math.PI : 0);
        if (a == 0) {
            return new double[] {x, z};
        }
        double c = Math.cos(a);
        double s = Math.sin(a);
        return new double[] {x * c - z * s, x * s + z * c};
    }
}
