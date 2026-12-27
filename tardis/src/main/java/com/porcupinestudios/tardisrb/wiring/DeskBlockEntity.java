package com.porcupinestudios.tardisrb.wiring;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.porcupinestudios.ringbearer.api.logic.Circuit;
import com.porcupinestudios.ringbearer.api.logic.LogicTuning;
import com.porcupinestudios.ringbearer.api.logic.Signal;
import com.porcupinestudios.ringbearer.api.logic.SignalPorts;
import com.porcupinestudios.tardisrb.TardisRB;
import com.porcupinestudios.tardisrb.net.WiringNet;
import java.util.ArrayList;
import java.util.List;
import java.util.function.UnaryOperator;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/** The controls on a console and what they are set to or show ({@link DeskBlock}). Each is one port. */
public final class DeskBlockEntity extends BlockEntity implements SignalPorts {
    private static final double PX = 1 / 16.0;
    private static final String LINE = "line";

    /**
     * One control: the line it is on (which never changes, so its wires stay with it), its top left slot, its value,
     * and the name and colour of the line. A control that gives a value has no name itself: {@code name} is what its
     * line is called, or empty. One that shows a value is an input, and {@code name} is its label. {@code chosen}: a
     * player picked by hand what it is joined to. {@code outlet}: where its wire comes out ({@link #AUTO}, or a
     * {@link Side} and a place along it).
     */
    public record Fitted(int line, Control control, int x, int y, String name, int color, double value, boolean chosen,
            int outlet) {
        static final Codec<Fitted> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.intRange(0, LogicTuning.LINES - 1).fieldOf("line").forGetter(Fitted::line),
                Control.CODEC.fieldOf("control").forGetter(Fitted::control),
                Codec.intRange(0, DeskBlock.COLUMNS - 1).fieldOf("x").forGetter(Fitted::x),
                Codec.intRange(0, DeskBlock.ROWS - 1).fieldOf("y").forGetter(Fitted::y),
                Codec.string(0, Circuit.LABEL).fieldOf("name").forGetter(Fitted::name),
                Codec.intRange(0, 15).optionalFieldOf("color", 0).forGetter(Fitted::color),
                Codec.STRING.xmap(DeskBlockEntity::number, d -> Double.toString(d)).optionalFieldOf("value", Signal.NONE)
                        .forGetter(Fitted::value),
                Codec.BOOL.optionalFieldOf("chosen", false).forGetter(Fitted::chosen),
                Codec.INT.optionalFieldOf("outlet", AUTO).forGetter(Fitted::outlet)).apply(i, Fitted::new));

        Fitted set(double v) {
            return new Fitted(line, control, x, y, name, color, v, chosen, outlet);
        }

        Fitted called(String n, int c) {
            return new Fitted(line, control, x, y, n, c, value, chosen, outlet);
        }

        Fitted chosen(boolean by) {
            return new Fitted(line, control, x, y, name, color, value, by, outlet);
        }

        Fitted moved(int nx, int ny) {
            return new Fitted(line, control, nx, ny, name, color, value, chosen, outlet);
        }

        Fitted out(int at) {
            return new Fitted(line, control, x, y, name, color, value, chosen, at);
        }

        /** What its line is called, or its label. */
        public Component title() {
            return name.isEmpty() ? Component.translatable("tardis_rb.wire.line", line + 1) : Component.literal(name);
        }

        boolean covers(int cx, int cy) {
            return cx >= x && cx < x + control.w && cy >= y && cy < y + control.h;
        }
    }

    /** Writing a player put on the console: its middle on the surface and how tall it is, in pixels. */
    public record Label(double x, double y, double size, int color, String text) {
        public static final double SMALLEST = 0.8;
        public static final double BIGGEST = 5;
        static final Codec<Label> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.DOUBLE.fieldOf("x").forGetter(Label::x), Codec.DOUBLE.fieldOf("y").forGetter(Label::y),
                Codec.DOUBLE.fieldOf("size").forGetter(Label::size),
                Codec.intRange(0, 15).optionalFieldOf("color", 0).forGetter(Label::color),
                Codec.string(0, Circuit.LABEL).fieldOf("text").forGetter(Label::text)).apply(i, Label::new));

        /** Kept on a surface this long, whatever was asked for. */
        Label within(double length) {
            double s = Double.isFinite(size) ? Mth.clamp(size, SMALLEST, BIGGEST) : 1.5;
            return new Label(Double.isFinite(x) ? Mth.clamp(x, 0.5, 15.5) : 8, Double.isFinite(y)
                    ? Mth.clamp(y, s / 2 - DeskBlock.TOP, length - DeskBlock.TOP - s / 2) : 4, s,
                    Math.floorMod(color, 16), text.substring(0, Math.min(text.length(), Circuit.LABEL)));
        }
    }

    /** Labels on one console. */
    public static final int LABELS = 24;

    /** Where wires can come out of a console, as someone at its front sees it. */
    public enum Side {
        BACK, FRONT, LEFT, RIGHT, BELOW, ABOVE;

        public Direction of(BlockState s) {
            return switch (this) {
                case BACK -> s.getValue(DeskBlock.FACING).getOpposite();
                case FRONT -> s.getValue(DeskBlock.FACING);
                case LEFT -> DeskBlock.right(s).getOpposite();
                case RIGHT -> DeskBlock.right(s);
                case BELOW -> Direction.DOWN;
                case ABOVE -> Direction.UP;
            };
        }

        /** A console that hangs has the wall behind it, and one that stands has its controls on top. */
        public boolean on(DeskBlock.Shape shape) {
            return shape.stands() ? this != ABOVE : this != BACK && this != FRONT;
        }
    }

    /** No choice made: the console picks a side with room. */
    public static final int AUTO = -1;
    /** Places for wires along a side; an outlet is its side times this, plus its place. */
    public static final int PLACES = 16;

    private static double number(String s) {
        try {
            return Double.parseDouble(s);
        } catch (NumberFormatException e) {
            return Signal.NONE;
        }
    }

    private List<Fitted> controls = List.of();
    private List<Label> labels = List.of();
    /** The side a bus should leave from ({@link Side}), or {@link #AUTO}. */
    private int exit = AUTO;
    private boolean news;
    private long pressed = -1;

    public DeskBlockEntity(BlockPos pos, BlockState state) {
        super(Wiring.DESK_BE.get(), pos, state);
    }

    public DeskBlock block() {
        return (DeskBlock) getBlockState().getBlock();
    }

    public List<Fitted> controls() {
        return controls;
    }

    public List<Label> labels() {
        return labels;
    }

    public int busSide() {
        return exit;
    }

    public Fitted line(int line) {
        return controls.stream().filter(f -> f.line() == line).findFirst().orElse(null);
    }

    /** The control at a point of the surface (pixels from its top left slot), or null. */
    public Fitted at(double x, double y) {
        int cx = (int) Math.floor(x / DeskBlock.WIDE);
        int cy = (int) Math.floor(y / DeskBlock.HIGH);
        return controls.stream().filter(f -> f.covers(cx, cy)).findFirst().orElse(null);
    }

    // ------------------------------------------------------------------ fitting

    /** The free place for a control nearest to a point of the surface, as its top left slot, or null. */
    public int[] place(Control c, double x, double y) {
        int[] best = null;
        double near = Double.MAX_VALUE;
        for (int cy = 0; cy + c.h <= DeskBlock.ROWS; cy++) {
            for (int cx = 0; cx + c.w <= DeskBlock.COLUMNS; cx++) {
                double dx = (cx + c.w / 2.0) * DeskBlock.WIDE - x;
                double dy = (cy + c.h / 2.0) * DeskBlock.HIGH - y;
                int px = cx;
                int py = cy;
                boolean free = controls.stream().noneMatch(f -> f.x() < px + c.w && px < f.x() + f.control().w
                        && f.y() < py + c.h && py < f.y() + f.control().h);
                if (free && dx * dx + dy * dy < near) {
                    near = dx * dx + dy * dy;
                    best = new int[] {cx, cy};
                }
            }
        }
        return best;
    }

    /** Fits a control near a point of the surface. What stops it, or null when it is on. */
    public Component fit(Control c, double x, double y) {
        if (controls.size() >= block().lines()) {
            return Component.translatable("tardis_rb.desk.full", block().lines());
        }
        int[] at = place(c, x, y);
        if (at == null) {
            return Component.translatable("tardis_rb.desk.no_room");
        }
        int line = 0;
        while (line(line) != null) {
            line++;
        }
        List<Fitted> l = new ArrayList<>(controls);
        l.add(new Fitted(line, c, at[0], at[1], c.gives ? "" : freshName(c), WireSpoolItem.COLORS[line % WireSpoolItem.COLORS.length],
                c.gives ? 0 : Signal.NONE, false, AUTO));
        change(l);
        DeskBlock.refresh(level, worldPosition);
        return null;
    }

    /** Gauge, then Gauge 2, Gauge 3: no two alike in a row of consoles, so a bus never mixes them up. */
    private String freshName(Control c) {
        String title = c.title().getString();
        for (int n = 1;; n++) {
            String name = n == 1 ? title : title + " " + n;
            if (DeskBlock.row(level, worldPosition).stream().noneMatch(p -> level.getBlockEntity(p)
                    instanceof DeskBlockEntity d && d.controls.stream().anyMatch(f -> f.name().equalsIgnoreCase(name)))) {
                return name;
            }
        }
    }

    /** Names and colours a control's line (or labels one that shows), or takes it off (it goes to the player). */
    public void edit(ServerPlayer player, int line, String name, int color, boolean off) {
        Fitted f = line(line);
        if (f == null) {
            return;
        }
        if (off) {
            change(controls.stream().filter(x -> x != f).toList());
            if (!player.hasInfiniteMaterials()) {
                player.getInventory().placeItemBackInInventory(new ItemStack(Wiring.control(f.control())));
            }
            DeskBlock.refresh(level, worldPosition);
            return;
        }
        String n = net.minecraft.util.StringUtil.filterText(name).strip();
        n = n.isEmpty() && !f.control().gives ? f.name() : n.substring(0, Math.min(n.length(), Circuit.LABEL));
        put(f.called(n, Math.floorMod(color, 16)).chosen(f.chosen() && n.equals(f.name())));
        if (color != f.color()) {
            DeskBlock.refresh(level, worldPosition);
        }
        if (!n.equals(f.name()) && level instanceof ServerLevel server) {
            WireNet.get(server).renamed(server, new End(worldPosition, LINE + line), f.title().getString());
            fullness(player);
        }
    }

    /** Fits a control out of the player's inventory on a slot (in Creative, out of nowhere). */
    public void fit(ServerPlayer player, int control, int x, int y) {
        if (control < 0 || control >= Control.values().length || !free(Control.values()[control], x, y, null)) {
            return;
        }
        Control c = Control.values()[control];
        ItemStack from = player.getInventory().items.stream().filter(i -> i.is(Wiring.control(c))).findFirst()
                .orElse(ItemStack.EMPTY);
        if (from.isEmpty() && !player.hasInfiniteMaterials()) {
            return;
        }
        Component problem = fit(c, (x + c.w / 2.0) * DeskBlock.WIDE, (y + c.h / 2.0) * DeskBlock.HIGH);
        if (problem != null) {
            WireSpoolItem.say(player, problem);
            return;
        }
        from.consume(1, player);
        WireSpoolItem.sound(level, player, 1.3F);
        fullness(player);
    }

    /** The port of a line, or null when there is no such line. */
    public End end(int line) {
        return line(line) == null ? null : new End(worldPosition, LINE + line);
    }

    /** Moves a control to other slots; false when they are not free. */
    public boolean move(int line, int x, int y) {
        Fitted f = line(line);
        if (f == null || !free(f.control(), x, y, f)) {
            return false;
        }
        put(f.moved(x, y));
        return true;
    }

    /** Whether a control would fit with its top left on this slot; {@code but} is the one being moved, or null. */
    public boolean free(Control c, int x, int y, Fitted but) {
        return x >= 0 && y >= 0 && x + c.w <= DeskBlock.COLUMNS && y + c.h <= DeskBlock.ROWS
                && controls.stream().noneMatch(f -> f != but && f.x() < x + c.w && x < f.x() + f.control().w
                && f.y() < y + c.h && y < f.y() + f.control().h);
    }

    /** Puts a label in the place of number {@code i}, or as a new one after the last; null takes it off. */
    public void label(int i, Label l) {
        List<Label> all = new ArrayList<>(labels);
        if (l == null) {
            if (i < 0 || i >= all.size()) {
                return;
            }
            all.remove(i);
        } else {
            Label n = new Label(l.x(), l.y(), l.size(), l.color(), net.minecraft.util.StringUtil.filterText(l.text()))
                    .within(block().shape().length());
            if (i >= 0 && i < all.size()) {
                all.set(i, n);
            } else if (all.size() < LABELS) {
                all.add(n);
            }
        }
        labels = List.copyOf(all);
        setChanged();
        sync();
    }

    /** Lets a line's wire out at a place along a side ({@link #AUTO}: wherever there is room). Who was there swaps. */
    public void outlet(int line, int at) {
        Fitted f = line(line);
        if (f == null || !valid(at)) {
            return;
        }
        int was = outlets().getOrDefault(line, AUTO);
        change(controls.stream().map(o -> o == f ? o.out(at) : at != AUTO && o.outlet() == at ? o.out(f.outlet() == AUTO
                ? AUTO : was) : o).toList());
        rewire(false);
    }

    /** Lets every line, and the bus, out at one side ({@link #AUTO}: any with room). */
    public void outlets(int side) {
        if (side != AUTO && !valid(side * PLACES)) {
            return;
        }
        List<Fitted> l = new ArrayList<>();
        for (Fitted f : controls) {
            l.add(f.out(side == AUTO ? AUTO : side * PLACES + l.size()));
        }
        exit = side;
        change(l);
        rewire(true);
    }

    public void exit(int side) {
        if (side == AUTO || valid(side * PLACES)) {
            exit = side;
            setChanged();
            sync();
            rewire(true);
        }
    }

    private boolean valid(int outlet) {
        return outlet == AUTO || outlet >= 0 && outlet / PLACES < Side.values().length && outlet % PLACES < places()
                && Side.values()[outlet / PLACES].on(block().shape());
    }

    private void rewire(boolean bus) {
        if (level instanceof ServerLevel server) {
            WireNet.get(server).moved(server, worldPosition, bus);
        }
    }

    /** How many wires fit along one side. */
    public int places() {
        return Mth.clamp(block().lines(), 8, PLACES);
    }

    /** Whether wires can get out at a side now: nothing stands there. */
    public boolean open(Side side) {
        return side.on(block().shape()) && (level == null || WirePath.open(level,
                worldPosition.relative(side.of(getBlockState()))));
    }

    /**
     * Where the wire of each line comes out: where the player chose, as long as that side is open, and for the others the
     * back, or whatever side is open, each at a place of its own.
     */
    public java.util.Map<Integer, Integer> outlets() {
        java.util.Map<Integer, Integer> out = new java.util.TreeMap<>();
        for (Fitted f : controls) {
            if (f.outlet() != AUTO && valid(f.outlet()) && !out.containsValue(f.outlet())
                    && open(Side.values()[f.outlet() / PLACES])) {
                out.put(f.line(), f.outlet());
            }
        }
        boolean wall = !block().shape().stands();
        Side side = wall ? Side.BELOW : open(Side.BACK) ? Side.BACK : Side.FRONT;
        for (Fitted f : controls) {
            int place = f.line() % places();
            for (int i = 0; !out.containsKey(f.line()) && i < places(); i++) {
                int at = side.ordinal() * PLACES + (place + i) % places();
                if (!out.containsValue(at)) {
                    out.put(f.line(), at);
                }
            }
        }
        return out;
    }

    /** Puts a control where it should be, as if a player had. */
    public void set(int line, double value) {
        Fitted f = line(line);
        if (f != null && !Signal.same(f.value(), value)) {
            put(f.set(value));
        }
    }

    /** Tells a player when the bus here has no line left for what they just fitted or named. */
    void fullness(Player player) {
        int over = level instanceof ServerLevel server ? WireNet.get(server).unmatched(server, worldPosition) : 0;
        if (over > 0) {
            WireSpoolItem.say(player, Component.translatable("tardis_rb.desk.bus_full", over)
                    .withStyle(ChatFormatting.GOLD));
        }
    }

    /** Lines used on this console and on all that are joined to it, and what the whole row could hold. */
    public int[] used() {
        int all = 0;
        int most = 0;
        for (BlockPos p : DeskBlock.row(level, worldPosition)) {
            if (level.getBlockEntity(p) instanceof DeskBlockEntity d) {
                all += d.controls.size();
                most += d.block().lines();
            }
        }
        return new int[] {controls.size(), all, most};
    }

    private void change(List<Fitted> l) {
        controls = List.copyOf(l);
        setChanged();
        sync();
    }

    private void put(Fitted f) {
        change(with(f.line(), x -> f));
    }

    private List<Fitted> with(int line, UnaryOperator<Fitted> by) {
        return controls.stream().map(f -> f.line() == line ? by.apply(f) : f).toList();
    }

    private void sync() {
        news = false;
        if (level != null && !level.isClientSide) {
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
        }
    }

    // ------------------------------------------------------------------ working them

    /** A click on a control, {@code at} pixels from the top left slot. Sneaking with an empty hand opens its line. */
    void use(Player player, Fitted f, double[] at) {
        double u = (at[0] / DeskBlock.WIDE - f.x()) / f.control().w;
        double v = (at[1] / DeskBlock.HIGH - f.y()) / f.control().h;
        if (player.isSecondaryUseActive() || !f.control().gives) {
            if (player instanceof ServerPlayer sp && player.mayBuild()) {
                WiringNet.openControl(sp, worldPosition, f.line());
            }
            return;
        }
        double now = f.control().use(f.value(), u, v);
        if (f.control() == Control.BUTTON) {
            pressed = level.getGameTime();
            level.scheduleTick(worldPosition, getBlockState().getBlock(), Control.PRESS);
        }
        if (!Signal.same(now, f.value())) {
            put(f.set(now));
            level.playSound(null, worldPosition, SoundEvents.LEVER_CLICK, SoundSource.BLOCKS, 0.3F,
                    f.control() == Control.LEVER || f.control() == Control.DIAL ? 1 + (float) now / 20 : now > 0 ? 1.3F
                    : 1.1F);
        }
    }

    void tick() {
        if (level.getGameTime() >= pressed + Control.PRESS && controls.stream().anyMatch(f -> f.control()
                == Control.BUTTON && Signal.on(f.value()))) {
            change(controls.stream().map(f -> f.control() == Control.BUTTON ? f.set(0) : f).toList());
            level.playSound(null, worldPosition, SoundEvents.LEVER_CLICK, SoundSource.BLOCKS, 0.2F, 0.9F);
        } else if (news) {
            sync();
        }
    }

    // ------------------------------------------------------------------ ports

    private static int index(String port) {
        try {
            return port.startsWith(LINE) ? Integer.parseInt(port.substring(LINE.length())) : -1;
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    @Override
    public List<Port> ports() {
        return controls.stream().map(this::port).toList();
    }

    /** In a row at the foot of the side its wire comes out at. */
    private Port port(Fitted f) {
        BlockState s = getBlockState();
        Vec3 back = Vec3.atLowerCornerOf(s.getValue(DeskBlock.FACING).getOpposite().getNormal());
        Vec3 right = Vec3.atLowerCornerOf(DeskBlock.right(s).getNormal());
        boolean wall = !block().shape().stands();
        int outlet = outlets().getOrDefault(f.line(), 0);
        Side side = Side.values()[outlet / PLACES];
        double along = (outlet % PLACES + 0.5) / places() - 0.5;
        Vec3 at = switch (side) {
            case BACK, FRONT -> new Vec3(0.5, 1.5 * PX, 0.5).add(right.scale(along))
                    .add(back.scale(side == Side.BACK ? 7 * PX : -7 * PX));
            // up the side of one on a wall, along the foot of one on the floor
            case LEFT, RIGHT -> new Vec3(0.5, wall ? 0.5 - along * 0.8 : 1.5 * PX, 0.5)
                    .add(right.scale(side == Side.LEFT ? -0.5 : 0.5))
                    .add(back.scale(wall ? 5.5 * PX : -along * 0.8));
            case BELOW, ABOVE -> new Vec3(0.5, side == Side.ABOVE ? 15 * PX : wall ? PX : 0, 0.5).add(right.scale(along))
                    .add(back.scale(wall ? 5.5 * PX : 0));
        };
        Direction.Axis row = side != Side.LEFT && side != Side.RIGHT ? DeskBlock.right(s).getAxis()
                : wall ? Direction.Axis.Y : s.getValue(DeskBlock.FACING).getAxis();
        return new Port(LINE + f.line(), f.title(), f.control().kind, f.control().gives, at, side.of(s), row);
    }

    @Override
    public Direction exit() {
        return exit != AUTO && valid(exit * PLACES) && open(Side.values()[exit]) ? Side.values()[exit].of(getBlockState())
                : null;
    }

    @Override
    public Port port(String id) {
        Fitted f = line(index(id));
        return f == null ? null : port(f);
    }

    @Override
    public double read(String port) {
        Fitted f = line(index(port));
        return f == null ? Signal.NONE : f.value();
    }

    @Override
    public void write(String port, double value) {
        int line = index(port);
        Fitted f = line(line);
        if (f != null && !Signal.same(f.value(), value)) {
            controls = with(line, x -> x.set(value));
            setChanged();
            if (!news && level != null) {
                news = true;
                level.scheduleTick(worldPosition, getBlockState().getBlock(), 2);
            }
        }
    }

    @Override
    public List<BlockPos> bank(BlockPos home) {
        return level == null ? List.of(home) : DeskBlock.row(level, home);
    }

    @Override
    public boolean blank(String port) {
        Fitted f = line(index(port));
        return f != null && f.name().isEmpty();
    }

    @Override
    public boolean line(String output) {
        Fitted f = line(index(output));
        return f != null && f.control().gives;
    }

    @Override
    public boolean chosen(String port) {
        Fitted f = line(index(port));
        return f != null && f.chosen();
    }

    /** A line with no name yet is called after what it goes to. */
    @Override
    public void adopt(String port, Component name, Signal kind) {
        Fitted f = line(index(port));
        String n = name.getString();
        if (f != null && f.name().isEmpty() && !n.isBlank()) {
            put(f.called(n.substring(0, Math.min(n.length(), Circuit.LABEL)), f.color()));
        }
    }

    @Override
    public void choose(String port, Component other) {
        Fitted f = line(index(port));
        if (f != null) {
            put(f.chosen(true));
            if (other != null && f.control().gives) {
                adopt(port, other, f.control().kind);
            }
        }
    }

    @Override
    public int color(String port) {
        Fitted f = line(index(port));
        return f == null ? -1 : f.color();
    }

    @Override
    public Port pointed(Vec3 at) {
        double[] p = DeskBlock.square(getBlockState(), at);
        Fitted f = at(p[0], p[1]);
        return f == null ? null : port(f);
    }

    @Override
    public Vec3 face(Port port) {
        Fitted f = line(index(port.id()));
        return f == null ? port.at() : DeskBlock.point(getBlockState(), (f.x() + f.control().w / 2.0) * DeskBlock.WIDE,
                DeskBlock.TOP + (f.y() + f.control().h / 2.0) * DeskBlock.HIGH, 1);
    }

    // ------------------------------------------------------------------ saving

    void drop() {
        controls.forEach(f -> Block.popResource(level, worldPosition, new ItemStack(Wiring.control(f.control()))));
        controls = List.of();
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        Fitted.CODEC.listOf().encodeStart(NbtOps.INSTANCE, controls)
                .resultOrPartial(e -> TardisRB.LOG.error("[wiring] can't save the console at {}: {}", worldPosition, e))
                .ifPresent(t -> tag.put("controls", t));
        Label.CODEC.listOf().encodeStart(NbtOps.INSTANCE, labels).ifSuccess(t -> tag.put("labels", t));
        tag.putInt("exit", exit);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        if (tag.contains("controls")) {
            Fitted.CODEC.listOf().parse(NbtOps.INSTANCE, tag.get("controls"))
                    .resultOrPartial(e -> TardisRB.LOG.error("[wiring] console at {}: {}", worldPosition, e))
                    .ifPresent(l -> controls = List.copyOf(l));
            labels = Label.CODEC.listOf().parse(NbtOps.INSTANCE, tag.getList("labels", 10)).result().map(List::copyOf)
                    .orElse(List.of());
            exit = tag.contains("exit") ? tag.getInt("exit") : AUTO;
        }
    }

    /** A button that was down when the world closed comes up. */
    @Override
    public void onLoad() {
        super.onLoad();
        if (level != null && !level.isClientSide && controls.stream().anyMatch(f -> f.control() == Control.BUTTON
                && Signal.on(f.value()))) {
            level.scheduleTick(worldPosition, getBlockState().getBlock(), Control.PRESS);
        }
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        CompoundTag tag = new CompoundTag();
        saveAdditional(tag, registries);
        return tag;
    }

    @Override
    public ClientboundBlockEntityDataPacket getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }
}
