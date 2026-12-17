package com.porcupinestudios.ringbearer.api.weather;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.stream.IntStream;

/**
 * The atmosphere over Middle-earth (docs/plans/weather.md): a grid of {@link Terrain} cells carrying water vapour and
 * cloud water, moved by a wind that goes round mountains ({@link WindField}), raining where air rises (up slopes, in
 * lows and on their fronts, in thunderstorms) and drying where it sinks, with {@link Storm}s born, steered, deepened
 * and filled by what lies under them. {@link #step} advances it {@code step_ticks}; {@link #snapshot} is what the rest
 * of the game reads ({@link LocalWeather}), safe from any thread.
 */
public final class WeatherSim {
    private static final double RHO = 1.2;
    private static final double DAY = 86400;

    public final Terrain t;
    private final WindField surface;
    private final WindField mid;
    private final float[] baseU; // m/s, the prevailing wind before the terrain
    private final float[] baseV;
    private final float[] surfU; // m/s, the surface wind over the terrain
    private final float[] surfV;
    private final float[] midU; // m/s, the mid-level steering wind
    private final float[] midV;
    private final float[] freeU; // m/s, prevailing and storm winds not turned by the terrain (for upslope lift)
    private final float[] freeV;
    private final float[] vapour; // kg/m2 in the column
    private final float[] cloud; // kg/m2 of cloud water
    private float[] work;
    private final float[] rain; // mm/h falling now
    private final float[] temp; // degrees C at the ground
    private final float[] windU; // m/s, the surface wind with the storms'
    private final float[] windV;
    private final float[] lift; // m/s of rising air (upslope, storms, cells)
    private final float[] frontTemp; // C the fronts add this step (worked out afresh each step)
    private final float[] dust; // 0-1
    private final float[] ash; // 0-1+, Orodruin's plume
    private final float[] fog; // 0-1
    /** The clouds by kind and layer, {@link Clouds#STRIDE} bytes a cell (worked out afresh each step). */
    private final byte[] sky;
    private final Clouds.Fields cloudFields;
    /** Rain fallen since the counter was reset (mm), for checks. */
    public final float[] rainTotal;
    private final List<Storm> storms = new ArrayList<>();
    /** The step's random numbers: drawn afresh from the seed and the step's game time, so any step replays alike. */
    private Random random;
    private final long seed;
    /** The world's seed for its climate (hard winters, cloud patches): a forecast's copy keeps the world's. */
    private long climateSeed;
    /** The game time (overworld ticks) this state is at. */
    private long ticks;
    /** Commands (storms put in, cleared, the Darkness) waiting for the next step, in the order given. */
    private final List<Command> pending = new ArrayList<>();
    private int nextId = 1;
    private volatile Snapshot snapshot;
    /** A forecast's copy: it steps without publishing snapshots (no copies made each step). */
    private boolean quiet;

    /** What the game reads between steps. Arrays are not changed after publishing. */
    public record Snapshot(Terrain t, float[] rain, float[] cloud, float[] temp, float[] u, float[] v, float[] dust,
            float[] ash, float[] fog, List<Storm> storms, long ticks, float[] freeU, float[] freeV, byte[] sky) {}

    /**
     * A copy to run ahead for a forecast (weather/Forecast): the same state, its own seed (new storms born elsewhere,
     * so the further ahead the less it agrees: as a real forecast), and the storms nudged by {@code nudge} (0-1).
     */
    public synchronized WeatherSim forecastCopy(long memberSeed, double nudge) {
        WeatherSim copy = new WeatherSim(t, memberSeed);
        copy.restore(state());
        java.util.Random r = new java.util.Random(memberSeed);
        for (Storm st : copy.storms) {
            st.x += r.nextGaussian() * nudge * 0.2 * st.radius;
            st.z += r.nextGaussian() * nudge * 0.2 * st.radius;
            st.depth = Math.max(2, st.depth * (1 + r.nextGaussian() * nudge * 0.1));
        }
        copy.quiet = true;
        copy.climateSeed = climateSeed;
        return copy;
    }

    // a forecast reads these straight after a quiet step
    float[] rainField() {
        return rain;
    }

    float[] tempField() {
        return temp;
    }

    float[] windUField() {
        return windU;
    }

    float[] windVField() {
        return windV;
    }

    byte[] skyField() {
        return sky;
    }

    long seedValue() {
        return climateSeed;
    }

    /** The world's climate seed (hard winters: the same in a forecast's copy as in the world). */
    public long seed() {
        return climateSeed;
    }

