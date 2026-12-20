package com.porcupinestudios.stormlight.gametest;

import com.porcupinestudios.stormlight.StormlightArchive;
import com.porcupinestudios.stormlight.weather.shelter.StormShelter;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * The storm shadow map in a real world (docs/plans/highstorm-shelter.md): it follows block changes, a doorway facing
 * east lets the storm in, a cellar is safe, crouching hides more of you. Each test has its own batch, since a lee
 * reaches past a test's plot into its neighbours'. Heights are counted from the ground's surface ({@link #at}): a player
 * stands at 0. The plot's barrier walls let the wind through ({@code #storm_passes}).
 */
@GameTestHolder(StormlightArchive.MOD_ID)
@PrefixGameTestTemplate(false)
public final class ShelterTests {
    private ShelterTests() {}

    /** The ground's surface under the plot's middle, relative to the plot (read before anything is built). */
    private static int ground(GameTestHelper helper) {
        BlockPos mid = helper.absolutePos(new BlockPos(8, 0, 8));
        return (int) StormShelter.top(helper.getLevel(), mid.getX(), mid.getZ()) - helper.absolutePos(BlockPos.ZERO).getY();
    }

    /** A place in the plot, y counted up from the ground's surface {@code g}. */
    private static BlockPos at(int g, int x, int y, int z) {
        return new BlockPos(x, g + y, z);
    }

