package com.porcupinestudios.ringbearer.api.variant;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import com.porcupinestudios.ringbearer.api.variant.skin.BevelPass;
import com.porcupinestudios.ringbearer.api.variant.skin.BoxUv;
import com.porcupinestudios.ringbearer.api.variant.skin.FacePass;
import com.porcupinestudios.ringbearer.api.variant.skin.PlatesPass;
import com.porcupinestudios.ringbearer.api.variant.skin.RivetsPass;
import com.porcupinestudios.ringbearer.api.variant.skin.SkinRecipe;
import com.porcupinestudios.ringbearer.api.variant.skin.TintPass;
import com.porcupinestudios.ringbearer.api.variant.skin.UvFace;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class SkinPainterTest {
    private static int[] flat(int w, int h, int argb) {
        int[] px = new int[w * h];
        Arrays.fill(px, argb);
        return px;
    }

    @Test
    void recipeReadsFromJsonAndRejectsUnknownPasses() {
        String json = """
                {"passes": [{"type": "tint", "dark": "#000000", "mid": "#808080", "light": "#FFFFFF"},
                            {"type": "bevel"}], "parts": [{"kind": "handles"}]}""";
        SkinRecipe recipe = SkinRecipe.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString(json)).getOrThrow();
        assertEquals(2, recipe.passes().size());
        assertEquals("handles", recipe.parts().get(0).kind());
        String bad = "{\"passes\": [{\"type\": \"sparkles\"}]}";
        assertTrue(SkinRecipe.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString(bad)).isError());
    }

    @Test
    void detailScalesWithFaceSize() {
        // a tiny 2x2 face gets no frame, a 4px face one pixel, a 16px face two
        BevelPass bevel = new BevelPass(0.3f, 0.3f, 8, 2);
        assertEquals(0, bevel.width(new UvFace(0, 0, 2, 2, null, false)));
        assertEquals(1, bevel.width(new UvFace(0, 0, 4, 6, null, false)));
        assertEquals(2, bevel.width(new UvFace(0, 0, 16, 20, null, false)));
    }

    @Test
    void clearPixelsStayClearAndPaintingIsRepeatable() {
        int w = 64;
        int h = 32;
        int[] src = flat(w, h, 0xFFA0703C);
        for (int x = 32; x < 64; x++) {
            for (int y = 0; y < 16; y++) {
                src[y * w + x] = 0; // a hat layer's clear pixels
            }
        }
        List<UvFace> faces = new ArrayList<>(BoxUv.faces(0, 0, 8, 8, 8, true));
        faces.addAll(BoxUv.faces(32, 0, 8, 8, 8, true));
        faces.addAll(BoxUv.faces(16, 16, 8, 12, 4, false));
        SkinRecipe recipe = new SkinRecipe(List.of(
                new TintPass("#202428", "#7A838B", "#D0D6DA", 0.1f, 1.2f, 0.5f),
                new PlatesPass(6, 3, 6, 0.4f), new BevelPass(0.3f, 0.3f, 8, 2), new RivetsPass(5, 12, 4, 0.5f),
                new FacePass("#0B0D10", Optional.empty(), 0.42f, 0.28f, 0.76f, 0.22f, 6)), List.of());
        int[] a = recipe.paint(w, h, src, faces, 7);
        int[] b = recipe.paint(w, h, src, faces, 7);
        assertTrue(Arrays.equals(a, b), "same input, same skin");
        assertEquals(0, a[3 * w + 40], "clear pixel stayed clear");
        // the face got dark eye sockets on its front (8..16, 8..16)
        int eye = a[(8 + 3) * w + 8 + 2];
        assertTrue((eye & 0xFF) < 40, "eye socket is dark: " + Integer.toHexString(eye));
        // brown became grey metal: red and blue close together
        int body = a[(20 + 6) * w + 20];
        assertTrue(Math.abs((body >> 16 & 0xFF) - (body & 0xFF)) < 40, "metal tint: " + Integer.toHexString(body));
        assertTrue(lum(a[20 * w + 23]) > lum(a[31 * w + 23]), "top edge lit, bottom shaded");
    }

    private static int lum(int c) {
        return (c >> 16 & 0xFF) + (c >> 8 & 0xFF) + (c & 0xFF);
    }
}
