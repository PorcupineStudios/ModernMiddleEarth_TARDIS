package com.porcupinestudios.ringbearer.api.client.quality;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Picks the preset this computer can best handle: every signal (the GPU's kind, its memory, the memory given to
 * Minecraft, the computer's memory, CPU threads) names the highest tier it allows, and the lowest of them wins (the
 * bottleneck). All numbers and GPU patterns come from {@code quality/detection.json}; see
 * {@code api/docs/quality-presets.md}.
 */
public final class Recommender {
    /** What limited the choice: a signal and the tier it allows. */
    public record Limit(String signal, String tier, String detail) {}

    /**
     * The tier chosen, the signals that hold it there, the GPU class matched (null if none) and whether the driver's
     * video memory figure was believed (not for classes with {@code "ignoreVram": true}, such as integrated chips that
     * report shared memory, nor above {@code maxVramMb}).
     */
    public record Result(String tier, List<Limit> limits, String gpuClass, boolean vramTrusted) {}

    private Recommender() {}

    public static Result recommend(Hardware hw, JsonObject rules) {
        List<String> tiers = new ArrayList<>();
        for (JsonElement t : arrayOr(rules, "tiers")) {
            tiers.add(t.getAsString());
        }
        if (tiers.isEmpty()) {
            tiers = List.of("potato", "low", "medium", "high", "ultra");
        }
        List<Limit> all = new ArrayList<>();
        String top = tiers.get(tiers.size() - 1);

        String gpuText = (hw.gpu() + " " + hw.vendor()).toLowerCase(Locale.ROOT);
        String gpuClass = null;
        String unknownVram = str(rules, "unknownVram", tiers.get(Math.min(2, tiers.size() - 1)));
        boolean vramTrusted = hw.vramMb() > 0
                && hw.vramMb() <= (rules.has("maxVramMb") ? rules.get("maxVramMb").getAsLong() : Long.MAX_VALUE);
        for (JsonElement c : arrayOr(rules, "gpuClasses")) {
            JsonObject cls = c.getAsJsonObject();
            if (matches(gpuText, arrayOr(cls, "match")) && !matches(gpuText, arrayOr(cls, "except"))) {
                gpuClass = str(cls, "name", "?");
                all.add(new Limit("gpu", str(cls, "max", top), hw.gpuName()));
                unknownVram = str(cls, "unknownVram", unknownVram);
                vramTrusted &= !(cls.has("ignoreVram") && cls.get("ignoreVram").getAsBoolean());
                break;
            }
        }
        JsonObject limits = rules.has("limits") ? rules.getAsJsonObject("limits") : new JsonObject();
        if (vramTrusted) {
            all.add(new Limit("vram", step(limits, "vramMb", hw.vramMb(), top), Hardware.gb(hw.vramMb())));
        } else {
            all.add(new Limit("vram", unknownVram, "?"));
        }
        all.add(new Limit("heap", step(limits, "heapMb", hw.heapMb(), top), Hardware.gb(hw.heapMb())));
        if (hw.systemRamMb() > 0) {
            all.add(new Limit("ram", step(limits, "systemRamMb", hw.systemRamMb(), top), Hardware.gb(hw.systemRamMb())));
        }
        all.add(new Limit("threads", step(limits, "threads", hw.threads(), top), Integer.toString(hw.threads())));

        int best = tiers.size() - 1;
        for (Limit l : all) {
            int i = tiers.indexOf(l.tier());
            if (i >= 0) {
                best = Math.min(best, i);
            }
        }
        String tier = tiers.get(best);
        List<Limit> holding = new ArrayList<>();
        if (best < tiers.size() - 1) {
            for (Limit l : all) {
                if (l.tier().equals(tier)) {
                    holding.add(l);
                }
            }
        }
        return new Result(tier, List.copyOf(holding), gpuClass, vramTrusted);
    }

    /** {@code [[min, tier], ...]} in rising order: the tier of the last step whose min the value reaches. */
    private static String step(JsonObject limits, String key, long value, String top) {
        if (!limits.has(key)) {
            return top;
        }
        String tier = null;
        for (JsonElement e : limits.getAsJsonArray(key)) {
            JsonArray s = e.getAsJsonArray();
            if (value >= s.get(0).getAsLong()) {
                tier = s.get(1).getAsString();
            }
        }
        if (tier == null) {
            JsonArray first = limits.getAsJsonArray(key).get(0).getAsJsonArray();
            tier = first.get(1).getAsString();
        }
        return tier;
    }

    private static boolean matches(String text, JsonArray patterns) {
        for (JsonElement p : patterns) {
            if (Pattern.compile(p.getAsString(), Pattern.CASE_INSENSITIVE).matcher(text).find()) {
                return true;
            }
        }
        return false;
    }

    private static JsonArray arrayOr(JsonObject o, String key) {
        return o.has(key) && o.get(key).isJsonArray() ? o.getAsJsonArray(key) : new JsonArray();
    }

    private static String str(JsonObject o, String key, String fallback) {
        return o.has(key) ? o.get(key).getAsString() : fallback;
    }
}
