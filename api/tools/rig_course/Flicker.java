import com.porcupinestudios.ringbearer.api.rig.*;
import com.mojang.serialization.JsonOps;
import java.nio.file.*;
public class Flicker {
  public static void main(String[] a) throws Exception {
    Plains.load(a[1]);
    RigDef def = RigDef.CODEC.parse(JsonOps.INSTANCE, com.google.gson.JsonParser.parseString(Files.readString(Path.of(a[0])))).getOrThrow();
    RigSkeleton sk = new RigSkeleton(def);
    Plains.Fiend f = new Plains.Fiend(sk, 0.8f);
    f.x = 122; f.z = 70; f.yaw = 90; f.y = f.groundUnder();
    f.begin(); f.end();
    Plains.Step s = Plains.walkTo(52, 69.5, 0.2f);
    int n = sk.legs.length; boolean[] was = new boolean[n]; double[][] prev = new double[n][3];
    int toggles = 0, jumps = 0, ticks = 0; StringBuilder log = new StringBuilder();
    for (int t = 0; t < 600; t++) {
      f.begin(); boolean done = s.tick(f); f.end(); ticks++;
      StringBuilder row = new StringBuilder();
      for (int i = 0; i < n; i++) {
        RigState.LegState l = f.state.legs[i];
        if (t > 0 && l.braced != was[i]) toggles++;
        double d = Math.sqrt(Math.pow(l.foot.x - prev[i][0], 2) + Math.pow(l.foot.y - prev[i][1], 2) + Math.pow(l.foot.z - prev[i][2], 2));
        if (t > 0 && d > 0.6 && !l.stepping) { jumps++; if (jumps < 15) System.out.printf("teleport t%d leg%d d%.2f braced %b->%b%n", t, i, d, was[i], l.braced); }
        if (t > 0 && l.braced != was[i] && toggles < 40) System.out.printf("toggle t%d leg%d %b->%b stepping %b d%.2f%n", t, i, was[i], l.braced, l.stepping, d);
        row.append(l.braced ? (l.stepping ? 'W' : 'w') : (l.stepping ? 'G' : 'g'));
        was[i] = l.braced; prev[i][0] = l.foot.x; prev[i][1] = l.foot.y; prev[i][2] = l.foot.z;
      }
      if (false) log.append(String.format("%3d %s%n", t, row));
      if (done) break;
    }
    System.out.print(log);
    System.out.println("ticks " + ticks + " toggles " + toggles + " foot jumps >0.6/tick " + jumps);
  }
}
