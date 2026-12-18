package com.porcupinestudios.lotrport.gametest;

import com.porcupinestudios.lotrport.LotrPort;
import com.porcupinestudios.lotrport.season.SnowCover;
import com.porcupinestudios.lotrport.survival.BodyTemperature;
import com.porcupinestudios.ringbearer.api.exposure.Exposure;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.minecraft.world.phys.Vec3;

/**
 * Body temperature, wind exposure and snow cover (lotr/docs/temperature.md, lotr/docs/seasons.md).
 */
@GameTestHolder(LotrPort.MOD_ID)
@PrefixGameTestTemplate(false)
public final class SurvivalTests {
    private static final String EMPTY = "empty";

    private SurvivalTests() {}

    /** The wind chill index: -19 C in an 18 m/s wind feels about -35.5 C; warm air has none. */
    @GameTest(template = EMPTY, batch = "survival", timeoutTicks = 100)
    public static void windChillFollowsTheIndex(GameTestHelper helper) {
        double wc = BodyTemperature.windChill(-19, 18);
        helper.assertTrue(Math.abs(wc - -35.5) < 0.6, "wind chill " + wc);
        helper.assertTrue(BodyTemperature.windChill(15, 20) == 15, "wind chill above 10 C");
        helper.assertTrue(BodyTemperature.windChill(-5, 0.5) == -5, "wind chill in still air");
        helper.succeed();
    }

