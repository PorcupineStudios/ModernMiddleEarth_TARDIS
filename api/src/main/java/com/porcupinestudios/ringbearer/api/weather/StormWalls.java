package com.porcupinestudios.ringbearer.api.weather;

import com.google.gson.JsonObject;
import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.util.GsonHelper;

/**
 * Storm walls: great fronts that cross a world from the east on a schedule, as Roshar's highstorms do (the
 * {@code storm_walls} block of a world's weather settings; none unless it is there). Worked out, not simulated: where
 * every wall is at any game tick follows from the world's seed and the tick alone, so time travel, reloads and
 * replays see the same storms with nothing saved, and a stormwarden (or a mod) can say when the next one comes.
 * <p>
 * Wall {@code k} leaves the origin (block x {@code origin_x}) at about {@code k * period_days}, give or take
 * {@code jitter_days}, and runs west at {@code speed} m/s (or {@code blocks_per_second}, set for play: a wall a
 * player can't outrun but can see coming) for {@code travel_blocks}, fading over its last
 * {@code fade_blocks}; in a looping world it wraps round. Its front is not straight: it bends east and west along its
 * length by up to {@code bend_blocks} (seeded per wall). Where it passes: the wall itself ({@code wall_minutes} of the
 * worst wind and rain), then the storm ({@code storm_hours}, easing), then the riddens' rain ({@code tail_hours}).
 * {@code sight_blocks}: how far ahead of a place an oncoming wall is reported (for the sky and warnings). The biome
 * shelter map ({@code shelter}, biome path or prefix*, first match) scales a wall's strength where the land is
 * sheltered (Shinovar behind its mountains).
 */
public final class StormWalls {
    private StormWalls() {}

    /** The {@code storm_walls} settings. Hours are game hours (1000 ticks). */
    public record Settings(String name, double periodDays, double jitterDays, double speed, double blocksPerSecond,
            double originX,
            double travelBlocks, double fadeBlocks, double bendBlocks, double bendScale, double wallMinutes,
            double stormHours, double tailHours, double wind, double rain, double tailRain, double thunder,
            double cooling, double sightBlocks, Map<String, Double> shelter) {
        static Settings parse(JsonObject o) {
            Map<String, Double> shelter = new LinkedHashMap<>();
            if (o.has("shelter")) {
                o.getAsJsonObject("shelter").entrySet().forEach(e -> shelter.put(e.getKey(), e.getValue().getAsDouble()));
            }
            return new Settings(GsonHelper.getAsString(o, "name", "storm"),
                    Math.max(0.05, GsonHelper.getAsDouble(o, "period_days", 3)),
                    Math.max(0, GsonHelper.getAsDouble(o, "jitter_days", 1)),
                    Math.max(0.1, GsonHelper.getAsDouble(o, "speed", 37)),
                    GsonHelper.getAsDouble(o, "blocks_per_second", 0),
                    GsonHelper.getAsDouble(o, "origin_x", 0),
                    Math.max(1, GsonHelper.getAsDouble(o, "travel_blocks", 200000)),
                    Math.max(1, GsonHelper.getAsDouble(o, "fade_blocks", 30000)),
                    Math.max(0, GsonHelper.getAsDouble(o, "bend_blocks", 1500)),
                    Math.max(1, GsonHelper.getAsDouble(o, "bend_scale_blocks", 8000)),
                    Math.max(0.1, GsonHelper.getAsDouble(o, "wall_minutes", 6)),
                    Math.max(0, GsonHelper.getAsDouble(o, "storm_hours", 3)),
                    Math.max(0, GsonHelper.getAsDouble(o, "tail_hours", 2)),
                    GsonHelper.getAsDouble(o, "wind", 40),
                    GsonHelper.getAsDouble(o, "rain", 40),
                    GsonHelper.getAsDouble(o, "tail_rain", 2),
                    GsonHelper.getAsDouble(o, "thunder", 1),
                    GsonHelper.getAsDouble(o, "cooling", 8),
                    Math.max(0, GsonHelper.getAsDouble(o, "sight_blocks", 3000)),
                    shelter);
        }

        /** The wall's speed in blocks a tick. */
        public double blocksPerTick(WeatherSettings s) {
            return blocksPerSecond > 0 ? blocksPerSecond / 20 : s.blocksPerTick(speed);
        }

        /** How strong a wall is over a biome (its {@code shelter}; 1 if not listed). */
        public double shelterOf(String biomePath) {
            return WeatherSettings.byBiome(shelter, biomePath, 1);
        }
    }

