import com.porcupinestudios.stormlight.world.*;
import java.io.*;
import java.nio.file.Path;
/**
 * Voxelises a patch of the Shattered Plains with the mod's own ShatteredPlains (sample + density), interpolated over
 * 4 x 4 x 4 cells as Minecraft does (noise_settings roshar: size_horizontal 1, size_vertical 1), then removes rock
 * nothing holds up (as LooseRock does: flood from the rock under the floors through block faces).
 * Args: mapDir x0 z0 nx nz ymin ny out
 */
public class Carve {
  public static void main(String[] a) throws Exception {
    RosharMap map = new RosharMap(Path.of(a[0]));
    ShatteredPlains sp = new ShatteredPlains(map.json().getAsJsonObject("noise").get("seed").getAsLong(), map);
    int x0 = Integer.parseInt(a[1]), z0 = Integer.parseInt(a[2]), nx = Integer.parseInt(a[3]), nz = Integer.parseInt(a[4]);
    int ymin = Integer.parseInt(a[5]), ny = Integer.parseInt(a[6]);
    int cx = nx / 4 + 1, cy = ny / 4 + 1, cz = nz / 4 + 1;
    double[][][] d = new double[cx + 1][cy + 1][cz + 1];
    for (int i = 0; i <= cx; i++) for (int k = 0; k <= cz; k++) {
      double x = x0 + i * 4, z = z0 + k * 4;
      ShatteredPlains.Sample s = sp.sample(x, z);
      double base = map.groundAt(x, z);
      for (int j = 0; j <= cy; j++) d[i][j][k] = sp.density(s, x, ymin + j * 4, z, base);
    }
    byte[] w = new byte[nx * ny * nz];
    for (int x = 0; x < nx; x++) for (int y = 0; y < ny; y++) for (int z = 0; z < nz; z++) {
      int i = x / 4, j = y / 4, k = z / 4; double fx = (x % 4) / 4.0, fy = (y % 4) / 4.0, fz = (z % 4) / 4.0;
      double v = 0;
      for (int di = 0; di < 2; di++) for (int dj = 0; dj < 2; dj++) for (int dk = 0; dk < 2; dk++)
        v += d[i + di][j + dj][k + dk] * (di == 0 ? 1 - fx : fx) * (dj == 0 ? 1 - fy : fy) * (dk == 0 ? 1 - fz : fz);
      if (v > 0) w[(x * ny + y) * nz + z] = 1;
    }
    // loose rock: flood from the bottom layer; patch edges count as held (as LooseRock's window edge)
    byte[] held = new byte[w.length]; java.util.ArrayDeque<int[]> q = new java.util.ArrayDeque<>();
    for (int x = 0; x < nx; x++) for (int y = 0; y < ny; y++) for (int z = 0; z < nz; z++) {
      boolean seed = y == 0 || x == 0 || z == 0 || x == nx - 1 || z == nz - 1;
      int id = (x * ny + y) * nz + z; if (seed && w[id] == 1) { held[id] = 1; q.add(new int[]{x, y, z}); }
    }
    int[][] dirs = {{1,0,0},{-1,0,0},{0,1,0},{0,-1,0},{0,0,1},{0,0,-1}};
    while (!q.isEmpty()) { int[] p = q.poll(); for (int[] dd : dirs) { int x = p[0] + dd[0], y = p[1] + dd[1], z = p[2] + dd[2];
      if (x < 0 || y < 0 || z < 0 || x >= nx || y >= ny || z >= nz) continue; int id = (x * ny + y) * nz + z;
      if (w[id] == 1 && held[id] == 0) { held[id] = 1; q.add(new int[]{x, y, z}); } } }
    int loose = 0; for (int i = 0; i < w.length; i++) if (w[i] == 1 && held[i] == 0) { w[i] = 0; loose++; }
    // types: 1 chasm floor (the lowest rock of a column within 3 of the deepest), 2 a plateau's top 2 blocks, 3 walls
    int floorMin = ny;
    for (int x = 0; x < nx; x++) for (int z = 0; z < nz; z++) { int top = -1; for (int y = ny - 1; y >= 0; y--) if (w[(x * ny + y) * nz + z] != 0) { top = y; break; } floorMin = Math.min(floorMin, top); }
    for (int x = 0; x < nx; x++) for (int z = 0; z < nz; z++) {
      int top = -1; for (int y = ny - 1; y >= 0; y--) if (w[(x * ny + y) * nz + z] != 0) { top = y; break; }
      for (int y = 0; y <= top; y++) { int id = (x * ny + y) * nz + z; if (w[id] == 0) continue;
        boolean openAbove = y + 1 >= ny || w[id + nz] == 0;
        w[id] = (byte) (top <= floorMin + 4 ? 1 : (y >= top - 1 && openAbove) ? 2 : 3); }
    }
    try (DataOutputStream o = new DataOutputStream(new BufferedOutputStream(new FileOutputStream(a[7])))) {
      o.writeInt(nx); o.writeInt(ny); o.writeInt(nz); o.writeInt(x0); o.writeInt(ymin); o.writeInt(z0); o.write(w);
    }
    // a top view: height of the top rock per column, relative to the lowest
    StringBuilder sb = new StringBuilder();
    for (int z = 0; z < nz; z += 2) { for (int x = 0; x < nx; x += 2) { int top = -1; for (int y = ny - 1; y >= 0; y--) if (w[(x * ny + y) * nz + z] != 0) { top = y; break; }
      int h = top - floorMin; sb.append(h < 4 ? '.' : h < 10 ? ':' : (char) ('A' + Math.min(25, (h - 10) / 3))); } sb.append('\n'); }
    System.out.print(sb);
    System.out.println("floor y " + (ymin + floorMin) + ", loose blocks removed " + loose);
  }
}
