package com.porcupinestudios.tardisrb.gametest;

import com.porcupinestudios.ringbearer.api.RingBearerApi;
import com.porcupinestudios.ringbearer.api.logic.Circuit;
import com.porcupinestudios.ringbearer.api.logic.LogicTuning;
import com.porcupinestudios.ringbearer.api.logic.PartTypes;
import com.porcupinestudios.ringbearer.api.logic.Signal;
import com.porcupinestudios.ringbearer.api.logic.SignalPorts;
import com.porcupinestudios.tardisrb.TardisRB;
import com.porcupinestudios.tardisrb.wiring.End;
import com.porcupinestudios.tardisrb.wiring.LogicPanelBlock;
import com.porcupinestudios.tardisrb.wiring.LogicPanelBlockEntity;
import com.porcupinestudios.tardisrb.wiring.PlateBlock;
import com.porcupinestudios.tardisrb.wiring.Ports;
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
import net.minecraft.nbt.NbtOps;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeverBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.AttachFace;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Wires, logic panels and plates in the world (docs/wiring.md); the parts themselves: the API's LogicTest. */
@GameTestHolder(TardisRB.MOD_ID)
@PrefixGameTestTemplate(false)
public final class WiringTests {
    private static final BlockPos LEVER = new BlockPos(1, 2, 1);
    private static final BlockPos PANEL = new BlockPos(3, 2, 4);
    private static final BlockPos LAMP = new BlockPos(6, 2, 1);

    private WiringTests() {}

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

    private static LogicPanelBlockEntity panel(GameTestHelper h, LogicPanelBlock block, BlockPos at) {
        BlockState s = block.defaultBlockState().setValue(LogicPanelBlock.FACING, Direction.NORTH);
        BlockPos p = h.absolutePos(at);
        h.getLevel().setBlock(p, s, Block.UPDATE_ALL);
        block.setPlacedBy(h.getLevel(), p, s, null, ItemStack.EMPTY);
        LogicPanelBlockEntity be = LogicPanelBlock.board(h.getLevel(), p);
        h.assertTrue(be != null, "no board in the panel");
        return be;
    }

    private static Circuit.Part part(int id, String type, int x, int y) {
        return Circuit.Part.fresh(id, PartTypes.get(RingBearerApi.id(type)), x, y);
    }

    private static End end(GameTestHelper h, BlockPos at, String port) {
        return new End(h.absolutePos(at), port);
    }

    private static void lay(GameTestHelper h, End from, End to) {
        WireNet.get(h.getLevel()).lay(h.getLevel(), from, to, 14, List.of())
                .ifPresent(e -> h.fail("no wire from " + from + " to " + to + ": " + e.getString()));
    }

    private static void lever(GameTestHelper h, boolean on) {
        h.setBlock(LEVER, Blocks.LEVER.defaultBlockState().setValue(LeverBlock.FACE, AttachFace.FLOOR)
                .setValue(LeverBlock.POWERED, on));
    }

    /** A lever, a Not on a small panel and a lamp on a Signal Plate, joined by two wires. */
    private static LogicPanelBlockEntity inverter(GameTestHelper h) {
        floor(h);
        lever(h, false);
        LogicPanelBlockEntity be = panel(h, Wiring.SMALL.get(), PANEL);
        h.setBlock(LAMP, Wiring.SIGNAL_PLATE.get());
        h.setBlock(LAMP.east(), Blocks.REDSTONE_LAMP);
        lay(h, end(h, LEVER, Ports.REDSTONE), end(h, PANEL, "in0"));
        h.assertTrue(be.circuit().inputs().get(0).kind() == Signal.SWITCH, "the socket didn't take the lever's kind");
        lay(h, end(h, PANEL, "out0"), end(h, LAMP, "in"));
        h.assertTrue(be.edit(be.circuit().with(part(1, "not", 10, 3)).joined(-1, 0, 1, 0, 0).joined(1, 0, -1, 0, 0)),
                "the panel refused one gate");
        h.assertTrue(be.circuit().wires().size() == 2, "wires on the board: " + be.circuit().wires());
        return be;
    }

