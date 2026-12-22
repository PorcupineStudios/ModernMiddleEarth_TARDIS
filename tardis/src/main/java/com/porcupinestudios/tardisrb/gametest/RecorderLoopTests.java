package com.porcupinestudios.tardisrb.gametest;

import com.porcupinestudios.ringbearer.api.ApiConfig;
import com.porcupinestudios.ringbearer.api.record.BlockChange;
import com.porcupinestudios.ringbearer.api.record.BlockLog;
import com.porcupinestudios.tardisrb.TardisRB;
import java.util.ArrayList;
import java.util.List;
import java.util.TreeMap;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ComparatorBlock;
import net.minecraft.world.level.block.HopperBlock;
import net.minecraft.world.level.block.ObserverBlock;
import net.minecraft.world.level.block.RepeaterBlock;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.HopperBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * The block recorder's loops (Kayla 2026-12-02: "detect create and redstone loops"): a real observer clock and a
 * machine-like cycle run by a fake player are found while they run and kept as loops, the recorder still answers
 * what the block was at any moment, and the quiet-time sweep finds a loop the watchers had no room for.
 */
@GameTestHolder(TardisRB.MOD_ID)
@PrefixGameTestTemplate(false)
public final class RecorderLoopTests {
    private RecorderLoopTests() {}

    /** The block at {@code pos} at the end of tick {@code m}, as the recorder tells it (null: no record up to then). */
    private static BlockState recorded(BlockLog log, BlockPos pos, long m) {
        BlockState s = null;
        for (BlockChange c : log.changes(Level.OVERWORLD, new ChunkPos(pos), 0, m)) {
            if (c.pos().equals(pos)) {
                s = c.after();
            }
        }
        return s;
    }

    @GameTest(template = "platform", timeoutTicks = 200)
    public static void aRedstoneClockIsKeptAsALoop(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        MinecraftServer server = level.getServer();
        BlockLog log = BlockLog.get(server);
        BlockPos a = helper.absolutePos(new BlockPos(1, 2, 1));
        BlockPos b = a.east();
        long found = log.loopStats().found();
        // two observers watching each other: the smallest redstone clock there is
        level.setBlockAndUpdate(a, Blocks.OBSERVER.defaultBlockState().setValue(ObserverBlock.FACING, Direction.EAST));
        level.setBlockAndUpdate(b, Blocks.OBSERVER.defaultBlockState().setValue(ObserverBlock.FACING, Direction.WEST));
        TreeMap<Long, BlockState> seen = new TreeMap<>();
        long t0 = server.overworld().getGameTime();
        helper.onEachTick(() -> seen.put(server.overworld().getGameTime(), level.getBlockState(a)));
        helper.runAfterDelay(120, () -> {
            try {
                long changes = seen.values().stream().distinct().count();
                helper.assertTrue(changes >= 2, "the observers never clocked: " + seen.values().stream().distinct()
                        .toList());
                helper.assertTrue(log.looping(Level.OVERWORLD, a) && log.looping(Level.OVERWORLD, b),
                        "the clock isn't a loop (" + log.loopStats() + ")");
                helper.assertTrue(log.loopStats().found() >= found + 2, "loops found: " + log.loopStats());
                int wrong = 0;
                List<String> misses = new ArrayList<>();
                for (var e : seen.tailMap(t0 + 40).entrySet()) {
                    long m = e.getKey();
                    BlockState now = recorded(log, a, m);
                    BlockState before = recorded(log, a, m - 1);
                    if (e.getValue() != now && e.getValue() != before) {
                        wrong++;
                        misses.add(m - t0 + ": " + e.getValue().getValue(ObserverBlock.POWERED));
                    }
                }
                helper.assertTrue(wrong == 0, "the recorder gets the clock wrong at " + misses);
                helper.succeed();
            } finally {
                level.setBlockAndUpdate(a, Blocks.AIR.defaultBlockState());
                level.setBlockAndUpdate(b, Blocks.AIR.defaultBlockState());
            }
        });
    }

