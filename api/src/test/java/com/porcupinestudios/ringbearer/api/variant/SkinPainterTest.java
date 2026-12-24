package com.porcupinestudios.ringbearer.api.variant;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import com.porcupinestudios.ringbearer.api.variant.skin.BevelPass;
import com.porcupinestudios.ringbearer.api.variant.skin.BoxUv;
import com.porcupinestudios.ringbearer.api.variant.skin.FacePass;
import com.porcupinestudios.ringbearer.api.variant.skin.Masks;
import com.porcupinestudios.ringbearer.api.variant.skin.PlatesPass;
import com.porcupinestudios.ringbearer.api.variant.skin.RivetsPass;
import com.porcupinestudios.ringbearer.api.variant.skin.SkinRecipe;
import com.porcupinestudios.ringbearer.api.variant.skin.TintPass;
import com.porcupinestudios.ringbearer.api.variant.skin.UvFace;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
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

    /** The six faces of a box laid out like vanilla's, each with where it sits in the model. */
    private static List<UvFace> box(int u, int v, float x, float y, float z, int w, int h, int d) {
        List<UvFace> laid = BoxUv.faces(u, v, w, h, d, true);
        List<UvFace> out = new ArrayList<>();
        for (int i = 0; i < laid.size(); i++) {
            UvFace f = laid.get(i);
            UvFace.Placement at = switch (i) {
                case 0, 1 -> new UvFace.Placement(x, i == 0 ? y : y + h, z, x + w, i == 0 ? y : y + h, z + d, false);
                case 2 -> new UvFace.Placement(x + w, y, z, x + w, y + h, z + d, false);
                case 3 -> new UvFace.Placement(x, y, z, x + w, y + h, z, false);
                case 4 -> new UvFace.Placement(x, y, z, x, y + h, z + d, true);
                default -> new UvFace.Placement(x, y, z + d, x + w, y + h, z + d, false);
            };
            out.add(new UvFace(f.x0(), f.y0(), f.x1(), f.y1(), f.facing(), true, at));
        }
        return out;
    }

    private static boolean darkIn(int[] px, int w, int x0, int y0, int x1, int y1) {
        for (int y = y0; y < y1; y++) {
            for (int x = x0; x < x1; x++) {
                if ((px[y * w + x] & 0xFF) < 40) {
                    return true;
                }
            }
        }
        return false;
    }

    @Test
    void snoutsGetAVentAndTheEyesGoOnTheSkull() {
        int w = 64;
        int h = 32;
        int[] src = flat(w, h, 0xFFE0A0A0);
        FacePass face = new FacePass("#000000", Optional.empty(), 0.42f, 0.28f, 0.76f, 0.2f, 6);
        // a pig: 8x8 head, a 4x3 snout in front of its lower half
        List<UvFace> pig = new ArrayList<>(box(0, 0, -4, -4, -8, 8, 8, 8));
        pig.addAll(box(16, 16, -2, 0, -9, 4, 3, 1));
        int[] a = new SkinRecipe(List.of(face), List.of()).paint(w, h, src, pig, 1);
        assertTrue(darkIn(a, w, 8, 8, 16, 12), "eyes on the skull above the snout");
        assertTrue(!darkIn(a, w, 8, 12, 16, 16), "nothing painted behind the snout");
        assertTrue(darkIn(a, w, 17, 17, 21, 20), "the snout is a vent");
        // a horse: the mouth covers the head's whole front, so the eyes go on the head's sides, near the front
        List<UvFace> horse = new ArrayList<>(box(0, 0, -3, -5, -2, 6, 6, 8));
        horse.addAll(box(32, 0, -2, -5, -8, 4, 5, 6));
        int[] b = new SkinRecipe(List.of(face), List.of()).paint(w, h, src, horse, 1);
        assertTrue(!darkIn(b, w, 8, 8, 14, 14), "no eyes on the hidden front");
        assertTrue(darkIn(b, w, 0, 8, 8, 14) && darkIn(b, w, 14, 8, 22, 14), "an eye on each side");
    }

    @Test
    void aNeckIsNotAFace() {
        // a deer: a 5x4 head on a 4x7 neck, whose front is the bigger of the two
        List<UvFace> deer = new ArrayList<>(box(0, 0, -2.5f, -8, -6, 5, 4, 7));
        deer.addAll(box(32, 0, -2, -4, -4, 4, 7, 4));
        int[] a = new SkinRecipe(List.of(new FacePass("#000000", Optional.empty(), 0.42f, 0.28f, 0.76f, 0.2f, 6)),
                List.of()).paint(64, 32, flat(64, 32, 0xFFE0A0A0), deer, 1);
        assertTrue(darkIn(a, 64, 7, 7, 12, 11), "eyes on the head");
        assertTrue(!darkIn(a, 64, 36, 4, 40, 11), "nothing on the neck");
    }

    @Test
    void labelledMasksReplaceTheAutomaticFace() {
        int w = 128;
        int h = 128;
        int[] src = flat(w, h, 0xFFE0A0A0);
        SkinRecipe recipe = new SkinRecipe(List.of(
                new FacePass("#000000", Optional.empty(), 0.42f, 0.28f, 0.76f, 0.2f, 6)), List.of());
        List<UvFace> head = BoxUv.faces(0, 0, 16, 16, 16, true);
        // measured on a 64x64 texture, so everything is twice as big here
        Masks masks = new Masks(Map.of(Masks.EYES, List.of(new Masks.Rect(9, 9, 2, 2)),
                Masks.MOUTH, List.of(new Masks.Rect(10, 14, 4, 1)))).scaled(2, 2);
        int[] a = recipe.paint(w, h, src, head, 1, masks);
        assertTrue(darkIn(a, w, 18, 18, 22, 22), "the labelled eye");
        assertTrue(darkIn(a, w, 20, 28, 28, 30), "the labelled mouth");
        assertTrue(!darkIn(a, w, 24, 16, 32, 27), "no automatic second eye");
        // a body with no head at all still gets the eyes it is labelled with
        int[] b = recipe.paint(w, h, src, BoxUv.faces(0, 0, 16, 16, 16, false), 1, masks);
        assertTrue(darkIn(b, w, 18, 18, 22, 22), "eyes on a headless body");
        // a head region flattens nothing by itself, and leaves the face to be found automatically
        int[] c = recipe.paint(w, h, src, head, 1, new Masks(Map.of(Masks.HEAD, List.of(new Masks.Rect(0, 0, 64, 32)))));
        assertTrue(Arrays.equals(recipe.paint(w, h, src, head, 1), c), "only the head labelled: automatic face");
    }

    private static int lum(int c) {
        return (c >> 16 & 0xFF) + (c >> 8 & 0xFF) + (c & 0xFF);
    }
}
