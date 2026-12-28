package com.porcupinestudios.tardisrb.gametest;

import com.porcupinestudios.ringbearer.api.RingBearerApi;
import com.porcupinestudios.ringbearer.api.logic.Circuit;
import com.porcupinestudios.ringbearer.api.logic.LogicTuning;
import com.porcupinestudios.ringbearer.api.logic.PartTypes;
import com.porcupinestudios.ringbearer.api.logic.Signal;
import com.porcupinestudios.tardisrb.TardisRB;
import com.porcupinestudios.tardisrb.wiring.Bus;
import com.porcupinestudios.tardisrb.wiring.Control;
import com.porcupinestudios.tardisrb.wiring.CoverBlock;
import com.porcupinestudios.tardisrb.wiring.DeskBlock;
import com.porcupinestudios.tardisrb.wiring.DeskBlockEntity;
import com.porcupinestudios.tardisrb.wiring.DisplayBlock;
import com.porcupinestudios.tardisrb.wiring.DisplayBlockEntity;
import com.porcupinestudios.tardisrb.wiring.End;
import com.porcupinestudios.tardisrb.wiring.LogicPanelBlock;
import com.porcupinestudios.tardisrb.wiring.LogicPanelBlockEntity;
import com.porcupinestudios.tardisrb.wiring.Wire;
import com.porcupinestudios.tardisrb.wiring.WireNet;
import com.porcupinestudios.tardisrb.wiring.WirePath;
import com.porcupinestudios.tardisrb.wiring.Wiring;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Buses, hubs, consoles, screens and covers, and that nothing gets out of step (docs/wiring.md). */
@GameTestHolder(TardisRB.MOD_ID)
@PrefixGameTestTemplate(false)
public final class ConsoleTests {
    private ConsoleTests() {}

    private static void floor(GameTestHelper h) {
        for (int x = 0; x < 8; x++) {
            for (int z = 0; z < 8; z++) {
                h.setBlock(x, 1, z, Blocks.STONE);
                for (int y = 2; y < 6; y++) {
                    h.setBlock(x, y, z, Blocks.AIR);
                }
            }
        }
    }

    private static DeskBlockEntity desk(GameTestHelper h, BlockPos at, boolean left, boolean right) {
        h.setBlock(at, Wiring.desk(DeskBlock.Shape.DESK, "iron").defaultBlockState()
                .setValue(DeskBlock.FACING, Direction.NORTH).setValue(DeskBlock.LEFT, left).setValue(DeskBlock.RIGHT, right));
        return h.getBlockEntity(at);
    }

    /** Fits a control by its slot; returns its line. */
    private static int fit(GameTestHelper h, DeskBlockEntity be, Control c, int x, int y, String name) {
        Component problem = be.fit(c, (x + c.w / 2.0) * DeskBlock.WIDE, (y + c.h / 2.0) * DeskBlock.HIGH);
        h.assertTrue(problem == null, name + ": " + (problem == null ? "" : problem.getString()));
        DeskBlockEntity.Fitted f = be.controls().get(be.controls().size() - 1);
        be.edit(player(h), f.line(), name, 3, false);
        return f.line();
    }

    private static ServerPlayer player(GameTestHelper h) {
        return net.neoforged.neoforge.common.util.FakePlayerFactory.getMinecraft(h.getLevel());
    }

    private static Component bus(GameTestHelper h, BlockPos a, BlockPos b, int size) {
        return WireNet.get(h.getLevel()).layBus(h.getLevel(), h.absolutePos(a), h.absolutePos(b), size, List.of())
                .orElse(null);
    }

    private static void laid(GameTestHelper h, Component problem) {
        h.assertTrue(problem == null, "no bus: " + (problem == null ? "" : problem.getString()));
    }

    private static double shown(DeskBlockEntity be, int line) {
        return be.line(line).value();
    }

