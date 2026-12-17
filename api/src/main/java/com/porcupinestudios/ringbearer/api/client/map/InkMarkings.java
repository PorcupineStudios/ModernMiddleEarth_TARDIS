package com.porcupinestudios.ringbearer.api.client.map;

import com.google.gson.JsonObject;
import com.mojang.blaze3d.systems.RenderSystem;
import com.porcupinestudios.ringbearer.api.RingBearerApi;
import com.porcupinestudios.ringbearer.api.map.ink.InkStyle;
import com.mojang.math.Axis;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;

/**
 * The ink markings by id, with the built-ins: {@code pin} (waypoints), {@code cross} (deaths), {@code arrow} (which
 * way something faces), {@code face} (the player's own face, LOTR-style) and {@code dot}. A concept a style names no
 * marking for falls back to {@link #DEFAULTS}.
 */
public final class InkMarkings {
    public static final ResourceLocation PIN = RingBearerApi.id("pin");
    public static final ResourceLocation CROSS = RingBearerApi.id("cross");
    public static final ResourceLocation ARROW = RingBearerApi.id("arrow");
    public static final ResourceLocation FACE = RingBearerApi.id("face");
    public static final ResourceLocation DOT = RingBearerApi.id("dot");

    private static final Map<ResourceLocation, InkMarking> MARKINGS = new HashMap<>();
    /** The marking a concept gets when the style doesn't say. */
    public static final Map<String, ResourceLocation> DEFAULTS = new HashMap<>(Map.of(
            "waypoint", PIN, "death", CROSS, "player", FACE, "place", DOT));

    static {
        register(PIN, InkMarkings::pin);
        register(CROSS, InkMarkings::cross);
        register(ARROW, InkMarkings::arrow);
        register(FACE, InkMarkings::face);
        register(DOT, InkMarkings::dot);
    }

    private InkMarkings() {}

    public static synchronized void register(ResourceLocation id, InkMarking marking) {
        MARKINGS.put(id, marking);
    }

    public static synchronized InkMarking get(ResourceLocation id) {
        InkMarking m = MARKINGS.get(id);
        return m != null ? m : MARKINGS.get(DOT);
    }

    static ResourceLocation idFor(MapContext ctx, String concept) {
        String named = ctx.style().concepts().get(concept);
        ResourceLocation id = named == null ? null : ResourceLocation.tryParse(named);
        if (id == null || !MARKINGS.containsKey(id)) {
            id = DEFAULTS.getOrDefault(concept, DOT);
        }
        return id;
    }

    static InkMarking forConcept(MapContext ctx, String concept) {
        return get(idFor(ctx, concept));
    }

    private static float num(JsonObject o, String key, float fallback) {
        return o.has(key) && o.get(key).isJsonPrimitive() ? o.get(key).getAsFloat() : fallback;
    }

    private static int ink(MapContext ctx, JsonObject o) {
        if (o.has("outline")) {
            return InkStyle.COLOR.parse(com.mojang.serialization.JsonOps.INSTANCE, o.get("outline")).result()
                    .orElse(ctx.style().ink().line());
        }
        return ctx.style().ink().line();
    }

    private static void pin(MapContext ctx, String concept, float x, float y, int color, float rot) {
        JsonObject s = ctx.settings(PIN);
        float size = num(s, "size", 1);
        GuiGraphics g = ctx.graphics();
        g.pose().pushPose();
        g.pose().translate(x, y, 0);
        g.pose().scale(size, size, 1);
        int line = ink(ctx, s);
        g.fill(-1, -9, 2, 0, line);          // stem
        g.fill(-3, -12, 4, -5, line);        // head outline
        g.fill(-2, -11, 3, -6, color | 0xFF000000);
        g.fill(-1, -10, 1, -9, 0x80FFFFFF);  // shine
        g.pose().popPose();
    }

    private static void cross(MapContext ctx, String concept, float x, float y, int color, float rot) {
        JsonObject s = ctx.settings(CROSS);
        float size = num(s, "size", 1);
        GuiGraphics g = ctx.graphics();
        g.pose().pushPose();
        g.pose().translate(x, y, 0);
        g.pose().scale(size, size, 1);
        g.pose().mulPose(Axis.ZP.rotationDegrees(45));
        int line = ink(ctx, s);
        g.fill(-5, -1, 6, 2, line);
        g.fill(-1, -5, 2, 6, line);
        g.pose().popPose();
    }

    private static void arrow(MapContext ctx, String concept, float x, float y, int color, float rot) {
        JsonObject s = ctx.settings(ARROW);
        float size = num(s, "size", 1);
        GuiGraphics g = ctx.graphics();
        g.pose().pushPose();
        g.pose().translate(x, y, 0);
        g.pose().scale(size, size, 1);
        g.pose().mulPose(Axis.ZP.rotationDegrees(rot));
        int line = ink(ctx, s);
        int fill = color | 0xFF000000;
        for (int row = 0; row < 8; row++) {
            int half = row / 2 + 1;
            g.fill(-half - 1, -5 + row, half + 1, -4 + row, line);
        }
        for (int row = 1; row < 7; row++) {
            int half = row / 2;
            g.fill(-half, -5 + row, half + 1, -4 + row, fill);
        }
        g.pose().popPose();
    }

    private static void face(MapContext ctx, String concept, float x, float y, int color, float rot) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) {
            dot(ctx, concept, x, y, color, rot);
            return;
        }
        GuiGraphics g = ctx.graphics();
        ResourceLocation skin = mc.player.getSkin().texture();
        RenderSystem.enableBlend();
        g.pose().pushPose();
        g.pose().translate(x - 4, y - 4, 0);
        g.fill(-1, -1, 9, 9, ink(ctx, ctx.settings(FACE)));
        g.blit(skin, 0, 0, 8, 8, 8, 8, 8, 8, 64, 64);
        g.pose().translate(-0.5f, -0.5f, 0);
        g.pose().scale(9 / 8f, 9 / 8f, 1);
        g.blit(skin, 0, 0, 8, 8, 40, 8, 8, 8, 64, 64);
        g.pose().popPose();
    }

    private static void dot(MapContext ctx, String concept, float x, float y, int color, float rot) {
        JsonObject s = ctx.settings(DOT);
        float size = num(s, "size", 1);
        GuiGraphics g = ctx.graphics();
        g.pose().pushPose();
        g.pose().translate(x, y, 0);
        g.pose().scale(size, size, 1);
        g.fill(-2, -2, 2, 2, ink(ctx, s));
        g.fill(-1, -1, 1, 1, color | 0xFF000000);
        g.pose().popPose();
    }
}