    public WeatherSim(Terrain t, long seed) {
        this.t = t;
        int n = t.nx * t.nz;
        WindField[] winds = t.winds(t.settings());
        surface = winds[0];
        mid = winds[1];
        baseU = new float[n];
        baseV = new float[n];
        surfU = new float[n];
        surfV = new float[n];
        midU = new float[n];
        midV = new float[n];
        freeU = new float[n];
        freeV = new float[n];
        vapour = new float[n];
        cloud = new float[n];
        work = new float[n];
        rain = new float[n];
        temp = new float[n];
        windU = new float[n];
        windV = new float[n];
        lift = new float[n];
        frontTemp = new float[n];
        dust = new float[n];
        ash = new float[n];
        fog = new float[n];
        sky = new byte[(n) * Clouds.STRIDE];
        cloudFields = new Clouds.Fields(n);
        rainTotal = new float[n];
        this.seed = seed;
        this.climateSeed = seed;
        random = new Random(seed);
        for (int c = 0; c < n; c++) {
            temp[c] = t.baseTemp[c];
            vapour[c] = (float) (0.6 * saturation(temp[c], t.height[c], t.settings()));
        }
        publish();
    }

    public Snapshot snapshot() {
        return snapshot;
    }

    public long ticks() {
        return ticks;
    }

    public List<Storm> storms() {
        return storms;
    }

    public float[] fog() {
        return snapshot.fog();
    }

    public float[] ash() {
        return ash;
    }

    public float[] vapour() {
        return vapour;
    }

    public float[] surfaceU() {
        return surfU;
    }

    public float[] surfaceV() {
        return surfV;
    }

    /** Puts a storm in (a command, a test); returns it. */
    public synchronized Storm add(Storm s) {
        s.id = nextId++;
        storms.add(s);
        return s;
    }

    /** Takes away the storms within {@code range} blocks; returns how many. */
    public synchronized int removeNear(double x, double z, double range) {
        int before = storms.size();
        storms.removeIf(st -> Math.hypot(st.x - x, st.z - z) < range);
        publish();
        return before - storms.size();
    }

    /** Ticks the Darkness out of Mordor has left (0 = none). */
    private long darkness;

    /** Sends out the Darkness for {@code days} game days (0 ends it). */
    public synchronized void darkness(double days) {
        darkness = Math.max(0, Math.round(days * 24000));
    }

    /** Ticks the Darkness has left. */
    public synchronized long darkness() {
        return darkness;
    }

    /**
     * Everything that carries the weather from one step to the next (the rest is worked out afresh each step from
     * these, the day time and the seed): enough to go on exactly where it was (a save, the start of a weather run).
     */
    public record State(long ticks, int nextId, long darkness, float[] vapour, float[] cloud, float[] lift, float[] ash,
            float[] rain, List<Storm> storms) {}

    public synchronized State state() {
        List<Storm> copy = new ArrayList<>();
        for (Storm st : storms) {
            copy.add(st.copy());
        }
        return new State(ticks, nextId, darkness, vapour.clone(), cloud.clone(), lift.clone(), ash.clone(),
                rain.clone(), copy);
    }

    /**
     * Puts a whole state back (a save, a weather run's start); arrays that are null or the wrong size are left as
     * they are (a fresh model keeps its own fresh air).
     */
    public synchronized void restore(State st) {
        ticks = st.ticks();
        nextId = st.nextId();
        darkness = st.darkness();
        copyIn(st.vapour(), vapour);
        copyIn(st.cloud(), cloud);
        copyIn(st.lift(), lift);
        copyIn(st.ash(), ash);
        copyIn(st.rain(), rain); // the last step's rain cools the next step's air
        storms.clear();
        for (Storm x : st.storms()) {
            storms.add(x.copy());
        }
        publish();
    }

    private static void copyIn(float[] from, float[] to) {
        if (from != null && from.length == to.length) {
            System.arraycopy(from, 0, to, 0, to.length);
        }
    }

    public synchronized void setTicks(long gameTime) {
        ticks = gameTime;
    }

    /** A command from outside (put in a storm, clear storms near a place, the Darkness), applied before a step. */
    public record Command(long gameTime, String kind, Storm storm, double x, double z, double value) {}

    /** Queues a command; it takes effect before the next step (so a replay applies it at the same point). */
    public synchronized void queue(Command c) {
        pending.add(c);
    }

    /** The commands queued and not applied yet (a run spinning up beside this one is given them too). */
    public synchronized List<Command> pendingCommands() {
        return new ArrayList<>(pending);
    }

    /** Applies the commands given by the end of this step (game time {@code ticks + stepTicks}); later ones wait. */
    private void applyPending(long upTo) {
        List<Command> now = new ArrayList<>();
        pending.removeIf(c -> c.gameTime() <= upTo && now.add(c));
        for (Command c : now) {
            switch (c.kind()) {
                case "storm" -> add(c.storm().copy());
                case "clear" -> storms.removeIf(st -> Math.hypot(st.x - c.x(), st.z - c.z()) < c.value());
                case "darkness" -> darkness = Math.max(0, Math.round(c.value() * 24000));
                default -> { }
            }
        }
    }

