package com.porcupinestudios.tardisrb.wiring;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.porcupinestudios.ringbearer.api.logic.Circuit;
import com.porcupinestudios.ringbearer.api.logic.LogicTuning;
import com.porcupinestudios.ringbearer.api.logic.Signal;
import com.porcupinestudios.ringbearer.api.logic.SignalPorts;
import com.porcupinestudios.tardisrb.TardisRB;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/**
 * One block of a screen ({@link DisplayBlock}): the values wired into it and which part of the joined screen it is. Each
 * block keeps its own values, so joining and parting screens moves no wires; the lower left block draws them all.
 */
public final class DisplayBlockEntity extends BlockEntity implements SignalPorts {
    private static final double PX = 1 / 16.0;
    private static final String VALUE = "value";

    /** How a value is shown. A new one needs its drawing in {@code DisplayRenderer} and a name in the lang file. */
    public enum Style implements StringRepresentable {
        NUMBER, BAR, DIAL, LIGHT;

        public static final StringRepresentable.EnumCodec<Style> CODEC = StringRepresentable.fromEnum(Style::values);

        @Override
        public String getSerializedName() {
            return name().toLowerCase(Locale.ROOT);
        }

        static Style of(Signal kind) {
            return kind == Signal.SWITCH ? LIGHT : kind == Signal.LEVEL ? DIAL : NUMBER;
        }
    }