    /**
     * A hopper clock (Kayla 2026-12-02: "make sure loop detection works for hopper clocks too"): two hoppers passing
     * one item back and forth, each locked by a comparator reading the other. Its hoppers, comparators and wires all
     * change on a steady beat, with the hoppers' contents (block entity data) cycling with them.
     */
    @GameTest(template = "platform", timeoutTicks = 400)
    public static void aHopperClockIsKeptAsALoop(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        MinecraftServer server = level.getServer();
        BlockLog log = BlockLog.get(server);
        Rotation turn = helper.getTestRotation();
        // A and B pass the item; comparator CA reads A and (by wire) locks B, CB reads B and locks A
        BlockPos a = helper.absolutePos(new BlockPos(1, 2, 2));
        BlockPos b = helper.absolutePos(new BlockPos(2, 2, 2));
        BlockPos ca = helper.absolutePos(new BlockPos(1, 2, 3));
        BlockPos cb = helper.absolutePos(new BlockPos(2, 2, 1));
        BlockPos[] wires = {helper.absolutePos(new BlockPos(1, 2, 4)), helper.absolutePos(new BlockPos(2, 2, 4)),
                helper.absolutePos(new BlockPos(2, 2, 0)), helper.absolutePos(new BlockPos(1, 2, 0))};
        // the last step into each hopper is a repeater: a wire beside a comparator would bend towards it
        BlockPos ra = helper.absolutePos(new BlockPos(2, 2, 3));
        BlockPos rb = helper.absolutePos(new BlockPos(1, 2, 1));
        List<BlockPos> all = new ArrayList<>(List.of(a, b, ca, cb, ra, rb));
        all.addAll(List.of(wires));
        for (BlockPos p : all) {
            level.setBlockAndUpdate(p.below(), Blocks.STONE.defaultBlockState());
        }
        long found = log.loopStats().found();
        level.setBlockAndUpdate(a, Blocks.HOPPER.defaultBlockState()
                .setValue(HopperBlock.FACING, turn.rotate(Direction.EAST)));
        level.setBlockAndUpdate(b, Blocks.HOPPER.defaultBlockState()
                .setValue(HopperBlock.FACING, turn.rotate(Direction.WEST)));
        for (BlockPos w : wires) {
            level.setBlockAndUpdate(w, Blocks.REDSTONE_WIRE.defaultBlockState());
        }
        level.setBlockAndUpdate(ca, Blocks.COMPARATOR.defaultBlockState()
                .setValue(ComparatorBlock.FACING, turn.rotate(Direction.NORTH))); // reads A to its north, powers south
        level.setBlockAndUpdate(cb, Blocks.COMPARATOR.defaultBlockState()
                .setValue(ComparatorBlock.FACING, turn.rotate(Direction.SOUTH))); // reads B to its south, powers north
        level.setBlockAndUpdate(ra, Blocks.REPEATER.defaultBlockState()
                .setValue(RepeaterBlock.FACING, turn.rotate(Direction.SOUTH))); // from CA's wire into B
        level.setBlockAndUpdate(rb, Blocks.REPEATER.defaultBlockState()
                .setValue(RepeaterBlock.FACING, turn.rotate(Direction.NORTH))); // from CB's wire into A
        if (level.getBlockEntity(a) instanceof HopperBlockEntity h) {
            h.setItem(0, new ItemStack(Items.CAKE)); // one unstackable item: the comparators give 3, enough for 3 wires
        }
        TreeMap<Long, BlockState> seenA = new TreeMap<>();
        TreeMap<Long, BlockState> seenCa = new TreeMap<>();
        long t0 = server.overworld().getGameTime();
        helper.onEachTick(() -> {
            seenA.put(server.overworld().getGameTime(), level.getBlockState(a));
            seenCa.put(server.overworld().getGameTime(), level.getBlockState(ca));
        });
        helper.runAfterDelay(300, () -> {
            try {
                StringBuilder now = new StringBuilder();
                for (BlockPos p : all) {
                    now.append(helper.relativePos(p).toShortString()).append('=').append(level.getBlockState(p))
                            .append(level.getBlockEntity(p) instanceof HopperBlockEntity h ? h.getItem(0) : "")
                            .append("; ");
                }
                helper.assertTrue(seenA.values().stream().distinct().count() >= 2,
                        "the hopper clock never ticked: " + now);
                List<String> notLooping = new ArrayList<>();
                for (BlockPos p : all) {
                    if (!log.looping(Level.OVERWORLD, p)) {
                        notLooping.add(helper.relativePos(p).toShortString() + " "
                                + BuiltInRegistries.BLOCK.getKey(level.getBlockState(p).getBlock()).getPath());
                    }
                }
                helper.assertTrue(notLooping.isEmpty(), "not kept as loops: " + notLooping + " (" + log.loopStats()
                        + ")");
                helper.assertTrue(log.loopStats().found() >= found + all.size(), "loops found: " + log.loopStats());
                List<String> misses = new ArrayList<>();
                for (var seen : List.of(seenA, seenCa)) {
                    BlockPos p = seen == seenA ? a : ca;
                    for (var e : seen.tailMap(t0 + 60).entrySet()) {
                        long m = e.getKey();
                        if (e.getValue() != recorded(log, p, m) && e.getValue() != recorded(log, p, m - 1)) {
                            misses.add(helper.relativePos(p).toShortString() + " @" + (m - t0));
                        }
                    }
                }
                helper.assertTrue(misses.isEmpty(), "the recorder gets the clock wrong at " + misses);
                helper.succeed();
            } finally {
                for (BlockPos p : all) {
                    level.setBlockAndUpdate(p, Blocks.AIR.defaultBlockState());
                }
            }
        });
    }