    /** Restores saved state (the first save layout: the clock, storms and vapour only). */
    public synchronized void restore(long ticks, List<Storm> saved, float[] savedVapour) {
        this.ticks = ticks;
        storms.clear();
        for (Storm s : saved) {
            storms.add(s.copy());
            nextId = Math.max(nextId, s.id + 1);
        }
        if (savedVapour != null && savedVapour.length == vapour.length) {
            System.arraycopy(savedVapour, 0, vapour, 0, vapour.length);
        }
        publish();
    }

    // --- physics helpers ---

    /** Saturation specific humidity (kg/kg) at T (C) and pressure p (hPa): Tetens. */
    static double qsat(double tc, double p) {
        double es = 6.112 * Math.exp(17.67 * tc / (tc + 243.5));
        return 0.622 * es / Math.max(1, p - es);
    }

    /** How much water vapour a column can hold (kg/m2) over ground h metres high at T. */
    public static double saturation(double tc, double h, WeatherSettings s) {
        double p = 1013 * Math.exp(-h / 8000);
        double rho = RHO * Math.exp(-h / 8500);
        return rho * qsat(tc, p) * s.vapourHeight;
    }

    /**
     * The season's part of a cell's temperature (C): the swing by latitude (weaker toward the equator, turned round
     * south of it), continental winters colder than summers are warm, and a hard winter biting harder northward.
     */
    static double seasonTerm(Terrain t, int c, double sum, double hard, WeatherSettings s) {
        double lat = t.seasonScale[c / t.nx];
        double here = sum * Math.signum(lat == 0 ? 1 : lat);
        return ((s.seasonCoast + (s.seasonInland - s.seasonCoast) * t.inland[c]) * here
                - (s.winterExtraCoast + (s.winterExtraInland - s.winterExtraCoast) * t.inland[c]) * Math.max(0, -here))
                * Math.abs(lat) + hard * Math.clamp(lat, 0, 1.2);
    }

    private final java.util.Map<Long, float[]> dailyMeans = java.util.Collections.synchronizedMap(
            new java.util.LinkedHashMap<>(80, 0.75f, true) {
                @Override
                protected boolean removeEldestEntry(java.util.Map.Entry<Long, float[]> e) {
                    return size() > 72;
                }
            });

    /** The climate's mean temperature (C) at every cell on a day (no weather: the biome, season, hard winters). */
    public float[] dailyMean(long day) {
        return dailyMeans.computeIfAbsent(day, d -> {
            WeatherSettings s = t.settings();
            long dayTime = d * 24000L + 12000L;
            double sum = summer(dayTime, s);
            double hard = hardWinter(climateSeed, dayTime, s);
            float[] m = new float[t.nx * t.nz];
            for (int c = 0; c < m.length; c++) {
                m[c] = (float) (t.baseTemp[c] + seasonTerm(t, c, sum, hard, s));
            }
            return m;
        });
    }

    /**
     * The frost index at a place (C-days): the cold of the last {@code days} days (each below-zero daily mean adds its
     * degrees) less {@code thawWeight} times the warmth of the last {@code thawDays}; {@code adjust} is added to each
     * day's mean (the lapse rate for the place's height). From the climate alone, so it is the same whenever it is
     * asked: ice comes and goes alike for time travellers.
     */
    public double frostIndex(double x, double z, long dayTime, double adjust, int days, int thawDays, double thawWeight) {
        long today = Math.floorDiv(dayTime, 24000L);
        int i = (int) Math.round(t.cellX(x));
        int j = (int) Math.round(t.cellZ(z));
        int c = t.at(i, j);
        double frost = 0;
        double thaw = 0;
        for (int d = 0; d < Math.max(days, thawDays); d++) {
            double m = dailyMean(today - d)[c] + adjust;
            if (d < days) {
                frost += Math.max(0, -m);
            }
            if (d < thawDays) {
                thaw += Math.max(0, m);
            }
        }
        return frost - thawWeight * thaw;
    }

    /**
     * What kind of winter the one nearest a day time is: 3 an extreme winter (deadly in the cold), 2 a Fell Winter, 1 a
     * hard winter, 0 an ordinary one.
     */
    public static int winterKind(long seed, long dayTime, WeatherSettings s) {
        long w = Math.round(years(dayTime, s));
        if (w <= 0) { // a new world's first winter is an ordinary one
            return 0;
        }
        // the same winter for the same world, whenever it is asked (time travel and reloads see it alike)
        long h = seed ^ (w * 0xD1B54A32D192ED03L);
        h = (h ^ (h >>> 33)) * 0xFF51AFD7ED558CCDL;
        h = (h ^ (h >>> 33)) * 0xC4CEB9FE1A85EC53L;
        h ^= h >>> 33;
        double u = (h >>> 11) * 0x1.0p-53;
        if (u < s.extremeWinterChance) {
            return 3;
        }
        u -= s.extremeWinterChance;
        return u < s.fellWinterChance ? 2 : u < s.fellWinterChance + s.hardWinterChance ? 1 : 0;
    }

