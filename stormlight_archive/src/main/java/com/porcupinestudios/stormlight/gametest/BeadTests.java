package com.porcupinestudios.stormlight.gametest;

import com.porcupinestudios.stormlight.SAContent;
import com.porcupinestudios.stormlight.block.FirmBeadsBlock;
import com.porcupinestudios.stormlight.block.FirmBeadsBlockEntity;
import com.porcupinestudios.stormlight.shadesmar.BeadSea;
import com.porcupinestudios.stormlight.shadesmar.BeadSettings;
import com.porcupinestudios.stormlight.shadesmar.BeadShaping;
import com.porcupinestudios.stormlight.shadesmar.BeadSouls;
import com.porcupinestudios.stormlight.shadesmar.ShadesmarBeads;
import com.porcupinestudios.stormlight.shadesmar.StormlightSupply;
import com.porcupinestudios.stormlight.weather.Highstorms;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/**
 * The bead sea's done-when (docs/plans/bead-ocean.md): beads smother what sinks in them, run into holes, give up the
 * souls of real objects, and hold a shape for as long as its Stormlight lasts. Run from
 * {@link WorldTests#shadesmarHasBeadSeasOverRoshar}.
 */
final class BeadTests {
    private static final ResourceLocation DOOR = ResourceLocation.withDefaultNamespace("oak_door");

    private BeadTests() {
    }

    static void check(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos pool = helper.absolutePos(new BlockPos(4, 2, 4));
        try {
            sinking(helper);
            fill(level, pool, SAContent.BEADS.get());
            smothering(helper, level, pool);
            shaping(helper, level, pool);
            flowing(helper, level, pool);
            souls(helper, level, pool);
        } finally {
            fill(level, pool, Blocks.AIR); // nothing left behind for the tests beside this one
        }
    }

    /** A pool of one block, 7 by 7 and 2 deep, open air over it. */
    private static void fill(ServerLevel level, BlockPos middle, Block block) {
        for (BlockPos p : BlockPos.betweenClosed(middle.offset(-3, 0, -3), middle.offset(3, 5, 3))) {
            level.setBlock(p, (p.getY() < middle.getY() + 2 ? block : Blocks.AIR).defaultBlockState(), 2);
        }
    }

    private static void sinking(GameTestHelper helper) {
        BeadSettings s = BeadSettings.get();
        helper.assertTrue(BeadSea.rise(s, false, false, false, false, true, 1) < 0, "beads bear you up");
        helper.assertTrue(BeadSea.rise(s, true, false, false, false, true, 1) > 0, "a fresh breath can't keep your head up");
        helper.assertTrue(BeadSea.rise(s, true, false, false, false, true, 0) < 0, "you can stay up with no breath left");
        helper.assertTrue(BeadSea.rise(s, true, false, true, false, true, 0) > 0, "you can't climb out at the shore");
        helper.assertTrue(BeadSea.rise(s, true, false, false, true, false, 1) <= 0, "you can bob on top of the beads");
        helper.assertTrue(BeadSea.current(s, 100, 50, 900).horizontalDistance() <= s.current() + 1e-9, "the current is too strong");
        // the open sea kills: out of breath within half a minute, however hard you struggle
        helper.assertTrue(s.airWading() > 0 && 300 / s.airWading() <= 600, "you can wade in open beads for ever");
    }

    private static void smothering(GameTestHelper helper, ServerLevel level, BlockPos pool) {
        var cow = EntityType.COW.create(level);
        cow.moveTo(pool.getX() + 0.5, pool.getY(), pool.getZ() + 0.5);
        int before = cow.getAirSupply();
        cow.baseTick();
        helper.assertTrue(cow.getAirSupply() == before - BeadSettings.get().airSubmerged(),
                "a cow under the beads went from " + before + " breath to " + cow.getAirSupply());
        float health = cow.getHealth();
        for (int i = 0; i < 200; i++) {
            cow.baseTick();
        }
        helper.assertTrue(cow.getHealth() < health, "a cow with no breath left isn't hurt");
        cow.discard();
    }

