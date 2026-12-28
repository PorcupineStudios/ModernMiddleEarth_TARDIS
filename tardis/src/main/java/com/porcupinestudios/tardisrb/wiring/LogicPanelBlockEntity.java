package com.porcupinestudios.tardisrb.wiring;

import com.porcupinestudios.ringbearer.api.logic.Board;
import com.porcupinestudios.ringbearer.api.logic.Circuit;
import com.porcupinestudios.ringbearer.api.logic.LogicTuning;
import com.porcupinestudios.ringbearer.api.logic.Signal;
import com.porcupinestudios.ringbearer.api.logic.SignalPorts;
import com.porcupinestudios.tardisrb.TardisRB;
import com.porcupinestudios.tardisrb.net.WiringNet;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/** A logic panel's board: runs its circuit, opens its terminals to wires and shows its values to those near it. */
public final class LogicPanelBlockEntity extends BlockEntity implements SignalPorts {
    private static final String IN = "in";
    private static final String OUT = "out";
    private static final double SEE = 32;

    private Board board = new Board(Circuit.empty(1, 1));
    private boolean fitted;
    private boolean drops = true;
    /** Who has the breadboard open, and which memory they are looking into, by its path on the board ("": none). */
    private final Map<UUID, String> watching = new HashMap<>();
    private boolean news;
    /** Players too far off to be shown the last values, who may walk up to them, have yet to get them. */
    private boolean late;

    public LogicPanelBlockEntity(BlockPos pos, BlockState state) {
        super(Wiring.PANEL_BE.get(), pos, state);
    }

    public LogicPanelBlock block() {
        return (LogicPanelBlock) getBlockState().getBlock();
    }

    public LogicTuning.Panel limits() {
        return LogicTuning.get().panel(block().size());
    }

    public Board board() {
        fit();
        return board;
    }

    public Circuit circuit() {
        return board().circuit();
    }

    /** Gives the board as many terminals as the data says, once it is known which panel this is. */
    private void fit() {
        LogicTuning.Panel p = limits();
        Circuit c = board.circuit();
        if (!fitted || c.inputs().size() != p.inputs() || c.outputs().size() != p.outputs()) {
            fitted = true;
            Circuit f = c.sound().fit(p.inputs(), p.outputs());
            if (!f.equals(c)) {
                board.set(f);
            }
        }
    }

    // ------------------------------------------------------------------ running

    static void tick(Level level, BlockPos pos, BlockState state, LogicPanelBlockEntity be) {
        be.fit();
        be.board.random(level.random);
        if (!(level instanceof ServerLevel here && WireNet.get(here).resting(here, pos)) && be.board.tick()) {
            be.news = true;
            level.blockEntityChanged(pos); // saved with the chunk; neighbours needn't hear of it
        }
        // the open screen follows closely, the board on the wall a little behind
        long t = level.getGameTime();
        if (be.news && level instanceof ServerLevel server) {
            boolean wall = (t + pos.asLong()) % 10 == 0;
            if (wall || t % 2 == 0 && !be.watching.isEmpty()) {
                be.show(server, wall);
            }
        } else if (t % 10 == 0 && !be.watching.isEmpty() && level instanceof ServerLevel server) {
            be.show(server, false);
        }
        if (be.late && (t + pos.asLong()) % 20 == 0 && level instanceof ServerLevel server) {
            be.late = false;
            double[] values = be.board.values();
            for (ServerPlayer p : server.getChunkSource().chunkMap.getPlayers(new net.minecraft.world.level.ChunkPos(pos),
                    false)) {
                if (p.distanceToSqr(Vec3.atCenterOf(pos)) >= SEE * SEE * 4) {
                    WiringNet.sendPanel(p, pos, values, new double[0]);
                }
            }
        }
    }

    private void show(ServerLevel server, boolean all) {
        watching.keySet().removeIf(id -> !(server.getPlayerByUUID(id) instanceof ServerPlayer p)
                || p.distanceToSqr(Vec3.atCenterOf(worldPosition)) > SEE * SEE);
        double[] values = board.values();
        for (ServerPlayer p : server.players()) {
            String part = watching.get(p.getUUID());
            if (part != null || all && p.distanceToSqr(Vec3.atCenterOf(worldPosition)) < SEE * SEE * 4) {
                WiringNet.sendPanel(p, worldPosition, values, part == null ? new double[0] : board.remembered(part));
            }
        }
        news &= !all;
        late |= all;
    }

    public void watch(ServerPlayer player, boolean open, String part) {
        if (open) {
            watching.put(player.getUUID(), part);
            WiringNet.sendPanel(player, worldPosition, board().values(), board.remembered(part));
        } else {
            watching.remove(player.getUUID());
        }
    }

