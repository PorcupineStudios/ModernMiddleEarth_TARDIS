package com.porcupinestudios.lotrport.world.delve;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * A canvas in memory over a box (the {@link MemoryCanvas} rules: unwritten blocks are rock below the ground's height),
 * kept as one array of block ids so a whole goblin town (millions of carved blocks) fits in a few megabytes.
 */
final class BoxCanvas implements Canvas {
    final int x0;
    final int y0;
    final int z0;
    final int sx;
    final int sy;
    final int sz;
    private final Ground ground;
    private final short[] ids;
    private final List<Mat> mats = new ArrayList<>();
    private final Map<Mat, Short> index = new HashMap<>();

    BoxCanvas(int x0, int y0, int z0, int x1, int y1, int z1, Ground ground) {
        this.x0 = x0;
        this.y0 = y0;
        this.z0 = z0;
        this.sx = x1 - x0 + 1;
        this.sy = y1 - y0 + 1;
        this.sz = z1 - z0 + 1;
        this.ground = ground;
        this.ids = new short[sx * sy * sz];
        mats.add(null);
    }

    private int at(int x, int y, int z, boolean check) {
        int i = x - x0;
        int j = y - y0;
        int k = z - z0;
        if (i < 0 || j < 0 || k < 0 || i >= sx || j >= sy || k >= sz) {
            return -1;
        }
        return (i * sz + k) * sy + j;
    }

    @Override
    public int minX() {
        return x0;
    }

    @Override
    public int maxX() {
        return x0 + sx - 1;
    }

    @Override
    public int minZ() {
        return z0;
    }

    @Override
    public int maxZ() {
        return z0 + sz - 1;
    }

    @Override
    public int minY() {
        return y0;
    }

    @Override
    public int maxY() {
        return y0 + sy - 1;
    }

    @Override
    public void set(int x, int y, int z, Mat mat) {
        int i = at(x, y, z, true);
        if (i < 0 || mat == Mat.KEEP) {
            return;
        }
        Short id = index.get(mat);
        if (id == null) {
            id = (short) mats.size();
            mats.add(mat);
            index.put(mat, id);
        }
        ids[i] = id;
    }

    /** What the delve wrote there, null if nothing (or outside the box). */
    Mat get(int x, int y, int z) {
        int i = at(x, y, z, false);
        return i < 0 ? null : mats.get(ids[i]);
    }

    @Override
    public boolean solid(int x, int y, int z) {
        Mat m = get(x, y, z);
        return m != null ? !m.isAir() && !m.id.contains("water") && !m.id.contains("lava") : y < ground.height(x, z);
    }

    @Override
    public void template(String id, int rotation, int x, int y, int z) {}
}
