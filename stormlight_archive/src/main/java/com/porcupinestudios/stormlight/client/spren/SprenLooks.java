package com.porcupinestudios.stormlight.client.spren;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.porcupinestudios.stormlight.StormlightArchive;
import com.porcupinestudios.stormlight.entity.spren.SprenKind;
import java.io.Reader;
import java.util.EnumMap;
import java.util.Map;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;

/**
 * Which kind of spren wears which figure in Roshar, how big and in what colours: the client resource
 * {@code assets/stormlight_archive/spren/figures.json}, reloaded with F3+T. Giving a kind another kind's figure is one
 * word there.
 */
final class SprenLooks implements ResourceManagerReloadListener {
    /** What draws a figure of light. */
    @FunctionalInterface
    interface Figure {
        void draw(Brush to, SprenWisps.Moment moment, SprenWisps.Tint tint);
    }

    /** The drawn figures by name. Not here: {@code pattern}, the flat one, which {@link SprenFigures} lays on the blocks,
     * and {@code rig}, a creature on legs ({@code data/stormlight_archive/rig/<kind>.json}). */
    static final Map<String, Figure> FIGURES = Map.of("wisp", SprenBlocks::wisp, "imp", SprenBlocks::imp, "ink", SprenWisps::ink,
            "bloom", SprenWisps::bloom, "comet", SprenWisps::comet, "ember", SprenWisps::ember,
            "rift", SprenWisps::rift);

    /**
     * How one kind looks.
     *
     * @param height how tall it is drawn, in blocks (across, for the pattern)
     * @param strength how solid the pattern's lines are
     * @param halo how bright the light round it is
     */
    record Look(String figure, double height, SprenWisps.Tint tint, double strength, double halo) {
    }

    private static final Look PLAIN = new Look("wisp", 0.62, new SprenWisps.Tint(0x2E9BE8, 0xC4FAFF, 0x3FB4FF), 0.6, 1);
    private static volatile Map<SprenKind, Look> looks = Map.of();

    static Look of(SprenKind kind) {
        return looks.getOrDefault(kind, PLAIN);
    }

    @Override
    public void onResourceManagerReload(ResourceManager manager) {
        Map<SprenKind, Look> out = new EnumMap<>(SprenKind.class);
        manager.getResource(StormlightArchive.id("spren/figures.json")).ifPresent(file -> {
            try (Reader in = file.openAsReader()) {
                read(JsonParser.parseReader(in).getAsJsonObject(), out);
            } catch (Exception e) {
                StormlightArchive.LOG.error("spren/figures.json", e);
            }
        });
        looks = out;
    }

    static void read(JsonObject file, Map<SprenKind, Look> out) {
        for (SprenKind kind : SprenKind.values()) {
            JsonElement e = file.get(kind.id());
            if (e != null && e.isJsonObject()) {
                JsonObject o = e.getAsJsonObject();
                String figure = o.has("figure") ? o.get("figure").getAsString() : PLAIN.figure;
                if (!figure.equals("pattern") && !figure.equals("rig") && !FIGURES.containsKey(figure)) {
                    StormlightArchive.LOG.error("spren/figures.json: {} has no figure {}", kind.id(), figure);
                    figure = PLAIN.figure;
                }
                out.put(kind, new Look(figure, num(o, "height", PLAIN.height), new SprenWisps.Tint(color(o, "core", PLAIN.tint.core()),
                        color(o, "rim", PLAIN.tint.rim()), color(o, "light", PLAIN.tint.light())), num(o, "strength", 0.6), num(o, "halo", 1)));
            }
        }
    }

    private static double num(JsonObject o, String key, double or) {
        return o.has(key) ? o.get(key).getAsDouble() : or;
    }

    private static int color(JsonObject o, String key, int or) {
        return o.has(key) ? Integer.parseInt(o.get(key).getAsString().replace("#", ""), 16) : or;
    }
}
