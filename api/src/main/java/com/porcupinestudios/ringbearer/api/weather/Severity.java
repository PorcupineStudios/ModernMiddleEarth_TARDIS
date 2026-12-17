package com.porcupinestudios.ringbearer.api.weather;

import com.google.gson.JsonObject;
import net.minecraft.util.GsonHelper;

/**
 * How bad the weather is (lotr/docs/weather.md "Severity"): rain and snow by their rate (mm/h of water: drizzle,
 * light, moderate, heavy, violent), thunderstorms by their thunder (thunder, strong, severe; a severe one in air
 * above freezing hails). Shared by the server (hail stings, the forecast) and the client (how rain looks, how far you
 * see). Thresholds: {@code severity} in {@code weather/settings.json}; the model's rates are a 26 km cell's mean with
 * the showers' local noise, so they run lower than a rain gauge's.
 */
public final class Severity {
    public static final int DRY = 0;
    public static final int DRIZZLE = 1;
    public static final int LIGHT = 2;
    public static final int MODERATE = 3;
    public static final int HEAVY = 4;
    public static final int VIOLENT = 5;
    public static final String[] RAIN = {"dry", "drizzle", "light rain", "moderate rain", "heavy rain", "violent rain"};
    public static final String[] SNOW = {"dry", "flurries", "light snow", "moderate snow", "heavy snow", "very heavy snow"};
    public static final String[] STORM = {"", "thunder", "a strong thunderstorm", "a severe thunderstorm"};

    private Severity() {}

    /**
     * Whose settings set the thresholds ({@code clouds.severity}); the LOTR port points this at Middle-earth's. Called
     * from the client too, where there is no world to ask.
     */
    public static java.util.function.Supplier<WeatherSettings> settings = () -> WeatherSettings.DEFAULT;

    static JsonObject data() {
        WeatherSettings s = settings.get();
        return s.clouds.has("severity") ? s.clouds.getAsJsonObject("severity") : new JsonObject();
    }

    /** The class of rain or snow falling at {@code mmh} mm/h of water. */
    public static int rain(double mmh) {
        JsonObject d = data();
        if (mmh < GsonHelper.getAsDouble(d, "drizzle_from", 0.3)) {
            return DRY;
        }
        if (mmh < GsonHelper.getAsDouble(d, "light_from", 0.6)) {
            return DRIZZLE;
        }
        if (mmh < GsonHelper.getAsDouble(d, "moderate_from", 1.5)) {
            return LIGHT;
        }
        if (mmh < GsonHelper.getAsDouble(d, "heavy_from", 3.5)) {
            return MODERATE;
        }
        return mmh < GsonHelper.getAsDouble(d, "violent_from", 8) ? HEAVY : VIOLENT;
    }

    /** The class of a thunderstorm by its thunder (0-1): 0 none, 1 thunder, 2 strong, 3 severe. */
    public static int storm(double thunder) {
        JsonObject d = data();
        if (thunder < GsonHelper.getAsDouble(d, "thunder_from", 0.2)) {
            return 0;
        }
        if (thunder < GsonHelper.getAsDouble(d, "strong_from", 0.5)) {
            return 1;
        }
        return thunder < GsonHelper.getAsDouble(d, "severe_from", 0.75) ? 2 : 3;
    }

    /** Whether a storm hails: severe, in air above freezing (below, it is snow) and not too hot to keep the ice. */
    public static boolean hail(double thunder, double temp) {
        JsonObject d = data();
        return storm(thunder) >= 3 && temp > GsonHelper.getAsDouble(d, "hail_above", 0)
                && temp < GsonHelper.getAsDouble(d, "hail_below", 32);
    }

    /** How far one sees in this rain or snow (km): from {@code visibility_km}, by class (snow sees less). */
    public static double visibilityKm(int rainClass, boolean snow) {
        double[] def = snow ? new double[] {99, 4, 1.5, 0.8, 0.4, 0.2} : new double[] {99, 6, 9, 4, 1.5, 0.6};
        JsonObject d = data();
        String key = snow ? "snow_visibility_km" : "visibility_km";
        if (d.has(key) && d.getAsJsonArray(key).size() > rainClass) {
            return d.getAsJsonArray(key).get(rainClass).getAsDouble();
        }
        return def[rainClass];
    }

    /** A line for people: "heavy rain, a severe thunderstorm with hail". */
    public static String describe(double mmh, double thunder, double temp, boolean snow) {
        int r = rain(mmh);
        int st = storm(thunder);
        String what = (snow ? SNOW : RAIN)[r];
        if (st == 0) {
            return what;
        }
        String storm = STORM[st] + (hail(thunder, temp) ? " with hail" : "");
        return r == DRY ? storm : what + ", " + storm;
    }
}