    /** A console is never more than a bus: 8 slots, 8 lines, nothing overlaps, and no row needs more than the biggest. */
    @GameTest(template = "platform", batch = "consoles")
    public static void aConsoleNeverNeedsMoreThanABus(GameTestHelper h) {
        floor(h);
        java.util.Random r = new java.util.Random(5);
        int biggest = Wiring.BUSES.stream().mapToInt(b -> b.get().lines()).max().orElse(0);
        for (var d : Wiring.DESKS) {
            h.assertTrue(d.get().lines() >= DeskBlock.COLUMNS * DeskBlock.ROWS, "a slot without a line");
            h.assertTrue(d.get().lines() * LogicTuning.get().joined() <= biggest, "a full row is more than one bus");
        }
        for (int round = 0; round < 40; round++) {
            h.setBlock(3, 2, 3, Blocks.AIR);
            DeskBlockEntity be = desk(h, new BlockPos(3, 2, 3), false, false);
            for (int i = 0; i < 20; i++) {
                be.fit(Control.values()[r.nextInt(Control.values().length)], r.nextDouble() * 16, r.nextDouble() * 12);
            }
            boolean[][] used = new boolean[DeskBlock.COLUMNS][DeskBlock.ROWS];
            for (DeskBlockEntity.Fitted f : be.controls()) {
                for (int x = 0; x < f.control().w; x++) {
                    for (int y = 0; y < f.control().h; y++) {
                        h.assertTrue(!used[f.x() + x][f.y() + y], "two controls on one slot: " + be.controls());
                        used[f.x() + x][f.y() + y] = true;
                    }
                }
            }
            h.assertTrue(be.controls().stream().map(DeskBlockEntity.Fitted::line).distinct().count()
                    == be.controls().size() && be.controls().size() <= be.block().lines(), "lines " + be.controls());
            h.assertTrue(be.controls().stream().allMatch(f -> f.control().gives == f.name().isEmpty()),
                    "only what takes a value in has a label from the start: " + be.controls());
            List<String> labels = be.controls().stream().map(DeskBlockEntity.Fitted::name).filter(n -> !n.isEmpty())
                    .toList();
            h.assertTrue(labels.stream().distinct().count() == labels.size(), "two inputs of one label");
        }
        h.succeed();
    }

    /** One bus on any of a row of consoles joins all of them, through a hub, to machines on two sides, by name. */
    @GameTest(template = "platform", batch = "consoles", timeoutTicks = 100)
    public static void aBusBranchesAtAHub(GameTestHelper h) {
        floor(h);
        DeskBlockEntity a = desk(h, new BlockPos(3, 2, 1), false, true);
        DeskBlockEntity b = desk(h, new BlockPos(2, 2, 1), true, false);
        h.assertTrue(DeskBlock.row(h.getLevel(), h.absolutePos(new BlockPos(3, 2, 1))).size() == 2, "not a row");
        int throttle = fit(h, a, Control.LEVER, 0, 0, "Throttle");
        int heading = fit(h, a, Control.DIAL, 2, 0, "Heading");
        int land = fit(h, b, Control.SWITCH, 0, 0, "Land");
        int heat = fit(h, b, Control.GAUGE, 2, 0, "Heat");
        DeskBlockEntity thrusters = desk(h, new BlockPos(6, 2, 6), false, false);
        int t1 = fit(h, thrusters, Control.GAUGE, 0, 0, "Throttle 1");
        int t2 = fit(h, thrusters, Control.GAUGE, 2, 0, "Throttle 2");
        DeskBlockEntity ring = desk(h, new BlockPos(1, 2, 6), false, false);
        int r1 = fit(h, ring, Control.GAUGE, 0, 0, "heading");
        int r2 = fit(h, ring, Control.LAMP, 2, 0, "Land");
        int r3 = fit(h, ring, Control.LEVER, 3, 0, "Heat");
        BlockPos hub = new BlockPos(4, 2, 4);
        h.setBlock(hub, Wiring.HUB.get());
        laid(h, bus(h, new BlockPos(2, 2, 1), hub, 4));
        laid(h, bus(h, hub, new BlockPos(6, 2, 6), 4));
        laid(h, bus(h, new BlockPos(1, 2, 6), hub, 4));
        a.set(throttle, 11);
        a.set(heading, 6);
        b.set(land, 1);
        ring.set(r3, 9);
        WireNet net = WireNet.get(h.getLevel());
        h.runAfterDelay(4, () -> {
            h.assertTrue(shown(thrusters, t1) == 11 && shown(thrusters, t2) == 11, "Throttle reached " + shown(thrusters,
                    t1) + " and " + shown(thrusters, t2));
            h.assertTrue(shown(ring, r1) == 6 && shown(ring, r2) == 1, "the ring got " + shown(ring, r1) + ", "
                    + shown(ring, r2));
            h.assertTrue(shown(b, heat) == 9, "Heat came back as " + shown(b, heat));
            // the line that goes to both thrusters is one line of the bus
            Bus first = net.buses().stream().filter(x -> x.b().equals(h.absolutePos(hub)) && x.a().equals(
                    h.absolutePos(new BlockPos(2, 2, 1)))).findFirst().orElseThrow();
            h.assertTrue(net.used(first.id()) == 4 && net.strands(first.id()).size() == 5, "lines " + net.used(first.id()));
            // a new name follows to the other end, and new controls find their match by themselves
            a.edit(player(h), throttle, "Power", 5, false);
            h.assertTrue(net.into(new End(h.absolutePos(new BlockPos(6, 2, 6)), "line" + t1)).isEmpty()
                    || net.into(new End(h.absolutePos(new BlockPos(6, 2, 6)), "line" + t1)).get().color() == 5,
                    "the strand kept its old colour");
            h.setBlock(hub, Blocks.AIR);
        });
        h.runAfterDelay(40, () -> {
            h.assertTrue(net.buses().stream().noneMatch(x -> x.a().equals(h.absolutePos(hub))
                    || x.b().equals(h.absolutePos(hub))), "buses hang from a hub that is gone");
            h.assertTrue(Signal.none(shown(ring, r1)), "a cut bus still gives " + shown(ring, r1));
            h.succeed();
        });
    }

