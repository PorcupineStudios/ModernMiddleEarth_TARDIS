package com.porcupinestudios.ringbearer.api.client.map;

import com.google.gson.JsonObject;
import com.porcupinestudios.ringbearer.api.map.MapRules;
import com.porcupinestudios.ringbearer.api.map.ink.InkStyle;
import com.porcupinestudios.ringbearer.api.map.ink.MapView;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;

/**
 * What a layer or marking needs to draw: where to (graphics, the camera), what (the dimension shown, its painted map)
 * and how (the style and its JSON, for marking settings), and what the server allows ({@link MapRules}).
 */
public record MapContext(GuiGraphics graphics, Font font, MapView view, ResourceKey<Level> dimension, MapAtlas atlas,
        ResourceLocation styleId, InkStyle style, JsonObject styleJson, MapRules rules, float partialTick, int mouseX,
        int mouseY) {

    /** Screen x of a block x, on the copy of a wrapping world nearest the middle of the view. */
    public double screenX(double blockX) {
        double p = atlas.period();
        if (p > 0) {
            blockX += p * Math.round((view.centerX - blockX) / p);
        }
        return view.screenX(blockX);
    }

    public double screenY(double blockZ) {
        return view.screenY(blockZ);
    }

    /** The zoom in the painted map's own steps (powers of two of screen pixels per map unit), for labels. */
    public double unitZoom() {
        return view.zoom() + Math.log(atlas.blocksPerUnit()) / Math.log(2);
    }

    /** Draws a concept ({@code "waypoint"}, {@code "death"}, {@code "player"}) with the marking this style gives it. */
    public void mark(String concept, double sx, double sy, int color, float rotation) {
        InkMarkings.forConcept(this, concept).draw(this, concept, (float) sx, (float) sy, color, rotation);
    }

    /** A marking's settings in this style ({@code "markings": {"ringbearer_api:pin": {...}}}), or an empty object. */
    public JsonObject settings(ResourceLocation marking) {
        JsonObject m = styleJson.getAsJsonObject("markings");
        if (m != null && m.get(marking.toString()) instanceof JsonObject o) {
            return o;
        }
        return new JsonObject();
    }

    public boolean onScreen(double sx, double sy, double margin) {
        return sx >= view.left - margin && sx <= view.right + margin && sy >= view.top - margin && sy <= view.bottom + margin;
    }
}
