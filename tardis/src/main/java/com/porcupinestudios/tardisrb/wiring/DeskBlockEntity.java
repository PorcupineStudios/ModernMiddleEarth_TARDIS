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
     * One control: the line it is on (which never changes, so its wires stay with it), its top left slot, the name on
     * it, its colour and its value.
     */
    public record Fitted(int line, Control control, int x, int y, String name, int color, double value) {
        static final Codec<Fitted> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.intRange(0, LogicTuning.LINES - 1).fieldOf("line").forGetter(Fitted::line),
                Control.CODEC.fieldOf("control").forGetter(Fitted::control),
                Codec.intRange(0, DeskBlock.COLUMNS - 1).fieldOf("x").forGetter(Fitted::x),
                Codec.intRange(0, DeskBlock.ROWS - 1).fieldOf("y").forGetter(Fitted::y),
                Codec.string(0, Circuit.LABEL).fieldOf("name").forGetter(Fitted::name),
                Codec.intRange(0, 15).optionalFieldOf("color", 0).forGetter(Fitted::color),
                Codec.STRING.xmap(DeskBlockEntity::number, d -> Double.toString(d)).optionalFieldOf("value", Signal.NONE)
                        .forGetter(Fitted::value)).apply(i, Fitted::new));

        Fitted set(double v) {
            return new Fitted(line, control, x, y, name, color, v);
        }

        Fitted called(String n, int c) {
            return new Fitted(line, control, x, y, n, c, value);
        }

        boolean covers(int cx, int cy) {
            return cx >= x && cx < x + control.w && cy >= y && cy < y + control.h;
        }
    }

    private static double number(String s) {
        try {
            return Double.parseDouble(s);
        } catch (NumberFormatException e) {
            return Signal.NONE;
        }
    }

    private List<Fitted> controls = List.of();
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
        l.add(new Fitted(line, c, at[0], at[1], freshName(c), WireSpoolItem.COLORS[line % WireSpoolItem.COLORS.length],
                c.gives ? 0 : Signal.NONE));
        change(l);
        DeskBlock.refresh(level, worldPosition);
        return null;
    }

    /** Lever, then Lever 2, Lever 3: no two alike in a row of consoles, so a bus never mixes them up. */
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

    /** Names and colours a control, or takes it off (it goes to the player). */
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
        n = n.isEmpty() ? f.name() : n.substring(0, Math.min(n.length(), Circuit.LABEL));
        put(f.called(n, Math.floorMod(color, 16)));
        if (color != f.color()) {
            DeskBlock.refresh(level, worldPosition);
        }
        if (!n.equals(f.name()) && level instanceof ServerLevel server) {
            WireNet.get(server).renamed(server, new End(worldPosition, LINE + line), f.name());
            fullness(player);
        }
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

    /** A click on a control, {@code at} pixels from the top left slot. Sneaking with an empty hand opens its label. */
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

    /** In a row at the foot of its back, or of its front when something stands right behind it. */
    private Port port(Fitted f) {
        BlockState s = getBlockState();
        Direction front = s.getValue(DeskBlock.FACING);
        Direction right = DeskBlock.right(s);
        boolean wall = !block().shape().stands();
        Direction side = wall ? Direction.DOWN : level != null && !WirePath.open(level, worldPosition.relative(
                front.getOpposite())) ? front : front.getOpposite();
        double along = (f.line() + 0.5) / Math.max(8, block().lines()) - 0.5;
        Vec3 at = new Vec3(0.5, wall ? PX : 1.5 * PX, 0.5).add(Vec3.atLowerCornerOf(right.getNormal()).scale(along))
                .add(Vec3.atLowerCornerOf((wall ? front.getOpposite() : side).getNormal()).scale(wall ? 5.5 * PX
                        : 7 * PX));
        return new Port(LINE + f.line(), Component.literal(f.name()), f.control().kind, f.control().gives, at, side,
                right.getAxis());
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
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        if (tag.contains("controls")) {
            Fitted.CODEC.listOf().parse(NbtOps.INSTANCE, tag.get("controls"))
                    .resultOrPartial(e -> TardisRB.LOG.error("[wiring] console at {}: {}", worldPosition, e))
                    .ifPresent(l -> controls = List.copyOf(l));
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
