package com.porcupinestudios.lotrport.client.vfx;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.porcupinestudios.lotrport.LotrClientConfig;
import com.porcupinestudios.lotrport.LotrPort;
import com.porcupinestudios.lotrport.client.Atmosphere;
import com.porcupinestudios.ringbearer.api.client.ClientWeather;
import com.porcupinestudios.ringbearer.api.client.IrisCompat;
import java.io.Reader;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.GsonHelper;
import net.minecraft.util.Mth;

/**
 * The look of a storm where you stand (Nora 2026-11-30: "make the shader version a little more stylized", with dark
 * moody storm skies, cool grading and bright branching lightning as the references): a cool, desaturated, contrasty
 * grade and a blue tint easing in with the local rain, thunder and cloud (client/ClientWeather), and a blue-white flash
 * with each lightning strike. Applied by {@code client/ColorGrade}, which also draws over a shader pack's frame, so it
 * works with packs (stronger there: {@code pack_strength}). The storm ceiling, bolts and veils are
 * {@link SkyStorms}. Data: {@code assets/<ns>/weather/storm_style.json}; client config {@code vfx.stormStyle}.
 */
public final class StormStyle {
    private static final ResourceLocation FILE = LotrPort.id("weather/storm_style.json");
    private static JsonObject data;
    private static float flash;

    private StormStyle() {}

    /** The style's data (read once, again after a resource reload). */
    public static JsonObject data() {
        if (data == null) {
            data = new JsonObject();
            try {
                var res = Minecraft.getInstance().getResourceManager().getResource(FILE);
                if (res.isPresent()) {
                    try (Reader r = res.get().openAsReader()) {
                        data = JsonParser.parseReader(r).getAsJsonObject();
                    }
                }
            } catch (Exception e) {
                LotrPort.LOG.warn("[weather] couldn't read the storm style: {}", e.toString());
            }
        }
        return data;
    }

    /** Forgets the data (a resource reload). */
    public static void reload() {
        data = null;
        ash = null;
        blizzard = null;
    }

    /** How stormy it is here, 0-1, times the strength for this pipeline. */
    public static float amount() {
        if (!LotrClientConfig.VFX_STORM_STYLE.get()) {
            return 0;
        }
        float k = Math.clamp(ClientWeather.rain() * 0.7f + ClientWeather.thunder() * 0.6f
                + Math.max(0, ClientWeather.cloud() - 0.5f) * 0.6f, 0, 1);
        float strength = GsonHelper.getAsFloat(data(), IrisCompat.shaderPackInUse() ? "pack_strength" : "vanilla_strength",
                IrisCompat.shaderPackInUse() ? 1 : 0.6f);
        return k * strength;
    }

    /** A lightning strike: the screen flashes (SkyStorms calls this; brighter the nearer). */
    public static void flash(float strength) {
        flash = Math.max(flash, Math.min(1, strength));
    }

    /** Eases the flash out; once a frame. */
    public static void tick(float frameSeconds) {
        float decay = GsonHelper.getAsFloat(GsonHelper.getAsJsonObject(data(), "flash", new JsonObject()), "decay", 0.18f);
        flash = Math.max(0, flash - frameSeconds / Math.max(0.01f, decay));
    }

    public static float flash() {
        return flash;
    }

    /** The offset to grade value {@code i} ({@link Atmosphere#GRADE} order). */
    public static float grade(int i) {
        float k = amount();
        float off = 0;
        if (k > 0.002f) {
            JsonObject g = GsonHelper.getAsJsonObject(data(), "grade", new JsonObject());
            String name = Atmosphere.gradeName(i);
            off = name != null && g.has(name) ? g.get(name).getAsFloat() * k : 0;
        }
        // thick ash (Orodruin's plume, the Darkness out of Mordor) dims and browns the day: the style's ash.grade
        float ashK = LotrClientConfig.VFX_STORM_STYLE.get()
                ? ashLevel(com.porcupinestudios.ringbearer.api.client.ClientWeather.ash()) : 0;
        if (ashK > 0.002f) {
            JsonObject g = GsonHelper.getAsJsonObject(GsonHelper.getAsJsonObject(data(), "ash", new JsonObject()), "grade",
                    new JsonObject());
            String name = Atmosphere.gradeName(i);
            off += name != null && g.has(name) ? g.get(name).getAsFloat() * ashK : 0;
        }
        if (flash > 0.002f && "brightness".equals(Atmosphere.gradeName(i))) {
            off += flash * GsonHelper.getAsFloat(GsonHelper.getAsJsonObject(data(), "flash", new JsonObject()),
                    "brightness", 0.55f);
        }
        return off;
    }

