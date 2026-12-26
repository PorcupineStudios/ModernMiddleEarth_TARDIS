package com.porcupinestudios.tardisrb.wiring;

import com.mojang.serialization.Codec;
import com.porcupinestudios.ringbearer.api.logic.LogicTuning;
import com.porcupinestudios.ringbearer.api.logic.Signal;
import com.porcupinestudios.ringbearer.api.logic.SignalPorts;
import com.porcupinestudios.tardisrb.TardisRB;
import com.porcupinestudios.tardisrb.net.WiringNet;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;

/**
 * Every wire of one world. Each tick a wire whose ends are loaded carries its output's value to its input, and only
 * when it changed. A wire whose way is built over, or whose floor is taken away, finds a new way; with none left, or
 * with an end gone, it is cut and its input told there is no signal.
 */
public final class WireNet extends SavedData {
    private static final String NAME = "tardis_rb_wires";
    private static final int VERSION = 1;
    /** How often a wire checks that both its machines still stand, in ticks. */
    private static final int CHECK = 20;

    /** A wire and what it carries right now. */
    private static final class Live {
        Wire wire;
        double value = Signal.NONE;
        /** False until the first write after loading, so inputs always get their value once. */
        boolean told;

        Live(Wire w) {
            wire = w;
        }
    }

    private final Map<Integer, Live> wires = new LinkedHashMap<>();
    /** Blocks that matter to a wire (it lies in them or on them) and the wires they matter to. */
    private final Map<BlockPos, Set<Integer>> along = new HashMap<>();
    private final Set<Integer> disturbed = new HashSet<>();
    private final Map<Integer, Double> news = new HashMap<>();
    private int nextId = 1;
    private long ticks;

    public static WireNet get(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(new Factory<>(WireNet::new, WireNet::load), NAME);
    }