    private static WireNet.Choice choice(GameTestHelper h, DeskBlockEntity be, int line, String name) {
        return WireNet.get(h.getLevel()).choices(h.getLevel(), be.end(line)).stream().filter(c -> c.name().getString()
                .equals(name)).findFirst().orElseThrow(() -> new net.minecraft.gametest.framework.GameTestAssertException(
                        "no choice " + name));
    }

    private static void choose(GameTestHelper h, DeskBlockEntity be, int line, String name) {
        WireNet.get(h.getLevel()).choose(h.getLevel(), be.end(line), choice(h, be, line, name).end())
                .ifPresent(e -> h.fail(name + ": " + e.getString()));
    }

    /**
     * Controls have no names; their lines do. A bus lays with nothing in common, says what is left, and the player picks
     * where each line goes. That stays so whatever happens after: a bigger bus, more controls, or taking one off again.
     */
    @GameTest(template = "platform", batch = "consoles", timeoutTicks = 60)
    public static void aPlayerPicksWhereALineGoes(GameTestHelper h) {
        floor(h);
        BlockPos p = new BlockPos(3, 2, 1);
        BlockPos q = new BlockPos(4, 2, 6);
        DeskBlockEntity a = desk(h, p, false, false);
        DeskBlockEntity b = desk(h, q, false, false);
        for (Control c : List.of(Control.LEVER, Control.LEVER, Control.SWITCH)) {
            h.assertTrue(a.fit(c, (a.controls().size() + 0.5) * DeskBlock.WIDE, 0) == null, "no room");
        }
        int throttle = fit(h, b, Control.GAUGE, 0, 0, "Throttle");
        int heat = fit(h, b, Control.GAUGE, 2, 0, "Heat");
        int land = fit(h, b, Control.LAMP, 0, 1, "Land");
        WireNet net = WireNet.get(h.getLevel());
        laid(h, bus(h, p, q, 4));
        Bus bus = net.buses().get(net.buses().size() - 1);
        h.assertTrue(net.used(bus.id()) == 0 && net.loose(h.getLevel(), bus, true).size() == 3
                && net.loose(h.getLevel(), bus, false).size() == 3, "it guessed: " + net.strands(bus.id()));
        // a lever can't work a lamp
        h.assertTrue(net.choices(h.getLevel(), a.end(0)).size() == 2 && net.choices(h.getLevel(), a.end(2)).size() == 3,
                "choices " + net.choices(h.getLevel(), a.end(0)) + net.choices(h.getLevel(), a.end(2)));
        choose(h, a, 0, "Throttle");
        choose(h, a, 1, "Heat");
        choose(h, a, 2, "Land");
        h.assertTrue(a.line(0).name().equals("Throttle") && a.line(2).name().equals("Land"), "lines " + a.controls());
        // a name of the player's own keeps the line where it is
        a.edit(player(h), 0, "Main power", 3, false);
        // an input that had a line gets the new one, and one taken off stays off
        choose(h, a, 0, "Heat");
        choose(h, a, 2, "Land");
        DeskBlock.row(h.getLevel(), h.absolutePos(p));
        net.refresh(h.getLevel(), h.absolutePos(p));
        laid(h, bus(h, p, q, 8));
        h.assertTrue(net.into(b.end(land)).isEmpty(), "a line taken off came back");
        h.assertTrue(net.into(b.end(throttle)).orElseThrow().from().equals(a.end(0))
                && net.into(b.end(heat)).orElseThrow().from().equals(a.end(0)), "the bigger bus lost what was picked");
        a.set(0, 9);
        a.set(1, 4);
        h.runAfterDelay(3, () -> {
            h.assertTrue(shown(b, throttle) == 9 && shown(b, heat) == 9, "it carries " + shown(b, throttle) + " and "
                    + shown(b, heat));
            // picked from the other end
            choose(h, b, land, a.line(2).title().getString());
            h.assertTrue(net.into(b.end(land)).isPresent(), "an input could not pick its line");
            h.succeed();
        });
    }

