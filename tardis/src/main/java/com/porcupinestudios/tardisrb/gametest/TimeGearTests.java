package com.porcupinestudios.tardisrb.gametest;

import com.porcupinestudios.ringbearer.api.ApiComponents;
import com.porcupinestudios.ringbearer.api.history.HistoryLog;
import com.porcupinestudios.ringbearer.api.history.HistoryTypes;
import com.porcupinestudios.ringbearer.api.paradox.Paradox;
import com.porcupinestudios.ringbearer.api.record.BlockLog;
import com.porcupinestudios.ringbearer.api.time.TimeCharge;
import com.porcupinestudios.tardisrb.TardisRB;
import com.porcupinestudios.tardisrb.block.TardisBlocks;
import com.porcupinestudios.tardisrb.net.TimeNet;
import com.porcupinestudios.tardisrb.progression.TardisContent;
import com.porcupinestudios.tardisrb.time.PastWorlds;
import com.porcupinestudios.tardisrb.time.TimeTravel;
import com.porcupinestudios.tardisrb.time.gear.GearTuning;
import com.porcupinestudios.tardisrb.time.gear.PastView;
import com.porcupinestudios.tardisrb.time.gear.TimeMarks;
import com.porcupinestudios.tardisrb.time.gear.TimeTransit;
import com.porcupinestudios.tardisrb.time.gear.TimelineBuilder;
import com.porcupinestudios.tardisrb.time.gear.WatchTravel;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * The personal time gear (Kayla 2026-12-02: "Add the chrono-glasses (port) and handheld time-watch from dr who"):
 * the Chrono-Glasses show a block as it was and follow the playhead and the present; taking them off ends the view;
 * the Time Watch jumps one traveller back for its fuel (the world round them rewinding on the way: Kayla's
 * "playing the deltas in reverse in a timelapse") and brings them home, but not out of an unravelling past; the
 * timeline holds sessions, trips and markers.
 */
@GameTestHolder(TardisRB.MOD_ID)
@PrefixGameTestTemplate(false)
public final class TimeGearTests {
    private TimeGearTests() {}

    @GameTest(template = "platform", timeoutTicks = 400)
    public static void theGlassesShowThePastAndFollowThePlayhead(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        MinecraftServer server = level.getServer();
        ServerPlayer player = TimeTravelTests.mockPlayer(helper);
        BlockPos at = helper.absolutePos(new BlockPos(2, 2, 2));
        BlockPos later = helper.absolutePos(new BlockPos(4, 2, 2));
        player.teleportTo(level, at.getX() + 0.5, at.getY(), at.getZ() - 2.5, 0, 0);
        // a builder's changes: natural ones this close together merge into none (recorder.mergeTicks)
        String builder = BlockLog.player(UUID.randomUUID());
        BlockLog.get(server).claim(level, at, builder);
        level.setBlockAndUpdate(at, Blocks.GOLD_BLOCK.defaultBlockState());
        long placed = TimeTravel.now(server);
        long within = TardisContent.tuning().timeTravel().presentWithin();
        helper.runAfterDelay(20, () -> {
            long seen = TimeTravel.now(server);
            helper.runAfterDelay(within + 20, () -> {
                BlockLog.get(server).claim(level, at, builder);
                level.setBlockAndUpdate(at, Blocks.AIR.defaultBlockState());
                // without the glasses there is nothing to see
                PastView.start(player, seen);
                helper.assertTrue(!PastView.viewing(player), "looked without the glasses");
                player.setItemSlot(EquipmentSlot.HEAD, new ItemStack(TardisBlocks.CHRONO_GLASSES.get()));
                PastView.start(player, seen);
                helper.assertTrue(PastView.viewing(player), "the glasses showed nothing");
                helper.runAfterDelay(3, () -> {
                    BlockState then = PastView.pastAt(player, at).orElse(null);
                    helper.assertTrue(then != null && then.is(Blocks.GOLD_BLOCK), "the past's block: " + then);
                    // back before it was placed: the past is the present there (air)
                    PastView.seek(player, placed - 5);
                    helper.assertTrue(PastView.pastAt(player, at).isEmpty(), "the block outlived the rewind");
                    PastView.seek(player, seen);
                    helper.assertTrue(PastView.pastAt(player, at).map(s -> s.is(Blocks.GOLD_BLOCK)).orElse(false),
                            "the block didn't come back on the replay");
                    // the present moves on: a new block wasn't there then
                    BlockLog.get(server).claim(level, later, builder);
                    level.setBlockAndUpdate(later, Blocks.DIAMOND_BLOCK.defaultBlockState());
                    int refresh = GearTuning.get().glasses().refreshTicks();
                    helper.runAfterDelay(refresh + 2, () -> {
                        helper.assertTrue(PastView.pastAt(player, later).map(BlockState::isAir).orElse(false),
                                "the present's new block shows in the past: " + PastView.pastAt(player, later));
                        // taking the glasses off ends it
                        player.setItemSlot(EquipmentSlot.HEAD, ItemStack.EMPTY);
                        helper.runAfterDelay(2, () -> {
                            try {
                                helper.assertTrue(!PastView.viewing(player), "the view outlived the glasses");
                                helper.succeed();
                            } finally {
                                level.setBlockAndUpdate(later, Blocks.AIR.defaultBlockState());
                                server.getPlayerList().remove(player);
                            }
                        });
                    });
                });
            });
        });
    }

