package com.porcupinestudios.lotrport.survival;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.porcupinestudios.lotrport.LotrConfig;
import com.porcupinestudios.lotrport.LotrPort;
import com.porcupinestudios.lotrport.season.Seasons;
import com.porcupinestudios.ringbearer.api.exposure.Exposure;
import com.porcupinestudios.ringbearer.api.exposure.Rooms;
import com.porcupinestudios.ringbearer.api.weather.LocalWeather;
import com.porcupinestudios.ringbearer.api.weather.Weathers;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Supplier;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.minecraft.util.GsonHelper;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.levelgen.Heightmap;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.AddReloadListenerEvent;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

/**
 * Body temperature (lotr/docs/temperature.md), after the survival mods (Cold Sweat, Tough As Nails) but driven by the
 * weather model. Each second a player's <b>felt</b> temperature is worked out: the model's air temperature where they
 * stand (outside Middle-earth the biome's), warmed by full sun, pulled toward a mild constant under a roof and in
 * caves, chilled by the wind (the wind chill index, by how exposed they are: {@link Exposure#wind}), by wet clothes and
 * by water, and warmed by heat sources near them (campfires, lit furnaces and forges, hearths, lava). Outside the
 * comfort band, which armour's insulation widens (fur for the cold, robes for the heat), the body's core temperature
 * drifts; inside it, it recovers, faster by a fire. Then: shivering, hypothermia (slow, weak), freezing; or heat
 * exhaustion, heat stroke, collapse. Deep snow slows walking. All numbers in {@code data/<ns>/temperature/}; common
 * config {@code survival.temperature}.
 */
