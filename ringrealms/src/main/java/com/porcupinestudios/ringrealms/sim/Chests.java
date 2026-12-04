package com.porcupinestudios.ringrealms.sim;

import com.porcupinestudios.ringrealms.RingRealms;
import com.porcupinestudios.ringrealms.def.Defs;
import com.porcupinestudios.ringrealms.state.Colony;
import com.porcupinestudios.ringrealms.state.Room;
import com.porcupinestudios.ringrealms.state.Site;
import com.porcupinestudios.ringrealms.state.Stock;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;

/**
 * Real chests for the colony's goods. A workplace's chest (or barrel) is one in its room, inside or beside its fence,
 * or beside its plaque; the storehouse's are those in Storehouse rooms and beside the Town Hall. While a chest is
 * loaded it shows its depot's goods ({@link Logistics}); what a player puts in or takes out is read back into the
 * depot, and a chest broken open counts as emptied. Items with anything special about them (names, enchantments) are
 * the player's and are left alone. What each chest last showed is saved, so nothing is counted twice after a restart.
 */
public final class Chests {
    public static final ResourceLocation STOREHOUSE = RingRealms.id("storehouse");

    private record Found(List<BlockPos> chests, long at) {}

    private static final Map<String, Found> FOUND = new HashMap<>();

    private Chests() {}

    private static boolean chest(BlockEntity be) {
        return be instanceof ChestBlockEntity || be instanceof BarrelBlockEntity;
    }

    /** The loaded chests of a place (by {@link Logistics} key), found again every so often. */
    public static List<BlockPos> of(ServerLevel level, Colony colony, String key) {
        String k = colony.id() + "|" + key;
        long now = level.getGameTime();
        Found f = FOUND.get(k);
        if (f != null && now - f.at() < 200 && f.chests().stream().allMatch(p -> !level.isLoaded(p)
                || chest(level.getBlockEntity(p)))) {
            return f.chests();
        }
        List<BlockPos> out = new ArrayList<>(find(level, colony, key));
        FOUND.put(k, new Found(out, now));
        return out;
    }

    /** Forgets where chests were (places changed, or a test ended). */
    public static void forget(Colony colony) {
        String prefix = colony.id() + "|";
        FOUND.keySet().removeIf(k -> k.startsWith(prefix));
    }

    private static void scan(ServerLevel level, BlockPos a, BlockPos b, Set<BlockPos> out) {
        for (BlockPos p : BlockPos.betweenClosed(a, b)) {
            if (level.isLoaded(p) && chest(level.getBlockEntity(p))) {
                out.add(p.immutable());
            }
        }
    }

    private static Set<BlockPos> find(ServerLevel level, Colony colony, String key) {
        Set<BlockPos> out = new LinkedHashSet<>();
        if (key.equals(Logistics.STORE)) {
            for (Room r : colony.openRooms()) {
                if (r.type().equals(STOREHOUSE)) {
                    scan(level, r.min(), r.max(), out);
                }
            }
            int rad = Defs.settings().logistics().hallRadius();
            scan(level, colony.hall().offset(-rad, -1, -rad), colony.hall().offset(rad, 2, rad), out);
            return out;
        }
        Room room = Logistics.room(colony, key);
        if (room != null) {
            scan(level, room.min(), room.max(), out);
            return out;
        }
        Site site = Logistics.site(colony, key);
        if (site == null) {
            return out;
        }
        Set<Long> columns = new HashSet<>();
        for (int i = 0; i < site.cells.size(); i++) {
            BlockPos c = site.cell(i);
            columns.add(BlockPos.asLong(c.getX(), 0, c.getZ()));
        }
        for (int i = 0; i < site.cells.size(); i++) {
            BlockPos c = site.cell(i);
            scan(level, c.below(), c.above(2), out);
            for (Direction d : Direction.Plane.HORIZONTAL) {
                // just outside the fence: the fence itself, then one more
                for (int step = 1; step <= 2; step++) {
                    BlockPos o = c.relative(d, step);
                    if (!columns.contains(BlockPos.asLong(o.getX(), 0, o.getZ()))) {
                        scan(level, o.below(), o.above(2), out);
                    }
                }
            }
        }
        scan(level, site.marker.offset(-1, -1, -1), site.marker.offset(1, 1, 1), out);
        return out;
    }

    /** Stacks the place's chests hold, or -1 when it has none loaded. */
    public static int slots(ServerLevel level, Colony colony, String key) {
        int n = 0;
        boolean any = false;
        for (BlockPos p : of(level, colony, key)) {
            if (level.isLoaded(p) && level.getBlockEntity(p) instanceof Container c) {
                n += c.getContainerSize();
                any = true;
            }
        }
        return any ? n : -1;
    }

    private static boolean plain(ItemStack s) {
        return !s.isEmpty() && s.getComponentsPatch().isEmpty();
    }

