package com.porcupinestudios.lotrport.client;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.porcupinestudios.lotrport.LotrPort;
import java.io.Reader;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.GsonHelper;

/**
 * How region looks hold up under an Iris shader pack ({@code assets/<ns>/shader_packs.json}). Packs draw their own
 * fog and ignore vanilla's distances and colour, so a land whose mood is its fog (Mordor's close brown haze) lost it:
 * {@link ColorGrade} draws a haze in the look's fog colour over the pack's frame instead, thickest at the horizon
 * (where the far land is) and thinning toward the player's feet, darkened at night with the sky.
 */
public final class PackLook {
    private static final ResourceLocation FILE = LotrPort.id("shader_packs.json");
    private static JsonObject data;

    private PackLook() {}

    static JsonObject data() {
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
                LotrPort.LOG.warn("[atmosphere] couldn't read the shader pack settings: {}", e.toString());
            }
        }
        return data;
    }

    static void reload() {
        data = null;
    }

    /** Haze per unit of fog: fog_color_strength x (1 - fog_end) x this. */
    static float hazeFromFog() {
        return GsonHelper.getAsFloat(data(), "haze_from_fog", 0.9f);
    }

    /**
     * The haze's shape for the shader: [horizon height on screen (0 bottom .. 1 top), reach below the horizon (share
     * of the screen), haze at the player's feet, haze up the sky].
     */
    static float[] shape(float pitchDegrees, float fovDegrees, float fogEnd) {
        JsonObject d = data();
        // the horizon: looking down (pitch > 0) lifts it up the screen
        float t = (float) (Math.tan(Math.toRadians(pitchDegrees)) / Math.tan(Math.toRadians(fovDegrees / 2)));
        float horizon = 0.5f + 0.5f * t;
        JsonArray reach = d.has("haze_reach") ? d.getAsJsonArray("haze_reach") : null;
        float r0 = reach == null ? 0.12f : reach.get(0).getAsFloat();
        float r1 = reach == null ? 0.6f : reach.get(1).getAsFloat();
        // the nearer the fog, the further down the screen the haze reaches
        float r = r0 + (r1 - r0) * Math.clamp(1 - fogEnd, 0, 1);
        return new float[] {horizon, r, GsonHelper.getAsFloat(d, "haze_near", 0.25f),
                GsonHelper.getAsFloat(d, "haze_sky", 0.7f)};
    }

    /** How much of a look's pack grade is left at night (packs are dark at night themselves). */
    static float gradeNight() {
        return GsonHelper.getAsFloat(data(), "grade_night", 0.35f);
    }

    /** How bright the haze is at night (a share of its day colour). */
    static float night() {
        return GsonHelper.getAsFloat(data(), "haze_night", 0.18f);
    }
}