    /**
     * How much colder a hard winter makes it now (C, 0 or negative): the Fell Winter's {@code fell_winter_cold} or a
     * hard winter's {@code hard_winter_cold} at midwinter, easing out {@code winter_span} of a year either side. The
     * Fell Winter of 2911 froze the Brandywine and let white wolves into the Shire; the Long Winter of 2758 lay five
     * months (Appendix B).
     */
    public static double hardWinter(long seed, long dayTime, WeatherSettings s) {
        int kind = winterKind(seed, dayTime, s);
        if (kind == 0) {
            return 0;
        }
        double y = years(dayTime, s);
        double off = Math.abs(y - Math.round(y)) / Math.max(0.01, s.winterSpan);
        if (off >= 1) {
            return 0;
        }
        double shape = Math.pow(Math.cos(Math.PI / 2 * off), 2);
        return -shape * (kind == 3 ? s.extremeWinterCold : kind == 2 ? s.fellWinterCold : s.hardWinterCold);
    }

    /**
     * A world's own calendar, used where its settings say {@code seasons_from_calendar} (the LOTR port sets the Shire
     * Reckoning's: years since the start with midwinter at whole numbers, and the fraction of the year).
     */
    public interface Calendar {
        double years(long dayTime);

        double yearFraction(long dayTime);
    }

    /** Set by a mod whose weather settings ask for its calendar; null otherwise. */
    public static volatile Calendar calendar;

    /** Years since the calendar's start, midwinter at whole numbers. */
    public static double years(long dayTime, WeatherSettings s) {
        Calendar c = calendar;
        if (s.calendarSeasons && c != null) {
            return c.years(dayTime);
        }
        return dayTime / 24000.0 / s.yearDays;
    }

    /** The day of the year (0 = midwinter) and the hour of the day for a level's day time. */
    public static double yearFraction(long dayTime, WeatherSettings s) {
        Calendar c = calendar;
        if (s.calendarSeasons && c != null) { // the Shire Reckoning's year, from Yule (midwinter)
            return c.yearFraction(dayTime);
        }
        return ((dayTime / 24000.0) % s.yearDays) / s.yearDays;
    }

    /** 1 at midsummer, -1 at midwinter. */
    public static double summer(long dayTime, WeatherSettings s) {
        return -Math.cos(2 * Math.PI * yearFraction(dayTime, s));
    }

    /** 1 at mid-afternoon (15:00), -1 before dawn. MC day time 0 is 6:00. */
    static double afternoon(long dayTime) {
        return Math.cos(2 * Math.PI * ((dayTime % 24000) - 9000) / 24000.0);
    }

    /** The prevailing wind (m/s, east and south) at a block z for this time of year and the wind's slow wobble. */
    void prevailing(double blockZ, long dayTime, double[] out, WeatherSettings s) {
        double sum = summer(dayTime, s);
        double z = blockZ + s.seasonShift * sum; // the belts move north in summer (north is -z)
        double weight = 0;
        List<WeatherSettings.Band> bands = s.bands;
        for (int b = 0; b < bands.size(); b++) {
            double lo = b == 0 ? -1e12 : bands.get(b).z();
            double hi = b + 1 < bands.size() ? bands.get(b + 1).z() : 1e12;
            // a soft membership, 15000 blocks of blend at each edge; directions blended as vectors
            double w = smooth((z - lo) / 15000 + 0.5) * smooth((hi - z) / 15000 + 0.5);
            if (w <= 0) {
                continue;
            }
            double a = Math.toRadians(bands.get(b).from());
            double sp = bands.get(b).speed();
            out[0] += w * -Math.sin(a) * sp;
            out[1] += w * Math.cos(a) * sp;
            weight += w;
        }
        if (weight > 0) {
            out[0] /= weight;
            out[1] /= weight;
        }
        // stronger in winter, and turned by a slow wobble (the passing of ridges and troughs)
        double days = dayTime / 24000.0;
        double wob = Math.toRadians(s.wobbleDegrees) * (0.6 * Math.sin(days * 2 * Math.PI / s.wobbleDays + blockZ * 2e-5)
                + 0.4 * Math.sin(days * 2 * Math.PI / (s.wobbleDays * 2.7) + 1.7));
        double c = Math.cos(wob);
        double sn = Math.sin(wob);
        double u = out[0] * c - out[1] * sn;
        double v = out[0] * sn + out[1] * c;
        double k = 1 - s.seasonSpeed * sum;
        out[0] = u * k;
        out[1] = v * k;
    }

    private static double smooth(double x) {
        x = Math.clamp(x, 0, 1);
        return x * x * (3 - 2 * x);
    }

    /** The prevailing wind per cell, then over the terrain (surface and mid level): cheap, every step. */
    private void wind(long dayTime, WeatherSettings s) {
        double[] w = new double[2];
        for (int j = 0; j < t.nz; j++) {
            w[0] = 0;
            w[1] = 0;
            prevailing(t.blockZ(j), dayTime, w, s);
            java.util.Arrays.fill(baseU, j * t.nx, (j + 1) * t.nx, (float) w[0]);
            java.util.Arrays.fill(baseV, j * t.nx, (j + 1) * t.nx, (float) w[1]);
        }
        surface.apply(baseU, baseV, surfU, surfV);
        mid.apply(baseU, baseV, midU, midV);
    }

