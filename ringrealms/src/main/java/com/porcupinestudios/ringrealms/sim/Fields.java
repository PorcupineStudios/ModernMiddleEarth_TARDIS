package com.porcupinestudios.ringrealms.sim;

import com.porcupinestudios.ringrealms.def.CropDef;
import com.porcupinestudios.ringrealms.def.Defs;
import com.porcupinestudios.ringrealms.def.SiteTypeDef;
import com.porcupinestudios.ringrealms.state.Colony;
import com.porcupinestudios.ringrealms.state.Site;
import com.porcupinestudios.ringrealms.state.Stock;
import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.Optional;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.FarmBlock;
import net.minecraft.world.level.block.SaplingBlock;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Farms and forestries worked for real, by bodies and by the simulation alike: crops are reaped for their own drops
 * and sown again from the stores, trees are felled log by log (and their leaves, for saplings) and saplings planted.
 * While nobody is near, the work is owed and done in the world at the colony's step: the site's chunks are loaded
 * for it ({@code work_unloaded_land}), crops and saplings first grow by the step's time (unloaded ground doesn't grow
 * by itself), then the owed cells are worked. Nothing is ever given that wasn't taken from the ground.
 */
public final class Fields {
    private Fields() {}

    /**
     * The seed to sow: the crop's own, else any crop's seed the stores hold; only crops the colony's land allows
     * ({@code Regions.sows}).
     */
    public static Item seedFor(Colony colony, Stock store, Block crop) {
        if (crop != null) {
            Optional<CropDef> def = Defs.crop(BuiltInRegistries.BLOCK.getKey(crop));
            if (def.isPresent() && Regions.sows(colony, def.get()) && store.count(def.get().seed()) > 0) {
                return BuiltInRegistries.ITEM.get(def.get().seed());
            }
        }
        for (CropDef d : Defs.CROPS.entries().values()) {
            if (Regions.sows(colony, d) && store.count(d.seed()) > 0) {
                return BuiltInRegistries.ITEM.get(d.seed());
            }
        }
        return null;
    }

    public static Item sapling(Stock store) {
        for (var e : store.view().entrySet()) {
            Item it = BuiltInRegistries.ITEM.get(e.getKey());
            if (new ItemStack(it).is(ItemTags.SAPLINGS)) {
                return it;
            }
        }
        return null;
    }

    private static void keep(Stock store, ServerLevel level, BlockPos at, BlockState s) {
        for (ItemStack drop : Block.getDrops(s, level, at, level.getBlockEntity(at))) {
            store.add(BuiltInRegistries.ITEM.getKey(drop.getItem()), drop.getCount());
            Pickup.show(level, net.minecraft.world.phys.Vec3.atCenterOf(at), drop);
        }
        level.levelEvent(2001, at, Block.getId(s));
    }

    /** Reaps a ripe crop on {@code floor} and sows it again, or sows bare farmland. Whether there was work. */
    public static boolean reap(ServerLevel level, Colony colony, Stock store, BlockPos floor) {
        BlockPos at = floor.above();
        BlockState above = level.getBlockState(at);
        if (above.getBlock() instanceof CropBlock crop && crop.isMaxAge(above)) {
            keep(store, level, at, above);
            Item seed = seedFor(colony, store, above.getBlock());
            if (seed != null && store.take(BuiltInRegistries.ITEM.getKey(seed), 1) == 1) {
                level.setBlock(at, crop.getStateForAge(0), 3);
            } else {
                level.removeBlock(at, false);
            }
            return true;
        }
        if (above.isAir() && level.getBlockState(floor).getBlock() instanceof FarmBlock) {
            Item seed = seedFor(colony, store, null);
            if (seed instanceof BlockItem bi && store.take(BuiltInRegistries.ITEM.getKey(seed), 1) == 1) {
                level.setBlock(at, bi.getBlock().defaultBlockState(), 3);
                return true;
            }
        }
        return false;
    }

