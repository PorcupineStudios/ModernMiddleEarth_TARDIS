package com.porcupinestudios.tardisrb.client.wiring;

import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import com.porcupinestudios.ringbearer.api.RingBearerApi;
import com.porcupinestudios.ringbearer.api.logic.BoardRoutes;
import com.porcupinestudios.ringbearer.api.logic.Circuit;
import com.porcupinestudios.ringbearer.api.logic.PartType;
import com.porcupinestudios.ringbearer.api.logic.PartTypes;
import com.porcupinestudios.ringbearer.api.logic.Signal;
import com.porcupinestudios.ringbearer.api.logic.SignalPorts;
import com.porcupinestudios.tardisrb.TardisRB;
import com.porcupinestudios.tardisrb.block.TardisBlocks;
import com.porcupinestudios.tardisrb.wiring.End;
import com.porcupinestudios.tardisrb.wiring.LogicPanelBlock;
import com.porcupinestudios.tardisrb.wiring.LogicPanelBlockEntity;
import com.porcupinestudios.tardisrb.wiring.PlateBlock;
import com.porcupinestudios.tardisrb.wiring.Ports;
import com.porcupinestudios.tardisrb.wiring.WireNet;
import com.porcupinestudios.tardisrb.wiring.WireSpoolItem;
import com.porcupinestudios.tardisrb.wiring.Wiring;
import java.io.InputStreamReader;
import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeverBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.AttachFace;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;
import org.lwjgl.glfw.GLFW;

/**
 * A development aid like {@code UiPreview}: with {@code TARDIS_RB_WIRING_PREVIEW=1} in the environment, once a
 * single-player world is open it builds a small wired room, photographs it, then uses the breadboard with real mouse
 * events (placing, wiring, moving, undoing) and checks each result. Screenshots go to
 * {@code run/screenshots/wiring_*.png}, checks to the log as {@code [wiring preview]}. Does nothing otherwise.
 */
public final class WiringPreview {
    private static int tick;
    private static BlockPos o;

    private WiringPreview() {}