    /**
     * Puts a player's circuit on the board, made safe and kept within the panel's limits. A circuit too big for the
     * panel is refused, unless it is no bigger than what is there (the limits may have been lowered since).
     */
    public boolean edit(Circuit sent) {
        LogicTuning.Panel p = limits();
        Circuit was = circuit();
        Circuit c = sent.sound().fit(p.inputs(), p.outputs()).pruned();
        boolean fresh = c.parts().stream().anyMatch(q -> !q.type().offered()
                && was.parts().stream().noneMatch(o -> o.id() == q.id() && o.kind().equals(q.kind())));
        if (fresh || c.cost() > p.gates() && c.cost() > was.cost()) {
            sync();
            return false;
        }
        for (int i = 0; i < c.inputs().size(); i++) {
            if (!c.inputs().get(i).name().equals(was.inputs().get(i).name())) {
                adopted.remove(i); // the player's own name now
            }
        }
        for (int i = 0; i < c.outputs().size(); i++) {
            if (!c.outputs().get(i).name().equals(was.outputs().get(i).name())) {
                adopted.remove(-1 - i);
            }
        }
        board.set(keepKinds(c, was));
        setChanged();
        sync();
        if (level instanceof ServerLevel server) {
            WireNet.get(server).refresh(server, worldPosition);
        }
        return true;
    }

    /** A terminal can't be changed to a kind that the wire on it doesn't fit; cut the wire first. */
    private Circuit keepKinds(Circuit c, Circuit was) {
        if (!(level instanceof ServerLevel server)) {
            return c;
        }
        for (Wire w : WireNet.get(server).wires()) {
            int in = w.to().pos().equals(worldPosition) ? index(w.to().port(), IN, c.inputs().size()) : -1;
            if (in >= 0 && in < was.inputs().size() && !c.inputs().get(in).kind().takes(w.kind())) {
                c = c.terminal(false, in, retyped(c.inputs().get(in), was.inputs().get(in).kind()));
            }
            int out = w.from().pos().equals(worldPosition) ? index(w.from().port(), OUT, c.outputs().size()) : -1;
            if (out >= 0 && out < was.outputs().size() && c.outputs().get(out).kind() != w.kind()) {
                SignalPorts to = Ports.of(server, w.to().pos());
                Port end = to == null ? null : to.port(w.to().port());
                if (end != null && !end.kind().takes(c.outputs().get(out).kind())) {
                    c = c.terminal(true, out, retyped(c.outputs().get(out), was.outputs().get(out).kind()));
                }
            }
        }
        return c;
    }

    private static Circuit.Terminal retyped(Circuit.Terminal t, Signal kind) {
        return t.of(kind);
    }

    private void sync() {
        if (level != null && !level.isClientSide) {
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
        }
    }

    // ------------------------------------------------------------------ ports

    /** Inputs then outputs along the bottom edge, evenly spaced, with a gap between the two groups. */
    @Override
    public List<Port> ports() {
        Circuit c = circuit();
        List<Port> out = new ArrayList<>();
        int n = c.inputs().size() + c.outputs().size();
        for (int i = 0; i < c.inputs().size(); i++) {
            out.add(port(c.inputs().get(i), false, i, i, n));
        }
        for (int i = 0; i < c.outputs().size(); i++) {
            out.add(port(c.outputs().get(i), true, i, c.inputs().size() + 1 + i, n));
        }
        return out;
    }

    @Override
    public BlockPos home(BlockPos clicked) {
        return worldPosition;
    }

    private Port port(Circuit.Terminal t, boolean output, int i, int place, int n) {
        BlockState s = getBlockState();
        Direction right = LogicPanelBlock.right(s);
        Direction back = s.getValue(LogicPanelBlock.FACING).getOpposite();
        double along = (place + 0.5) / (n + 1) * block().width();
        // home's left edge, in the middle of the frame's depth
        Vec3 at = new Vec3(0.5, 0, 0.5)
                .add(Vec3.atLowerCornerOf(right.getNormal()).scale(along - 0.5))
                .add(Vec3.atLowerCornerOf(back.getNormal()).scale(0.5 - LogicPanelBlock.DEPTH / 2));
        return new Port((output ? OUT : IN) + i, name(t, output, i), t.kind(), output, at, Direction.DOWN,
                right.getAxis(), !output && t.keeps());
    }

    public static Component name(Circuit.Terminal t, boolean output, int i) {
        return t.name().isEmpty() ? Component.translatable(output ? "tardis_rb.logic.out" : "tardis_rb.logic.in", i + 1)
                : Component.literal(t.name());
    }

