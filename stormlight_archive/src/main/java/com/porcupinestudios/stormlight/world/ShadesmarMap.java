package com.porcupinestudios.stormlight.world;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.porcupinestudios.stormlight.StormlightArchive;
import java.awt.image.BufferedImage;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

/**
 * Shadesmar, the Cognitive Realm, as a cartogram of attention ({@code tools/shadesmar_warp.py}): where people live it
 * is close to 1:1 with Roshar, and the emptier the land the more it shrinks, so the far ocean and the poles are a short
 * walk. Physical land is a sea of glass beads, physical sea is obsidian ground. Two tables
 * ({@code shadesmar_warp.bin}) take a map position across in either direction; heights cross with
 * {@link HeightMapping}. World x wraps like Roshar's, once round Shadesmar's smaller globe.
 */
public final class ShadesmarMap {
    public record Entry(ResourceLocation biome, boolean beads) {
    }

    private static volatile ShadesmarMap instance;

    private final RosharMap roshar;
    private final int width;
    private final int height;
    private final byte[] biomes;
    private final List<Entry> entries;
    private final double originX;
    private final double originZ;
    private final int fw, fh, iw, ih;
    private final float[] fwd;
    private final float[] inv;
    private final double hv;
    private final double obsidianHeight;
    private final double obsidianVariation;
    private final double beadMinDepth;
    private final PeriodicNoise noise;

    public static ShadesmarMap get() {
        ShadesmarMap m = instance;
        if (m == null) {
            synchronized (ShadesmarMap.class) {
                if (instance == null) {
                    instance = new ShadesmarMap(RosharMap.get());
                    StormlightArchive.LOG.info("Shadesmar map {}x{}: {} blocks round, {}% of Roshar",
                            instance.width, instance.height, instance.circumference(),
                            Math.round(100.0 * instance.width / instance.roshar.width()));
                }
                m = instance;
            }
        }
        return m;
    }

    private ShadesmarMap(RosharMap roshar) {
        this.roshar = roshar;
        JsonObject json = roshar.json().getAsJsonObject("shadesmar");
        this.hv = roshar.json().getAsJsonObject("height_compression").get("hv").getAsDouble();
        this.obsidianHeight = json.get("obsidian_height").getAsDouble();
        this.obsidianVariation = json.get("obsidian_variation").getAsDouble();
        this.beadMinDepth = json.get("bead_min_depth").getAsDouble();

        List<Entry> list = new ArrayList<>();
        Map<Integer, Integer> byColour = new HashMap<>();
        for (JsonElement e : json.getAsJsonArray("legend")) {
            JsonObject o = e.getAsJsonObject();
            byColour.put(Integer.parseInt(o.get("color").getAsString().substring(1), 16), list.size());
            list.add(new Entry(ResourceLocation.parse(o.get("biome").getAsString()), o.get("beads").getAsBoolean()));
        }
        this.entries = List.copyOf(list);

        BufferedImage img = RosharMap.readImage(json.get("biomes").getAsString());
        this.width = img.getWidth();
        this.height = img.getHeight();
        int[] rgb = img.getRGB(0, 0, width, height, null, 0, width);
        this.biomes = new byte[rgb.length];
        for (int i = 0; i < rgb.length; i++) {
            Integer idx = byColour.get(rgb[i] & 0xFFFFFF);
            biomes[i] = (byte) (int) (idx == null ? 0 : idx);
        }

        try (InputStream raw = RosharMap.open(json.get("warp").getAsString());
             DataInputStream in = new DataInputStream(raw)) {
            byte[] all = in.readAllBytes();
            ByteBuffer buf = ByteBuffer.wrap(all).order(ByteOrder.LITTLE_ENDIAN);
            if (buf.get() != 'S' || buf.get() != 'M' || buf.get() != 'W' || buf.get() != 'P') {
                throw new IOException("not a Shadesmar warp table");
            }
            this.fw = buf.getInt();
            this.fh = buf.getInt();
            this.iw = buf.getInt();
            this.ih = buf.getInt();
            int ws = buf.getInt();
            int hs = buf.getInt();
            if (ws != width) {
                StormlightArchive.LOG.warn("Shadesmar warp says {} px round, the biome map {}", ws, width);
            }
            this.fwd = new float[fw * fh * 2];
            buf.asFloatBuffer().get(fwd);
            buf.position(buf.position() + fwd.length * 4);
            this.inv = new float[iw * ih * 2];
            buf.asFloatBuffer().get(inv);
        } catch (IOException e) {
            throw new IllegalStateException("Could not read the Shadesmar warp table", e);
        }
        double[] o = toShadesmarMap(roshar.mapX(0), roshar.mapZ(0));
        this.originX = o[0];
        this.originZ = o[1];
        JsonObject n = roshar.json().getAsJsonObject("noise");
        this.noise = new PeriodicNoise(n.get("seed").getAsLong() + 1, circumference(), 48, 2);
    }

    public List<Entry> entries() {
        return entries;
    }

    public int width() {
        return width;
    }

    public int height() {
        return height;
    }

    public int circumference() {
        return width * roshar.blocksPerPixel();
    }

    public double seamX() {
        return -originX * roshar.blocksPerPixel();
    }

    public double hv() {
        return hv;
    }