    private static Player standAt(GameTestHelper helper, BlockPos at) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        player.moveTo(helper.absoluteVec(at.getCenter()).add(0, -0.5, 0));
        return player;
    }

    private static double exposure(GameTestHelper helper, Player player) {
        return StormShelter.exposure(helper.getLevel(), player);
    }

    /** A wide wall 4 high casts a lee that the map keeps up to date: built, broken down, built again. */
    @GameTest(template = "empty", skyAccess = true, batch = "shelter_wall")
    public static void aWallsLeeFollowsTheBlocks(GameTestHelper helper) {
        int g = ground(helper);
        BlockPos behind = at(g, 7, 0, 8);
        Player player = standAt(helper, behind);
        helper.assertTrue(exposure(helper, player) > 0.99, "open ground isn't exposed: " + exposure(helper, player));
        wall(helper, g, Blocks.STONE);
        helper.assertTrue(exposure(helper, player) < 0.05, "4 blocks behind a 4-high wall isn't sheltered: "
                + exposure(helper, player));
        Player windward = standAt(helper, at(g, 13, 0, 8));
        helper.assertTrue(exposure(helper, windward) > 0.99, "the windward side is sheltered");
        wall(helper, g, Blocks.AIR);
        helper.assertTrue(exposure(helper, player) > 0.99, "the lee stayed after the wall went: " + exposure(helper, player));
        wall(helper, g, Blocks.OAK_LEAVES);
        helper.assertTrue(exposure(helper, player) > 0.99, "a hedge of leaves made a lee");
        wall(helper, g, Blocks.AIR);
        helper.succeed();
    }

    private static void wall(GameTestHelper helper, int g, net.minecraft.world.level.block.Block block) {
        for (int z = 0; z < 16; z++) {
            for (int y = 0; y < 4; y++) {
                helper.setBlock(at(g, 11, y, z), block);
            }
        }
    }

    /** A closed stone hut is calm inside; open a doorway in its east wall and the storm comes in. */
    @GameTest(template = "empty", skyAccess = true, batch = "shelter_doorway")
    public static void anEastDoorwayLetsTheStormIn(GameTestHelper helper) {
        int g = ground(helper);
        // Walls 3 high round x 4-10, z 4-10, a roof at y 5; the player inside at (7, 2, 7).
        for (int x = 4; x <= 10; x++) {
            for (int z = 4; z <= 10; z++) {
                boolean edge = x == 4 || x == 10 || z == 4 || z == 10;
                for (int y = 0; y <= 2; y++) {
                    if (edge) {
                        helper.setBlock(at(g, x, y, z), Blocks.STONE_BRICKS);
                    }
                }
                helper.setBlock(at(g, x, 3, z), Blocks.STONE_BRICKS);
            }
        }
        Player player = standAt(helper, at(g, 7, 0, 7));
        helper.assertTrue(exposure(helper, player) < 0.05, "a closed hut isn't calm: " + exposure(helper, player));
        helper.setBlock(at(g, 10, 0, 7), Blocks.AIR);
        helper.setBlock(at(g, 10, 1, 7), Blocks.AIR);
        double door = exposure(helper, player);
        helper.assertTrue(door > 0.5, "an east doorway in line keeps the storm out: " + door);
        Player aside = standAt(helper, at(g, 7, 0, 5));
        helper.assertTrue(exposure(helper, aside) < 0.05, "out of the doorway's line isn't calm: " + exposure(helper, aside));
        helper.setBlock(at(g, 10, 0, 7), Blocks.STONE_BRICKS);
        helper.setBlock(at(g, 10, 1, 7), Blocks.STONE_BRICKS);
        helper.setBlock(at(g, 4, 0, 7), Blocks.AIR); // a west door: the canon way
        helper.setBlock(at(g, 4, 1, 7), Blocks.AIR);
        helper.assertTrue(exposure(helper, player) < 0.05, "a west (lee) door lets the storm in: " + exposure(helper, player));
        helper.succeed();
    }

    /** Under the ground with only a stair down, a cellar is safe; standing on top of it, you're out in it. */
    @GameTest(template = "empty", skyAccess = true, batch = "shelter_cellar")
    public static void aCellarIsSafe(GameTestHelper helper) {
        int g = ground(helper);
        // Where the mound's top will be, before it is built. The test server never clears earlier batches' plots, so a
        // tall one to the east can shade this spot whatever is built here; the mound must not shelter its own top.
        double open = exposure(helper, standAt(helper, at(g, 7, 4, 7)));
        // A mound of stone 4 high over x 3-12, z 3-12, with a pocket hollowed at y 2-3 under its middle.
        for (int x = 3; x <= 12; x++) {
            for (int z = 3; z <= 12; z++) {
                for (int y = 0; y <= 3; y++) {
                    helper.setBlock(at(g, x, y, z), Blocks.STONE);
                }
            }
        }
        helper.setBlock(at(g, 7, 0, 7), Blocks.AIR);
        helper.setBlock(at(g, 7, 1, 7), Blocks.AIR);
        Player cellar = standAt(helper, at(g, 7, 0, 7));
        helper.assertTrue(exposure(helper, cellar) == 0, "the cellar isn't safe: " + exposure(helper, cellar));
        Player roof = standAt(helper, at(g, 7, 4, 7));
        helper.assertTrue(open > 0.2, "the plot is in a neighbour's lee: " + open);
        helper.assertTrue(exposure(helper, roof) > open - 0.01, "the mound's top is sheltered: " + exposure(helper, roof)
                + " (open ground there " + open + ")");
        helper.succeed();
    }

    /** Crouching behind a low wall hides more of you than standing there. */
    @GameTest(template = "empty", skyAccess = true, batch = "shelter_crouch")
    public static void crouchingHidesMore(GameTestHelper helper) {
        int g = ground(helper);
        for (int z = 0; z < 16; z++) {
            helper.setBlock(at(g, 11, 0, z), Blocks.STONE);
            helper.setBlock(at(g, 11, 1, z), Blocks.STONE);
        }
        Player player = standAt(helper, at(g, 8, 0, 8));
        double standing = exposure(helper, player);
        player.setPose(Pose.CROUCHING);
        player.refreshDimensions();
        double crouching = exposure(helper, player);
        helper.assertTrue(crouching < standing, "crouching " + crouching + " isn't less exposed than standing " + standing);
        helper.succeed();
    }
}
