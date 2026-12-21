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
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/**
 * Shadesmar, the Cognitive Realm, as a cartogram of attention ({@code tools/shadesmar_warp.py}): where people live it
 * is close to 1:1 with Roshar, and the emptier the land the more it shrinks, so the far ocean and the poles are a short
 * walk. Physical land is a sea of glass beads, physical sea is obsidian ground. Two tables
 * ({@code shadesmar_warp.bin}) take a map position across in either direction; heights cross with
 * {@link HeightMapping}.
 *
 * <p>Shadesmar does not wrap (Aaron 2026-12-19; canon: the Cognitive Realm is flat but distorted, and you can walk from
 * one planet to the next). It is one bounded patch, cut at its own map x 0, which lies in Roshar's far ocean. Its edges
 * are Expanses: within {@code beyond.band_pixels} past the patch the edge's land carries on (bead seas there turn to
 * shore), and past that lies the dark obsidian plain between worlds ({@code beyond.biome}), endlessly, where other
 * systems' Shadesmar will go later. Roshar still wraps, so two Shadesmar edges far apart meet in the Physical.
 *
 * <p><b>The one mapping between the realms</b> is {@link #toShadesmar} and {@link #toRoshar} (block positions, heights
 * included). Everything that crosses between Roshar and Shadesmar calls only those; nothing keeps its own copy.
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
    private final int beyondIndex;
    private final int shoreIndex;
    private final double bandPixels;
    private final PeriodicNoise noise;

    public static ShadesmarMap get() {
        ShadesmarMap m = instance;
        if (m == null) {
            synchronized (ShadesmarMap.class) {
                if (instance == null) {
                    instance = new ShadesmarMap(RosharMap.get());
                    StormlightArchive.LOG.info("Shadesmar map {}x{}: {} blocks edge to edge, {}% of Roshar's round",
                            instance.width, instance.height, instance.span(),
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
        // past the patch's edges: the Expanses' band, then the plain between worlds (not painted, so added here)
        JsonObject beyond = json.getAsJsonObject("beyond");
        this.bandPixels = beyond.get("band_pixels").getAsDouble();
        ResourceLocation shore = ResourceLocation.parse(beyond.get("shore_biome").getAsString());
        int si = -1;
        for (int i = 0; i < list.size(); i++) {
            if (list.get(i).biome().equals(shore)) {
                si = i;
            }
        }
        if (si < 0) {
            throw new IllegalStateException("Shadesmar's beyond.shore_biome is not in its legend: " + shore);
        }
        this.shoreIndex = si;
        this.beyondIndex = list.size();
        list.add(new Entry(ResourceLocation.parse(beyond.get("biome").getAsString()), false));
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
        double[] o = toShadesmarMap(roshar.mapAt(0, 0)[0], roshar.mapAt(0, 0)[1]);
        this.originX = o[0];
        this.originZ = o[1];
        JsonObject n = roshar.json().getAsJsonObject("noise");
        // the period no longer matters (Shadesmar doesn't loop); kept so the ground on the patch is as it was
        this.noise = new PeriodicNoise(n.get("seed").getAsLong() + 1, span(), 48, 2);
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

    /** Blocks from Shadesmar's west edge to its east edge (it is a flat patch, not a loop). */
    public int span() {
        return width * roshar.blocksPerPixel();
    }

    /** World x of Shadesmar's west edge (map x 0, the cut in Roshar's far ocean); the east edge is {@link #span()} on. */
    public double westEdgeX() {
        return -originX * roshar.blocksPerPixel();
    }

    /** Whether a world column lies on Roshar's Shadesmar, not out in the Expanses' band or the plain between worlds. */
    public boolean onPatch(double blockX, double blockZ) {
        double mx = mapX(blockX);
        double mz = mapZ(blockZ);
        return mx >= 0 && mx < width && mz >= 0 && mz < height;
    }

    // ------------------------------------------------------------------ the mapping between the realms

    /**
     * Roshar to Shadesmar: a Roshar block position (anywhere on the cube-sphere, any copy of the looping row) to the matching Shadesmar block position, its height through {@link HeightMapping}. Always on the patch.
     */
    public Vec3 toShadesmar(double x, double y, double z) {
        double[] m = roshar.mapAt(x, z);
        double[] s = toShadesmarMap(m[0], Mth.clamp(m[1], 0, roshar.height()));
        return new Vec3(blockX(s[0]), HeightMapping.toShadesmar(y, roshar.seaLevel(), hv), blockZ(s[1]));
    }

    /**
     * Shadesmar to Roshar: a Shadesmar block position to the matching Roshar block position (x in the first copy east of
     * Roshar's seam), its height through {@link HeightMapping}. Null off the patch: nothing in the Physical matches the
     * Expanses' band or the plain between worlds.
     */
    @Nullable
    public Vec3 toRoshar(double x, double y, double z) {
        if (!onPatch(x, z)) {
            return null;
        }
        double[] p = toPhysicalMap(mapX(x), mapZ(z));
        double[] b = roshar.blockAt(p[0], p[1]);
        return new Vec3(b[0], HeightMapping.toPhysical(y, roshar.seaLevel(), hv), b[1]);
    }

    public double hv() {
        return hv;
    }

    /** Physical map position (Roshar map pixels, x wraps) to Shadesmar map position, x in [0, width). */
    private double[] toShadesmarMap(double mx, double mz) {
        return lookup(fwd, fw, fh, mx * fw / roshar.width() - 0.5, mz * fh / roshar.height() - 0.5, width, true);
    }

    /**
     * Shadesmar map position to physical map position: the coarse inverse table's answer, refined with a few Newton
     * steps against the forward table so the two directions agree (where Shadesmar is most compressed one inverse cell
     * covers ~20 Roshar pixels; refined, a round trip comes back within 0.1 pixel, a few blocks). Shadesmar doesn't wrap,
     * so a position is held to the patch first.
     */
    private double[] toPhysicalMap(double sx, double sz) {
        sx = Mth.clamp(sx, 0, Math.nextDown((double) width));
        sz = Mth.clamp(sz, 0, height);
        double[] p = lookup(inv, iw, ih, sx * iw / width - 0.5, sz * ih / height - 0.5, roshar.width(), false);
        double px = p[0];
        double pz = p[1];
        int rw = roshar.width();
        for (int it = 0; it < 6; it++) {
            double[] f = toShadesmarMap(px, pz);
            // the forward answer is on a circle (the tables were made on one): near the cut it can be just past the
            // other edge, so compare round it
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

    /**
     * Bilinear lookup in a table of (x, z) pairs. The answer's x wraps round {@code wrap}, so it is averaged on a circle.
     * The table's own x wraps when {@code wrapInput} (Roshar, a globe) and is held at its edges otherwise (Shadesmar).
     */
    private static double[] lookup(float[] t, int w, int h, double fx, double fz, int wrap, boolean wrapInput) {
        int x0 = Mth.floor(fx);
        int z0 = Mth.floor(fz);
        double ax = fx - x0;
        double az = fz - z0;
        double cs = 0, sn = 0, zz = 0;
        for (int k = 0; k < 4; k++) {
            int xi = wrapInput ? Math.floorMod(x0 + (k & 1), w) : Mth.clamp(x0 + (k & 1), 0, w - 1);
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

    /** World x of a Shadesmar map x (no wrap: map x below 0 or past the width is off the patch). */
    public double blockX(double mapX) {
        return (mapX - originX) * roshar.blocksPerPixel();
    }

    public double blockZ(double mapZ) {
        return (mapZ - originZ) * roshar.blocksPerPixel();
    }

    /**
     * The biome at a column: the painted map on the patch; past its edges, within the band, the nearest edge pixel's
     * (bead seas turned to shore, so the beads stop at the cut); past the band, the plain between worlds.
     */
    public int biomeIndexAt(int blockX, int blockZ) {
        int bpp = roshar.blocksPerPixel();
        double mx = (double) blockX / bpp + originX;
        double mz = (double) blockZ / bpp + originZ;
        int px = (int) Math.floor(mx);
        int pz = (int) Math.floor(mz);
        if (px >= 0 && px < width && pz >= 0 && pz < height) {
            return biomes[pz * width + px] & 0xFF;
        }
        double out = Math.max(Math.max(-mx, mx - width), Math.max(-mz, mz - height));
        if (out >= bandPixels) {
            return beyondIndex;
        }
        int edge = biomes[Mth.clamp(pz, 0, height - 1) * width + Mth.clamp(px, 0, width - 1)] & 0xFF;
        return entries.get(edge).beads() ? shoreIndex : edge;
    }

    /** The biome past the band: the dark plain between worlds. */
    public ResourceLocation beyondBiome() {
        return entries.get(beyondIndex).biome();
    }

    /**
     * The ground's height: obsidian a few blocks over the bead line where Roshar has sea; under the beads, a floor as
     * deep as the land above it was high (Roshar's height, compressed), so the ranges lie under deep bead seas.
     */
    public double groundAt(double blockX, double blockZ) {
        int sea = roshar.seaLevel();
        Entry e = entries.get(biomeIndexAt(Mth.floor(blockX), Mth.floor(blockZ)));
        if (!e.beads()) {
            return sea + obsidianHeight + obsidianVariation * noise.sample(blockX - westEdgeX(), blockZ);
        }
        double[] p = toPhysicalMap(mapX(blockX), mapZ(blockZ));
        double yPhysical = roshar.groundAtMap(p[0], p[1]);
        double depth = HeightMapping.toShadesmar(Math.max(yPhysical, sea), sea, hv) - sea + beadMinDepth;
        return sea - depth;
    }
}