    private static void lamp(GameTestHelper h, boolean on) {
        h.assertBlockProperty(LAMP.east(), BlockStateProperties.LIT, on);
    }

    @GameTest(template = "platform", batch = "wiring", timeoutTicks = 100)
    public static void aLeverRunsThroughAGateToALamp(GameTestHelper h) {
        inverter(h);
        h.startSequence().thenIdle(12).thenExecute(() -> lamp(h, true)).thenExecute(() -> lever(h, true))
                .thenIdle(12).thenExecute(() -> lamp(h, false)).thenExecute(() -> lever(h, false)).thenIdle(12)
                .thenExecute(() -> lamp(h, true)).thenSucceed();
    }

    /** The circuit, its memory and the wires come back from what is saved. */
    @GameTest(template = "platform", batch = "wiring", timeoutTicks = 60)
    public static void boardsAndWiresSurviveSaving(GameTestHelper h) {
        LogicPanelBlockEntity be = inverter(h);
        be.edit(be.circuit().with(part(2, "memory", 10, 8).named("Home X").rest(0, 420).rest(1, 1)));
        h.runAfterDelay(5, () -> {
            var reg = h.getLevel().registryAccess();
            LogicPanelBlockEntity copy = new LogicPanelBlockEntity(be.getBlockPos(), be.getBlockState());
            copy.loadWithComponents(be.saveWithoutMetadata(reg), reg);
            h.assertTrue(copy.circuit().equals(be.circuit()), "the circuit changed: " + copy.circuit());
            h.assertTrue(copy.board().remembered(2)[0] == 420, "the memory was lost");
            var net = WireNet.get(h.getLevel());
            var tag = net.save(new CompoundTag(), reg);
            List<Wire> back = Wire.CODEC.listOf().parse(NbtOps.INSTANCE, tag.get("wires"))
                    .getOrThrow();
            h.assertTrue(back.equals(List.copyOf(net.wires())), "the wires changed");
            h.succeed();
        });
    }

    /** An input takes one wire, and an on/off socket no level. */
    @GameTest(template = "platform", batch = "wiring")
    public static void portsRefuseWhatDoesNotFit(GameTestHelper h) {
        inverter(h);
        WireNet net = WireNet.get(h.getLevel());
        h.assertTrue(net.lay(h.getLevel(), end(h, LEVER, Ports.REDSTONE), end(h, PANEL, "in0"), 0, List.of())
                .isPresent(), "a second wire went into one input");
        h.setBlock(1, 2, 6, Wiring.SIGNAL_PLATE.get().defaultBlockState().setValue(PlateBlock.OTHER, true));
        LogicPanelBlockEntity be = LogicPanelBlock.board(h.getLevel(), h.absolutePos(PANEL));
        be.edit(be.circuit().terminal(false, 1, new Circuit.Terminal("Doors", Signal.SWITCH, 3))
                .with(part(5, "and", 10, 8)).joined(-2, 0, 5, 0, 0));
        h.assertTrue(net.lay(h.getLevel(), end(h, new BlockPos(1, 2, 6), "out"), end(h, PANEL, "in1"), 0, List.of())
                .isPresent(), "a level went into an on/off socket");
        h.assertTrue(net.lay(h.getLevel(), end(h, PANEL, "in1"), end(h, LAMP, "in"), 0, List.of()).isPresent(),
                "a wire started from an input");
        h.succeed();
    }