    /** The lowest log standing on {@code floor}, if a tree does. */
    public static BlockPos log(ServerLevel level, BlockPos floor) {
        for (int dy = 1; dy <= 8; dy++) {
            if (level.getBlockState(floor.above(dy)).is(BlockTags.LOGS)) {
                return floor.above(dy);
            }
        }
        return null;
    }

    /** Takes one log of the tree on {@code floor} (a body's blow), or plants a sapling. Whether there was work. */
    public static boolean chop(ServerLevel level, Stock store, BlockPos floor) {
        BlockPos log = log(level, floor);
        if (log != null) {
            keep(store, level, log, level.getBlockState(log));
            level.removeBlock(log, false);
            return true;
        }
        return plant(level, store, floor);
    }

    /** Fells the whole tree on {@code floor}: its logs and the leaves on them, all for their drops. */
    public static int fell(ServerLevel level, Stock store, BlockPos floor) {
        BlockPos start = log(level, floor);
        if (start == null) {
            return 0;
        }
        Set<BlockPos> seen = new HashSet<>();
        ArrayDeque<BlockPos> queue = new ArrayDeque<>();
        queue.add(start);
        seen.add(start);
        int n = 0;
        while (!queue.isEmpty() && n < 256) {
            BlockPos p = queue.poll();
            BlockState s = level.getBlockState(p);
            boolean logBlock = s.is(BlockTags.LOGS);
            if (!logBlock && !s.is(BlockTags.LEAVES)) {
                continue;
            }
            keep(store, level, p, s);
            level.removeBlock(p, false);
            n++;
            for (BlockPos q : BlockPos.betweenClosed(p.offset(-1, -1, -1), p.offset(1, 1, 1))) {
                if (q.getY() > floor.getY() && seen.add(q.immutable())) {
                    BlockState t = level.getBlockState(q);
                    if (t.is(BlockTags.LOGS) || logBlock && t.is(BlockTags.LEAVES)) {
                        queue.add(q.immutable());
                    }
                }
            }
        }
        return n;
    }

    /** Whether a sapling may go on {@code floor}: bare earth with room round it (nothing woody within two blocks). */
    public static boolean canPlant(ServerLevel level, BlockPos floor) {
        BlockPos at = floor.above();
        if (!level.getBlockState(at).isAir() || !level.getBlockState(floor).is(BlockTags.DIRT)) {
            return false;
        }
        for (BlockPos q : BlockPos.betweenClosed(at.offset(-2, 0, -2), at.offset(2, 1, 2))) {
            BlockState s = level.getBlockState(q);
            if (s.is(BlockTags.SAPLINGS) || s.is(BlockTags.LOGS)) {
                return false;
            }
        }
        return true;
    }

    /** Plants a sapling from the stores where {@link #canPlant} allows. */
    public static boolean plant(ServerLevel level, Stock store, BlockPos floor) {
        if (!canPlant(level, floor)) {
            return false;
        }
        BlockPos at = floor.above();
        Item sap = sapling(store);
        if (sap instanceof BlockItem bi && store.take(BuiltInRegistries.ITEM.getKey(sap), 1) == 1) {
            level.setBlock(at, bi.getBlock().defaultBlockState(), 3);
            return true;
        }
        return false;
    }

    /**
     * Loads the site's chunks if they aren't (when {@code work_unloaded_land} allows it). Whether its ground can be
     * worked now, and whether it was already loaded (then the game itself has been growing it).
     */
    public static boolean[] load(ServerLevel level, Site site) {
        boolean was = true;
        Set<Long> chunks = new HashSet<>();
        for (int i = 0; i < site.cells.size(); i++) {
            BlockPos p = site.cell(i);
            chunks.add(net.minecraft.world.level.ChunkPos.asLong(p.getX() >> 4, p.getZ() >> 4));
        }
        for (long ch : chunks) {
            int cx = net.minecraft.world.level.ChunkPos.getX(ch);
            int cz = net.minecraft.world.level.ChunkPos.getZ(ch);
            if (!level.hasChunk(cx, cz)) {
                was = false;
            }
        }
        if (!was) {
            if (!Defs.settings().sim().workUnloadedLand()) {
                return new boolean[] {false, false};
            }
            for (long ch : chunks) {
                level.getChunk(net.minecraft.world.level.ChunkPos.getX(ch), net.minecraft.world.level.ChunkPos.getZ(ch));
            }
        }
        return new boolean[] {true, was};
    }