    /** Wires come out where the player put them, each at a place of its own, and what is laid follows. */
    @GameTest(template = "platform", batch = "consoles", timeoutTicks = 60)
    public static void wiresComeOutWhereTheyWerePut(GameTestHelper h) {
        floor(h);
        BlockPos p = new BlockPos(3, 2, 3);
        BlockPos q = new BlockPos(6, 2, 6);
        DeskBlockEntity a = desk(h, p, false, false);
        DeskBlockEntity b = desk(h, q, false, false);
        for (int i = 0; i < 4; i++) {
            fit(h, a, Control.SWITCH, i, 0, "S" + i);
            fit(h, b, Control.LAMP, i, 0, "S" + i);
        }
        lay(h, p, "line0", q, "line0");
        int left = DeskBlockEntity.Side.LEFT.ordinal() * DeskBlockEntity.PLACES;
        a.outlet(0, left + 5);
        a.outlet(1, left + 6);
        a.outlet(2, left + 5); // taken: line 0 goes back to where it was
        Direction west = DeskBlockEntity.Side.LEFT.of(a.getBlockState());
        h.assertTrue(a.port("line1").side() == west && a.port("line2").side() == west && a.port("line0").side()
                != west, "sides " + a.outlets());
        h.assertTrue(a.outlets().get(2) == left + 5 && a.outlets().values().stream().distinct().count() == 4,
                "places " + a.outlets());
        WireNet net = WireNet.get(h.getLevel());
        h.assertTrue(net.into(b.end(0)).isPresent(), "its wire was cut");
        // nothing comes out of the wall
        a.outlets(DeskBlockEntity.Side.LEFT.ordinal());
        h.setBlock(p.relative(west), Blocks.STONE);
        h.assertTrue(a.ports().stream().noneMatch(x -> x.side() == west), "a wire comes out into a block");
        h.setBlock(p.relative(west), Blocks.AIR);
        net.cut(h.getLevel(), b.end(0));
        a.exit(DeskBlockEntity.Side.LEFT.ordinal());
        laid(h, bus(h, p, q, 8));
        Bus bus = net.buses().get(net.buses().size() - 1);
        h.assertTrue(bus.path().get(0).cell().equals(h.absolutePos(p).relative(west)), "the bus leaves at " + bus.path());
        a.exit(DeskBlockEntity.Side.FRONT.ordinal());
        h.assertTrue(net.buses().stream().filter(x -> x.id() == bus.id()).findFirst().orElseThrow().path().get(0).cell()
                .equals(h.absolutePos(p).relative(Direction.NORTH)), "the bus did not follow");
        h.succeed();
    }

    /** Labels go anywhere on the surface and never off it, however odd the numbers sent, and are saved. */
    @GameTest(template = "platform", batch = "consoles")
    public static void labelsStayOnTheConsole(GameTestHelper h) {
        floor(h);
        DeskBlockEntity a = desk(h, new BlockPos(3, 2, 3), false, false);
        fit(h, a, Control.LEVER, 0, 0, "Throttle");
        a.label(-1, new DeskBlockEntity.Label(3.3, 7.7, 2, 14, "Engines"));
        a.label(-1, new DeskBlockEntity.Label(900, -900, 900, 99, "x".repeat(400)));
        a.label(-1, new DeskBlockEntity.Label(Double.NaN, Double.POSITIVE_INFINITY, Double.NaN, -4, "odd"));
        double end = a.block().shape().length() - DeskBlock.TOP;
        h.assertTrue(a.labels().size() == 3 && a.labels().get(0).x() == 3.3 && a.labels().stream().allMatch(l -> l.x() >= 0
                && l.x() <= 16 && l.y() - l.size() / 2 >= -DeskBlock.TOP - 1e-6 && l.y() + l.size() / 2 <= end + 1e-6
                && l.text().length() <= Circuit.LABEL), "labels " + a.labels());
        for (int i = 0; i < 100; i++) {
            a.label(-1, new DeskBlockEntity.Label(4, 4, 1, 0, "n" + i));
        }
        h.assertTrue(a.labels().size() == DeskBlockEntity.LABELS, "there are " + a.labels().size());
        a.outlet(0, DeskBlockEntity.Side.FRONT.ordinal() * DeskBlockEntity.PLACES + 2);
        a.outlet(0, 9999);
        a.exit(-7);
        List<DeskBlockEntity.Label> was = a.labels();
        CompoundTag tag = a.saveWithoutMetadata(h.getLevel().registryAccess());
        while (!a.labels().isEmpty()) {
            a.label(0, null);
        }
        a.loadWithComponents(tag, h.getLevel().registryAccess());
        h.assertTrue(a.labels().equals(was) && a.line(0).outlet() == DeskBlockEntity.Side.FRONT.ordinal()
                * DeskBlockEntity.PLACES + 2, "loaded as " + a.labels());
        h.assertTrue(a.move(0, 3, 0) && !a.move(0, 3, 1) && !a.move(0, -1, 0), "a control was moved off the console");
        h.succeed();
    }