    private static int index(String port, String prefix, int size) {
        if (!port.startsWith(prefix)) {
            return -1;
        }
        try {
            int i = Integer.parseInt(port.substring(prefix.length()));
            return i >= 0 && i < size ? i : -1;
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    @Override
    public double read(String port) {
        int i = index(port, OUT, circuit().outputs().size());
        return i < 0 ? Signal.NONE : board.output(i);
    }

    @Override
    public void write(String port, double value) {
        int i = index(port, IN, circuit().inputs().size());
        if (i >= 0) {
            board.input(i, value);
            news = true;
        }
    }

    /** A socket nobody has used on the board yet takes the kind of the first strand wired to it. */
    @Override
    public void wired(String port, Signal strand) {
        int i = index(port, IN, circuit().inputs().size());
        if (i >= 0 && circuit().wires().stream().noneMatch(w -> w.from() == -1 - i)) {
            Circuit.Terminal t = circuit().inputs().get(i);
            board.set(circuit().terminal(false, i, t.of(strand)));
            setChanged();
            sync();
        }
    }

    /** Sockets that got their name from a bus: free again once nothing uses them. Inputs from 0, outputs from -1 down. */
    private final java.util.Set<Integer> adopted = new java.util.TreeSet<>();

    private int socket(String port) {
        int in = index(port, IN, circuit().inputs().size());
        return in >= 0 ? in : -1 - index(port, OUT, circuit().outputs().size());
    }

    @Override
    public boolean blank(String port) {
        int i = socket(port);
        Circuit.Terminal t = i >= 0 ? circuit().inputs().get(i) : circuit().outputs().get(-1 - i);
        End end = new End(worldPosition, port);
        return (t.name().isEmpty() || adopted.contains(i))
                && circuit().wires().stream().noneMatch(w -> (i >= 0 ? w.from() == -1 - i : w.to() == i))
                && !(level instanceof ServerLevel server && WireNet.get(server).wires().stream()
                        .anyMatch(w -> w.from().equals(end) || w.to().equals(end)));
    }

    @Override
    public void adopt(String port, Component name, Signal kind) {
        int i = socket(port);
        Circuit.Terminal t = i >= 0 ? circuit().inputs().get(i) : circuit().outputs().get(-1 - i);
        String n = name.getString();
        Circuit.Terminal to = t.named(n.substring(0, Math.min(n.length(), Circuit.LABEL)));
        boolean used = circuit().wires().stream().anyMatch(w -> i >= 0 ? w.from() == -1 - i : w.to() == i);
        board.set(circuit().terminal(i < 0, i >= 0 ? i : -1 - i, used ? to : to.of(kind)));
        adopted.add(i);
        setChanged();
        sync();
    }

    // ------------------------------------------------------------------ the item

    public boolean built() {
        return !circuit().equals(Circuit.empty(circuit().inputs().size(), circuit().outputs().size()));
    }

    void keepItem(boolean keep) {
        drops = keep;
    }

    void drop() {
        if (!drops || level == null) {
            return;
        }
        drops = false;
        ItemStack stack = new ItemStack(block());
        if (built()) {
            CompoundTag tag = new CompoundTag();
            saveBoard(tag);
            CustomData.set(DataComponents.CUSTOM_DATA, stack, tag);
        }
        Block.popResource(level, worldPosition, stack);
    }

    void fromItem(ItemStack stack) {
        CompoundTag tag = stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
        if (tag.contains("circuit")) {
            loadBoard(tag);
            // the wires it had are gone, so its sockets are dark until new ones come
            for (int i = 0; i < circuit().inputs().size(); i++) {
                board.input(i, Signal.NONE);
            }
            setChanged();
            sync();
        }
    }

    // ------------------------------------------------------------------ saving and sending

    private void saveBoard(CompoundTag tag) {
        Circuit.CODEC.encodeStart(NbtOps.INSTANCE, circuit())
                .resultOrPartial(e -> TardisRB.LOG.error("[wiring] can't save the board at {}: {}", worldPosition, e))
                .ifPresent(t -> tag.put("circuit", t));
        tag.put("board", board.save());
        tag.putIntArray("adopted", adopted.stream().mapToInt(Integer::intValue).toArray());
    }

    private void loadBoard(CompoundTag tag) {
        Tag c = tag.get("circuit");
        if (c != null) {
            Circuit.CODEC.parse(NbtOps.INSTANCE, c)
                    .resultOrPartial(e -> TardisRB.LOG.error("[wiring] board at {}: {}", worldPosition, e))
                    .ifPresent(x -> {
                        Circuit sound = x.sound();
                        if (!sound.equals(board.circuit())) {
                            board.set(sound);
                        }
                    });
            board.load(tag.getCompound("board"));
            adopted.clear();
            for (int i : tag.getIntArray("adopted")) {
                adopted.add(i);
            }
            fitted = false;
        }
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        saveBoard(tag);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        loadBoard(tag);
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        CompoundTag tag = new CompoundTag();
        saveBoard(tag);
        return tag;
    }

    @Override
    public ClientboundBlockEntityDataPacket getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }
}