    /** Site types worked by farming or felling: their cells grow by the site's clock only. */
    public static boolean grown(SiteTypeDef def, net.minecraft.resources.ResourceLocation type) {
        for (var j : Defs.JOBS.entries().values()) {
            if ((j.work().equals("farm") || j.work().equals("chop")) && j.placeType().map(type::equals).orElse(false)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Grows every farm's and forestry's cells by {@code days} of their site's clock, watched or not. Days whose land
     * couldn't be loaded are kept ({@code _grow:<site>}) and grown when it is.
     */
    public static void growSites(ServerLevel level, Colony colony, double days) {
        for (Site site : colony.openSites()) {
            SiteTypeDef def = Defs.SITES.entries().get(site.type);
            if (def == null || !grown(def, site.type)) {
                continue;
            }
            String k = "_grow:" + site.id;
            double owed = colony.vars.getOrDefault(k, 0.0) + days;
            if (load(level, site)[0]) {
                grow(level, site, def, owed * Policies.modifier(colony, def.yieldPerk()), level.random);
                owed = 0;
            }
            colony.vars.put(k, owed);
        }
    }

    /** Grows a site's cells by {@code days}: crops ripen in the site's cycle, saplings grow into trees. */
    public static void grow(ServerLevel level, Site site, SiteTypeDef def, double days, RandomSource random) {
        double cycle = Math.max(0.05, def.cycleDays());
        double f = days / cycle;
        if (f <= 0) {
            return;
        }
        for (int i = 0; i < site.cells.size(); i++) {
            BlockPos at = site.cell(i).above();
            BlockState s = level.getBlockState(at);
            if (s.getBlock() instanceof CropBlock crop) {
                double grow = f * crop.getMaxAge();
                int step = (int) Math.floor(grow) + (random.nextDouble() < grow - Math.floor(grow) ? 1 : 0);
                if (step <= 0) {
                    continue;
                }
                int age = Math.min(crop.getMaxAge(), crop.getAge(s) + step);
                level.setBlock(at, crop.getStateForAge(age), 2);
            } else if (s.getBlock() instanceof SaplingBlock sap && random.nextDouble() < Math.min(1, f)) {
                FieldClock.growing = true;
                try {
                    sap.advanceTree(level, at, s, random);
                    BlockState again = level.getBlockState(at);
                    if (again.getBlock() instanceof SaplingBlock) {
                        sap.advanceTree(level, at, again, random);
                    }
                } finally {
                    FieldClock.growing = false;
                }
            }
        }
    }

    /**
     * Works up to {@code cells} of the site's cells for real (reap and sow, or fell and plant), going on from where
     * the last work stopped. Returns the cells that had work.
     */
    public static int work(ServerLevel level, Colony colony, Site site, String kind, int cells) {
        int n = site.cells.size();
        if (n == 0 || cells <= 0) {
            return 0;
        }
        Stock store = Logistics.depot(colony, site);
        String key = "_at:" + site.id;
        int start = (int) (colony.vars.getOrDefault(key, 0.0) % n);
        int done = 0;
        int i = 0;
        for (; i < n && done < cells; i++) {
            BlockPos floor = site.cell((start + i) % n);
            boolean worked = kind.equals("chop") ? fell(level, store, floor) > 0 || plant(level, store, floor)
                    : reap(level, colony, store, floor);
            if (worked) {
                done++;
            }
        }
        colony.vars.put(key, (double) ((start + i) % n));
        return done;
    }
}