    /** Too small a bus says which one would do and changes nothing; a bigger one takes the old one's place. */
    @GameTest(template = "platform", batch = "consoles", timeoutTicks = 60)
    public static void aBiggerBusTakesTheOldOnesPlace(GameTestHelper h) {
        floor(h);
        BlockPos p = new BlockPos(3, 2, 1);
        BlockPos q = new BlockPos(4, 2, 6);
        DeskBlockEntity a = desk(h, p, false, false);
        DeskBlockEntity b = desk(h, q, false, false);
        for (int i = 0; i < 4; i++) {
            fit(h, a, Control.SWITCH, i, 0, "S" + i);
            fit(h, b, Control.LAMP, i, 0, "S" + i);
        }
        laid(h, bus(h, p, q, 4));
        WireNet net = WireNet.get(h.getLevel());
        fit(h, a, Control.SWITCH, 0, 1, "S4");
        fit(h, b, Control.LAMP, 0, 1, "S4");
        h.assertTrue(net.unmatched(h.getLevel(), h.absolutePos(p)) == 1, "it should be one line short");
        int before = net.wires().size();
        h.assertTrue(bus(h, p, q, 4) != null, "five lines went into a bus of four");
        h.assertTrue(net.wires().size() == before, "a refused bus changed something");
        laid(h, bus(h, p, q, 8));
        List<Bus> mine = net.buses().stream().filter(x -> x.joins(h.absolutePos(p), h.absolutePos(q))).toList();
        h.assertTrue(mine.size() == 1 && mine.get(0).size() == 8 && net.used(mine.get(0).id()) == 5, "buses " + mine);
        a.set(4, 1);
        h.runAfterDelay(3, () -> {
            h.assertTrue(shown(b, 4) == 1, "the fifth line carries " + shown(b, 4));
            h.succeed();
        });
    }

    /** Buses of every tier keep on the surfaces, and their strands inside the casing, side by side. */
    @GameTest(template = "platform", batch = "consoles")
    public static void strandsNeverTouchInABus(GameTestHelper h) {
        floor(h);
        for (int x = 0; x < 8; x++) {
            h.setBlock(x, 2, 4, Blocks.STONE);
        }
        BlockPos p = new BlockPos(2, 2, 1);
        BlockPos q = new BlockPos(5, 2, 6);
        fit(h, desk(h, p, false, false), Control.SWITCH, 0, 0, "A");
        fit(h, desk(h, q, false, false), Control.LAMP, 0, 0, "A");
        for (int size : new int[] {4, 8, 16, 32}) {
            laid(h, bus(h, p, q, size));
            Bus b = WireNet.get(h.getLevel()).buses().stream().filter(x -> x.joins(h.absolutePos(p), h.absolutePos(q)))
                    .findFirst().orElseThrow();
            h.assertTrue(b.size() == size && WirePath.stands(h.getLevel(), b.path()), "size " + b.size());
            for (int i = 0; i < size; i++) {
                h.assertTrue(Math.abs(b.across(i)) + WirePath.PX / 2 <= b.half() + 1e-6
                        && b.above(i) + WirePath.PX / 2 <= b.height() + 1e-6, "line " + i + " of " + size + " sticks out");
                for (int j = 0; j < i; j++) {
                    // no two lie in the same place; layers may rest on each other
                    double dx = Math.abs(b.across(i) - b.across(j));
                    double dy = Math.abs(b.above(i) - b.above(j));
                    h.assertTrue(dx > 0.9 * WirePath.PX || dy > 0.9 * WirePath.PX, "lines " + i + " and " + j + " of "
                            + size + " touch");
                }
            }
        }
        h.succeed();
    }

