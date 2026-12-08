package com.porcupinestudios.ringrealms.sim;

import com.porcupinestudios.ringrealms.def.SiteTypeDef;
import com.porcupinestudios.ringrealms.state.Colony;
import com.porcupinestudios.ringrealms.state.Site;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.BeehiveBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.Vec3;

/**
 * Fisheries and apiaries worked for real. A catch is a roll of the fishery's loot table (vanilla fishing) at one of
 * its water blocks, and only while it holds {@code min_water} of them; honey comes only from hives the bees have
 * filled, which are emptied and start again. Bodies cast and harvest while a player is near; otherwise the work is
 * owed and done at the colony's step (an apiary's chunks are kept loaded so its bees keep working).
 */
public final class Gather {
    private Gather() {}

    /** The site's water blocks: the cell's own block or the one on it. */
    public static List<BlockPos> water(ServerLevel level, Site site) {
        List<BlockPos> out = new ArrayList<>();
        for (int i = 0; i < site.cells.size(); i++) {
            BlockPos floor = site.cell(i);
            for (BlockPos p : new BlockPos[] {floor.above(), floor}) {
                if (level.isLoaded(p) && level.getFluidState(p).is(FluidTags.WATER) && level.getFluidState(p).isSource()) {
                    out.add(p);
                    break;
                }
            }
        }
        return out;
    }

    /**
     * One catch at {@code water}, rolled from the fishery's loot table (or its land's, {@code Regions.fishingLoot})
     * with {@code rod}, into the stores.
     */
    public static List<ItemStack> catchAt(ServerLevel level, Colony colony,
            com.porcupinestudios.ringrealms.state.Stock store, BlockPos water, ItemStack rod, SiteTypeDef.Fish fish) {
        LootTable table = level.getServer().reloadableRegistries().getLootTable(ResourceKey.create(
                Registries.LOOT_TABLE, Regions.fishingLoot(colony).orElse(fish.lootTable())));
        LootParams params = new LootParams.Builder(level)
                .withParameter(LootContextParams.ORIGIN, Vec3.atCenterOf(water))
                .withParameter(LootContextParams.TOOL, rod.isEmpty() ? new ItemStack(net.minecraft.world.item.Items.FISHING_ROD) : rod)
                .create(LootContextParamSets.FISHING);
        List<ItemStack> got = table.getRandomItems(params);
        for (ItemStack s : got) {
            store.add(BuiltInRegistries.ITEM.getKey(s.getItem()), s.getCount());
            Pickup.show(level, Vec3.atCenterOf(water).add(0, 0.6, 0), s);
        }
        level.sendParticles(ParticleTypes.SPLASH, water.getX() + 0.5, water.getY() + 1, water.getZ() + 0.5, 10, 0.3, 0,
                0.3, 0.1);
        level.playSound(null, water, SoundEvents.FISHING_BOBBER_SPLASH, SoundSource.NEUTRAL, 0.5f, 1);
        return got;
    }

    /** Owed catches made now. Returns how many (none when the water is too little or not loaded). */
    public static int fish(ServerLevel level, Colony colony, Site site, SiteTypeDef.Fish fish, ItemStack rod,
            int catches) {
        List<BlockPos> water = water(level, site);
        if (water.size() < fish.minWater()) {
            return 0;
        }
        for (int i = 0; i < catches; i++) {
            catchAt(level, colony, Logistics.depot(colony, site), water.get(level.random.nextInt(water.size())), rod, fish);
        }
        return catches;
    }

    /** Whether the hive at {@code p} is full (honey level 5). */
    public static boolean full(BlockState s) {
        return s.is(BlockTags.BEEHIVES) && s.hasProperty(BeehiveBlock.HONEY_LEVEL)
                && s.getValue(BeehiveBlock.HONEY_LEVEL) >= BeehiveBlock.MAX_HONEY_LEVELS;
    }

    /** The site's full hives. */
    public static List<BlockPos> fullHives(ServerLevel level, Site site) {
        List<BlockPos> out = new ArrayList<>();
        for (int i = 0; i < site.cells.size(); i++) {
            // a hive is the cell's floor to the fence fill, or stands on it
            for (BlockPos p : new BlockPos[] {site.cell(i), site.cell(i).above()}) {
                if (level.isLoaded(p) && full(level.getBlockState(p))) {
                    out.add(p);
                    break;
                }
            }
        }
        return out;
    }

    /** Empties a full hive into the stores (what the site's {@code hive} gives); the bees fill it again. */
    public static boolean harvest(ServerLevel level, com.porcupinestudios.ringrealms.state.Stock store, BlockPos p, SiteTypeDef.Hive hive) {
        BlockState s = level.getBlockState(p);
        if (!full(s) || !(s.getBlock() instanceof BeehiveBlock block)) {
            return false;
        }
        hive.gives().forEach((item, n) -> {
            store.add(item, n);
            Pickup.show(level, Vec3.atCenterOf(p), new ItemStack(BuiltInRegistries.ITEM.get(item), n));
        });
        block.resetHoneyLevel(level, s, p);
        level.playSound(null, p, SoundEvents.BEEHIVE_SHEAR, SoundSource.BLOCKS, 1, 1);
        return true;
    }

    /** Owed harvests done now, of full hives only. Returns how many. */
    public static int hives(ServerLevel level, Colony colony, Site site, SiteTypeDef.Hive hive, int harvests) {
        int n = 0;
        for (BlockPos p : fullHives(level, site)) {
            if (n >= harvests) {
                break;
            }
            if (harvest(level, Logistics.depot(colony, site), p, hive)) {
                n++;
            }
        }
        return n;
    }
}