    /**
     * A machine-like cycle with a speed that doesn't divide a tick (a cycle every 13 1/3 ticks), run by a fake player
     * as a deployer is: stone placed, turned to cobblestone, broken.
     */
    private static void runMachine(GameTestHelper helper, BlockPos pos, String actor, int cycles,
            TreeMap<Long, BlockState> beats) {
        ServerLevel level = helper.getLevel();
        MinecraftServer server = level.getServer();
        BlockState[] steps = {Blocks.STONE.defaultBlockState(), Blocks.COBBLESTONE.defaultBlockState(),
                Blocks.AIR.defaultBlockState()};
        long t0 = server.overworld().getGameTime() + 2;
        for (int c = 0; c < cycles; c++) {
            for (int k = 0; k < steps.length; k++) {
                beats.put(t0 + Math.round(c * 40 / 3.0) + k * 4L, steps[k]);
            }
        }
        helper.onEachTick(() -> {
            BlockState s = beats.get(server.overworld().getGameTime());
            if (s != null && level.getBlockState(pos) != s) {
                level.setBlockAndUpdate(pos, s);
                BlockLog.get(server).claim(level, pos, actor);
            }
        });
    }

    /** Whether the recorder has the block right in the middle of each step of the machine's cycle. */
    private static List<Long> wrongMoments(BlockLog log, BlockPos pos, TreeMap<Long, BlockState> beats, long from) {
        List<Long> wrong = new ArrayList<>();
        Long prev = null;
        for (var e : beats.tailMap(from).entrySet()) {
            if (prev != null && e.getKey() - prev >= 4) {
                long mid = prev + (e.getKey() - prev) / 2;
                if (recorded(log, pos, mid) != beats.get(prev)) {
                    wrong.add(mid);
                }
            }
            prev = e.getKey();
        }
        return wrong;
    }

