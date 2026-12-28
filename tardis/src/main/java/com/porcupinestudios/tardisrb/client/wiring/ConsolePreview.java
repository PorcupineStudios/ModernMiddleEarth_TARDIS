package com.porcupinestudios.tardisrb.client.wiring;

import static com.porcupinestudios.tardisrb.client.wiring.WiringPreview.check;
import static com.porcupinestudios.tardisrb.client.wiring.WiringPreview.server;
import static com.porcupinestudios.tardisrb.client.wiring.WiringPreview.shot;

import com.porcupinestudios.ringbearer.api.logic.Signal;
import com.porcupinestudios.tardisrb.TardisRB;
import com.porcupinestudios.tardisrb.block.TardisBlocks;
import com.porcupinestudios.tardisrb.wiring.BusItem;
import com.porcupinestudios.tardisrb.wiring.Control;
import com.porcupinestudios.tardisrb.wiring.DeskBlock;
import com.porcupinestudios.tardisrb.wiring.DeskBlockEntity;
import com.porcupinestudios.tardisrb.wiring.DisplayBlock;
import com.porcupinestudios.tardisrb.wiring.DisplayBlockEntity;
import com.porcupinestudios.tardisrb.wiring.WireNet;
import com.porcupinestudios.tardisrb.wiring.WireSpoolItem;
import com.porcupinestudios.tardisrb.wiring.Wiring;
import java.util.List;
import java.util.Optional;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;

/**
 * The other half of {@link WiringPreview} ({@code TARDIS_RB_WIRING_PREVIEW=consoles}): a control room with every console,
 * control, bus, a hub, a joined screen and covers, built with the real items, photographed and checked.
 */
final class ConsolePreview {
    private static final BlockPos O = new BlockPos(1000, 150, 1400);
    private static int tick;

    private ConsolePreview() {}

