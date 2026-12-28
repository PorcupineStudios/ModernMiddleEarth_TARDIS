package com.porcupinestudios.tardisrb.client.wiring;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.serialization.JsonOps;
import com.porcupinestudios.ringbearer.api.logic.Board;
import com.porcupinestudios.ringbearer.api.logic.BoardRoutes;
import com.porcupinestudios.ringbearer.api.logic.Circuit;
import com.porcupinestudios.ringbearer.api.logic.Circuit.Part;
import com.porcupinestudios.ringbearer.api.logic.Circuit.Terminal;
import com.porcupinestudios.ringbearer.api.logic.Customs;
import com.porcupinestudios.ringbearer.api.logic.Delays;
import com.porcupinestudios.ringbearer.api.logic.LogicTuning;
import com.porcupinestudios.ringbearer.api.logic.PartType;
import com.porcupinestudios.ringbearer.api.logic.PartTypes;
import com.porcupinestudios.ringbearer.api.logic.Signal;
import com.porcupinestudios.tardisrb.TardisRB;
import com.porcupinestudios.tardisrb.net.WiringNet;
import com.porcupinestudios.tardisrb.wiring.LogicPanelBlock;
import com.porcupinestudios.tardisrb.wiring.LogicPanelBlockEntity;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import net.minecraft.ChatFormatting;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.minecraft.world.item.DyeColor;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

/**
 * A logic panel's breadboard (docs/wiring.md). Parts come from the tray on the left; drag from hole to hole to wire
 * them, or pull a wire onto bare board to choose what it goes to ({@link Finder}). What is picked shows its settings on
 * the right. A custom node opens onto a board of its own, whose changes go to every copy. Everything is live: the server runs the board and sends its
 * values, and each change is sent back as a whole circuit, so undo is only putting an older one back.
 */
public final class LogicScreen extends Screen {
    /** Size of one hole in the board's own units. */
    private static final int U = 10;
    private static final int TRAY = 104;
    private static final int SIDE = 126;
    private static final int HELP = 5;
    private static final int TOP = 24;
    /** How far a terminal's plate reaches out from the board, in holes. */
    private static final int PLATE = 9;
    private static final int UNDO = 200;
    private static final ResourceLocation HOLES = TardisRB.id("textures/gui/logic/holes.png");

    private static final int BACK = 0xFF17151A;
    private static final int PANEL = 0xFF26222A;
    private static final int EDGE = 0xFF6F4A26;
    private static final int BRASS = 0xFFC79A54;
    private static final int INK = 0xFFEFE6D6;
    private static final int DIM = 0xFF9C9284;
    private static final int BODY = 0xFF34303A;
    private static final int HEAD = 0xFF4A4351;
    private static final int AMBER = 0xFFFFB13D;
    private static final int GOOD = 0xFF7BE07B;
    private static final int BAD = 0xFFE5484D;

    /** A hole a wire can end in: a part's (id) or a terminal's ({@code -1 - i}) output or input. */
    private record Hole(int node, int index, boolean output) {}

    private final BlockPos pos;
    private final LogicTuning.Panel limits;
    private final Board board;
    /** The custom nodes opened on the way in, by their ids; none on the panel's own board. */
    private final List<Integer> open = new ArrayList<>();
    /** Where each board on the way was looked at, to come back to. */
    private final Deque<double[]> views = new ArrayDeque<>();
    /** What is on the board that is open, that node's own definition (null outside), its path and its size in holes. */
    private Circuit level;
    private Customs.Custom here;
    private String path = "";
    private int boardW;
    private int boardH;
    /** Saved nodes that were changed here, to be written when the player is done with them. */
    private final Set<ResourceLocation> follow = new LinkedHashSet<>();
    private Map<Circuit.Wire, List<int[]>> routes = Map.of();
    private BoardRoutes.Marks marks = BoardRoutes.Marks.NONE;
    private final Deque<Circuit> undo = new ArrayDeque<>();
    private final Deque<Circuit> redo = new ArrayDeque<>();
    /** The circuit last seen on the block, to notice another player's changes. */
    private Circuit seen;
    private int waiting;
    private double[] remembered = {};

    private static PartType.Group drawer = PartType.Group.LOGIC;
    private String search = "";
    private int trayScroll;
    private int sideScroll;
    private int sideLength;

    private double camX;
    private double camY;
    private double zoom = 1;
    private boolean placed;

    private final Set<Integer> picked = new LinkedHashSet<>();
    private Circuit.Wire pickedWire;
    private Hole pickedTerminal;
    private int pickedFrame = -1;
    /** The picked frame's corner is being pulled. */
    private boolean sizing;
    private Finder finder;
    /** When each part last grew, to show where. */
    private final Map<Integer, Long> grew = new java.util.HashMap<>();
    private double mouseX;
    private double mouseY;
    private long clickedAt;
    private int clickedPart;

    private PartType placing;
    private List<Part> pasting = List.of();
    private Delays delays;
    private Hole wiring;
    private int wiringColor;
    /** A wire lifted off an input to be put elsewhere; dropped on nothing, it is gone. */
    private boolean lifted;
    private boolean wiringMoved;
    private boolean panning;
    private boolean moving;
    private double grabX;
    private double grabY;
    private int moveX;
    private int moveY;
    private double[] box;
    private Component note = Component.empty();
    private int noteTicks;

    /** What was copied, with the custom nodes it needs. */
    private static Circuit clip = Circuit.empty(0, 0);

    public LogicScreen(LogicPanelBlockEntity be) {
        super(be.getBlockState().getBlock().getName());
        pos = be.getBlockPos();
        limits = be.limits();
        seen = be.circuit();
        board = new Board(seen);
        board.show(be.board().values());
        look();
    }

    public static void open(BlockPos pos) {
        Minecraft mc = Minecraft.getInstance();
        LogicPanelBlockEntity be = mc.level == null ? null : LogicPanelBlock.board(mc.level, pos);
        if (be != null) {
            mc.setScreen(new LogicScreen(be));
        }
    }

    // ------------------------------------------------------------------ the circuit

    /** The circuit on the board that is open: the panel's, or what is inside a custom node. */
    private Circuit circuit() {
        return level;
    }

    /** The panel's whole circuit. */
    private Circuit root() {
        return board.circuit();
    }

    /** Finds what the open board shows after a change; back out as far as the nodes on the way are gone. */
    private void look() {
        Circuit c = root();
        path = "";
        here = null;
        for (int i = 0; i < open.size(); i++) {
            Part p = c.part(open.get(i)).orElse(null);
            if (p == null || p.type().custom() == null) {
                while (open.size() > i) {
                    open.remove(open.size() - 1);
                    view(views.pop());
                }
                forget();
                break;
            }
            here = p.type().custom();
            c = here.inside();
            path += p.id() + "/";
        }
        level = c;
        LogicTuning.Inside in = LogicTuning.get().inside();
        boardW = here == null ? limits.width() : Math.max(in.width(), c.parts().stream()
                .mapToInt(p -> p.x() + BoardRoutes.PART_WIDTH + 2).max().orElse(0));
        boardH = here == null ? limits.height() : Math.max(in.height(), c.parts().stream()
                .mapToInt(p -> p.y() + p.height() + 1).max().orElse(0));
        lay();
    }

    private void view(double[] v) {
        camX = v[0];
        camY = v[1];
        zoom = v[2];
    }

    /** Nothing is picked any more. */
    private void forget() {
        picked.clear();
        pickedWire = null;
        pickedTerminal = null;
        pickedFrame = -1;
        finder = null;
    }

    /** Opens a custom node on the board: its nodes are shown in place of those round it. */
    void enter(int id) {
        if (circuit().part(id).filter(p -> p.type().custom() != null).isPresent()) {
            cancel();
            forget();
            views.push(new double[] {camX, camY, zoom});
            open.add(id);
            look();
            fit(false);
            sound(1.4F);
            selectionChanged();
        }
    }

    /** Back to the board that the open node is on. */
    void leave() {
        if (!open.isEmpty()) {
            cancel();
            keep();
            int id = open.remove(open.size() - 1);
            view(views.pop());
            look();
            sound(1.1F);
            pick(id, null, null);
        }
    }

    /** Writes the player's saved nodes that were changed on this board. */
    private void keep() {
        follow.stream().filter(k -> root().customs().get(k) != null).forEach(k -> LogicGroups.save(root().customs(), k));
        follow.clear();
    }

    private void lay() {
        routes = BoardRoutes.lay(circuit(), boardW, boardH);
        marks = BoardRoutes.marks(routes);
    }

    /** Puts a changed circuit on the board and sends it, unless it needs more room than the panel has. */
    private boolean commit(Circuit changed) {
        return commit(changed, -1, -1);
    }

    /** The same for the inside of a custom node that lost a socket: input {@code in} or output {@code out} (else -1). */
    private boolean commit(Circuit changed, int in, int out) {
        Circuit next = changed.grown(boardW, boardH);
        if (next.equals(circuit())) {
            return true;
        }
        if (here == null) {
            return whole(next.settled(boardW, boardH).pruned());
        }
        Circuit all = root().redefined(here.with(next), in, out);
        Circuit back = all;
        for (int id : open) {
            back = back.part(id).filter(p -> p.type().custom() != null).map(p -> p.type().custom().inside()).orElse(null);
            if (back == null) {
                break;
            }
        }
        if (back == null || back.parts().size() < next.parts().size()) {
            // it would hold itself, or lie deeper than a board can run
            say(Component.translatable("tardis_rb.logic.too_deep"));
            sound(0.5F);
            return false;
        }
        return whole(all.grown(limits.width(), limits.height()).settled(limits.width(), limits.height()));
    }

    /** Changes a custom node itself, for every copy. */
    private boolean define(java.util.function.UnaryOperator<Customs.Custom> f, ResourceLocation kind) {
        Customs.Custom c = root().customs().get(kind);
        return c != null && whole(root().redefined(f.apply(c), -1, -1));
    }

    /** Puts the panel's changed circuit on the board and sends it. */
    private boolean whole(Circuit next) {
        if (next.equals(root())) {
            return true;
        }
        if (next.cost() > limits.gates() && next.cost() > root().cost()) {
            say(Component.translatable("tardis_rb.logic.full", next.cost(), limits.gates()));
            sound(0.5F);
            return false;
        }
        if (!WiringNet.sendable(next)) {
            say(Component.translatable("tardis_rb.logic.too_much"));
            sound(0.5F);
            return false;
        }
        undo.push(root());
        while (undo.size() > UNDO) {
            undo.removeLast();
        }
        redo.clear();
        boolean cramped = circuit().cramped();
        put(next);
        if (!cramped && circuit().cramped()) {
            say(Component.translatable("tardis_rb.logic.cramped"));
        }
        return true;
    }

    private void put(Circuit whole) {
        Circuit had = circuit();
        String at = path;
        LogicGroups.library().stream().filter(s -> s.same(root().customs()) && !s.same(whole.customs()))
                .forEach(s -> follow.add(s.type().id()));
        board.set(whole);
        look();
        Circuit next = circuit();
        for (Part p : at.equals(path) ? next.parts() : List.<Part>of()) {
            Part was = had.part(p.id()).orElse(null);
            if (was != null && was.kind().equals(p.kind()) && was.height() != p.height()) {
                refreshLater |= picked.contains(p.id());
                if (was.height() < p.height()) {
                    grew.put(p.id(), Util.getMillis());
                }
            }
        }
        if (next.frames().size() != had.frames().size()) {
            pickedFrame = -1;
        }
        if (pickedTerminal != null && -1 - pickedTerminal.node() >= (pickedTerminal.output() ? next.inputs()
                : next.outputs()).size()) {
            pickedTerminal = null;
        }
        picked.removeIf(id -> next.part(id).isEmpty());
        if (pickedWire != null && !next.wires().contains(pickedWire)) {
            pickedWire = null;
        }
        waiting = 40;
        PacketDistributor.sendToServer(new WiringNet.Edit(pos, whole));
    }

    private void step(Deque<Circuit> from, Deque<Circuit> to) {
        if (!from.isEmpty()) {
            to.push(root());
            put(from.pop().over(root()));
            rebuildWidgets();
        }
    }

    private void say(Component text) {
        note = text;
        noteTicks = 80;
    }

