package com.porcupinestudios.ringrealms.state;

import com.mojang.serialization.Codec;
import java.util.Map;
import java.util.TreeMap;
import net.minecraft.resources.ResourceLocation;

/**
 * Goods by item id: the colony's stores (its storehouse) or one workplace's depot ({@code sim/Logistics}). Real chests
 * mirror them ({@code sim/Chests}).
 */
public final class Stock {
    public static final Codec<Stock> CODEC = Codec.unboundedMap(ResourceLocation.CODEC, Codec.INT)
            .xmap(Stock::new, s -> s.items);

    private final Map<ResourceLocation, Integer> items = new TreeMap<>();
    /** Bumped on every change (not saved): chests are written again only when it moved. */
    private int version;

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
        version++;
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
        if (t > 0) {
            version++;
        }
        return t;
    }

    public int version() {
        return version;
    }

    /** All the items, counted. */
    public int total() {
        long n = 0;
        for (int v : items.values()) {
            n += v;
        }
        return (int) Math.min(Integer.MAX_VALUE, n);
    }

    public boolean isEmpty() {
        return items.isEmpty();
    }

    public Map<ResourceLocation, Integer> view() {
        return java.util.Collections.unmodifiableMap(items);
    }
}
