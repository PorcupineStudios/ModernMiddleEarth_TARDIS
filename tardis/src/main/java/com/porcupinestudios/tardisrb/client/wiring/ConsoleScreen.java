package com.porcupinestudios.tardisrb.client.wiring;

import com.porcupinestudios.ringbearer.api.logic.Circuit;
import com.porcupinestudios.tardisrb.net.WiringNet;
import com.porcupinestudios.tardisrb.net.WiringNet.Desk.Op;
import com.porcupinestudios.tardisrb.wiring.Control;
import com.porcupinestudios.tardisrb.wiring.DeskBlock;
import com.porcupinestudios.tardisrb.wiring.DeskBlockEntity;
import com.porcupinestudios.tardisrb.wiring.DeskBlockEntity.Fitted;
import com.porcupinestudios.tardisrb.wiring.DeskBlockEntity.Label;
import com.porcupinestudios.tardisrb.wiring.DeskBlockEntity.Side;
import com.porcupinestudios.tardisrb.wiring.WireNet;
import com.porcupinestudios.tardisrb.wiring.Wiring;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

/**
 * A console opened up (docs/wiring.md): the whole row it stands in, drawn as it looks in the world. Controls come from
 * the tray on the left and are dragged from slot to slot, labels go anywhere on the surface, and round the edge are the
 * places where wires come out, one for each line, to be dragged from side to side. What is picked shows on the right.
 *
 * <p>Nothing is kept here: every change is asked of the server and shows once the block has it.
 */
public final class ConsoleScreen extends Screen {
    private static final int TRAY = 104;
    private static final int SIDE = 140;
    private static final int TOP = 24;
    private static final int ROW = 24;
    private static final int CHOICE = 21;
    /** How far a strip of outlets is from the surface, how far from the next, and how big an outlet is. */
    private static final int STRIP = 12;
    private static final int SOCKET = 9;
    /** How often what a line may be joined to is asked again, in ticks. */
    private static final int ASK = 20;

    private static final int BACK = 0xFF17151A;
    private static final int PANEL = 0xFF26222A;
    private static final int EDGE = 0xFF6F4A26;
    private static final int BRASS = 0xFFC79A54;
    private static final int INK = 0xFFEFE6D6;
    private static final int DIM = 0xFF9C9284;
    private static final int BODY = 0xFF34303A;
    private static final int HEAD = 0xFF4A4351;
    private static final int GOOD = 0xFF7BE07B;
    private static final int AMBER = 0xFFFFB13D;

    /** One place a wire can come out at, on the screen. */
    private record Outlet(DeskBlockEntity desk, Side side, int place, int x, int y) {
        int at() {
            return side.ordinal() * DeskBlockEntity.PLACES + place;
        }
    }

    private final BlockPos first;
    private DeskBlockEntity desk;
    private int line;
    private int label = -1;
    private List<WireNet.Choice> choices = List.of();
    private boolean asked;
    private int age;
    private int choiceScroll;
    private int choicesAt;

    private Control placing;
    /** What is dragged: a control, a label or an outlet. */
    private Fitted held;
    private Label lifted;
    private Outlet pulled;
    private double grabX;
    private double grabY;
    private boolean moved;
    private boolean writing;

    private EditBox name;
    private String sent = "";
    private Component note = Component.empty();
    private int noteTicks;

    ConsoleScreen(DeskBlockEntity desk, int line) {
        super(desk.getBlockState().getBlock().getName());
        first = desk.getBlockPos();
        this.desk = desk;
        this.line = desk.line(line) == null ? -1 : line;
    }

    // ------------------------------------------------------------------ the consoles

    private List<DeskBlockEntity> row() {
        List<DeskBlockEntity> all = new ArrayList<>();
        for (BlockPos p : DeskBlock.row(minecraft.level, first)) {
            if (minecraft.level.getBlockEntity(p) instanceof DeskBlockEntity d) {
                all.add(d);
            }
        }
        return all;
    }

    private Fitted picked() {
        return line < 0 ? null : desk.line(line);
    }

    private Label pickedLabel() {
        return label >= 0 && label < desk.labels().size() ? desk.labels().get(label) : null;
    }

    private void pick(DeskBlockEntity d, int newLine, int newLabel) {
        say();
        desk = d;
        line = newLine;
        label = newLabel;
        choices = List.of();
        asked = false;
        choiceScroll = 0;
        ask(Optional.empty());
        rebuildWidgets();
    }

    private void ask(Optional<com.porcupinestudios.tardisrb.wiring.End> join) {
        if (line >= 0) {
            PacketDistributor.sendToServer(new WiringNet.Join(desk.getBlockPos(), line, join));
        }
    }

    /** The server says what the picked line could be joined to. */
    static void choices(WiringNet.Choices p) {
        if (Minecraft.getInstance().screen instanceof ConsoleScreen s && s.desk.getBlockPos().equals(p.pos())
                && s.line == p.line()) {
            // what it goes to first, what is free next, and what belongs to another line last
            s.choices = p.all().stream().sorted(java.util.Comparator.comparingInt(c -> c.on() ? 0 : c.taken() ? 2 : 1))
                    .toList();
            s.asked = true;
            p.problem().ifPresent(s::note);
        }
    }