    /** Of two inputs whose wires are cut, one goes to no signal and the one that keeps holds what it was set to. */
    @GameTest(template = "platform", batch = "wiring", timeoutTicks = 60)
    public static void aSetInputKeepsItsValueWhenCut(GameTestHelper h) {
        LogicPanelBlockEntity be = inverter(h);
        WireNet net = WireNet.get(h.getLevel());
        be.edit(be.circuit().terminal(false, 1, be.circuit().inputs().get(1).of(Signal.SWITCH).keeping(true)));
        lay(h, end(h, LEVER, Ports.REDSTONE), end(h, PANEL, "in1"));
        lever(h, true);
        h.runAfterDelay(5, () -> {
            h.assertTrue(be.board().input(0) == 1 && be.board().input(1) == 1, "the lever should reach both");
            net.cut(h.getLevel(), end(h, PANEL, "in0"));
            net.cut(h.getLevel(), end(h, PANEL, "in1"));
        });
        h.runAfterDelay(10, () -> {
            h.assertTrue(Signal.none(be.board().input(0)), "a plain input should drop to no signal");
            h.assertTrue(be.board().input(1) == 1, "a set input should keep 1, not " + be.board().input(1));
            h.succeed();
        });
    }

    /** Building over a wire moves it; walling it in cuts it, and its input hears that there is no signal. */
    @GameTest(template = "platform", batch = "wiring", timeoutTicks = 60)
    public static void aWireGoesRoundWhatIsBuiltOnIt(GameTestHelper h) {
        LogicPanelBlockEntity be = inverter(h);
        WireNet net = WireNet.get(h.getLevel());
        End in = end(h, PANEL, "in0");
        lever(h, true);
        Wire was = net.into(in).orElseThrow();
        BlockPos on = was.path().get(was.path().size() / 2).cell();
        h.runAfterDelay(5, () -> h.getLevel().setBlockAndUpdate(on, Blocks.STONE.defaultBlockState()));
        h.runAfterDelay(10, () -> {
            Wire now = net.into(in).orElse(null);
            h.assertTrue(now != null, "the wire was cut although there was a way round");
            h.assertTrue(now.path().stream().noneMatch(s -> s.cell().equals(on)), "it still lies in the stone");
            h.assertTrue(be.board().input(0) == 1, "it carries " + be.board().input(0));
            h.setBlock(LEVER, Blocks.AIR);
        });
        h.runAfterDelay(40, () -> {
            h.assertTrue(net.into(in).isEmpty(), "a wire hangs from a lever that is gone");
            h.assertTrue(Signal.none(be.board().input(0)), "a cut wire should give no signal");
            h.succeed();
        });
    }

    /** Wires up a wall and over an edge stay on surfaces, in lanes of their own. */
    @GameTest(template = "platform", batch = "wiring")
    public static void wiresLieOnSurfacesAndNeverTouch(GameTestHelper h) {
        floor(h);
        for (int x = 0; x < 8; x++) {
            h.setBlock(x, 2, 4, Blocks.STONE);
            h.setBlock(x, 3, 4, Blocks.STONE);
        }
        LogicPanelBlockEntity be = panel(h, Wiring.LARGE.get(), new BlockPos(5, 2, 6));
        LogicTuning.Panel limits = be.limits();
        h.assertTrue(limits.inputs() == 16 && be.circuit().inputs().size() == 16, "limits " + limits);
        WireNet net = WireNet.get(h.getLevel());
        for (int i = 0; i < 6; i++) {
            h.setBlock(i, 2, 1, Wiring.SIGNAL_PLATE.get().defaultBlockState().setValue(PlateBlock.OTHER, true));
        }
        // whatever order they are laid in, over the wall and with it gone
        for (int round = 0; round < 16; round++) {
            if (round == 8) {
                for (int x = 0; x < 8; x++) {
                    h.setBlock(x, 3, 4, Blocks.AIR);
                    h.setBlock(x, 2, 4, Blocks.AIR);
                }
            }
            List<Integer> order = new ArrayList<>(List.of(0, 1, 2, 3, 4, 5));
            if (round % 8 > 0) {
                java.util.Collections.shuffle(order, new java.util.Random(round));
            }
            for (int i : order) {
                lay(h, end(h, new BlockPos(i, 2, 1), "out"), end(h, new BlockPos(5, 2, 6), "in" + (round % 2 * 3 + i)));
            }
            apart(h, be.getBlockPos(), "round " + round + " " + order);
            for (int i : order) {
                net.cut(h.getLevel(), end(h, new BlockPos(i, 2, 1), "out"));
            }
        }
        h.succeed();
    }

