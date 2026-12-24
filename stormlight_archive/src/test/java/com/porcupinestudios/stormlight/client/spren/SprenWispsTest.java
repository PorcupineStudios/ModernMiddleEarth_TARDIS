package com.porcupinestudios.stormlight.client.spren;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.porcupinestudios.stormlight.entity.spren.SprenKind;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.InputStreamReader;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import javax.imageio.ImageIO;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

/** The spren's forms in Roshar are small and each kind's its own; pictures in {@code build/spren-preview/}. */
class SprenWispsTest {
    private static final int SIZE = 300;
    private static final int[] BEHIND = {0x101622, 0x9FC4E8, 0x101622, 0x7A9A58};

    private static Map<SprenKind, SprenLooks.Look> looks() throws Exception {
        try (var in = new InputStreamReader(SprenWispsTest.class.getResourceAsStream("/assets/stormlight_archive/spren/figures.json"))) {
            JsonObject file = JsonParser.parseReader(in).getAsJsonObject();
            Map<SprenKind, SprenLooks.Look> out = new EnumMap<>(SprenKind.class);
            SprenLooks.read(file, out);
            return out;
        }
    }

    private static Sketch draw(SprenLooks.Look look, double t, boolean moving, double angle) {
        Sketch s = new Sketch(new Vec3(Math.sin(angle) * 2.6, 0.95, Math.cos(angle) * 2.6));
        SprenLooks.FIGURES.get(look.figure()).draw(s, new SprenWisps.Moment(t, moving ? new Vec3(0, 0, -0.9) : Vec3.ZERO, t * 5,
                moving ? 1 : 0, moving ? 0 : 1, 7), look.tint());
        return s;
    }

    @Test
    void everyKindIsSmallAndItsOwn() throws Exception {
        Set<String> figures = new HashSet<>();
        for (var e : looks().entrySet()) {
            var look = e.getValue();
            assertTrue(figures.add(look.figure()), e.getKey() + " looks like another");
            assertTrue(look.height() <= 1, e.getKey() + " is " + look.height());
            if (look.figure().equals("pattern")) {
                continue;
            }
            for (double t = 0; t < 40; t += 1.7) {
                for (boolean moving : new boolean[] {false, true}) {
                    Sketch s = draw(look, t, moving, t);
                    assertFalse(s.broken, e.getKey() + " breaks at " + t);
                    assertTrue(s.quads() > 100 && s.quads() < 2500, e.getKey() + ": " + s.quads() + " quads");
                    // loose sparks may drift a little over a block; nothing else is near it
                    assertTrue(s.box().getYsize() * look.height() < 1.25, e.getKey() + " is " + s.box().getYsize() * look.height() + " tall");
                    assertTrue(s.box().minY * look.height() > -0.25, e.getKey() + " sinks into the ground");
                }
            }
        }
        assertEquals(9, figures.size());
    }

    @Test
    void aCrypticsRobeIsTwoBlocksTall() {
        for (int look = 0; look < 2; look++) {
            Sketch s = new Sketch(new Vec3(1.5, 1.4, 3.5));
            SprenRobe.draw(s, new SprenRobe.Stance(look, false, 1, 0.5, 1));
            assertFalse(s.broken);
            assertEquals(2, SprenRobe.HEAD.y + SprenRobe.HEAD_RADIUS, 0.05);
            assertTrue(s.box().maxY < 1.9 && s.box().minY > -0.05, "robe " + s.box());
        }
    }

    @Test
    void picturesToLookAt() throws Exception {
        var looks = looks();
        BufferedImage sheet = new BufferedImage(SIZE * 4, SIZE * 9, BufferedImage.TYPE_INT_RGB);
        int row = 0;
        for (var look : looks.values()) {
            for (int c = 0; c < 4; c++) {
                for (int y = 0; y < SIZE; y++) {
                    for (int x = 0; x < SIZE; x++) {
                        sheet.setRGB(c * SIZE + x, row * SIZE + y, BEHIND[c]);
                    }
                }
                Vec3 middle = new Vec3(0, 0.5, 0);
                double angle = new double[] {0.35, 0.6, 1.45, 2.6}[c];
                if (look.figure().equals("pattern")) {
                    Sketch s = new Sketch(new Vec3(Math.sin(angle) * 4, 2.2, Math.cos(angle) * 4));
                    SprenRobe.draw(s, new SprenRobe.Stance(c % 2, false, c, 0, 0));
                    s.paint(sheet, c * SIZE, row * SIZE, SIZE, new Vec3(0, 1, 0), 2.4);
                } else {
                    draw(look, 3.1 + c * 0.8, c == 2, angle).paint(sheet, c * SIZE, row * SIZE, SIZE, middle, 1.3);
                }
            }
            row++;
        }
        File out = new File("build/spren-preview/wisps.png");
        out.getParentFile().mkdirs();
        ImageIO.write(sheet, "png", out);
    }
}