    /** Fur keeps out the cold, plate makes the heat worse. */
    @GameTest(template = EMPTY, batch = "survival", timeoutTicks = 100)
    public static void armourInsulates(GameTestHelper helper) {
        ServerPlayer p = helper.makeMockServerPlayerInLevel();
        String[] pieces = {"helmet", "chestplate", "leggings", "boots"};
        String[] furs = {"fur_hat", "fur_tunic", "fur_leggings", "fur_boots"};
        EquipmentSlot[] slots = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
        for (int i = 0; i < 4; i++) {
            p.setItemSlot(slots[i], new ItemStack(BuiltInRegistries.ITEM.get(LotrPort.id(furs[i]))));
        }
        double[] fur = BodyTemperature.insulation(p);
        for (int i = 0; i < 4; i++) {
            p.setItemSlot(slots[i], new ItemStack(BuiltInRegistries.ITEM.get(LotrPort.id("gondorian_" + pieces[i]))));
        }
        double[] plate = BodyTemperature.insulation(p);
        p.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.LEATHER_CHESTPLATE));
        LotrPort.LOG.info("[survival] insulation: fur {} cold {} heat, Gondorian plate {} cold {} heat", fur[0], fur[1],
                plate[0], plate[1]);
        helper.assertTrue(fur[0] > 8.5, "fur doesn't keep out the cold: " + fur[0]);
        helper.assertTrue(plate[1] < 0, "plate doesn't make the heat worse: " + plate[1]);
        helper.succeed();
    }

    /** A lit campfire warms those near it; an unlit one doesn't. */
    @GameTest(template = EMPTY, batch = "survival", timeoutTicks = 100)
    public static void campfiresWarm(GameTestHelper helper) {
        BlockPos fire = new BlockPos(8, 1, 8);
        helper.setBlock(fire, Blocks.CAMPFIRE.defaultBlockState().setValue(CampfireBlock.LIT, true));
        double lit = BodyTemperature.heatNear(helper.getLevel(), helper.absolutePos(fire.east(2)));
        helper.setBlock(fire, Blocks.CAMPFIRE.defaultBlockState().setValue(CampfireBlock.LIT, false));
        double out = BodyTemperature.heatNear(helper.getLevel(), helper.absolutePos(fire.east(2)));
        LotrPort.LOG.info("[survival] two blocks from a campfire: +{} C lit, +{} C out", lit, out);
        helper.assertTrue(lit > 8, "a lit campfire barely warms: " + lit);
        helper.assertTrue(out < 0.5, "an unlit campfire warms: " + out);
        helper.succeed();
    }

    /** In the open the wind reaches you; behind a wall upwind it doesn't. */
    @GameTest(template = EMPTY, batch = "survival", timeoutTicks = 100)
    public static void wallsShelterFromTheWind(GameTestHelper helper) {
        ServerPlayer p = helper.makeMockServerPlayerInLevel();
        p.setGameMode(GameType.SURVIVAL);
        BlockPos at = helper.absolutePos(new BlockPos(8, 1, 8));
        p.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5);
        float open = Exposure.wind(helper.getLevel(), p, 15, 0, 3, 6); // a west wind: upwind is -x
        for (int y = 1; y <= 3; y++) {
            for (int z = 5; z <= 11; z++) {
                helper.setBlock(new BlockPos(6, y, z), Blocks.STONE);
            }
        }
        float behind = Exposure.wind(helper.getLevel(), p, 15, 0, 3, 6);
        LotrPort.LOG.info("[survival] wind exposure: {} in the open, {} behind a wall", open, behind);
        helper.assertTrue(open > 0.9f, "the open isn't exposed: " + open);
        helper.assertTrue(behind < 0.4f, "a wall doesn't shelter: " + behind);
        helper.succeed();
    }

    /** Snow fills a layer block to a full block and goes on above it; a thaw takes it off over days. */
    @GameTest(template = EMPTY, batch = "survival", timeoutTicks = 100)
    public static void snowStacksAndThaws(GameTestHelper helper) {
        BlockPos floor = new BlockPos(4, 0, 4);
        helper.setBlock(floor, Blocks.DIRT);
        BlockPos top = helper.absolutePos(floor.above());
        int laid = SnowCover.lay(helper.getLevel(), top, 12, 24);
        var first = helper.getLevel().getBlockState(top);
        var second = helper.getLevel().getBlockState(top.above());
        helper.assertTrue(laid == 12, "laid " + laid);
        helper.assertTrue(first.is(Blocks.SNOW) && first.getValue(SnowLayerBlock.LAYERS) == 8, "no full block: " + first);
        helper.assertTrue(second.is(Blocks.SNOW) && second.getValue(SnowLayerBlock.LAYERS) == 4, "no layers above: " + second);
        helper.assertTrue(SnowCover.depth(helper.getLevel(), top.above()) == 12, "depth isn't 12");
        // the thaw: at +5.5 C, 5 layers a day spread over the random ticks of a day
        int melted = 0;
        int ticks = 0;
        for (int i = 0; i < 2000; i++) {
            melted += SnowCover.meltLayers(helper.getLevel(), 5.5, helper.getLevel().random);
            ticks++;
        }
        int speed = Math.max(1, helper.getLevel().getGameRules().getInt(net.minecraft.world.level.GameRules.RULE_RANDOMTICKING));
        double perDay = melted / (ticks / (24000.0 * speed / 4096));
        LotrPort.LOG.info("[survival] the thaw at 5.5 C: {} layers a day", Math.round(perDay * 10) / 10.0);
        helper.assertTrue(perDay > 3.5 && perDay < 6.5, "melt rate " + perDay);
        helper.succeed();
    }

    /**
     * An avalanche on a built slope: deep snow on a 22-block ramp breaks away at the top, runs down gathering snow,
     * carries off a pig at the foot, and leaves a mound of snow where it stops.
     */
    @GameTest(template = EMPTY, batch = "avalanche", timeoutTicks = 200)
    public static void avalanchesRunDownAndBury(GameTestHelper helper) {
        var level = helper.getLevel();
        BlockPos o = helper.absolutePos(new BlockPos(0, 0, 0));
        int length = 22;
        for (int x = 0; x < length + 10; x++) {
            int h = Math.max(1, 14 - (int) (x * 0.65));
            for (int z = 0; z < 12; z++) {
                for (int y = 1; y <= 22; y++) {
                    BlockPos p = o.offset(x, y, z);
                    level.setBlock(p, y <= h ? Blocks.STONE.defaultBlockState() : Blocks.AIR.defaultBlockState(), 2);
                }
                if (x < length / 2) {
                    com.porcupinestudios.lotrport.season.SnowCover.lay(level, o.offset(x, h + 1, z), 10, 24);
                }
            }
        }
        var pig = net.minecraft.world.entity.EntityType.PIG.create(level);
        BlockPos foot = o.offset(length - 4, Math.max(1, 14 - (int) ((length - 4) * 0.65)) + 1, 6);
        pig.moveTo(foot.getX() + 0.5, foot.getY(), foot.getZ() + 0.5);
        level.addFreshEntity(pig);
        float health = pig.getHealth();
        Vec3 pigAt = pig.position();
        var a = com.porcupinestudios.lotrport.survival.Avalanches.release(level, o.offset(9, 12, 6), 1, 0, true, 0);
        helper.assertTrue(a != null, "no avalanche broke away");
        double start = a.front().x;
        double massAtStart = a.mass;
        int steps = 0;
        double furthest = start;
        while (!a.done && steps < 500) {
            com.porcupinestudios.lotrport.survival.Avalanches.step(a);
            furthest = Math.max(furthest, a.front().x);
            steps++;
        }
        int mound = 0;
        for (int x = length / 2; x < (int) (furthest - o.getX()) + 12; x++) {
            for (int z = -6; z < 18; z++) {
                BlockPos top = level.getHeightmapPos(net.minecraft.world.level.levelgen.Heightmap.Types.WORLD_SURFACE,
                        o.offset(x, 0, z)).below();
                mound += com.porcupinestudios.lotrport.season.SnowCover.depth(level, top);
            }
        }
        boolean pigHit = pig.getHealth() < health || pig.getDeltaMovement().length() > 0.3 || pig.isRemoved();
        LotrPort.LOG.info("[survival] avalanche: {} layers broke away, ran {} blocks in {} ticks, {} layers laid below"
                + " the slab; the pig {}", Math.round(massAtStart), Math.round(furthest - start), steps, mound,
                pigHit ? "was hit" : "was missed");
        helper.assertTrue(massAtStart >= 40, "a small slab: " + massAtStart);
        helper.assertTrue(furthest - start >= 8, "it hardly ran: " + (furthest - start));
        helper.assertTrue(a.done, "it never stopped");
        helper.assertTrue(mound >= 40, "no mound below: " + mound);
        helper.assertTrue(pigHit, "the pig at the foot wasn't touched");
        helper.succeed();
    }

    /** Every armour set in the mod has its own insulation (none falls to the default), Lórien's cloaks both ways. */
    @GameTest(template = EMPTY, batch = "survival", timeoutTicks = 100)
    public static void everyArmourSetIsRated(GameTestHelper helper) {
        java.util.List<String> unrated = new java.util.ArrayList<>();
        for (var e : BuiltInRegistries.ITEM.entrySet()) {
            var id = e.getKey().location();
            if (id.getNamespace().equals(LotrPort.MOD_ID) && e.getValue() instanceof net.minecraft.world.item.ArmorItem a
                    && a.getEquipmentSlot() != EquipmentSlot.BODY && !BodyTemperature.rated(id)) {
                unrated.add(id.getPath());
            }
        }
        helper.assertTrue(unrated.isEmpty(), "armour without insulation: " + unrated);
        ServerPlayer p = helper.makeMockServerPlayerInLevel();
        EquipmentSlot[] slots = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
        String[] cloak = {"galadhrim_cloak_hood", "galadhrim_cloak_tunic", "galadhrim_cloak_leggings",
            "galadhrim_cloak_boots"};
        for (int i = 0; i < 4; i++) {
            var item = BuiltInRegistries.ITEM.get(LotrPort.id(cloak[i]));
            if (item != Items.AIR) {
                p.setItemSlot(slots[i], new ItemStack(item));
            }
        }
        double[] ins = BodyTemperature.insulation(p);
        LotrPort.LOG.info("[survival] Lorien cloak: {} cold, {} heat, keeps off {} of the rain", ins[0], ins[1], ins[2]);
        helper.assertTrue(ins[0] >= 4 && ins[1] >= 4 && ins[2] >= 0.6, "Lorien's cloaks: " + java.util.Arrays.toString(ins));
        helper.succeed();
    }

    /** Miruvor warms a chilled body at once and for minutes; ale feels warm but the body loses heat faster. */
    @GameTest(template = EMPTY, batch = "survival", timeoutTicks = 100)
    public static void miruvorWarmsAndAleDeceives(GameTestHelper helper) {
        ServerPlayer p = helper.makeMockServerPlayerInLevel();
        p.setData(BodyTemperature.BODY, new BodyTemperature.Body(35.2f, 0));
        helper.assertTrue(BodyTemperature.consume(p, LotrPort.id("miruvor")), "miruvor not listed");
        var b = p.getData(BodyTemperature.BODY);
        helper.assertTrue(b.core() > 35.9 && b.core() <= 37 && b.warm() > 5 && b.warmSeconds() > 60, "miruvor: " + b);
        helper.assertTrue(BodyTemperature.consume(p, LotrPort.id("ale")), "ale not listed");
        b = p.getData(BodyTemperature.BODY);
        helper.assertTrue(b.warm() > 0 && b.loss() > 1, "ale: " + b);
        helper.assertTrue(!BodyTemperature.consume(p, LotrPort.id("lembas")), "lembas has no temperature");
        LotrPort.LOG.info("[survival] after miruvor then ale: {}", b);
        helper.succeed();
    }

    /** Chandeliers warm by pattern; Minas Morgul's pale lights chill. */
    @GameTest(template = EMPTY, batch = "survival", timeoutTicks = 100)
    public static void lotrLightsWarmOrChill(GameTestHelper helper) {
        BlockPos at = new BlockPos(8, 2, 8);
        helper.setBlock(at, BuiltInRegistries.BLOCK.get(LotrPort.id("iron_chandelier")).defaultBlockState());
        double iron = BodyTemperature.heatNear(helper.getLevel(), helper.absolutePos(at.east()));
        helper.setBlock(at, BuiltInRegistries.BLOCK.get(LotrPort.id("morgul_chandelier")).defaultBlockState());
        double morgul = BodyTemperature.heatNear(helper.getLevel(), helper.absolutePos(at.east()));
        LotrPort.LOG.info("[survival] a block from a chandelier: iron {} C, Morgul {} C", iron, morgul);
        helper.assertTrue(iron > 1 && morgul < 0, "chandeliers: iron " + iron + ", morgul " + morgul);
        helper.succeed();
    }

    /**
     * Rooms: a sealed stone room shelters fully; a fence in its wall leaks; a hole in its roof leaks more; no roof is
     * outdoors; wool walls hold the warmth better than glass; a fire in the room warms all of it.
     */
    @GameTest(template = EMPTY, batch = "survival_rooms", timeoutTicks = 100)
    public static void roomsKeepOutTheWeather(GameTestHelper helper) {
        var level = helper.getLevel();
        java.util.function.Consumer<net.minecraft.world.level.block.state.BlockState> box = wall -> {
            for (int x = 2; x <= 8; x++) {
                for (int y = 1; y <= 6; y++) {
                    for (int z = 2; z <= 8; z++) {
                        boolean edge = x == 2 || x == 8 || y == 1 || y == 6 || z == 2 || z == 8;
                        helper.setBlock(new BlockPos(x, y, z), edge ? wall : Blocks.AIR.defaultBlockState());
                    }
                }
            }
        };
        BlockPos inside = helper.absolutePos(new BlockPos(3, 3, 3));
        box.accept(Blocks.STONE.defaultBlockState());
        var sealed = com.porcupinestudios.ringbearer.api.exposure.Rooms.scan(level, inside);
        helper.setBlock(new BlockPos(2, 3, 5), Blocks.OAK_FENCE.defaultBlockState());
        var fence = com.porcupinestudios.ringbearer.api.exposure.Rooms.scan(level, inside);
        helper.setBlock(new BlockPos(5, 6, 5), Blocks.AIR.defaultBlockState());
        var hole = com.porcupinestudios.ringbearer.api.exposure.Rooms.scan(level, inside);
        for (int x = 3; x <= 7; x++) {
            for (int z = 3; z <= 7; z++) {
                helper.setBlock(new BlockPos(x, 6, z), Blocks.AIR.defaultBlockState());
            }
        }
        var roofless = com.porcupinestudios.ringbearer.api.exposure.Rooms.scan(level, inside);
        box.accept(Blocks.WHITE_WOOL.defaultBlockState());
        double wool = com.porcupinestudios.ringbearer.api.exposure.Rooms.pull(com.porcupinestudios.ringbearer.api.exposure.Rooms.scan(level, inside));
        box.accept(Blocks.GLASS.defaultBlockState());
        double glass = com.porcupinestudios.ringbearer.api.exposure.Rooms.pull(com.porcupinestudios.ringbearer.api.exposure.Rooms.scan(level, inside));
        box.accept(Blocks.STONE.defaultBlockState());
        helper.setBlock(new BlockPos(3, 2, 3), Blocks.CAMPFIRE.defaultBlockState().setValue(CampfireBlock.LIT, true));
        var fire = com.porcupinestudios.ringbearer.api.exposure.Rooms.scan(level, helper.absolutePos(new BlockPos(7, 3, 7)));
        double fireHeat = com.porcupinestudios.ringbearer.api.exposure.Rooms.heat(fire);
        LotrPort.LOG.info("[survival] rooms: sealed {}; a fence {}; a roof hole {}; roofless {}; pull wool {} glass {};"
                + " a campfire across the room +{} C", sealed, fence, hole, roofless, wool, glass, fireHeat);
        helper.assertTrue(!sealed.open() && sealed.shelter() == 1 && sealed.volume() == 5 * 4 * 5, "sealed: " + sealed);
        helper.assertTrue(fence.leaks() >= 1 && fence.shelter() < 1 && fence.shelter() > 0.5, "fence: " + fence);
        helper.assertTrue(hole.sky() >= 1 && hole.shelter() < fence.shelter(), "hole: " + hole);
        helper.assertTrue(roofless.open(), "roofless: " + roofless);
        helper.assertTrue(wool > glass + 0.3, "wool " + wool + " glass " + glass);
        helper.assertTrue(fireHeat > 3, "a fire across the room: " + fireHeat);
        helper.succeed();
    }

    /**
     * Underground is insulated: rock overhead and round about counts; a one-block roof does not, nor a thick roof
     * over open ground; no flood fill needed (Moria).
     */
    @GameTest(template = EMPTY, batch = "survival_rooms", timeoutTicks = 100)
    public static void undergroundIsInsulated(GameTestHelper helper) {
        BlockPos head = new BlockPos(5, 2, 5);
        // a thick roof on open sides: nine blocks of stone, 3x3, over the head, nothing round about (30 blocks up,
        // above the barrier ceiling the test framework puts over its structures, where the sky is open)
        BlockPos high = head.above(30);
        for (int y = 2; y <= 10; y++) {
            for (int dx = -1; dx <= 1; dx++) {
                for (int dz = -1; dz <= 1; dz++) {
                    helper.setBlock(high.offset(dx, y, dz), Blocks.STONE);
                }
            }
        }
        double thickRoof = com.porcupinestudios.ringbearer.api.exposure.Rooms.underground(helper.getLevel(), helper.absolutePos(high));
        for (int y = 2; y <= 10; y++) {
            for (int dx = -1; dx <= 1; dx++) {
                for (int dz = -1; dz <= 1; dz++) {
                    helper.setBlock(high.offset(dx, y, dz), Blocks.AIR);
                }
            }
        }
        helper.setBlock(head.above(2), Blocks.STONE);
        double roof = com.porcupinestudios.ringbearer.api.exposure.Rooms.underground(helper.getLevel(), helper.absolutePos(head));
        for (int y = 3; y <= 12; y++) {
            helper.setBlock(head.atY(y + 0), Blocks.STONE);
        }
        helper.setBlock(head.above(), Blocks.AIR); // headroom
        // and the earth round about: a stone tunnel two blocks long either way, closed at its ends
        for (int x = 2; x <= 8; x++) {
            for (int z = 2; z <= 8; z++) {
                for (int y = 1; y <= 12; y++) {
                    if (!(z == 5 && y >= 2 && y <= 3 && x >= 3 && x <= 7)) {
                        helper.setBlock(new BlockPos(x, y, z), Blocks.STONE);
                    }
                }
            }
        }
        double rock = com.porcupinestudios.ringbearer.api.exposure.Rooms.underground(helper.getLevel(), helper.absolutePos(head));
        LotrPort.LOG.info("[survival] underground: under a one-block roof {}, a nine-block roof on open ground {}, in a"
                + " tunnel in the rock {}", roof, thickRoof, rock);
        helper.assertTrue(roof == 0 && thickRoof == 0 && rock == 1,
                "underground: roof " + roof + ", thick roof " + thickRoof + ", rock " + rock);
        helper.succeed();
    }
}