    private static void apart(GameTestHelper h, BlockPos panel, String what) {
        List<Wire> mine = WireNet.get(h.getLevel()).wires().stream().filter(w -> w.to().pos().equals(panel)).toList();
        h.assertTrue(mine.size() == 6, "wires " + mine.size());
        for (Wire w : mine) {
            h.assertTrue(WirePath.stands(h.getLevel(), w.path()), "a wire hangs in the air: " + w.path());
            List<Vec3> line = WireNet.get(h.getLevel()).line(h.getLevel(), w);
            for (int i = 0; i + 1 < line.size(); i++) {
                Vec3 d = line.get(i + 1).subtract(line.get(i));
                int axes = (Math.abs(d.x) > 1e-6 ? 1 : 0) + (Math.abs(d.y) > 1e-6 ? 1 : 0)
                        + (Math.abs(d.z) > 1e-6 ? 1 : 0);
                h.assertTrue(axes == 1, "a slanted stretch " + d + " in " + line);
            }
            for (Wire other : mine) {
                if (other.id() < w.id()) {
                    double over = WirePath.touching(line, WireNet.get(h.getLevel()).line(h.getLevel(), other));
                    h.assertTrue(over == 0, "wires to " + other.to().port() + " and " + w.to().port() + " overlap by "
                            + over + " in " + what + ": " + line + " and " + WireNet.get(h.getLevel()).line(h.getLevel(), other));
                }
            }
        }
    }

    /** One strand into a Splitter comes out as four; clicked over, a level comes out as its bits. */
    @GameTest(template = "platform", batch = "wiring", timeoutTicks = 60)
    public static void aSplitterMakesFourStrandsOfOne(GameTestHelper h) {
        floor(h);
        LogicPanelBlockEntity be = panel(h, Wiring.MEDIUM.get(), PANEL);
        BlockPos source = new BlockPos(1, 2, 1);
        BlockPos split = new BlockPos(4, 2, 1);
        h.setBlock(source, Wiring.SIGNAL_PLATE.get().defaultBlockState().setValue(PlateBlock.OTHER, true));
        h.setBlock(source.west(), Blocks.REDSTONE_BLOCK);
        h.setBlock(split, Wiring.SPLITTER.get());
        lay(h, end(h, source, "out"), end(h, split, "in"));
        for (int i = 0; i < 4; i++) {
            lay(h, end(h, split, "out" + i), end(h, PANEL, "in" + i));
        }
        h.runAfterDelay(8, () -> {
            for (int i = 0; i < 4; i++) {
                h.assertTrue(be.board().input(i) == 15, "copy " + i + " carries " + be.board().input(i));
            }
            BlockPos p = h.absolutePos(split);
            h.getLevel().getBlockState(p).useWithoutItem(h.getLevel(), h.makeMockPlayer(
                    net.minecraft.world.level.GameType.CREATIVE), new net.minecraft.world.phys.BlockHitResult(
                    Vec3.atCenterOf(p), Direction.UP, p, false));
        });
        h.runAfterDelay(16, () -> {
            for (int i = 0; i < 4; i++) {
                h.assertTrue(be.circuit().inputs().get(i).kind() == Signal.SWITCH && be.board().input(i) == 1,
                        "bit " + i + " carries " + be.board().input(i) + " as "
                        + be.circuit().inputs().get(i).kind());
            }
            h.succeed();
        });
    }