public final class BodyTemperature {
    /** What a player carries: their core temperature (C) and how wet they are (0-1). */
    public record Body(float core, float wet, float warm, int warmSeconds, float loss, int lossSeconds) {
        public static final Body NORMAL = new Body(37, 0, 0, 0, 1, 0);
        public static final Codec<Body> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.FLOAT.fieldOf("core").forGetter(Body::core),
                Codec.FLOAT.optionalFieldOf("wet", 0f).forGetter(Body::wet),
                Codec.FLOAT.optionalFieldOf("warm", 0f).forGetter(Body::warm),
                Codec.INT.optionalFieldOf("warm_seconds", 0).forGetter(Body::warmSeconds),
                Codec.FLOAT.optionalFieldOf("loss", 1f).forGetter(Body::loss),
                Codec.INT.optionalFieldOf("loss_seconds", 0).forGetter(Body::lossSeconds)).apply(i, Body::new));

        public Body(float core, float wet) {
            this(core, wet, 0, 0, 1, 0);
        }
    }

    /** Sent each second: the core, the felt temperature, wetness, and the comfort band's edges (for the HUD). */
    public record Sync(float core, float felt, float wet, float low, float high) implements CustomPacketPayload {
        public static final Type<Sync> TYPE = new Type<>(LotrPort.id("body_temperature"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Sync> CODEC = StreamCodec.of(
                (buf, p) -> {
                    buf.writeFloat(p.core);
                    buf.writeFloat(p.felt);
                    buf.writeFloat(p.wet);
                    buf.writeFloat(p.low);
                    buf.writeFloat(p.high);
                },
                buf -> new Sync(buf.readFloat(), buf.readFloat(), buf.readFloat(), buf.readFloat(), buf.readFloat()));

        @Override
        public Type<Sync> type() {
            return TYPE;
        }
    }

    public static Consumer<Sync> clientHandler = p -> { };

    private static final DeferredRegister<AttachmentType<?>> ATTACHMENTS =
            DeferredRegister.create(NeoForgeRegistries.ATTACHMENT_TYPES, LotrPort.MOD_ID);
    public static final Supplier<AttachmentType<Body>> BODY = ATTACHMENTS.register("body_temperature",
            () -> AttachmentType.builder(() -> Body.NORMAL).serialize(Body.CODEC).build());

    private static JsonObject settings = new JsonObject();
    private static JsonObject insulation = new JsonObject();
    private static JsonObject heat = new JsonObject();
    private static Map<Block, JsonObject> heatBlocks = Map.of();
    private static JsonObject consumables = new JsonObject();
    private static double maxRadius = 6;

    private BodyTemperature() {}

    public static void register(IEventBus modBus) {
        ATTACHMENTS.register(modBus);
        modBus.addListener((RegisterPayloadHandlersEvent e) -> e.registrar("1").playToClient(Sync.TYPE, Sync.CODEC,
                (p, ctx) -> ctx.enqueueWork(() -> clientHandler.accept(p))));
        NeoForge.EVENT_BUS.addListener((AddReloadListenerEvent e) -> e.addListener(new Loader()));
        NeoForge.EVENT_BUS.addListener(BodyTemperature::tick);
        // fires warm the room they are in (the API's rooms ask the heat sources here)
        Rooms.heatPower = st -> {
            JsonObject e = heatOf(st);
            return e == null ? 0 : GsonHelper.getAsDouble(e, "heat", 0) * GsonHelper.getAsDouble(e, "radius", 3);
        };
        NeoForge.EVENT_BUS.addListener(BodyTemperature::commands);
        NeoForge.EVENT_BUS.addListener(BodyTemperature::consumed);
        Avalanches.register();
    }

    static double num(String key, double def) {
        return GsonHelper.getAsDouble(settings, key, def);
    }

    static double level(String key, double def) {
        return GsonHelper.getAsDouble(GsonHelper.getAsJsonObject(settings, "levels", new JsonObject()), key, def);
    }

    /**
     * {cold, heat, rain}: insulation points of what a player wears and what their race bears ({@code races}), and the
     * share of the rain their gear keeps off (0-1).
     */
    public static double[] insulation(ServerPlayer p) {
        double cold = 0;
        double hot = 0;
        double rain = 0;
        var race = com.porcupinestudios.ringbearer.api.race.Races.of(p);
        JsonObject races = GsonHelper.getAsJsonObject(insulation, "races", new JsonObject());
        if (race.isPresent() && races.has(race.get().getPath())) {
            JsonObject r = races.getAsJsonObject(race.get().getPath());
            cold += GsonHelper.getAsDouble(r, "cold", 0);
            hot += GsonHelper.getAsDouble(r, "heat", 0);
        }
        JsonObject pieces = GsonHelper.getAsJsonObject(insulation, "pieces", new JsonObject());
        JsonObject sets = GsonHelper.getAsJsonObject(insulation, "sets", new JsonObject());
        JsonObject items = GsonHelper.getAsJsonObject(insulation, "items", new JsonObject());
        JsonObject def = GsonHelper.getAsJsonObject(insulation, "default", new JsonObject());
        String[] names = {"helmet", "chestplate", "leggings", "boots"};
        EquipmentSlot[] slots = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
        for (int i = 0; i < 4; i++) {
            ItemStack stack = p.getItemBySlot(slots[i]);
            if (stack.isEmpty()) {
                continue;
            }
            ResourceLocation id = BuiltInRegistries.ITEM.getKey(stack.getItem());
            double share = GsonHelper.getAsDouble(pieces, names[i], 0.25);
            JsonObject entry = null;
            double k = 1;
            if (items.has(id.toString())) {
                entry = items.getAsJsonObject(id.toString());
            } else if (id.getNamespace().equals(LotrPort.MOD_ID)) {
                String best = setOf(id.getPath());
                if (best != null) {
                    entry = sets.getAsJsonObject(best);
                    k = share;
                }
            }
            if (entry == null) {
                entry = def;
                k = share;
            }
            cold += GsonHelper.getAsDouble(entry, "cold", 0) * k;
            hot += GsonHelper.getAsDouble(entry, "heat", 0) * k;
            // rain is given for a full set (or for an item as if a full set of it), shared out by piece
            rain += GsonHelper.getAsDouble(entry, "rain", 0) * (k == 1 ? share : k);
        }
        return new double[] {cold, hot, Math.clamp(rain, 0, 1)};
    }

    /** Whether an item has insulation of its own: listed by id, or in a set. */
    public static boolean rated(ResourceLocation id) {
        return GsonHelper.getAsJsonObject(insulation, "items", new JsonObject()).has(id.toString())
                || setOf(id.getPath()) != null;
    }

    /** The insulation set an item path belongs to: the longest set name it starts with (fur_hat, harad_robe_shoes), or null. */
    public static String setOf(String path) {
        String best = null;
        for (String set : GsonHelper.getAsJsonObject(insulation, "sets", new JsonObject()).keySet()) {
            if ((path.startsWith(set + "_") || path.equals(set)) && (best == null || set.length() > best.length())) {
                best = set;
            }
        }
        return best;
    }

    /** The heat source entry for a block state (none when it isn't one, or is unlit). */
    static JsonObject heatOf(BlockState st) {
        JsonObject e = heatBlocks.get(st.getBlock());
        if (e == null || GsonHelper.getAsBoolean(e, "lit", false) && st.hasProperty(BlockStateProperties.LIT)
                && !st.getValue(BlockStateProperties.LIT)) {
            return null;
        }
        return e;
    }

    /** The heat near a place from heat sources (C, capped at {@code max_heat}). */
    public static double heatNear(ServerLevel level, BlockPos at) {
        double sum = 0;
        int r = (int) Math.ceil(maxRadius);
        for (BlockPos p : BlockPos.betweenClosed(at.offset(-r, -r, -r), at.offset(r, r, r))) {
            BlockState st = level.getBlockState(p);
            JsonObject e = heatBlocks.get(st.getBlock());
            if (e == null) {
                continue;
            }
            if (GsonHelper.getAsBoolean(e, "lit", false) && st.hasProperty(BlockStateProperties.LIT)
                    && !st.getValue(BlockStateProperties.LIT)) {
                continue;
            }
            double radius = GsonHelper.getAsDouble(e, "radius", 3);
            double d = Math.sqrt(p.distSqr(at));
            if (d < radius) {
                sum += GsonHelper.getAsDouble(e, "heat", 0) * (1 - d / radius);
            }
        }
        double cap = GsonHelper.getAsDouble(heat, "max_heat", 30);
        return Math.clamp(sum, -cap, cap);
    }

    /** Mount Doom's heat: {@code volcano_heat} C at the mountain, falling to 0 at {@code volcano_radius} blocks. */
    static double volcanoHeat(ServerLevel level, double x, double z) {
        var sim = Weathers.sim(level);
        if (sim == null) {
            return 0;
        }
        double radius = num("volcano_radius", 2500);
        double best = 0;
        for (double[] v : sim.t.volcanoes) {
            double d = Math.hypot(x - v[0], z - v[1]);
            best = Math.max(best, 1 - d / radius);
        }
        return num("volcano_heat", 25) * best;
    }

    /**
     * Whether the land here is one of the danger zones ({@code danger_zones}: biome ids or prefix*): there the weather
     * can harm and kill; everywhere else it only costs comfort (hunger, a little health), so warm or cool gear is what
     * opens the zones up (Nora, 2026-12-02).
     */
    public static boolean dangerous(ServerLevel level, BlockPos at) {
        var key = level.getBiome(at).unwrapKey();
        if (key.isEmpty()) {
            return false;
        }
        String name = key.get().location().getPath();
        for (JsonElement e : GsonHelper.getAsJsonArray(settings, "danger_zones", new com.google.gson.JsonArray())) {
            String z = e.getAsString();
            if (z.endsWith("*") ? name.startsWith(z.substring(0, z.length() - 1)) : name.equals(z)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Whether an extreme winter makes the cold deadly here: in the heart of one ({@code extreme_active} of its full
     * cold or more) wherever the air is under {@code extreme_danger_below}, danger zone or not.
     */
    public static boolean extremeCold(ServerLevel level, double air) {
        var sim = Weathers.sim(level);
        if (sim == null || Double.isNaN(air) || air >= num("extreme_danger_below", -12)) {
            return false;
        }
        var ws = com.porcupinestudios.lotrport.weather.MiddleEarthWeather.settings();
        long now = level.getDayTime();
        return com.porcupinestudios.ringbearer.api.weather.WeatherSim.winterKind(sim.seed(), now, ws) == 3
                && -com.porcupinestudios.ringbearer.api.weather.WeatherSim.hardWinter(sim.seed(), now, ws)
                        >= num("extreme_active", 0.25) * ws.extremeWinterCold;
    }

    /** Once a winter, as a Fell or extreme winter sets in, the player is told (saved on the player). */
    static void tellOfWinter(ServerPlayer p) {
        var sim = Weathers.sim(p.serverLevel());
        if (sim == null) {
            return;
        }
        var ws = com.porcupinestudios.lotrport.weather.MiddleEarthWeather.settings();
        long now = p.serverLevel().getDayTime();
        int kind = com.porcupinestudios.ringbearer.api.weather.WeatherSim.winterKind(sim.seed(), now, ws);
        double cold = -com.porcupinestudios.ringbearer.api.weather.WeatherSim.hardWinter(sim.seed(), now, ws);
        if (kind < 2 || cold < 2) {
            return;
        }
        long w = Math.round(com.porcupinestudios.ringbearer.api.weather.WeatherSim.years(now, ws));
        var tag = p.getPersistentData();
        String key = LotrPort.MOD_ID + ".winter_told";
        if (tag.getLong(key) == w + 1) {
            return;
        }
        tag.putLong(key, w + 1);
        p.sendSystemMessage(kind == 3
                ? Component.translatableWithFallback("lotr_port.winter.extreme",
                        "A winter such as the old tales tell of comes down out of the North. Out in the bitter cold it can kill: find a hearth, wear furs.")
                        .withStyle(net.minecraft.ChatFormatting.AQUA)
                : Component.translatableWithFallback("lotr_port.winter.fell",
                        "A Fell Winter is coming: the rivers will freeze and the snow lie long.")
                        .withStyle(net.minecraft.ChatFormatting.GRAY));
    }

    /** The wind chill index (C) for air at {@code t} C and wind {@code ms} m/s (Environment Canada / NWS, 2001). */
    public static double windChill(double t, double ms) {
        double kmh = ms * 3.6;
        if (t > 10 || kmh < 4.8) {
            return t;
        }
        double v = Math.pow(kmh, 0.16);
        return 13.12 + 0.6215 * t - 11.37 * v + 0.3965 * t * v;
    }

    /** What a player feels and why: {felt, air, wind chill drop, heat sources, wetness drop, exposure, wind m/s}. */
    public static double[] felt(ServerPlayer p, float wet) {
        ServerLevel level = p.serverLevel();
        BlockPos at = p.blockPosition();
        double air = Seasons.temperature(level, at);
        double windU = 0;
        double windV = 0;
        LocalWeather w = null;
        if (Double.isNaN(air)) { // outside Middle-earth: the biome's temperature and a day/night swing
            air = num("outside_scale", 22) * level.getBiome(at).value().getBaseTemperature() + num("outside_offset", -3)
                    + 4 * Math.cos(level.getTimeOfDay(1) * Math.PI * 2);
        } else {
            w = Weathers.at(level, p.getX(), p.getY(), p.getZ());
            windU = w.windU();
            windV = w.windV();
        }
        boolean sky = level.canSeeSky(at.above());
        double t = air;
        if (sky && level.isDay()) {
            double cloud = w == null ? (level.isRaining() ? 1 : 0) : w.cloud();
            t += num("sun", 4) * (1 - cloud);
        }
        // a room keeps the weather out by its walls and its leaks (the API's exposure/Rooms); deep in the earth it is the cave's
        Rooms.Room room = Rooms.of(p);
        double pull = Rooms.pull(room);
        if (room.open() && !sky) { // under a roof but open to the air (a porch, an overhang)
            pull = Rooms.num("open_roof_pull", 0.25);
        }
        t += (num("shelter_temp", 14) - t) * pull;
        // underground the earth insulates, however large the cave (Moria): the air is the deep's, the wind is gone
        double under = Rooms.underground(level, at.above());
        t += (num("cave_temp", 11) - t) * under;
        float exposure = Exposure.wind(level, p, windU, windV, (int) num("wind_exposure_rays", 3),
                num("wind_exposure_length", 6));
        double wind = Math.hypot(windU, windV) * exposure * (1 - Math.max(room.shelter(), under));
        double chilled = windChill(t, wind);
        double chill = t - chilled;
        t = chilled;
        double wetDrop = t < 20 ? wet * num("wet_chill", 7) : 0;
        t -= wetDrop;
        if (p.isInWater()) { // water draws heat away far faster than air
            double water = Math.max(1, air);
            t = water - (20 - Math.min(20, water)) * (num("water_chill", 2.5) - 1);
        }
        // a fire warms those near it, and a room's fires warm all of it
        double hs = Math.max(heatNear(level, at), Rooms.heat(room)) + volcanoHeat(level, p.getX(), p.getZ());
        t += hs;
        return new double[] {t, air, chill, hs, wetDrop, exposure, Math.hypot(windU, windV)};
    }

    private static void tick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer p) || p.tickCount % 20 != 0 || !LotrConfig.TEMPERATURE.get()) {
            return;
        }
        Body b = p.getData(BODY);
        if (p.isCreative() || p.isSpectator()) {
            if (b.core() != 37 || b.wet() != 0) {
                p.setData(BODY, Body.NORMAL);
                var attr = p.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH);
                if (attr != null) {
                    attr.removeModifier(HEALTH);
                }
            }
            return;
        }
        // wetness: rain on an exposed player, water; drying by heat and sun
        float wet = b.wet();
        ServerLevel level = p.serverLevel();
        double[] ins = insulation(p);
        if (p.isInWater()) {
            wet = 1;
        } else if (level.isRainingAt(p.blockPosition().above())) {
            wet = Math.min(1, wet + 0.04f * (float) (1 - ins[2])); // cloaks and oiled leather keep some rain off
        } else {
            float dry = (float) (1 / num("wet_dry_seconds", 900));
            wet = Math.max(0, wet - dry);
        }
        double[] f = felt(p, wet);
        // what was eaten or drunk: a hot stew or miruvor warms for a while, a cold drink cools, ale feels warm
        float warm = b.warmSeconds() > 0 ? b.warm() : 0;
        float loss = b.lossSeconds() > 0 ? b.loss() : 1;
        double felt = f[0] + warm;
        if (f[3] > 4) {
            wet = Math.max(0, wet - 0.01f); // drying by the fire
        }
        double per = num("insulation_degrees", 2.5);
        double low = num("comfort_low", 12) - ins[0] * per;
        double high = num("comfort_high", 26) + ins[1] * per;
        double core = b.core();
        if (felt < low) {
            core += (felt - low) * num("cold_rate", 0.0006) * loss;
        } else if (felt > high) {
            core += (felt - high) * num("heat_rate", 0.0004);
        } else {
            double rate = f[3] > 4 ? num("fire_recover_rate", 0.03) : num("recover_rate", 0.012);
            core += Math.clamp(37 - core, -rate, rate);
        }
        boolean danger = dangerous(level, p.blockPosition()) || extremeCold(level, f[1]);
        if (p.tickCount % 600 == 0) {
            tellOfWinter(p);
        }
        if (!danger) { // outside the danger zones the weather is felt, not deadly
            core = Math.clamp(core, num("safe_min", 35.0), num("safe_max", 38.5));
        }
        core = Math.clamp(core, num("body_min", 28), num("body_max", 43));
        p.setData(BODY, new Body((float) core, wet, b.warm(), Math.max(0, b.warmSeconds() - 1), b.loss(),
                Math.max(0, b.lossSeconds() - 1)));
        effects(p, core, danger);
        deepSnow(p);
        PacketDistributor.sendToPlayer(p, new Sync((float) core, (float) felt, wet, (float) low, (float) high));
    }

    /** Eating or drinking something listed in {@code consumables.json}. */
    private static void consumed(net.neoforged.neoforge.event.entity.living.LivingEntityUseItemEvent.Finish event) {
        if (event.getEntity() instanceof ServerPlayer p && LotrConfig.TEMPERATURE.get()) {
            consume(p, BuiltInRegistries.ITEM.getKey(event.getItem().getItem()));
        }
    }

    /** Applies what a consumable does to body temperature; false when it does nothing. */
    public static boolean consume(ServerPlayer p, ResourceLocation item) {
        JsonObject items = GsonHelper.getAsJsonObject(consumables, "items", new JsonObject());
        if (!items.has(item.toString())) {
            return false;
        }
        JsonObject c = items.getAsJsonObject(item.toString());
        Body b = p.getData(BODY);
        int secs = GsonHelper.getAsInt(c, "seconds", 120);
        float warm = b.warm();
        int warmS = b.warmSeconds();
        if (c.has("warm")) {
            warm = GsonHelper.getAsFloat(c, "warm", 0);
            warmS = secs;
        }
        float loss = b.loss();
        int lossS = b.lossSeconds();
        if (c.has("loss")) {
            loss = GsonHelper.getAsFloat(c, "loss", 1);
            lossS = secs;
        }
        float core = b.core();
        double dc = GsonHelper.getAsDouble(c, "core", 0);
        if (dc != 0) {
            boolean toward = GsonHelper.getAsBoolean(c, "toward_normal", false);
            if (!toward || (dc > 0 ? core < 37 : core > 37)) {
                core = (float) (toward ? (dc > 0 ? Math.min(37, core + dc) : Math.max(37, core + dc)) : core + dc);
            }
        }
        p.setData(BODY, new Body(core, b.wet(), warm, warmS, loss, lossS));
        return true;
    }

    private static void effect(ServerPlayer p, net.minecraft.core.Holder<MobEffect> e, int amp) {
        p.addEffect(new MobEffectInstance(e, 50, amp, true, false, true));
    }

    private static final ResourceLocation HEALTH = LotrPort.id("body_temperature");

    /**
     * What the body's temperature does. Everywhere: shivering burns food, sweating too, and real cold or heat costs
     * maximum health ({@code cold_health}, {@code heat_health}) until you warm or cool. Only in a danger zone: the
     * slowness and weakness of hypothermia and heat stroke, freezing, and damage.
     */
    private static void effects(ServerPlayer p, double core, boolean danger) {
        if (core < level("shiver", 36)) {
            p.causeFoodExhaustion(0.15f); // shivering burns food
        }
        if (core > level("warm", 37.8)) {
            p.causeFoodExhaustion(0.1f); // sweating
        }
        double lost = core < level("chilled", 35.5) ? num("cold_health", 4)
                : core > level("overheated", 38.3) ? num("heat_health", 2) : 0;
        var attr = p.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH);
        if (attr != null) {
            if (lost > 0) {
                attr.addOrUpdateTransientModifier(new net.minecraft.world.entity.ai.attributes.AttributeModifier(HEALTH,
                        -lost, net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.ADD_VALUE));
                if (p.getHealth() > p.getMaxHealth()) {
                    p.setHealth(p.getMaxHealth());
                }
            } else {
                attr.removeModifier(HEALTH);
            }
        }
        if (!danger) {
            return;
        }
        if (core < level("hypothermia", 35)) {
            effect(p, MobEffects.MOVEMENT_SLOWDOWN, core < level("severe_cold", 33) ? 1 : 0);
            effect(p, MobEffects.DIG_SLOWDOWN, 0);
        }
        if (core < level("severe_cold", 33)) {
            effect(p, MobEffects.WEAKNESS, 0);
            // the frost creeps in (vanilla's freezing overlay), then it hurts
            p.setTicksFrozen(Math.min(p.getTicksRequiredToFreeze() + 20,
                    p.getTicksFrozen() + 60 + (int) ((level("severe_cold", 33) - core) * 30)));
        }
        if (core < level("lethal_cold", 31.5)) {
            p.hurt(p.damageSources().freeze(), 1);
        }
        if (core > level("heat_exhaustion", 38.6)) {
            effect(p, MobEffects.WEAKNESS, 0);
            effect(p, MobEffects.HUNGER, 0);
        }
        if (core > level("heat_stroke", 39.5)) {
            effect(p, MobEffects.CONFUSION, 0);
            effect(p, MobEffects.MOVEMENT_SLOWDOWN, 0);
        }
        if (core > level("lethal_heat", 40.6)) {
            p.hurt(p.damageSources().hotFloor(), 1);
        }
    }

    /** Wading through deep snow is slow: layers of snow at the feet (or a full block under them) slow walking. */
    private static void deepSnow(ServerPlayer p) {
        BlockState feet = p.level().getBlockState(p.blockPosition());
        int layers = feet.is(Blocks.SNOW) ? feet.getValue(SnowLayerBlock.LAYERS) : 0;
        BlockState under = p.level().getBlockState(p.blockPosition().below());
        if (under.is(Blocks.SNOW) && under.getValue(SnowLayerBlock.LAYERS) == 8) {
            layers += 4; // standing on a full block of snow: still sinking into it
        }
        int deep = (int) num("deep_snow_layers", 3);
        if (layers >= deep) {
            effect(p, MobEffects.MOVEMENT_SLOWDOWN, layers >= deep + 4 ? 1 : 0);
        }
    }

    private static void commands(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("lotr_temperature").executes(ctx -> {
            ServerPlayer p = ctx.getSource().getPlayerOrException();
            Body b = p.getData(BODY);
            double[] f = felt(p, b.wet());
            double[] ins = insulation(p);
            Rooms.Room r = Rooms.scan(p.serverLevel(), p.blockPosition().above());
            double under = Rooms.underground(p.serverLevel(), p.blockPosition().above());
            ctx.getSource().sendSuccess(() -> Component.literal(under > 0 ? String.format(
                    "underground: %d%% insulated by the earth (the air drawn to %.0f C); ", Math.round(under * 100),
                    num("cave_temp", 11)) : "").append(r.open() ? "outdoors" : String.format(
                    "room: %d blocks of air, %d wall faces (insulation %.1f), %d leaks, %d open to the sky; shelter %d%%,"
                            + " draws the air %d%% of the way to %.0f C, its fires +%.1f C",
                    r.volume(), r.walls(), r.insulation(), r.leaks(), r.sky(), Math.round(r.shelter() * 100),
                    Math.round(Rooms.pull(r) * 100), num("shelter_temp", 14), Rooms.heat(r))), false);
            ctx.getSource().sendSuccess(() -> Component.literal(String.format(
                    "body %.1f C; feels %.1f C (air %.1f, wind chill -%.1f at %.0f m/s, %d%% exposed, wet -%.1f, heat +%.1f);"
                            + " insulation %.1f cold, %.1f heat, keeps off %d%% of the rain; wet %d%%; eaten or drunk %+.1f C"
                            + " for %d s, heat loss x%.1f for %d s",
                    b.core(), f[0], f[1], f[2], f[6], Math.round(f[5] * 100), f[4], f[3], ins[0], ins[1],
                    Math.round(ins[2] * 100), Math.round(b.wet() * 100), b.warm(), b.warmSeconds(), b.loss(),
                    b.lossSeconds())), false);
            return 1;
        }));
    }

    /** The reload listener for {@code data/<ns>/temperature/}. */
    static final class Loader extends SimpleJsonResourceReloadListener {
        Loader() {
            super(new com.google.gson.Gson(), "temperature");
        }

        @Override
        protected void apply(Map<ResourceLocation, JsonElement> files, ResourceManager rm, ProfilerFiller profiler) {
            settings = obj(files, "settings");
            insulation = obj(files, "insulation");
            heat = obj(files, "heat_sources");
            consumables = obj(files, "consumables");
            Map<Block, JsonObject> blocks = new IdentityHashMap<>();
            double radius = 1;
            JsonObject list = GsonHelper.getAsJsonObject(heat, "blocks", new JsonObject());
            Map<String, JsonObject> prefixes = new HashMap<>();
            for (var e : list.entrySet()) {
                JsonObject v = e.getValue().getAsJsonObject();
                radius = Math.max(radius, GsonHelper.getAsDouble(v, "radius", 3));
                if (e.getKey().contains("*")) {
                    prefixes.put(e.getKey(), v);
                } else {
                    Block b = BuiltInRegistries.BLOCK.get(ResourceLocation.parse(e.getKey()));
                    if (b != Blocks.AIR) {
                        blocks.put(b, v);
                    }
                }
            }
            if (!prefixes.isEmpty()) {
                for (var e : BuiltInRegistries.BLOCK.entrySet()) {
                    String id = e.getKey().location().toString();
                    prefixes.forEach((pre, v) -> {
                        if (glob(pre, id)) {
                            blocks.putIfAbsent(e.getValue(), v);
                        }
                    });
                }
            }
            heatBlocks = blocks;
            maxRadius = Math.min(8, radius);
        }

        /** Whether an id matches a pattern with * standing for any run of characters. */
        static boolean glob(String pattern, String id) {
            String[] parts = pattern.split("\\*", -1);
            int at = 0;
            for (int i = 0; i < parts.length; i++) {
                String part = parts[i];
                if (i == 0) {
                    if (!id.startsWith(part)) {
                        return false;
                    }
                    at = part.length();
                } else if (i == parts.length - 1) {
                    return id.length() - part.length() >= at && id.endsWith(part);
                } else {
                    int k = id.indexOf(part, at);
                    if (k < 0) {
                        return false;
                    }
                    at = k + part.length();
                }
            }
            return at == id.length();
        }

        private static JsonObject obj(Map<ResourceLocation, JsonElement> files, String name) {
            JsonElement e = files.get(LotrPort.id(name));
            return e == null ? new JsonObject() : e.getAsJsonObject();
        }
    }
}