    /**
     * A wall at a place at a moment.
     *
     * @param index which wall (counted from the world's start; negative for those before)
     * @param since ticks since its front reached this place (negative: still to come)
     * @param distance blocks from this place to the front along its path (positive: still to come, east of here)
     * @param strength 0-1: how strong it is here (fading at the end of its run; not the land's shelter)
     * @param intensity 0-1: how much storm there is here now (0 before the front and after the tail)
     */
    public record Passage(long index, double since, double distance, double strength, double intensity) {
        /** Whether the front itself is passing (its worst minutes). */
        public boolean atWall(Settings w) {
            return since >= 0 && since < w.wallMinutes * 1000 / 60;
        }

        /** Whether the storm is on here (the wall or the storm behind it; not the tail). */
        public boolean inStorm(Settings w) {
            return since >= 0 && since < (w.wallMinutes / 60 + w.stormHours) * 1000;
        }

        /** The same passage with its strength (and intensity) scaled, by the land's shelter. */
        public Passage scaled(double k) {
            return new Passage(index, since, distance, strength * k, intensity * k);
        }
    }

    /** How much storm there is {@code since} ticks after the front passed (1 at the wall, easing to 0 after the tail). */
    public static double profile(Settings w, double since) {
        if (since < 0) {
            return 0;
        }
        double wall = w.wallMinutes * 1000 / 60;
        double storm = w.stormHours * 1000;
        double tail = w.tailHours * 1000;
        if (since < wall) {
            return 1;
        }
        if (since < wall + storm) { // the storm behind the wall eases from 0.8 to 0.45
            return 0.8 - 0.35 * (since - wall) / Math.max(1, storm);
        }
        if (since < wall + storm + tail) { // the riddens: rain thinning to nothing
            double k = 1 - (since - wall - storm) / Math.max(1, tail);
            return 0.3 * k * k;
        }
        return 0;
    }

    /** The index of the first wall sent by a command (theirs count up from it). */
    public static final long FORCED_INDEX = Long.MIN_VALUE / 2;

    /** When wall {@code k} leaves its origin (game tick). */
    public static double departure(Settings w, long seed, long k) {
        double jitter = (unit(seed, k, 0x51A7) * 2 - 1) * w.jitterDays * 24000;
        return k * w.periodDays * 24000 + jitter;
    }

    /** How far west of the origin a place lies along the walls' path, with wall {@code k}'s bend at that z. */
    static double along(Settings w, WeatherMap map, long seed, long k, double x, double z) {
        return along(w, w.originX, map, seed, k, x, z);
    }

    static double along(Settings w, double originX, WeatherMap map, long seed, long k, double x, double z) {
        int c = map == null ? 0 : map.circumference();
        double dx = originX - x;
        if (c > 0) {
            dx = ((dx % c) + c) % c;
        }
        // the front bends more the further it has come (none at the origin, so it never starts behind it)
        double grow = Math.clamp(dx / Math.max(1, 4 * w.bendBlocks), 0, 1);
        return dx + w.bendBlocks * grow * bend(seed, k, z / w.bendScale);
    }

    /** A wall sent by a command (an op's {@code highstorm}): leaving {@code originX} at game tick {@code departure}. */
    public record Forced(long departure, double originX) {}

    /** {@link #at(WeatherSettings, WeatherMap, long, double, double, double, java.util.List)} with no walls sent. */
    public static java.util.List<Passage> at(WeatherSettings s, WeatherMap map, long seed, double x, double z,
            double t) {
        return at(s, map, seed, x, z, t, java.util.List.of());
    }

