package com.porcupinestudios.ringrealms.gametest;

import static com.porcupinestudios.ringrealms.gametest.ColonyTests.check;
import static com.porcupinestudios.ringrealms.gametest.ColonyTests.choose;
import static com.porcupinestudios.ringrealms.gametest.ColonyTests.colony;
import static com.porcupinestudios.ringrealms.gametest.ColonyTests.end;
import static com.porcupinestudios.ringrealms.gametest.ColonyTests.ground;
import static com.porcupinestudios.ringrealms.gametest.ColonyTests.room;
import static com.porcupinestudios.ringrealms.gametest.ColonyTests.settle;

import com.porcupinestudios.ringrealms.RingRealms;
import com.porcupinestudios.ringrealms.def.JobDef;
import com.porcupinestudios.ringrealms.def.RegionDef;
import com.porcupinestudios.ringrealms.sim.ColonySim;
import com.porcupinestudios.ringrealms.sim.Fields;
import com.porcupinestudios.ringrealms.sim.Logistics;
import com.porcupinestudios.ringrealms.sim.Market;
import com.porcupinestudios.ringrealms.sim.Regions;
import com.porcupinestudios.ringrealms.state.Colony;
import com.porcupinestudios.ringrealms.state.Stock;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * Regional goods (done-when 3) over a test land of plains: beetroot may be sown only there, its smiths make
 * lightning rods only there, and beetroot is cheap there and dear in a desert colony.
 */
@GameTestHolder(RingRealms.MOD_ID)
@PrefixGameTestTemplate(false)
public final class RegionTests {
    private static final ResourceLocation LAND = RingRealms.id("test_plains");
    private static final ResourceLocation BEETROOT = mc("beetroot");
    private static final ResourceLocation ROD = mc("lightning_rod");
    private static final ResourceLocation MAN = RingRealms.id("man");

    private RegionTests() {}

    private static ResourceLocation mc(String path) {
        return ResourceLocation.withDefaultNamespace(path);
    }

    private static void land() {
        JobDef.Recipe rods = new JobDef.Recipe(Map.of(mc("copper_ingot"), 2), Map.of(ROD, 1), Optional.of(32));
        Regions.TEST.put(LAND, new RegionDef("Test plains", List.of("minecraft:plains"), List.of(BEETROOT), 0.5, 2.0,
                Map.of(RingRealms.id("blacksmith"), List.of(rods)), Optional.empty()));
        Regions.TEST_CROPS.put(mc("beetroots"), List.of(LAND));
    }

    private static void clear() {
        Regions.TEST.clear();
        Regions.TEST_CROPS.clear();
    }

    private static void at(GameTestHelper h, Colony c, ResourceKey<Biome> biome) {
        c.biome = h.getLevel().registryAccess().registryOrThrow(Registries.BIOME).getHolderOrThrow(biome);
    }

    /** A land's crop is sown in that land and not outside it. */
    @GameTest(template = "field")
    public static void landCropSownOnlyAtHome(GameTestHelper h) {
        ground(h, 20);
        land();
        Colony c = colony(h);
        ServerLevel level = h.getLevel();
        try {
            BlockPos floor = h.absolutePos(new BlockPos(6, 0, 6));
            Stock seeds = new Stock();
            seeds.add(mc("beetroot_seeds"), 4);
            at(h, c, Biomes.DESERT);
            level.setBlockAndUpdate(floor, Blocks.FARMLAND.defaultBlockState());
            level.setBlockAndUpdate(floor.above(), Blocks.AIR.defaultBlockState());
            check(Regions.of(c).isEmpty(), "a desert in the test land");
            check(!Fields.reap(level, c, seeds, floor) && level.getBlockState(floor.above()).isAir(),
                    "beetroot sown outside its land");
            at(h, c, Biomes.PLAINS);
            check(Regions.of(c).filter(LAND::equals).isPresent(), "plains not in the test land");
            check(Fields.reap(level, c, seeds, floor) && level.getBlockState(floor.above()).is(Blocks.BEETROOTS),
                    "beetroot not sown at home: " + level.getBlockState(floor.above()));
            check(seeds.count(mc("beetroot_seeds")) == 3, "seed not used");
        } finally {
            end(h, c);
            clear();
        }
        h.succeed();
    }

    /** A land's recipe runs only in a colony of that land, and its good is cheap at home and dear away. */
    @GameTest(template = "field")
    public static void landRecipeAndPrices(GameTestHelper h) {
        ground(h, 40);
        land();
        Colony home = colony(h);
        ServerLevel level = h.getLevel();
        try {
            at(h, home, Biomes.PLAINS);
            long now = level.getGameTime();
            settle(home, MAN, 4, now, RandomSource.create(91));
            home.research.done.add(RingRealms.id("metalworking"));
            BlockPos plaque = room(h, 4, 4, 10, 10, o -> {
                h.setBlock(o.getX() + 3, 1, o.getZ() + 4, Blocks.ANVIL);
                h.setBlock(o.getX() + 5, 1, o.getZ() + 5, Blocks.FURNACE);
            });
            String msg = choose(level, home, plaque, "room:ringrealms:smithy").getString();
            check(home.rooms.size() == 1, "smithy refused: " + msg);
            home.stock.add(mc("copper_ingot"), 40);
            home.stock.add(mc("bread"), 100);
            // in the desert the smiths have no use for copper
            at(h, home, Biomes.DESERT);
            ColonySim.advance(level, home, now + ColonySim.DAY);
            check(Logistics.total(home, ROD) == 0, "rods made outside the land");
            at(h, home, Biomes.PLAINS);
            ColonySim.advance(level, home, now + 2 * ColonySim.DAY);
            check(Logistics.total(home, ROD) > 0, "no rods made at home: copper " + Logistics.total(home,
                    mc("copper_ingot")) + ", jobs " + home.living().stream().map(p -> p.job).toList());
            // a land's good: cheap at home, dear away (same stock)
            home.stock.add(BEETROOT, 20);
            double atHome = Market.buyValue(home, BEETROOT);
            at(h, home, Biomes.DESERT);
            double away = Market.buyValue(home, BEETROOT);
            check(away > atHome * 3, "beetroot at home " + atHome + ", away " + away);
        } finally {
            end(h, home);
            clear();
        }
        h.succeed();
    }
}