    @GameTest(template = "platform", timeoutTicks = 1400)
    public static void theWatchJumpsForItsFuelAndComesHome(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        MinecraftServer server = level.getServer();
        long wait = Math.max(1, 400 - TimeTravel.now(server) / 2 - 200);
        helper.runAfterDelay(Math.min(wait, 150), () -> {
            ServerPlayer player = TimeTravelTests.mockPlayer(helper);
            // a block set just now: the timelapse on the way back shows it gone
            BlockPos mark = helper.absolutePos(new BlockPos(3, 2, 4));
            Runnable cleanup = () -> {
                TimeTravel.home(player);
                level.setBlockAndUpdate(mark, Blocks.AIR.defaultBlockState());
                server.getPlayerList().remove(player);
            };
            BlockPos at = helper.absolutePos(new BlockPos(6, 2, 2));
            player.teleportTo(level, at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 0, 0);
            player.setGameMode(GameType.SURVIVAL); // the test server's players are creative, who pay nothing
            long now = TimeTravel.now(server);
            long target = Math.max(0, now - 200);
            int[] price = new int[2];
            int[] shortest = new int[1];
            boolean[] rewound = new boolean[2];
            step(helper, cleanup, () -> {
                helper.assertTrue(target < now - TardisContent.tuning().timeTravel().presentWithin(),
                        "not far enough into the game to go back: " + now);
                // not holding it
                Component no = WatchTravel.jump(player, target);
                helper.assertTrue(!TimeTransit.travelling(player), "set off without the watch: " + no.getString());
                player.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(TardisBlocks.TIME_WATCH.get()));
                // no fuel
                WatchTravel.jump(player, target);
                helper.assertTrue(!TimeTransit.travelling(player), "set off without fuel");
                List<long[]> cost = TimeNet.Watch.cost(new long[] {TardisContent.tuning().timeTravel().fuelTier(),
                    TardisContent.tuning().timeTravel().fuelBase(), TardisContent.tuning().timeTravel().fuelPerDay(),
                    TardisContent.tuning().timeTravel().fuelMax()}, new long[] {4, 0, 0, 0},
                        GearTuning.get().watch().fuelMultiplier(), now, target);
                price[0] = (int) cost.get(0)[0];
                long fare = cost.get(0)[1];
                ItemStack cell = new ItemStack(Items.AMETHYST_SHARD);
                cell.set(ApiComponents.TIME_CHARGE.get(), new TimeCharge(price[0], fare + 100, fare + 1000));
                player.getInventory().add(cell);
                BlockLog.get(server).claim(level, mark, BlockLog.player(UUID.randomUUID()));
                level.setBlockAndUpdate(mark, Blocks.GOLD_BLOCK.defaultBlockState());
                helper.assertTrue(TimeTransit.timelapse(player, target), "no timelapse for a trip the recorder holds");
                shortest[0] = TimeTransit.shortest(player, Optional.of(target));
                Component went = WatchTravel.jump(player, target);
                // on the way: not there yet, nothing paid yet, and nothing hurts between times
                helper.assertTrue(TimeTransit.travelling(player), "didn't set off: " + went.getString());
                helper.assertTrue(TimeTravel.timeOf(player).isEmpty(), "landed at once, with no passage");
                helper.assertTrue(!player.hurt(player.damageSources().magic(), 4), "hurt between times");
                helper.assertTrue(WatchTravel.jump(player, target).getString().contains("already"),
                        "set off twice");
                helper.assertTrue(PastView.scripted(player), "no timelapse on the way");
            });
            int max = GearTuning.get().transit().maxTicks() + GearTuning.get().transit().rewind().flashTicks();
            long left = TimeTravel.now(server);
            // on the way the playhead runs back past the block's setting: the timelapse shows it gone
            Runnable watch = () -> {
                if (PastView.scripted(player) && PastView.pastAt(player, mark).map(BlockState::isAir).orElse(false)) {
                    rewound[0] = true;
                }
            };
            whenLanded(helper, player, max + 20, cleanup, watch, () -> {
                helper.assertTrue(rewound[0], "the timelapse never showed the new block gone");
                helper.assertTrue(!PastView.viewing(player), "the timelapse outlived the passage");
                helper.assertTrue(TimeTravel.now(server) - left >= shortest[0] - 1,
                        "landed before the passage's shortest time: " + (TimeTravel.now(server) - left) + " of "
                                + shortest[0]);
                helper.assertTrue(TimeTravel.timeOf(player).isPresent(), "didn't jump");
                helper.assertTrue(PastWorlds.isPast(player.level().dimension()), "not in a past world");
                helper.assertTrue(player.serverLevel().getChunkSource().getChunkNow(player.chunkPosition().x + 1,
                        player.chunkPosition().z) != null, "landed before the place round them was made: own chunk "
                        + (player.serverLevel().getChunkSource().getChunkNow(player.chunkPosition().x,
                                player.chunkPosition().z) != null) + " in " + player.level().dimension().location()
                        + " after " + (TimeTravel.now(server) - left));
                helper.assertTrue(TimeCharge.total(player.getInventory(), price[0]) == 100, "fuel taken: "
                        + TimeCharge.total(player.getInventory(), price[0]));
                // it rests before the next jump
                WatchTravel.home(player);
                helper.assertTrue(!TimeTransit.travelling(player), "set off home while the watch rested");
                player.getCooldowns().removeCooldown(TardisBlocks.TIME_WATCH.get());
                // an unravelling past holds on
                String past = TimeTravel.pastId(player.getUUID(), TimeTravel.visit(server, player.getUUID())
                        .orElseThrow());
                Paradox.get(server).set(past, 65);
                Component held = WatchTravel.home(player);
                helper.assertTrue(!TimeTransit.travelling(player), "set off out of an unravelling past: "
                        + held.getString());
                Paradox.get(server).set(past, 10);
                Component home = WatchTravel.home(player);
                helper.assertTrue(TimeTransit.travelling(player), "didn't set off home: " + home.getString());
                // going home the timelapse plays forwards: the block set after the moment comes back
                Runnable forward = () -> {
                    if (PastView.scripted(player) && PastView.pastAt(player, mark).map(s -> s.is(Blocks.GOLD_BLOCK))
                            .orElse(false)) {
                        rewound[1] = true;
                    }
                };
                whenLanded(helper, player, max + 20, cleanup, forward, () -> {
                    helper.assertTrue(rewound[1], "the timelapse home never showed the block set since");
                    helper.assertTrue(TimeTravel.timeOf(player).isEmpty(), "didn't come home");
                    helper.assertTrue(!PastWorlds.isPast(player.level().dimension()), "still in the past world");
                    cleanup.run();
                    helper.succeed();
                });
            });
        });
    }

    /** Runs a test step; if it fails, cleans up first. */
    private static void step(GameTestHelper helper, Runnable cleanup, Runnable body) {
        try {
            body.run();
        } catch (RuntimeException e) {
            cleanup.run();
            throw e;
        }
    }

    /** Waits (a tick at a time, at most {@code left}) for a passage through time to end, then runs {@code then}. */
    private static void whenLanded(GameTestHelper helper, ServerPlayer player, int left, Runnable cleanup,
            Runnable each, Runnable then) {
        if (!TimeTransit.travelling(player)) {
            step(helper, cleanup, then);
        } else if (left <= 0) {
            step(helper, cleanup, () -> helper.fail("still on the way through time"));
        } else {
            step(helper, cleanup, each);
            helper.runAfterDelay(1, () -> whenLanded(helper, player, left - 1, cleanup, each, then));
        }
    }

    @GameTest(template = "platform", timeoutTicks = 200)
    public static void theTimelineHoldsSessionsTripsAndMarkers(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        MinecraftServer server = level.getServer();
        ServerPlayer player = TimeTravelTests.mockPlayer(helper);
        try {
            long now = TimeTravel.now(server);
            helper.assertTrue(!HistoryLog.get(server).between(0, now, HistoryTypes.JOINED).stream()
                    .filter(e -> e.data().hasUUID("player") && e.data().getUUID("player").equals(player.getUUID()))
                    .toList().isEmpty(), "coming online isn't in the history");
            helper.assertTrue(TimeMarks.get(server).add(Math.max(0, now - 50), "Here", player.getUUID(),
                    "time-traveller", Level.OVERWORLD), "the marker wasn't added");
            TimeTravel.send(player, 0, Optional.empty());
            TimeTravel.home(player);
            TimeNet.Timeline t = TimelineBuilder.build(player, TimeNet.Timeline.FROM_GLASSES);
            helper.assertTrue(t.rows().stream().anyMatch(r -> r.player().equals(player.getUUID())
                    && r.spans().length >= 2), "no session for the player: " + t.rows());
            helper.assertTrue(t.trips().stream().anyMatch(r -> r.player().equals(player.getUUID()) && r.moment() == 0),
                    "the trip isn't on the timeline");
            TimeNet.Timeline.Mark mark = t.marks().stream().filter(m -> m.name().equals("Here") && m.mine())
                    .findFirst().orElse(null);
            helper.assertTrue(mark != null, "the marker isn't on the timeline");
            helper.assertTrue(!TimeMarks.get(server).remove(mark.id(), java.util.UUID.randomUUID(), false),
                    "someone else took the marker away");
            helper.assertTrue(TimeMarks.get(server).remove(mark.id(), player.getUUID(), false),
                    "its owner couldn't take it away");
            helper.assertTrue(t.dayStarts().length >= 1 && t.now() >= now, "no days");
            helper.succeed();
        } finally {
            server.getPlayerList().remove(player);
        }
    }
}
