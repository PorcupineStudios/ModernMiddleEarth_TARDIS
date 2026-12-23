package com.porcupinestudios.ringbearer.api.client.race;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.logging.LogUtils;
import com.porcupinestudios.ringbearer.api.RingBearerApi;
import java.io.Reader;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.renderer.texture.TextureManager;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.util.GsonHelper;
import org.lwjgl.opengl.GL11;
import org.slf4j.Logger;

/**
 * Players' own skins converted to their race body ({@link RaceSkinRemap}), one texture per skin and body, made on the
 * render thread the first time it's drawn. What each body builds is
 * {@code assets/<ns>/ringbearer/race_skin/<path>.json} ({@code hair_rows}, {@code feet}, {@code hang}, {@code ear_y},
 * {@code ears}, {@code goblin}, {@code orcish}, {@code beard}); resource reloads drop every texture so
 * changes show. A slim (Alex) skin's arms are widened, a woman's gets the chest box's texture, and a skin drawn at a
 * multiple of 64 (HD skin mods) is sampled down to 64.
 */
public final class RaceSkins {
    private static final Logger LOG = LogUtils.getLogger();
    /** Skin texture + body -> converted texture; empty: can't be converted (not 64x64), use the race skin. */
    private static final Map<String, Optional<ResourceLocation>> CACHE = new HashMap<>();
    private static final Map<ResourceLocation, RaceSkinRemap.Rules> RULES = new HashMap<>();
    private static int next;

    private RaceSkins() {}

    /**
     * The converted texture of {@code skin} for body {@code body}, or empty if it can't be made (yet).
     *
     * @param slim the skin is a slim (Alex) one
     * @param female the player's body is a woman's
     */
    public static Optional<ResourceLocation> get(ResourceLocation skin, ResourceLocation body, boolean slim, boolean female) {
        if (RaceBodies.get(body).filter(RaceBodies.Body::ownSkins).isEmpty()) {
            return Optional.empty(); // a body for its race's own skins only (LOTR's classic 64x32 one)
        }
        String key = skin + "|" + body + "|" + (slim ? "slim" : "wide") + "|" + (female ? "f" : "m");
        Optional<ResourceLocation> done = CACHE.get(key);
        if (done != null) {
            return done;
        }
        TextureManager textures = Minecraft.getInstance().getTextureManager();
        // never getTexture(skin): for a skin still downloading it registers a missing-texture stand-in under the
        // skin's id, which was then cached as "can't convert" (the player stayed on the fallback skin for good)
        AbstractTexture texture = textures.getTexture(skin, null);
        if (texture == null) {
            return Optional.empty(); // not downloaded yet: try again next frame
        }
        NativeImage image = download(texture);
        if (image == null) {
            return Optional.empty(); // not uploaded yet: try again next frame
        }
        Optional<ResourceLocation> made = Optional.empty();
        try (image) {
            int w = image.getWidth();
            if (w == image.getHeight() && w >= RaceSkinRemap.SIZE && w % RaceSkinRemap.SIZE == 0) {
                RaceSkinRemap.Rules base = rules(body);
                RaceSkinRemap.Rules rules = new RaceSkinRemap.Rules(base.hairRows(), base.feet(), base.ears(),
                        base.hang(), base.earY(), base.goblin(), base.orcish(), slim, female, base.beard());
                int[] out = RaceSkinRemap.convert(sample(image), rules);
                NativeImage converted = new NativeImage(RaceSkinRemap.SIZE, RaceSkinRemap.SIZE, false);
                for (int y = 0; y < RaceSkinRemap.SIZE; y++) {
                    for (int x = 0; x < RaceSkinRemap.SIZE; x++) {
                        converted.setPixelRGBA(x, y, out[y * RaceSkinRemap.SIZE + x]);
                    }
                }
                ResourceLocation id = RingBearerApi.id("race_skin/" + body.getNamespace() + "/" + body.getPath() + "/"
                        + next++);
                textures.register(id, new DynamicTexture(converted));
                made = Optional.of(id);
            } else if (image.getWidth() < RaceSkinRemap.SIZE) {
                return Optional.empty(); // a stand-in, not the skin yet: don't remember it
            } else {
                LOG.debug("Skin {} is {}x{}, not converted to a race body", skin, image.getWidth(), image.getHeight());
            }
        }
        CACHE.put(key, made);
        return made;
    }

    /** The image's pixels at 64 x 64 (an HD skin, 128 or more across, sampled every n-th pixel). */
    private static int[] sample(NativeImage image) {
        int[] all = image.getPixelsRGBA();
        int w = image.getWidth();
        if (w == RaceSkinRemap.SIZE) {
            return all;
        }
        int step = w / RaceSkinRemap.SIZE;
        int[] out = new int[RaceSkinRemap.SIZE * RaceSkinRemap.SIZE];
        for (int y = 0; y < RaceSkinRemap.SIZE; y++) {
            for (int x = 0; x < RaceSkinRemap.SIZE; x++) {
                out[y * RaceSkinRemap.SIZE + x] = all[y * step * w + x * step];
            }
        }
        return out;
    }