    // --- the step ---

    /** Advances the model one step; {@code dayTime} is the level's day time (seasons, hours). */
    public synchronized void step(long dayTime) {
        WeatherSettings s = t.settings();
        applyPending(ticks + s.stepTicks);
        // this step's random numbers depend only on the seed and the step's game time
        random = new Random(seed ^ (Math.floorDiv(ticks, Math.max(1, s.stepTicks)) * 0x9E3779B97F4A7C15L));
        int n = t.nx * t.nz;
        double dt = s.seconds(s.stepTicks);
        wind(dayTime, s);
        double sum = summer(dayTime, s);
        double noon = afternoon(dayTime);
        double hard = hardWinter(climateSeed, dayTime, s); // a Fell Winter's cold, or none
        // temperature from the biome, the season, the hour under the sky, rain and sinking air
        IntStream.range(0, n).parallel().forEach(c -> {
            double season = seasonTerm(t, c, sum, hard, s);
            double clear = 1 - Math.min(1, cloud[c] / 0.6);
            double tc = t.baseTemp[c] + season + s.diurnal * (0.4 + 0.6 * clear) * noon * (1 - 0.6 * t.water[c])
                    - Math.min(4, rain[c] * 0.6) + Math.min(6, s.foehn * Math.max(0, -lift[c]) * 0.2);
            temp[c] = (float) tc;
            windU[c] = surfU[c];
            windV[c] = surfV[c];
            freeU[c] = baseU[c];
            freeV[c] = baseV[c];
            lift[c] = 0;
            frontTemp[c] = 0;
        });
        cloudFields.reset();
        // storms' winds (turned by mountains like the rest) and rising air
        List<Storm> list = new ArrayList<>(storms);
        for (Storm st : list) {
            stamp(st, s);
        }
        // the air the fronts bring: the warm sector, the cold air behind
        for (int c = 0; c < n; c++) {
            temp[c] += frontTemp[c];
        }
        // the wind moves the water
        double scale = dt / (t.cell * s.metresPerBlock);
        advect(vapour, scale);
        advect(cloud, scale);
        // rain from rising air, drying in sinking air, evaporation
        double fall = 1 - Math.exp(-dt / s.falloutSeconds);
        double night = smooth((-afternoon(dayTime) - 0.1) / 0.6); // the small hours to dawn
        double noonNow = afternoon(dayTime);
        IntStream.range(0, t.nz).parallel().forEach(j -> {
            for (int i = 0; i < t.nx; i++) {
                int c = j * t.nx + i;
                double tc = temp[c];
                double h = t.height[c];
                double ws = saturation(tc, h, s);
                double rh = vapour[c] / ws;
                // air climbing the ground: the free wind's, since blocked air still rains out on the slopes upwind
                double up = freeU[c] * t.slopeX[c] + freeV[c] * t.slopeZ[c];
                double w = up * s.upslopeSensitivity + lift[c];
                // showers: warm humid air over land rising on its own on an afternoon (convection at the grid's scale,
                // besides the thunderstorm cells): the tropics' and summer's rain where no front or slope lifts the air
                if (noonNow > 0 && t.water[c] < 0.5) {
                    double inst = (tc - s.convectionHeat) / 6 + (rh - 0.6) * 4 + 0.5 * noonNow;
                    w += s.convectionGrid * Math.clamp(inst, 0, 2) * noonNow * (1 - t.water[c]);
                }
                lift[c] = (float) w;
                double cw = 0.35 * RHO * Math.exp(-h / 8500) * qsat(tc, 1013 * Math.exp(-h / 8000)); // kg/m3
                // air rising for lift_hours cools at the moist lapse rate; each degree raises its humidity ~7%
                double lifted = w > 0 ? rh * Math.exp(0.07 * s.lapse / 1000 * w * s.liftHours * 3600) : rh;
                double eff = smooth((lifted - s.rhStart) / (s.rhFull - s.rhStart));
                double q = vapour[c];
                double cl = cloud[c];
                if (w > 0) {
                    double made = Math.min(q * 0.5, cw * w * dt * eff);
                    q -= made;
                    cl += made;
                } else {
                    double back = Math.min(cl, cw * -w * dt * 2);
                    cl -= back;
                    q += back;
                }
                if (q > ws) { // saturated: the excess condenses
                    cl += q - ws;
                    q = ws;
                }
                double p = cl * fall;
                cl -= p;
                rain[c] = (float) (p / dt * 3600);
                rainTotal[c] += (float) p;
                double warm = qsat(tc, 1013) / qsat(15, 1013);
                double evap = (t.water[c] * s.evapSea + (1 - t.water[c]) * s.evapLand * (1 - 0.8 * t.dry[c])
                        * (0.6 + (s.evapLandHumid - 0.6) * t.humidity[c]))
                        * Math.max(0, 1 - q / ws) * warm * dt / 3600;
                vapour[c] = (float) (q + evap);
                cloud[c] = (float) cl;
                double speed = Math.hypot(windU[c], windV[c]);
                dust[c] = (float) (smooth((speed - s.dustWind) / (s.dustFull - s.dustWind)) * t.dry[c]
                        * (1 - t.water[c]) * (rain[c] < 0.1 ? 1 : 0));
                // fog: humid, still air cooling under a clear night sky in low ground (radiation fog), or damp air
                // over water (sea fog)
                double humid = smooth((rh - s.fogHumidity) / (1 - s.fogHumidity) * 1.2);
                double still = smooth((s.fogWind - speed) / s.fogWind);
                double clearSky = 1 - Math.min(1, cl / 0.4);
                double radiation = night * still * clearSky * (0.25 + 0.75 * t.hollow[c]) * (1 - t.water[c]);
                double sea = t.water[c] * smooth((s.fogWind * 1.6 - speed) / (s.fogWind * 1.6)) * 0.7;
                fog[c] = (float) Math.min(1, humid * Math.max(radiation, sea));
            }
        });
        Clouds.classify(t, vapour, cloud, rain, lift, temp, baseU, baseV, cloudFields, afternoon(dayTime),
                ticks / 1000.0, climateSeed, s, sky);
        plume(dt, s);
        moveStorms(dt, dayTime, s);
        spawn(dt, dayTime, s);
        ticks += s.stepTicks;
        if (!quiet) {
            publish();
        }
    }

