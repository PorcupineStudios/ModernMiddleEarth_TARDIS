import com.porcupinestudios.ringbearer.api.rig.*;
import com.mojang.serialization.JsonOps;
import java.nio.file.*;
public class Tail {
  public static void main(String[] a) throws Exception {
    Course.build();
    RigDef def = RigDef.CODEC.parse(JsonOps.INSTANCE, com.google.gson.JsonParser.parseString(Files.readString(Path.of(a[0])))).getOrThrow();
    RigSkeleton sk = new RigSkeleton(def);
    Course.Fiend f = new Course.Fiend(sk, 0.6f);
    f.x = 0.5; f.z = 10; f.y = 0; f.begin(); f.end();
    Course.Step s = Course.walkTo(0.5, 40, 0.128f);
    float maxDev = 0; StringBuilder sb = new StringBuilder();
    for (int t = 0; t < 400; t++) {
      f.begin(); boolean done = s.tick(f); f.end();
      float[] p = f.state.chainPitch[0];
      float sum = 0; for (float v : p) sum += v;
      double vis = f.y + f.state.lift * f.body.scale;
      if (f.z > 16) sb.append(String.format("%3d z%5.1f y%5.2f body%6.2f tail%7.2f deg%n", t, f.z, f.y, vis, Math.toDegrees(sum)));
      if (done) break;
    }
    System.out.print(sb);
  }
}
