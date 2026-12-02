package com.porcupinestudios.lotrport.season;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.porcupinestudios.lotrport.survival.BodyTemperature;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.GsonHelper;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Block;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.level.block.CropGrowEvent;

/**
 * Crops grow by the weather where they stand ({@code data/<ns>/season/crops.json}): each crop has the temperature it
 * starts growing at ({@code min}), grows fully between {@code best_low} and {@code best_high} and stops at {@code max};
 * between, each growth tick goes ahead with that chance. The temperature is the weather model's at the crop (season,
 * hour, cloud, height), so fields stand still in winter, slow in a cool spring and the hot south grows what the Shire
 * can't. Under a roof (a greenhouse) the air is drawn toward {@code shelter_temp}, and fires and ovens near a crop
 * warm it as they warm a player. Outside Middle-earth crops grow as vanilla's. Vanilla crops and LOTR's crop blocks
 * through NeoForge's {@link CropGrowEvent}; corn, berry bushes and grapevines through {@link #grows}.
 */
public final class Crops {
    static JsonObject data = new JsonObject();

    private Crops() {}

    public static void register() {
        NeoForge.EVENT_BUS.addListener(Crops::pre);
    }

    private static void pre(CropGrowEvent.Pre event) {
        if (event.getLevel() instanceof ServerLevel level && event.getResult() == CropGrowEvent.Pre.Result.DEFAULT
                && !grows(level, event.getPos(), event.getState().getBlock(), level.random)) {
            event.setResult(CropGrowEvent.Pre.Result.DO_NOT_GROW);
        }
    }

    /** Whether this growth tick goes ahead, by the climate's chance. */
    public static boolean grows(ServerLevel level, BlockPos pos, Block block, RandomSource random) {
        double f = factor(level, pos, block);
        return f >= 1 || random.nextDouble() < f;
    }

    /** The share of growth ticks that go ahead for this crop here now (0-1); 1 outside Middle-earth. */
    public static double factor(ServerLevel level, BlockPos pos, Block block) {
        double t = temperature(level, pos);
        return Double.isNaN(t) ? 1 : curve(rule(block), t);
    }

    /** The temperature a crop feels: the model's, a greenhouse's, plus nearby fires. NaN outside Middle-earth. */
    public static double temperature(ServerLevel level, BlockPos pos) {
        double t = Seasons.temperature(level, pos);
        if (Double.isNaN(t)) {
            return t;
        }
        if (!level.canSeeSky(pos.above())) {
            t += (GsonHelper.getAsDouble(data, "shelter_temp", 16) - t) * GsonHelper.getAsDouble(data, "shelter_pull", 0.6);
        }
        double share = GsonHelper.getAsDouble(data, "heat_share", 0.5);
        if (share > 0 && t < GsonHelper.getAsDouble(data, "heat_below", 22)) {
            t += BodyTemperature.heatNear(level, pos) * share;
        }
        return t;
    }

    /** The rule for a block: its id, then a pattern with *, then "default". */
    public static JsonObject rule(Block block) {
        JsonObject crops = GsonHelper.getAsJsonObject(data, "crops", new JsonObject());
        String id = BuiltInRegistries.BLOCK.getKey(block).toString();
        if (crops.has(id)) {
            return crops.getAsJsonObject(id);
        }
        for (var e : crops.entrySet()) {
            String k = e.getKey();
            if (k.endsWith("*") && id.startsWith(k.substring(0, k.length() - 1))) {
                return e.getValue().getAsJsonObject();
            }
        }
        return GsonHelper.getAsJsonObject(data, "default", new JsonObject());
    }

    /** The growth chance at {@code t} C for a rule: 0 below min, rising to 1 at best_low, 1 to best_high, 0 at max. */
    public static double curve(JsonObject r, double t) {
        double min = GsonHelper.getAsDouble(r, "min", 5);
        double lo = GsonHelper.getAsDouble(r, "best_low", 15);
        double hi = GsonHelper.getAsDouble(r, "best_high", 28);
        double max = GsonHelper.getAsDouble(r, "max", 38);
        if (t <= min || t >= max) {
            return 0;
        }
        if (t < lo) {
            return (t - min) / (lo - min);
        }
        if (t > hi) {
            return (max - t) / (max - hi);
        }
        return 1;
    }

    static void load(JsonElement e) {
        data = e == null ? new JsonObject() : e.getAsJsonObject();
    }
}
