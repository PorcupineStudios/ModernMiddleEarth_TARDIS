package com.porcupinestudios.stormlight.world;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.image.BufferedImage;
import java.io.File;
import java.util.Random;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;

/**
 * The map's Shattered Plains overlay: it covers the plains, its cells agree with the biomes the world places, it is
 * quick enough to work out at server start, and it fits in one packet. Writes {@code build/plains-preview/overlay.png}.
 */
class PlainsOverlayTest {
    @Test
    void overlayMatchesThePlainsAndFitsInAPacket() throws Exception {
        RosharMap map = RosharMap.get();
        ShatteredPlains plains = new ShatteredPlains(424242L, map);
        long start = System.nanoTime();
        PlainsOverlay o = PlainsOverlay.build(plains, map);
        long ms = (System.nanoTime() - start) / 1_000_000;
        System.out.println("overlay " + o.size() + "x" + o.size() + " in " + ms + " ms");
        assertTrue(o.codes().length < 1 << 21, "overlay too big for a packet: " + o.codes().length);
        assertTrue(ms < 20_000, "overlay took " + ms + " ms");
        int chasm = 0, plateau = 0;
        for (byte b : o.codes()) {
            int c = b & 0xFF;
            chasm += c == ShatteredPlains.CODE_CHASM ? 1 : 0;
            plateau += c >= ShatteredPlains.CODE_PLATEAU && c != ShatteredPlains.CODE_RIM ? 1 : 0;
        }
        assertTrue(chasm > o.codes().length / 50 && plateau > o.codes().length / 5, chasm + " chasm, " + plateau);
        // cells agree with the biome the world puts at the cell's centre
        Random r = new Random(1);
        int agree = 0, n = 400;
        for (int k = 0; k < n; k++) {
            int i = r.nextInt(o.size()), j = r.nextInt(o.size());
            double x = o.originX() + (i + 0.5) * o.cell(), z = o.originZ() + (j + 0.5) * o.cell();
            int c = o.codes()[j * o.size() + i] & 0xFF;
            var biome = plains.biome(x, z);
            var expected = c == ShatteredPlains.CODE_NONE || c == ShatteredPlains.CODE_RIM ? null : c == ShatteredPlains.CODE_CHASM ? plains.chasmBiome()
                    : c == ShatteredPlains.CODE_CORE ? plains.coreBiome()
                    : plains.kinds().get((c - ShatteredPlains.CODE_PLATEAU) / 16);
            agree += java.util.Objects.equals(biome, expected) ? 1 : 0;
        }
        assertEquals(n, agree, "overlay and biomes disagree");
        BufferedImage img = new BufferedImage(o.size(), o.size(), BufferedImage.TYPE_INT_RGB);
        for (int j = 0; j < o.size(); j++) {
            for (int i = 0; i < o.size(); i++) {
                int c = o.codes()[j * o.size() + i] & 0xFF;
                int rgb = c == 0 ? 0x203040 : c == 1 ? 0x2a1d14 : c == 2 ? 0xf0e0b0
                        : 0x806040 + ((c - 3) % 16) * 0x0e0c08;
                img.setRGB(i, j, rgb);
            }
        }
        File dir = new File("build/plains-preview");
        dir.mkdirs();
        ImageIO.write(img, "png", new File(dir, "overlay.png"));
    }
}