    /**
     * The air a low's fronts bring to a place (C), after the Norwegian cyclone model: the warm sector between the warm
     * front (ahead, equatorward) and the cold front (trailing behind, equatorward) is warm air drawn up from the
     * equator; behind the cold front and round the poleward side, cold air; just ahead of the warm front, cool air
     * under its cloud. By the angle round the low from its heading (mirrored south of the equator), its depth, and
     * fading out past the low's reach. Pure, for tests.
     */
    public static double frontAir(Storm st, double dx, double dz, double r, double hemi, WeatherSettings s) {
        double along = (dx * st.mx + dz * st.mz) / r;
        double side = (dx * -st.mz + dz * st.mx) / r * hemi; // + toward the equator
        double a = Math.toDegrees(Math.atan2(side, along)); // 0 ahead, 90 equatorward, 180 behind, -90 poleward
        double warmFront = 26.6; // Storm.frontPoints: the warm front heads ahead and a little equatorward
        double coldFront = 118.8; // the cold front trails behind and equatorward
        double k = Math.min(1, st.depth / 25) * (1 - smooth((r / st.radius - 1.2) / 1.0));
        if (a > warmFront && a < coldFront) {
            double edge = Math.min(a - warmFront, coldFront - a);
            return s.frontWarm * k * smooth(edge / 15);
        }
        if (a >= coldFront || a < -100) {
            double into = a >= coldFront ? a - coldFront : 360 + a - coldFront;
            return -s.frontCold * k * smooth(into / 25);
        }
        // ahead of the warm front, under its cloud
        return -s.frontAhead * k * smooth((warmFront - a) / 20) * (1 - smooth((-a - 60) / 40));
    }

    private void stamp(Storm st, WeatherSettings s) {
        double reach = st.kind == Storm.CYCLONE ? 2.4 * st.radius : 1.8 * st.radius;
        // a low's cloud reaches further than its winds: the cirrus far ahead of its warm front
        double cloudReach = st.kind == Storm.CYCLONE ? Math.max(reach, Clouds.reach(s.clouds) * st.radius) : reach;
        int i0 = (int) Math.floor(t.cellX(st.x - cloudReach));
        int i1 = (int) Math.ceil(t.cellX(st.x + cloudReach));
        int j0 = (int) Math.floor(t.cellZ(st.z - cloudReach));
        int j1 = (int) Math.ceil(t.cellZ(st.z + cloudReach));
        double vmax = st.maxWind();
        double rm = (st.kind == Storm.CYCLONE ? 0.35 : 0.5) * st.radius;
        double[] scratch = new double[2];
        for (int j = Math.max(0, j0); j <= Math.min(t.nz - 1, j1); j++) {
            for (int i = Math.max(0, i0); i <= Math.min(t.nx - 1, i1); i++) {
                int c = j * t.nx + i;
                double px = t.blockX(i);
                double pz = t.blockZ(j);
                double dx = px - st.x;
                double dz = pz - st.z;
                double r = Math.hypot(dx, dz);
                if (r > cloudReach || r < 1) {
                    continue;
                }
                double hemiC = t.seasonScale[j] < 0 ? -1 : 1;
                if (st.kind == Storm.CYCLONE) {
                    Clouds.stampLow(cloudFields, c, st, dx, dz, r, hemiC, s.clouds);
                } else {
                    Clouds.stampCell(cloudFields, c, st, r);
                }
                if (r > reach) {
                    continue;
                }
                double vt = r < rm ? vmax * r / rm : vmax * Math.pow(rm / r, 0.6);
                vt *= 1 - smooth((r - 0.7 * reach) / (0.3 * reach));
                double k = t.relief[c] < 1 ? 1 : Math.clamp(vt / (s.brunt * t.relief[c]), s.minPermeability, 1);
                double su;
                double sv;
                // the Coriolis force turns lows counter-clockwise in the north, clockwise in the south
                double hemi = t.seasonScale[j] < 0 ? -1 : 1;
                if (st.kind == Storm.CYCLONE) { // counter-clockwise (north is -z), drawing air in
                    su = vt * (hemi * dz / r - 0.25 * dx / r);
                    sv = vt * (-hemi * dx / r - 0.25 * dz / r);
                    frontTemp[c] += (float) frontAir(st, dx, dz, r, hemi, s);
                } else { // a thunderstorm's outflow
                    su = vt * dx / r;
                    sv = vt * dz / r;
                }
                windU[c] += (float) (k * su);
                windV[c] += (float) (k * sv);
                freeU[c] += (float) su;
                freeV[c] += (float) sv;
                lift[c] += (float) st.lift(px, pz, s, scratch);
            }
        }
    }