    public static void init() {
        if ("consoles".equals(System.getenv("TARDIS_RB_WIRING_PREVIEW"))) {
            ConsolePreview.init();
        } else if (System.getenv("TARDIS_RB_WIRING_PREVIEW") != null) {
            NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post e) -> step());
        }
    }

    static void server(Consumer<ServerPlayer> task) {
        Minecraft mc = Minecraft.getInstance();
        var id = mc.player.getUUID();
        mc.getSingleplayerServer().execute(() -> {
            ServerPlayer p = mc.getSingleplayerServer().getPlayerList().getPlayer(id);
            if (p != null) {
                try {
                    task.accept(p);
                } catch (Exception e) {
                    TardisRB.LOG.error("[wiring preview] FAILED", e);
                }
            }
        });
    }

    static void shot(String name) {
        Minecraft mc = Minecraft.getInstance();
        Screenshot.grab(mc.gameDirectory, "wiring_" + name + ".png", mc.getMainRenderTarget(), c -> { });
    }

    static void check(String what, boolean ok) {
        if (ok) {
            TardisRB.LOG.info("[wiring preview] ok: {}", what);
        } else {
            TardisRB.LOG.error("[wiring preview] FAILED: {}", what);
        }
    }

    // ------------------------------------------------------------------ the room

    private static Circuit example(String name) {
        try (var in = new InputStreamReader(WiringPreview.class.getResourceAsStream("/assets/tardis_rb/logic_examples/"
                + name + ".json"))) {
            return Circuit.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseReader(in)).getOrThrow();
        } catch (java.io.IOException e) {
            throw new IllegalStateException(e);
        }
    }

    private static LogicPanelBlockEntity panel(ServerLevel level, LogicPanelBlock block, int x, int y, Circuit c) {
        BlockState s = block.defaultBlockState().setValue(LogicPanelBlock.FACING, Direction.NORTH);
        BlockPos p = o.offset(x, y, 7);
        level.setBlock(p, s, Block.UPDATE_ALL);
        block.setPlacedBy(level, p, s, null, ItemStack.EMPTY);
        LogicPanelBlockEntity be = LogicPanelBlock.board(level, p);
        be.edit(c.fit(be.limits().inputs(), be.limits().outputs()));
        return be;
    }

    private static void lay(ServerLevel level, BlockPos a, String from, BlockPos b, String to, int color) {
        WireNet.get(level).lay(level, new End(a, from), new End(b, to), color, List.of())
                .ifPresent(e -> check("a wire from " + from + " to " + to + ": " + e.getString(), false));
    }

    private static void room(ServerPlayer p) {
        ServerLevel level = p.serverLevel();
        level.setDayTime(6000);
        level.setWeatherParameters(100000, 0, false, false);
        for (int x = -1; x <= 14; x++) {
            for (int z = -5; z <= 8; z++) {
                for (int y = 0; y <= 8; y++) {
                    level.setBlockAndUpdate(o.offset(x, y - 1, z), y == 0 ? TardisBlocks.FLOOR_PLATE.get()
                            .defaultBlockState() : z == 8 ? (y % 4 == 3 && x % 2 == 0 ? TardisBlocks.ROUNDEL_WALL_LIT
                            : TardisBlocks.WALL_PANEL).get().defaultBlockState() : y == 8 && x % 4 == 1 && z % 4 == 1
                            ? Blocks.SEA_LANTERN.defaultBlockState() : Blocks.AIR.defaultBlockState());
                }
            }
        }
        BlockState reads = Wiring.SIGNAL_PLATE.get().defaultBlockState().setValue(PlateBlock.OTHER, true);
        for (int i = 0; i < 4; i++) {
            level.setBlockAndUpdate(o.offset(12 - i, 0, 1), Blocks.LEVER.defaultBlockState()
                    .setValue(LeverBlock.FACE, AttachFace.FLOOR).setValue(LeverBlock.POWERED, i % 2 == 0));
        }
        level.setBlockAndUpdate(o.offset(6, 0, 1), reads);
        level.setBlockAndUpdate(o.offset(6, 0, 0), Blocks.REDSTONE_BLOCK.defaultBlockState());
        BlockPos split = o.offset(4, 0, 2);
        level.setBlockAndUpdate(split, Wiring.SPLITTER.get().defaultBlockState());
        LogicPanelBlockEntity small = panel(level, Wiring.SMALL.get(), 12, 1, example("vote"));
        LogicPanelBlockEntity medium = panel(level, Wiring.MEDIUM.get(), 9, 1, example("governor"));
        LogicPanelBlockEntity large = panel(level, Wiring.LARGE.get(), 4, 1, example("recorder"));
        for (int i = 0; i < 3; i++) {
            lay(level, o.offset(12 - i, 0, 1), Ports.REDSTONE, small.getBlockPos(), "in" + i, WireLook.ORDER[i]);
        }
        lay(level, o.offset(6, 0, 1), "out", medium.getBlockPos(), "in0", 14);
        lay(level, o.offset(6, 0, 1), "out", split, "in", 4);
        lay(level, split, "out0", large.getBlockPos(), "in0", 1);
        lay(level, split, "out1", large.getBlockPos(), "in1", 5);
        lay(level, split, "out2", large.getBlockPos(), "in2", 3);
        BlockPos lamp = o.offset(13, 0, 4);
        level.setBlockAndUpdate(lamp, Wiring.SIGNAL_PLATE.get().defaultBlockState());
        level.setBlockAndUpdate(lamp.south(), Blocks.REDSTONE_LAMP.defaultBlockState());
        lay(level, small.getBlockPos(), "out0", lamp, "in", 9);
        lay(level, medium.getBlockPos(), "out0", large.getBlockPos(), "in4", 2);
        lay(level, o.offset(9, 0, 1), Ports.REDSTONE, large.getBlockPos(), "in5", 9);
        check("the medium panel took the redstone's kind", medium.circuit().inputs().get(0).kind() == Signal.LEVEL);
        // a number to look at: the medium panel's second output to the large one
        medium.edit(medium.circuit().terminal(true, 1, new Circuit.Terminal("Exact", Signal.NUMBER, 3)));
        lay(level, medium.getBlockPos(), "out1", large.getBlockPos(), "in6", 3);
    }

    private static void look(double x, double y, double z, float yaw, float pitch) {
        server(p -> {
            p.getAbilities().flying = true;
            p.onUpdateAbilities();
            p.teleportTo(p.serverLevel(), o.getX() + x, o.getY() + y - 1.62, o.getZ() + z, yaw, pitch);
        });
    }

    // ------------------------------------------------------------------ using the screen

    private static double[] sx(LogicScreen s, double hx, double hy) {
        return s.toScreen((hx + 0.5) * 10, (hy + 0.5) * 10);
    }

    private static void drag(LogicScreen s, double[] a, double[] b) {
        s.mouseClicked(a[0], a[1], 0);
        s.mouseDragged((a[0] + b[0]) / 2, (a[1] + b[1]) / 2, 0, (b[0] - a[0]) / 2, (b[1] - a[1]) / 2);
        s.mouseDragged(b[0], b[1], 0, (b[0] - a[0]) / 2, (b[1] - a[1]) / 2);
        s.mouseReleased(b[0], b[1], 0);
    }

    /** From an output to an input, both as the board names them. */
    private static void wire(LogicScreen s, int from, int out, int to, int in) {
        Circuit c = s.shownCircuit();
        int[] a = BoardRoutes.outHole(c, from, out, s.limits().width(), s.limits().height());
        int[] b = BoardRoutes.inHole(c, to, in, s.limits().width(), s.limits().height());
        drag(s, sx(s, a[0] - 1, a[1]), sx(s, b[0] + 1, b[1]));
    }

    private static void place(LogicScreen s, String type, int x, int y) {
        s.take(PartTypes.get(RingBearerApi.id(type)));
        double[] at = sx(s, x + 3.5, y);
        s.mouseClicked(at[0], at[1], 0);
        s.mouseReleased(at[0], at[1], 0);
    }

    private static LogicScreen screen() {
        if (Minecraft.getInstance().screen instanceof LogicScreen s) {
            return s;
        }
        throw new IllegalStateException("the breadboard isn't open");
    }

    private static LogicPanelBlockEntity onServer(int x) {
        return LogicPanelBlock.board(Minecraft.getInstance().getSingleplayerServer().overworld(), o.offset(x, 1, 7));
    }

    private static void step() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) {
            return;
        }
        tick++;
        try {
            script(mc);
        } catch (Exception e) {
            TardisRB.LOG.error("[wiring preview] FAILED", e);
        }
    }

    private static void script(Minecraft mc) {
        if (tick > 445 && tick < 560) {
            GLFW.glfwSetCursorPos(mc.getWindow().getWindow(), 880 + tick % 2, 990); // off the board: no tooltips
        }
        switch (tick) {
            case 40 -> {
                mc.options.hideGui = true;
                mc.setScreen(null);
                server(p -> {
                    p.setGameMode(net.minecraft.world.level.GameType.CREATIVE);
                    ServerLevel over = p.server.overworld();
                    o = new BlockPos(1000, 150, 1000);
                    p.teleportTo(over, o.getX() + 6, o.getY() + 2, o.getZ() - 3, 0, 20);
                    p.getAbilities().flying = true;
                    p.onUpdateAbilities();
                });
            }
            case 140 -> server(WiringPreview::room);
            case 160 -> look(6.5, 4.2, -3.8, 0, 24);
            case 230 -> {
                int[] n = WireClient.counts();
                check("wires shown " + n[0] + ", waiting " + n[1], n[0] == 12);
                shot("room");
                look(11.6, 1.5, 3.4, 8, 28);
            }
            case 260 -> {
                shot("wires");
                look(5.6, 1.7, 0.6, 28, 34);
            }
            case 290 -> {
                shot("splitter");
                look(7.6, 2.3, 0.2, 0, 8);
            }
            case 320 -> {
                shot("panel");
                look(4, 2.1, 4.6, 0, 0);
            }
            case 350 -> {
                shot("panel_large");
                mc.options.hideGui = false;
                look(12.4, 1.5, 4.9, 0, 20);
                server(p -> p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Wiring.SPOOL.get())));
            }
            case 380 -> {
                shot("tool");
                server(p -> {
                    ItemStack s = new ItemStack(Wiring.SPOOL.get());
                    s.set(Wiring.SPOOL_DATA.get(), new WireSpoolItem.Spool(3, Optional.of(new End(o.offset(9, 0, 1),
                            Ports.REDSTONE)), Optional.of(p.level().dimension()), List.of()));
                    p.setItemInHand(InteractionHand.MAIN_HAND, s);
                });
                look(9.5, 2.3, 3.4, -6, 14);
            }
            case 420 -> {
                shot("ghost");
                server(p -> p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY));
                look(9, 2.2, 5, 0, 0);
            }
            case 440 -> {
                LogicScreen.open(o.offset(9, 1, 7));
            }
            case 470 -> shot("screen_governor");
            case 480 -> {
                LogicScreen s = screen();
                int parts = s.shownCircuit().parts().size();
                place(s, "memory", 40, 3);
                place(s, "timer", 40, 14);
                check("two parts placed", s.shownCircuit().parts().size() == parts + 2);
                wire(s, 3, 0, 4, 0);
                wire(s, 1, 0, 5, 0);
                wire(s, 5, 0, 4, 1);
                wire(s, 5, 0, -2, 0);
                Circuit c = s.shownCircuit();
                check("wired by dragging: " + c.wires().size(), c.into(4, 0).isPresent() && c.into(5, 0).isPresent()
                        && c.into(4, 1).isPresent() && c.into(-2, 0).isPresent());
                wire(s, 3, 0, 5, 0);
                check("a number doesn't go into an on/off socket", s.shownCircuit().equals(c));
            }
            case 500 -> {
                Circuit mine = screen().shownCircuit();
                server(p -> check("the server has the same board", onServer(9).circuit().equals(mine)));
                shot("screen_built");
                LogicScreen s = screen();
                Circuit before = s.shownCircuit();
                drag(s, sx(s, 43, 14), sx(s, 46, 18));
                check("moved", s.shownCircuit().part(5).orElseThrow().x() == 43
                        && s.shownCircuit().part(5).orElseThrow().y() == 18);
                drag(s, sx(s, 46, 18), sx(s, 43, 3));
                check("not onto another part", s.shownCircuit().part(5).orElseThrow().y() == 18);
                key(s, GLFW.GLFW_KEY_DELETE);
                check("deleted with its wires", s.shownCircuit().part(5).isEmpty()
                        && s.shownCircuit().into(4, 1).isEmpty());
                s.undo();
                s.undo();
                check("undone", s.shownCircuit().equals(before));
                // lift the wire off the memory and drop it on nothing
                int[] in = BoardRoutes.inHole(s.shownCircuit(), 4, 1, s.limits().width(), s.limits().height());
                drag(s, sx(s, in[0] + 1, in[1]), sx(s, 30, 28));
                check("lifted off", s.shownCircuit().into(4, 1).isEmpty());
                s.undo();
                s.load(s.shownCircuit().change(4, q -> q.named("Top speed")));
                double[] at = sx(s, 43, 3);
                s.mouseClicked(at[0], at[1], 0);
                s.mouseReleased(at[0], at[1], 0);
            }
            case 530 -> shot("screen_memory");
            case 535 -> {
                LogicScreen s = screen();
                double[] at = sx(s, 43, 14);
                s.mouseClicked(at[0], at[1], 0);
                s.mouseReleased(at[0], at[1], 0);
            }
            case 545 -> {
                shot("screen_timer");
                LogicScreen s = screen();
                s.take(PartTypes.get(RingBearerApi.id("counter")));
                mc.mouseHandler.setIgnoreFirstMove();
            }
            case 550 -> {
                LogicScreen s = screen();
                for (int i = 0; i < 8; i++) {
                    place(s, "not", 4 + i % 4 * 9, 20 + i / 4 * 3);
                }
                check("no more than the panel holds: " + s.shownCircuit().cost(), s.shownCircuit().cost()
                        <= s.limits().gates());
                mc.setScreen(new LogicExamples(s));
            }
            case 570 -> {
                shot("examples");
                mc.setScreen(null);
                look(4, 2.2, 5, 0, 0);
            }
            case 590 -> LogicScreen.open(o.offset(4, 1, 7));
            case 620 -> {
                shot("screen_large");
                LogicScreen s = screen();
                s.load(Circuit.empty(16, 8));
                place(s, "add", 8, 10);
                place(s, "not", 8, 14);
                wire(s, -1, 0, 1, 0);
                check("one socket is still free", s.shownCircuit().part(1).orElseThrow().ins().size() == 2);
                wire(s, -2, 0, 1, 1);
                check("it grew a third", s.shownCircuit().part(1).orElseThrow().ins().size() == 3);
                wire(s, -3, 0, 1, 2);
                check("and a fourth, moving the Not down", s.shownCircuit().part(1).orElseThrow().ins().size() == 4
                        && s.shownCircuit().part(2).orElseThrow().y() == 16);
                drag(s, sx(s, 15, 12), sx(s, 30, 12));
                check("a wire over nothing opens the list", s.finding());
            }
            case 640 -> {
                shot("finder");
                LogicScreen s = screen();
                "mult".chars().forEach(c -> s.charTyped((char) c, 0));
                key(s, GLFW.GLFW_KEY_ENTER);
                Circuit c = s.shownCircuit();
                check("placed and wired: " + c.parts(), !s.finding() && c.into(3, 0).filter(w -> w.from() == 1).isPresent()
                        && c.part(3).orElseThrow().x() == 30);
                drag(s, sx(s, -1, BoardRoutes.terminalRow(3, 16, s.limits().height())), sx(s, 34, 11));
                check("let go over a node, it takes the free socket", s.shownCircuit().into(3, 1).isPresent()
                        && s.shownCircuit().part(3).orElseThrow().ins().size() == 3);
                place(s, "limit", 19, 12);
                c = s.shownCircuit();
                check("dropped on a wire, it goes in between", c.into(4, 0).filter(w -> w.from() == 1).isPresent()
                        && c.into(3, 0).filter(w -> w.from() == 4).isPresent());
                key(s, GLFW.GLFW_KEY_S);
                s.charTyped('s', 0);
                check("S lists what it can be swapped for", s.finding());
            }
            case 655 -> {
                shot("swap");
                LogicScreen s = screen();
                "round".chars().forEach(c -> s.charTyped((char) c, 0));
                key(s, GLFW.GLFW_KEY_ENTER);
                Circuit c = s.shownCircuit();
                check("swapped, wires and all", c.part(4).orElseThrow().kind().getPath().equals("round")
                        && c.into(3, 0).filter(w -> w.from() == 4).isPresent());
                s.pickAll();
                key(s, GLFW.GLFW_KEY_C);
                s.charTyped('c', 0);
                "Total thrust".chars().forEach(x -> s.charTyped((char) x, 0));
                check("framed and named: " + s.shownCircuit().frames(), s.shownCircuit().frames().size() == 1
                        && s.shownCircuit().frames().get(0).title().equals("Total thrust"));
                Circuit.Frame f = s.shownCircuit().frames().get(0);
                drag(s, sx(s, f.x() + f.w() - 1, f.y() + f.h() - 1), sx(s, 41, 23));
                f = s.shownCircuit().frames().get(0);
                check("sized by its corner: " + f, f.x() + f.w() == 42 && f.y() + f.h() == 24);
                drag(s, sx(s, f.x() + 3, f.y()), sx(s, f.x() + 1, f.y() + 6));
                c = s.shownCircuit();
                check("moved with what is in it", c.frames().get(0).y() == f.y() + 6 && c.part(3).orElseThrow().y()
                        == 16 && c.part(1).orElseThrow().x() == 6);
            }
            case 675 -> {
                shot("grown");
                Circuit mine = screen().shownCircuit();
                server(p -> check("the server has the grown board", onServer(4).circuit().equals(mine)));
            }
            case 690 -> {
                screen().onClose();
                server(p -> {
                    SignalPorts port = Ports.of(p.level(), o.offset(12, 1, 7));
                    check("the vote passed the pilot and navigator", port != null);
                });
            }
            case 740 -> {
                mc.options.guiScale().set(4); // the least room a 1080p window gives
                mc.resizeDisplay();
                LogicScreen.open(o.offset(9, 1, 7));
            }
            case 750 -> {
                LogicScreen s = screen();
                s.show(PartType.Group.MATH);
                double[] at = sx(s, -4, BoardRoutes.terminalRow(0, 8, 32));
                s.mouseClicked(at[0], at[1], 0);
                s.mouseReleased(at[0], at[1], 0);
            }
            case 765 -> {
                shot("small_terminal");
                LogicScreen s = screen();
                s.show(PartType.Group.MEMORY);
                int[] a = BoardRoutes.outHole(s.shownCircuit(), 1, 0, 64, 32);
                double[] at = sx(s, a[0] + 1.5, a[1]);
                s.mouseClicked(at[0], at[1], 0);
                s.mouseReleased(at[0], at[1], 0);
            }
            case 780 -> {
                shot("small_wire");
                LogicScreen s = screen();
                s.show(PartType.Group.ROUTE);
                s.take(PartTypes.get(RingBearerApi.id("splitter")));
                double[] at = sx(s, 20, 24);
                GLFW.glfwSetCursorPos(mc.getWindow().getWindow(), at[0] * 4, at[1] * 4);
            }
            case 800 -> {
                shot("small_holding");
                mc.options.guiScale().set(2);
                mc.resizeDisplay();
                LogicScreen.open(o.offset(4, 1, 7));
            }
            case 815 -> {
                LogicScreen s = screen();
                Circuit was = s.shownCircuit();
                Circuit.Frame f = was.frames().get(0);
                click(s, f.x() + 3, f.y());
                s.pack();
                Circuit c = s.shownCircuit();
                check("the group is one node: " + c.parts(), c.frames().isEmpty() && custom(c).size() == 1
                        && c.cost() == was.cost() && custom(c).get(0).type().title().getString().equals("Total thrust"));
                check("with its wires: " + c.wires(), c.wires().stream().allMatch(w -> w.to() == custom(c).get(0).id())
                        && c.wires().size() == 4);
                double[] at = sx(s, 21, 18);
                s.mouseScrolled(at[0], at[1], 0, 6);
            }
            case 830 -> {
                shot("custom");
                key(screen(), GLFW.GLFW_KEY_HOME);
                double[] at = sx(screen(), 21, 18);
                screen().mouseScrolled(at[0], at[1], 0, -6);
                mc.setScreen(new LogicGroups(screen()));
            }
            case 845 -> {
                shot("my_nodes");
                mc.screen.children().stream().filter(c -> c instanceof net.minecraft.client.gui.components.Button b
                        && b.getMessage().getString().equals("Place")).forEach(b -> places.add(
                                (net.minecraft.client.gui.components.Button) b));
                check("the new node and the old group file are listed: " + places.size(), places.size() == 2);
                places.get(places.size() - 1).onPress(); // by file name: "total_thrust_" and then the old one or this
                double[] at = sx(screen(), 42, 34);
                GLFW.glfwSetCursorPos(mc.getWindow().getWindow(), at[0] * 2, at[1] * 2);
            }
            case 860 -> {
                shot("custom_holding");
                LogicScreen s = screen();
                key(s, GLFW.GLFW_KEY_ESCAPE);
                // the same node again, from the tray
                s.take(custom(s.shownCircuit()).get(0).type());
                click(s, 42, 34);
                Circuit c = s.shownCircuit();
                check("a second copy, one definition", custom(c).size() == 2 && c.customs().all().size() == 1);
                Circuit.Part p = custom(c).get(0);
                click(s, p.x() + 3, p.y());
                click(s, p.x() + 3, p.y());
                check("a double click opens it", s.shownCircuit().parts().size() == 4);
            }
            case 880 -> {
                shot("custom_open");
                LogicScreen s = screen();
                s.addSocket(true);
                check("another output", s.shownCircuit().outputs().size() == 3);
                place(s, "limit", 40, 30);
                Circuit in = s.shownCircuit();
                int put = in.parts().get(in.parts().size() - 1).id();
                int[] a = BoardRoutes.inHole(in, -3, 0, 64, 40);
                drag(s, sx(s, 47, 32), sx(s, a[0] + 1, a[1]));
                check("wired to it: " + s.shownCircuit().wires(), s.shownCircuit().into(-3, 0).filter(w -> w.from() == put)
                        .isPresent());
                Circuit all = s.wholeCircuit();
                check("both copies have it: " + all.cost(), custom(all).size() == 2 && custom(all).stream().allMatch(p ->
                        p.outs().size() == 3 && p.type().custom().inside().parts().size() == 5));
            }
            case 890 -> {
                shot("custom_changed");
                LogicScreen s = screen();
                key(s, GLFW.GLFW_KEY_ESCAPE);
                check("Escape goes back out", mc.screen == s && custom(s.shownCircuit()).size() == 2);
                check("and the saved one followed", LogicGroups.library().stream().anyMatch(x -> x.type().custom().inside()
                        .outputs().size() == 3 && x.same(s.wholeCircuit().customs())));
                Circuit mine = s.wholeCircuit();
                server(p -> check("the server has it too", onServer(4).circuit().equals(mine)));
            }
            case 910 -> {
                shot("custom_twice");
                LogicScreen s = screen();
                Circuit.Part p = custom(s.shownCircuit()).get(1);
                s.unpack(p.id());
                check("taken apart: " + s.shownCircuit().parts().size(), custom(s.shownCircuit()).size() == 1
                        && s.shownCircuit().cost() == s.wholeCircuit().parts().size() - 1 + 5);
                s.undo();
                check("and back again", custom(s.shownCircuit()).size() == 2);
                s.show(PartType.Group.CUSTOM);
                key(s, GLFW.GLFW_KEY_ESCAPE);
            }
            case 925 -> {
                LogicScreen.open(o.offset(4, 1, 7));
                screen().show(PartType.Group.CUSTOM);
            }
            case 940 -> {
                shot("custom_tray");
                mc.setScreen(null);
                look(9, 1.55, 6.1, 0, 0);
            }
            case 965 -> {
                shot("custom_wall");
                TardisRB.LOG.info("[wiring preview] done");
                mc.stop();
            }
            default -> { }
        }
    }

    private static final List<net.minecraft.client.gui.components.Button> places = new java.util.ArrayList<>();

    private static List<Circuit.Part> custom(Circuit c) {
        return c.parts().stream().filter(p -> p.type().custom() != null).toList();
    }

    private static void click(LogicScreen s, double x, double y) {
        double[] at = sx(s, x, y);
        s.mouseClicked(at[0], at[1], 0);
        s.mouseReleased(at[0], at[1], 0);
    }

    private static void key(LogicScreen s, int key) {
        s.keyPressed(key, 0, 0);
    }
}
