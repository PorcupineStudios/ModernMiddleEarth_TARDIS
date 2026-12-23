package com.porcupinestudios.stormlight.client.spren;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.Line2D;
import java.awt.image.BufferedImage;
import java.io.File;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;

/** The drawn spren's figures stay on their disc, move smoothly and grow; pictures in {@code build/spren-preview/}. */
class SprenShapesTest {
    private static final int SIZE = 250;

    @Test
    void aPatternStaysOnItsDiscAndNeverJumps() {
        for (int seed = 0; seed < 20; seed++) {
            for (double t = 0; t < 12; t += 0.37) {
                int[] n = {0};
                SprenShapes.Lines check = (x0, y0, x1, y1, w, s) -> {
                    n[0]++;
                    assertTrue(Math.hypot(x0, y0) < 1.12 && Math.hypot(x1, y1) < 1.12, "off the disc");
                    assertTrue(s >= 0 && s <= 1, "strength " + s);
                };
                SprenShapes.pattern(seed, t, check);
                assertTrue(n[0] > 150 && n[0] < 450, n[0] + " lines");
                SprenShapes.crown(seed, t, check);
                double[] a = weight(seed, t);
                double[] b = weight(seed, t + 0.01);
                assertEquals(a[0], b[0], 0.3);
                assertEquals(a[1], b[1], 0.3);
            }
        }
    }

    private static double[] weight(long seed, double t) {
        double[] sum = new double[2];
        SprenShapes.pattern(seed, t, (x0, y0, x1, y1, w, s) -> {
            sum[0] += s * Math.hypot(x1 - x0, y1 - y0);
            sum[1] += s * (x0 + x1);
        });
        return sum;
    }

    @Test
    void cracksOnlyGrow() {
        for (int seed = 0; seed < 20; seed++) {
            double before = 0;
            for (double g = 0.1; g <= 1; g += 0.1) {
                double[] length = {0};
                SprenShapes.cracks(seed, g, (x0, y0, x1, y1, w, s) -> length[0] += Math.hypot(x1 - x0, y1 - y0));
                assertTrue(length[0] > before, "shorter at " + g);
                before = length[0];
            }
        }
    }

    @Test
    void picturesToLookAt() throws Exception {
        BufferedImage sheet = new BufferedImage(SIZE * 6, SIZE * 4, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = sheet.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setColor(new Color(150, 140, 130));
        g.fillRect(0, 0, sheet.getWidth(), sheet.getHeight());
        for (int c = 0; c < 6; c++) {
            SprenShapes.pattern(c / 3, c * 0.9, ink(g, c, 0));
            SprenShapes.crown(7, c * 0.9, ink(g, c, 3));
            SprenShapes.brokenPattern(c, ink(g, c, 1));
            SprenShapes.cracks(3 + c / 3, 0.2 + 0.16 * c, ink(g, c, 2));
        }
        File out = new File("build/spren-preview/shapes.png");
        out.getParentFile().mkdirs();
        ImageIO.write(sheet, "png", out);
    }

    private static SprenShapes.Lines ink(Graphics2D g, int column, int row) {
        double cx = SIZE * (column + 0.5);
        double cy = SIZE * (row + 0.5);
        double r = SIZE * 0.45;
        return (x0, y0, x1, y1, w, s) -> {
            g.setColor(new Color(row == 2 ? 200 : 20, row == 2 ? 80 : 18, 30, (int) (60 + 195 * s)));
            g.setStroke(new BasicStroke((float) (w * 2)));
            g.draw(new Line2D.Double(cx + x0 * r, cy + y0 * r, cx + x1 * r, cy + y1 * r));
        };
    }
}