    /** Semi-Lagrangian: each cell takes what the wind brings from upwind (bilinear). */
    private void advect(float[] f, double scale) {
        advectWith(f, windU, windV, scale);
    }

    private void advectWith(float[] f, float[] windU, float[] windV, double scale) {
        float[] src = f;
        float[] out = work;
        IntStream.range(0, t.nz).parallel().forEach(j -> {
            for (int i = 0; i < t.nx; i++) {
                int c = j * t.nx + i;
                double x = i - windU[c] * scale;
                double z = j - windV[c] * scale;
                int a = (int) Math.floor(x);
                int b = (int) Math.floor(z);
                float tx = (float) (x - a);
                float tz = (float) (z - b);
                float p = src[t.at(a, b)] + (src[t.at(a + 1, b)] - src[t.at(a, b)]) * tx;
                float q = src[t.at(a, b + 1)] + (src[t.at(a + 1, b + 1)] - src[t.at(a, b + 1)]) * tx;
                out[c] = p + (q - p) * tz;
            }
        });
        System.arraycopy(out, 0, f, 0, f.length);
    }

    /**
     * Orodruin's ash: poured into the air at each volcano, carried by the mid-level wind (a plume travels above the
     * ground's winds and the
     * ranges round Mordor: the free upper wind), rained out and settling over {@code ash_hours}.
     */
    private void plume(double dt, WeatherSettings s) {
        double hours = dt / 3600;
        // the Darkness: Orodruin pours out ash many times over, and a wind out of the east carries it over Gondor
        double dark = 0;
        if (darkness > 0) {
            dark = Math.min(1, darkness / 2400.0); // eases out over its last tenth of a day
            darkness = Math.max(0, darkness - s.stepTicks);
        }
        for (double[] v : t.volcanoes) {
            int i = (int) Math.round(t.cellX(v[0]));
            int j = (int) Math.round(t.cellZ(v[1]));
            ash[t.at(i, j)] += (float) (s.ashRate * hours * (1 + (s.darknessAsh - 1) * dark));
        }
        double from = Math.toRadians(s.darknessFrom);
        double du = -Math.sin(from) * s.darknessSpeed; // blowing toward the opposite of where it comes from
        double dv = Math.cos(from) * s.darknessSpeed;
        double scale = dt / (t.cell * s.metresPerBlock);
        // the column rises kilometres above the ranges round Mordor: it rides the free upper wind, not the blocked one
        float[] upU = new float[ash.length];
        float[] upV = new float[ash.length];
        for (int c = 0; c < ash.length; c++) {
            upU[c] = (float) (baseU[c] * s.midLevelSpeed * (1 - dark) + du * dark);
            upV[c] = (float) (baseV[c] * s.midLevelSpeed * (1 - dark) + dv * dark);
        }
        advectWith(ash, upU, upV, scale);
        double keep = Math.exp(-hours / s.ashHours);
        for (int c = 0; c < ash.length; c++) {
            ash[c] = (float) (ash[c] * keep * Math.exp(-rain[c] * s.ashWashout * hours));
        }
    }

