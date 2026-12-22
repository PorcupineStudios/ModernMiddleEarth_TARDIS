package com.porcupinestudios.stormlight.surge;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * One Surge as one Radiant has it: the shared numbers with their order's and Ideal's layers laid over them
 * ({@link SurgeData#tier}). Sent to the owner's client as JSON, so both sides move by the same numbers.
 */
public final class SurgeTier {
    public static final SurgeTier EMPTY = new SurgeTier(new JsonObject());

    private final JsonObject numbers;

    SurgeTier(JsonObject numbers) {
        this.numbers = numbers;
    }

    public static SurgeTier parse(String json) {
        return new SurgeTier(JsonParser.parseString(json).getAsJsonObject());
    }

    /** A copy with a layer's keys put over this one's. */
    SurgeTier with(JsonObject layer) {
        JsonObject out = numbers.deepCopy();
        for (Map.Entry<String, JsonElement> e : layer.entrySet()) {
            out.add(e.getKey(), e.getValue());
        }
        return new SurgeTier(out);
    }

    public double num(String key, double fallback) {
        JsonElement e = numbers.get(key);
        return e != null && e.isJsonPrimitive() && e.getAsJsonPrimitive().isNumber() ? e.getAsDouble() : fallback;
    }

    public int count(String key, int fallback) {
        return (int) Math.round(num(key, fallback));
    }

    /** A length given in seconds, as ticks. */
    public int seconds(String key, double fallback) {
        return (int) Math.round(num(key, fallback) * 20);
    }

    /** A table among the numbers ({@code scry}); empty if there is none. */
    public JsonObject table(String key) {
        return SurgeData.object(numbers, key);
    }

    /** What this Radiant can do with the Surge, in the order the mode key steps through. */
    public List<String> modes() {
        List<String> out = new ArrayList<>();
        if (numbers.get("modes") instanceof JsonArray a) {
            a.forEach(e -> out.add(e.getAsString()));
        }
        return out;
    }

    @Override
    public String toString() {
        return numbers.toString();
    }
}