    static void init() {
        NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post e) -> {
            Minecraft mc = Minecraft.getInstance();
            if (mc.player != null && mc.level != null) {
                tick++;
                try {
                    script(mc);
                } catch (Exception x) {
                    TardisRB.LOG.error("[wiring preview] FAILED", x);
                }
            }
        });
    }

    private static void look(double x, double y, double z, float yaw, float pitch) {
        server(p -> {
            p.getAbilities().flying = true;
            p.onUpdateAbilities();
            p.teleportTo(p.serverLevel(), O.getX() + x, O.getY() + y - 1.62, O.getZ() + z, yaw, pitch);
        });
    }

    /** A click with an item on a point of a block, as a player's. */
    private static void click(ServerPlayer p, ItemStack stack, BlockPos on, Direction side, Vec3 at, boolean sneak) {
        p.setItemInHand(InteractionHand.MAIN_HAND, stack);
        p.setShiftKeyDown(sneak);
        stack.useOn(new UseOnContext(p, InteractionHand.MAIN_HAND, new BlockHitResult(at, side, on, false)));
        p.setShiftKeyDown(false);
    }

    private static void place(ServerPlayer p, net.minecraft.world.level.block.Block b, BlockPos at, float yaw) {
        p.setYRot(yaw);
        click(p, new ItemStack(b), at.below(), Direction.UP, Vec3.atBottomCenterOf(at), false);
        check("placed " + b + " at " + at, p.level().getBlockState(at).is(b));
    }

    private static void fit(ServerPlayer p, BlockPos at, Control c, double x, double y, String name, double value) {
        BlockState s = p.level().getBlockState(at);
        Vec3 point = DeskBlock.point(s, (x + 0.5) * DeskBlock.WIDE, DeskBlock.TOP + (y + 0.5) * DeskBlock.HIGH, 0);
        DeskBlockEntity be = (DeskBlockEntity) p.level().getBlockEntity(at);
        int before = be.controls().size();
        click(p, new ItemStack(Wiring.control(c)), at, Direction.UP, point.add(Vec3.atLowerCornerOf(at)), false);
        check("fitted " + name, be.controls().size() == before + 1);
        int line = be.controls().get(be.controls().size() - 1).line();
        be.edit(p, line, name, WireSpoolItem.COLORS[(before * 3 + (int) x) % 14], false);
        if (!Signal.none(value)) {
            be.set(line, value);
        }
    }

    private static void bus(ServerPlayer p, int lines, BlockPos a, BlockPos b) {
        BusItem item = BusItem.holding(lines);
        WireNet net = WireNet.get(p.serverLevel());
        int before = net.buses().size();
        ItemStack stack = new ItemStack(item);
        click(p, stack, a, Direction.UP, Vec3.atCenterOf(a), false);
        click(p, stack, b, Direction.UP, Vec3.atCenterOf(b), false);
        check("a bus of " + lines + " from " + a + " to " + b, net.buses().size() == before + 1);
    }

    private static BlockPos at(int x, int y, int z) {
        return O.offset(x, y, z);
    }

    private static void room(ServerPlayer p) {
        ServerLevel level = p.serverLevel();
        level.setDayTime(6000);
        level.setWeatherParameters(100000, 0, false, false);
        for (int x = -1; x <= 16; x++) {
            for (int z = -6; z <= 9; z++) {
                for (int y = 0; y <= 8; y++) {
                    level.setBlockAndUpdate(O.offset(x, y - 1, z), y == 0 ? TardisBlocks.FLOOR_PLATE.get()
                            .defaultBlockState() : z == 9 ? (y % 4 == 3 && x % 2 == 0 ? TardisBlocks.ROUNDEL_WALL_LIT
                            : TardisBlocks.WALL_PANEL).get().defaultBlockState() : y == 8 && x % 4 == 1 && z % 4 == 1
                            ? Blocks.SEA_LANTERN.defaultBlockState() : Blocks.AIR.defaultBlockState());
                }
            }
        }
        // three desks in a row, looked at from the north; the player's left is east
        for (int i = 0; i < 3; i++) {
            place(p, Wiring.desk(DeskBlock.Shape.DESK, "bronze"), at(12 - i, 0, 3), 0);
        }
        BlockPos a = at(12, 0, 3);
        BlockPos b = at(11, 0, 3);
        BlockPos c = at(10, 0, 3);
        check("three desks joined", DeskBlock.row(level, a).size() == 3);
        fit(p, a, Control.LEVER, 0, 0, "Throttle", 11);
        fit(p, a, Control.LEVER, 1, 0, "Cooling", 4);
        fit(p, a, Control.SWITCH, 2, 0, "Lights", 1);
        fit(p, a, Control.SWITCH, 3, 0, "Doors", 0);
        fit(p, a, Control.BUTTON, 2, 1, "Take off", Signal.NONE);
        fit(p, a, Control.BUTTON, 3, 1, "Land", Signal.NONE);
        fit(p, b, Control.DRUM, 1, 0, "Target X", 14250);
        fit(p, b, Control.DRUM, 1, 1, "Target Z", -8812);
        fit(p, c, Control.DIAL, 0, 0, "Heading", 6);
        fit(p, c, Control.GAUGE, 2, 0, "Heat", Signal.NONE);
        fit(p, c, Control.LAMP, 0, 1, "In flight", Signal.NONE);
        fit(p, c, Control.LAMP, 1, 1, "Fault", Signal.NONE);
        fit(p, c, Control.SWITCH, 2, 1, "Brake", 1);
        // the other shapes and finishes, on their own
        place(p, Wiring.desk(DeskBlock.Shape.TABLE, "oak"), at(5, 0, -2), 0);
        place(p, Wiring.desk(DeskBlock.Shape.TABLE, "oak"), at(4, 0, -2), 0);
        place(p, Wiring.desk(DeskBlock.Shape.DESK, "iron"), at(2, 0, -2), 0);
        fit(p, at(5, 0, -2), Control.READOUT, 1, 0, "Speed", 128.5);
        fit(p, at(5, 0, -2), Control.GAUGE, 0, 1, "Power use", 12);
        fit(p, at(5, 0, -2), Control.DIAL, 2, 1, "Trim", 9);
        fit(p, at(4, 0, -2), Control.LEVER, 3, 0, "Reserve", 15);
        fit(p, at(4, 0, -2), Control.LAMP, 0, 0, "Arrived", 1);
        fit(p, at(2, 0, -2), Control.SWITCH, 0, 0, "Alarm", 0);
        p.setYRot(0);
        for (int i = 0; i < 2; i++) {
            BlockPos w = at(15 - i, 1, 8);
            click(p, new ItemStack(Wiring.desk(DeskBlock.Shape.WALL, "iron")), w.south(), Direction.NORTH,
                    Vec3.atCenterOf(w), false);
        }
        fit(p, at(15, 1, 8), Control.LEVER, 1, 0, "Wall lever", 7);
        fit(p, at(14, 1, 8), Control.BUTTON, 2, 1, "Bell", Signal.NONE);
        // a screen of three by two on the back wall, a panel, and the hub between them
        for (int y = 2; y < 4; y++) {
            for (int x = 0; x < 3; x++) {
                BlockPos w = at(8 - x, y, 8);
                click(p, new ItemStack(Wiring.DISPLAY), w.south(), Direction.NORTH, Vec3.atCenterOf(w), false);
            }
        }
        BlockPos hub = at(10, 0, 6);
        place(p, Wiring.HUB.get(), hub, 0);
        bus(p, 16, a, hub);
        bus(p, 16, hub, at(7, 2, 8));
        // values the ship would give
        DeskBlockEntity ship = plain(p, at(1, 0, 6));
        bus(p, 4, hub, at(1, 0, 6));
        check("one bus from three desks, " + WireNet.get(level).used(WireNet.get(level).buses().get(0).id()) + " lines",
                WireNet.get(level).buses().size() == 3);
        ship.set(0, 13);
        DeskBlockEntity first = (DeskBlockEntity) level.getBlockEntity(a);
        first.label(-1, new DeskBlockEntity.Label(4, 13.2, 1.3, 0, "ENGINES"));
        first.label(-1, new DeskBlockEntity.Label(12, 13.2, 1.3, 0, "HULL"));
        ((DeskBlockEntity) level.getBlockEntity(b)).label(-1, new DeskBlockEntity.Label(8, 13.2, 1.3, 4,
                "Where to?"));
        // nothing is named on the far desk: its lines are to be picked
        first.outlet(2, DeskBlockEntity.Side.LEFT.ordinal() * DeskBlockEntity.PLACES + 3);
    }

    /** Stands in for a machine that takes and gives named signals: a console of the same names. */
    private static DeskBlockEntity plain(ServerPlayer p, BlockPos at) {
        place(p, Wiring.desk(DeskBlock.Shape.TABLE, "iron"), at, 0);
        fit(p, at, Control.LEVER, 0, 0, "Heat", 13);
        fit(p, at, Control.SWITCH, 1, 0, "In flight", 1);
        fit(p, at, Control.GAUGE, 2, 0, "Throttle", Signal.NONE);
        fit(p, at, Control.LAMP, 1, 1, "Take off", Signal.NONE);
        return (DeskBlockEntity) p.level().getBlockEntity(at);
    }

    private static void drag(ConsoleScreen s, double[] from, double[] to) {
        s.mouseClicked(from[0], from[1], 0);
        s.mouseDragged(to[0], to[1], 0, to[0] - from[0], to[1] - from[1]);
        s.mouseReleased(to[0], to[1], 0);
    }

    private static void script(Minecraft mc) {
        switch (tick) {
            case 40 -> {
                mc.options.hideGui = true;
                mc.setScreen(null);
                server(p -> {
                    p.setGameMode(net.minecraft.world.level.GameType.CREATIVE);
                    p.teleportTo(p.server.overworld(), O.getX() + 7, O.getY() + 2, O.getZ() - 3, 0, 20);
                    p.getAbilities().flying = true;
                    p.onUpdateAbilities();
                });
            }
            case 140 -> server(ConsolePreview::room);
            case 160 -> look(8, 4.6, -5, 0, 26);
            case 230 -> {
                int[] n = WireClient.counts();
                check("wires " + n[0] + ", waiting " + n[1] + ", buses " + n[2], n[1] == 0 && n[2] == 3);
                shot("consoles_room");
                look(11.5, 2.5, 1.7, 0, 50);
            }
            case 250 -> {
                shot("console_row");
                look(12.5, 1.95, 2.6, 0, 55);
            }
            case 270 -> {
                shot("console_close");
                look(10.5, 1.95, 2.6, 0, 55);
            }
            case 290 -> {
                shot("console_close2");
                look(4.8, 2.4, -3.2, 0, 50);
            }
            case 310 -> {
                shot("console_tables");
                look(15, 1.9, 6.4, 0, 8);
            }
            case 330 -> {
                shot("console_wall");
                look(12.5, 2.6, 7.6, 160, 45);
            }
            case 350 -> {
                shot("bus_back");
                look(9.6, 1.7, 4.4, -8, 50);
            }
            case 370 -> {
                shot("hub");
                look(7.5, 3, 4.6, 0, 0);
            }
            case 390 -> {
                shot("screen");
                server(p -> {
                    DisplayBlockEntity be = (DisplayBlockEntity) p.level().getBlockEntity(at(8, 2, 8));
                    int style = 0;
                    for (DisplayBlockEntity.Cell c : be.cells()) {
                        DisplayBlockEntity d = (DisplayBlockEntity) p.level().getBlockEntity(c.at());
                        boolean number = c.shown().kind() == Signal.NUMBER;
                        d.look(c.shown().line(), number ? DisplayBlockEntity.Style.NUMBER
                                : c.shown().kind() == Signal.SWITCH ? DisplayBlockEntity.Style.LIGHT
                                : style++ % 2 == 0 ? DisplayBlockEntity.Style.BAR : DisplayBlockEntity.Style.DIAL, 0, 15,
                                c.shown().name().equals("Throttle") ? 10 : Signal.NONE);
                    }
                });
            }
            case 410 -> {
                shot("screen_styles");
                mc.options.hideGui = false;
                look(10.6, 2.2, 3.9, 0, 60);
                server(p -> p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Wiring.SPOOL.get())));
            }
            case 440 -> {
                shot("inspect_bus");
                look(8.95, 2, 5.2, 0, 26);
            }
            case 460 -> {
                shot("inspect_far");
                look(12.5, 1.95, 2.6, 5, 55);
            }
            case 480 -> {
                shot("inspect_console");
                // plates over the floor behind the desks and up to the hub
                server(p -> {
                    ItemStack cover = new ItemStack(Wiring.COVER.get(), 64);
                    for (int x = 1; x <= 13; x++) {
                        for (int z = 4; z <= 8; z++) {
                            if (p.level().getBlockState(at(x, 0, z)).isAir()) {
                                click(p, cover, at(x, -1, z), Direction.UP, Vec3.atBottomCenterOf(at(x, 0, z)), false);
                            }
                        }
                    }
                    for (int y = 0; y < 2; y++) {
                        for (int x = 5; x <= 9; x++) {
                            click(p, cover, at(x, y, 9), Direction.NORTH, Vec3.atCenterOf(at(x, y, 8)), false);
                        }
                    }
                    p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
                });
                look(9.6, 3, 3.6, 5, 40);
            }
            case 510 -> {
                shot("covers");
                server(p -> p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Wiring.SPOOL.get())));
            }
            case 540 -> {
                shot("covers_tool");
                server(p -> {
                    ItemStack s = new ItemStack(BusItem.holding(4));
                    s.set(Wiring.SPOOL_DATA.get(), new WireSpoolItem.Spool(0, Optional.of(new com.porcupinestudios.tardisrb
                            .wiring.End(at(5, 0, -2), "")), Optional.of(p.level().dimension()), List.of()));
                    p.setItemInHand(InteractionHand.MAIN_HAND, s);
                });
                look(11.5, 2.6, 0.6, 0, 35);
            }
            case 570 -> {
                shot("bus_ghost");
                server(p -> {
                    p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
                    com.porcupinestudios.tardisrb.net.WiringNet.openControl(p, at(12, 0, 3), 0);
                });
            }
            case 585 -> {
                shot("label");
                check("the console opened", mc.screen instanceof ConsoleScreen);
                mc.setScreen(new ConsoleScreen((DeskBlockEntity) mc.level.getBlockEntity(at(11, 0, 3)), -1));
            }
            case 588 -> {
                // with the mouse, as a player does it: a switch from the list, a label, and a wire moved to the front
                ConsoleScreen s = (ConsoleScreen) mc.screen;
                DeskBlockEntity d = (DeskBlockEntity) mc.level.getBlockEntity(at(10, 0, 3));
                drag(s, new double[] {40, 50}, s.shown(d, 14, 9));
                double[] add = {30, s.height - 14};
                s.mouseClicked(add[0], add[1], 0);
                s.mouseReleased(add[0], add[1], 0);
                double[] to = s.shown(d, 8, 13.2);
                s.mouseClicked(to[0], to[1], 0);
                s.mouseReleased(to[0], to[1], 0);
                drag(s, s.shown(d, DeskBlockEntity.Side.BACK, 0), s.shown(d, DeskBlockEntity.Side.FRONT, 6));
                drag(s, s.shown(d, 2, 9), s.shown(d, 2, 9));
            }
            case 592 -> {
                DeskBlockEntity d = (DeskBlockEntity) mc.level.getBlockEntity(at(10, 0, 3));
                check("fitted, labelled and moved with the mouse", d.controls().size() == 6 && d.labels().size() == 1
                        && d.outlets().get(0) == DeskBlockEntity.Side.FRONT.ordinal() * DeskBlockEntity.PLACES + 6);
                shot("console_editor");
                mc.setScreen(null);
                server(p -> com.porcupinestudios.tardisrb.net.WiringNet.openControl(p, at(8, 2, 8), 0));
            }
            case 600 -> {
                shot("label_screen");
                check("the screen's label opened", mc.screen instanceof ControlScreen);
                mc.setScreen(null);
                mc.options.guiScale().set(3);
                mc.resizeDisplay();
                mc.setScreen(new ItemsSheet());
            }
            case 620 -> {
                shot("items");
                mc.setScreen(null);
                look(MANY_X + 9, 6, -6, 0, 0);
                server(ConsolePreview::many);
            }
            case 670 -> {
                check("60 screens show their values", showing(mc, 6));
                long[] c = cost(mc);
                check("screens cost " + c[0] + " microseconds and " + c[1] + " corners a frame", c[1] < 60000);
                shot("screens_many");
                look(MANY_X + 9, 6, -80, 0, 0);
            }
            case 690 -> server(p -> manyScreens(p.level()).forEach(d -> {
                for (int i = 0; i < 4; i++) {
                    d.write("value" + i, 11 + i % 2);
                }
            }));
            case 715 -> {
                check("screens far away catch up too", showing(mc, 11));
                look(MANY_X + 9, 6, 20, 180, 0);
            }
            case 725 -> {
                long[] c = cost(mc);
                check("screens seen from the back cost " + c[0] + " microseconds and " + c[1] + " corners a frame",
                        c[1] == 0);
                TardisRB.LOG.info("[wiring preview] done");
                mc.stop();
            }
            default -> { }
        }
    }

    // ------------------------------------------------------------------ many screens at once

    private static final int MANY_X = 60;

    /** Sixty separate screens with four dials each. */
    private static void many(ServerPlayer p) {
        for (int i = 0; i < 60; i++) {
            p.level().setBlockAndUpdate(at(MANY_X + i % 10 * 2, i / 10 * 2, 8), Wiring.DISPLAY.get().defaultBlockState()
                    .setValue(DisplayBlock.FACING, Direction.NORTH));
        }
        manyScreens(p.level()).forEach(d -> {
            for (int i = 0; i < 4; i++) {
                d.wired("value" + i, Signal.LEVEL);
                d.write("value" + i, 6 + i % 2);
            }
        });
    }

    private static List<DisplayBlockEntity> manyScreens(net.minecraft.world.level.Level level) {
        List<DisplayBlockEntity> out = new java.util.ArrayList<>();
        for (int i = 0; i < 60; i++) {
            if (level.getBlockEntity(at(MANY_X + i % 10 * 2, i / 10 * 2, 8)) instanceof DisplayBlockEntity d) {
                out.add(d);
            }
        }
        return out;
    }

    private static boolean showing(Minecraft mc, int first) {
        List<DisplayBlockEntity> all = manyScreens(mc.level);
        return all.size() == 60 && all.stream().allMatch(d -> d.line(3) != null && d.line(0).value() == first
                && d.line(3).value() == first + 1);
    }

    /** What the screens' drawing code costs the processor for one frame of all of them, and the corners it sends. */
    private static long[] cost(Minecraft mc) {
        long[] corners = {0};
        com.mojang.blaze3d.vertex.VertexConsumer count = new com.mojang.blaze3d.vertex.VertexConsumer() {
            @Override
            public com.mojang.blaze3d.vertex.VertexConsumer addVertex(float x, float y, float z) {
                corners[0]++;
                return this;
            }

            @Override
            public com.mojang.blaze3d.vertex.VertexConsumer setColor(int r, int g, int b, int a) {
                return this;
            }

            @Override
            public com.mojang.blaze3d.vertex.VertexConsumer setUv(float u, float v) {
                return this;
            }

            @Override
            public com.mojang.blaze3d.vertex.VertexConsumer setUv1(int u, int v) {
                return this;
            }

            @Override
            public com.mojang.blaze3d.vertex.VertexConsumer setUv2(int u, int v) {
                return this;
            }

            @Override
            public com.mojang.blaze3d.vertex.VertexConsumer setNormal(float x, float y, float z) {
                return this;
            }
        };
        Vec3 eye = mc.gameRenderer.getMainCamera().getPosition();
        List<DisplayBlockEntity> all = manyScreens(mc.level);
        int rounds = 300;
        long from = 0;
        for (int r = -rounds; r < rounds; r++) { // the first half only warms up
            if (r == 0) {
                corners[0] = 0;
                from = System.nanoTime();
            }
            for (DisplayBlockEntity d : all) {
                com.mojang.blaze3d.vertex.PoseStack stack = new com.mojang.blaze3d.vertex.PoseStack();
                Vec3 to = Vec3.atLowerCornerOf(d.getBlockPos()).subtract(eye);
                stack.translate(to.x, to.y, to.z);
                mc.getBlockEntityRenderDispatcher().getRenderer(d).render(d, 0, stack, t -> count, 0, 0);
            }
        }
        return new long[] {(System.nanoTime() - from) / rounds / 1000, corners[0] / rounds};
    }

    /** The new items, big. */
    private static final class ItemsSheet extends net.minecraft.client.gui.screens.Screen {
        private ItemsSheet() {
            super(net.minecraft.network.chat.Component.empty());
        }

        @Override
        public void render(net.minecraft.client.gui.GuiGraphics g, int mx, int my, float partial) {
            g.fill(0, 0, width, height, 0xFF8B8B8B);
            List<ItemStack> all = new java.util.ArrayList<>();
            Wiring.DESKS.forEach(d -> all.add(new ItemStack(d.get())));
            Wiring.BUSES.forEach(d -> all.add(new ItemStack(d.get())));
            for (Control c : Control.values()) {
                all.add(new ItemStack(Wiring.control(c)));
            }
            all.add(new ItemStack(Wiring.HUB.get()));
            all.add(new ItemStack(Wiring.COVER.get()));
            all.add(new ItemStack(Wiring.DISPLAY.get()));
            all.add(new ItemStack(Wiring.SPOOL.get()));
            for (int i = 0; i < all.size(); i++) {
                g.pose().pushPose();
                g.pose().translate(20 + i % 9 * 66, 20 + i / 9 * 80, 0);
                g.pose().scale(3.6F, 3.6F, 3.6F);
                g.renderItem(all.get(i), 0, 0);
                g.pose().popPose();
            }
        }
    }
}
