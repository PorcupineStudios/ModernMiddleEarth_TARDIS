import com.porcupinestudios.stormlight.world.*;
import java.awt.image.BufferedImage;
import java.nio.file.Path;
public class Overview {
  public static void main(String[] a) throws Exception {
    RosharMap map = new RosharMap(Path.of(a[0]));
    long seed = map.json().getAsJsonObject("noise").get("seed").getAsLong();
    ShatteredPlains sp = new ShatteredPlains(seed, map);
    double x0 = Double.parseDouble(a[1]), z0 = Double.parseDouble(a[2]); int n = Integer.parseInt(a[3]); int step = Integer.parseInt(a[4]);
    System.out.printf("seed %d centre %.0f %.0f radius %.0f%n", seed, sp.centerX(), sp.centerZ(), sp.radius());
    BufferedImage img = new BufferedImage(n, n, BufferedImage.TYPE_INT_RGB);
    for (int i = 0; i < n; i++) for (int j = 0; j < n; j++) {
      double x = x0 + i * step, z = z0 + j * step;
      double base = map.groundAt(x, z);
      double h = sp.surface(x, z, base) - base;
      int c = (int) Math.max(0, Math.min(255, 150 + h * 6));
      img.setRGB(i, j, c << 16 | c << 8 | c);
    }
    javax.imageio.ImageIO.write(img, "png", new java.io.File(a[5]));
  }
}
