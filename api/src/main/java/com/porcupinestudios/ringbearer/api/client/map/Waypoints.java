package com.porcupinestudios.ringbearer.api.client.map;

import com.google.gson.GsonBuilder;
import com.google.gson.JsonParser;
import com.mojang.serialization.Codec;
import com.mojang.serialization.JsonOps;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.porcupinestudios.ringbearer.api.RingBearerApi;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.StringRepresentable;

/**
 * A player's waypoints and death points, kept by the client per world ({@code ringbearer_map/<world>/waypoints.json},
 * with a {@code dataVersion}). Death points are added when the death screen opens; only the latest few are kept (the
 * server's {@code map.deathPoints}). Client side.
 */
public final class Waypoints {
    public static final int DATA_VERSION = 1;

    public enum Kind implements StringRepresentable {
        WAYPOINT, DEATH;

        public static final Codec<Kind> CODEC = StringRepresentable.fromEnum(Kind::values);

        @Override
        public String getSerializedName() {
            return name().toLowerCase(java.util.Locale.ROOT);
        }
    }

    public record Point(String name, ResourceLocation dimension, int x, int y, int z, int color, Kind kind, long time) {
        public static final Codec<Point> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.STRING.fieldOf("name").forGetter(Point::name),
                ResourceLocation.CODEC.fieldOf("dimension").forGetter(Point::dimension),
                Codec.INT.fieldOf("x").forGetter(Point::x),
                Codec.INT.fieldOf("y").forGetter(Point::y),
                Codec.INT.fieldOf("z").forGetter(Point::z),
                Codec.INT.optionalFieldOf("color", 0xFFB0302A).forGetter(Point::color),
                Kind.CODEC.optionalFieldOf("kind", Kind.WAYPOINT).forGetter(Point::kind),
                Codec.LONG.optionalFieldOf("time", 0L).forGetter(Point::time))
                .apply(i, Point::new));
    }

    private record Saved(int dataVersion, List<Point> points) {
        static final Codec<Saved> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.INT.fieldOf("dataVersion").forGetter(Saved::dataVersion),
                Point.CODEC.listOf().fieldOf("points").forGetter(Saved::points))
                .apply(i, Saved::new));
    }

    private static final List<Point> POINTS = new ArrayList<>();
    private static Path loadedFrom;

    private Waypoints() {}

    public static List<Point> all() {
        ensure();
        return List.copyOf(POINTS);
    }

    public static void add(Point p) {
        ensure();
        POINTS.add(p);
        save();
    }

    public static void remove(Point p) {
        ensure();
        POINTS.remove(p);
        save();
    }

    /** A death here; keeps only the latest {@code keep} death points. */
    public static void death(ResourceLocation dim, int x, int y, int z, int keep) {
        ensure();
        if (keep <= 0) {
            return;
        }
        POINTS.add(new Point("", dim, x, y, z, 0xFF2A2A2A, Kind.DEATH, System.currentTimeMillis()));
        List<Point> kept = keepDeaths(POINTS, keep);
        POINTS.clear();
        POINTS.addAll(kept);
        save();
    }

    /** Keeps only the latest {@code keep} death points (the server's number may have dropped). */
    public static List<Point> keepDeaths(List<Point> points, int keep) {
        List<Point> deaths = points.stream().filter(p -> p.kind() == Kind.DEATH).toList();
        List<Point> out = new ArrayList<>(points);
        for (int i = 0; i < deaths.size() - Math.max(0, keep); i++) {
            out.remove(deaths.get(i));
        }
        return out;
    }

    private static Path file() {
        MapStore s = MapStore.current();
        return s == null ? null : s.root().resolve("waypoints.json");
    }

    private static void ensure() {
        Path f = file();
        if (f == null || f.equals(loadedFrom)) {
            return;
        }
        POINTS.clear();
        loadedFrom = f;
        if (!Files.isRegularFile(f)) {
            return;
        }
        try {
            Saved.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString(Files.readString(f)))
                    .resultOrPartial(e -> RingBearerApi.LOG.warn("Waypoints {}: {}", f, e))
                    .ifPresent(s -> POINTS.addAll(s.points()));
        } catch (IOException | RuntimeException e) {
            RingBearerApi.LOG.warn("Could not read waypoints {}", f, e);
        }
    }

    private static void save() {
        Path f = file();
        if (f == null) {
            return;
        }
        Saved.CODEC.encodeStart(JsonOps.INSTANCE, new Saved(DATA_VERSION, List.copyOf(POINTS))).result().ifPresent(j -> {
            try {
                Files.createDirectories(f.getParent());
                Files.writeString(f, new GsonBuilder().setPrettyPrinting().create().toJson(j));
            } catch (IOException e) {
                RingBearerApi.LOG.warn("Could not save waypoints {}", f, e);
            }
        });
    }

    /** Forget what's loaded (leaving a world). */
    static void forget() {
        POINTS.clear();
        loadedFrom = null;
    }
}