    /** Physical map position (Roshar map pixels) to Shadesmar map position. */
    public double[] toShadesmarMap(double mx, double mz) {
        return lookup(fwd, fw, fh, mx * fw / roshar.width() - 0.5, mz * fh / roshar.height() - 0.5, width);
    }

    /**
     * Shadesmar map position to physical map position: the coarse inverse table's answer, refined with a few Newton
     * steps against the forward table so the two directions agree (where Shadesmar is most compressed one inverse cell
     * covers ~20 Roshar pixels; refined, a round trip comes back within 0.1 pixel, a few blocks).
     */
    public double[] toPhysicalMap(double sx, double sz) {
        double[] p = lookup(inv, iw, ih, sx * iw / width - 0.5, sz * ih / height - 0.5, roshar.width());
        double px = p[0];
        double pz = p[1];
        int rw = roshar.width();
        for (int it = 0; it < 6; it++) {
            double[] f = toShadesmarMap(px, pz);
            double ex = wrapDiff(sx, f[0], width);
            double ez = sz - f[1];
            if (Math.abs(ex) + Math.abs(ez) < 1e-4) {
                break;
            }
            double h = 0.5;
            double[] a = toShadesmarMap((px + h) % rw, pz);
            double[] b = toShadesmarMap(px, pz + h);
            double j11 = wrapDiff(a[0], f[0], width) / h;
            double j21 = (a[1] - f[1]) / h;
            double j12 = wrapDiff(b[0], f[0], width) / h;
            double j22 = (b[1] - f[1]) / h;
            double det = j11 * j22 - j12 * j21;
            if (Math.abs(det) < 1e-9) {
                break;
            }
            px = Math.floorMod((long) Math.floor((px + (j22 * ex - j12 * ez) / det) * 1024), (long) rw * 1024) / 1024.0;
            pz = Mth.clamp(pz + (-j21 * ex + j11 * ez) / det, 0, roshar.height());
        }
        return new double[] {px, pz};
    }

    /** a - b on a circle of the given size, in (-size/2, size/2]. */
    private static double wrapDiff(double a, double b, double size) {
        double d = ((a - b) % size + size) % size;
        return d > size / 2 ? d - size : d;
    }

    /** Bilinear lookup in a table of (x, z) pairs; x wraps round {@code wrap}, so it is averaged on a circle. */
    private static double[] lookup(float[] t, int w, int h, double fx, double fz, int wrap) {
        int x0 = Mth.floor(fx);
        int z0 = Mth.floor(fz);
        double ax = fx - x0;
        double az = fz - z0;
        double cs = 0, sn = 0, zz = 0;
        for (int k = 0; k < 4; k++) {
            int xi = Math.floorMod(x0 + (k & 1), w);
            int zi = Mth.clamp(z0 + (k >> 1), 0, h - 1);
            double wgt = ((k & 1) == 0 ? 1 - ax : ax) * ((k >> 1) == 0 ? 1 - az : az);
            int i = (zi * w + xi) * 2;
            double a = t[i] / wrap * 2 * Math.PI;
            cs += Math.cos(a) * wgt;
            sn += Math.sin(a) * wgt;
            zz += t[i + 1] * wgt;
        }
        double x = Math.atan2(sn, cs) / (2 * Math.PI) * wrap;
        return new double[] {Math.floorMod((long) Math.floor(x * 1024), (long) wrap * 1024) / 1024.0, zz};
    }

    public double mapX(double blockX) {
        return blockX / roshar.blocksPerPixel() + originX;
    }

    public double mapZ(double blockZ) {
        return blockZ / roshar.blocksPerPixel() + originZ;
    }

    public double blockX(double mapX) {
        double m = Math.floorMod((long) Math.floor(mapX * 1024), (long) width * 1024) / 1024.0;
        return (m - originX) * roshar.blocksPerPixel();
    }

    public double blockZ(double mapZ) {
        return (mapZ - originZ) * roshar.blocksPerPixel();
    }

    public int biomeIndexAt(int blockX, int blockZ) {
        int bpp = roshar.blocksPerPixel();
        int px = Math.floorMod((int) Math.floor((double) blockX / bpp + originX), width);
        int pz = Mth.clamp((int) Math.floor((double) blockZ / bpp + originZ), 0, height - 1);
        return biomes[pz * width + px] & 0xFF;
    }

    /**
     * The ground's height: obsidian a few blocks over the bead line where Roshar has sea; under the beads, a floor as
     * deep as the land above it was high (Roshar's height, compressed), so the ranges lie under deep bead seas.
     */
    public double groundAt(double blockX, double blockZ) {
        int sea = roshar.seaLevel();
        Entry e = entries.get(biomeIndexAt(Mth.floor(blockX), Mth.floor(blockZ)));
        if (!e.beads()) {
            return sea + obsidianHeight + obsidianVariation * noise.sample(blockX - seamX(), blockZ);
        }
        double[] p = toPhysicalMap(mapX(blockX), mapZ(blockZ));
        double yPhysical = roshar.groundAtMap(p[0], p[1]);
        double depth = HeightMapping.toShadesmar(Math.max(yPhysical, sea), sea, hv) - sea + beadMinDepth;
        return sea - depth;
    }
}
