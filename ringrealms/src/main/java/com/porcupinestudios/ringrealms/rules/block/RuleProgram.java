package com.porcupinestudios.ringrealms.rules.block;

import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.JsonOps;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayList;
import java.util.List;

/**
 * A player's rule program: a named stack of blocks a colony runs every {@code everyPeriods} simulation steps. The
 * same programs drive workloads and production now, and governors, caravans and loadouts later. Programs import and
 * export as JSON ({@link #toJson}, {@link #fromJson}).
 */
public record RuleProgram(String name, boolean enabled, int everyPeriods, List<Stmt> body) {
    public static final Codec<RuleProgram> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.STRING.fieldOf("name").forGetter(RuleProgram::name),
            Codec.BOOL.optionalFieldOf("enabled", true).forGetter(RuleProgram::enabled),
            Codec.INT.optionalFieldOf("every_periods", 1).forGetter(RuleProgram::everyPeriods),
            Stmt.CODEC.listOf().fieldOf("body").forGetter(RuleProgram::body))
            .apply(i, RuleProgram::new));
    public static final Codec<List<RuleProgram>> LIST_CODEC = CODEC.listOf();

    public void run(RuleContext ctx) {
        if (!enabled) {
            return;
        }
        for (Stmt s : body) {
            s.run(ctx, 0);
        }
    }

    /** Every block type used, with repeats. */
    public List<String> blocks() {
        List<String> out = new ArrayList<>();
        body.forEach(s -> s.collect(out));
        return out;
    }

    public static String toJson(List<RuleProgram> programs) {
        JsonElement json = LIST_CODEC.encodeStart(JsonOps.INSTANCE, programs).getOrThrow();
        return new GsonBuilder().setPrettyPrinting().create().toJson(json);
    }

    /** Reads programs exported by {@link #toJson} (or one program on its own). */
    public static DataResult<List<RuleProgram>> fromJson(String text) {
        JsonElement json;
        try {
            json = JsonParser.parseString(text);
        } catch (RuntimeException e) {
            return DataResult.error(() -> "Not JSON: " + e.getMessage());
        }
        if (json.isJsonObject()) {
            return CODEC.parse(JsonOps.INSTANCE, json).map(List::of);
        }
        return LIST_CODEC.parse(JsonOps.INSTANCE, json);
    }
}