    public static void register() {
        NeoForge.EVENT_BUS.addListener((LevelTickEvent.Post e) -> {
            if (e.getLevel() instanceof ServerLevel level) {
                get(level).tick(level);
            }
        });
        NeoForge.EVENT_BUS.addListener((BlockEvent.NeighborNotifyEvent e) -> {
            if (e.getLevel() instanceof ServerLevel level) {
                get(level).changed(e.getPos());
            }
        });
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedInEvent e) -> sendAll(e.getEntity()));
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerChangedDimensionEvent e) -> sendAll(e.getEntity()));
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerRespawnEvent e) -> sendAll(e.getEntity()));
    }

    private static void sendAll(net.minecraft.world.entity.player.Player player) {
        if (player instanceof ServerPlayer sp) {
            WireNet net = get(sp.serverLevel());
            WiringNet.sendWires(sp, true, net.wires.values().stream().map(l -> l.wire).toList(), List.of());
            Map<Integer, Double> now = new HashMap<>();
            net.wires.forEach((id, l) -> now.put(id, l.value));
            WiringNet.sendValues(sp, now);
        }
    }

    // ------------------------------------------------------------------ building

    public Collection<Wire> wires() {
        return wires.values().stream().map(l -> l.wire).toList();
    }

    public Optional<Wire> into(End to) {
        return wires.values().stream().map(l -> l.wire).filter(w -> w.to().equals(to)).findFirst();
    }

    public double value(int id) {
        Live l = wires.get(id);
        return l == null ? Signal.NONE : l.value;
    }

    /** What stops a wire from being laid, in words for the player; empty when it was laid. */
    public Optional<Component> lay(ServerLevel level, End from, End to, int color, List<BlockPos> via) {
        SignalPorts a = Ports.of(level, from.pos());
        SignalPorts b = Ports.of(level, to.pos());
        SignalPorts.Port out = a == null ? null : a.port(from.port());
        SignalPorts.Port in = b == null ? null : b.port(to.port());
        if (out == null || in == null || !out.output() || in.output()) {
            return Optional.of(Component.translatable("tardis_rb.wire.no_port"));
        }
        if (!in.kind().takes(strand(out))) {
            return Optional.of(Component.translatable("tardis_rb.wire.wrong_kind", in.name(),
                    Component.translatable("logic.kind." + in.kind().getSerializedName()),
                    Component.translatable("logic.kind." + out.kind().getSerializedName())));
        }
        if (into(to).isPresent()) {
            return Optional.of(Component.translatable("tardis_rb.wire.taken", in.name()));
        }
        Optional<WirePath.Laid> way = WirePath.find(level, from.pos(), out, to.pos(), in, via,
                new WirePath.Lanes(wires(), w -> line(level, w)), LogicTuning.get().wireReach());
        if (way.isEmpty()) {
            return Optional.of(Component.translatable("tardis_rb.wire.no_way", LogicTuning.get().wireReach()));
        }
        Wire w = new Wire(nextId++, from, to, strand(out), color,
                way.get().lane(), way.get().path(), List.copyOf(via));
        put(new Live(w));
        b.wired(to.port(), w.kind());
        WiringNet.sendWires(level, List.of(w), List.of());
        setDirty();
        return Optional.empty();
    }

    /** A wire's corners from port to port, or null while one of its machines isn't there. */
    public static List<Vec3> line(Level level, Wire w) {
        if (!level.isLoaded(w.from().pos()) || !level.isLoaded(w.to().pos())) {
            return null;
        }
        SignalPorts a = Ports.of(level, w.from().pos());
        SignalPorts b = Ports.of(level, w.to().pos());
        SignalPorts.Port out = a == null ? null : a.port(w.from().port());
        SignalPorts.Port in = b == null ? null : b.port(w.to().port());
        return out == null || in == null ? null
                : WirePath.line(w.path(), w.lane(), w.from().pos(), out, w.to().pos(), in);
    }

    /** Takes away every wire on one port; returns how many. */
    public int cut(ServerLevel level, End end) {
        List<Integer> gone = wires.values().stream().map(l -> l.wire).filter(w -> w.from().equals(end)
                || w.to().equals(end)).map(Wire::id).toList();
        gone.forEach(id -> cut(level, id));
        return gone.size();
    }

    public void cut(ServerLevel level, int id) {
        Live l = wires.remove(id);
        if (l == null) {
            return;
        }
        along.values().forEach(s -> s.remove(id));
        along.values().removeIf(Set::isEmpty);
        news.remove(id);
        if (level.isLoaded(l.wire.to().pos())) {
            SignalPorts to = Ports.of(level, l.wire.to().pos());
            SignalPorts.Port in = to == null ? null : to.port(l.wire.to().port());
            if (in != null && !in.keeps()) {
                to.write(in.id(), Signal.NONE);
            }
        }
        WiringNet.sendWires(level, List.of(), List.of(id));
        setDirty();
    }

    private void put(Live l) {
        wires.put(l.wire.id(), l);
        for (Wire.Step s : l.wire.path()) {
            along.computeIfAbsent(s.cell(), k -> new HashSet<>()).add(l.wire.id());
            along.computeIfAbsent(s.cell().relative(s.face()), k -> new HashSet<>()).add(l.wire.id());
        }
    }

    // ------------------------------------------------------------------ running

    private void changed(BlockPos pos) {
        Set<Integer> near = along.get(pos);
        if (near != null) {
            disturbed.addAll(near);
        }
    }

    private void tick(ServerLevel level) {
        if (wires.isEmpty()) {
            return;
        }
        ticks++;
        if (!disturbed.isEmpty()) {
            List<Integer> check = new ArrayList<>(disturbed);
            disturbed.clear();
            check.forEach(id -> reroute(level, id));
        }
        for (Live l : new ArrayList<>(wires.values())) {
            carry(level, l);
        }
        if (ticks % 2 == 0 && !news.isEmpty()) {
            WiringNet.sendValues(level, news);
            news.clear();
        }
    }

    private void carry(ServerLevel level, Live l) {
        Wire w = l.wire;
        if (!level.isLoaded(w.from().pos()) || !level.isLoaded(w.to().pos())) {
            l.told = false;
            return;
        }
        SignalPorts from = Ports.of(level, w.from().pos());
        if ((ticks + w.id()) % CHECK == 0 || from == null) {
            if (!check(level, l)) {
                return;
            }
            w = l.wire;
        }
        double v = w.kind().clean(from.read(w.from().port()));
        if (l.told && Signal.same(v, l.value)) {
            return;
        }
        SignalPorts to = Ports.of(level, w.to().pos());
        SignalPorts.Port in = to == null ? null : to.port(w.to().port());
        if (in != null) {
            to.write(w.to().port(), w.kind().convert(v, in.kind()));
            l.value = v;
            l.told = true;
            news.put(w.id(), v);
        }
    }

    /** Both ends still there and the strand still fits them; follows its output if that changed kind. False: cut. */
    private boolean check(ServerLevel level, Live l) {
        Wire w = l.wire;
        SignalPorts from = Ports.of(level, w.from().pos());
        SignalPorts to = Ports.of(level, w.to().pos());
        SignalPorts.Port out = from == null ? null : from.port(w.from().port());
        SignalPorts.Port in = to == null ? null : to.port(w.to().port());
        if (out == null || in == null || !out.output() || in.output() || !in.kind().takes(strand(out))) {
            cut(level, w.id());
            return false;
        }
        if (strand(out) != w.kind()) {
            l.wire = new Wire(w.id(), w.from(), w.to(), strand(out), w.color(), w.lane(), w.path(), w.via());
            l.told = false;
            to.wired(w.to().port(), l.wire.kind());
            WiringNet.sendWires(level, List.of(l.wire), List.of());
            setDirty();
        }
        return true;
    }

    /** What a strand from this output is: a socket that takes anything gives numbers until it knows better. */
    static Signal strand(SignalPorts.Port out) {
        return out.kind() == Signal.ANY ? Signal.NUMBER : out.kind();
    }

    /** A machine's ports changed: its wires follow at once, or fall off if they no longer fit. */
    public void refresh(ServerLevel level, BlockPos pos) {
        for (Live l : new ArrayList<>(wires.values())) {
            if ((l.wire.from().pos().equals(pos) || l.wire.to().pos().equals(pos))
                    && level.isLoaded(l.wire.from().pos()) && level.isLoaded(l.wire.to().pos())) {
                check(level, l);
            }
        }
    }

    private void reroute(ServerLevel level, int id) {
        Live l = wires.get(id);
        if (l == null || WirePath.stands(level, l.wire.path())) {
            return;
        }
        Wire w = l.wire;
        SignalPorts a = Ports.of(level, w.from().pos());
        SignalPorts b = Ports.of(level, w.to().pos());
        SignalPorts.Port out = a == null ? null : a.port(w.from().port());
        SignalPorts.Port in = b == null ? null : b.port(w.to().port());
        Optional<WirePath.Laid> way = Optional.empty();
        List<BlockPos> via = w.via();
        if (out != null && in != null) {
            WirePath.Lanes others = new WirePath.Lanes(wires().stream().filter(x -> x.id() != id).toList(),
                    x -> line(level, x));
            way = WirePath.find(level, w.from().pos(), out, w.to().pos(), in, via, others,
                    LogicTuning.get().wireReach());
            if (way.isEmpty() && !via.isEmpty()) {
                via = List.of();
                way = WirePath.find(level, w.from().pos(), out, w.to().pos(), in, via, others,
                        LogicTuning.get().wireReach());
            }
        }
        if (way.isEmpty()) {
            cut(level, id);
            return;
        }
        along.values().forEach(s -> s.remove(id));
        along.values().removeIf(Set::isEmpty);
        l.wire = new Wire(id, w.from(), w.to(), w.kind(), w.color(), way.get().lane(), way.get().path(), via);
        put(l);
        WiringNet.sendWires(level, List.of(l.wire), List.of());
        setDirty();
    }

    // ------------------------------------------------------------------ saving

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        tag.putInt("dataVersion", VERSION);
        tag.putInt("next", nextId);
        Codec<List<Wire>> list = Wire.CODEC.listOf();
        tag.put("wires", list.encodeStart(NbtOps.INSTANCE, new ArrayList<>(wires())).getOrThrow());
        return tag;
    }

    private static WireNet load(CompoundTag tag, HolderLookup.Provider registries) {
        WireNet net = new WireNet();
        net.nextId = tag.getInt("next");
        Wire.CODEC.listOf().parse(NbtOps.INSTANCE, tag.get("wires"))
                .resultOrPartial(e -> TardisRB.LOG.error("[wiring] {}", e))
                .ifPresent(l -> l.forEach(w -> net.put(new Live(w))));
        return net;
    }
}