    /** The tint {r, g, b, amount}: the storm's, or the flash's while it lasts. */
    public static float[] tint() {
        float k = amount();
        float[] t = rgba(GsonHelper.getAsJsonArray(data(), "tint", null), 0.55f, 0.66f, 0.82f, 0.16f);
        t[3] *= k;
        if (flash > 0.002f) {
            float[] f = rgba(GsonHelper.getAsJsonArray(GsonHelper.getAsJsonObject(data(), "flash", new JsonObject()),
                    "tint", null), 0.82f, 0.88f, 1, 0.35f);
            float w = flash * f[3];
            if (w > t[3]) {
                t = new float[] { f[0], f[1], f[2], w };
            }
        }
        return t;
    }

    private static VfxSpec.Storm ash;
    private static VfxSpec.Storm blizzard;

    /** The storm a blizzard brings (white-out fog, driven snow, sheets), from the style's {@code blizzard}. */
    public static VfxSpec.Storm blizzardStorm() {
        if (blizzard == null) {
            blizzard = new VfxSpec.Storm("snow", num("blizzard", "fog_end", 0.12f), (int) Long.parseLong(
                    GsonHelper.getAsString(GsonHelper.getAsJsonObject(data(), "blizzard", new JsonObject()), "color",
                            "e6ecf2"), 16), num("blizzard", "particles", 70), num("blizzard", "wind", 5),
                    num("blizzard", "sheet", 0.45f));
        }
        return blizzard;
    }

    /** How thick the ash storm is for this much ash in the air (0-1), from the style's {@code ash} start and full. */
    public static float ashLevel(float ash) {
        float start = num("ash", "start", 0.25f);
        float full = num("ash", "full", 1.2f);
        float t = Math.clamp((ash - start) / Math.max(0.01f, full - start), 0, 1);
        return t * t * (3 - 2 * t);
    }

    /** The storm the drifting ash brings (fog, colour, particles), from the style's {@code ash}. */
    public static VfxSpec.Storm ashStorm() {
        if (ash == null) {
            ash = new VfxSpec.Storm("ash", num("ash", "fog_end", 0.35f), (int) Long.parseLong(GsonHelper.getAsString(
                    GsonHelper.getAsJsonObject(data(), "ash", new JsonObject()), "color", "4a4038"), 16),
                    num("ash", "particles", 30), num("ash", "wind", 2), num("ash", "sheet", 0.35f));
        }
        return ash;
    }

    static float[] rgba(JsonArray a, float r, float g, float b, float w) {
        if (a == null || a.size() < 3) {
            return new float[] { r, g, b, w };
        }
        return new float[] { a.get(0).getAsFloat(), a.get(1).getAsFloat(), a.get(2).getAsFloat(),
                a.size() > 3 ? a.get(3).getAsFloat() : w };
    }

    static float num(String group, String key, float def) {
        return GsonHelper.getAsFloat(GsonHelper.getAsJsonObject(data(), group, new JsonObject()), key, def);
    }

    static float[] pair(String group, String key, float a, float b) {
        JsonArray arr = GsonHelper.getAsJsonArray(GsonHelper.getAsJsonObject(data(), group, new JsonObject()), key, null);
        return arr == null || arr.size() < 2 ? new float[] { a, b }
                : new float[] { arr.get(0).getAsFloat(), arr.get(1).getAsFloat() };
    }

    static float lerp(float t, float a, float b) {
        return Mth.lerp(t, a, b);
    }
}