    /**
     * The walls at a place at game tick {@code t}: the one whose storm is on here (if any) and the next still to
     * come within sight, at most two, the nearer in time first. Empty when the world has no walls or none is near.
     * {@code forced}: walls sent by commands besides the schedule's (those sent after {@code t} are left out).
     */
    public static java.util.List<Passage> at(WeatherSettings s, WeatherMap map, long seed, double x, double z,
            double t, java.util.List<Forced> forced) {
        Settings w = s.stormWalls;
        if (w == null) {
            return java.util.List.of();
        }
        double v = w.blocksPerTick(s);
        double period = w.periodDays * 24000;
        double length = (w.wallMinutes / 60 + w.stormHours + w.tailHours) * 1000;
        double plain = along(w, map, seed, 0, x, z);
        // wall k reaches here at departure(k) + along/v: the k whose arrival lies near t
        double centre = (t - plain / v) / period;
        long lo = (long) Math.floor(centre - (length + w.jitterDays * 24000 + w.bendBlocks / v) / period) - 1;
        long hi = (long) Math.ceil(centre + (w.sightBlocks / v + w.jitterDays * 24000 + w.bendBlocks / v) / period) + 1;
        java.util.List<Passage> out = new java.util.ArrayList<>(2);
        Passage on = null;
        Passage next = null;
        int n = (int) (hi - lo + 1);
        for (int i = 0; i < n + forced.size(); i++) {
            boolean sent = i >= n;
            if (sent && forced.get(i - n).departure() > t) {
                continue;
            }
            long k = sent ? FORCED_INDEX + i - n : lo + i;
            double d = sent ? along(w, forced.get(i - n).originX(), map, seed, k, x, z) : along(w, map, seed, k, x, z);
            if (d < 0 || d > w.travelBlocks) {
                continue;
            }
            double travelled = (t - (sent ? forced.get(i - n).departure() : departure(w, seed, k))) * v;
            if (travelled < 0 && -travelled > w.sightBlocks + d) {
                continue; // not left yet, and too far to see
            }
            double strength = Math.clamp((w.travelBlocks - d) / w.fadeBlocks, 0, 1);
            double since = (travelled - d) / v;
            double distance = d - travelled;
            if (since >= 0 && since < length) {
                Passage p = new Passage(k, since, distance, strength, strength * profile(w, since));
                if (on == null || p.since < on.since) {
                    on = p;
                }
            } else if (since < 0 && distance <= w.sightBlocks) {
                Passage p = new Passage(k, since, distance, strength, 0);
                if (next == null || p.distance < next.distance) {
                    next = p;
                }
            }
        }
        if (on != null) {
            out.add(on);
        }
        if (next != null) {
            out.add(next);
        }
        return out;
    }

    /**
     * The game tick wall {@code k}'s front reaches a place, or NaN if its path doesn't cross there. Pure: a
     * stormwarden's table.
     */
    public static double arrival(WeatherSettings s, WeatherMap map, long seed, long k, double x, double z) {
        Settings w = s.stormWalls;
        if (w == null) {
            return Double.NaN;
        }
        double d = along(w, map, seed, k, x, z);
        if (d < 0 || d > w.travelBlocks) {
            return Double.NaN;
        }
        return departure(w, seed, k) + d / w.blocksPerTick(s);
    }

    /** A wall that reached a place: which one, when its front came (game tick), how strong it is there (0-1). */
    public record Arrival(long index, double tick, double strength) {}

    /**
     * Every wall whose front reached a place after game tick {@code from} and by {@code to}, in order of arrival (for
     * what storms leave behind, caught up after the fact). Pure, like {@link #at}; {@code forced} as there.
     */
    public static java.util.List<Arrival> between(WeatherSettings s, WeatherMap map, long seed, double x, double z,
            double from, double to, java.util.List<Forced> forced) {
        Settings w = s.stormWalls;
        if (w == null || to <= from) {
            return java.util.List.of();
        }
        double v = w.blocksPerTick(s);
        double period = w.periodDays * 24000;
        double plain = along(w, map, seed, 0, x, z);
        double margin = (w.jitterDays * 24000 + 2 * w.bendBlocks / v) / period + 1;
        long lo = (long) Math.floor((from - plain / v) / period - margin);
        long hi = (long) Math.ceil((to - plain / v) / period + margin);
        java.util.List<Arrival> out = new java.util.ArrayList<>();
        for (long k = lo; k <= hi; k++) {
            double d = along(w, map, seed, k, x, z);
            arrived(w, out, k, d, departure(w, seed, k) + d / v, from, to);
        }
        for (int i = 0; i < forced.size(); i++) {
            long k = FORCED_INDEX + i;
            double d = along(w, forced.get(i).originX(), map, seed, k, x, z);
            arrived(w, out, k, d, forced.get(i).departure() + d / v, from, to);
        }
        out.sort(java.util.Comparator.comparingDouble(Arrival::tick));
        return out;
    }