    @GameTest(template = "platform", timeoutTicks = 500)
    public static void aMachineCycleIsKeptAsALoopAndEndsWhenSomeoneStepsIn(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        MinecraftServer server = level.getServer();
        BlockLog log = BlockLog.get(server);
        BlockPos pos = helper.absolutePos(new BlockPos(3, 2, 3));
        String deployer = BlockLog.player(UUID.randomUUID());
        TreeMap<Long, BlockState> beats = new TreeMap<>();
        long taken = log.loopStats().beats();
        runMachine(helper, pos, deployer, 25, beats);
        long end = beats.lastKey();
        helper.runAtTickTime(end - server.overworld().getGameTime() + helper.getTick() - 20, () -> {
            helper.assertTrue(log.looping(Level.OVERWORLD, pos), "the machine isn't a loop: " + log.loopStats());
        });
        helper.runAfterDelay(end - server.overworld().getGameTime() + 3, () -> {
            helper.assertTrue(log.loopStats().beats() >= taken + 50, "beats taken by the loop: "
                    + (log.loopStats().beats() - taken));
            List<Long> wrong = wrongMoments(log, pos, beats, beats.firstKey());
            helper.assertTrue(wrong.isEmpty(), "the recorder gets the machine wrong at " + wrong);
            // someone else steps in: the loop ends and their change is recorded as theirs
            level.setBlockAndUpdate(pos, Blocks.GOLD_BLOCK.defaultBlockState());
            String player = BlockLog.player(UUID.randomUUID());
            log.claim(level, pos, player);
            helper.runAfterDelay(2, () -> {
                helper.assertTrue(!log.looping(Level.OVERWORLD, pos), "the loop outlived the player's change");
                BlockChange last = log.firstChangeAfter(Level.OVERWORLD, pos, end);
                helper.assertTrue(last != null && last.after().is(Blocks.GOLD_BLOCK) && last.actor().equals(player),
                        "the player's change: " + last);
                helper.assertTrue(wrongMoments(log, pos, beats, beats.firstKey()).isEmpty(),
                        "ending the loop lost its beats");
                level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
                helper.succeed();
            });
        });
    }

    @GameTest(template = "platform", timeoutTicks = 700, batch = "recorder_sweep") // alone: it turns watching off
    public static void theQuietTimeSweepFindsWhatTheWatchersMissed(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        MinecraftServer server = level.getServer();
        BlockLog log = BlockLog.get(server);
        BlockPos pos = helper.absolutePos(new BlockPos(2, 2, 4));
        int trackers = ApiConfig.RECORDER_LOOP_TRACKERS.get();
        ApiConfig.RECORDER_LOOP_TRACKERS.set(0); // no room to watch: only the sweep can find it
        double busy = ApiConfig.RECORDER_LOOP_SWEEP_BUSY_MS.get();
        // nor may the server's own quiet-time sweep come first: this test counts what its own sweep folds
        ApiConfig.RECORDER_LOOP_SWEEP_BUSY_MS.set(0.0);
        TreeMap<Long, BlockState> beats = new TreeMap<>();
        runMachine(helper, pos, BlockLog.player(UUID.randomUUID()), 40, beats);
        long end = beats.lastKey();
        helper.runAfterDelay(end - server.overworld().getGameTime() + 3, () -> {
            ApiConfig.RECORDER_LOOP_TRACKERS.set(trackers);
            ApiConfig.RECORDER_LOOP_SWEEP_BUSY_MS.set(busy);
            long folded = log.loopStats().folded();
            List<Long> wrongBefore = wrongMoments(log, pos, beats, beats.firstKey());
            helper.assertTrue(wrongBefore.isEmpty(), "the raw record is wrong at " + wrongBefore);
            // first among the changes in memory, then (once sealed) in the files
            log.sweep(server.overworld().getGameTime(), System.nanoTime() + 2_000_000_000L);
            boolean inMemory = log.loopStats().folded() > folded;
            if (!inMemory) {
                log.sealAll();
                for (int i = 0; i < 10_000 && log.loopStats().folded() == folded; i++) {
                    log.sweep(server.overworld().getGameTime(), System.nanoTime() + 2_000_000_000L);
                }
            }
            helper.assertTrue(log.loopStats().folded() > folded, "the sweep found no loop: " + log.loopStats());
            List<Long> wrong = wrongMoments(log, pos, beats, beats.firstKey());
            helper.assertTrue(wrong.isEmpty(), "after folding the recorder is wrong at " + wrong);
            log.sealAll();
            List<Long> sealed = wrongMoments(log, pos, beats, beats.firstKey());
            helper.assertTrue(sealed.isEmpty(), "once sealed the recorder is wrong at " + sealed);
            helper.succeed();
        });
    }
}
