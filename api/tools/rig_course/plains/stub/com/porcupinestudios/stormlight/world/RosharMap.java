package com.porcupinestudios.stormlight.world;
import com.google.gson.*;
import java.awt.image.*;
import java.nio.file.*;
/** Offline stand-in for the mod's RosharMap: the same map JSON and height image, the parts the plains read. */
public final class RosharMap {
    final JsonObject json; final int bpp, width, mapH, hw, hh; final double originX, originZ; final float[] ground;
    public RosharMap(Path dir) throws Exception {
        json = JsonParser.parseString(Files.readString(dir.resolve("roshar_map.json"))).getAsJsonObject();
        bpp = json.get("blocks_per_pixel").getAsInt();
        originX = json.getAsJsonArray("origin").get(0).getAsDouble(); originZ = json.getAsJsonArray("origin").get(1).getAsDouble();
        BufferedImage b = javax.imageio.ImageIO.read(dir.resolve("roshar_biomes.png").toFile()); width = b.getWidth(); mapH = b.getHeight();
        BufferedImage h = javax.imageio.ImageIO.read(dir.resolve("roshar_height.png").toFile());
        JsonObject r = json.getAsJsonObject("roshar");
        double upb = r.get("height_units_per_block").getAsDouble(), off = r.get("height_offset").getAsDouble();
        hw = h.getWidth(); hh = h.getHeight(); ground = new float[hw * hh]; Raster ras = h.getRaster();
        for (int z = 0; z < hh; z++) for (int x = 0; x < hw; x++) ground[z * hw + x] = (float) (ras.getSample(x, z, 0) / upb + off);
    }
    public JsonObject json() { return json; }
    public static RosharMap get() { throw new UnsupportedOperationException(); }
    public double blockX(double mapX) { return (Math.floorMod((long) Math.floor(mapX * 1024), (long) width * 1024) / 1024.0 - originX) * bpp; }
    public double blockZ(double mapZ) { return (mapZ - originZ) * bpp; }
    float sample(int x, int z) { return ground[Math.min(Math.max(z, 0), hh - 1) * hw + Math.floorMod(x, hw)]; }
    public double groundAt(double bx, double bz) {
        double fx = (bx / bpp + originX) * hw / width - 0.5, fz = (bz / bpp + originZ) * hh / mapH - 0.5;
        int x0 = (int) Math.floor(fx), z0 = (int) Math.floor(fz); double ax = fx - x0, az = fz - z0;
        double top = sample(x0, z0) * (1 - ax) + sample(x0 + 1, z0) * ax, bot = sample(x0, z0 + 1) * (1 - ax) + sample(x0 + 1, z0 + 1) * ax;
        return top * (1 - az) + bot * az;
    }
}