    private void sound(float pitch) {
        minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.LEVER_CLICK, pitch, 0.35F));
    }

    void values(WiringNet.Panel p) {
        if (p.pos().equals(pos)) {
            board.show(p.values());
            remembered = p.memory();
        }
    }

    @Override
    public void tick() {
        noteTicks = Math.max(0, noteTicks - 1);
        LogicPanelBlockEntity be = minecraft.level == null ? null : LogicPanelBlock.board(minecraft.level, pos);
        if (be == null || !minecraft.player.canInteractWithBlock(pos, 9)) {
            onClose();
            return;
        }
        Circuit now = be.circuit();
        if (now.equals(root())) {
            waiting = 0;
            seen = now;
        } else if (waiting > 0) {
            waiting--;
        } else if (!moving && wiring == null) {
            // somebody else changed the board, or the server refused ours
            seen = now;
            board.set(now);
            look();
            picked.removeIf(id -> circuit().part(id).isEmpty());
            pickedWire = null;
            pickedTerminal = null;
            pickedFrame = -1;
            finder = null;
            rebuildWidgets();
        }
    }

    @Override
    public void added() {
        super.added();
        watch();
    }

    /** Asks the server for this board's values, and for what the picked memory holds. */
    private void watch() {
        PacketDistributor.sendToServer(new WiringNet.Watch(pos, true, picked.size() == 1 ? path + picked.iterator().next()
                : ""));
    }

    @Override
    public void removed() {
        keep();
        PacketDistributor.sendToServer(new WiringNet.Watch(pos, false, ""));
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    // ------------------------------------------------------------------ widgets

    /** On a wide window the side is always there, with help while nothing is picked, so the board never jumps. */
    private boolean wide() {
        return width >= TRAY + SIDE + 200;
    }

    private boolean sideOpen() {
        return wide() || !picked.isEmpty() || pickedWire != null || pickedTerminal != null || pickedFrame >= 0
                || here != null;
    }

    private int left() {
        return TRAY;
    }

    private int right() {
        return width - (sideOpen() ? SIDE : 0);
    }

    @Override
    protected void init() {
        if (!placed) {
            placed = true;
            fit(false);
        }
        int x = width - 4;
        x = tool(x, "fit", "Home", b -> fit(true), true);
        x = tool(x, "paste_board", "", b -> importBoard(), true);
        x = tool(x, "copy_board", "", b -> exportBoard(), true);
        x = tool(x, "examples", "", b -> minecraft.setScreen(new LogicExamples(this)), true);
        x = tool(x, "groups", "", b -> minecraft.setScreen(new LogicGroups(this)), true);
        x = tool(x, "redo", "Ctrl+Y", b -> step(redo, undo), !redo.isEmpty());
        tool(x, "undo", "Ctrl+Z", b -> step(undo, redo), !undo.isEmpty());

        EditBox find = new EditBox(font, 6, TOP + 6, TRAY - 12, 14, Component.translatable("tardis_rb.logic.search"));
        find.setHint(Component.translatable("tardis_rb.logic.search").withStyle(ChatFormatting.DARK_GRAY));
        find.setValue(search);
        find.setResponder(s -> {
            search = s;
            trayScroll = 0;
        });
        addRenderableWidget(find);
        if (here != null) {
            Component back = Component.translatable("tardis_rb.logic.up");
            addRenderableWidget(Button.builder(back, b -> leave()).bounds(left() + 4, TOP + 4, font.width(back) + 12, 16)
                    .tooltip(Tooltip.create(Component.translatable("tardis_rb.logic.up.tip"))).build());
        }
        if (sideOpen()) {
            side();
        }
    }

    private int tool(int right, String key, String keys, Button.OnPress press, boolean active) {
        Component text = Component.translatable("tardis_rb.logic." + key);
        int w = font.width(text) + 10;
        MutableComponent tip = Component.translatable("tardis_rb.logic." + key + ".tip");
        if (!keys.isEmpty()) {
            tip.append(Component.literal("\n" + keys).withStyle(ChatFormatting.GRAY));
        }
        Button b = Button.builder(text, press).bounds(right - w, 4, w, 16).tooltip(Tooltip.create(tip)).build();
        b.active = active;
        addRenderableWidget(b);
        return right - w - 3;
    }

    /** One line of the side panel; widgets that would fall outside it are left out until scrolled to. */
    private final class Rows {
        int y = TOP + 8 - sideScroll;
        final int x = width - SIDE + 7;
        final int w = SIDE - 14;
        final List<Object[]> texts = new ArrayList<>();

        boolean shown(int h) {
            return y >= TOP + 2 && y + h <= height - 4;
        }

        void text(Component t, int color) {
            for (FormattedCharSequence line : font.split(t, w)) {
                if (shown(9)) {
                    texts.add(new Object[] {line, x, y, color});
                }
                y += 10;
            }
        }

        void gap(int h) {
            y += h;
        }

        void add(net.minecraft.client.gui.components.AbstractWidget b, int h) {
            if (shown(h)) {
                addRenderableWidget(b);
            }
        }

        void button(Component text, Runnable run, String tip) {
            Button b = Button.builder(text, p -> run.run()).bounds(x, y, w, 16).build();
            if (tip != null) {
                b.setTooltip(Tooltip.create(Component.translatable(tip)));
            }
            add(b, 16);
            y += 19;
        }

        /** A number to type, with small steps beside it; {@code empty} is allowed when it may mean "no value". */
        void number(Component name, double value, double step, boolean mayBeEmpty,
                java.util.function.DoubleConsumer set) {
            text(name, DIM);
            EditBox e = new EditBox(font, x, y, w - 34, 14, name);
            e.setMaxLength(16);
            e.setValue(Signal.none(value) ? "" : exact(value));
            if (mayBeEmpty) {
                e.setHint(Component.translatable("tardis_rb.logic.nothing").withStyle(ChatFormatting.DARK_GRAY));
            }
            e.setResponder(s -> {
                Double v = parse(s, mayBeEmpty);
                e.setTextColor(v == null ? BAD : 0xE0E0E0);
                if (v != null) {
                    set.accept(v);
                }
            });
            add(e, 14);
            for (int s = -1; s <= 1; s += 2) {
                int by = s;
                add(Button.builder(Component.literal(s < 0 ? "-" : "+"), b -> {
                    Double v = parse(e.getValue(), false);
                    double much = step * (hasShiftDown() ? 10 : 1);
                    e.setValue(exact(Math.rint(((v == null ? 0 : v) + by * much) * 1e6) / 1e6));
                }).bounds(x + w - (s < 0 ? 32 : 15), y, 15, 14).build(), 14);
            }
            y += 18;
        }
    }

    private Rows rows;

    private static String exact(double v) {
        return v == Math.rint(v) && Math.abs(v) < 1e15 ? Long.toString((long) v)
                : java.math.BigDecimal.valueOf(v).stripTrailingZeros().toPlainString();
    }

    private static Double parse(String s, boolean mayBeEmpty) {
        if (s.isBlank()) {
            return mayBeEmpty ? Signal.NONE : null;
        }
        try {
            double v = Double.parseDouble(s.trim());
            return Double.isFinite(v) && Math.abs(v) <= 1e12 ? v : null;
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private void side() {
        Rows r = new Rows();
        rows = r;
        if (pickedWire != null) {
            wireSide(r);
        } else if (pickedFrame >= 0) {
            frameSide(r);
        } else if (picked.isEmpty() && pickedTerminal == null && here != null) {
            insideSide(r);
        } else if (picked.isEmpty() && pickedTerminal == null) {
            r.text(Component.translatable("tardis_rb.logic.help"), BRASS);
            for (int i = 1; i <= HELP; i++) {
                r.gap(3);
                r.text(Component.translatable("tardis_rb.logic.help." + i), i == HELP ? DIM : INK);
            }
        } else if (pickedTerminal != null) {
            terminalSide(r);
        } else if (picked.size() > 1) {
            r.text(Component.translatable("tardis_rb.logic.many", picked.size()), INK);
            r.gap(4);
            r.button(Component.translatable("tardis_rb.logic.pack"), this::pack, "tardis_rb.logic.pack.tip");
            r.button(Component.translatable("tardis_rb.logic.frame"), this::frame, "tardis_rb.logic.frame.tip");
            removeRows(r);
        } else {
            circuit().part(picked.iterator().next()).ifPresent(p -> partSide(r, p));
        }
        sideLength = r.y + sideScroll - TOP;
    }

    private void removeRows(Rows r) {
        r.button(Component.translatable("tardis_rb.logic.duplicate"), this::duplicate, null);
        if (circuit().wires().stream().anyMatch(w -> picked.contains(w.from()))) {
            r.button(Component.translatable("tardis_rb.logic.bypass"), this::bypassPicked, "tardis_rb.logic.bypass.tip");
        }
        r.button(Component.translatable("tardis_rb.logic.remove"), this::removePicked, null);
    }

    private void frameSide(Rows r) {
        int i = pickedFrame;
        Circuit.Frame f = circuit().frames().get(i);
        r.text(Component.translatable("tardis_rb.logic.a_frame").withStyle(ChatFormatting.BOLD), BRASS);
        r.text(Component.translatable("tardis_rb.logic.a_frame.tip"), INK);
        r.gap(3);
        r.text(Component.translatable("tardis_rb.logic.name"), DIM);
        EditBox name = new EditBox(font, r.x, r.y, r.w, 14, Component.translatable("tardis_rb.logic.name"));
        name.setMaxLength(Circuit.LABEL);
        name.setValue(f.title());
        name.setResponder(t -> commit(framed(i, circuit().frames().get(i).named(t))));
        r.add(name, 14);
        r.y += 18;
        colors(r, f.color(), c -> {
            commit(framed(i, circuit().frames().get(i).painted(c)));
            rebuildWidgets();
        });
        r.gap(4);
        r.button(Component.translatable("tardis_rb.logic.pack"), this::pack, "tardis_rb.logic.pack.tip");
        r.button(Component.translatable("tardis_rb.logic.duplicate"), this::duplicate, null);
        r.button(Component.translatable("tardis_rb.logic.remove_frame"), this::removePicked, "tardis_rb.logic.remove_frame.tip");
        r.button(Component.translatable("tardis_rb.logic.remove_group"), () -> {
            Set<Integer> in = new java.util.HashSet<>();
            inside(i).forEach(p -> in.add(p.id()));
            commit(framed(i, null).without(in));
            sound(0.7F);
            rebuildWidgets();
        }, "tardis_rb.logic.remove_group.tip");
    }

    private List<Part> inside(int frame) {
        return circuit().parts().stream().filter(circuit().frames().get(frame)::holds).toList();
    }

    /** Makes what is picked, or what is in the picked frame, into one custom node in its place, and saves it. */
    void pack() {
        Circuit.Frame f = pickedFrame >= 0 ? circuit().frames().get(pickedFrame) : null;
        Set<Integer> ids = new LinkedHashSet<>(picked);
        if (f != null) {
            ids.clear();
            inside(pickedFrame).forEach(p -> ids.add(p.id()));
        }
        if (ids.isEmpty()) {
            say(Component.translatable("tardis_rb.logic.pack.none"));
            return;
        }
        ResourceLocation kind = Customs.fresh();
        Circuit.Packed p = circuit().packed(ids, kind, f != null && !f.title().isBlank() ? f.title() : freeName(),
                f != null ? f.color() : WireLook.ORDER[root().customs().all().size() % WireLook.ORDER.length]).orElse(null);
        if (p == null) {
            say(Component.translatable("tardis_rb.logic.pack.cant"));
            sound(0.5F);
        } else if (commit(p.circuit())) {
            say(Component.translatable(LogicGroups.save(root().customs(), kind) ? "tardis_rb.logic.pack.done"
                    : "tardis_rb.logic.save_node.failed"));
            sound(1.3F);
            pick(p.id(), null, null);
            // straight to its name
            children().stream().filter(c -> c instanceof EditBox e && e.getX() > width - SIDE).findFirst().ifPresent(c -> {
                setFocused(c);
                ((EditBox) c).setHighlightPos(0);
            });
        }
    }

    private String freeName() {
        Set<String> used = new java.util.HashSet<>();
        customs(t -> true).forEach(t -> used.add(t.custom().name()));
        for (int i = 1;; i++) {
            String n = Component.translatable("tardis_rb.logic.new_node", i).getString();
            if (!used.contains(n)) {
                return n;
            }
        }
    }

    /** The custom nodes there are, those of this board first, then the player's saved ones that it doesn't have. */
    private List<PartType> customs(java.util.function.Predicate<PartType> which) {
        Map<ResourceLocation, PartType> l = new java.util.LinkedHashMap<>();
        root().customs().types().forEach(t -> l.put(t.id(), t));
        LogicGroups.library().forEach(s -> l.putIfAbsent(s.type().id(), s.type()));
        return l.values().stream().filter(which).toList();
    }

    /** Every node that can go on the open board. Not one that would then lie in itself. */
    private List<PartType> nodes() {
        List<PartType> l = new ArrayList<>(PartTypes.all());
        l.addAll(customs(t -> here == null || !t.custom().inside().customs().holds(t.id(), here.kind())));
        l.removeIf(t -> !t.offered());
        return l;
    }

    /** Takes a saved node, or somebody's group, in hand, to be put down with a click. */
    void hold(Circuit group) {
        cancel();
        clip = group;
        pasting = clip.parts();
    }

    /** What the side shows of a custom node, both when it is picked and when it is open. */
    private void customSide(Rows r, Customs.Custom c) {
        r.text(Component.translatable("tardis_rb.logic.node_name"), DIM);
        EditBox name = new EditBox(font, r.x, r.y, r.w, 14, Component.translatable("tardis_rb.logic.node_name"));
        name.setMaxLength(Circuit.LABEL);
        name.setValue(c.name());
        name.setResponder(t -> define(d -> d.called(t, d.color()), c.kind()));
        r.add(name, 14);
        r.y += 18;
        colors(r, c.color(), k -> {
            define(d -> d.called(d.name(), k), c.kind());
            rebuildWidgets();
        });
        r.gap(2);
    }

    /** The open custom node itself: its name, colour and sockets. */
    private void insideSide(Rows r) {
        r.text(Component.translatable("tardis_rb.logic.inside").withStyle(ChatFormatting.BOLD), BRASS);
        r.text(Component.translatable("tardis_rb.logic.inside.tip"), INK);
        r.gap(3);
        customSide(r, here);
        LogicTuning.Inside most = LogicTuning.get().inside();
        if (circuit().inputs().size() < most.inputs()) {
            r.button(Component.translatable("tardis_rb.logic.add_input"), () -> addSocket(false), "tardis_rb.logic.socket.tip");
        }
        if (circuit().outputs().size() < most.outputs()) {
            r.button(Component.translatable("tardis_rb.logic.add_output"), () -> addSocket(true), "tardis_rb.logic.socket.tip");
        }
        r.button(Component.translatable("gui.done"), this::leave, "tardis_rb.logic.up.tip");
    }

    void addSocket(boolean output) {
        int n = output ? circuit().outputs().size() : circuit().inputs().size();
        if (commit(circuit().withTerminal(output, new Terminal("", Signal.LEVEL, (n * 2 + (output ? 1 : 0)) % 16)))) {
            sound(1.3F);
            pick(null, null, new Hole(-1 - n, 0, !output));
        }
    }

    /** Buttons for one copy of a custom node on the board. */
    private void copySide(Rows r, Part p) {
        Customs.Custom c = p.type().custom();
        r.button(Component.translatable("tardis_rb.logic.open"), () -> enter(p.id()), "tardis_rb.logic.open.tip");
        r.button(Component.translatable("tardis_rb.logic.unpack"), () -> unpack(p.id()), "tardis_rb.logic.unpack.tip");
        LogicGroups.Saved s = LogicGroups.of(c.kind());
        if (s == null) {
            r.button(Component.translatable("tardis_rb.logic.save_node"), () -> saveNode(c.kind()),
                    "tardis_rb.logic.save_node.tip");
        } else if (!s.same(root().customs()) && !follow.contains(c.kind())) {
            r.gap(2);
            r.text(Component.translatable("tardis_rb.logic.saved_differs"), AMBER);
            r.button(Component.translatable("tardis_rb.logic.use_saved"), () -> {
                whole(root().knowing(s.circuit().over(root()).customs()).settled(limits.width(), limits.height()));
                sound(1.3F);
                rebuildWidgets();
            }, "tardis_rb.logic.use_saved.tip");
            r.button(Component.translatable("tardis_rb.logic.save_node"), () -> saveNode(c.kind()),
                    "tardis_rb.logic.save_node.tip");
        }
        r.gap(4);
    }

    private void saveNode(ResourceLocation kind) {
        say(Component.translatable(LogicGroups.save(root().customs(), kind) ? "tardis_rb.logic.save_node.done"
                : "tardis_rb.logic.save_node.failed"));
        sound(1.3F);
        rebuildWidgets();
    }

    /** Takes a custom node apart into the nodes that were in it. */
    void unpack(int id) {
        List<Integer> ids = new ArrayList<>();
        Circuit c = circuit().unpacked(id, boardW, boardH, ids).orElse(null);
        if (c == null) {
            say(Component.translatable("tardis_rb.logic.no_room"));
            sound(0.5F);
        } else if (commit(c)) {
            sound(0.8F);
            picked.clear();
            picked.addAll(ids);
            selectionChanged();
        }
    }

    /** The circuit with frame {@code i} changed, or taken away (null). */
    private Circuit framed(int i, Circuit.Frame f) {
        List<Circuit.Frame> l = new ArrayList<>(circuit().frames());
        if (f == null) {
            l.remove(i);
        } else {
            l.set(i, f);
        }
        return circuit().framed(l);
    }

    /** Draws a frame round everything picked. */
    private void frame() {
        List<Part> in = circuit().parts().stream().filter(p -> picked.contains(p.id())).toList();
        if (in.isEmpty() || circuit().frames().size() >= Circuit.FRAMES) {
            say(Component.translatable("tardis_rb.logic.frame.none"));
            return;
        }
        int x0 = Math.max(0, in.stream().mapToInt(Part::x).min().getAsInt() - 1);
        int y0 = Math.max(0, in.stream().mapToInt(Part::y).min().getAsInt() - 2);
        int x1 = Math.min(boardW, in.stream().mapToInt(Part::x).max().getAsInt() + BoardRoutes.PART_WIDTH + 1);
        int y1 = Math.min(boardH, in.stream().mapToInt(p -> p.y() + p.height()).max().getAsInt() + 1);
        List<Circuit.Frame> l = new ArrayList<>(circuit().frames());
        l.add(new Circuit.Frame(x0, y0, x1 - x0, y1 - y0, "", WireLook.ORDER[l.size() % WireLook.ORDER.length]));
        commit(circuit().framed(l));
        pickFrame(l.size() - 1);
        // straight to its name
        children().stream().filter(c -> c instanceof EditBox e && e.getX() > width - SIDE).findFirst()
                .ifPresent(this::setFocused);
    }

    private void pickFrame(int i) {
        pick(null, null, null);
        pickedFrame = i;
        rebuildWidgets();
    }

    /** The frame whose title bar is here, or -1; the last drawn is on top. */
    private int frameAt(double x, double y) {
        for (int i = circuit().frames().size() - 1; i >= 0; i--) {
            Circuit.Frame f = circuit().frames().get(i);
            if (x >= f.x() * U && x < (f.x() + f.w()) * U && y >= f.y() * U && y < (f.y() + 1) * U) {
                return i;
            }
        }
        return -1;
    }

    private int cornerAt(double x, double y) {
        for (int i = circuit().frames().size() - 1; i >= 0; i--) {
            Circuit.Frame f = circuit().frames().get(i);
            double dx = (f.x() + f.w()) * U - x;
            double dy = (f.y() + f.h()) * U - y;
            if (dx >= -2 && dy >= -2 && dx < U && dy < U) {
                return i;
            }
        }
        return -1;
    }

    /** What the picked frame becomes if the mouse is let go now, kept on the board. */
    private Circuit.Frame heldFrame() {
        Circuit.Frame f = circuit().frames().get(pickedFrame);
        if (sizing) {
            return f.sized(Mth.clamp(f.w() + moveX, 4, boardW - f.x()),
                    Mth.clamp(f.h() + moveY, 2, boardH - f.y()));
        }
        return moving ? f.at(Mth.clamp(f.x() + moveX, 0, boardW - f.w()),
                Mth.clamp(f.y() + moveY, 0, boardH - f.h())) : f;
    }

    private void bypassPicked() {
        if (!picked.isEmpty()) {
            commit(circuit().bypassed(new LinkedHashSet<>(picked)));
            sound(0.7F);
            rebuildWidgets();
        }
    }

    private void partSide(Rows r, Part p) {
        PartType t = p.type();
        r.text(t.title().copy().withStyle(ChatFormatting.BOLD), BRASS);
        r.text(t.description(), INK);
        int cost = t.cost();
        if (cost != (t.custom() == null ? 1 : t.custom().inside().parts().size())) {
            r.text(Component.translatable("tardis_rb.logic.cost", cost), DIM);
        }
        r.gap(3);
        if (t.custom() != null) {
            customSide(r, t.custom());
            copySide(r, p);
        }
        r.text(Component.translatable(t.custom() != null ? "tardis_rb.logic.copy_name" : t.remembers() ? "tardis_rb.logic.variable" : "tardis_rb.logic.name"), DIM);
        EditBox name = new EditBox(font, r.x, r.y, r.w, 14, Component.translatable("tardis_rb.logic.name"));
        name.setMaxLength(Circuit.LABEL);
        name.setValue(p.label());
        name.setResponder(s -> commit(circuit().change(p.id(), q -> q.named(s))));
        r.add(name, 14);
        r.y += 18;
        for (int i = 0; i < t.settings().size(); i++) {
            setting(r, p, i, t.settings().get(i));
        }
        List<PartType.Socket> in = p.ins();
        boolean first = true;
        for (int i = 0; i < in.size(); i++) {
            if (circuit().into(p.id(), i).isPresent()) {
                continue;
            }
            if (first) {
                r.gap(2);
                r.text(Component.translatable("tardis_rb.logic.unwired"), BRASS);
                first = false;
            }
            int socket = i;
            if (in.get(i).kind() == Signal.SWITCH) {
                boolean on = Signal.on(p.rests()[i]);
                r.button(in.get(i).label().copy().append(": ").append(state(on)), () -> {
                    commit(circuit().change(p.id(), q -> q.rest(socket, on ? 0 : 1)));
                    rebuildWidgets();
                }, null);
            } else {
                r.number(in.get(i).label(), p.rests()[i], 1, true,
                        v -> commit(circuit().change(p.id(), q -> q.rest(socket, v))));
            }
        }
        if (t.remembers()) {
            r.gap(2);
            r.text(Component.translatable("tardis_rb.logic.holds", LogicTuning.get().slots(p.kind())), BRASS);
            memoryAt = r.y;
            r.y += 10 * Math.min(LogicTuning.get().slots(p.kind()), 64);
        }
        r.gap(4);
        r.button(Component.translatable("tardis_rb.logic.swap"), () -> find(null, p.id()), "tardis_rb.logic.swap.tip");
        removeRows(r);
    }

    private int memoryAt;

    private static Component state(boolean on) {
        return Component.translatable(on ? "options.on" : "options.off");
    }

    private void setting(Rows r, Part p, int i, PartType.Setting s) {
        Component name = Component.translatable("logic.setting." + s.key());
        double v = p.settings()[i];
        switch (s.style()) {
            case CHOICE -> r.button(name.copy().append(": ")
                    .append(Component.translatable("logic.choice." + s.choices().get((int) v))), () -> {
                        int n = s.choices().size();
                        double next = Math.floorMod((int) v + (hasShiftDown() ? -1 : 1), n);
                        commit(circuit().change(p.id(), q -> q.set(i, next)));
                        rebuildWidgets();
                    }, null);
            case MEMORY -> {
                List<Part> all = circuit().parts().stream().filter(q -> q.type().remembers()).toList();
                Part now = circuit().part((int) v).orElse(null);
                r.button(name.copy().append(": ").append(now == null
                        ? Component.translatable("tardis_rb.logic.nothing") : called(now)), () -> {
                            if (!all.isEmpty()) {
                                Part next = all.get((all.indexOf(now) + 1) % all.size());
                                commit(circuit().change(p.id(), q -> q.set(i, next.id())));
                                rebuildWidgets();
                            } else {
                                say(Component.translatable("tardis_rb.logic.no_memory"));
                            }
                        }, "tardis_rb.logic.memory.tip");
            }
            case SECONDS -> r.number(name.copy().append(" ").append(Component.translatable("tardis_rb.logic.seconds")),
                    v / 20, 0.5, false, x -> commit(circuit().change(p.id(), q -> q.set(i, x * 20))));
            case GROWS -> {
                r.text(Component.translatable("tardis_rb.logic.grows." + s.key(), LogicTuning.get().sockets()), DIM);
                r.gap(3);
            }
            default -> r.number(name, v, 1, false, x -> commit(circuit().change(p.id(), q -> q.set(i, x))));
        }
    }

    /** The side panel no longer matches a part that grew; it is made again once nothing is being typed in it. */
    private boolean refreshLater;

    private static Component called(Part p) {
        return p.label().isEmpty() ? Component.empty().append(p.type().title()).append(" " + p.id())
                : Component.literal(p.label());
    }

    private void wireSide(Rows r) {
        Circuit.Wire w = pickedWire;
        Signal k = circuit().kindOut(w.from(), w.out());
        r.text(Component.translatable("tardis_rb.logic.wire", Component.translatable("logic.kind."
                + k.getSerializedName())).withStyle(ChatFormatting.BOLD), BRASS);
        r.text(Component.translatable("tardis_rb.logic.goes", holeName(new Hole(w.from(), w.out(), true)),
                holeName(new Hole(w.to(), w.in(), false))), INK);
        r.gap(3);
        colors(r, w.color(), c -> {
            Circuit.Wire next = w.painted(c);
            commit(circuit().repaint(w, c));
            pickedWire = next;
            rebuildWidgets();
        });
        r.gap(4);
        r.button(Component.translatable("tardis_rb.logic.remove"), this::removePicked, null);
    }

    private void colors(Rows r, int now, java.util.function.IntConsumer set) {
        r.text(Component.translatable("tardis_rb.logic.color"), DIM);
        for (int i = 0; i < 16; i++) {
            int c = i;
            r.add(new Swatch(r.x + i % 8 * 14, r.y + i / 8 * 14, c, c == now, () -> set.accept(c)), 14);
        }
        r.y += 32;
    }

    private void terminalSide(Rows r) {
        Hole h = pickedTerminal;
        int i = -1 - h.node();
        Terminal t = h.output() ? circuit().inputs().get(i) : circuit().outputs().get(i);
        boolean out = !h.output();
        String key = "tardis_rb.logic." + (here != null ? "node" : "panel") + (out ? "_out" : "_in");
        r.text(Component.translatable(key, i + 1).withStyle(ChatFormatting.BOLD), BRASS);
        r.text(Component.translatable(key + ".tip"), INK);
        r.gap(3);
        r.text(Component.translatable("tardis_rb.logic.name"), DIM);
        EditBox name = new EditBox(font, r.x, r.y, r.w, 14, Component.translatable("tardis_rb.logic.name"));
        name.setMaxLength(Circuit.LABEL);
        name.setValue(t.name());
        name.setResponder(s -> {
            Terminal n = out ? circuit().outputs().get(i) : circuit().inputs().get(i);
            commit(circuit().terminal(out, i, n.named(s)));
        });
        r.add(name, 14);
        r.y += 18;
        r.button(Component.translatable("tardis_rb.logic.carries",
                Component.translatable("logic.kind." + t.kind().getSerializedName())), () -> {
                    Signal next = Signal.values()[(t.kind().ordinal() + 1) % 3];
                    Terminal n = out ? circuit().outputs().get(i) : circuit().inputs().get(i);
                    commit(circuit().terminal(out, i, n.of(next)));
                    rebuildWidgets();
                }, "tardis_rb.logic.carries.tip");
        if (!out && here == null) {
            r.button(Component.translatable("tardis_rb.logic.keeps." + t.keeps()), () -> {
                commit(circuit().terminal(false, i, circuit().inputs().get(i).keeping(!t.keeps())));
                rebuildWidgets();
            }, "tardis_rb.logic.keeps.tip");
        }
        colors(r, t.color(), c -> {
            Terminal n = out ? circuit().outputs().get(i) : circuit().inputs().get(i);
            commit(circuit().terminal(out, i, n.painted(c)));
            rebuildWidgets();
        });
        if (here != null) {
            r.button(Component.translatable("tardis_rb.logic.remove_socket"), () -> {
                pickedTerminal = null;
                commit(circuit().withoutTerminal(out, i), out ? -1 : i, out ? i : -1);
                sound(0.7F);
                rebuildWidgets();
            }, "tardis_rb.logic.remove_socket.tip");
        }
    }

    /** One colour to choose. */
    private static final class Swatch extends net.minecraft.client.gui.components.AbstractButton {
        private final int color;
        private final boolean on;
        private final Runnable run;

        Swatch(int x, int y, int color, boolean on, Runnable run) {
            super(x, y, 12, 12, Component.translatable("color.minecraft." + DyeColor.byId(color).getName()));
            this.color = color;
            this.on = on;
            this.run = run;
            setTooltip(Tooltip.create(getMessage()));
        }

        @Override
        public void onPress() {
            run.run();
        }

        @Override
        protected void renderWidget(GuiGraphics g, int mx, int my, float t) {
            g.fill(getX(), getY(), getX() + 12, getY() + 12, on ? 0xFFFFFFFF : isHoveredOrFocused() ? BRASS : 0xFF000000);
            g.fill(getX() + 1, getY() + 1, getX() + 11, getY() + 11, WireLook.rgb(color));
            g.fill(getX() + 1, getY() + 1, getX() + 11, getY() + 3, 0x44FFFFFF);
        }

        @Override
        protected void updateWidgetNarration(net.minecraft.client.gui.narration.NarrationElementOutput n) {
            defaultButtonNarrationText(n);
        }
    }

    private void pick(Integer part, Circuit.Wire wire, Hole terminal) {
        picked.clear();
        if (part != null) {
            picked.add(part);
        }
        pickedWire = wire;
        pickedTerminal = terminal;
        sideScroll = 0;
        selectionChanged();
    }

    private void selectionChanged() {
        remembered = new double[0];
        watch();
        rebuildWidgets();
    }

    // ------------------------------------------------------------------ the view

    private void fit(boolean whole) {
        double w = (boardW + 2 * PLATE) * U;
        double h = (boardH + 2) * U;
        zoom = Mth.clamp(Math.min((viewWidth() - 8) / w, (height - TOP - 18) / h), 0.2, 2);
        camX = boardW * U / 2.0;
        camY = boardH * U / 2.0;
        // a big board starts zoomed in enough to read, on its inputs
        if (!whole && zoom < 0.45) {
            zoom = 0.75;
            Circuit c = circuit();
            double left = -PLATE * U + viewWidth() / 2.0 / zoom - 6;
            camX = Math.min(camX, left);
            double top = (height - TOP) / 2.0 / zoom - U;
            camY = c.parts().isEmpty() ? top : Math.max(top, c.parts().stream().mapToInt(Part::y).min().orElse(0) * U
                    + top - U);
            camY = Math.min(camY, Math.max(top, boardH * U - top + U));
        }
    }

    private double midX() {
        return TRAY + viewWidth() / 2.0;
    }

    private double viewWidth() {
        return width - TRAY - (wide() ? SIDE : 0);
    }

    private double midY() {
        return TOP + (height - TOP) / 2.0;
    }

    private double bx(double mx) {
        return (mx - midX()) / zoom + camX;
    }

    private double by(double my) {
        return (my - midY()) / zoom + camY;
    }

    private boolean onBoard(double mx, double my) {
        return mx >= left() && mx < right() && my >= TOP;
    }

    // ------------------------------------------------------------------ what is under the mouse

    private double[] at(Hole h) {
        int[] p = h.output() ? BoardRoutes.outHole(circuit(), h.node(), h.index(), boardW, boardH)
                : BoardRoutes.inHole(circuit(), h.node(), h.index(), boardW, boardH);
        double x = p[0] + (h.output() ? -1 : 1);
        return new double[] {(x + 0.5) * U, (p[1] + 0.5) * U};
    }

    private List<Hole> holes() {
        List<Hole> all = new ArrayList<>();
        for (int i = 0; i < circuit().inputs().size(); i++) {
            all.add(new Hole(-1 - i, 0, true));
        }
        for (int i = 0; i < circuit().outputs().size(); i++) {
            all.add(new Hole(-1 - i, 0, false));
        }
        for (Part p : circuit().parts()) {
            for (int i = 0; i < p.ins().size(); i++) {
                all.add(new Hole(p.id(), i, false));
            }
            for (int i = 0; i < p.outs().size(); i++) {
                all.add(new Hole(p.id(), i, true));
            }
        }
        return all;
    }

    /** The hole at a point; while a wire is held, the nearest one it fits within a wider reach. */
    private Hole holeAt(double x, double y) {
        Hole near = nearHole(x, y);
        Part p = near == null && wiring != null ? partAt(x, y) : null;
        if (p == null) {
            return near;
        }
        // held over a part, a wire goes to its first free socket that fits
        int i = circuit().free(p.id(), wiring.node(), wiring.index(), wiring.output());
        return i < 0 ? null : new Hole(p.id(), i, !wiring.output());
    }

    private Hole nearHole(double x, double y) {
        Hole best = null;
        double near = wiring != null ? 14 : 6.5;
        for (Hole h : holes()) {
            if (wiring != null && !fits(wiring, h) && !h.equals(wiring)) {
                continue;
            }
            double[] p = at(h);
            double d = Math.max(Math.abs(p[0] - x), Math.abs(p[1] - y));
            if (d < near) {
                near = d;
                best = h;
            }
        }
        return best;
    }

    private boolean fits(Hole a, Hole b) {
        if (a.output() == b.output()) {
            return false;
        }
        Hole out = a.output() ? a : b;
        Hole in = a.output() ? b : a;
        return taking(out, in).canJoin(out.node(), out.index(), in.node(), in.index());
    }

    /** The open node's circuit with a socket that nothing in it uses yet made the kind of what is about to be wired to it. */
    private Circuit taking(Hole out, Hole in) {
        Circuit c = circuit();
        if (here == null || out.node() < 0 && in.node() < 0) {
            return c;
        }
        if (in.node() < 0 && c.into(in.node(), 0).isEmpty()) {
            int i = -1 - in.node();
            return c.terminal(true, i, c.outputs().get(i).of(c.kindOut(out.node(), out.index())));
        }
        Signal want = out.node() < 0 ? c.kindIn(in.node(), in.index()) : null;
        if (want != null && want != Signal.ANY && c.wires().stream().noneMatch(w -> w.from() == out.node())) {
            int i = -1 - out.node();
            return c.terminal(false, i, c.inputs().get(i).of(want));
        }
        return c;
    }

    private Part partAt(double x, double y) {
        List<Part> l = circuit().parts();
        for (int i = l.size() - 1; i >= 0; i--) {
            Part p = l.get(i);
            if (x >= p.x() * U && x < (p.x() + BoardRoutes.PART_WIDTH) * U && y >= p.y() * U
                    && y < (p.y() + p.height()) * U) {
                return p;
            }
        }
        return null;
    }

    private Hole terminalAt(double x, double y) {
        for (int side = 0; side < 2; side++) {
            boolean input = side == 0;
            if (input ? x < -PLATE * U || x >= 0 : x < boardW * U || x >= (boardW + PLATE) * U) {
                continue;
            }
            int n = input ? circuit().inputs().size() : circuit().outputs().size();
            for (int i = 0; i < n; i++) {
                int row = BoardRoutes.terminalRow(i, n, boardH);
                if (y >= row * U - 1 && y < (row + 1) * U + 1) {
                    return new Hole(-1 - i, 0, input);
                }
            }
        }
        return null;
    }

    private Circuit.Wire wireAt(double x, double y) {
        Circuit.Wire best = null;
        double near = 4 / Math.min(1, zoom);
        for (var e : routes.entrySet()) {
            List<int[]> p = e.getValue();
            for (int i = 0; i + 1 < p.size(); i++) {
                double x0 = (Math.min(p.get(i)[0], p.get(i + 1)[0]) + 0.5) * U;
                double x1 = (Math.max(p.get(i)[0], p.get(i + 1)[0]) + 0.5) * U;
                double y0 = (Math.min(p.get(i)[1], p.get(i + 1)[1]) + 0.5) * U;
                double y1 = (Math.max(p.get(i)[1], p.get(i + 1)[1]) + 0.5) * U;
                double d = Math.max(Math.max(x0 - x, x - x1), Math.max(y0 - y, y - y1));
                if (d < near) {
                    near = d;
                    best = e.getKey();
                }
            }
        }
        return best;
    }

    private Component holeName(Hole h) {
        if (h.node() < 0) {
            int i = -1 - h.node();
            return LogicPanelBlockEntity.name(h.output() ? circuit().inputs().get(i) : circuit().outputs().get(i),
                    !h.output(), i);
        }
        Part p = circuit().part(h.node()).orElseThrow();
        return Component.empty().append(p.label().isEmpty() ? p.type().title() : Component.literal(p.label()))
                .append(" ").append((h.output() ? p.outs() : p.ins()).get(h.index()).label());
    }

    private Signal kind(Hole h) {
        return h.output() ? circuit().kindOut(h.node(), h.index()) : circuit().kindIn(h.node(), h.index());
    }

    private double value(Hole h) {
        if (h.output()) {
            return board.value(path, h.node(), h.index());
        }
        return circuit().into(h.node(), h.index()).map(w -> circuit().kindOut(w.from(), w.out())
                .convert(board.value(path, w.from(), w.out()), kind(h)))
                .orElseGet(() -> h.node() < 0 ? Signal.NONE : circuit().part(h.node()).orElseThrow().rests()[h.index()]);
    }

    // ------------------------------------------------------------------ mouse and keys

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        mouseX = mx;
        mouseY = my;
        if (finder != null) {
            return finder.click(mx, my);
        }
        if (super.mouseClicked(mx, my, button)) {
            return true;
        }
        setFocused(null);
        if (mx < TRAY && my > TOP) {
            return trayClick(mx, my);
        }
        if (!onBoard(mx, my)) {
            return false;
        }
        double x = bx(mx);
        double y = by(my);
        if (button == GLFW.GLFW_MOUSE_BUTTON_MIDDLE) {
            panning = true;
            return true;
        }
        if (button == GLFW.GLFW_MOUSE_BUTTON_RIGHT) {
            rightClick(x, y);
            return true;
        }
        if (placing != null || !pasting.isEmpty()) {
            drop(x, y);
            return true;
        }
        Hole h = holeAt(x, y);
        if (wiring != null) {
            finish(h, x, y);
            return true;
        }
        if (h != null && hasAltDown()) {
            Circuit c = circuit();
            for (Circuit.Wire w : c.wires()) {
                if (h.output() ? w.from() == h.node() && w.out() == h.index() : w.to() == h.node() && w.in() == h.index()) {
                    c = c.cut(w);
                }
            }
            commit(c);
            sound(0.7F);
            rebuildWidgets();
            return true;
        }
        if (h != null) {
            start(h);
            return true;
        }
        Part p = partAt(x, y);
        if (p != null) {
            long then = p.id() == clickedPart ? clickedAt : 0;
            clickedPart = p.id();
            clickedAt = Util.getMillis();
            if (p.type().custom() != null && clickedAt - then < 250 && !hasShiftDown() && !hasControlDown()) {
                enter(p.id());
                return true;
            }
            if (hasShiftDown() || hasControlDown()) {
                if (!picked.remove(p.id())) {
                    picked.add(p.id());
                }
                pickedWire = null;
                pickedTerminal = null;
                pickedFrame = -1;
                selectionChanged();
            } else if (!picked.contains(p.id())) {
                pick(p.id(), null, null);
            }
            moving = picked.contains(p.id());
            grabX = x;
            grabY = y;
            moveX = 0;
            moveY = 0;
            return true;
        }
        Hole t = terminalAt(x, y);
        if (t != null) {
            pick(null, null, t);
            return true;
        }
        Circuit.Wire w = wireAt(x, y);
        if (w != null) {
            pick(null, w, null);
            return true;
        }
        int corner = cornerAt(x, y);
        int f = corner >= 0 ? corner : frameAt(x, y);
        if (f >= 0) {
            pickFrame(f);
            sizing = corner >= 0;
            moving = !sizing;
            if (moving) {
                circuit().parts().stream().filter(circuit().frames().get(f)::holds).forEach(q -> picked.add(q.id()));
            }
            grabX = x;
            grabY = y;
            moveX = 0;
            moveY = 0;
            return true;
        }
        long now = Util.getMillis();
        boolean twice = clickedPart == 0 && now - clickedAt < 250;
        clickedPart = 0;
        clickedAt = now;
        if (twice && !hasShiftDown()) {
            find(null, 0);
            return true;
        }
        if (hasShiftDown()) {
            box = new double[] {x, y, x, y};
        } else {
            panning = true;
            if (sideOpen()) {
                pick(null, null, null);
            }
        }
        return true;
    }

    private void rightClick(double x, double y) {
        if (placing != null || !pasting.isEmpty() || wiring != null) {
            cancel();
            return;
        }
        Hole h = holeAt(x, y);
        Part p = partAt(x, y);
        if (h != null && !h.output() && circuit().into(h.node(), h.index()).isPresent()) {
            commit(circuit().cut(circuit().into(h.node(), h.index()).get()));
        } else if (p != null) {
            commit(circuit().without(Set.of(p.id())));
        } else if (wireAt(x, y) != null) {
            commit(circuit().cut(wireAt(x, y)));
        } else {
            find(null, 0);
            return;
        }
        sound(0.7F);
        rebuildWidgets();
    }

    private boolean cancel() {
        boolean any = placing != null || !pasting.isEmpty() || wiring != null || moving || box != null || sizing
                || finder != null;
        finder = null;
        sizing = false;
        placing = null;
        pasting = List.of();
        wiring = null;
        lifted = false;
        moving = false;
        box = null;
        return any;
    }

    /** Takes hold of a wire at a hole: a new one, or the one already on this input. */
    private void start(Hole h) {
        wiringMoved = false;
        Circuit.Wire on = h.output() ? null : circuit().into(h.node(), h.index()).orElse(null);
        if (on != null) {
            wiring = new Hole(on.from(), on.out(), true);
            wiringColor = on.color();
            lifted = true;
            commit(circuit().cut(on));
        } else {
            wiring = h;
            lifted = false;
            wiringColor = color(h);
        }
        sound(1.3F);
    }

    /** A new wire is as its terminal, or the first colour used least. */
    private int color(Hole h) {
        if (h.node() < 0) {
            int i = -1 - h.node();
            return (h.output() ? circuit().inputs() : circuit().outputs()).get(i).color();
        }
        if (h.output()) {
            for (Circuit.Wire w : circuit().wires()) {
                if (w.from() == h.node() && w.out() == h.index()) {
                    return w.color();
                }
            }
        }
        int[] used = new int[16];
        circuit().wires().forEach(w -> used[w.color()]++);
        int best = WireLook.ORDER[0];
        for (int c : WireLook.ORDER) {
            if (used[c] < used[best]) {
                best = c;
            }
        }
        return best;
    }

    private void finish(Hole h, double x, double y) {
        Hole from = wiring;
        if (h == null || h.equals(from) && !lifted) {
            wiring = null;
            if (h == null && !lifted && partAt(x, y) == null && terminalAt(x, y) == null) {
                find(from, 0);
            }
            lifted = false;
            return;
        }
        if (!h.equals(from) && fits(from, h)) {
            Hole out = from.output() ? from : h;
            Hole in = from.output() ? h : from;
            commit(taking(out, in).joined(out.node(), out.index(), in.node(), in.index(), wiringColor));
            sound(1.6F);
            rebuildWidgets();
        }
        wiring = null;
        lifted = false;
    }

    @Override
    public boolean mouseDragged(double mx, double my, int button, double dx, double dy) {
        if (super.mouseDragged(mx, my, button, dx, dy)) {
            return true;
        }
        if (panning) {
            camX = Mth.clamp(camX - dx / zoom, -PLATE * U, (boardW + PLATE) * U);
            camY = Mth.clamp(camY - dy / zoom, 0, boardH * U);
        } else if (moving || sizing) {
            moveX = (int) Math.round((bx(mx) - grabX) / U);
            moveY = (int) Math.round((by(my) - grabY) / U);
        } else if (box != null) {
            box[2] = bx(mx);
            box[3] = by(my);
        } else if (wiring != null) {
            wiringMoved = true;
        }
        return true;
    }

    @Override
    public boolean mouseReleased(double mx, double my, int button) {
        mouseX = mx;
        mouseY = my;
        boolean used = super.mouseReleased(mx, my, button);
        panning = false;
        if (moving || sizing) {
            Circuit.Frame frame = pickedFrame >= 0 ? heldFrame() : null;
            Circuit.Wire through = moving ? under(moved(), bx(mx), by(my)) : null;
            moving = false;
            sizing = false;
            if (moveX != 0 || moveY != 0) {
                List<Part> put = frame == null ? moved() : heldParts(frame);
                if (roomFor(put, picked)) {
                    Circuit c = frame == null ? circuit() : framed(pickedFrame, frame);
                    for (Part p : put) {
                        c = c.change(p.id(), q -> q.at(p.x(), p.y()));
                    }
                    commit(through == null ? c : c.inserted(put.get(0).id(), through).orElse(c));
                    sound(1);
                } else {
                    say(Component.translatable("tardis_rb.logic.no_room"));
                }
                moveX = 0;
                moveY = 0;
            }
            if (pickedFrame >= 0) {
                picked.clear();
            }
        }
        if (box != null) {
            double[] b = box;
            box = null;
            picked.clear();
            for (Part p : circuit().parts()) {
                if (p.x() * U < Math.max(b[0], b[2]) && (p.x() + BoardRoutes.PART_WIDTH) * U > Math.min(b[0], b[2])
                        && p.y() * U < Math.max(b[1], b[3]) && (p.y() + p.height()) * U > Math.min(b[1], b[3])) {
                    picked.add(p.id());
                }
            }
            pickedWire = null;
            pickedTerminal = null;
            pickedFrame = -1;
            selectionChanged();
        }
        if (wiring != null && wiringMoved && button == GLFW.GLFW_MOUSE_BUTTON_LEFT) {
            if (onBoard(mx, my)) {
                finish(holeAt(bx(mx), by(my)), bx(mx), by(my));
            } else {
                wiring = null;
                lifted = false;
            }
        }
        // a part dragged out of the tray is put down where it is let go
        if (placing != null && onBoard(mx, my) && dragged) {
            drop(bx(mx), by(my));
        }
        dragged = false;
        return used;
    }

    private boolean dragged;

    @Override
    public boolean mouseScrolled(double mx, double my, double sx, double sy) {
        if (finder != null) {
            finder.move(-(int) Math.signum(sy));
            return true;
        }
        if (mx < TRAY) {
            trayScroll = Mth.clamp(trayScroll - (int) (sy * 18), 0, Math.max(0, trayLength() - (height - listTop())));
        } else if (mx >= right()) {
            sideScroll = Mth.clamp(sideScroll - (int) (sy * 18), 0, Math.max(0, sideLength - (height - TOP - 12)));
            rebuildWidgets();
        } else {
            double x = bx(mx);
            double y = by(my);
            zoom = Mth.clamp(zoom * Math.pow(1.15, sy), 0.25, 3);
            camX += x - bx(mx);
            camY += y - by(my);
        }
        return true;
    }

    @Override
    public boolean charTyped(char c, int mods) {
        if (typed) {
            typed = false; // the letter that opened the box is not for the box
            return true;
        }
        return finder != null ? finder.box.charTyped(c, mods) : super.charTyped(c, mods);
    }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        if (finder != null && key != GLFW.GLFW_KEY_ESCAPE) {
            return finder.key(key, scan, mods);
        }
        if (key == GLFW.GLFW_KEY_ESCAPE && cancel()) {
            return true;
        }
        if (key == GLFW.GLFW_KEY_ESCAPE && here != null) {
            leave();
            return true;
        }
        if (getFocused() instanceof EditBox e && e.isFocused()) {
            if (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER) {
                setFocused(null);
                return true;
            }
            return super.keyPressed(key, scan, mods);
        }
        if (hasControlDown()) {
            switch (key) {
                case GLFW.GLFW_KEY_S -> {
                    Part one = picked.size() == 1 ? circuit().part(picked.iterator().next()).orElse(null) : null;
                    if (one != null && one.type().custom() != null) {
                        saveNode(one.kind());
                    } else {
                        pack();
                    }
                    return true;
                }
                case GLFW.GLFW_KEY_Z -> {
                    if (hasShiftDown()) {
                        step(redo, undo);
                    } else {
                        step(undo, redo);
                    }
                    return true;
                }
                case GLFW.GLFW_KEY_Y -> {
                    step(redo, undo);
                    return true;
                }
                case GLFW.GLFW_KEY_C -> {
                    copy();
                    return true;
                }
                case GLFW.GLFW_KEY_X -> {
                    copy();
                    removePicked();
                    return true;
                }
                case GLFW.GLFW_KEY_V -> {
                    placing = null;
                    pasting = clip.parts();
                    return true;
                }
                case GLFW.GLFW_KEY_D -> {
                    duplicate();
                    return true;
                }
                case GLFW.GLFW_KEY_A -> {
                    pickAll();
                    return true;
                }
                default -> { }
            }
        }
        if (key == GLFW.GLFW_KEY_DELETE || key == GLFW.GLFW_KEY_BACKSPACE) {
            if (hasShiftDown() && !picked.isEmpty()) {
                bypassPicked();
            } else {
                removePicked();
            }
            return true;
        }
        int ax = key == GLFW.GLFW_KEY_LEFT ? -1 : key == GLFW.GLFW_KEY_RIGHT ? 1 : 0;
        int ay = key == GLFW.GLFW_KEY_UP ? -1 : key == GLFW.GLFW_KEY_DOWN ? 1 : 0;
        if ((ax != 0 || ay != 0) && !picked.isEmpty() && !moving) {
            nudge(ax, ay);
            return true;
        }
        if (key == GLFW.GLFW_KEY_SPACE && !moving && wiring == null) {
            find(null, 0);
            typed = true;
            return true;
        }
        if (key == GLFW.GLFW_KEY_C && !hasControlDown() && !picked.isEmpty()) {
            frame();
            typed = true;
            return true;
        }
        if (key == GLFW.GLFW_KEY_S && !hasControlDown() && picked.size() == 1) {
            find(null, picked.iterator().next());
            typed = true;
            return true;
        }
        if (key == GLFW.GLFW_KEY_HOME) {
            fit(true);
            return true;
        }
        if (minecraft.options.keyInventory.isActiveAndMatches(InputConstants.getKey(key, scan))) {
            onClose();
            return true;
        }
        return super.keyPressed(key, scan, mods);
    }

    void pickAll() {
        picked.clear();
        circuit().parts().forEach(p -> picked.add(p.id()));
        pickedWire = null;
        pickedTerminal = null;
        pickedFrame = -1;
        selectionChanged();
    }

    private boolean typed;

    private void nudge(int dx, int dy) {
        moveX = dx;
        moveY = dy;
        List<Part> put = moved();
        moveX = 0;
        moveY = 0;
        if (roomFor(put, picked)) {
            Circuit c = circuit();
            for (Part p : put) {
                c = c.change(p.id(), q -> q.at(p.x(), p.y()));
            }
            commit(c);
        }
    }

    private void removePicked() {
        if (pickedFrame >= 0) {
            commit(framed(pickedFrame, null));
        } else if (pickedWire != null) {
            commit(circuit().cut(pickedWire));
        } else if (!picked.isEmpty()) {
            commit(circuit().without(Set.copyOf(picked)));
        } else {
            return;
        }
        sound(0.7F);
        rebuildWidgets();
    }

    private void copy() {
        if (pickedFrame >= 0) {
            clip = circuit().group(pickedFrame);
            say(Component.translatable("tardis_rb.logic.copied", clip.parts().size()));
        } else if (!picked.isEmpty()) {
            clip = new Circuit(circuit().parts().stream().filter(p -> picked.contains(p.id())).toList(), circuit().wires()
                    .stream().filter(w -> picked.contains(w.from()) && picked.contains(w.to())).toList(), List.of(),
                    List.of(), List.of(), circuit().customs()).pruned();
            say(Component.translatable("tardis_rb.logic.copied", clip.parts().size()));
        }
    }

    private void duplicate() {
        if (!picked.isEmpty() || pickedFrame >= 0) {
            copy();
            pasting = clip.parts();
        }
    }

    // ------------------------------------------------------------------ placing

    private List<Part> moved() {
        return circuit().parts().stream().filter(p -> picked.contains(p.id()))
                .map(p -> p.at(p.x() + moveX, p.y() + moveY)).toList();
    }

    /** The parts in a frame that was moved, moved as far as the frame itself could go. */
    private List<Part> heldParts(Circuit.Frame to) {
        Circuit.Frame was = circuit().frames().get(pickedFrame);
        return circuit().parts().stream().filter(p -> picked.contains(p.id()))
                .map(p -> p.at(p.x() + to.x() - was.x(), p.y() + to.y() - was.y())).toList();
    }

    private List<Part> held() {
        return pickedFrame >= 0 ? heldParts(heldFrame()) : moved();
    }

    /** The wire that a single loose part held here would go into the middle of. Alt keeps it out. */
    private Circuit.Wire under(List<Part> held, double x, double y) {
        if (held.size() != 1 || hasAltDown()) {
            return null;
        }
        Part p = held.get(0);
        if (circuit().wires().stream().anyMatch(w -> w.from() == p.id() || w.to() == p.id())) {
            return null;
        }
        Circuit.Wire w = wireAt(x, y);
        return w != null && circuit().knowing(p.type()).with(p).inserted(p.id(), w).isPresent() ? w : null;
    }

    /** Whether these parts lie on the board, clear of its edges and of every other part. */
    private boolean roomFor(List<Part> put, Set<Integer> ignore) {
        for (Part p : put) {
            if (p.x() < 1 || p.y() < 0 || p.x() + BoardRoutes.PART_WIDTH > boardW - 1
                    || p.y() + p.height() > boardH) {
                return false;
            }
            for (Part q : circuit().parts()) {
                if (!ignore.contains(q.id()) && p.overlaps(q)) {
                    return false;
                }
            }
        }
        return true;
    }

    /** What is being put down, where the mouse is. */
    private List<Part> ghosts(double x, double y) {
        if (placing != null) {
            Part p = Part.fresh(circuit().nextId(), placing, 0, 0);
            p = p.at((int) Math.floor(x / U - BoardRoutes.PART_WIDTH / 2.0 + 0.5), (int) Math.floor(y / U));
            // over a wire, its first socket lines up with it
            Part up = p.at(p.x(), p.y() - 1);
            return List.of(under(List.of(p), x, y) != null && roomFor(List.of(up), Set.of()) ? up : p);
        }
        if (pasting.isEmpty()) {
            return List.of();
        }
        Circuit.Frame f = clip.frames().isEmpty() ? null : clip.frames().get(0);
        int x0 = f == null ? pasting.stream().mapToInt(Part::x).min().orElse(0) : f.x();
        int y0 = f == null ? pasting.stream().mapToInt(Part::y).min().orElse(0) : f.y();
        int dx = (int) Math.floor(x / U) - x0 - BoardRoutes.PART_WIDTH / 2;
        int dy = (int) Math.floor(y / U) - y0;
        return pasting.stream().map(p -> p.at(p.x() + dx, p.y() + dy)).toList();
    }

    /** The frame of the group in hand, where its parts would go. */
    private Circuit.Frame ghostFrame(List<Part> put) {
        if (placing != null || clip.frames().isEmpty() || put.isEmpty()) {
            return null;
        }
        Circuit.Frame f = clip.frames().get(0);
        return f.at(f.x() + put.get(0).x() - pasting.get(0).x(), f.y() + put.get(0).y() - pasting.get(0).y());
    }

    private void drop(double x, double y) {
        List<Part> put = ghosts(x, y);
        if (!roomFor(put, Set.of())) {
            say(Component.translatable("tardis_rb.logic.no_room"));
            sound(0.5F);
            return;
        }
        List<Integer> ids = new ArrayList<>();
        Circuit next = placing != null ? circuit().knowing(placing).with(put.get(0))
                : circuit().pasted(new Circuit(put, clip.wires(), List.of(), List.of(), List.of(), clip.customs()), 0, 0, ids);
        if (placing != null) {
            ids.add(put.get(0).id());
            Circuit.Wire through = under(put, x, y);
            if (through != null) {
                next = next.inserted(put.get(0).id(), through).orElse(next);
            }
        }
        Circuit.Frame frame = ghostFrame(put);
        if (frame != null && next.frames().size() < Circuit.FRAMES) {
            List<Circuit.Frame> l = new ArrayList<>(next.frames());
            l.add(frame);
            next = next.framed(l);
        }
        if (!commit(next)) {
            cancel();
            return;
        }
        sound(1);
        if (!hasShiftDown()) {
            cancel();
        }
        picked.clear();
        picked.addAll(ids);
        pickedWire = null;
        pickedTerminal = null;
        pickedFrame = -1;
        sideScroll = 0;
        selectionChanged();
    }

    // ------------------------------------------------------------------ choosing a node at the mouse

    /** Opens the list at the mouse: every node, those a wire from {@code from} fits, or what a part can be swapped for. */
    private void find(Hole from, int swap) {
        finder = new Finder(from, swap);
        setFocused(null);
    }

    private static boolean matches(PartType t, String search) {
        return t.title().getString().toLowerCase(Locale.ROOT).contains(search)
                || t.description().getString().toLowerCase(Locale.ROOT).contains(search);
    }

    /** The list of nodes that opens at the mouse. Type to search, Enter or a click takes one. */
    private final class Finder {
        private static final int W = 132;
        private static final int ROW = 13;
        private static final int ROWS = 9;
        private static final int TEXT = 34;

        final Hole from;
        final int swap;
        /** Where on the board it was opened. */
        final double x;
        final double y;
        final int left;
        final int top;
        final EditBox box;
        final List<PartType> all;
        List<PartType> list;
        int at;
        int scroll;

        Finder(Hole from, int swap) {
            this.from = from;
            this.swap = swap;
            x = bx(mouseX);
            y = by(mouseY);
            left = (int) Mth.clamp(mouseX + 2, TRAY + 2, Math.max(TRAY + 2, LogicScreen.this.width - W - 4));
            top = (int) Mth.clamp(mouseY - 8, TOP + 2, Math.max(TOP + 2, LogicScreen.this.height - tall() - 4));
            box = new EditBox(font, left + 4, top + 4, W - 8, 14, Component.translatable("tardis_rb.logic.search"));
            box.setFocused(true);
            box.setResponder(t -> filter());
            Part old = circuit().part(swap).orElse(null);
            all = nodes().stream().filter(t -> old != null
                    ? !t.id().equals(old.kind()) && circuit().knowing(t).swapped(swap, t).wires().size() == circuit().wires().size()
                    : from == null || socket(t) >= 0)
                    .sorted(Comparator.comparing(t -> old != null && t.group() == old.type().group() ? -1
                            : t.group().ordinal())).toList();
            filter();
        }

        private static int tall() {
            return 22 + ROWS * ROW + TEXT;
        }

        /** The socket the wire in hand would go to on a fresh part of this type, or -1. */
        private int socket(PartType t) {
            int id = circuit().nextId();
            return circuit().knowing(t).with(Part.fresh(id, t, 1, 0)).free(id, from.node(), from.index(), from.output());
        }

        private void filter() {
            String s = box.getValue().trim().toLowerCase(Locale.ROOT);
            // names first, then descriptions
            list = all.stream().filter(t -> matches(t, s)).sorted(Comparator.comparingInt(t -> {
                String n = t.title().getString().toLowerCase(Locale.ROOT);
                return n.startsWith(s) ? 0 : n.contains(s) ? 1 : 2;
            })).toList();
            at = 0;
            scroll = 0;
        }

        void move(int by) {
            at = Mth.clamp(at + by, 0, Math.max(0, list.size() - 1));
            scroll = Mth.clamp(scroll, at - ROWS + 1, at);
        }

        boolean key(int key, int scan, int mods) {
            switch (key) {
                case GLFW.GLFW_KEY_DOWN, GLFW.GLFW_KEY_TAB -> move(1);
                case GLFW.GLFW_KEY_UP -> move(-1);
                case GLFW.GLFW_KEY_ENTER, GLFW.GLFW_KEY_KP_ENTER -> take();
                default -> box.keyPressed(key, scan, mods);
            }
            return true;
        }

        private int row(double mx, double my) {
            int i = (int) Math.floor((my - top - 21) / ROW);
            return mx >= left && mx < left + W && i >= 0 && i < ROWS && scroll + i < list.size() ? scroll + i : -1;
        }

        boolean click(double mx, double my) {
            if (mx < left || mx >= left + W || my < top || my >= top + tall()) {
                cancel();
                return true;
            }
            int i = row(mx, my);
            if (i >= 0) {
                at = i;
                take();
            }
            return true;
        }

        void take() {
            if (list.isEmpty()) {
                return;
            }
            PartType t = list.get(at);
            finder = null;
            if (swap > 0) {
                commit(circuit().knowing(t).swapped(swap, t));
                sound(1.3F);
                rebuildWidgets();
                return;
            }
            int id = circuit().nextId();
            int hx = (int) Math.floor(x / U);
            int hy = (int) Math.floor(y / U);
            int socket = from == null ? -1 : socket(t);
            Part p = Part.fresh(id, t, from == null ? hx - BoardRoutes.PART_WIDTH / 2
                    : from.output() ? hx : hx - BoardRoutes.PART_WIDTH + 1, hy - socket - BoardRoutes.FACE);
            Part put = circuit().nearest(p, boardW, boardH).orElse(null);
            if (put == null) {
                say(Component.translatable("tardis_rb.logic.no_room"));
                sound(0.5F);
                return;
            }
            Circuit c = circuit().knowing(t).with(put);
            if (from != null) {
                int color = color(from);
                c = from.output() ? c.joined(from.node(), from.index(), id, socket, color)
                        : c.joined(id, socket, from.node(), from.index(), color);
            }
            if (commit(c)) {
                sound(1);
                pick(id, null, null);
            }
        }

        void render(GuiGraphics g, int mx, int my, float partial) {
            g.pose().pushPose();
            g.pose().translate(0, 0, 300);
            g.fill(left + 3, top + 3, left + W + 3, top + tall() + 3, 0x70000000);
            g.fill(left - 1, top - 1, left + W + 1, top + tall() + 1, BRASS);
            g.fill(left, top, left + W, top + tall(), PANEL);
            box.render(g, mx, my, partial);
            if (box.getValue().isEmpty()) {
                g.drawString(font, Component.translatable(swap > 0 ? "tardis_rb.logic.swap_for" : "tardis_rb.logic.search"),
                        left + 15, top + 7, 0xFF6E675E, false);
            }
            int over = row(mx, my);
            int free = limits.gates() - root().cost();
            for (int i = 0; i < Math.min(ROWS, list.size() - scroll); i++) {
                PartType t = list.get(scroll + i);
                int ry = top + 21 + i * ROW;
                boolean on = scroll + i == at;
                g.fill(left + 4, ry, left + W - 6, ry + ROW - 1, on ? EDGE : scroll + i == over ? HEAD : BODY);
                g.fill(left + 4, ry, left + 6, ry + ROW - 1, WireLook.tint(t));
                g.drawString(font, t.title(), left + 10, ry + 2, t.cost() <= free || swap > 0
                        ? INK : 0xFF6E675E, false);
                if (t.custom() == null) {
                    String does = does(t).getString();
                    float room = W - 24 - font.width(t.title());
                    float size = Math.min(0.75F, room / Math.max(1, font.width(does)));
                    if (size >= 0.55F) {
                        small(g, Component.literal(does), left + W - 9 - font.width(does) * size, ry + 6 - 4 * size, size,
                                on ? INK : DIM);
                    }
                }
            }
            if (list.size() > ROWS) {
                int h = ROWS * ROW;
                int bar = Math.max(8, h * ROWS / list.size());
                int by = top + 21 + (h - bar) * scroll / (list.size() - ROWS);
                g.fill(left + W - 4, by, left + W - 2, by + bar, BRASS);
            }
            Component text = list.isEmpty() ? Component.translatable("tardis_rb.logic.none_found")
                    : list.get(over >= 0 ? over : at).description();
            List<FormattedCharSequence> lines = font.split(text, (int) ((W - 10) / 0.8F));
            for (int i = 0; i < Math.min(4, lines.size()); i++) {
                g.pose().pushPose();
                g.pose().translate(left + 5, top + 23 + ROWS * ROW + i * 8, 0);
                g.pose().scale(0.8F, 0.8F, 1);
                g.drawString(font, lines.get(i), 0, 0, DIM, false);
                g.pose().popPose();
            }
            g.pose().popPose();
        }
    }

    // ------------------------------------------------------------------ the tray

    private List<PartType> tray() {
        String s = search.trim().toLowerCase(Locale.ROOT);
        return nodes().stream().filter(t -> s.isEmpty() ? t.group() == drawer
                        : matches(t, s))
                .sorted(Comparator.comparing(t -> t.group())).toList();
    }

    private int listTop() {
        return TOP + 26 + (search.isBlank() ? (PartType.Group.values().length + 1) / 2 * 15 + 3 : 0);
    }

    private int trayLength() {
        return tray().size() * 16 + 6;
    }

    private boolean trayClick(double mx, double my) {
        cancel();
        if (search.isBlank() && my >= TOP + 24 && my < listTop() - 3) {
            int n = PartType.Group.values().length;
            int i = Math.min(n - 1, ((int) my - TOP - 24) / 15 * 2 + (mx < TRAY / 2.0 ? 0 : 1));
            if (i >= 0) {
                drawer = PartType.Group.values()[i];
                trayScroll = 0;
                sound(1.2F);
            }
            return true;
        }
        PartType t = trayAt(mx, my);
        if (t != null) {
            placing = t;
            dragged = false;
            sound(1.2F);
        }
        return true;
    }

    private PartType trayAt(double mx, double my) {
        int i = (int) Math.floor((my - listTop() + trayScroll) / 16);
        List<PartType> l = tray();
        return mx < TRAY && my >= listTop() && i >= 0 && i < l.size() ? l.get(i) : null;
    }

    private void renderTray(GuiGraphics g, int mx, int my) {
        g.fill(0, TOP, TRAY, height, PANEL);
        g.fill(TRAY - 1, TOP, TRAY, height, EDGE);
        if (search.isBlank()) {
            PartType.Group[] all = PartType.Group.values();
            for (int i = 0; i < all.length; i++) {
                int x = 4 + i % 2 * 48;
                int y = TOP + 24 + i / 2 * 15;
                boolean on = all[i] == drawer;
                int w = i % 2 == 0 && i == all.length - 1 ? 95 : 47;
                boolean over = mx >= x && mx < x + w && my >= y && my < y + 14;
                g.fill(x, y, x + w, y + 14, on ? EDGE : over ? HEAD : BODY);
                Component t = Component.translatable("logic.group." + all[i].name().toLowerCase(Locale.ROOT));
                small(g, t, x + w / 2F - font.width(t) * 0.42F, y + 4, 0.84F, on ? 0xFFFFFFFF : INK);
            }
        }
        int top = listTop();
        g.enableScissor(0, top, TRAY - 1, height);
        PartType over = trayAt(mx, my);
        int y = top - trayScroll;
        int left = limits.gates() - root().cost();
        List<PartType> list = tray();
        if (list.isEmpty() && search.isBlank()) {
            for (FormattedCharSequence line : font.split(Component.translatable("tardis_rb.logic.nodes.none"), (int) ((TRAY
                    - 12) / 0.84F))) {
                g.pose().pushPose();
                g.pose().translate(6, y + 2, 0);
                g.pose().scale(0.84F, 0.84F, 1);
                g.drawString(font, line, 0, 0, DIM, false);
                g.pose().popPose();
                y += 9;
            }
        }
        for (PartType t : list) {
            boolean can = t.cost() <= left;
            g.fill(4, y, TRAY - 5, y + 15, t == placing ? EDGE : t == over ? HEAD : BODY);
            g.fill(4, y, 6, y + 15, WireLook.tint(t));
            int cost = t.cost();
            g.drawString(font, font.plainSubstrByWidth(t.title().getString(), TRAY - 20 - (cost != 1 ? font.width(
                    String.valueOf(cost)) + 3 : 0)), 10, y + 4, can ? INK : 0xFF6E675E, false);
            if (cost != 1) {
                String c = String.valueOf(cost);
                g.drawString(font, c, TRAY - 9 - font.width(c), y + 4, DIM, false);
            }
            y += 16;
        }
        g.disableScissor();
    }

    // ------------------------------------------------------------------ drawing

    @Override
    public void renderBackground(GuiGraphics g, int mx, int my, float t) {
        g.fill(0, 0, width, height, BACK);
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float partial) {
        mouseX = mx;
        mouseY = my;
        if (refreshLater && !(getFocused() instanceof EditBox)) {
            refreshLater = false;
            rebuildWidgets();
        }
        if (placing != null && mx >= TRAY && GLFW.glfwGetMouseButton(minecraft.getWindow().getWindow(),
                GLFW.GLFW_MOUSE_BUTTON_LEFT) == GLFW.GLFW_PRESS) {
            dragged = true;
        }
        renderBackground(g, mx, my, partial);
        g.enableScissor(left(), TOP, right(), height);
        g.pose().pushPose();
        g.pose().translate(midX(), midY(), 0);
        g.pose().scale((float) zoom, (float) zoom, 1);
        g.pose().translate(-camX, -camY, 0);
        renderBoard(g, bx(mx), by(my), onBoard(mx, my));
        g.pose().popPose();
        g.disableScissor();
        renderTray(g, mx, my);
        renderSide(g);
        renderTop(g);
        for (var w : renderables) {
            w.render(g, mx, my, partial);
        }
        if (finder != null) {
            finder.render(g, mx, my, partial);
        } else {
            renderTips(g, mx, my);
        }
    }

    private void renderTop(GuiGraphics g) {
        g.fill(0, 0, width, TOP, PANEL);
        g.fill(0, TOP - 1, width, TOP, EDGE);
        g.drawString(font, title, 6, 8, BRASS, false);
        int x = 12 + font.width(title);
        int cost = root().cost();
        Component gates = Component.translatable("tardis_rb.logic.gates", cost, limits.gates());
        g.drawString(font, gates, x, 8, cost >= limits.gates() ? AMBER : INK, false);
        if (here != null) {
            // where this board is: the panel, then each node on the way in
            StringBuilder way = new StringBuilder(title.getString());
            Circuit c = root();
            for (int id : open) {
                PartType t = c.part(id).orElseThrow().type();
                way.append(" > ").append(t.title().getString());
                c = t.custom().inside();
            }
            int bx = left() + 4 + font.width(Component.translatable("tardis_rb.logic.up")) + 16;
            String shown = font.plainSubstrByWidth(way.toString(), Math.max(20, right() - bx - 10));
            g.fill(bx, TOP + 4, bx + font.width(shown) + 8, TOP + 20, 0xE0201C24);
            g.fill(bx, TOP + 4, bx + 2, TOP + 20, WireLook.rgb(here.color()));
            g.drawString(font, shown, bx + 5, TOP + 8, INK, false);
        }
        if (noteTicks > 0) {
            int w = font.width(note);
            int nx = (left() + right() - w) / 2;
            g.fill(nx - 6, height - 20, nx + w + 6, height - 5, 0xE0201C24);
            g.drawString(font, note, nx, height - 16, AMBER, false);
        } else if (circuit().parts().isEmpty() && placing == null) {
            Component c = Component.translatable("tardis_rb.logic.start");
            g.drawCenteredString(font, c, (left() + right()) / 2, height - 14, INK);
        }
    }

    private void renderSide(GuiGraphics g) {
        if (!sideOpen() || rows == null) {
            return;
        }
        g.fill(width - SIDE, TOP, width, height, PANEL);
        g.fill(width - SIDE, TOP, width - SIDE + 1, height, EDGE);
        for (Object[] t : rows.texts) {
            g.drawString(font, (FormattedCharSequence) t[0], (int) t[1], (int) t[2], (int) t[3], false);
        }
        if (picked.size() == 1 && remembered.length > 0) {
            Part p = circuit().part(picked.iterator().next()).orElse(null);
            if (p != null && p.type().remembers()) {
                Signal k = circuit().kindOut(p.id(), 0);
                for (int i = 0; i < Math.min(remembered.length, 64); i++) {
                    int y = memoryAt + i * 10;
                    if (y >= TOP + 2 && y < height - 10) {
                        boolean none = Signal.none(remembered[i]);
                        String s = none ? "-" : k.show(remembered[i]);
                        g.drawString(font, String.valueOf(i + 1), rows.x + 2, y, DIM, false);
                        g.drawString(font, s, rows.x + 24, y, none ? DIM : INK, false);
                    }
                }
            }
        }
        int seenHeight = height - TOP;
        if (sideLength > seenHeight) {
            int h = Math.max(12, seenHeight * seenHeight / sideLength);
            int y = TOP + (seenHeight - h) * sideScroll / Math.max(1, sideLength - seenHeight + 12);
            g.fill(width - 3, y, width - 1, y + h, BRASS);
        }
    }

    private void small(GuiGraphics g, Component t, float x, float y, float s, int color) {
        g.pose().pushPose();
        g.pose().translate(x, y, 0);
        g.pose().scale(s, s, 1);
        g.drawString(font, t, 0, 0, color, false);
        g.pose().popPose();
    }

    /** Text cut to fit {@code w} units at size {@code s}. */
    private void fitted(GuiGraphics g, String t, float x, float y, float s, float w, int color, boolean alignRight) {
        String c = font.plainSubstrByWidth(t, (int) (w / s));
        float at = alignRight ? x - font.width(c) * s : x;
        small(g, Component.literal(c), at, y, s, color);
    }

    private void renderBoard(GuiGraphics g, double x, double y, boolean over) {
        int w = boardW * U;
        int h = boardH * U;
        // the frame, its lip and the board with its holes
        g.fill(-6, -6, w + 6, h + 6, 0xFF3B2715);
        g.fill(-5, -5, w + 5, h + 5, EDGE);
        g.fill(-5, -5, w + 5, -4, BRASS);
        g.fill(-5, -5, -4, h + 5, BRASS);
        g.blit(HOLES, 0, 0, 0, 0, w, h, U, U);
        g.fill(0, 0, w, 2, 0x40000000);
        g.fill(0, 0, 2, h, 0x40000000);

        for (int i = 0; i < circuit().frames().size(); i++) {
            renderFrame(g, i == pickedFrame ? heldFrame() : circuit().frames().get(i), i == pickedFrame);
        }
        over &= finder == null;
        Hole hover = over ? holeAt(x, y) : null;
        Part on = over && wiring == null && hover == null && !moving ? partAt(x, y) : null;
        Circuit.Wire through = !over ? null : moving && pickedFrame < 0 ? under(moved(), x, y)
                : placing != null ? under(ghosts(x, y), x, y) : null;
        Circuit.Wire under = over && hover == null && wiring == null && partAt(x, y) == null ? wireAt(x, y) : null;
        for (int i = 0; i < circuit().inputs().size(); i++) {
            renderTerminal(g, circuit().inputs().get(i), new Hole(-1 - i, 0, true), i);
        }
        for (int i = 0; i < circuit().outputs().size(); i++) {
            renderTerminal(g, circuit().outputs().get(i), new Hole(-1 - i, 0, false), i);
        }
        renderWires(g, through, under, on, hover);
        for (int i = 0; i < circuit().frames().size(); i++) {
            renderTitle(g, i == pickedFrame ? heldFrame() : circuit().frames().get(i));
        }
        g.pose().translate(0, 0, 5);
        for (Part p : circuit().parts()) {
            if (!(moving && picked.contains(p.id()))) {
                renderPart(g, p, false, picked.contains(p.id()), hover);
            }
        }
        g.pose().translate(0, 0, 5);
        if (moving) {
            boolean ok = roomFor(held(), picked);
            for (Part p : held()) {
                renderPart(g, p, !ok, true, null);
            }
        }
        if (over) {
            List<Part> put = ghosts(x, y);
            boolean ok = roomFor(put, Set.of());
            Circuit.Frame frame = ghostFrame(put);
            if (frame != null) {
                renderFrame(g, frame, true);
                renderTitle(g, frame);
            }
            for (Part p : put) {
                renderPart(g, p, !ok, false, null);
            }
        }
        if (wiring != null) {
            renderHeld(g, x, y, hover);
        } else if (finder != null && finder.from != null) {
            heldLine(g, finder.from, new double[] {finder.x, finder.y}, color(finder.from));
        }
        if (box != null) {
            int x0 = (int) Math.min(box[0], box[2]);
            int x1 = (int) Math.max(box[0], box[2]);
            int y0 = (int) Math.min(box[1], box[3]);
            int y1 = (int) Math.max(box[1], box[3]);
            g.fill(x0, y0, x1, y1, 0x306FB4FF);
            g.renderOutline(x0, y0, x1 - x0, y1 - y0, 0xFF6FB4FF);
        }
    }

    /** The wire in the hand: from its hole to the mouse, with every hole it fits lit up. */
    private void renderHeld(GuiGraphics g, double x, double y, Hole hover) {
        for (Hole h : holes()) {
            if (fits(wiring, h)) {
                double[] p = at(h);
                int px = (int) p[0];
                int py = (int) p[1];
                g.renderOutline(px - 4, py - 4, 8, 8, h.equals(hover) ? 0xFFFFFFFF : GOOD);
            }
        }
        heldLine(g, wiring, hover != null && !hover.equals(wiring) ? at(hover) : new double[] {x, y}, wiringColor);
    }

    private void heldLine(GuiGraphics g, Hole from, double[] b, int color) {
        double[] a = at(from);
        int mid = (int) ((a[0] + b[0]) / 2);
        List<double[]> line = List.of(a, new double[] {mid, a[1]}, new double[] {mid, b[1]}, b);
        for (int i = 0; i < 3; i++) {
            WireLook.flat(g, line.get(i), line.get(i + 1), color, kind(from), Signal.NONE, i, true);
        }
    }

    private void renderFrame(GuiGraphics g, Circuit.Frame f, boolean on) {
        int c = WireLook.rgb(f.color()) & 0xFFFFFF;
        int x0 = f.x() * U;
        int y0 = f.y() * U;
        int x1 = x0 + f.w() * U;
        int y1 = y0 + f.h() * U;
        g.fill(x0, y0, x1, y1, 0x2C000000 | c);
        g.fill(x0, y0, x1, y0 + U, 0x90000000 | c);
        g.renderOutline(x0, y0, x1 - x0, y1 - y0, on ? 0xFFFFFFFF : 0xFF000000 | c);
        for (int i = 2; i <= 6; i += 2) {
            g.fill(x1 - i - 1, y1 - 3, x1 - i, y1 - 2, 0xFF000000 | c);
            g.fill(x1 - 3, y1 - i - 1, x1 - 2, y1 - i, 0xFF000000 | c);
        }
    }

    /** A frame's title on a plate of its own, over the wires that cross it. */
    private void renderTitle(GuiGraphics g, Circuit.Frame f) {
        int c = WireLook.rgb(f.color());
        String title = f.title().isEmpty() ? Component.translatable("tardis_rb.logic.a_frame").getString() : f.title();
        int x = f.x() * U;
        int y = f.y() * U;
        int room = f.w() * U - 8;
        int w = (int) Math.min(room, font.width(title) * 0.75F);
        g.fill(x + 1, y + 1, x + w + 7, y + U, c);
        boolean pale = (c >> 16 & 255) * 3 + (c >> 8 & 255) * 6 + (c & 255) > 1300;
        fitted(g, title, x + 4, y + 2, 0.75F, room, pale ? 0xFF1C161E : 0xFFFFFFFF, false);
    }

    /** The wires: first all that go across, then those that go down over them, so a crossing never looks like a join. */
    private void renderWires(GuiGraphics g, Circuit.Wire through, Circuit.Wire under, Part on, Hole hover) {
        List<Circuit.Wire> order = new ArrayList<>(circuit().wires());
        order.sort(Comparator.comparingInt(c -> c.equals(pickedWire) ? 2 : c.equals(under) ? 1 : 0));
        Map<Circuit.Wire, List<double[]>> lines = new java.util.HashMap<>();
        for (Circuit.Wire c : order) {
            List<double[]> line = line(routes.getOrDefault(c, List.of()));
            lines.put(c, line);
            boolean of = on != null && (c.from() == on.id() || c.to() == on.id()) || hover != null && wiring == null
                    && (hover.output() ? c.from() == hover.node() && c.out() == hover.index()
                            : c.to() == hover.node() && c.in() == hover.index());
            int glow = c.equals(through) ? GOOD : c.equals(pickedWire) ? 0xFFFFFFFF : c.equals(under) ? 0x90FFFFFF
                    : of ? 0x60FFFFFF : 0;
            for (int i = 0; glow != 0 && i + 1 < line.size(); i++) {
                WireLook.glow(g, line.get(i), line.get(i + 1), glow);
            }
        }
        for (int down = 0; down < 2; down++) {
            for (Circuit.Wire c : order) {
                stretches(g, c, lines.get(c), down == 1, true);
            }
            if (down == 1) {
                for (BoardRoutes.Spot s : marks.hops()) {
                    WireLook.sleeve(g, (s.x() + 0.5) * U, (s.y() + 0.5) * U);
                }
            }
            for (Circuit.Wire c : order) {
                stretches(g, c, lines.get(c), down == 1, false);
            }
        }
        for (BoardRoutes.Spot s : marks.knots()) {
            WireLook.knot(g, (s.x() + 0.5) * U, (s.y() + 0.5) * U, s.wire().color());
        }
    }

    /** A wire's corners on the board, from the plug at its output to the plug at its input. */
    private static List<double[]> line(List<int[]> path) {
        List<double[]> pts = new ArrayList<>();
        if (path.isEmpty()) {
            return pts;
        }
        int[] s = path.get(0);
        int[] e = path.get(path.size() - 1);
        pts.add(new double[] {s[0] * U + 2, (s[1] + 0.5) * U});
        for (int i = 1; i + 1 < path.size(); i++) {
            pts.add(new double[] {(path.get(i)[0] + 0.5) * U, (path.get(i)[1] + 0.5) * U});
        }
        if (path.size() > 1 && s[1] != path.get(1)[1]) {
            pts.add(1, new double[] {(s[0] + 0.5) * U, (s[1] + 0.5) * U});
        }
        if (path.size() > 1 && e[1] != path.get(path.size() - 2)[1]) {
            pts.add(new double[] {(e[0] + 0.5) * U, (e[1] + 0.5) * U});
        }
        pts.add(new double[] {(e[0] + 1) * U - 2, (e[1] + 0.5) * U});
        return pts;
    }

    private void stretches(GuiGraphics g, Circuit.Wire c, List<double[]> line, boolean down, boolean shadow) {
        boolean faint = moving && (moveX != 0 || moveY != 0) && (picked.contains(c.from()) || picked.contains(c.to()));
        for (int i = 0; i + 1 < line.size(); i++) {
            double[] a = line.get(i);
            double[] b = line.get(i + 1);
            if (a[1] != b[1] != down) {
                continue;
            }
            if (shadow) {
                WireLook.shadow(g, a, b);
            } else {
                WireLook.flat(g, a, b, c.color(), circuit().kindOut(c.from(), c.out()),
                        board.value(path, c.from(), c.out()), 0, faint);
            }
        }
    }

    private Delays delays() {
        if (delays == null || delays.of() != circuit()) {
            delays = new Delays(circuit());
        }
        return delays;
    }

    /** How long a change takes to get here, in words, and a warning when parts of it come at different times. */
    private List<Component> timing(Hole h) {
        Delays.Span s = h.output() ? h.node() < 0 ? null : delays().at(h.node(), h.index()) : h.node() < 0
                ? delays().output(-1 - h.node()) : null;
        if (s == null) {
            return List.of();
        }
        List<Component> out = new ArrayList<>();
        out.add(Component.translatable("tardis_rb.logic.delay", s.last(), exact(s.last() / 20.0))
                .withStyle(ChatFormatting.GRAY));
        if (s.loop()) {
            out.add(Component.translatable("tardis_rb.logic.delay.loop").withStyle(ChatFormatting.GOLD));
        } else if (!s.even()) {
            out.add(Component.translatable("tardis_rb.logic.delay.uneven", s.first()).withStyle(ChatFormatting.GOLD));
        }
        return out;
    }

    private void renderTerminal(GuiGraphics g, Terminal t, Hole h, int i) {
        int n = h.output() ? circuit().inputs().size() : circuit().outputs().size();
        int y = BoardRoutes.terminalRow(i, n, boardH) * U;
        int x = h.output() ? -PLATE * U : boardW * U;
        boolean on = h.equals(pickedTerminal);
        plate(g, x, y - 1, PLATE * U, U + 2, on ? 0xFFFFFFFF : 0xFF000000, HEAD, BODY);
        g.fill(h.output() ? x + 1 : x + PLATE * U - 3, y, h.output() ? x + 3 : x + PLATE * U - 1, y + U,
                WireLook.rgb(t.color()));
        String v = kind(h).show(h.output() ? board.value(path, h.node(), 0) : board.output(path, i));
        String name = LogicPanelBlockEntity.name(t, !h.output(), i).getString();
        if (h.output()) {
            fitted(g, name, x + 5, y + 2, 0.75F, 48, INK, false);
            fitted(g, v, x + PLATE * U - 12, y + 2, 0.75F, 26, AMBER, true);
        } else {
            fitted(g, v, x + 12, y + 2, 0.75F, 26, AMBER, false);
            fitted(g, name, x + PLATE * U - 5, y + 2, 0.75F, 48, INK, true);
            Delays.Span s = delays().output(i);
            if (s != null) {
                // how many ticks behind its inputs this output is
                fitted(g, s.loop() ? s.last() + "+ t" : s.even() ? s.last() + " t" : s.first() + "-" + s.last() + " t",
                        x + PLATE * U - 5, y + U + 3, 0.75F, 60, s.even() ? DIM : AMBER, true);
            }
        }
        socket(g, h, false);
    }

    /** A raised plate: outline, a light top edge and a dark bottom one. */
    private static void plate(GuiGraphics g, int x, int y, int w, int h, int outline, int light, int body) {
        g.fill(x + 1, y + 2, x + w + 2, y + h + 2, 0x50000000);
        g.fill(x, y, x + w, y + h, outline);
        g.fill(x + 1, y + 1, x + w - 1, y + h - 1, body);
        g.fill(x + 1, y + 1, x + w - 1, y + 2, light);
        g.fill(x + 1, y + h - 2, x + w - 1, y + h - 1, 0x60000000);
    }

    private void socket(GuiGraphics g, Hole h, boolean hover) {
        double[] p = at(h);
        int x = (int) p[0];
        int y = (int) p[1];
        circuit().wires().stream().filter(w -> h.output() ? w.from() == h.node() && w.out() == h.index()
                : w.to() == h.node() && w.in() == h.index()).findFirst()
                .ifPresent(w -> WireLook.plug(g, x + (h.output() ? 5 : -5), y, h.output(), w.color()));
        Signal k = kind(h);
        g.fill(x - 3, y - 3, x + 3, y + 3, hover ? 0xFFFFFFFF : 0xFF0C0A0E);
        double v = value(h);
        boolean lit = !Signal.none(v) && (k == Signal.SWITCH ? Signal.on(v) : v != 0);
        int c = switch (k) {
            case SWITCH -> 0xFFFFC24A;
            case LEVEL -> 0xFFE0604A;
            case NUMBER -> 0xFF62C8F0;
            default -> 0xFFB9B2C4;
        };
        g.fill(x - 2, y - 2, x + 2, y + 2, lit ? c : (c >> 2 & 0x3F3F3F) | 0xFF000000);
        if (lit) {
            g.fill(x - 2, y - 2, x, y, 0x60FFFFFF);
        }
    }

    private void renderPart(GuiGraphics g, Part p, boolean bad, boolean on, Hole hover) {
        int x = p.x() * U;
        int y = p.y() * U;
        int w = BoardRoutes.PART_WIDTH * U;
        int h = p.height() * U;
        PartType t = p.type();
        if (t.custom() != null) {
            // a second plate under it: there is more in here
            plate(g, x + 3, y + 3, w, h, 0xFF000000, HEAD, WireLook.shade(WireLook.tint(t), 0.45));
        }
        plate(g, x, y, w, h, bad ? BAD : on ? 0xFFFFFFFF : 0xFF000000, HEAD, BODY);
        g.fill(x + 1, y + 1, x + w - 1, y + U, t.custom() != null ? WireLook.shade(WireLook.tint(t), 0.4) : HEAD);
        g.fill(x + 1, y + 1, x + w - 1, y + 2, WireLook.tint(t));
        String title = p.label().isEmpty() ? t.title().getString() : p.label();
        fitted(g, title, x + 4, y + 3, 0.75F, w - 8, p.label().isEmpty() ? INK : AMBER, false);
        // what it does, the largest thing on it
        g.fill(x + 1, y + U, x + w - 1, y + BoardRoutes.FACE * U - 1, 0x38000000);
        String does = circuit().does(p).getString();
        float size = Math.min(0.95F, (w - 6F) / Math.max(1, font.width(does)));
        small(g, Component.literal(does), x + (w - font.width(does) * size) / 2, y + U + 4.5F - 4 * size, size,
                0xFFFFF3D0);
        boolean held = circuit().part(p.id()).isEmpty() || moving && on; // still in the hand: nothing live to show
        List<PartType.Socket> in = p.ins();
        List<PartType.Socket> out = p.outs();
        for (int i = 0; i < in.size(); i++) {
            Hole s = new Hole(p.id(), i, false);
            int ry = y + (BoardRoutes.FACE + i) * U;
            boolean wired = !held && circuit().into(p.id(), i).isPresent();
            String label = in.get(i).label().getString();
            float room = i < out.size() ? 40 : 66;
            if (!wired && !Signal.none(p.rests()[i])) {
                Signal k = in.get(i).kind();
                label += " " + (k == Signal.ANY ? Signal.NUMBER : k).show(p.rests()[i]);
            }
            fitted(g, label, x + 10, ry + 2, 0.7F, room, wired ? INK : DIM, false);
            if (held) {
                g.fill(x + 3, ry + 3, x + 7, ry + 7, 0xFF000000);
            } else {
                socket(g, s, s.equals(hover));
            }
        }
        for (int i = 0; i < out.size(); i++) {
            Hole s = new Hole(p.id(), i, true);
            int ry = y + (BoardRoutes.FACE + i) * U;
            if (held) {
                fitted(g, out.get(i).label().getString(), x + w - 10, ry + 2, 0.7F, in.size() > i ? 26 : 62, DIM, true);
                g.fill(x + w - 7, ry + 3, x + w - 3, ry + 7, 0xFF000000);
                continue;
            }
            boolean plain = out.get(i).key().equals("out") && out.size() == 1;
            String shown = kind(s).show(value(s));
            String label = plain || in.size() > i ? shown : out.get(i).label().getString() + " " + shown;
            fitted(g, label, x + w - 10, ry + 2, 0.7F, in.size() > i ? 26 : 62, AMBER, true);
            socket(g, s, s.equals(hover));
        }
        long since = Util.getMillis() - grew.getOrDefault(p.id(), 0L);
        if (!held && since < 600 && t.grows() >= 0) {
            // light the new socket's row up for a moment
            int row = y + (t.settings().get(t.grows()).ofOutputs() ? out.size() : in.size()) * U
                    + (BoardRoutes.FACE - 1) * U;
            g.fill(x + 1, row, x + w - 1, row + U, (int) (0x70 * (1 - since / 600.0)) << 24 | BRASS & 0xFFFFFF);
        }
    }

    /** What a node fresh from the tray does. */
    private static Component does(PartType t) {
        return t.does(t.freshSettings(), id -> Component.translatable("tardis_rb.logic.a_memory"));
    }

    private void renderTips(GuiGraphics g, int mx, int my) {
        PartType t = my > TOP ? trayAt(mx, my) : null;
        if (t != null && placing == null) {
            List<FormattedCharSequence> l = new ArrayList<>(List.of(t.title().copy().withStyle(ChatFormatting.GOLD)
                    .getVisualOrderText()));
            if (t.custom() == null) {
                l.add(does(t).copy().withStyle(ChatFormatting.WHITE).getVisualOrderText());
            }
            l.addAll(font.split(t.description().copy().withStyle(ChatFormatting.GRAY), 170));
            l.add(Component.translatable("tardis_rb.logic.cost", t.cost())
                    .withStyle(ChatFormatting.GRAY).getVisualOrderText());
            g.renderTooltip(font, l, mx, my);
            return;
        }
        if (!onBoard(mx, my) || moving || panning || placing != null || !pasting.isEmpty() || box != null) {
            return;
        }
        Hole h = holeAt(bx(mx), by(my));
        if (h != null) {
            Signal k = kind(h);
            List<Component> tip = new ArrayList<>(List.of(holeName(h), Component.translatable("logic.kind."
                    + k.getSerializedName()).append(": " + (k == Signal.ANY ? Signal.NUMBER : k).show(value(h)))
                    .withStyle(ChatFormatting.GRAY)));
            tip.addAll(timing(h));
            g.renderComponentTooltip(font, tip, mx, my);
            return;
        }
        if (wiring == null && partAt(bx(mx), by(my)) == null) {
            Circuit.Wire w = wireAt(bx(mx), by(my));
            if (w != null) {
                Signal k = circuit().kindOut(w.from(), w.out());
                g.renderComponentTooltip(font, List.of(Component.translatable("tardis_rb.logic.goes",
                        holeName(new Hole(w.from(), w.out(), true)), holeName(new Hole(w.to(), w.in(), false))),
                        Component.translatable("logic.kind." + k.getSerializedName()).append(": "
                        + k.show(board.value(path, w.from(), w.out()))).withStyle(ChatFormatting.GRAY)), mx, my);
            }
        }
    }

    // ------------------------------------------------------------------ sharing boards

    private void exportBoard() {
        Circuit.CODEC.encodeStart(JsonOps.INSTANCE, root()).ifSuccess(j -> {
            minecraft.keyboardHandler.setClipboard(j.toString());
            say(Component.translatable("tardis_rb.logic.exported"));
        });
    }

    private void importBoard() {
        try {
            Circuit.CODEC.parse(JsonOps.INSTANCE, com.google.gson.JsonParser.parseString(
                    minecraft.keyboardHandler.getClipboard()))
                    .ifSuccess(c -> {
                        if (c.inputs().isEmpty() && c.outputs().isEmpty() && !c.sound().parts().isEmpty()) {
                            hold(c.sound()); // somebody's node or group
                        } else {
                            load(c);
                        }
                    }).ifError(e -> say(Component.translatable("tardis_rb.logic.not_a_board")));
        } catch (com.google.gson.JsonParseException e) {
            say(Component.translatable("tardis_rb.logic.not_a_board"));
        }
    }

    /** Puts a whole board in place of this one, if it fits this panel. Undo brings the old one back. */
    boolean load(Circuit c) {
        Circuit fitted = c.sound();
        long ins = fitted.wires().stream().filter(w -> w.from() < 0).mapToInt(w -> -w.from()).max().orElse(0);
        long outs = fitted.wires().stream().filter(w -> w.to() < 0).mapToInt(w -> -w.to()).max().orElse(0);
        boolean inside = fitted.parts().stream().allMatch(p -> p.x() >= 1 && p.y() >= 0
                && p.x() + BoardRoutes.PART_WIDTH < limits.width() && p.y() + p.height() <= limits.height());
        if (ins > limits.inputs() || outs > limits.outputs() || fitted.cost() > limits.gates() || !inside) {
            say(Component.translatable("tardis_rb.logic.too_big"));
            return false;
        }
        cancel();
        forget();
        open.clear();
        views.clear();
        look();
        commit(fitted.fit(limits.inputs(), limits.outputs()));
        rebuildWidgets();
        return true;
    }

    // ------------------------------------------------------------------ for WiringPreview

    Circuit shownCircuit() {
        return circuit();
    }

    Circuit wholeCircuit() {
        return root();
    }

    double[] toScreen(double x, double y) {
        return new double[] {(x - camX) * zoom + midX(), (y - camY) * zoom + midY()};
    }

    void show(PartType.Group g) {
        drawer = g;
        trayScroll = 0;
    }

    void take(PartType t) {
        placing = t;
    }

    void undo() {
        step(undo, redo);
    }

    boolean finding() {
        return finder != null;
    }

    LogicTuning.Panel limits() {
        return limits;
    }
}
