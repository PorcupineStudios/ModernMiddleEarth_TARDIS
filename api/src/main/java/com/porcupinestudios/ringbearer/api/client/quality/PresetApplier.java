package com.porcupinestudios.ringbearer.api.client.quality;

import com.electronwill.nightconfig.core.UnmodifiableConfig;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.porcupinestudios.ringbearer.api.RingBearerApi;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.OptionInstance;
import net.minecraft.client.Options;
import net.neoforged.fml.ModList;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.fml.config.ModConfigs;
import net.neoforged.neoforge.common.ModConfigSpec;

/**
 * Applies a preset's settings. Each setting names a {@code target}, and each target is an adapter written here (data
 * gives only values, never class or method names, so a resource pack cannot make the game call arbitrary code):
 * <ul>
 * <li>{@code minecraft}: the video options, by their options.txt names.</li>
 * <li>{@code neoforge_config}: any mod's NeoForge config ({@code "mod"}, {@code "type"} client/common/startup), by path
 * or by the path's end when that is unique. Our own mods and Create use it.</li>
 * <li>{@code distanthorizons}: Distant Horizons' own config entries (saved to its file, as its menu does), by their
 * path under {@code Config} ("Client.qualityPresetSetting").</li>
 * <li>{@code sodium}: Sodium's options by field path ("quality.weatherQuality"), saved to sodium-options.json.</li>
 * <li>{@code iris}: {@code "shaders": true/false}; true only turns shaders on when a shader pack is chosen.</li>
 * <li>{@code immersive_portals}: Immersive Portals' config fields ("maxPortalLayer"), saved to its file.</li>
 * </ul>
 * A target whose mod isn't loaded is skipped. Call on the render thread.
 */
public final class PresetApplier {
    /** What applying did: settings changed, mods touched, failures (logged too), and whether a restart is needed. */
    public static final class Report {
        public int applied;
        public final Set<String> mods = new LinkedHashSet<>();
        public final List<String> failures = new ArrayList<>();
        public boolean restart;

        void fail(String what) {
            failures.add(what);
            RingBearerApi.LOG.warn("[quality] {}", what);
        }
    }

    private static final Map<String, String> TARGET_MODS = Map.of(
            "distanthorizons", "distanthorizons",
            "sodium", "sodium",
            "iris", "iris",
            "immersive_portals", "immersive_portals_core");

    private static final Map<String, String> DISPLAY = Map.of(
            "minecraft", "Minecraft",
            "distanthorizons", "Distant Horizons",
            "sodium", "Sodium",
            "iris", "Iris",
            "immersive_portals", "Immersive Portals");

    private PresetApplier() {}