    /** A panel takes no more than its room, whatever a client sends. */
    @GameTest(template = "platform", batch = "wiring")
    public static void aPanelKeepsToItsRoom(GameTestHelper h) {
        floor(h);
        LogicPanelBlockEntity be = panel(h, Wiring.SMALL.get(), PANEL);
        Circuit c = be.circuit();
        for (int i = 1; i <= be.limits().gates(); i++) {
            c = c.with(part(i, "not", 8, i * 2));
        }
        h.assertTrue(be.edit(c), "a full panel was refused");
        h.assertTrue(!be.edit(c.with(part(50, "not", 20, 2))), "one gate too many was taken");
        h.assertTrue(be.edit(c.with(part(50, "splitter", 20, 2))), "a splitter takes no room");
        h.assertTrue(be.circuit().parts().size() == be.limits().gates() + 1, "parts " + be.circuit().parts().size());
        h.succeed();
    }

    /** Breaking any block of a big panel takes it all, drops it once, and the item keeps the circuit. */
    @GameTest(template = "platform", batch = "wiring")
    public static void aBrokenPanelKeepsItsCircuit(GameTestHelper h) {
        floor(h);
        LogicPanelBlockEntity be = panel(h, Wiring.LARGE.get(), new BlockPos(5, 2, 4));
        be.edit(be.circuit().with(part(1, "memory", 8, 2).named("Home X").rest(0, 420).rest(1, 1)));
        be.board().tick();
        Circuit was = be.circuit();
        h.getLevel().destroyBlock(h.absolutePos(new BlockPos(3, 3, 4)), true);
        for (int x = 3; x <= 5; x++) {
            for (int y = 2; y <= 3; y++) {
                h.assertBlockNotPresent(Wiring.LARGE.get(), x, y, 4);
            }
        }
        List<ItemEntity> items = h.getEntities(EntityType.ITEM);
        items.removeIf(i -> !i.getItem().is(Wiring.LARGE.get().asItem()));
        h.assertTrue(items.size() == 1, "dropped " + items.size());
        BlockState s = Wiring.LARGE.get().defaultBlockState().setValue(LogicPanelBlock.FACING, Direction.NORTH);
        BlockPos p = h.absolutePos(new BlockPos(5, 2, 4));
        h.getLevel().setBlock(p, s, Block.UPDATE_ALL);
        s.getBlock().setPlacedBy(h.getLevel(), p, s, null, items.get(0).getItem());
        LogicPanelBlockEntity again = LogicPanelBlock.board(h.getLevel(), p);
        h.assertTrue(again.circuit().equals(was), "the circuit was lost: " + again.circuit());
        h.assertTrue(again.board().remembered(1)[0] == 420, "the memory was lost");
        items.forEach(ItemEntity::discard);
        h.succeed();
    }

    /** Every example board loads whole on the panel it is meant for (the small one). */
    @GameTest(template = "platform", batch = "wiring")
    public static void theExampleBoardsLoadWhole(GameTestHelper h) throws Exception {
        for (String name : List.of("warning_lamp", "launch_check", "cooler", "governor", "home", "counting", "crew",
                "dials", "vote", "recorder")) {
            try (var in = WiringTests.class.getResourceAsStream("/assets/tardis_rb/logic_examples/" + name + ".json")) {
                Circuit c = Circuit.CODEC.parse(com.mojang.serialization.JsonOps.INSTANCE,
                        com.google.gson.JsonParser.parseReader(new java.io.InputStreamReader(in))).getOrThrow();
                Circuit sound = c.sound();
                h.assertTrue(sound.equals(c), name + " isn't sound: " + c + " / " + sound);
                LogicTuning.Panel p = LogicTuning.get().panel(Wiring.SMALL.get().size());
                h.assertTrue(c.cost() <= p.gates() && c.inputs().size() <= p.inputs()
                        && c.outputs().size() <= p.outputs(), name + " is too big");
                for (Circuit.Part q : c.parts()) {
                    h.assertTrue(q.x() >= 1 && q.x() + 8 < p.width() && q.y() >= 0 && q.y() + q.height() <= p.height(),
                            name + ": part " + q.id() + " is off the board");
                }
            }
        }
        h.succeed();
    }
}