    /**
     * One value on the screen. A bar and a dial run from {@code low} to {@code high}; from {@code warn} up (if it is a
     * number) the value shows red, and a light comes on.
     */
    public record Shown(int line, String name, Signal kind, Style style, int color, double low, double high, double warn,
            double value) {
        private static final Codec<Double> NUMBER = Codec.STRING.xmap(s -> {
            try {
                return Double.parseDouble(s);
            } catch (NumberFormatException e) {
                return Signal.NONE;
            }
        }, d -> Double.toString(d));
        static final Codec<Shown> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.intRange(0, LogicTuning.LINES - 1).fieldOf("line").forGetter(Shown::line),
                Codec.string(0, Circuit.LABEL).fieldOf("name").forGetter(Shown::name),
                Signal.CODEC.fieldOf("kind").forGetter(Shown::kind),
                Style.CODEC.fieldOf("style").forGetter(Shown::style),
                Codec.intRange(0, 15).fieldOf("color").forGetter(Shown::color),
                NUMBER.fieldOf("low").forGetter(Shown::low), NUMBER.fieldOf("high").forGetter(Shown::high),
                NUMBER.fieldOf("warn").forGetter(Shown::warn), NUMBER.fieldOf("value").forGetter(Shown::value))
                .apply(i, Shown::new));

        Shown set(double v) {
            return new Shown(line, name, kind, style, color, low, high, warn, v);
        }

        Shown of(Signal k) {
            return k == kind ? this : new Shown(line, name, k, Style.of(k), color, 0, k == Signal.SWITCH ? 1
                    : k == Signal.LEVEL ? 15 : 100, Signal.NONE, value);
        }

        Shown called(String n, int c) {
            return new Shown(line, n, kind, style, c, low, high, warn, value);
        }

        Shown look(Style s, double l, double h, double w) {
            return new Shown(line, name, kind, s, color, l, h, w, value);
        }

        /** Whether it has reached the point where it warns. */
        public boolean warns() {
            return !Signal.none(value) && !Signal.none(warn) && value >= warn;
        }

        /** Whether its light is on: at the warning point, or at anything over nothing when there is none. */
        public boolean lit() {
            return Signal.none(warn) ? value > 0 : warns();
        }

        /** How far it is from low to high, 0 to 1. */
        public double part() {
            return Signal.none(value) || high == low ? 0 : Mth.clamp((value - low) / (high - low), 0, 1);
        }
    }

    /** Where a value is drawn on the whole screen, in pixels from its top left. */
    public record Cell(BlockPos at, Shown shown, double x, double y, double w, double h) {}

    private List<Shown> values = List.of();
    private int x;
    private int y;
    private int w = 1;
    private int h = 1;
    /** On the client: goes up whenever the joined screen this is the corner of may look different. */
    private int looks;

    public DisplayBlockEntity(BlockPos pos, BlockState state) {
        super(Wiring.DISPLAY_BE.get(), pos, state);
    }

    private DisplayBlock block() {
        return (DisplayBlock) getBlockState().getBlock();
    }

    void part(int px, int py, int pw, int ph) {
        x = px;
        y = py;
        w = pw;
        h = ph;
        sync();
    }

    public boolean corner() {
        return x == 0 && y == 0;
    }

    public int width() {
        return w;
    }

    public int height() {
        return h;
    }

    public Shown line(int line) {
        return values.stream().filter(s -> s.line() == line).findFirst().orElse(null);
    }

    // ------------------------------------------------------------------ the whole screen

    private BlockPos block(int px, int py) {
        return worldPosition.relative(DisplayBlock.right(getBlockState()), px - x).above(py - y);
    }

    /** Every value on the joined screen and its place: a grid with cells as near to square as it goes. */
    public List<Cell> cells() {
        List<Cell> found = new ArrayList<>();
        for (int py = 0; py < h; py++) {
            for (int px = 0; px < w; px++) {
                BlockPos p = block(px, py);
                if (level != null && level.isLoaded(p) && level.getBlockEntity(p) instanceof DisplayBlockEntity be) {
                    be.values.forEach(s -> found.add(new Cell(p, s, 0, 0, 0, 0)));
                }
            }
        }
        int n = found.size();
        double wide = w * 16 - 2;
        double high = h * 16 - 2;
        int columns = 1;
        double best = 0;
        for (int c = 1; c <= n; c++) {
            int rows = (n + c - 1) / c;
            double size = Math.min(wide / c / 1.25, high / rows);
            if (size > best + 1e-6) {
                best = size;
                columns = c;
            }
        }
        int rows = Math.max(1, (n + columns - 1) / columns);
        List<Cell> out = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            Cell c = found.get(i);
            out.add(new Cell(c.at(), c.shown(), 1 + wide / columns * (i % columns), 1 + high / rows * (i / columns),
                    wide / columns, high / rows));
        }
        return out;
    }

    /** The value at a point of this block, or null. */
    Cell aimed(Vec3 at) {
        Vec3 right = Vec3.atLowerCornerOf(DisplayBlock.right(getBlockState()).getNormal());
        double u = (at.subtract(0.5, 0.5, 0.5).dot(right) + 0.5 + x) * 16;
        double v = (h - y - at.y) * 16;
        return cells().stream().filter(c -> u >= c.x() && u < c.x() + c.w() && v >= c.y() && v < c.y() + c.h())
                .findFirst().orElse(null);
    }

    // ------------------------------------------------------------------ changing

    private void put(int line, Shown s) {
        List<Shown> l = new ArrayList<>(values);
        l.removeIf(o -> o.line() == line);
        if (s != null) {
            l.add(s);
            l.sort(java.util.Comparator.comparingInt(Shown::line));
        }
        values = List.copyOf(l);
    }

    /** Names and colours a value, or takes it off with its wire. */
    public void edit(int line, String name, int color, boolean off) {
        Shown s = line(line);
        if (s == null || !(level instanceof ServerLevel server)) {
            return;
        }
        if (off) {
            End end = new End(worldPosition, VALUE + line);
            WireNet.get(server).into(end).ifPresent(v -> WireNet.get(server).cut(server, v.id()));
            put(line, null);
        } else {
            String n = net.minecraft.util.StringUtil.filterText(name).strip();
            put(line, s.called(n.isEmpty() ? s.name() : n.substring(0, Math.min(n.length(), Circuit.LABEL)),
                    Math.floorMod(color, 16)));
        }
        sync();
    }

    public void look(int line, Style style, double low, double high, double warn) {
        Shown s = line(line);
        if (s != null && Double.isFinite(low) && Double.isFinite(high) && !Double.isInfinite(warn)) {
            put(line, s.look(style, low, high, warn));
            sync();
        }
    }

    /** Saves it and sends all of it. A value that only changed goes by {@link DisplayNews} instead. */
    private void sync() {
        setChanged();
        if (level != null && !level.isClientSide) {
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
        }
    }

    /** What the lines whose bits are set show now. */
    java.util.Map<Integer, Double> values(long lines) {
        java.util.Map<Integer, Double> out = new java.util.HashMap<>();
        values.stream().filter(s -> (lines >> s.line() & 1) != 0).forEach(s -> out.put(s.line(), s.value()));
        return out;
    }

    /** On the client: a value from the server. */
    public void show(int line, double v) {
        Shown s = line(line);
        if (s != null && !Signal.same(s.value(), v)) {
            put(line, s.set(v));
            changed();
        }
    }

    public int looks() {
        return looks;
    }

    /** On the client: tells the block that draws the screen. */
    private void changed() {
        looks++;
        if (level != null && level.isClientSide && !corner()) {
            BlockPos c = block(0, 0);
            if (level.isLoaded(c) && level.getBlockEntity(c) instanceof DisplayBlockEntity be) {
                be.looks++;
            }
        }
    }

    @Override
    public void onLoad() {
        super.onLoad();
        changed();
    }

    // ------------------------------------------------------------------ ports

    @Override
    public BlockPos home(BlockPos clicked) {
        return block(x, 0);
    }

    @Override
    public List<BlockPos> bank(BlockPos home) {
        List<BlockPos> out = new ArrayList<>();
        for (int px = 0; px < w; px++) {
            out.add(block(px, 0));
        }
        return out;
    }

    @Override
    public List<Port> ports() {
        List<Port> out = new ArrayList<>();
        for (int i = 0; i < block().lines(); i++) {
            out.add(port(i));
        }
        return out;
    }

    private Port port(int i) {
        Direction right = DisplayBlock.right(getBlockState());
        Direction back = getBlockState().getValue(DisplayBlock.FACING).getOpposite();
        Shown s = line(i);
        Vec3 at = new Vec3(0.5, 0, 0.5).add(Vec3.atLowerCornerOf(right.getNormal())
                .scale((i + 0.5) / block().lines() - 0.5)).add(Vec3.atLowerCornerOf(back.getNormal()).scale(6.5 * PX));
        return new Port(VALUE + i, s == null || s.name().isEmpty() ? Component.translatable("tardis_rb.port.value", i + 1)
                : Component.literal(s.name()), Signal.ANY, false, at, Direction.DOWN, right.getAxis());
    }

    /** A click anywhere means the first value nobody uses yet; on a value that is shown, that one. */
    @Override
    public Port pointed(Vec3 at) {
        for (int i = 0; i < block().lines(); i++) {
            if (line(i) == null) {
                return port(i);
            }
        }
        return null;
    }

    private static int index(String port) {
        try {
            return port.startsWith(VALUE) ? Integer.parseInt(port.substring(VALUE.length())) : -1;
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    @Override
    public double read(String port) {
        return Signal.NONE;
    }

    @Override
    public void write(String port, double v) {
        Shown s = line(index(port));
        if (s != null && !Signal.same(s.value(), v)) {
            put(s.line(), s.set(v));
            if (level instanceof ServerLevel server) {
                level.blockEntityChanged(worldPosition); // saved with the chunk; neighbours needn't hear of it
                WireNet.get(server).screens().add(worldPosition, s.line());
            }
        }
    }

    @Override
    public boolean blank(String port) {
        return line(index(port)) == null;
    }

    @Override
    public void wired(String port, Signal strand) {
        int i = index(port);
        if (i < 0 || i >= block().lines()) {
            return;
        }
        Shown s = line(i);
        put(i, s == null ? new Shown(i, "", Signal.ANY, Style.NUMBER, WireSpoolItem.COLORS[i % 14], 0, 100, Signal.NONE,
                Signal.NONE).of(strand) : s.of(strand));
        sync();
    }

    @Override
    public void adopt(String port, Component name, Signal kind) {
        wired(port, kind);
        Shown s = line(index(port));
        if (s != null) {
            String n = name.getString();
            put(s.line(), s.called(n.substring(0, Math.min(n.length(), Circuit.LABEL)), s.color()));
            sync();
        }
    }

    // ------------------------------------------------------------------ saving

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putIntArray("part", new int[] {x, y, w, h});
        Shown.CODEC.listOf().encodeStart(NbtOps.INSTANCE, values)
                .resultOrPartial(e -> TardisRB.LOG.error("[wiring] can't save the screen at {}: {}", worldPosition, e))
                .ifPresent(t -> tag.put("values", t));
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        int[] p = tag.getIntArray("part");
        if (p.length == 4) {
            x = p[0];
            y = p[1];
            w = Mth.clamp(p[2], 1, DisplayBlock.WIDEST);
            h = Mth.clamp(p[3], 1, DisplayBlock.TALLEST);
        }
        if (tag.contains("values")) {
            Shown.CODEC.listOf().parse(NbtOps.INSTANCE, tag.get("values"))
                    .resultOrPartial(e -> TardisRB.LOG.error("[wiring] screen at {}: {}", worldPosition, e))
                    .ifPresent(l -> values = List.copyOf(l));
        }
        changed();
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