    public static Report apply(QualityPresets.Preset preset) {
        Report report = new Report();
        for (JsonObject setting : preset.settings()) {
            String target = setting.has("target") ? setting.get("target").getAsString() : "";
            String mod = setting.has("mod") ? setting.get("mod").getAsString() : TARGET_MODS.get(target);
            if (mod != null && !ModList.get().isLoaded(mod)) {
                continue;
            }
            JsonObject values = setting.has("values") ? setting.getAsJsonObject("values") : new JsonObject();
            int before = report.applied;
            try {
                switch (target) {
                    case "minecraft" -> minecraft(values, report);
                    case "neoforge_config" -> neoforgeConfig(mod, setting, values, report);
                    case "distanthorizons" -> distantHorizons(values, report);
                    case "sodium" -> sodium(values, report);
                    case "iris" -> iris(values, report);
                    case "immersive_portals" -> immersivePortals(values, report);
                    default -> report.fail("unknown target '" + target + "' in preset " + preset.id());
                }
            } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
                report.fail(target + (mod == null ? "" : " (" + mod + ")") + ": " + e);
            }
            if (report.applied > before) {
                report.mods.add(DISPLAY.getOrDefault(target, modName(mod)));
            }
        }
        RingBearerApi.LOG.info("[quality] applied preset {}: {} settings in {}{}", preset.id(), report.applied,
                report.mods, report.restart ? " (some after a restart)" : "");
        return report;
    }

    private static String modName(String mod) {
        if (mod == null) {
            return "?";
        }
        return ModList.get().getModContainerById(mod).map(c -> c.getModInfo().getDisplayName()).orElse(mod);
    }

    // ---- minecraft ----

    private static OptionInstance<?> vanilla(Options o, String key) {
        return switch (key) {
            case "renderDistance" -> o.renderDistance();
            case "simulationDistance" -> o.simulationDistance();
            case "graphicsMode" -> o.graphicsMode();
            case "renderClouds" -> o.cloudStatus();
            case "particles" -> o.particles();
            case "entityShadows" -> o.entityShadows();
            case "mipmapLevels" -> o.mipmapLevels();
            case "biomeBlendRadius" -> o.biomeBlendRadius();
            case "ao" -> o.ambientOcclusion();
            case "entityDistanceScaling" -> o.entityDistanceScaling();
            case "maxFps" -> o.framerateLimit();
            case "enableVsync" -> o.enableVsync();
            case "prioritizeChunkUpdates" -> o.prioritizeChunkUpdates();
            default -> null;
        };
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static void minecraft(JsonObject values, Report report) {
        Minecraft mc = Minecraft.getInstance();
        Options o = mc.options;
        int mipmaps = o.mipmapLevels().get();
        boolean world = false;
        for (Map.Entry<String, JsonElement> e : values.entrySet()) {
            OptionInstance opt = vanilla(o, e.getKey());
            if (opt == null) {
                report.fail("minecraft: unknown option " + e.getKey());
                continue;
            }
            Object current = opt.get();
            Object value = convert(e.getValue(), current.getClass(), current);
            Optional<?> valid = opt.values().validateValue(value);
            if (valid.isEmpty()) {
                report.fail("minecraft: " + e.getKey() + " can't be " + e.getValue() + " here");
                continue;
            }
            if (!valid.get().equals(current)) {
                opt.set(valid.get());
                world |= !e.getKey().equals("maxFps") && !e.getKey().equals("enableVsync");
            }
            report.applied++;
        }
        o.save();
        if (o.mipmapLevels().get() != mipmaps) {
            mc.updateMaxMipLevel(o.mipmapLevels().get());
            mc.delayTextureReload();
        }
        if (world && mc.level != null) {
            mc.levelRenderer.allChanged();
        }
    }

    // ---- NeoForge configs ----

    private static void neoforgeConfig(String mod, JsonObject setting, JsonObject values, Report report) {
        if (mod == null) {
            report.fail("neoforge_config without a mod");
            return;
        }
        String type = setting.has("type") ? setting.get("type").getAsString().toUpperCase(Locale.ROOT) : "CLIENT";
        ModConfigSpec spec = null;
        for (ModConfig c : ModConfigs.getModConfigs(mod)) {
            if (c.getType().name().equals(type) && c.getSpec() instanceof ModConfigSpec s && c.getLoadedConfig() != null
                    && (!setting.has("file") || c.getFileName().endsWith(setting.get("file").getAsString()))) {
                spec = s;
                break;
            }
        }
        if (spec == null) {
            report.fail(mod + ": no loaded " + type.toLowerCase(Locale.ROOT) + " config");
            return;
        }
        Map<String, ModConfigSpec.ConfigValue<?>> all = new LinkedHashMap<>();
        collect(spec.getValues(), "", all);
        boolean changed = false;
        for (Map.Entry<String, JsonElement> e : values.entrySet()) {
            ModConfigSpec.ConfigValue<?> cv = find(all, e.getKey());
            if (cv == null) {
                report.fail(mod + ": no config value " + e.getKey() + " (or more than one ends so)");
                continue;
            }
            if (setConfigValue(cv, e.getValue(), report, mod + " " + e.getKey())) {
                changed = true;
            }
        }
        if (changed) {
            spec.save();
        }
    }

    private static void collect(UnmodifiableConfig config, String prefix, Map<String, ModConfigSpec.ConfigValue<?>> out) {
        for (Map.Entry<String, Object> e : config.valueMap().entrySet()) {
            String path = prefix.isEmpty() ? e.getKey() : prefix + "." + e.getKey();
            if (e.getValue() instanceof ModConfigSpec.ConfigValue<?> cv) {
                out.put(path, cv);
            } else if (e.getValue() instanceof UnmodifiableConfig inner) {
                collect(inner, path, out);
            }
        }
    }

    /** The value at {@code key}, else the only one whose path ends with "." + key. */
    static <T> T find(Map<String, T> all, String key) {
        T exact = all.get(key);
        if (exact != null) {
            return exact;
        }
        T found = null;
        for (Map.Entry<String, T> e : all.entrySet()) {
            if (e.getKey().endsWith("." + key)) {
                if (found != null) {
                    return null;
                }
                found = e.getValue();
            }
        }
        return found;
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static boolean setConfigValue(ModConfigSpec.ConfigValue cv, JsonElement json, Report report, String what) {
        Object current = cv.get();
        Object value = convert(json, current.getClass(), current);
        ModConfigSpec.ValueSpec vs = cv.getSpec();
        if (!vs.test(value)) {
            report.fail(what + ": " + json + " is out of range");
            return false;
        }
        report.applied++;
        if (value.equals(current)) {
            return false;
        }
        cv.set(value);
        if (vs.restartType() != ModConfigSpec.RestartType.NONE) {
            report.restart = true;
        }
        return true;
    }

    // ---- Distant Horizons ----

    private static final String DH_CONFIG = "com.seibel.distanthorizons.core.config.Config";

    private static void distantHorizons(JsonObject values, Report report) throws ReflectiveOperationException {
        for (Map.Entry<String, JsonElement> e : values.entrySet()) {
            String[] parts = e.getKey().split("\\.");
            if (parts.length < 2) {
                report.fail("distanthorizons: bad path " + e.getKey());
                continue;
            }
            StringBuilder cls = new StringBuilder(DH_CONFIG);
            for (int i = 0; i < parts.length - 1; i++) {
                cls.append('$').append(parts[i]);
            }
            Field f;
            try {
                f = Class.forName(cls.toString()).getField(parts[parts.length - 1]);
            } catch (ClassNotFoundException | NoSuchFieldException ex) {
                report.fail("distanthorizons: no setting " + e.getKey());
                continue;
            }
            Object entry = f.get(null);
            Method get = entry.getClass().getMethod("get");
            Method set = entry.getClass().getMethod("set", Object.class);
            Object current = get.invoke(entry);
            Object value = convert(e.getValue(), current.getClass(), current);
            if (!value.equals(current)) {
                set.invoke(entry, value); // ConfigEntry.set saves the file and runs DH's listeners (its presets too)
            }
            report.applied++;
        }
    }

    // ---- Sodium, Immersive Portals: public option fields ----

    private static void sodium(JsonObject values, Report report) throws ReflectiveOperationException {
        Object options = Class.forName("net.caffeinemc.mods.sodium.client.SodiumClientMod").getMethod("options")
                .invoke(null);
        if (setFields(options, values, report, "sodium")) {
            Class<?> cls = Class.forName("net.caffeinemc.mods.sodium.client.gui.SodiumGameOptions");
            cls.getMethod("writeToDisk", cls).invoke(null, options);
            Minecraft mc = Minecraft.getInstance();
            if (mc.level != null) {
                mc.levelRenderer.allChanged();
            }
        }
    }

    private static void immersivePortals(JsonObject values, Report report) throws ReflectiveOperationException {
        Class<?> cls = Class.forName("qouteall.imm_ptl.core.platform_specific.IPConfig");
        Object config = cls.getMethod("getConfig").invoke(null);
        if (setFields(config, values, report, "immersive_portals")) {
            cls.getMethod("saveConfigFile").invoke(config);
            cls.getMethod("onConfigChanged").invoke(config);
        }
    }

    /** Sets public fields by dotted path from {@code root}; true if any changed. */
    private static boolean setFields(Object root, JsonObject values, Report report, String what)
            throws IllegalAccessException {
        boolean changed = false;
        for (Map.Entry<String, JsonElement> e : values.entrySet()) {
            Object owner = root;
            Field field = null;
            try {
                String[] parts = e.getKey().split("\\.");
                for (int i = 0; i < parts.length; i++) {
                    field = owner.getClass().getField(parts[i]);
                    if (i < parts.length - 1) {
                        owner = field.get(owner);
                    }
                }
            } catch (NoSuchFieldException ex) {
                report.fail(what + ": no option " + e.getKey());
                continue;
            }
            Object current = field.get(owner);
            Object value = convert(e.getValue(), field.getType(), current);
            if (!value.equals(current)) {
                field.set(owner, value);
                changed = true;
            }
            report.applied++;
        }
        return changed;
    }

    // ---- Iris ----

    private static void iris(JsonObject values, Report report) throws ReflectiveOperationException {
        if (!values.has("shaders")) {
            return;
        }
        boolean on = values.get("shaders").getAsBoolean();
        if (on) {
            Object config = Class.forName("net.irisshaders.iris.Iris").getMethod("getIrisConfig").invoke(null);
            Optional<?> pack = (Optional<?>) config.getClass().getMethod("getShaderPackName").invoke(config);
            if (pack.isEmpty()) {
                return; // no shader pack chosen: leave shaders as they are
            }
        }
        Object api = Class.forName("net.irisshaders.iris.api.v0.IrisApi").getMethod("getInstance").invoke(null);
        Object config = api.getClass().getMethod("getConfig").invoke(api);
        Method areOn = config.getClass().getMethod("areShadersEnabled");
        if ((boolean) areOn.invoke(config) != on) {
            config.getClass().getMethod("setShadersEnabledAndApply", boolean.class).invoke(config, on);
        }
        report.applied++;
    }

    // ---- values ----

    /** A JSON value as {@code type} (primitives, their boxes, String, enums by name in any case). */
    @SuppressWarnings({"unchecked", "rawtypes"})
    static Object convert(JsonElement json, Class<?> type, Object current) {
        if (current instanceof Enum<?> en) {
            type = en.getDeclaringClass();
        }
        if (type == boolean.class || type == Boolean.class) {
            return json.getAsBoolean();
        }
        if (type == int.class || type == Integer.class) {
            return json.getAsInt();
        }
        if (type == long.class || type == Long.class) {
            return json.getAsLong();
        }
        if (type == double.class || type == Double.class) {
            return json.getAsDouble();
        }
        if (type == float.class || type == Float.class) {
            return json.getAsFloat();
        }
        if (type == String.class) {
            return json.getAsString();
        }
        if (type.isEnum()) {
            String name = json.getAsString();
            for (Object c : type.getEnumConstants()) {
                if (((Enum) c).name().equalsIgnoreCase(name)) {
                    return c;
                }
            }
            throw new IllegalArgumentException(name + " is not one of " + java.util.Arrays.toString(type.getEnumConstants()));
        }
        throw new IllegalArgumentException("can't set a " + type.getSimpleName());
    }
}
