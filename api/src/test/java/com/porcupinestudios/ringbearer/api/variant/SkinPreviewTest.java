package com.porcupinestudios.ringbearer.api.variant;

import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import com.porcupinestudios.ringbearer.api.variant.skin.BoxUv;
import com.porcupinestudios.ringbearer.api.variant.skin.SkinRecipe;
import com.porcupinestudios.ringbearer.api.variant.skin.UvFace;
import java.awt.image.BufferedImage;
import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipFile;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;

/**
 * Writes before/after sheets of a recipe on a few vanilla textures, for looking at the painter without a game. Runs
 * only when {@code VARIANT_PREVIEW_OUT} (folder), {@code VARIANT_PREVIEW_JAR} (a jar with Minecraft's assets) and
 * {@code VARIANT_PREVIEW_RECIPE} (a recipe json) are set. Face layouts are typed in from the vanilla models.
 */
class SkinPreviewTest {
    private static List<UvFace> boxes(int[]... b) {
        List<UvFace> out = new ArrayList<>();
        for (int[] x : b) {
            out.addAll(BoxUv.faces(x[0], x[1], x[2], x[3], x[4], x.length > 5));
        }
        return out;
    }

    @Test
    void writeSheets() throws Exception {
        String outDir = System.getenv("VARIANT_PREVIEW_OUT");
        String jar = System.getenv("VARIANT_PREVIEW_JAR");
        String recipePath = System.getenv("VARIANT_PREVIEW_RECIPE");
        Assumptions.assumeTrue(outDir != null && jar != null && recipePath != null);
        SkinRecipe recipe = SkinRecipe.CODEC.parse(JsonOps.INSTANCE,
                JsonParser.parseString(Files.readString(Path.of(recipePath)))).getOrThrow();
        Map<String, List<UvFace>> mobs = Map.of(
                "cow/cow", boxes(new int[] {0, 0, 8, 8, 6, 1}, new int[] {22, 0, 1, 3, 1, 1},
                        new int[] {18, 4, 12, 18, 10}, new int[] {52, 0, 4, 6, 1}, new int[] {0, 16, 4, 12, 4}),
                "pig/pig", boxes(new int[] {0, 0, 8, 8, 8, 1}, new int[] {16, 16, 4, 3, 1, 1},
                        new int[] {28, 8, 10, 16, 8}, new int[] {0, 16, 4, 6, 4}),
                "zombie/zombie", boxes(new int[] {0, 0, 8, 8, 8, 1}, new int[] {32, 0, 8, 8, 8, 1},
                        new int[] {16, 16, 8, 12, 4}, new int[] {40, 16, 4, 12, 4}, new int[] {0, 16, 4, 12, 4}),
                "player/wide/steve", boxes(new int[] {0, 0, 8, 8, 8, 1}, new int[] {32, 0, 8, 8, 8, 1},
                        new int[] {16, 16, 8, 12, 4}, new int[] {40, 16, 4, 12, 4}, new int[] {0, 16, 4, 12, 4},
                        new int[] {32, 48, 4, 12, 4}, new int[] {16, 48, 4, 12, 4}),
                "villager/villager", boxes(new int[] {0, 0, 8, 10, 8, 1}, new int[] {24, 0, 2, 4, 2, 1},
                        new int[] {16, 20, 8, 12, 6}, new int[] {44, 22, 4, 8, 4}, new int[] {40, 38, 8, 4, 4},
                        new int[] {0, 22, 4, 12, 4}));
        Files.createDirectories(Path.of(outDir));
        try (ZipFile zip = new ZipFile(jar)) {
            for (var e : mobs.entrySet()) {
                var entry = zip.getEntry("assets/minecraft/textures/entity/" + e.getKey() + ".png");
                if (entry == null) {
                    continue;
                }
                BufferedImage img = ImageIO.read(zip.getInputStream(entry));
                int w = img.getWidth();
                int h = img.getHeight();
                int[] src = img.getRGB(0, 0, w, h, null, 0, w);
                int[] out = recipe.paint(w, h, src, e.getValue(), e.getKey().hashCode());
                int s = 8;
                BufferedImage sheet = new BufferedImage(w * s * 2 + s, h * s, BufferedImage.TYPE_INT_ARGB);
                for (int y = 0; y < h * s; y++) {
                    for (int x = 0; x < w * s; x++) {
                        sheet.setRGB(x, y, src[(y / s) * w + x / s]);
                        sheet.setRGB(x + w * s + s, y, out[(y / s) * w + x / s]);
                    }
                }
                ImageIO.write(sheet, "png", new File(outDir, e.getKey().replace('/', '_') + ".png"));
            }
        }
    }
}
