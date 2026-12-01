package com.porcupinestudios.lotrport.client;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.porcupinestudios.lotrport.LotrClientConfig;
import com.porcupinestudios.lotrport.LotrPort;
import com.porcupinestudios.lotrport.compat.iris.IrisCompat;
import com.porcupinestudios.lotrport.season.Seasons;
import com.porcupinestudios.lotrport.weather.WeatherSettings;
import com.porcupinestudios.ringbearer.api.provider.Season;
import java.io.Reader;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.GsonHelper;
import net.minecraft.world.level.biome.Biome;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;

/**
 * The seasons on the client (docs/plans/seasons.md): grass and leaf colours shift through the Shire Reckoning year
 * (spring's fresh green, autumn's gold and red, winter's dun), more where winters are cold, never in the hot and
 * dead lands, with per-biome rules (Lothlórien's mallorns gold from autumn till spring); and a seasonal colour grade,
 * drawn by {@link ColorGrade} with or without a shader pack. Shader packs draw blocks with the colours given here,
 * so the colours hold under any pack. Colours step on {@code steps} times a year: each step clears the tint caches
 * and re-meshes the chunks. Data {@code assets/<ns>/season/colours.json}; client config {@code vfx.seasonColours},
 * {@code vfx.seasonGrade}. Also gives {@link Seasons} the client's temperature, for rain or snow.
 */
@EventBusSubscriber(modid = LotrPort.MOD_ID, bus = EventBusSubscriber.Bus.GAME, value = Dist.CLIENT)
public final class SeasonLook {
    private static final ResourceLocation FILE = LotrPort.id("season/colours.json");
    private record Tints(int[] tint, float[] amount) {}
    private record Rule(Tints grass, Tints foliage, float scale) {}
    private static final Rule NONE = new Rule(null, null, 0);

    private static JsonObject data;
    private static final Map<Biome, Rule> RULES = Collections.synchronizedMap(new IdentityHashMap<>());
    /** The season's weights for the colours (stepped), read by chunk meshing threads. */
    private static volatile float[] weights = {0, 0, 1, 0};
    private static int step = Integer.MIN_VALUE;
    private static boolean on;

    private SeasonLook() {}

    /** Called once from the client setup. */
    static void init() {
        Seasons.clientThread = () -> Minecraft.getInstance().isSameThread();
        Seasons.clientTemperature = SeasonLook::temperature;
    }