    /** Values wired into any block of a joined screen show on all of it, under the name of what gives them. */
    @GameTest(template = "platform", batch = "consoles", timeoutTicks = 60)
    public static void screensJoinAndShowWhatIsWiredIn(GameTestHelper h) {
        floor(h);
        BlockPos p = new BlockPos(3, 2, 1);
        DeskBlockEntity a = desk(h, p, false, false);
        int speed = fit(h, a, Control.DRUM, 0, 0, "Speed");
        fit(h, a, Control.SWITCH, 0, 1, "Alarm");
        for (int x = 2; x <= 4; x++) {
            for (int y = 2; y <= 4; y++) {
                h.setBlock(x, y, 7, Blocks.STONE);
                h.setBlock(x, y, 6, Wiring.DISPLAY.get().defaultBlockState().setValue(DisplayBlock.FACING, Direction.NORTH));
            }
        }
        // facing north, the reader's left is east
        DisplayBlockEntity be = h.getBlockEntity(new BlockPos(4, 2, 6));
        h.assertTrue(be.corner() && be.width() == 3 && be.height() == 3, "joined as " + be.width() + "x" + be.height());
        laid(h, bus(h, p, new BlockPos(3, 2, 6), 4));
        a.set(speed, 128);
        h.runAfterDelay(4, () -> {
            List<DisplayBlockEntity.Cell> cells = be.cells();
            h.assertTrue(cells.size() == 2, "it shows " + cells);
            DisplayBlockEntity.Shown s = cells.stream().map(DisplayBlockEntity.Cell::shown)
                    .filter(x -> x.name().equals("Speed")).findFirst().orElseThrow();
            h.assertTrue(s.value() == 128 && s.kind() == Signal.NUMBER, "Speed shows " + s);
            h.setBlock(4, 4, 6, Blocks.AIR);
            h.assertTrue(be.width() == 3 && be.height() == 2, "after losing a corner: " + be.width() + "x" + be.height());
        });
        h.runAfterDelay(30, () -> {
            h.assertTrue(be.cells().size() == 2, "the values were lost with the corner");
            h.succeed();
        });
    }

