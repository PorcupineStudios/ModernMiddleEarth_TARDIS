package com.porcupinestudios.lotrport.world.map;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;

/**
 * Where trees stop growing on the mountains (map.json {@code treeline}, converter/terrain_rules.py): a height that falls
 * with latitude, from {@code latitude} (pairs of block z and y, read between), wandered {@code jitter} blocks by a
 * seeded noise. Trees thin out over the {@code fade} blocks under it; over it, for {@code krummholz} blocks, only
 * stunted wind-bent shrubs grow; higher up nothing (alpine meadows, then scree and snow). Read by
 * {@code world/feature/TemplateTreeFeature} (every tree) and the placement filter {@code lotr_port:treeline_band}.
 */
public final class Treeline {
    private final double[] zs;
    private final double[] ys;
    private final double fade;
    private final double krummholz;
    private final double jitter;

    Treeline(JsonObject o) {
        if (o == null) {
            zs = new double[] { 0 };
            ys = new double[] { 10000 };
            fade = 0;
            krummholz = 0;
            jitter = 0;
            return;
        }
        JsonArray lat = o.getAsJsonArray("latitude");
        zs = new double[lat.size()];
        ys = new double[lat.size()];
        for (int i = 0; i < zs.length; i++) {
            zs[i] = lat.get(i).getAsJsonArray().get(0).getAsDouble();
            ys[i] = lat.get(i).getAsJsonArray().get(1).getAsDouble();
        }
        fade = o.get("fade").getAsDouble();
        krummholz = o.get("krummholz").getAsDouble();
        jitter = o.get("jitter").getAsDouble();
    }

    /** The treeline's height (y) at a column. */
    public double at(int x, int z) {
        double y;
        if (z <= zs[0]) {
            y = ys[0];
        } else if (z >= zs[zs.length - 1]) {
            y = ys[ys.length - 1];
        } else {
            int i = 0;
            while (z > zs[i + 1]) {
                i++;
            }
            double t = (z - zs[i]) / (zs[i + 1] - zs[i]);
            y = ys[i] + (ys[i + 1] - ys[i]) * t;
        }
        return y + jitter * MiddleEarthMap.valueNoise(x / 90.0, z / 90.0,
                MiddleEarthMap.mixHash(MiddleEarthMap.seed() ^ 0x54524545L));
    }

    public double fade() {
        return fade;
    }

    public double krummholz() {
        return krummholz;
    }

    /** What may grow at a height: 0 a tree, 1 a stunted shrub, 2 nothing; {@code roll} in [0, 1) thins the fade. */
    public int verdict(int x, int y, int z, double roll) {
        double line = at(x, z);
        if (y > line + krummholz) {
            return 2;
        }
        if (y > line) {
            return 1;
        }
        if (fade > 0 && y > line - fade && roll < (y - (line - fade)) / fade * 0.8) {
            return roll < 0.25 ? 1 : 2; // thinning towards the line: fewer trees, some shrubs
        }
        return 0;
    }
}
