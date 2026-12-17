package com.porcupinestudios.lotrport.client;

import com.porcupinestudios.ringbearer.api.client.ClientWeather;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.porcupinestudios.lotrport.LotrClientConfig;
import com.porcupinestudios.lotrport.LotrPort;
import com.porcupinestudios.ringbearer.api.client.IrisCompat;
import com.porcupinestudios.lotrport.season.Seasons;
import com.porcupinestudios.ringbearer.api.weather.WeatherSettings;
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
    private static volatile float[] weightsSouth = {1, 0, 0, 0};

    /** The season's weights at block z: the south's half a year round. */
    private static float[] weightsAt(double z) {
        return !Double.isNaN(z) && com.porcupinestudios.lotrport.weather.MiddleEarthWeather.settings().seasonScale(z) < 0
                ? weightsSouth : weights;
    }
    private static int step = Integer.MIN_VALUE;
    private static boolean on;

    private SeasonLook() {}

    /** Called once from the client setup. */
    /**
     * The day time of the moment the player is in (their season, under time travel): the server sends a time
     * traveller their moment's clock (ringbearer_api {@code time/PlayerClock}), so the level's own is already it.
     */
    public static long dayTime(ClientLevel level) {
        return level.getDayTime();
    }

    static void init() {
        Seasons.clientThread = () -> Minecraft.getInstance().isSameThread();
        Seasons.clientTemperature = SeasonLook::temperature;
        Seasons.clientRate = p -> ClientWeather.rainRate();
        com.porcupinestudios.ringbearer.api.weather.WeatherNet.climateHandler = SeasonLook::climate;
    }

    /** The model's temperature at a block from the player's (the lapse rate for the height between). */
    private static double temperature(BlockPos pos) {
        float t = ClientWeather.temperature();
        var player = Minecraft.getInstance().player;
        if (Float.isNaN(t) || player == null) {
            return Double.NaN;
        }
        WeatherSettings s = com.porcupinestudios.lotrport.weather.MiddleEarthWeather.settings();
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
        climate = null;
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
        Season s = Seasons.of(dayTime(level));
        int q = want ? (int) Math.floor(s.year() * steps) : -1;
        if (q != step || want != on) {
            if (RULES.isEmpty()) {
                buildRules(level);
            }
            double[] w = new Season((q + 0.5) / steps).weights();
            weights = new float[] {(float) w[0], (float) w[1], (float) w[2], (float) w[3]};
            double[] sw = new Season((q + 0.5) / steps + 0.5).weights(); // south of the equator
            weightsSouth = new float[] {(float) sw[0], (float) sw[1], (float) sw[2], (float) sw[3]};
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
        JsonObject cl = GsonHelper.getAsJsonObject(d, "climate", new JsonObject());
        climateK = new float[] {GsonHelper.getAsFloat(cl, "green_above", 8), GsonHelper.getAsFloat(cl, "dead_below", -4),
                GsonHelper.getAsFloat(cl, "humid_keeps", 0.55f), GsonHelper.getAsFloat(cl, "dry_heat_from", 16),
                GsonHelper.getAsFloat(cl, "dry_heat_full", 26), GsonHelper.getAsFloat(cl, "dry_humidity", 0.5f),
                GsonHelper.getAsFloat(cl, "dry_humidity_full", 0.15f)};
        JsonObject sd = GsonHelper.getAsJsonObject(cl, "summer_dry", new JsonObject());
        int sdTint = Integer.parseInt(GsonHelper.getAsString(sd, "tint", "#c2ad62").replace("#", ""), 16);
        float sdAmount = GsonHelper.getAsFloat(sd, "amount", 0.6f);
        summerDry = new Tints(new int[] {sdTint, sdTint, sdTint, sdTint}, new float[] {sdAmount, sdAmount, sdAmount, sdAmount});
        JsonObject kinds = GsonHelper.getAsJsonObject(GsonHelper.getAsJsonObject(d, "leaves", new JsonObject()), "kinds",
                new JsonObject());
        Tints[] lk = new Tints[LEAF_KINDS.length];
        for (int i = 0; i < LEAF_KINDS.length; i++) {
            lk[i] = kinds.has(LEAF_KINDS[i]) ? tints(kinds.getAsJsonObject(LEAF_KINDS[i])) : null;
        }
        leafKinds = lk;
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

    /** The climate map from the server (winter and summer means, humidity), or null before it comes. */
    private static volatile com.porcupinestudios.ringbearer.api.weather.WeatherNet.Climate climate;
    /** {green_above, dead_below, humid_keeps, dry_heat_from, dry_heat_full, dry_humidity, dry_humidity_full}. */
    private static volatile float[] climateK = {8, -4, 0.55f, 16, 26, 0.5f, 0.15f};
    private static volatile Tints summerDry;

    /** The climate map arrived: colours are worked out again and the chunks re-meshed. */
    static void climate(com.porcupinestudios.ringbearer.api.weather.WeatherNet.Climate c) {
        climate = c;
        step = Integer.MIN_VALUE;
    }

    private static float smooth(float t) {
        t = Math.clamp(t, 0, 1);
        return t * t * (3 - 2 * t);
    }

    /**
     * How strongly each season shows at a place: {winter, spring, summer, autumn, summer drought}. From the climate
     * map: winter grass dies back where winters are cold (fully below {@code dead_below}, none above
     * {@code green_above}, C), less where the air is humid ({@code humid_keeps}: a wet coast stays greener); autumn and
     * spring follow how hard the winter is; summer grass parches where it is hot and dry. Without the map (or for a
     * biome-wide colour), the biome's own temperature scale.
     */
    private static float[] strengths(Rule r, double x, double z) {
        var c = climate;
        float[] at = c == null || Double.isNaN(x) ? null : c.at(x, z);
        if (at == null) {
            return new float[] {r.scale, r.scale, r.scale, r.scale, 0};
        }
        float[] k = climateK;
        float dormant = smooth((k[0] - at[0]) / Math.max(0.1f, k[0] - k[1]));
        float dead = dormant * (1 - k[2] * at[2]);
        float dry = smooth((at[1] - k[3]) / Math.max(0.1f, k[4] - k[3])) * smooth((k[5] - at[2]) / Math.max(0.01f, k[5] - k[6]));
        return new float[] {dead, 0.4f + 0.6f * dormant, 1, 0.3f + 0.7f * dormant, dry};
    }

    /** A Middle-earth biome's grass colour this season at a place (the mixin on Biome). */
    public static int grass(Biome biome, int colour, double x, double z) {
        Rule r = on ? RULES.get(biome) : null;
        if (r == null || r.grass == null) {
            return colour;
        }
        float[] f = strengths(r, x, z);
        int c = apply(colour, r.grass, f, weightsAt(z));
        Tints dry = summerDry;
        if (dry != null && f[4] > 0) { // drought: straw in high summer and into autumn
            float[] w = weightsAt(z);
            c = mix(c, dry.tint[2], (w[2] + 0.5f * w[3]) * dry.amount[2] * f[4]);
        }
        return c;
    }

    /** A Middle-earth biome's leaf colour this season (biome-wide: vanilla asks with no place). */
    public static int foliage(Biome biome, int colour) {
        Rule r = on ? RULES.get(biome) : null;
        return r == null || r.foliage == null ? colour : apply(colour, r.foliage, strengths(r, Double.NaN, 0), weights);
    }

    private static int mix(int c, int tint, float a) {
        a = Math.clamp(a, 0, 1);
        int r = Math.round((c >> 16 & 255) + ((tint >> 16 & 255) - (c >> 16 & 255)) * a);
        int g = Math.round((c >> 8 & 255) + ((tint >> 8 & 255) - (c >> 8 & 255)) * a);
        int b = Math.round((c & 255) + ((tint & 255) - (c & 255)) * a);
        return (c & 0xFF000000) | r << 16 | g << 8 | b;
    }

    private static int apply(int c, Tints t, float[] f, float[] w) {
        float r = c >> 16 & 255;
        float g = c >> 8 & 255;
        float b = c & 255;
        for (int i = 0; i < 4; i++) {
            float a = Math.min(1, w[i] * t.amount[i] * f[i]);
            if (a > 0) {
                r += ((t.tint[i] >> 16 & 255) - r) * a;
                g += ((t.tint[i] >> 8 & 255) - g) * a;
                b += ((t.tint[i] & 255) - b) * a;
            }
        }
        return (c & 0xFF000000) | Math.round(r) << 16 | Math.round(g) << 8 | Math.round(b);
    }

    /** The leaf kinds of {@code leaves} in the data, each with its own tint resolver (and tint cache). */
    private static final String[] LEAF_KINDS = {"deciduous", "mallorn", "larch", "evergreen"};
    /** Fallen leaves that take the biome's foliage colour (client/LotrClient) instead of a kind's tint. */
    private static final java.util.Set<String> FOLIAGE_FALLEN = java.util.Set.of("fallen_oak_leaves",
            "fallen_dark_oak_leaves", "fallen_acacia_leaves");
    private static final net.minecraft.world.level.ColorResolver[] LEAF_RESOLVERS = new net.minecraft.world.level.ColorResolver[LEAF_KINDS.length];

    static {
        for (int i = 0; i < LEAF_KINDS.length; i++) {
            int k = i;
            LEAF_RESOLVERS[i] = (biome, x, z) -> leafTint(biome, k, x, z);
        }
    }

    /** Mod bus: the leaf kinds' tint resolvers (each gets a tint cache, cleared with the rest at each step). */
    static void resolvers(net.neoforged.neoforge.client.event.RegisterColorHandlersEvent.ColorResolvers event) {
        for (var r : LEAF_RESOLVERS) {
            event.register(r);
        }
    }

    /**
     * Mod bus: LOTR's leaf blocks (their models have the leaves' tint index, their textures their own colours)
     * multiplied by their kind's seasonal tint, from {@code leaves} in the data; evergreens are left alone.
     */
    static void leafColours(net.neoforged.neoforge.client.event.RegisterColorHandlersEvent.Block event) {
        JsonObject leaves = GsonHelper.getAsJsonObject(readFile(), "leaves", new JsonObject());
        JsonObject blocks = GsonHelper.getAsJsonObject(leaves, "blocks", new JsonObject());
        String fallback = GsonHelper.getAsString(leaves, "default", "evergreen");
        java.util.Map<String, java.util.List<net.minecraft.world.level.block.Block>> byKind = new java.util.HashMap<>();
        for (var e : net.minecraft.core.registries.BuiltInRegistries.BLOCK.entrySet()) {
            ResourceLocation id = e.getKey().location();
            String name = id.getPath();
            if (!id.getNamespace().equals(LotrPort.MOD_ID) || !name.endsWith("_leaves") || FOLIAGE_FALLEN.contains(name)) {
                continue;
            }
            String tree = name.startsWith("fallen_") ? name.substring("fallen_".length()) : name; // a tree's own kind
            String kind = blocks.has(tree) ? blocks.get(tree).getAsString() : fallback;
            byKind.computeIfAbsent(kind, k -> new java.util.ArrayList<>()).add(e.getValue());
        }
        int total = 0;
        for (int i = 0; i < LEAF_KINDS.length; i++) {
            var resolver = LEAF_RESOLVERS[i];
            var list = byKind.getOrDefault(LEAF_KINDS[i], java.util.List.of());
            total += list.size();
            event.register((state, level, pos, tint) -> level != null && pos != null
                    ? level.getBlockTint(pos, resolver) : 0xFFFFFF,
                    list.toArray(new net.minecraft.world.level.block.Block[0]));
        }
        LotrPort.LOG.info("[season] {} leaf blocks tinted by season", total);
    }

    /** The data read straight from the mod's own file (colour handlers are registered before resources load). */
    private static JsonObject readFile() {
        try (var in = SeasonLook.class.getResourceAsStream("/assets/lotr_port/season/colours.json")) {
            return in == null ? new JsonObject()
                    : JsonParser.parseReader(new java.io.InputStreamReader(in, java.nio.charset.StandardCharsets.UTF_8))
                            .getAsJsonObject();
        } catch (Exception e) {
            return new JsonObject();
        }
    }

    private static final Map<Biome, int[]> LEAF_TINTS = Collections.synchronizedMap(new IdentityHashMap<>());

    /** The multiplier for a leaf kind in a biome this season (white = unchanged). */
    private static int leafTint(Biome biome, int kind, double x, double z) {
        Rule r = on ? RULES.get(biome) : null;
        if (r == null || r.grass == null) {
            return 0xFFFFFF;
        }
        float[] f = strengths(r, x, z);
        float[] w = weightsAt(z);
        Tints t = leafKinds[kind];
        if (t == null) {
            return 0xFFFFFF;
        }
        float red = 255;
        float g = 255;
        float b = 255;
        for (int i = 0; i < 4; i++) {
            float a = Math.min(1, w[i] * t.amount[i] * (kind == 1 ? Math.max(r.scale, f[i]) : f[i]));
            if (a > 0) {
                red += ((t.tint[i] >> 16 & 255) - red) * a;
                g += ((t.tint[i] >> 8 & 255) - g) * a;
                b += ((t.tint[i] & 255) - b) * a;
            }
        }
        return Math.round(red) << 16 | Math.round(g) << 8 | Math.round(b);
    }

    private static volatile Tints[] leafKinds = new Tints[LEAF_KINDS.length];

    /**
     * Leaves falling from the canopy in autumn where the player is ({@code falling_leaves} in the data), its rate by
     * how far into autumn it is and how cold the biome is; null when none fall.
     */
    public static com.porcupinestudios.lotrport.client.vfx.VfxSpec.Emitter fallingLeaves(ClientLevel level, BlockPos pos) {
        if (!on) {
            return null;
        }
        Rule r = RULES.get(level.getBiome(pos).value());
        if (r == null || r.grass == null || r.scale <= 0) {
            return null;
        }
        float autumn = (float) Seasons.of(dayTime(level)).weights()[3];
        JsonObject f = GsonHelper.getAsJsonObject(data(), "falling_leaves", new JsonObject());
        float rate = GsonHelper.getAsFloat(f, "rate", 10) * autumn * r.scale;
        if (rate < 0.05f) {
            return null;
        }
        JsonArray h = f.has("height") ? f.getAsJsonArray("height") : null;
        JsonArray cs = f.has("colors") ? f.getAsJsonArray("colors") : new JsonArray();
        int[] colors = new int[cs.size()];
        for (int i = 0; i < colors.length; i++) {
            colors[i] = Integer.parseInt(cs.get(i).getAsString().replace("#", ""), 16);
        }
        return new com.porcupinestudios.lotrport.client.vfx.VfxSpec.Emitter("lotr_port:leaf", rate, "canopy",
                GsonHelper.getAsFloat(f, "radius", 20), h == null ? 0 : h.get(0).getAsFloat(),
                h == null ? 0.6f : h.get(1).getAsFloat(), "any", "any", colors, 1);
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
        double[] w = Seasons.of(dayTime(mc.level)).weights();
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
