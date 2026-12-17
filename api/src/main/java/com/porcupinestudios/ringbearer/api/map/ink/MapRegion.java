package com.porcupinestudios.ringbearer.api.map.ink;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;

/**
 * What a client has seen of one 512 x 512 block region: per column the surface height, the colour of the top block
 * (the bed under water), the water's depth, the biome and the block. Only the world's facts: the style is applied
 * when a tile is drawn ({@link TileShader}), so changing style never rescans. Saved per world and dimension as NBT
 * with a {@code dataVersion}. Not thread safe: the client's main thread writes it, and tiles are built from copies.
 */
public final class MapRegion {
    public static final int SHIFT = 9;
    public static final int SIZE = 1 << SHIFT;
    public static final int AREA = SIZE * SIZE;
    public static final int CHUNKS = SIZE / 16;
    /** Height of a column never seen. */
    public static final short UNKNOWN = Short.MIN_VALUE;
    public static final int DATA_VERSION = 1;

    public final int rx;
    public final int rz;
    final short[] height = new short[AREA];
    final int[] color = new int[AREA];
    final byte[] water = new byte[AREA];
    final short[] biome = new short[AREA];
    final short[] block = new short[AREA];
    final long[] explored = new long[CHUNKS * CHUNKS / 64];
    private final List<ResourceLocation> biomes = new ArrayList<>();
    private final Map<ResourceLocation, Short> biomeIndex = new HashMap<>();
    private final List<ResourceLocation> blocks = new ArrayList<>();
    private final Map<ResourceLocation, Short> blockIndex = new HashMap<>();
    private boolean dirty;
    private int changes;

    public MapRegion(int rx, int rz) {
        this.rx = rx;
        this.rz = rz;
        java.util.Arrays.fill(height, UNKNOWN);
    }

    public static long key(int rx, int rz) {
        return (long) rx << 32 | (rz & 0xFFFFFFFFL);
    }

    public static int keyX(long key) {
        return (int) (key >> 32);
    }

    public static int keyZ(long key) {
        return (int) key;
    }

    public long key() {
        return key(rx, rz);
    }

    /** Sets one column (local x, z in 0..511). Height {@link #UNKNOWN} forgets it. */
    public void set(int lx, int lz, int surfaceY, int argb, int waterDepth, ResourceLocation biomeId,
            ResourceLocation blockId) {
        int i = lz << SHIFT | lx;
        short h = (short) Math.max(Short.MIN_VALUE + 1, Math.min(Short.MAX_VALUE, surfaceY));
        byte w = (byte) Math.min(255, Math.max(0, waterDepth));
        short b = biomeId == null ? -1 : index(biomes, biomeIndex, biomeId);
        short k = blockId == null ? -1 : index(blocks, blockIndex, blockId);
        if (height[i] != h || color[i] != argb || water[i] != w || biome[i] != b || block[i] != k) {
            height[i] = h;
            color[i] = argb;
            water[i] = w;
            biome[i] = b;
            block[i] = k;
            dirty = true;
            changes++;
        }
    }

    private static short index(List<ResourceLocation> list, Map<ResourceLocation, Short> index, ResourceLocation id) {
        Short s = index.get(id);
        if (s == null) {
            s = (short) list.size();
            list.add(id);
            index.put(id, s);
        }
        return s;
    }

    /** Marks a chunk (local chunk x, z in 0..31) as explored. */
    public void explore(int lcx, int lcz) {
        int bit = lcz * CHUNKS + lcx;
        long before = explored[bit >> 6];
        explored[bit >> 6] |= 1L << (bit & 63);
        if (before != explored[bit >> 6]) {
            dirty = true;
            changes++;
        }
    }

    public boolean explored(int lcx, int lcz) {
        int bit = lcz * CHUNKS + lcx;
        return (explored[bit >> 6] >>> (bit & 63) & 1) != 0;
    }

    public boolean anyExplored() {
        for (long l : explored) {
            if (l != 0) {
                return true;
            }
        }
        return false;
    }

    public int height(int lx, int lz) {
        return height[lz << SHIFT | lx];
    }

    public int color(int lx, int lz) {
        return color[lz << SHIFT | lx];
    }

    public int water(int lx, int lz) {
        return water[lz << SHIFT | lx] & 0xFF;
    }

    public ResourceLocation biome(int lx, int lz) {
        short b = biome[lz << SHIFT | lx];
        return b < 0 ? null : biomes.get(b);
    }

    public ResourceLocation block(int lx, int lz) {
        short b = block[lz << SHIFT | lx];
        return b < 0 ? null : blocks.get(b);
    }

    public List<ResourceLocation> biomes() {
        return biomes;
    }

    /** Raises each change; a tile drawn at an older count is out of date. */
    public int changes() {
        return changes;
    }

    public boolean dirty() {
        return dirty;
    }

    public void clean() {
        dirty = false;
    }

    /** A copy to save off the main thread. */
    public CompoundTag save() {
        CompoundTag t = new CompoundTag();
        t.putInt("dataVersion", DATA_VERSION);
        t.putInt("x", rx);
        t.putInt("z", rz);
        int[] h = new int[AREA];
        int[] bb = new int[AREA];
        for (int i = 0; i < AREA; i++) {
            h[i] = height[i];
            bb[i] = (biome[i] & 0xFFFF) << 16 | (block[i] & 0xFFFF);
        }
        t.putIntArray("height", h);
        t.putIntArray("color", color.clone());
        t.putByteArray("water", water.clone());
        t.putIntArray("biomeBlock", bb);
        t.putLongArray("explored", explored.clone());
        t.put("biomes", names(biomes));
        t.put("blocks", names(blocks));
        return t;
    }

    private static ListTag names(List<ResourceLocation> ids) {
        ListTag l = new ListTag();
        for (ResourceLocation id : ids) {
            l.add(StringTag.valueOf(id.toString()));
        }
        return l;
    }

    /** Reads a saved region; null if it's from a newer version than this one knows or isn't whole. */
    public static MapRegion load(CompoundTag t) {
        int version = t.getInt("dataVersion");
        if (version < 1 || version > DATA_VERSION) {
            return null;
        }
        MapRegion r = new MapRegion(t.getInt("x"), t.getInt("z"));
        int[] h = t.getIntArray("height");
        int[] c = t.getIntArray("color");
        byte[] w = t.getByteArray("water");
        int[] bb = t.getIntArray("biomeBlock");
        long[] ex = t.getLongArray("explored");
        if (h.length != AREA || c.length != AREA || w.length != AREA || bb.length != AREA || ex.length != r.explored.length) {
            return null;
        }
        readNames(t.getList("biomes", Tag.TAG_STRING), r.biomes, r.biomeIndex);
        readNames(t.getList("blocks", Tag.TAG_STRING), r.blocks, r.blockIndex);
        for (int i = 0; i < AREA; i++) {
            r.height[i] = (short) h[i];
            r.biome[i] = (short) (bb[i] >>> 16);
            r.block[i] = (short) bb[i];
        }
        System.arraycopy(c, 0, r.color, 0, AREA);
        System.arraycopy(w, 0, r.water, 0, AREA);
        System.arraycopy(ex, 0, r.explored, 0, ex.length);
        return r;
    }

    private static void readNames(ListTag l, List<ResourceLocation> list, Map<ResourceLocation, Short> index) {
        for (int i = 0; i < l.size(); i++) {
            ResourceLocation id = ResourceLocation.tryParse(l.getString(i));
            if (id == null) {
                id = ResourceLocation.withDefaultNamespace("air");
            }
            list.add(id);
            index.putIfAbsent(id, (short) i);
        }
    }
}
