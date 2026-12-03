package com.porcupinestudios.ringrealms.state;

import com.mojang.serialization.Codec;
import java.util.Map;
import java.util.TreeMap;
import net.minecraft.resources.ResourceLocation;

/** The colony's goods by item id. (Phase 1 keeps them as counts at the Hall; physical stores and hauling come next.) */
public final class Stock {
    public static final Codec<Stock> CODEC = Codec.unboundedMap(ResourceLocation.CODEC, Codec.INT)
            .xmap(Stock::new, s -> s.items);

    private final Map<ResourceLocation, Integer> items = new TreeMap<>();

    public Stock() {}

    private Stock(Map<ResourceLocation, Integer> from) {
        from.forEach((k, v) -> {
            if (v > 0) {
                items.put(k, v);
            }
        });
    }

    public int count(ResourceLocation item) {
        return items.getOrDefault(item, 0);
    }

    public void add(ResourceLocation item, int n) {
        if (n <= 0) {
            return;
        }
        items.merge(item, n, (a, b) -> (int) Math.min(Integer.MAX_VALUE, (long) a + b));
    }

    /** Takes up to {@code n}; returns how many were taken. */
    public int take(ResourceLocation item, int n) {
        int have = count(item);
        int t = Math.min(have, Math.max(0, n));
        if (t == have) {
            items.remove(item);
        } else if (t > 0) {
            items.put(item, have - t);
        }
        return t;
    }

    public Map<ResourceLocation, Integer> view() {
        return java.util.Collections.unmodifiableMap(items);
    }
}