    private void moveStorms(double dt, long dayTime, WeatherSettings s) {
        double hours = dt / 3600;
        double days = dt / DAY;
        storms.removeIf(st -> {
            double sea = t.sample(t.water, st.x, st.z);
            double relief = t.sample(t.relief, st.x, st.z);
            double rh = t.sample(vapour, st.x, st.z) / saturation(t.sample(temp, st.x, st.z),
                    t.sample(t.height, st.x, st.z), s);
            double u;
            double v;
            if (st.kind == Storm.CYCLONE) { // steered by the mid-level wind, drifting poleward
                u = t.sample(midU, st.x, st.z) * 0.85;
                v = t.sample(midV, st.x, st.z) * 0.85 - s.polewardDrift;
                double tc = t.sample(temp, st.x, st.z);
                double grow = sea > 0.6
                        ? s.growthPerDay * Math.clamp(qsat(tc, 1013) / qsat(12, 1013), 0.3, 2) * (1 - st.depth / s.depthLimit)
                        : -s.frictionPerDay * (1 + relief / 1500);
                grow -= s.barrierPerKm * relief / 1000 * 24 * (1 - sea); // crossing a range breaks its lower circulation
                grow -= s.dryPerDay * Math.max(0, 0.6 - rh) * (1 - sea);
                st.depth += grow * days;
                st.radius = Math.min(s.radiusMax * 1.4, st.radius * (1 + 0.04 * days));
                if (st.depth < 2 || st.age > 240) {
                    return true;
                }
            } else { // a thunderstorm drifts with the wind round it
                u = t.sample(surfU, st.x, st.z) * 0.6 + t.sample(midU, st.x, st.z) * 0.4;
                v = t.sample(surfV, st.x, st.z) * 0.6 + t.sample(midV, st.x, st.z) * 0.4;
                if (st.age >= st.life) {
                    return true;
                }
            }
            double sp = Math.hypot(u, v);
            if (sp > 0.1) {
                st.mx = st.mx * 0.9 + 0.1 * u / sp;
                st.mz = st.mz * 0.9 + 0.1 * v / sp;
                double l = Math.hypot(st.mx, st.mz);
                st.mx /= l;
                st.mz /= l;
            }
            st.x += u * dt / s.metresPerBlock;
            st.z += v * dt / s.metresPerBlock;
            st.age += hours;
            return st.x < t.x0 || st.z < t.z0 || st.x > t.x0 + t.nx * t.cell || st.z > t.z0 + t.nz * t.cell;
        });
    }

    private void spawn(double dt, long dayTime, WeatherSettings s) {
        double days = dt / DAY;
        double sum = summer(dayTime, s);
        double season = sum > 0 ? 1 + (s.summerFactor - 1) * sum : 1 + (s.winterFactor - 1) * -sum;
        if (storms.size() < s.maxStorms && random.nextDouble() < s.cyclonesPerDay * season * days) {
            for (int tries = 0; tries < 12; tries++) {
                double x = s.spawnBox[0] + random.nextDouble() * (s.spawnBox[1] - s.spawnBox[0]);
                double z = s.spawnBox[2] + random.nextDouble() * (s.spawnBox[3] - s.spawnBox[2]);
                if (t.sample(t.water, x, z) > 0.8) {
                    add(new Storm(Storm.CYCLONE, x, z, s.radiusMin + random.nextDouble() * (s.radiusMax - s.radiusMin),
                            s.depthMin + random.nextDouble() * (s.depthMax - s.depthMin), 0, 0, 1, 0, 0));
                    break;
                }
            }
        }
        // thunderstorms: hot humid afternoons over land; each sampled cell stands for its share of the land
        double hours = dt / 3600;
        double noon = afternoon(dayTime);
        if (noon < 0.2) {
            return;
        }
        int n = t.nx * t.nz;
        double share = (double) n / s.convectionSamples;
        for (int k = 0; k < s.convectionSamples && storms.size() < s.maxStorms; k++) {
            int c = random.nextInt(n);
            if (t.water[c] > 0.3) {
                continue;
            }
            double ws = saturation(temp[c], t.height[c], s);
            double rh = vapour[c] / ws;
            double inst = (temp[c] - s.convectionHeat) / 6 + (rh - 0.6) * 4 + 0.5 * noon;
            if (inst <= 0) {
                continue;
            }
            if (random.nextDouble() < s.convectionRate * inst * hours * share / 1000) {
                int i = c % t.nx;
                int j = c / t.nx;
                double x = t.blockX(i) + (random.nextDouble() - 0.5) * t.cell;
                double z = t.blockZ(j) + (random.nextDouble() - 0.5) * t.cell;
                add(new Storm(Storm.THUNDERSTORM, x, z, s.convectionRadius * (0.7 + 0.6 * random.nextDouble()),
                        Math.min(1, 0.4 + 0.3 * inst), 0, s.convectionHours * (0.6 + 0.8 * random.nextDouble()), 1, 0, 0));
            }
        }
    }

    private void publish() {
        List<Storm> copy = new ArrayList<>();
        for (Storm s : storms) {
            copy.add(s.copy());
        }
        snapshot = new Snapshot(t, rain.clone(), cloud.clone(), temp.clone(), windU.clone(), windV.clone(), dust.clone(),
                ash.clone(), fog.clone(), List.copyOf(copy), ticks, freeU.clone(), freeV.clone(), sky.clone());
    }
}