    private void note(Component text) {
        note = text;
        noteTicks = 100;
    }

    private void send(Op op, int n, double x, double y, double size, int color, String text) {
        PacketDistributor.sendToServer(new WiringNet.Desk(desk.getBlockPos(), op, n, x, y, size, color, text));
    }

    private void send(Op op, int n, double x, double y) {
        send(op, n, x, y, 0, 0, "");
    }

    private void write(int i, Label l) {
        send(Op.LABEL, i, l.x(), l.y(), l.size(), l.color(), l.text());
    }

    /** Sends the name in the box, once it is all there: half a name could already fit something. */
    private void say() {
        if (name == null || name.getValue().equals(sent)) {
            return;
        }
        Fitted f = picked();
        Label l = pickedLabel();
        if (f != null) {
            PacketDistributor.sendToServer(new WiringNet.Label(desk.getBlockPos(), line, name.getValue(), f.color(), false));
        } else if (l != null) {
            write(label, new Label(l.x(), l.y(), l.size(), l.color(), name.getValue()));
        }
        sent = name.getValue();
    }

    private void sound(float pitch) {
        minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.LEVER_CLICK, pitch, 0.35F));
    }

    @Override
    public void tick() {
        noteTicks = Math.max(0, noteTicks - 1);
        if (desk.isRemoved() || minecraft.level.getBlockEntity(first) == null
                || !minecraft.player.canInteractWithBlock(first, 9)) {
            super.onClose();
            return;
        }
        if (age++ % ASK == 0) {
            ask(Optional.empty());
        }
        Fitted f = picked();
        if (line >= 0 && f == null) {
            pick(desk, -1, -1);
        } else if (label >= desk.labels().size() && !writing) {
            pick(desk, -1, -1);
        } else if (writing && label < desk.labels().size()) {
            writing = false; // the new label is there: straight to its words
            rebuildWidgets();
            setFocused(name);
            name.moveCursorToEnd(false);
            name.setHighlightPos(0);
        } else if (f != null && name != null && !f.name().equals(sent) && name.getValue().equals(sent)) {
            sent = f.name(); // the line took the name of what it goes to
            name.setValue(sent);
        }
    }

    // ------------------------------------------------------------------ where things are

    private double unit() {
        int n = row().size();
        double wide = width - TRAY - SIDE - 2 * (STRIP + SOCKET + 26);
        double high = height - TOP - 110;
        return Mth.clamp(Math.min(wide / (16 * n), high / length()), 2, 14);
    }

    private double length() {
        return desk.block().shape().length();
    }

    private double left(int i) {
        return TRAY + (width - TRAY - SIDE) / 2.0 + (i - row().size() / 2.0) * 16 * unit();
    }

    /** The height on the screen of the surface's first slot. */
    private double top() {
        return TOP + (height - TOP) / 2.0 - length() * unit() / 2 - 6 + DeskBlock.TOP * unit();
    }

    /** Where a point of a surface, or an outlet, is on the screen. */
    double[] shown(DeskBlockEntity d, double x, double y) {
        int i = Math.max(0, row().indexOf(d));
        return new double[] {left(i) + x * unit(), top() + y * unit()};
    }

    double[] shown(DeskBlockEntity d, Side s, int place) {
        return outlets().stream().filter(o -> o.desk() == d && o.side() == s && o.place() == place)
                .map(o -> new double[] {o.x(), o.y()}).findFirst().orElseThrow();
    }

    /** The console under a point, or null. */
    private DeskBlockEntity deskAt(double mx, double my) {
        List<DeskBlockEntity> all = row();
        for (int i = 0; i < all.size(); i++) {
            double[] p = on(i, mx, my);
            if (p[0] >= 0 && p[0] < 16 && p[1] >= -DeskBlock.TOP && p[1] < length() - DeskBlock.TOP) {
                return all.get(i);
            }
        }
        return null;
    }

    private double[] on(int i, double mx, double my) {
        return new double[] {(mx - left(i)) / unit(), (my - top()) / unit()};
    }

    private double[] on(DeskBlockEntity d, double mx, double my) {
        return on(Math.max(0, row().indexOf(d)), mx, my);
    }

    /** The top left slot for a control whose middle is at a point. */
    private static int[] slot(Control c, double x, double y) {
        return new int[] {Mth.clamp((int) Math.round(x / DeskBlock.WIDE - c.w / 2.0), 0, DeskBlock.COLUMNS - c.w),
            Mth.clamp((int) Math.round(y / DeskBlock.HIGH - c.h / 2.0), 0, DeskBlock.ROWS - c.h)};
    }

    private int labelAt(DeskBlockEntity d, double x, double y) {
        for (int i = d.labels().size() - 1; i >= 0; i--) {
            Label l = d.labels().get(i);
            if (Math.abs(x - l.x()) <= wide(l) / 2 + 0.3 && Math.abs(y - l.y()) <= l.size() / 2 + 0.3) {
                return i;
            }
        }
        return -1;
    }

    private double wide(Label l) {
        return Math.max(font.width(l.text()), 8) * l.size() / 7;
    }

    /** Every place a wire could come out at. Between two consoles that stand together there are none. */
    private List<Outlet> outlets() {
        List<Outlet> all = new ArrayList<>();
        List<DeskBlockEntity> row = row();
        double u = unit();
        int up = (int) (top() - DeskBlock.TOP * u);
        int down = (int) (up + length() * u);
        for (int i = 0; i < row.size(); i++) {
            DeskBlockEntity d = row.get(i);
            int x0 = (int) left(i);
            boolean wall = !d.block().shape().stands();
            for (Side s : Side.values()) {
                if (!s.on(d.block().shape()) || s == Side.LEFT && i > 0 || s == Side.RIGHT && i < row.size() - 1) {
                    continue;
                }
                for (int k = 0; k < d.places(); k++) {
                    double t = (k + 0.5) / d.places();
                    int x = (int) (x0 + t * 16 * u);
                    int y = (int) (up + t * length() * u);
                    switch (s) {
                        case BACK, ABOVE -> y = up - STRIP;
                        case FRONT -> y = down + STRIP;
                        case BELOW -> y = down + (wall ? STRIP : STRIP + 16);
                        case LEFT -> x = x0 - STRIP;
                        case RIGHT -> x = (int) (x0 + 16 * u) + STRIP;
                    }
                    all.add(new Outlet(d, s, k, x, y));
                }
            }
        }
        return all;
    }

    private Outlet outletAt(double mx, double my, double reach) {
        Outlet best = null;
        double near = reach;
        for (Outlet o : outlets()) {
            double d = Math.max(Math.abs(o.x() - mx), Math.abs(o.y() - my));
            if (d < near) {
                near = d;
                best = o;
            }
        }
        return best;
    }

    private static Fitted out(Outlet o) {
        for (Map.Entry<Integer, Integer> e : o.desk().outlets().entrySet()) {
            if (e.getValue() == o.at()) {
                return o.desk().line(e.getKey());
            }
        }
        return null;
    }

    // ------------------------------------------------------------------ the side

    private final List<Object[]> texts = new ArrayList<>();
    private int rowY;

    private void text(Component t, int color) {
        for (FormattedCharSequence s : font.split(t, SIDE - 14)) {
            texts.add(new Object[] {s, width - SIDE + 7, rowY, color});
            rowY += 10;
        }
    }

    private void button(Component text, Runnable run, String tip) {
        Button b = Button.builder(text, p -> run.run()).bounds(width - SIDE + 7, rowY, SIDE - 14, 16).build();
        if (tip != null) {
            b.setTooltip(Tooltip.create(Component.translatable(tip)));
        }
        addRenderableWidget(b);
        rowY += 19;
    }

    private void box(String value, Component hint) {
        name = new EditBox(font, width - SIDE + 7, rowY, SIDE - 14, 14, hint);
        name.setMaxLength(Circuit.LABEL);
        name.setHint(hint.copy().withStyle(ChatFormatting.DARK_GRAY));
        name.setValue(value);
        sent = value;
        addRenderableWidget(name);
        rowY += 19;
    }

    private int swatches;

    private static Component side(int s) {
        return Component.translatable("tardis_rb.console.side." + (s < 0 ? "auto"
                : Side.values()[s].name().toLowerCase(Locale.ROOT)));
    }

    /** The next side this console has, after {@code s}. */
    private int next(int s) {
        do {
            s = s + 1 >= Side.values().length ? DeskBlockEntity.AUTO : s + 1;
        } while (s >= 0 && !Side.values()[s].on(desk.block().shape()));
        return s;
    }

    @Override
    protected void init() {
        texts.clear();
        name = null;
        swatches = -1;
        choicesAt = height;
        rowY = TOP + 8;
        Fitted f = picked();
        Label l = pickedLabel();
        if (f != null) {
            text(f.control().title().copy().withStyle(ChatFormatting.BOLD), BRASS);
            text(Component.translatable("tardis_rb.fitting." + f.control().getSerializedName()), INK);
            rowY += 3;
            text(Component.translatable(f.control().gives ? "tardis_rb.console.line" : "tardis_rb.console.label"), DIM);
            box(f.name(), Component.translatable("tardis_rb.wire.line", line + 1));
            swatches = rowY;
            rowY += 32;
            button(Component.translatable("tardis_rb.control.off"), this::remove, "tardis_rb.console.off.tip");
            rowY += 2;
            text(Component.translatable(f.control().gives ? "tardis_rb.console.goes" : "tardis_rb.console.shows"), BRASS);
            choicesAt = rowY + 2;
        } else if (l != null) {
            text(Component.translatable("tardis_rb.console.a_label").withStyle(ChatFormatting.BOLD), BRASS);
            text(Component.translatable("tardis_rb.console.a_label.tip"), INK);
            rowY += 3;
            box(l.text(), Component.translatable("tardis_rb.console.a_label"));
            swatches = rowY;
            rowY += 32;
            text(Component.translatable("tardis_rb.console.size"), DIM);
            for (int i = 0; i < 2; i++) {
                double by = i == 0 ? 1 / 1.2 : 1.2;
                addRenderableWidget(Button.builder(Component.literal(i == 0 ? "-" : "+"), b -> resize(by))
                        .bounds(width - SIDE + 7 + i * 65, rowY, 61, 16).build());
            }
            rowY += 22;
            button(Component.translatable("tardis_rb.console.unlabel"), this::remove, null);
        } else {
            text(Component.translatable("tardis_rb.console.help"), BRASS);
            for (int i = 1; i <= 4; i++) {
                rowY += 3;
                text(Component.translatable("tardis_rb.console.help." + i), INK);
            }
            rowY += 6;
            int[] all = {common()};
            button(Component.translatable("tardis_rb.console.wires", side(all[0])), () -> {
                send(Op.OUTLETS, 0, 0, 0, 0, next(common()), "");
                again = 4;
            }, "tardis_rb.console.wires.tip");
            button(Component.translatable("tardis_rb.console.bus", side(desk.busSide())), () -> {
                send(Op.EXIT, 0, 0, 0, 0, next(desk.busSide()), "");
                again = 4;
            }, "tardis_rb.console.bus.tip");
        }
        addRenderableWidget(Button.builder(Component.translatable("tardis_rb.console.add"), b -> {
            say();
            placing = null;
            newLabel = true;
        }).bounds(6, height - 22, TRAY - 12, 16).tooltip(Tooltip.create(Component.translatable("tardis_rb.console.add.tip")))
                .build());
    }

    /** The side every line of this console was told to come out at, or no choice. */
    private int common() {
        List<Integer> all = desk.controls().stream().map(f -> f.outlet() < 0 ? -1 : f.outlet() / DeskBlockEntity.PLACES)
                .distinct().toList();
        return all.size() == 1 ? all.get(0) : DeskBlockEntity.AUTO;
    }

    /** Frames until the side is made again, for what the server was just asked. */
    private int again;
    private boolean newLabel;

    private void resize(double by) {
        Label l = pickedLabel();
        if (l != null) {
            write(label, new Label(l.x(), l.y(), l.size() * by, l.color(), name == null ? l.text() : name.getValue()));
        }
    }

    private void remove() {
        if (picked() != null) {
            PacketDistributor.sendToServer(new WiringNet.Label(desk.getBlockPos(), line, "", 0, true));
        } else if (pickedLabel() != null) {
            send(Op.UNLABEL, label, 0, 0);
        } else {
            return;
        }
        name = null;
        sound(0.7F);
        line = -1;
        label = -1;
        rebuildWidgets();
    }

    private void paint(int color) {
        Fitted f = picked();
        Label l = pickedLabel();
        if (f != null) {
            String n = name == null ? f.name() : name.getValue();
            PacketDistributor.sendToServer(new WiringNet.Label(desk.getBlockPos(), line, n, color, false));
            sent = n;
        } else if (l != null) {
            write(label, new Label(l.x(), l.y(), l.size(), color, name == null ? l.text() : name.getValue()));
            sent = name == null ? sent : name.getValue();
        }
    }

    private int swatchAt(double mx, double my) {
        int i = (int) Math.floor((mx - (width - SIDE + 7)) / 15) + 8 * (int) Math.floor((my - swatches) / 14);
        return swatches >= 0 && mx >= width - SIDE + 7 && mx < width - SIDE + 7 + 120 && my >= swatches
                && my < swatches + 28 ? i : -1;
    }

    private int choiceAt(double mx, double my) {
        int i = (int) Math.floor((my - choicesAt) / CHOICE) + choiceScroll;
        return picked() != null && mx >= width - SIDE + 5 && my >= choicesAt && my < height - 4 && i < choices.size() ? i : -1;
    }

    // ------------------------------------------------------------------ the tray

    private int count(Control c) {
        return minecraft.player.hasInfiniteMaterials() ? Integer.MAX_VALUE
                : minecraft.player.getInventory().countItem(Wiring.control(c));
    }

    private static Control trayAt(double mx, double my) {
        int i = (int) Math.floor((my - TOP - 16) / ROW);
        return mx < TRAY - 1 && my >= TOP + 16 && i < Control.values().length ? Control.values()[i] : null;
    }

    // ------------------------------------------------------------------ mouse and keys

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        GuiEventListener was = getFocused();
        if (super.mouseClicked(mx, my, button)) {
            return true;
        }
        if (was != null) {
            setFocused(null);
            say();
        }
        moved = false;
        grabX = mx;
        grabY = my;
        if (button == GLFW.GLFW_MOUSE_BUTTON_RIGHT) {
            if (placing != null || newLabel) {
                drop();
                return true;
            }
        }
        if (mx < TRAY) {
            Control c = trayAt(mx, my);
            newLabel = false;
            placing = c != null && count(c) > 0 ? c : null;
            if (c != null && placing == null) {
                note(Component.translatable("tardis_rb.console.none", c.title()));
            }
            sound(1.2F);
            return true;
        }
        if (mx >= width - SIDE) {
            int s = swatchAt(mx, my);
            int c = choiceAt(mx, my);
            if (s >= 0) {
                paint(s);
            } else if (c >= 0) {
                say();
                ask(Optional.of(choices.get(c).end()));
                sound(1.4F);
            }
            return true;
        }
        Outlet o = outletAt(mx, my, 7);
        if (o != null && out(o) != null) {
            pulled = o;
            pick(o.desk(), out(o).line(), -1);
            return true;
        }
        DeskBlockEntity d = deskAt(mx, my);
        if (d == null) {
            drop();
            pick(desk, -1, -1);
            return true;
        }
        double[] p = on(d, mx, my);
        if (newLabel) {
            newLabel = false;
            pick(d, -1, d.labels().size());
            writing = true;
            write(-1, new Label(p[0], p[1], 1.6, 0, Component.translatable("tardis_rb.console.a_label").getString()));
            sound(1);
            return true;
        }
        if (placing != null) {
            put(d, p);
            return true;
        }
        int l = labelAt(d, p[0], p[1]);
        Fitted f = d.at(p[0], p[1]);
        if (l >= 0) {
            lifted = d.labels().get(l);
            pick(d, -1, l);
        } else {
            held = f;
            pick(d, f == null ? -1 : f.line(), -1);
        }
        return true;
    }

    private void put(DeskBlockEntity d, double[] p) {
        int[] s = slot(placing, p[0], p[1]);
        if (!d.free(placing, s[0], s[1], null)) {
            note(Component.translatable("tardis_rb.desk.no_room"));
            sound(0.5F);
            return;
        }
        desk = d;
        send(Op.FIT, placing.ordinal(), s[0], s[1]);
        if (!hasShiftDown() || count(placing) <= 1) {
            placing = null;
        }
    }

    private void drop() {
        placing = null;
        newLabel = false;
        held = null;
        lifted = null;
        pulled = null;
    }

    @Override
    public boolean mouseDragged(double mx, double my, int button, double dx, double dy) {
        moved |= Math.abs(mx - grabX) + Math.abs(my - grabY) > 3;
        return super.mouseDragged(mx, my, button, dx, dy);
    }

    @Override
    public boolean mouseReleased(double mx, double my, int button) {
        boolean used = super.mouseReleased(mx, my, button);
        if (!moved) {
            held = null;
            lifted = null;
            pulled = null;
            return used;
        }
        DeskBlockEntity over = deskAt(mx, my);
        double[] p = on(desk, mx, my);
        if (placing != null) {
            if (over != null) {
                put(over, on(over, mx, my));
            }
            placing = null;
        } else if (held != null) {
            if (mx < TRAY) {
                remove();
            } else if (over == desk) {
                int[] s = heldSlot(mx, my);
                if (desk.free(held.control(), s[0], s[1], held)) {
                    send(Op.MOVE, held.line(), s[0], s[1]);
                    sound(1);
                } else {
                    note(Component.translatable("tardis_rb.desk.no_room"));
                }
            } else if (over != null) {
                note(Component.translatable("tardis_rb.console.other"));
            }
        } else if (lifted != null) {
            if (mx < TRAY) {
                remove();
            } else {
                double[] g = on(desk, grabX, grabY);
                write(label, new Label(lifted.x() + p[0] - g[0], lifted.y() + p[1] - g[1], lifted.size(), lifted.color(),
                        lifted.text()));
            }
        } else if (pulled != null) {
            Outlet o = outletAt(mx, my, 12);
            if (o != null && o.desk() == desk) {
                send(Op.OUTLET, line, 0, 0, 0, o.at(), "");
                sound(1.5F);
            }
        }
        held = null;
        lifted = null;
        pulled = null;
        return used;
    }

    private int[] heldSlot(double mx, double my) {
        double[] p = on(desk, mx, my);
        double[] g = on(desk, grabX, grabY);
        return slot(held.control(), (held.x() + held.control().w / 2.0) * DeskBlock.WIDE + p[0] - g[0],
                (held.y() + held.control().h / 2.0) * DeskBlock.HIGH + p[1] - g[1]);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double sx, double sy) {
        if (mx >= width - SIDE) {
            int fit = Math.max(1, (height - 4 - choicesAt) / CHOICE);
            choiceScroll = Mth.clamp(choiceScroll - (int) Math.signum(sy), 0, Math.max(0, choices.size() - fit));
        } else if (pickedLabel() != null) {
            resize(sy > 0 ? 1.1 : 1 / 1.1);
        }
        return true;
    }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        if (getFocused() instanceof EditBox && key != GLFW.GLFW_KEY_ESCAPE) {
            if (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER) {
                setFocused(null);
                say();
                return true;
            }
            return super.keyPressed(key, scan, mods);
        }
        if (key == GLFW.GLFW_KEY_ESCAPE && (placing != null || newLabel)) {
            drop();
            return true;
        }
        if (key == GLFW.GLFW_KEY_DELETE || key == GLFW.GLFW_KEY_BACKSPACE) {
            remove();
            return true;
        }
        if (minecraft.options.keyInventory.matches(key, scan)) {
            onClose();
            return true;
        }
        return super.keyPressed(key, scan, mods);
    }

    @Override
    public void onClose() {
        say();
        super.onClose();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    // ------------------------------------------------------------------ drawing

    @Override
    public void renderBackground(GuiGraphics g, int mx, int my, float partial) {
        g.fill(0, 0, width, height, BACK);
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float partial) {
        if (again > 0 && --again == 0 && picked() == null && pickedLabel() == null) {
            rebuildWidgets();
        }
        renderBackground(g, mx, my, partial);
        renderOutlets(g, mx, my);
        renderConsoles(g, mx, my);
        renderTray(g, mx, my);
        renderSide(g, mx, my);
        g.fill(0, 0, width, TOP, PANEL);
        g.fill(0, TOP - 1, width, TOP, EDGE);
        g.drawString(font, title, 6, 8, BRASS, false);
        int[] used = desk.used();
        g.drawString(font, Component.translatable("tardis_rb.console.lines", used[1], used[2]), 14 + font.width(title), 8,
                INK, false);
        for (var w : renderables) {
            w.render(g, mx, my, partial);
        }
        if (noteTicks > 0) {
            int w = font.width(note);
            int x = TRAY + (width - TRAY - SIDE - w) / 2;
            g.fill(x - 6, height - 20, x + w + 6, height - 5, 0xE0201C24);
            g.drawString(font, note, x, height - 16, AMBER, false);
        }
        renderTips(g, mx, my);
    }

    /** The consoles, with the same drawing as in the world. */
    private void renderConsoles(GuiGraphics g, int mx, int my) {
        List<DeskBlockEntity> all = row();
        double u = unit();
        double y = top();
        for (int i = 0; i < all.size(); i++) {
            DeskBlockEntity d = all.get(i);
            String finish = BuiltInRegistries.BLOCK.getKey(d.getBlockState().getBlock()).getPath();
            int tint = finish.endsWith("oak") ? 0xFFB08A55 : finish.endsWith("iron") ? 0xFFB4B2B0 : 0xFFB07A4C;
            int up = (int) (y - DeskBlock.TOP * u);
            if (d == desk) {
                g.renderOutline((int) left(i) - 1, up - 1, (int) (16 * u) + 2, (int) (length() * u) + 2, BRASS);
            }
            easel(g, left(i), y, u, 0, e -> {
                e.box(Boxes.Skin.CASE, 0, -DeskBlock.TOP, 16, length() - DeskBlock.TOP, -1, 0, tint);
                for (int cx = 0; cx < DeskBlock.COLUMNS; cx++) {
                    for (int cy = 0; cy < DeskBlock.ROWS; cy++) {
                        if (d.free(Control.SWITCH, cx, cy, null)) {
                            double gap = DeskBlock.GAP;
                            e.box(Boxes.Skin.PLAIN, cx * DeskBlock.WIDE + gap, cy * DeskBlock.HIGH + gap, (cx + 1)
                                    * DeskBlock.WIDE - gap, (cy + 1) * DeskBlock.HIGH - gap, 0, 0.02, 0xFF3A342E);
                        }
                    }
                }
                DeskRenderer.surface(e, d, moved ? held : null, moved ? lifted : null);
            });
        }
        Fitted f = picked();
        Label l = pickedLabel();
        int at = Math.max(0, all.indexOf(desk));
        if (f != null && !(moved && held != null)) {
            frame(g, at, f.x() * DeskBlock.WIDE, f.y() * DeskBlock.HIGH, (f.x() + f.control().w) * DeskBlock.WIDE,
                    (f.y() + f.control().h) * DeskBlock.HIGH, 0xFFFFFFFF);
        } else if (l != null && !(moved && lifted != null)) {
            frame(g, at, l.x() - wide(l) / 2 - 0.3, l.y() - l.size() / 2 - 0.3, l.x() + wide(l) / 2 + 0.3,
                    l.y() + l.size() / 2 + 0.3, 0xFFFFFFFF);
        }
        DeskBlockEntity over = deskAt(mx, my);
        if (moved && held != null && over == desk || placing != null && over != null) {
            Control c = placing != null ? placing : held.control();
            int[] s = placing != null ? slot(c, on(over, mx, my)[0], on(over, mx, my)[1]) : heldSlot(mx, my);
            boolean ok = over.free(c, s[0], s[1], placing != null ? null : held);
            int i = all.indexOf(over);
            Fitted ghost = new Fitted(0, c, s[0], s[1], "", placing != null ? 7 : held.color(), placing != null ? 0
                    : held.value(), false, DeskBlockEntity.AUTO);
            easel(g, left(i), y, u, 60, e -> DeskRenderer.draw(e, ghost, Double.isNaN(ghost.value()) ? 0 : ghost.value()));
            frame(g, i, s[0] * DeskBlock.WIDE, s[1] * DeskBlock.HIGH, (s[0] + c.w) * DeskBlock.WIDE,
                    (s[1] + c.h) * DeskBlock.HIGH, ok ? GOOD : 0xFFE5484D);
        } else if (moved && lifted != null) {
            double[] p = on(desk, mx, my);
            double[] q = on(desk, grabX, grabY);
            easel(g, left(at), y, u, 60, e -> DeskRenderer.label(e, new Label(lifted.x() + p[0] - q[0], lifted.y() + p[1]
                    - q[1], lifted.size(), lifted.color(), lifted.text()), true));
        } else if (newLabel) {
            g.drawString(font, Component.translatable("tardis_rb.console.a_label"), mx + 6, my - 4, INK);
        }
    }

    private void frame(GuiGraphics g, int i, double x0, double y0, double x1, double y1, int color) {
        double u = unit();
        int x = (int) (left(i) + x0 * u);
        int y = (int) (top() + y0 * u);
        g.pose().pushPose();
        g.pose().translate(0, 0, 150);
        g.renderOutline(x, y, (int) ((x1 - x0) * u), (int) ((y1 - y0) * u), color);
        g.pose().popPose();
    }

    /** Draws on a surface that lies flat on the screen, with its first slot's corner at a point. */
    private void easel(GuiGraphics g, double x, double y, double unit, double z, java.util.function.Consumer<Easel> draw) {
        g.flush();
        g.pose().pushPose();
        g.pose().translate(x, y, 20 + z);
        g.pose().scale((float) (16 * unit), (float) (16 * unit), (float) (-16 * unit));
        Easel e = new Easel(g.pose(), g.bufferSource(), font, LightTexture.FULL_BRIGHT, Vec3.ZERO, new Vec3(1, 0, 0),
                new Vec3(0, 1, 0));
        draw.accept(e);
        e.done(true);
        g.pose().popPose();
        g.flush();
    }

    private void renderOutlets(GuiGraphics g, int mx, int my) {
        Side last = null;
        DeskBlockEntity of = null;
        for (Outlet o : outlets()) {
            boolean open = o.desk().open(o.side());
            if (o.side() != last || o.desk() != of) {
                last = o.side();
                of = o.desk();
                Component t = side(o.side().ordinal());
                int w = (int) (font.width(t) * 0.75);
                g.pose().pushPose();
                boolean flat = o.side() != Side.LEFT && o.side() != Side.RIGHT;
                boolean first = row().indexOf(o.desk()) == 0;
                if (!flat || first) {
                    g.pose().translate(flat ? o.x() - 14 - w : o.side() == Side.LEFT ? o.x() - w - 8 : o.x() + 9,
                            flat ? o.y() - 3 : top() + length() * unit() / 2 - DeskBlock.TOP * unit() - 3, 0);
                    g.pose().scale(0.75F, 0.75F, 1);
                    g.drawString(font, t, 0, 0, open ? DIM : 0xFF5A544C, false);
                }
                g.pose().popPose();
            }
            Fitted f = out(o);
            int r = SOCKET / 2;
            boolean mine = f != null && o.desk() == desk && f.line() == line;
            g.fill(o.x() - r - 1, o.y() - r - 1, o.x() + r + 1, o.y() + r + 1, mine ? 0xFFFFFFFF : open ? EDGE : 0xFF2C2620);
            g.fill(o.x() - r, o.y() - r, o.x() + r, o.y() + r, f == null || moved && pulled != null && mine ? 0xFF0C0A0E
                    : WireLook.rgb(f.color()));
        }
        Fitted f = picked();
        if (moved && pulled != null && f != null) {
            Outlet to = outletAt(mx, my, 12);
            boolean ok = to != null && to.desk() == desk && desk.open(to.side());
            int x = ok ? to.x() : mx;
            int y = ok ? to.y() : my;
            g.pose().pushPose();
            g.pose().translate(0, 0, 200);
            g.fill(x - 6, y - 6, x + 6, y + 6, ok ? GOOD : 0xFFFFFFFF);
            g.fill(x - 5, y - 5, x + 5, y + 5, WireLook.rgb(f.color()));
            g.pose().popPose();
        }
    }

    private void renderTray(GuiGraphics g, int mx, int my) {
        g.fill(0, TOP, TRAY, height, PANEL);
        g.fill(TRAY - 1, TOP, TRAY, height, EDGE);
        g.drawString(font, Component.translatable("tardis_rb.console.controls"), 6, TOP + 5, DIM, false);
        Control over = trayAt(mx, my);
        for (Control c : Control.values()) {
            int y = TOP + 16 + c.ordinal() * ROW;
            int n = count(c);
            g.fill(4, y, TRAY - 5, y + ROW - 2, c == placing ? EDGE : c == over ? HEAD : BODY);
            g.renderItem(new ItemStack(Wiring.control(c)), 7, y + 3);
            g.drawString(font, font.plainSubstrByWidth(c.title().getString(), TRAY - 34), 27, y + 3, n > 0 ? INK : 0xFF6E675E,
                    false);
            g.drawString(font, n == Integer.MAX_VALUE ? c.w + "x" + c.h : c.w + "x" + c.h + "  " + n, 27, y + 12, DIM, false);
        }
    }

    private void renderSide(GuiGraphics g, int mx, int my) {
        int x = width - SIDE;
        g.fill(x, TOP, width, height, PANEL);
        g.fill(x, TOP, x + 1, height, EDGE);
        for (Object[] t : texts) {
            g.drawString(font, (FormattedCharSequence) t[0], (int) t[1], (int) t[2], (int) t[3], false);
        }
        Fitted f = picked();
        Label l = pickedLabel();
        if (swatches >= 0 && (f != null || l != null)) {
            int now = f != null ? f.color() : l.color();
            for (int i = 0; i < 16; i++) {
                int sx = x + 7 + i % 8 * 15;
                int sy = swatches + i / 8 * 14;
                g.fill(sx, sy, sx + 13, sy + 12, i == now ? 0xFFFFFFFF : i == swatchAt(mx, my) ? BRASS : 0xFF000000);
                g.fill(sx + 1, sy + 1, sx + 12, sy + 11, WireLook.rgb(i));
            }
        }
        if (f == null) {
            return;
        }
        if (choices.isEmpty()) {
            int y = choicesAt;
            for (FormattedCharSequence s : font.split(Component.translatable(asked ? "tardis_rb.console.no_bus"
                    : "tardis_rb.console.asking"), SIDE - 14)) {
                g.drawString(font, s, x + 7, y, DIM, false);
                y += 10;
            }
        }
        int over = choiceAt(mx, my);
        for (int i = choiceScroll; i < choices.size(); i++) {
            int y = choicesAt + (i - choiceScroll) * CHOICE;
            if (y + CHOICE > height - 2) {
                break;
            }
            WireNet.Choice c = choices.get(i);
            g.fill(x + 5, y, width - 5, y + CHOICE - 2, i == over ? HEAD : BODY);
            g.fill(x + 8, y + 5, x + 17, y + 14, c.on() ? GOOD : 0xFF000000);
            g.fill(x + 9, y + 6, x + 16, y + 13, c.on() ? 0xFF2F7A2F : 0xFF1A171D);
            g.drawString(font, font.plainSubstrByWidth(c.name().getString(), SIDE - 32), x + 21, y + 2, c.taken() ? DIM : INK,
                    false);
            g.pose().pushPose();
            g.pose().translate(x + 21, y + 12, 0);
            g.pose().scale(0.7F, 0.7F, 1);
            g.drawString(font, c.taken() ? Component.translatable("tardis_rb.console.taken", c.machine()) : c.machine(), 0, 0,
                    DIM, false);
            g.pose().popPose();
        }
    }

    private void renderTips(GuiGraphics g, int mx, int my) {
        if (moved && (held != null || lifted != null || pulled != null) || placing != null) {
            return;
        }
        Control c = trayAt(mx, my);
        if (c != null) {
            g.renderComponentTooltip(font, List.of(c.title(), Component.translatable("tardis_rb.fitting."
                    + c.getSerializedName()).withStyle(ChatFormatting.GRAY)), mx, my);
            return;
        }
        int s = swatchAt(mx, my);
        if (s >= 0) {
            g.renderTooltip(font, Component.translatable("color.minecraft." + DyeColor.byId(s).getName()), mx, my);
            return;
        }
        Outlet o = mx < width - SIDE ? outletAt(mx, my, 7) : null;
        if (o != null) {
            Fitted f = out(o);
            List<Component> l = new ArrayList<>();
            if (f != null) {
                l.add(f.title());
                l.add(Component.translatable("tardis_rb.console.outlet").withStyle(ChatFormatting.GRAY));
            } else {
                l.add(side(o.side().ordinal()));
            }
            if (!o.desk().open(o.side())) {
                l.add(Component.translatable("tardis_rb.console.blocked").withStyle(ChatFormatting.GOLD));
            }
            g.renderComponentTooltip(font, l, mx, my);
            return;
        }
        DeskBlockEntity d = mx < width - SIDE && mx >= TRAY ? deskAt(mx, my) : null;
        Fitted f = d == null ? null : d.at(on(d, mx, my)[0], on(d, mx, my)[1]);
        if (f != null) {
            g.renderComponentTooltip(font, List.of(f.title(), f.control().title().copy().withStyle(ChatFormatting.GRAY)),
                    mx, my);
        }
    }
}
