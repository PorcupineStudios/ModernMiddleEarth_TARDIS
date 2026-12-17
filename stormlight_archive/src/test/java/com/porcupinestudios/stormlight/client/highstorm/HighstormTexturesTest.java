package com.porcupinestudios.stormlight.client.highstorm;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.image.BufferedImage;
import java.io.File;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;

/** The highstorm's painted textures: hard-edged and opaque where drawn; previews in build/highstorm-preview/. */
class HighstormTexturesTest {
    @Test
    void texturesAreHardEdged() throws Exception {
        check("mass", HighstormTextures.mass(1024, 512, 7L));
        check("foot", HighstormTextures.foot(512, 256, 11L));
    }

    private static void check(String name, HighstormTextures.Canvas c) throws Exception {
        int[] px = c.argb(false);
        int soft = 0;
        int drawn = 0;
        for (int p : px) {
            int a = p >>> 24;
            if (a > 0) {
                drawn++;
            }
            if (a > 8 && a < 200) {
                soft++;
            }
        }
        // shader packs dither soft alpha into stripes: only edges (a pixel wide) may be partly clear
        assertTrue(drawn > px.length / 4, name + " draws something");
        assertTrue(soft < px.length / 20, name + ": " + soft + " soft pixels");
        File dir = new File("build/highstorm-preview");
        dir.mkdirs();
        BufferedImage img = new BufferedImage(c.w, c.h, BufferedImage.TYPE_INT_ARGB);
        img.setRGB(0, 0, c.w, c.h, px, 0, c.w);
        BufferedImage onSky = new BufferedImage(c.w * 2, c.h, BufferedImage.TYPE_INT_RGB);
        var g = onSky.createGraphics();
        g.setColor(new java.awt.Color(170, 176, 186));
        g.fillRect(0, 0, c.w * 2, c.h);
        g.drawImage(img, 0, 0, null);
        g.drawImage(img, c.w, 0, null); // two tiles side by side: the seam must not show
        g.dispose();
        ImageIO.write(onSky, "png", new File(dir, name + ".png"));
    }
}