    /** Reads a texture back from the GPU (downloaded skins keep no copy of their pixels). */
    private static NativeImage download(AbstractTexture texture) {
        RenderSystem.assertOnRenderThread();
        int id = texture.getId();
        if (id <= 0) {
            return null;
        }
        RenderSystem.bindTexture(id);
        int w = GlStateManager._getTexLevelParameter(GL11.GL_TEXTURE_2D, 0, GL11.GL_TEXTURE_WIDTH);
        int h = GlStateManager._getTexLevelParameter(GL11.GL_TEXTURE_2D, 0, GL11.GL_TEXTURE_HEIGHT);
        if (w <= 0 || h <= 0) {
            return null;
        }
        NativeImage image = new NativeImage(w, h, false);
        image.downloadTexture(0, false);
        return image;
    }

    private static RaceSkinRemap.Rules rules(ResourceLocation body) {
        return RULES.computeIfAbsent(body, k -> {
            JsonObject json = new JsonObject();
            ResourceLocation file = k.withPath(p -> "ringbearer/race_skin/" + p + ".json");
            Optional<Resource> res = Minecraft.getInstance().getResourceManager().getResource(file);
            if (res.isPresent()) {
                try (Reader reader = res.get().openAsReader()) {
                    json = JsonParser.parseReader(reader).getAsJsonObject();
                } catch (Exception e) {
                    LOG.warn("Bad race skin rules {}: {}", file, e.toString());
                }
            }
            return new RaceSkinRemap.Rules(GsonHelper.getAsInt(json, "hair_rows", 0),
                    GsonHelper.getAsBoolean(json, "feet", false),
                    GsonHelper.getAsBoolean(json, "ears", false),
                    GsonHelper.getAsBoolean(json, "hang", true), GsonHelper.getAsInt(json, "ear_y", 2),
                    GsonHelper.getAsBoolean(json, "goblin", false), json.has("orcish") ? orcish(json.getAsJsonObject("orcish")) : null, false,
                    false, json.has("beard") ? beard(json.getAsJsonObject("beard")) : null);
        });
    }

    /**
     * The {@code beard} block of a body's rules: {@code mask} (12 rows of 32 characters over the hair box's sides, '#'
     * for beard), {@code colour} ("#rrggbb", used when the skin has no hair colour), {@code female} (women have one).
     */
    private static RaceSkinRemap.Beard beard(JsonObject o) {
        java.util.List<String> rows = new java.util.ArrayList<>();
        GsonHelper.getAsJsonArray(o, "mask").forEach(e -> rows.add(e.getAsString()));
        int colour = colour(o, "colour");
        return RaceSkinRemap.Beard.of(rows, colour != 0 ? colour : 0xFF223A5A, GsonHelper.getAsBoolean(o, "female",
                false));
    }

    /**
     * The {@code orcish} block of a body's rules: {@code skin} [hue, saturation, value], {@code eyes}, {@code tusks},
     * {@code hand} ("#rrggbb", left out = none), {@code grime}, {@code tolerance}, {@code scars}.
     */
    private static RaceSkinRemap.Orcish orcish(JsonObject o) {
        var skin = GsonHelper.getAsJsonArray(o, "skin");
        return new RaceSkinRemap.Orcish(skin.get(0).getAsFloat(), skin.get(1).getAsFloat(), skin.get(2).getAsFloat(),
                colour(o, "eyes"), colour(o, "tusks"), colour(o, "hand"), GsonHelper.getAsFloat(o, "grime", 0.25f),
                GsonHelper.getAsFloat(o, "tolerance", 0.06f), GsonHelper.getAsInt(o, "scars", 2));
    }

    /** "#rrggbb" as an opaque ABGR pixel (NativeImage's order), 0 if absent. */
    private static int colour(JsonObject o, String key) {
        if (!o.has(key)) {
            return 0;
        }
        int rgb = Integer.parseInt(GsonHelper.getAsString(o, key).replace("#", ""), 16);
        return 0xFF000000 | (rgb & 0xFF) << 16 | (rgb & 0xFF00) | (rgb >> 16 & 0xFF);
    }

    /** Drops every converted texture and rule (resource reload). */
    public static void clear() {
        TextureManager textures = Minecraft.getInstance().getTextureManager();
        CACHE.values().forEach(o -> o.ifPresent(textures::release));
        CACHE.clear();
        RULES.clear();
    }
}