    /** Wires run on inside a cover; it can be clicked through with the tool, and falls off with its floor. */
    @GameTest(template = "platform", batch = "consoles", timeoutTicks = 80)
    public static void coversHideWiresWithoutCuttingThem(GameTestHelper h) {
        floor(h);
        BlockPos p = new BlockPos(3, 2, 1);
        BlockPos q = new BlockPos(3, 2, 6);
        DeskBlockEntity a = desk(h, p, false, false);
        DeskBlockEntity b = desk(h, q, false, false);
        int from = fit(h, a, Control.LEVER, 0, 0, "Throttle");
        int to = fit(h, b, Control.GAUGE, 0, 0, "Throttle");
        laid(h, bus(h, p, q, 32));
        WireNet net = WireNet.get(h.getLevel());
        List<Wire.Step> was = net.buses().stream().filter(x -> x.joins(h.absolutePos(p), h.absolutePos(q))).findFirst()
                .orElseThrow().path();
        ServerPlayer player = player(h);
        player.setGameMode(GameType.CREATIVE);
        for (Wire.Step s : was) {
            ItemStack cover = new ItemStack(Wiring.COVER.get());
            player.setItemInHand(InteractionHand.MAIN_HAND, cover);
            BlockPos on = s.cell().relative(s.face());
            cover.useOn(new UseOnContext(h.getLevel(), player, InteractionHand.MAIN_HAND, cover, new BlockHitResult(
                    Vec3.atCenterOf(s.cell()), s.face().getOpposite(), on, false)));
            BlockState c = h.getLevel().getBlockState(s.cell());
            h.assertTrue(c.is(Wiring.COVER.get()) && c.getValue(CoverBlock.on(s.face())), "no cover at " + s);
            h.assertTrue(c.getValue(CoverBlock.THICK), "a thin cover over a 32-line bus");
            h.assertTrue(((com.porcupinestudios.tardisrb.wiring.CoverBlockEntity) h.getLevel().getBlockEntity(s.cell()))
                    .looks().get(s.face()).is(Blocks.STONE), "it doesn't look like the floor");
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Wiring.SPOOL.get()));
            h.assertTrue(c.getShape(h.getLevel(), s.cell(), CollisionContext.of(player))
                    .isEmpty() && !c.getCollisionShape(h.getLevel(), s.cell()).isEmpty(), "the tool should reach through");
            player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        }
        a.set(from, 13);
        h.runAfterDelay(5, () -> {
            h.assertTrue(net.buses().stream().anyMatch(x -> x.path().equals(was)), "the bus moved or was cut");
            h.assertTrue(shown(b, to) == 13, "it carries " + shown(b, to));
            h.getLevel().setBlockAndUpdate(was.get(1).cell().relative(was.get(1).face()), Blocks.AIR.defaultBlockState());
        });
        h.runAfterDelay(10, () -> {
            h.assertTrue(!h.getLevel().getBlockState(was.get(1).cell()).is(Wiring.COVER.get()), "a cover hangs in the air");
            h.succeed();
        });
    }

    // ------------------------------------------------------------------ in step

    private static Circuit.Part part(int id, String type, int x, int y) {
        return Circuit.Part.fresh(id, PartTypes.get(RingBearerApi.id(type)), x, y);
    }

    private static LogicPanelBlockEntity panel(GameTestHelper h, BlockPos at) {
        LogicPanelBlock block = Wiring.SMALL.get();
        BlockState s = block.defaultBlockState().setValue(LogicPanelBlock.FACING, Direction.NORTH);
        BlockPos p = h.absolutePos(at);
        h.getLevel().setBlock(p, s, Block.UPDATE_ALL);
        block.setPlacedBy(h.getLevel(), p, s, null, ItemStack.EMPTY);
        return LogicPanelBlock.board(h.getLevel(), p);
    }

    private static void lay(GameTestHelper h, BlockPos a, String from, BlockPos b, String to) {
        WireNet.get(h.getLevel()).lay(h.getLevel(), new End(h.absolutePos(a), from), new End(h.absolutePos(b), to), 1,
                List.of()).ifPresent(e -> h.fail(from + " to " + to + ": " + e.getString()));
    }

    /**
     * A small machine that shows any slip: a switch goes through a Splitter to two panels at once, one adds up what its
     * loop holds, and the other compares both.
     */
    private record Rig(DeskBlockEntity desk, LogicPanelBlockEntity first, LogicPanelBlockEntity second) {
        static Rig build(GameTestHelper h, boolean otherOrder) {
            floor(h);
            BlockPos d = new BlockPos(1, 2, 1);
            BlockPos s = new BlockPos(4, 2, 2);
            BlockPos p = new BlockPos(2, 2, 5);
            BlockPos q = new BlockPos(5, 2, 5);
            Rig r = new Rig(ConsoleTests.desk(h, d, false, false), panel(h, p), panel(h, q));
            h.setBlock(s, Wiring.SPLITTER.get());
            fit(h, r.desk, Control.LEVER, 0, 0, "Lever");
            List<Runnable> wires = new ArrayList<>(List.of(
                    () -> lay(h, d, "line0", s, "in"),
                    () -> lay(h, s, "out0", p, "in0"),
                    () -> lay(h, s, "out1", q, "in0"),
                    () -> lay(h, p, "out0", q, "in1")));
            r.first.edit(r.first.circuit().terminal(true, 0, new Circuit.Terminal("Sum", Signal.NUMBER, 1)));
            if (otherOrder) {
                java.util.Collections.reverse(wires);
            }
            wires.forEach(Runnable::run);
            Circuit one = r.first.circuit().with(part(1, "memory", 9, 2)).with(part(2, "add", 20, 2))
                    .with(part(3, "clock", 9, 10).set(0, 2).set(1, 2)).joined(3, 0, 1, 1, 0)
                    .joined(1, 0, 2, 0, 0).joined(-1, 0, 2, 1, 0).joined(2, 0, 1, 0, 0).joined(2, 0, -1, 0, 0);
            h.assertTrue(r.first.edit(one), "the first board was refused");
            Circuit two = r.second.circuit().terminal(true, 0, new Circuit.Terminal("Sum", Signal.NUMBER, 1))
                    .with(part(1, "add", 9, 2)).joined(-1, 0, 1, 0, 0).joined(-2, 0, 1, 1, 0).joined(1, 0, -1, 0, 0);
            h.assertTrue(r.second.edit(two), "the second board was refused");
            return r;
        }

        /** Everything there is to see this tick. */
        String now() {
            return first.board().output(0) + "/" + second.board().input(0) + "/" + second.board().input(1) + "/"
                    + second.board().output(0);
        }
    }

    private static final int[] PLAY = {0, 3, 3, 7, 0, 15, 15, 1, 2, 2, 9, 0, 0, 4, 12, 5, 5, 5, 8, 0};

    /**
     * Plays the same thing three times: as it is, with the server held up at random for as long as three ticks, and with
     * the wires laid in the opposite order. Every tick of all three has to be the same.
     */
    @GameTest(template = "platform", batch = "wiring_lag", timeoutTicks = 400)
    public static void lagAndWireOrderChangeNothing(GameTestHelper h) {
        List<List<String>> traces = new ArrayList<>();
        java.util.Random r = new java.util.Random(11);
        for (int round = 0; round < 3; round++) {
            int run = round;
            Rig[] rig = new Rig[1];
            List<String> trace = new ArrayList<>();
            traces.add(trace);
            int start = 5 + round * 60;
            h.runAtTickTime(start, () -> {
                WireNet net = WireNet.get(h.getLevel());
                new ArrayList<>(net.wires()).stream().filter(w -> h.absolutePos(new BlockPos(4, 2, 4)).closerThan(w.from().pos(), 6))
                        .forEach(w -> net.cut(h.getLevel(), w.id()));
                rig[0] = Rig.build(h, run == 2);
            });
            for (int t = 0; t < 50; t++) {
                int at = t;
                h.runAtTickTime(start + 5 + t, () -> {
                    if (run == 1 && r.nextInt(3) == 0) {
                        try {
                            Thread.sleep(r.nextInt(150));
                        } catch (InterruptedException e) {
                            Thread.currentThread().interrupt();
                        }
                    }
                    if (at > 0) {
                        trace.add(rig[0].now());
                    }
                    rig[0].desk.set(0, PLAY[at / 2 % PLAY.length]);
                });
            }
        }
        h.runAtTickTime(200, () -> {
            h.assertTrue(new java.util.HashSet<>(traces.get(0)).size() > 10, "nothing happened: " + traces.get(0));
            for (int i = 1; i < 3; i++) {
                for (int t = 0; t < traces.get(0).size(); t++) {
                    h.assertTrue(traces.get(0).get(t).equals(traces.get(i).get(t)), (i == 1 ? "lag" : "wire order")
                            + " changed tick " + t + ": " + traces.get(0).get(t) + " became " + traces.get(i).get(t));
                }
            }
            h.succeed();
        });
    }

    /** With one machine of a ship in a chunk that isn't running, all of it stands still, and then goes on as if nothing was. */
    @GameTest(template = "platform", batch = "wiring_asleep", timeoutTicks = 120)
    public static void aHalfLoadedShipWaitsAsOne(GameTestHelper h) {
        Rig rig = Rig.build(h, false);
        rig.desk.set(0, 1);
        String[] seen = new String[2];
        BlockPos far = h.absolutePos(new BlockPos(5, 2, 5));
        h.runAfterDelay(20, () -> WireNet.ASLEEP.add(far));
        h.runAfterDelay(21, () -> seen[0] = rig.now());
        h.runAfterDelay(50, () -> {
            seen[1] = rig.now();
            WireNet.ASLEEP.remove(far);
            h.assertTrue(seen[0].equals(seen[1]), "it ran on while a part of it slept: " + seen[0] + ", " + seen[1]);
        });
        h.runAfterDelay(60, () -> {
            double sum = rig.first.board().output(0);
            double other = rig.second.board().input(1);
            h.assertTrue(!rig.now().equals(seen[1]), "it never woke up: " + rig.now());
            h.assertTrue(sum == other, "the panels are out of step: " + sum + " and " + other);
            h.succeed();
        });
    }

    /** What is saved is all there is: a machine loaded from it goes on tick for tick like the one that never stopped. */
    @GameTest(template = "platform", batch = "wiring_restart", timeoutTicks = 100)
    public static void aRestartGoesOnWhereItStopped(GameTestHelper h) {
        Rig rig = Rig.build(h, false);
        rig.desk.set(0, 3);
        List<String> on = new ArrayList<>();
        h.runAfterDelay(20, () -> {
            var reg = h.getLevel().registryAccess();
            CompoundTag a = rig.first.saveWithoutMetadata(reg);
            CompoundTag b = rig.second.saveWithoutMetadata(reg);
            CompoundTag d = rig.desk.saveWithoutMetadata(reg);
            String then = rig.now();
            for (int t = 1; t <= 10; t++) {
                h.runAfterDelay(t, () -> on.add(rig.now()));
            }
            h.runAfterDelay(20, () -> {
                rig.first.loadWithComponents(a, reg);
                rig.second.loadWithComponents(b, reg);
                rig.desk.loadWithComponents(d, reg);
                h.assertTrue(rig.now().equals(then), "loaded as " + rig.now() + ", saved as " + then);
            });
            for (int t = 1; t <= 10; t++) {
                int at = t;
                h.runAfterDelay(20 + t, () -> h.assertTrue(rig.now().equals(on.get(at - 1)), "tick " + at + " after loading: "
                        + rig.now() + ", without: " + on.get(at - 1)));
            }
            h.runAfterDelay(32, h::succeed);
        });
    }
}
