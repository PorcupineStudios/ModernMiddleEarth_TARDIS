package com.porcupinestudios.stormlight.client.spren;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.image.BufferedImage;
import java.io.File;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;

/** A Cryptic's pixel patterns stay on their disc and change a little at a time; pictures in {@code build/spren-preview/}. */
class SprenShapesTest {
    @Test
    void aPatternStaysOnItsDiscAndNeverJumps() {
        for (int seed = 0; seed < 20; seed++) {
            for (double t = 0; t < 12; t += 0.37) {
                check(SprenShapes.pattern(seed, t), SprenShapes.pattern(seed, t + 1 / 6.0));
                check(SprenShapes.wheel(seed, t), SprenShapes.wheel(seed, t + 1 / 6.0));
            }
        }
    }

    private static void check(double[][] now, double[][] next) {
        int n = now.length;
        int drawn = 0;
        int jumped = 0;
        for (int j = 0; j < n; j++) {
            for (int i = 0; i < n; i++) {
                assertTrue(now[j][i] >= 0 && now[j][i] <= 1, "strength " + now[j][i]);
                boolean on = now[j][i] >= 0.5;
                assertTrue(!on || Math.hypot(i + 0.5 - n / 2.0, j + 0.5 - n / 2.0) <= n / 2.0, "off the disc");
                drawn += on ? 1 : 0;
                jumped += next[j][i] >= 0.5 && !litNear(now, i, j) ? 1 : 0;
            }
        }
        assertTrue(drawn > n * n * 0.15 && drawn < n * n * 0.6, drawn + " pixels of " + n * n);
        assertTrue(jumped <= drawn * 0.1, jumped + " of " + drawn + " pixels lit up away from the pattern");
    }

    /** Whether a pixel or one beside it is lit: a line may move by one pixel from one frame to the next, no more. */
    private static boolean litNear(double[][] grid, int i, int j) {
        for (int y = Math.max(0, j - 1); y <= Math.min(grid.length - 1, j + 1); y++) {
            for (int x = Math.max(0, i - 1); x <= Math.min(grid.length - 1, i + 1); x++) {
                if (grid[y][x] >= 0.5) {
                    return true;
                }
            }
        }
        return false;
    }

    @Test
    void aDeadOneIsBrokenButStillThere() {
        for (int seed = 0; seed < 20; seed++) {
            double[][] whole = SprenShapes.wheel(seed, 0);
            double[][] broken = SprenShapes.broken(seed, whole);
            assertEquals(whole.length, broken.length);
            double left = sum(broken) / sum(whole);
            assertTrue(left > 0.3 && left < 0.9, "left " + left);
        }
    }

    private static double sum(double[][] of) {
        double out = 0;
        for (double[] row : of) {
            for (double v : row) {
                out += v;
            }
        }
        return out;
    }

    @Test
    void picturesToLookAt() throws Exception {
        int size = 252;
        BufferedImage sheet = new BufferedImage(size * 6, size * 3, BufferedImage.TYPE_INT_RGB);
        for (int c = 0; c < 6; c++) {
            double[][] wheel = SprenShapes.wheel(c / 3, c * 0.9);
            double[][][] rows = {SprenShapes.pattern(c / 3, c * 0.9), wheel, SprenShapes.broken(c, wheel)};
            for (int r = 0; r < 3; r++) {
                int n = rows[r].length;
                for (int y = 0; y < size; y++) {
                    for (int x = 0; x < size; x++) {
                        sheet.setRGB(c * size + x, r * size + y, SoftShapes.mix(0x968C82, 0x14121E, rows[r][y * n / size][x * n / size]));
                    }
                }
            }
        }
        File out = new File("build/spren-preview/shapes.png");
        out.getParentFile().mkdirs();
        ImageIO.write(sheet, "png", out);
    }
}
