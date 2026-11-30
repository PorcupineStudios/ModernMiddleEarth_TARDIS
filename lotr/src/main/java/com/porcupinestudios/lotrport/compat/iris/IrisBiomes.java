package com.porcupinestudios.lotrport.compat.iris;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import com.porcupinestudios.lotrport.LotrPort;
import it.unimi.dsi.fastutil.objects.Object2IntMap;
import java.io.Reader;
import java.lang.reflect.Method;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.biome.Biome;
import net.neoforged.fml.ModList;

/**
 * Middle-earth's biomes in Iris's biome system (docs/plans/shader-visuals.md, step 3), so shader packs can tell them
 * apart. Iris gives packs two biome uniforms that know vanilla only:
 * <ul>
 * <li>{@code biome}, from {@code BiomeUniforms.getBiomeMap()}, filled from vanilla's biome keys; {@code IrisDefines}
 * turns that map into the {@code BIOME_<PATH>} defines. {@link #register} (called by
 * {@code mixin/iris/IrisBiomeDefinesMixin} right before Iris builds the defines of a pack) adds each of ours from
 * {@value #FIRST}, in name order, so {@code biome == BIOME_RIVENDELL} works in any pack's GLSL and in its
 * {@code shaders.properties} custom uniforms. A biome whose path a vanilla one already has ({@code ocean},
 * {@code river}, {@code taiga}...) is left out: two defines of one name would break the pack.</li>
 * <li>{@code biome_category}, worked out from vanilla tags and cached on each biome. {@link #applyCategories} (on
 * joining a world) sets ours from {@code assets/<ns>/shaders/biome_categories.json} (written by
 * {@code converter/shader_biomes.py}; resource packs may override it).</li>
 * </ul>
 * Iris's internals, not its API: everything by reflection, and any failure turns it off with one warning.
 */
public final class IrisBiomes {
    /** The {@code biome} id of our first biome; vanilla's are well under it. */
    public static final int FIRST = 2000;
    private static final ResourceLocation CATEGORIES = LotrPort.id("shaders/biome_categories.json");
    private static boolean broken;
    private static int registered = -1;

    private IrisBiomes() {}

    /** Adds our biomes to Iris's biome id map (once; later calls only make sure they are still there). */
    @SuppressWarnings("unchecked")
    public static synchronized void register() {
        if (broken) {
            return;
        }
        try {
            Method get = Class.forName("net.irisshaders.iris.uniforms.BiomeUniforms").getMethod("getBiomeMap");
            Object2IntMap<ResourceKey<Biome>> map = (Object2IntMap<ResourceKey<Biome>>) get.invoke(null);
            Set<String> taken = new HashSet<>();
            for (ResourceKey<Biome> k : map.keySet()) {
                if (!k.location().getNamespace().equals(LotrPort.MOD_ID)) {
                    taken.add(k.location().getPath());
                }
            }
            int id = FIRST;
            int added = 0;
            List<String> skipped = new java.util.ArrayList<>();
            for (String path : ourBiomes()) {
                ResourceKey<Biome> key = ResourceKey.create(Registries.BIOME, LotrPort.id(path));
                if (taken.contains(path)) {
                    skipped.add(path);
                    continue;
                }
                if (!map.containsKey(key)) {
                    map.put(key, id);
                    added++;
                }
                id++;
            }
            if (registered < 0) {
                LotrPort.LOG.info("[shaders] {} Middle-earth biomes given Iris biome ids from {} (BIOME_<NAME>); "
                        + "left out, a vanilla biome has the name: {}", added, FIRST, skipped);
            }
            registered = added;
        } catch (ReflectiveOperationException | LinkageError e) {
            broken = true;
            LotrPort.LOG.warn("[shaders] Iris's biome map isn't where it was; shader packs see Middle-earth's biomes "
                    + "as unknown: {}", e.toString());
        } catch (java.io.IOException | RuntimeException e) {
            LotrPort.LOG.warn("[shaders] couldn't give Middle-earth's biomes Iris ids this time: {}", e.toString());
        }
    }

    /**
     * Our biomes' paths, from the mod's own {@code biome_categories.json} (one entry per biome, written by the
     * converter), read through the class loader: Iris loads its first pack before the mod list exists. Sorted, so the
     * ids are the same every run.
     */
    static List<String> ourBiomes() throws java.io.IOException {
        String file = "assets/" + LotrPort.MOD_ID + "/shaders/biome_categories.json";
        java.io.InputStream in = IrisBiomes.class.getClassLoader().getResourceAsStream(file);
        if (in == null) {
            in = IrisBiomes.class.getResourceAsStream("/" + file);
        }
        if (in == null) {
            throw new java.io.FileNotFoundException(file);
        }
        try (Reader r = new java.io.InputStreamReader(in, java.nio.charset.StandardCharsets.UTF_8)) {
            return JsonParser.parseReader(r).getAsJsonObject().getAsJsonObject("categories").keySet().stream()
                    .map(ResourceLocation::parse).filter(id -> id.getNamespace().equals(LotrPort.MOD_ID))
                    .map(ResourceLocation::getPath).sorted().toList();
        }
    }

    /** Sets Iris's cached category on each of our biomes in the joined world, from the resource packs' data. */
    public static void applyCategories(RegistryAccess access) {
        if (broken || !ModList.get().isLoaded("iris")) {
            return;
        }
        try {
            Class<?> cats = Class.forName("net.irisshaders.iris.parsing.BiomeCategories");
            Map<String, String> want = categories();
            var biomes = access.registryOrThrow(Registries.BIOME);
            int set = 0;
            for (var e : want.entrySet()) {
                Biome b = biomes.get(ResourceLocation.parse(e.getKey()));
                if (b == null) {
                    continue;
                }
                int ordinal = ((Enum<?>) cats.getMethod("valueOf", String.class).invoke(null, e.getValue())).ordinal();
                b.getClass().getMethod("setBiomeCategory", int.class).invoke(b, ordinal);
                set++;
            }
            LotrPort.LOG.info("[shaders] Iris biome categories set for {} Middle-earth biomes", set);
        } catch (ReflectiveOperationException | LinkageError | RuntimeException e) {
            broken = true;
            LotrPort.LOG.warn("[shaders] couldn't set Iris's biome categories: {}", e.toString());
        }
    }

    private static Map<String, String> categories() {
        Map<String, String> out = new HashMap<>();
        try {
            for (var resource : Minecraft.getInstance().getResourceManager().getResourceStack(CATEGORIES)) {
                try (Reader reader = resource.openAsReader()) {
                    for (Map.Entry<String, JsonElement> e : JsonParser.parseReader(reader).getAsJsonObject()
                            .getAsJsonObject("categories").entrySet()) {
                        out.put(e.getKey(), e.getValue().getAsString());
                    }
                }
            }
        } catch (Exception e) {
            LotrPort.LOG.warn("[shaders] couldn't read the biome categories: {}", e.toString());
        }
        return out;
    }

    /** For checks: the id Iris gives a biome now, or -1 if Iris (or the map) isn't there. */
    @SuppressWarnings("unchecked")
    public static int idOf(ResourceKey<Biome> key) {
        try {
            Method get = Class.forName("net.irisshaders.iris.uniforms.BiomeUniforms").getMethod("getBiomeMap");
            Object2IntMap<ResourceKey<Biome>> map = (Object2IntMap<ResourceKey<Biome>>) get.invoke(null);
            return map.containsKey(key) ? map.getInt(key) : -1;
        } catch (ReflectiveOperationException | LinkageError e) {
            return -1;
        }
    }
}