    /** The model's temperature at a block from the player's (the lapse rate for the height between). */
    private static double temperature(BlockPos pos) {
        float t = ClientWeather.temperature();
        var player = Minecraft.getInstance().player;
        if (Float.isNaN(t) || player == null) {
            return Double.NaN;
        }
        WeatherSettings s = WeatherSettings.get();
        return t - s.lapse * (pos.getY() - player.getY()) * s.verticalScale / 1000;
    }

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
                LotrPort.LOG.warn("[season] couldn't read the season colours: {}", e.toString());
            }
        }
        return data;
    }

    /** Forgets the data (a resource reload): colours are worked out again and the chunks re-meshed. */
    public static void reload() {
        data = null;
        RULES.clear();
        step = Integer.MIN_VALUE;
    }

    @SubscribeEvent
    public static void login(ClientPlayerNetworkEvent.LoggingIn event) {
        Seasons.learnBiomes(event.getPlayer().level().registryAccess());
        RULES.clear();
        step = Integer.MIN_VALUE;
    }

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null) {
            return;
        }
        boolean want = LotrClientConfig.VFX_SEASON_COLOURS.get();
        int steps = Math.max(4, GsonHelper.getAsInt(data(), "steps", 96));
        Season s = Seasons.of(level.getDayTime());
        int q = want ? (int) Math.floor(s.year() * steps) : -1;
        if (q != step || want != on) {
            if (RULES.isEmpty()) {
                buildRules(level);
            }
            double[] w = new Season((q + 0.5) / steps).weights();
            weights = new float[] {(float) w[0], (float) w[1], (float) w[2], (float) w[3]};
            boolean first = step == Integer.MIN_VALUE;
            step = q;
            on = want;
            level.clearTintCaches();
            if (mc.levelRenderer != null && (!first || level.getChunkSource().getLoadedChunksCount() > 0)) {
                mc.levelRenderer.allChanged(); // the colours are baked into the chunk meshes
            }
        }
    }

    private static void buildRules(ClientLevel level) {
        JsonObject d = data();
        JsonArray fixed = d.has("fixed") ? d.getAsJsonArray("fixed") : new JsonArray();
        JsonObject over = GsonHelper.getAsJsonObject(d, "biomes", new JsonObject());
        float cold = GsonHelper.getAsFloat(d, "cold_full", 0.55f);
        float warm = GsonHelper.getAsFloat(d, "warm_none", 1.15f);
        Tints grass = tints(GsonHelper.getAsJsonObject(d, "grass", new JsonObject()));
        Tints foliage = tints(GsonHelper.getAsJsonObject(d, "foliage", new JsonObject()));
        level.registryAccess().registry(Registries.BIOME).ifPresent(r -> r.entrySet().forEach(e -> {
            ResourceLocation id = e.getKey().location();
            if (!id.getNamespace().equals(LotrPort.MOD_ID)) {
                return;
            }
            String name = id.getPath();
            for (JsonElement f : fixed) {
                if (matches(name, f.getAsString())) {
                    RULES.put(e.getValue(), NONE);
                    return;
                }
            }
            Tints g = grass;
            Tints fo = foliage;
            for (var o : over.entrySet()) {
                if (matches(name, o.getKey())) {
                    JsonObject b = o.getValue().getAsJsonObject();
                    if (b.has("grass")) {
                        g = tints(b.getAsJsonObject("grass"));
                    }
                    if (b.has("foliage")) {
                        fo = tints(b.getAsJsonObject("foliage"));
                    }
                }
            }
            float t = e.getValue().getBaseTemperature();
            float scale = Math.clamp((warm - t) / Math.max(0.01f, warm - cold), 0, 1);
            RULES.put(e.getValue(), new Rule(g, fo, scale));
        }));
    }

    private static boolean matches(String name, String pattern) {
        if (pattern.startsWith("*")) {
            return name.endsWith(pattern.substring(1));
        }
        return pattern.endsWith("*") ? name.startsWith(pattern.substring(0, pattern.length() - 1)) : name.equals(pattern);
    }

    private static Tints tints(JsonObject o) {
        String[] names = {"winter", "spring", "summer", "autumn"};
        int[] tint = new int[4];
        float[] amount = new float[4];
        for (int i = 0; i < 4; i++) {
            JsonObject s = GsonHelper.getAsJsonObject(o, names[i], new JsonObject());
            tint[i] = Integer.parseInt(GsonHelper.getAsString(s, "tint", "#000000").replace("#", ""), 16);
            amount[i] = GsonHelper.getAsFloat(s, "amount", 0);
        }
        return new Tints(tint, amount);
    }

    /** A Middle-earth biome's grass colour this season (the mixin on Biome). */
    public static int grass(Biome biome, int colour) {
        Rule r = on ? RULES.get(biome) : null;
        return r == null || r.grass == null ? colour : apply(colour, r.grass, r.scale);
    }

    /** A Middle-earth biome's leaf colour this season. */
    public static int foliage(Biome biome, int colour) {
        Rule r = on ? RULES.get(biome) : null;
        return r == null || r.foliage == null ? colour : apply(colour, r.foliage, r.scale);
    }

    private static int apply(int c, Tints t, float scale) {
        if (scale <= 0) {
            return c;
        }
        float[] w = weights;
        float r = c >> 16 & 255;
        float g = c >> 8 & 255;
        float b = c & 255;
        for (int i = 0; i < 4; i++) {
            float a = w[i] * t.amount[i] * scale;
            if (a > 0) {
                r += ((t.tint[i] >> 16 & 255) - r) * a;
                g += ((t.tint[i] >> 8 & 255) - g) * a;
                b += ((t.tint[i] & 255) - b) * a;
            }
        }
        return (c & 0xFF000000) | Math.round(r) << 16 | Math.round(g) << 8 | Math.round(b);
    }

    /** The seasonal grade's offset to grade value {@code i} (ColorGrade), in Middle-earth. */
    static float grade(int i, double pt) {
        Minecraft mc = Minecraft.getInstance();
        if (!LotrClientConfig.VFX_SEASON_GRADE.get() || mc.level == null || mc.player == null
                || !LotrAmbience.inMiddleEarth(mc.level, mc.player.blockPosition())) {
            return 0;
        }
        String name = Atmosphere.gradeName(i);
        if (name == null) {
            return 0;
        }
        JsonObject g = GsonHelper.getAsJsonObject(data(), "grade", new JsonObject());
        double[] w = Seasons.of(mc.level.getDayTime()).weights();
        String[] names = {"winter", "spring", "summer", "autumn"};
        float off = 0;
        for (int k = 0; k < 4; k++) {
            JsonObject s = GsonHelper.getAsJsonObject(g, names[k], new JsonObject());
            off += (float) w[k] * GsonHelper.getAsFloat(s, name, 0);
        }
        float strength = GsonHelper.getAsFloat(data(), IrisCompat.shaderPackInUse() ? "grade_pack_strength"
                : "grade_strength", 1);
        return off * strength;
    }
}