    private static void arrived(Settings w, java.util.List<Arrival> out, long k, double d, double tick, double from,
            double to) {
        if (d >= 0 && d <= w.travelBlocks && tick > from && tick <= to) {
            out.add(new Arrival(k, tick, Math.clamp((w.travelBlocks - d) / w.fadeBlocks, 0, 1)));
        }
    }

    /** The next wall to reach a place after game tick {@code t}: {index, arrival tick}, or null (no walls there). */
    public static double[] next(WeatherSettings s, WeatherMap map, long seed, double x, double z, double t) {
        Settings w = s.stormWalls;
        if (w == null) {
            return null;
        }
        double v = w.blocksPerTick(s);
        double period = w.periodDays * 24000;
        double d = along(w, map, seed, 0, x, z);
        long margin = (long) Math.ceil((w.jitterDays * 24000 + w.bendBlocks / v) / period) + 1;
        long k0 = (long) Math.floor((t - d / v) / period) - margin;
        long limit = k0 + 2 * margin + 2;
        double[] best = null;
        for (long k = k0; k <= limit; k++) {
            double a = arrival(s, map, seed, k, x, z);
            if (!Double.isNaN(a) && a > t && (best == null || a < best[1])) {
                best = new double[] {k, a};
            }
        }
        return best;
    }

    /**
     * The weather with a wall's storm laid over it: the wind swung round to blow from the east at up to {@code wind}
     * m/s, rain up to {@code rain} mm/h (the riddens' {@code tail_rain}), thunder, full cloud, the air cooled.
     */
    public static LocalWeather apply(Settings w, Passage p, LocalWeather base) {
        double i = p.intensity();
        if (i <= 0) {
            return base;
        }
        double k = Math.min(1, i * 1.4);
        float u = (float) (base.windU() * (1 - k) - w.wind * i);
        float v = (float) (base.windV() * (1 - k));
        float rain = (float) Math.max(base.rain(), i >= 0.3 ? w.rain * i : w.tailRain + (w.rain * 0.3 - w.tailRain) * i / 0.3);
        boolean storm = p.since() < (w.wallMinutes / 60 + w.stormHours) * 1000;
        float thunder = (float) Math.max(base.thunder(), storm ? w.thunder * Math.min(1, i * 1.25) : 0);
        float cloud = (float) Math.max(base.cloud(), Math.min(1, i * 3));
        float temp = (float) (base.temperature() - w.cooling * Math.min(1, i * 1.5));
        return new LocalWeather(rain, thunder, u, v, cloud, temp, base.dust() * (float) (1 - k), base.ash(),
                base.fog(), base.blizzard());
    }

    /** A smooth value noise in -1..1 along z for wall {@code k}. */
    static double bend(long seed, long k, double z) {
        double f = Math.floor(z);
        double a = unit(seed, k * 1_000_003L + (long) f, 0xB3D) * 2 - 1;
        double b = unit(seed, k * 1_000_003L + (long) f + 1, 0xB3D) * 2 - 1;
        double t = z - f;
        t = t * t * (3 - 2 * t);
        return a + (b - a) * t;
    }

    /** A number in [0, 1) from the seed and a key (splitmix64). */
    static double unit(long seed, long key, long salt) {
        long h = seed ^ (key * 0x9E3779B97F4A7C15L) ^ (salt * 0xC2B2AE3D27D4EB4FL);
        h = (h ^ (h >>> 30)) * 0xBF58476D1CE4E5B9L;
        h = (h ^ (h >>> 27)) * 0x94D049BB133111EBL;
        h = h ^ (h >>> 31);
        return (h >>> 11) * 0x1.0p-53;
    }
}