    private static String shownKey(BlockPos p) {
        return Long.toString(p.asLong());
    }

    /** Matches every loaded chest of the colony with its depot: the player's changes in, the depot's goods out. */
    public static void sync(ServerLevel level, Colony colony) {
        List<String> keys = new ArrayList<>();
        keys.add(Logistics.STORE);
        keys.addAll(Logistics.places(colony));
        Set<String> live = new HashSet<>();
        for (String key : keys) {
            List<BlockPos> chests = of(level, colony, key);
            Stock stock = Logistics.stock(colony, key);
            List<Container> loaded = new ArrayList<>();
            for (BlockPos p : chests) {
                if (level.isLoaded(p) && level.getBlockEntity(p) instanceof Container c) {
                    loaded.add(c);
                    live.add(shownKey(p));
                    // what the player did since the chest was last written
                    Stock shown = colony.depots.shown.get(shownKey(p));
                    Map<ResourceLocation, Integer> now = counts(c);
                    Map<ResourceLocation, Integer> was = shown == null ? Map.of() : shown.view();
                    Set<ResourceLocation> items = new HashSet<>(now.keySet());
                    items.addAll(was.keySet());
                    for (ResourceLocation item : items) {
                        int d = now.getOrDefault(item, 0) - was.getOrDefault(item, 0);
                        if (d > 0) {
                            stock.add(item, d);
                        } else if (d < 0) {
                            stock.take(item, -d);
                        }
                    }
                }
            }
            if (!loaded.isEmpty()) {
                write(colony, stock, chests, loaded, level);
            }
        }
        // a chest that is gone (broken, so its items dropped): what it showed has left the depot
        for (var it = colony.depots.shown.entrySet().iterator(); it.hasNext();) {
            var e = it.next();
            if (live.contains(e.getKey())) {
                continue;
            }
            BlockPos p = BlockPos.of(Long.parseLong(e.getKey()));
            if (level.isLoaded(p) && !chest(level.getBlockEntity(p))) {
                String owner = colony.depots.shownBy.get(e.getKey());
                if (owner != null) {
                    Stock stock = Logistics.stock(colony, owner);
                    e.getValue().view().forEach(stock::take);
                }
                colony.depots.shownBy.remove(e.getKey());
                it.remove();
            }
        }
    }

    private static Map<ResourceLocation, Integer> counts(Container c) {
        Map<ResourceLocation, Integer> out = new HashMap<>();
        for (int i = 0; i < c.getContainerSize(); i++) {
            ItemStack s = c.getItem(i);
            if (plain(s)) {
                out.merge(BuiltInRegistries.ITEM.getKey(s.getItem()), s.getCount(), Integer::sum);
            }
        }
        return out;
    }

    /** Fills the chests with the depot's goods (most first), around the player's own items. */
    private static void write(Colony colony, Stock stock, List<BlockPos> chests, List<Container> loaded,
            ServerLevel level) {
        List<Map.Entry<ResourceLocation, Integer>> goods = new ArrayList<>(stock.view().entrySet());
        goods.sort(Map.Entry.<ResourceLocation, Integer>comparingByValue().reversed());
        int g = 0;
        int left = goods.isEmpty() ? 0 : goods.get(0).getValue();
        for (BlockPos p : chests) {
            if (!level.isLoaded(p) || !(level.getBlockEntity(p) instanceof Container c)) {
                continue;
            }
            Stock shown = new Stock();
            boolean changed = false;
            for (int i = 0; i < c.getContainerSize(); i++) {
                ItemStack old = c.getItem(i);
                if (!old.isEmpty() && !plain(old)) {
                    continue; // the player's own
                }
                ItemStack put = ItemStack.EMPTY;
                while (g < goods.size() && left <= 0) {
                    g++;
                    left = g < goods.size() ? goods.get(g).getValue() : 0;
                }
                if (g < goods.size()) {
                    var item = BuiltInRegistries.ITEM.get(goods.get(g).getKey());
                    int n = Math.min(left, new ItemStack(item).getMaxStackSize());
                    put = new ItemStack(item, n);
                    left -= n;
                    shown.add(goods.get(g).getKey(), n);
                }
                if (!ItemStack.matches(old, put)) {
                    c.setItem(i, put);
                    changed = true;
                }
            }
            if (changed) {
                c.setChanged();
            }
            colony.depots.shown.put(shownKey(p), shown);
        }
        for (BlockPos p : chests) {
            colony.depots.shownBy.put(shownKey(p), keyOf(colony, stock));
        }
    }

    private static String keyOf(Colony colony, Stock stock) {
        if (stock == colony.stock) {
            return Logistics.STORE;
        }
        for (var e : colony.depots.stores.entrySet()) {
            if (e.getValue() == stock) {
                return e.getKey();
            }
        }
        return Logistics.STORE;
    }
}
