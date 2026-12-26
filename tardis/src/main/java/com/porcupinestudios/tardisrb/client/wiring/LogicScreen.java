package com.porcupinestudios.tardisrb.client.wiring;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.serialization.JsonOps;
import com.porcupinestudios.ringbearer.api.logic.Board;
import com.porcupinestudios.ringbearer.api.logic.BoardRoutes;
import com.porcupinestudios.ringbearer.api.logic.Circuit;
import com.porcupinestudios.ringbearer.api.logic.Circuit.Part;
import com.porcupinestudios.ringbearer.api.logic.Circuit.Terminal;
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
 * them; what is picked shows its settings on the right. Everything is live: the server runs the board and sends its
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
    private Map<Circuit.Wire, List<int[]>> routes = Map.of();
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

    private PartType placing;
    private List<Part> pasting = List.of();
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

    private static List<Part> clipParts = List.of();
    private static List<Circuit.Wire> clipWires = List.of();

    public LogicScreen(LogicPanelBlockEntity be) {
        super(be.getBlockState().getBlock().getName());
        pos = be.getBlockPos();
        limits = be.limits();
        seen = be.circuit();
        board = new Board(seen);
        board.show(be.board().values());
        lay();
    }

    public static void open(BlockPos pos) {
        Minecraft mc = Minecraft.getInstance();
        LogicPanelBlockEntity be = mc.level == null ? null : LogicPanelBlock.board(mc.level, pos);
        if (be != null) {
            mc.setScreen(new LogicScreen(be));
        }
    }

    // ------------------------------------------------------------------ the circuit

    private Circuit circuit() {
        return board.circuit();
    }

    private void lay() {
        routes = BoardRoutes.lay(circuit(), limits.width(), limits.height());
    }

    /** Puts a changed circuit on the board and sends it, unless it needs more room than the panel has. */
    private boolean commit(Circuit next) {
        if (next.equals(circuit())) {
            return true;
        }
        if (next.cost() > limits.gates() && next.cost() > circuit().cost()) {
            say(Component.translatable("tardis_rb.logic.full", next.cost(), limits.gates()));
            sound(0.5F);
            return false;
        }
        undo.push(circuit());
        while (undo.size() > UNDO) {
            undo.removeLast();
        }
        redo.clear();
        put(next);
        return true;
    }

    private void put(Circuit next) {
        board.set(next);
        picked.removeIf(id -> next.part(id).isEmpty());
        if (pickedWire != null && !next.wires().contains(pickedWire)) {
            pickedWire = null;
        }
        lay();
        waiting = 40;
        PacketDistributor.sendToServer(new WiringNet.Edit(pos, next));
    }

    private void step(Deque<Circuit> from, Deque<Circuit> to) {
        if (!from.isEmpty()) {
            to.push(circuit());
            put(from.pop());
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
        if (now.equals(circuit())) {
            waiting = 0;
            seen = now;
        } else if (waiting > 0) {
            waiting--;
        } else if (!moving && wiring == null) {
            // somebody else changed the board, or the server refused ours
            seen = now;
            board.set(now);
            picked.removeIf(id -> now.part(id).isEmpty());
            pickedWire = null;
            lay();
            rebuildWidgets();
        }
    }

    @Override
    public void removed() {
        PacketDistributor.sendToServer(new WiringNet.Watch(pos, false, 0));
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
        return wide() || !picked.isEmpty() || pickedWire != null || pickedTerminal != null;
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
            removeRows(r);
        } else {
            circuit().part(picked.iterator().next()).ifPresent(p -> partSide(r, p));
        }
        sideLength = r.y + sideScroll - TOP;
    }

    private void removeRows(Rows r) {
        r.button(Component.translatable("tardis_rb.logic.duplicate"), this::duplicate, null);
        r.button(Component.translatable("tardis_rb.logic.remove"), this::removePicked, null);
    }

    private void partSide(Rows r, Part p) {
        PartType t = p.type();
        r.text(t.title().copy().withStyle(ChatFormatting.BOLD), BRASS);
        r.text(t.description(), INK);
        int cost = LogicTuning.get().cost(p.kind());
        if (cost != 1) {
            r.text(Component.translatable("tardis_rb.logic.cost", cost), DIM);
        }
        r.gap(3);
        r.text(Component.translatable(t.remembers() ? "tardis_rb.logic.variable" : "tardis_rb.logic.name"), DIM);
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
            default -> {
                boolean ways = s.key().equals("inputs") || s.key().equals("outputs");
                r.number(name, v, 1, false, x -> {
                    if (commit(circuit().change(p.id(), q -> q.set(i, x))) && ways) {
                        refresh = true;
                    }
                });
            }
        }
    }

    /** Rebuild the side panel at the end of this frame's input, not from inside a widget's own callback. */
    private boolean refresh;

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
        r.text(Component.translatable(out ? "tardis_rb.logic.panel_out" : "tardis_rb.logic.panel_in", i + 1)
                .withStyle(ChatFormatting.BOLD), BRASS);
        r.text(Component.translatable(out ? "tardis_rb.logic.panel_out.tip" : "tardis_rb.logic.panel_in.tip"), INK);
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
        if (!out) {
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
        int one = picked.size() == 1 ? picked.iterator().next() : 0;
        remembered = new double[0];
        PacketDistributor.sendToServer(new WiringNet.Watch(pos, true, one));
        rebuildWidgets();
    }

    // ------------------------------------------------------------------ the view

    private void fit(boolean whole) {
        double w = (limits.width() + 2 * PLATE) * U;
        double h = (limits.height() + 2) * U;
        zoom = Mth.clamp(Math.min((viewWidth() - 8) / w, (height - TOP - 18) / h), 0.2, 2);
        camX = limits.width() * U / 2.0;
        camY = limits.height() * U / 2.0;
        // a big board starts zoomed in enough to read, on its inputs
        if (!whole && zoom < 0.45) {
            zoom = 0.75;
            Circuit c = circuit();
            double left = -PLATE * U + viewWidth() / 2.0 / zoom - 6;
            camX = Math.min(camX, left);
            double top = (height - TOP) / 2.0 / zoom - U;
            camY = c.parts().isEmpty() ? top : Math.max(top, c.parts().stream().mapToInt(Part::y).min().orElse(0) * U
                    + top - U);
            camY = Math.min(camY, Math.max(top, limits.height() * U - top + U));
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
        int[] p = h.output() ? BoardRoutes.outHole(circuit(), h.node(), h.index(), limits.width(), limits.height())
                : BoardRoutes.inHole(circuit(), h.node(), h.index(), limits.width(), limits.height());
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
        return circuit().canJoin(out.node(), out.index(), in.node(), in.index());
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
            if (input ? x < -PLATE * U || x >= 0 : x < limits.width() * U || x >= (limits.width() + PLATE) * U) {
                continue;
            }
            int n = input ? circuit().inputs().size() : circuit().outputs().size();
            for (int i = 0; i < n; i++) {
                int row = BoardRoutes.terminalRow(i, n, limits.height());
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
            return board.value(h.node(), h.index());
        }
        return circuit().into(h.node(), h.index()).map(w -> circuit().kindOut(w.from(), w.out())
                .convert(board.value(w.from(), w.out()), kind(h)))
                .orElseGet(() -> h.node() < 0 ? Signal.NONE : circuit().part(h.node()).orElseThrow().rests()[h.index()]);
    }

    // ------------------------------------------------------------------ mouse and keys

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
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
            finish(h);
            return true;
        }
        if (h != null) {
            start(h);
            return true;
        }
        Part p = partAt(x, y);
        if (p != null) {
            if (hasShiftDown() || hasControlDown()) {
                if (!picked.remove(p.id())) {
                    picked.add(p.id());
                }
                pickedWire = null;
                pickedTerminal = null;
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
            return;
        }
        sound(0.7F);
        rebuildWidgets();
    }

    private boolean cancel() {
        boolean any = placing != null || !pasting.isEmpty() || wiring != null || moving || box != null;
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

    private void finish(Hole h) {
        Hole from = wiring;
        if (h == null || h.equals(from) && !lifted) {
            if (wiringMoved || h != null) {
                wiring = null;
            }
            return;
        }
        if (!h.equals(from) && fits(from, h)) {
            Hole out = from.output() ? from : h;
            Hole in = from.output() ? h : from;
            commit(circuit().joined(out.node(), out.index(), in.node(), in.index(), wiringColor));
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
            camX = Mth.clamp(camX - dx / zoom, -PLATE * U, (limits.width() + PLATE) * U);
            camY = Mth.clamp(camY - dy / zoom, 0, limits.height() * U);
        } else if (moving) {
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
        boolean used = super.mouseReleased(mx, my, button);
        panning = false;
        if (moving) {
            moving = false;
            if (moveX != 0 || moveY != 0) {
                if (roomFor(moved(), picked)) {
                    Circuit c = circuit();
                    for (int id : picked) {
                        c = c.change(id, p -> p.at(p.x() + moveX, p.y() + moveY));
                    }
                    commit(c);
                    sound(1);
                } else {
                    say(Component.translatable("tardis_rb.logic.no_room"));
                }
                moveX = 0;
                moveY = 0;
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
            selectionChanged();
        }
        if (wiring != null && wiringMoved && button == GLFW.GLFW_MOUSE_BUTTON_LEFT) {
            finish(onBoard(mx, my) ? holeAt(bx(mx), by(my)) : null);
            if (wiring != null) {
                wiring = null;
                rebuildWidgets();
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
    public boolean keyPressed(int key, int scan, int mods) {
        if (key == GLFW.GLFW_KEY_ESCAPE && cancel()) {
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
                    pasting = clipParts;
                    return true;
                }
                case GLFW.GLFW_KEY_D -> {
                    duplicate();
                    return true;
                }
                case GLFW.GLFW_KEY_A -> {
                    picked.clear();
                    circuit().parts().forEach(p -> picked.add(p.id()));
                    pickedWire = null;
                    pickedTerminal = null;
                    selectionChanged();
                    return true;
                }
                default -> { }
            }
        }
        if (key == GLFW.GLFW_KEY_DELETE || key == GLFW.GLFW_KEY_BACKSPACE) {
            removePicked();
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

    private void removePicked() {
        if (pickedWire != null) {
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
        if (!picked.isEmpty()) {
            clipParts = circuit().parts().stream().filter(p -> picked.contains(p.id())).toList();
            clipWires = circuit().wires().stream().filter(w -> picked.contains(w.from()) && picked.contains(w.to()))
                    .toList();
            say(Component.translatable("tardis_rb.logic.copied", clipParts.size()));
        }
    }

    private void duplicate() {
        if (!picked.isEmpty()) {
            copy();
            pasting = clipParts;
        }
    }

    // ------------------------------------------------------------------ placing

    private List<Part> moved() {
        return circuit().parts().stream().filter(p -> picked.contains(p.id()))
                .map(p -> p.at(p.x() + moveX, p.y() + moveY)).toList();
    }

    /** Whether these parts lie on the board, clear of its edges and of every other part. */
    private boolean roomFor(List<Part> put, Set<Integer> ignore) {
        for (Part p : put) {
            if (p.x() < 1 || p.y() < 0 || p.x() + BoardRoutes.PART_WIDTH > limits.width() - 1
                    || p.y() + p.height() > limits.height()) {
                return false;
            }
            for (Part q : circuit().parts()) {
                if (!ignore.contains(q.id()) && p.x() < q.x() + BoardRoutes.PART_WIDTH
                        && q.x() < p.x() + BoardRoutes.PART_WIDTH && p.y() < q.y() + q.height()
                        && q.y() < p.y() + p.height()) {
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
            return List.of(p.at((int) Math.floor(x / U - BoardRoutes.PART_WIDTH / 2.0 + 0.5), (int) Math.floor(y / U)));
        }
        if (pasting.isEmpty()) {
            return List.of();
        }
        int x0 = pasting.stream().mapToInt(Part::x).min().orElse(0);
        int y0 = pasting.stream().mapToInt(Part::y).min().orElse(0);
        int dx = (int) Math.floor(x / U) - x0 - BoardRoutes.PART_WIDTH / 2;
        int dy = (int) Math.floor(y / U) - y0;
        return pasting.stream().map(p -> p.at(p.x() + dx, p.y() + dy)).toList();
    }

    private void drop(double x, double y) {
        List<Part> put = ghosts(x, y);
        if (!roomFor(put, Set.of())) {
            say(Component.translatable("tardis_rb.logic.no_room"));
            sound(0.5F);
            return;
        }
        List<Integer> ids = new ArrayList<>();
        Circuit next = placing != null ? circuit().with(put.get(0))
                : circuit().pasted(put, clipWires, 0, 0, ids);
        if (placing != null) {
            ids.add(put.get(0).id());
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
        sideScroll = 0;
        selectionChanged();
    }

    // ------------------------------------------------------------------ the tray

    private List<PartType> tray() {
        String s = search.trim().toLowerCase(Locale.ROOT);
        return PartTypes.all().stream().filter(t -> LogicTuning.get().offered(t.id()))
                .filter(t -> s.isEmpty() ? t.group() == drawer
                        : t.title().getString().toLowerCase(Locale.ROOT).contains(s)
                        || t.description().getString().toLowerCase(Locale.ROOT).contains(s))
                .sorted(Comparator.comparing(t -> t.group())).toList();
    }

    private int listTop() {
        return TOP + 26 + (search.isBlank() ? PartType.Group.values().length / 2 * 15 + 3 : 0);
    }

    private int trayLength() {
        return tray().size() * 16 + 6;
    }

    private boolean trayClick(double mx, double my) {
        cancel();
        if (search.isBlank() && my >= TOP + 24 && my < listTop() - 3) {
            int i = ((int) my - TOP - 24) / 15 * 2 + (mx < TRAY / 2.0 ? 0 : 1);
            if (i < PartType.Group.values().length) {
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
                boolean over = mx >= x && mx < x + 47 && my >= y && my < y + 14;
                g.fill(x, y, x + 47, y + 14, on ? EDGE : over ? HEAD : BODY);
                Component t = Component.translatable("logic.group." + all[i].name().toLowerCase(Locale.ROOT));
                small(g, t, x + 23.5F - font.width(t) * 0.42F, y + 4, 0.84F, on ? 0xFFFFFFFF : INK);
            }
        }
        int top = listTop();
        g.enableScissor(0, top, TRAY - 1, height);
        PartType over = trayAt(mx, my);
        int y = top - trayScroll;
        int left = limits.gates() - circuit().cost();
        for (PartType t : tray()) {
            boolean can = LogicTuning.get().cost(t.id()) <= left;
            g.fill(4, y, TRAY - 5, y + 15, t == placing ? EDGE : t == over ? HEAD : BODY);
            g.fill(4, y, 6, y + 15, tint(t.group()));
            g.drawString(font, t.title(), 10, y + 4, can ? INK : 0xFF6E675E, false);
            int cost = LogicTuning.get().cost(t.id());
            if (cost != 1) {
                String c = String.valueOf(cost);
                g.drawString(font, c, TRAY - 9 - font.width(c), y + 4, DIM, false);
            }
            y += 16;
        }
        g.disableScissor();
    }

    private static int tint(PartType.Group g) {
        return switch (g) {
            case LOGIC -> 0xFFD6A03C;
            case COMPARE -> 0xFFD2633F;
            case ROUTE -> 0xFF4FA3A5;
            case MATH -> 0xFF6E8FD8;
            case TIME -> 0xFF8DB255;
            case MEMORY -> 0xFFA875CE;
        };
    }

    // ------------------------------------------------------------------ drawing

    @Override
    public void renderBackground(GuiGraphics g, int mx, int my, float t) {
        g.fill(0, 0, width, height, BACK);
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float partial) {
        if (refresh) {
            refresh = false;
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
        renderTips(g, mx, my);
    }

    private void renderTop(GuiGraphics g) {
        g.fill(0, 0, width, TOP, PANEL);
        g.fill(0, TOP - 1, width, TOP, EDGE);
        g.drawString(font, title, 6, 8, BRASS, false);
        int x = 12 + font.width(title);
        int cost = circuit().cost();
        Component gates = Component.translatable("tardis_rb.logic.gates", cost, limits.gates());
        g.drawString(font, gates, x, 8, cost >= limits.gates() ? AMBER : INK, false);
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
        int w = limits.width() * U;
        int h = limits.height() * U;
        // the frame, its lip and the board with its holes
        g.fill(-6, -6, w + 6, h + 6, 0xFF3B2715);
        g.fill(-5, -5, w + 5, h + 5, EDGE);
        g.fill(-5, -5, w + 5, -4, BRASS);
        g.fill(-5, -5, -4, h + 5, BRASS);
        g.blit(HOLES, 0, 0, 0, 0, w, h, U, U);
        g.fill(0, 0, w, 2, 0x40000000);
        g.fill(0, 0, 2, h, 0x40000000);

        Hole hover = over ? holeAt(x, y) : null;
        Circuit.Wire under = over && hover == null && wiring == null && partAt(x, y) == null ? wireAt(x, y) : null;
        for (int i = 0; i < circuit().inputs().size(); i++) {
            renderTerminal(g, circuit().inputs().get(i), new Hole(-1 - i, 0, true), i);
        }
        for (int i = 0; i < circuit().outputs().size(); i++) {
            renderTerminal(g, circuit().outputs().get(i), new Hole(-1 - i, 0, false), i);
        }
        List<Circuit.Wire> order = new ArrayList<>(circuit().wires());
        order.sort(Comparator.comparingInt(c -> c.equals(pickedWire) ? 2 : c.equals(under) ? 1 : 0));
        for (Circuit.Wire c : order) {
            boolean faint = moving && (moveX != 0 || moveY != 0) && (picked.contains(c.from()) || picked.contains(c.to()));
            renderWire(g, routes.getOrDefault(c, List.of()), c.color(), circuit().kindOut(c.from(), c.out()),
                    board.value(c.from(), c.out()), c.equals(pickedWire), c.equals(under), faint);
        }
        g.pose().translate(0, 0, 5);
        for (Part p : circuit().parts()) {
            if (!(moving && picked.contains(p.id()))) {
                renderPart(g, p, false, picked.contains(p.id()), hover);
            }
        }
        g.pose().translate(0, 0, 5);
        if (moving) {
            boolean ok = roomFor(moved(), picked);
            for (Part p : moved()) {
                renderPart(g, p, !ok, true, null);
            }
        }
        if (over) {
            List<Part> put = ghosts(x, y);
            boolean ok = roomFor(put, Set.of());
            for (Part p : put) {
                renderPart(g, p, !ok, false, null);
            }
        }
        if (wiring != null) {
            renderHeld(g, x, y, hover);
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
        double[] a = at(wiring);
        double[] b = hover != null && !hover.equals(wiring) ? at(hover) : new double[] {x, y};
        int mid = (int) ((a[0] + b[0]) / 2);
        List<double[]> line = List.of(a, new double[] {mid, a[1]}, new double[] {mid, b[1]}, b);
        for (int i = 0; i < 3; i++) {
            WireLook.flat(g, line.get(i), line.get(i + 1), wiringColor, kind(wiring), Signal.NONE, i, true);
        }
    }

    private void renderWire(GuiGraphics g, List<int[]> path, int color, Signal kind, double value, boolean on,
            boolean hover, boolean faint) {
        if (path.size() < 1) {
            return;
        }
        List<double[]> pts = new ArrayList<>();
        int[] s = path.get(0);
        int[] e = path.get(path.size() - 1);
        pts.add(new double[] {(s[0] - 0.5) * U, (s[1] + 0.5) * U});
        for (int[] p : path) {
            pts.add(new double[] {(p[0] + 0.5) * U, (p[1] + 0.5) * U});
        }
        pts.add(new double[] {(e[0] + 1.5) * U, (e[1] + 0.5) * U});
        if (on || hover) {
            for (int i = 0; i + 1 < pts.size(); i++) {
                WireLook.glow(g, pts.get(i), pts.get(i + 1), on ? 0xFFFFFFFF : 0x90FFFFFF);
            }
        }
        for (int i = 0; i + 1 < pts.size(); i++) {
            WireLook.shadow(g, pts.get(i), pts.get(i + 1));
        }
        double along = 0;
        for (int i = 0; i + 1 < pts.size(); i++) {
            double[] a = pts.get(i);
            double[] b = pts.get(i + 1);
            WireLook.flat(g, a, b, color, kind, value, along, faint);
            along += Math.abs(a[0] - b[0]) + Math.abs(a[1] - b[1]);
        }
    }

    private void renderTerminal(GuiGraphics g, Terminal t, Hole h, int i) {
        int n = h.output() ? circuit().inputs().size() : circuit().outputs().size();
        int y = BoardRoutes.terminalRow(i, n, limits.height()) * U;
        int x = h.output() ? -PLATE * U : limits.width() * U;
        boolean on = h.equals(pickedTerminal);
        plate(g, x, y - 1, PLATE * U, U + 2, on ? 0xFFFFFFFF : 0xFF000000, HEAD, BODY);
        g.fill(h.output() ? x + 1 : x + PLATE * U - 3, y, h.output() ? x + 3 : x + PLATE * U - 1, y + U,
                WireLook.rgb(t.color()));
        String v = kind(h).show(h.output() ? board.value(h.node(), 0) : board.output(i));
        String name = LogicPanelBlockEntity.name(t, !h.output(), i).getString();
        if (h.output()) {
            fitted(g, name, x + 5, y + 2, 0.75F, 48, INK, false);
            fitted(g, v, x + PLATE * U - 12, y + 2, 0.75F, 26, AMBER, true);
        } else {
            fitted(g, v, x + 12, y + 2, 0.75F, 26, AMBER, false);
            fitted(g, name, x + PLATE * U - 5, y + 2, 0.75F, 48, INK, true);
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
        plate(g, x, y, w, h, bad ? BAD : on ? 0xFFFFFFFF : 0xFF000000, HEAD, BODY);
        g.fill(x + 1, y + 1, x + w - 1, y + U, HEAD);
        g.fill(x + 1, y + 1, x + w - 1, y + 2, tint(t.group()));
        String title = p.label().isEmpty() ? t.title().getString() : p.label();
        fitted(g, title, x + 4, y + 3, 0.75F, w - 8, p.label().isEmpty() ? INK : AMBER, false);
        boolean held = circuit().part(p.id()).isEmpty() || moving && on; // still in the hand: nothing live to show
        List<PartType.Socket> in = p.ins();
        List<PartType.Socket> out = p.outs();
        for (int i = 0; i < in.size(); i++) {
            Hole s = new Hole(p.id(), i, false);
            int ry = y + (1 + i) * U;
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
            int ry = y + (1 + i) * U;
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
        String extra = summary(p);
        if (!extra.isEmpty() && in.size() < p.height() - 1 || in.isEmpty() && out.size() == 1 && !extra.isEmpty()) {
            fitted(g, extra, x + 4, y + h - 8, 0.7F, 40, DIM, false);
        }
    }

    /** A part's main setting in a few letters. */
    private String summary(Part p) {
        for (int i = 0; i < p.type().settings().size(); i++) {
            PartType.Setting s = p.type().settings().get(i);
            if (s.style() == PartType.Style.SECONDS) {
                return exact(p.settings()[i] / 20) + " s";
            }
            if (s.style() == PartType.Style.MEMORY) {
                return circuit().part((int) p.settings()[i]).map(q -> called(q).getString()).orElse("?");
            }
        }
        return "";
    }

    private void renderTips(GuiGraphics g, int mx, int my) {
        PartType t = my > TOP ? trayAt(mx, my) : null;
        if (t != null && placing == null) {
            List<FormattedCharSequence> l = new ArrayList<>(List.of(t.title().copy().withStyle(ChatFormatting.GOLD)
                    .getVisualOrderText()));
            l.addAll(font.split(t.description(), 170));
            l.add(Component.translatable("tardis_rb.logic.cost", LogicTuning.get().cost(t.id()))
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
            g.renderComponentTooltip(font, List.of(holeName(h), Component.translatable("logic.kind."
                    + k.getSerializedName()).append(": " + (k == Signal.ANY ? Signal.NUMBER : k).show(value(h)))
                    .withStyle(ChatFormatting.GRAY)), mx, my);
            return;
        }
        if (wiring == null && partAt(bx(mx), by(my)) == null) {
            Circuit.Wire w = wireAt(bx(mx), by(my));
            if (w != null) {
                Signal k = circuit().kindOut(w.from(), w.out());
                g.renderComponentTooltip(font, List.of(Component.translatable("tardis_rb.logic.goes",
                        holeName(new Hole(w.from(), w.out(), true)), holeName(new Hole(w.to(), w.in(), false))),
                        Component.translatable("logic.kind." + k.getSerializedName()).append(": "
                        + k.show(board.value(w.from(), w.out()))).withStyle(ChatFormatting.GRAY)), mx, my);
            }
        }
    }

    // ------------------------------------------------------------------ sharing boards

    private void exportBoard() {
        Circuit.CODEC.encodeStart(JsonOps.INSTANCE, circuit()).ifSuccess(j -> {
            minecraft.keyboardHandler.setClipboard(j.toString());
            say(Component.translatable("tardis_rb.logic.exported"));
        });
    }

    private void importBoard() {
        try {
            Circuit.CODEC.parse(JsonOps.INSTANCE, com.google.gson.JsonParser.parseString(
                    minecraft.keyboardHandler.getClipboard()))
                    .ifSuccess(this::load).ifError(e -> say(Component.translatable("tardis_rb.logic.not_a_board")));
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
        picked.clear();
        pickedWire = null;
        pickedTerminal = null;
        commit(fitted.fit(limits.inputs(), limits.outputs()));
        rebuildWidgets();
        return true;
    }

    // ------------------------------------------------------------------ for WiringPreview

    Circuit shownCircuit() {
        return circuit();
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

    LogicTuning.Panel limits() {
        return limits;
    }
}