    private static Player player(GameTestHelper helper, double x, double y, double z) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        player.moveTo(x, y, z);
        return player;
    }

    private static void shaping(GameTestHelper helper, ServerLevel level, BlockPos pool) {
        BeadSouls.Soul door = BeadSouls.of(Blocks.OAK_DOOR);
        helper.assertTrue(door != null && door.width() == 3 && door.length() == 5, "an oak door's soul is " + door);
        Player player = player(helper, pool.getX() + 0.5, pool.getY() + 0.1, pool.getZ() + 0.5);
        helper.assertTrue(BeadShaping.shape(level, player, door, DOOR, pool, Direction.NORTH) == BeadShaping.Result.NO_STORMLIGHT,
                "beads were shaped with no Stormlight");
        long now = level.getGameTime();
        ItemStack sphere = new ItemStack(Highstorms.SPHERE.get());
        Highstorms.infuse(sphere, now);
        player.getInventory().setItem(3, sphere);
        double had = StormlightSupply.available(player);
        helper.assertTrue(Math.abs(had - 1) < 0.01, "a full mark holds " + had);
        helper.assertTrue(BeadShaping.shape(level, player, door, DOOR, pool, Direction.NORTH) == BeadShaping.Result.SHAPED,
                "a sphere's Stormlight doesn't shape a door");
        double spent = had - StormlightSupply.available(player);
        helper.assertTrue(spent >= door.cost() * BeadSettings.get().sphereCostFactor() - 0.01 && spent < 1,
                "the door took " + spent + " of a mark");
        int firm = 0;
        for (BlockPos p : BlockPos.betweenClosed(pool.offset(-3, 0, -3), pool.offset(3, 5, 3))) {
            if (level.getBlockState(p).is(SAContent.FIRM_BEADS.get())) {
                helper.assertTrue(p.getY() == pool.getY() + 1, "firm beads off the sea's surface");
                firm++;
            }
        }
        helper.assertTrue(level.getBlockEntity(pool.above()) instanceof FirmBeadsBlockEntity e && e.part() != null
                && e.part().object().equals(DOOR) && e.part().across() == 1 && e.part().along() == 2,
                "the middle of the door doesn't know it is one");
        helper.assertTrue(firm == 15, "a door of " + firm + " blocks, not 3 by 5");
        helper.assertTrue(Math.abs(player.getY() - (pool.getY() + 2)) < 1e-6, "not lifted onto the door: " + player.getY());

        // it runs down, is renewed whole by one touch, runs down again and is beads
        BlockPos at = pool.above();
        run(level, at);
        int worn = level.getBlockState(at).getValue(FirmBeadsBlock.FIRMNESS);
        helper.assertTrue(worn == BeadSettings.get().sphereFirmness() - 1, "worn to " + worn);
        helper.assertTrue(BeadShaping.renew(level, player, at.north()), "the door wasn't renewed");
        helper.assertTrue(level.getBlockState(at).getValue(FirmBeadsBlock.FIRMNESS) == BeadSettings.get().sphereFirmness(),
                "touching one part doesn't renew the rest");
        for (int i = 0; i <= BeadSettings.get().sphereFirmness(); i++) {
            run(level, at);
        }
        helper.assertTrue(BeadSea.isBeads(level, at), "the door didn't go back to beads: " + level.getBlockState(at));
        player.discard();
    }

    private static void run(ServerLevel level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        state.tick(level, pos, level.random);
    }

    private static void flowing(GameTestHelper helper, ServerLevel level, BlockPos pool) {
        BlockPos hole = pool.east();
        level.setBlock(hole, Blocks.AIR.defaultBlockState(), 2);
        BeadSea.flow(level, pool, pool.getY());
        helper.assertTrue(level.getBlockState(hole).isAir(), "beads ran in above their line");
        BeadSea.flow(level, pool, pool.getY() + 1);
        helper.assertTrue(BeadSea.isBeads(level, hole), "beads didn't close over a hole");
    }

    /** Every soul in the data names real blocks and can be shaped; a bead comes from what stands on the land. */
    private static void souls(GameTestHelper helper, ServerLevel level, BlockPos pool) {
        helper.assertTrue(BeadSouls.all().size() >= 10, "only " + BeadSouls.all().size() + " bead souls loaded");
        for (BeadSouls.Soul soul : BeadSouls.all()) {
            for (var object : soul.objects()) {
                Block block = BuiltInRegistries.BLOCK.get(object);
                helper.assertTrue(block != Blocks.AIR && BeadSouls.of(block) == soul,
                        soul.id() + "'s " + object + " has the soul " + BeadSouls.of(block));
            }
        }
        helper.assertTrue(BeadSouls.of(BeadSouls.listed(level.random)) != null, "a listed object has no soul");
        BlockPos top = pool.above(4);
        level.setBlock(top, Blocks.BOOKSHELF.defaultBlockState(), 3);
        boolean found = false;
        for (int i = 0; i < 200 && !found; i++) {
            found = BeadSouls.standing(level.getChunkAt(top), level.random) == Blocks.BOOKSHELF;
        }
        helper.assertTrue(found, "no bead of the bookshelf standing there");

        // with Stormlight at hand the impression is always sure
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        ItemStack sphere = new ItemStack(Highstorms.SPHERE.get());
        Highstorms.infuse(sphere, level.getGameTime());
        player.getInventory().setItem(3, sphere);
        BeadSouls.grab(level, player, pool);
        ItemStack bead = player.getInventory().items.stream().filter(i -> i.is(ShadesmarBeads.SOUL_BEAD.get()))
                .findFirst().orElse(ItemStack.EMPTY);
        helper.assertTrue(bead.get(ShadesmarBeads.SOUL.get()) != null, "no bead with a soul came up: " + bead);
        player.discard();
    }
}
