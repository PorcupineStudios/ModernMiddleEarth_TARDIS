package com.porcupinestudios.tardisrb.client.wiring;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.porcupinestudios.ringbearer.api.logic.LogicTuning;
import com.porcupinestudios.ringbearer.api.logic.Signal;
import com.porcupinestudios.ringbearer.api.logic.SignalPorts;
import com.porcupinestudios.tardisrb.TardisRB;
import com.porcupinestudios.tardisrb.net.WiringNet;
import com.porcupinestudios.tardisrb.wiring.Bus;
import com.porcupinestudios.tardisrb.wiring.BusItem;
import com.porcupinestudios.tardisrb.wiring.End;
import com.porcupinestudios.tardisrb.wiring.LogicPanelBlock;
import com.porcupinestudios.tardisrb.wiring.LogicPanelBlockEntity;
import com.porcupinestudios.tardisrb.wiring.Ports;
import com.porcupinestudios.tardisrb.wiring.Wire;
import com.porcupinestudios.tardisrb.wiring.WireNet;
import com.porcupinestudios.tardisrb.wiring.WirePath;
import com.porcupinestudios.tardisrb.wiring.WireSpoolItem;
import com.porcupinestudios.tardisrb.wiring.Wiring;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.SectionPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.AddSectionGeometryEvent;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.RegisterColorHandlersEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

/**
 * Wires on the client. A cable is a row of 1 x 1 pixel boxes baked into the world's own chunk meshes, so it costs
 * nothing per frame; only the lit pixels of on/off strands that are on are drawn each frame. With the wiring tool in
 * hand, ports show their names and values and a see-through wire shows the way before it is laid.
 */
@EventBusSubscriber(modid = TardisRB.MOD_ID, value = Dist.CLIENT)
public final class WireClient {
    private static final double PX = WirePath.PX;
    private static final double HALF = PX / 2;
    private static final double SEE_LIT = 64;
    private static final int CLIP = 0xFF9A6A35;

    /** A piece of a cable inside one block. {@code lit} pieces are drawn over it while the strand is on. */
    private record Piece(double x0, double y0, double z0, double x1, double y1, double z1, int color, boolean glows,
            Boxes.Skin skin, BlockPos light) {}

    /** One cable to be seen: a loose wire, or a line of a bus with the first of the strands on it. */
    record Strand(Wire wire, List<Vec3> line, List<Piece> lit, AABB bounds) {}

    /** What one wire or one bus looks like. */
    private record Shape(List<Strand> strands, Map<Long, List<Piece>> solid) {}

    private static final Map<Integer, Wire> WIRES = new java.util.TreeMap<>();
    private static final Map<Integer, Bus> BUSES = new java.util.TreeMap<>();
    private static Map<Wire.Step, Double> lifts = Map.of();
    private static final Map<Integer, Shape> SHAPES = new HashMap<>();
    /** Wires and buses to shape: new ones, and wires whose machines aren't here yet, tried again as chunks load. */
    private static final Set<Integer> WAITING = new HashSet<>();
    private static final Map<Integer, Double> VALUES = new HashMap<>();
    /** What the chunk builders read, from their own threads: each section's pieces, replaced whole. */
    private static final Map<Long, List<Piece>> SECTIONS = new ConcurrentHashMap<>();

    private WireClient() {}

    public static void init() {
        WiringPreview.init();
        WiringNet.wiresHandler = WireClient::take;
        WiringNet.valuesHandler = v -> {
            for (int i = 0; i < Math.min(v.ids().size(), v.values().length); i++) {
                VALUES.put(v.ids().get(i), v.values()[i]);
            }
        };
        WiringNet.openHandler = p -> LogicScreen.open(p.pos());
        WiringNet.controlHandler = ControlScreen::open;
        WiringNet.choicesHandler = ConsoleScreen::choices;
        WiringNet.screensHandler = p -> p.all().forEach((pos, lines) -> {
            Minecraft mc = Minecraft.getInstance();
            if (mc.level != null && mc.level.getBlockEntity(pos)
                    instanceof com.porcupinestudios.tardisrb.wiring.DisplayBlockEntity be) {
                lines.forEach(be::show);
            }
        });
        WiringNet.panelHandler = p -> {
            Minecraft mc = Minecraft.getInstance();
            LogicPanelBlockEntity be = mc.level == null ? null : LogicPanelBlock.board(mc.level, p.pos());
            if (be != null) {
                be.board().show(p.values());
            }
            if (mc.screen instanceof LogicScreen s) {
                s.values(p);
            }
        };
    }

    // ------------------------------------------------------------------ which wires there are

    private static void take(WiringNet.Wires p) {
        if (p.all()) {
            clear();
        }
        Set<Integer> old = new HashSet<>(p.gone());
        p.buses().forEach(b -> old.add(b.id()));
        p.laid().forEach(w -> old.add(w.id()));
        boolean buses = !p.buses().isEmpty() || p.gone().stream().anyMatch(BUSES::containsKey);
        Set<Wire.Step> under = new HashSet<>();
        for (int id : old) {
            unshape(id);
            Bus b = BUSES.remove(id);
            if (b != null) {
                under.addAll(b.path());
            }
            Wire w = WIRES.remove(id);
            if (w != null) {
                w.runs().forEach(r -> WAITING.add(r.bus()));
            }
        }
        p.gone().forEach(VALUES::remove);
        for (Bus b : p.buses()) {
            BUSES.put(b.id(), b);
            WAITING.add(b.id());
            under.addAll(b.path());
        }
        for (Wire w : p.laid()) {
            WIRES.put(w.id(), w);
            if (w.runs().isEmpty()) {
                WAITING.add(w.id());
            } else {
                w.runs().forEach(r -> WAITING.add(r.bus()));
            }
        }
        if (buses) {
            lifts = WirePath.lifts(BUSES.values());
            // wires that pass over a bus step up over its casing
            WIRES.values().stream().filter(w -> w.path().stream().anyMatch(under::contains))
                    .forEach(w -> WAITING.add(w.id()));
        }
        ghostKey = null;
        shape();
    }

    private static void clear() {
        List.copyOf(SHAPES.keySet()).forEach(WireClient::unshape);
        WIRES.clear();
        BUSES.clear();
        lifts = Map.of();
        WAITING.clear();
        VALUES.clear();
        SECTIONS.clear();
        ghost = null;
    }

    private static void unshape(int id) {
        WAITING.remove(id);
        Shape s = SHAPES.remove(id);
        if (s != null) {
            s.solid.keySet().forEach(WireClient::rebuild);
        }
    }

    /** Works out the shape of every bus, and of every wire whose two machines are here. */
    private static void shape() {
        Level level = Minecraft.getInstance().level;
        if (level == null || WAITING.isEmpty()) {
            return;
        }
        for (int id : List.copyOf(WAITING)) {
            Wire w = WIRES.get(id);
            Bus b = BUSES.get(id);
            List<Vec3> line = w == null ? null : WireNet.line(level, w, lifts);
            if (w != null && line == null) {
                continue; // a block entity comes a moment after its chunk
            }
            unshape(id);
            if (w != null || b != null) {
                Shape s = w != null ? shape(w, line) : shape(b);
                SHAPES.put(id, s);
                s.solid.keySet().forEach(WireClient::rebuild);
            }
        }
    }

    // ------------------------------------------------------------------ for the inspector

    static java.util.Collection<Wire> wires() {
        return WIRES.values();
    }

    static List<Strand> strands() {
        return SHAPES.values().stream().flatMap(s -> s.strands.stream()).toList();
    }

    static double value(int id) {
        return VALUES.getOrDefault(id, Signal.NONE);
    }

    /** The cables of a wire, from its output to its input: its own, or one in each bus it goes through. */
    static List<List<Vec3>> lines(Wire w) {
        if (w.runs().isEmpty()) {
            Shape s = SHAPES.get(w.id());
            return s == null ? List.of() : List.of(s.strands.get(0).line);
        }
        List<List<Vec3>> out = new ArrayList<>();
        for (Wire.Run r : w.runs()) {
            Bus b = BUSES.get(r.bus());
            if (b != null) {
                out.add(r.back() ? b.line(r.lane()).reversed() : b.line(r.lane()));
            }
        }
        return out;
    }

    static double length(Wire w) {
        double sum = 0;
        for (List<Vec3> l : lines(w)) {
            for (int i = 0; i + 1 < l.size(); i++) {
                sum += l.get(i).distanceTo(l.get(i + 1));
            }
        }
        return sum;
    }

    private static void rebuild(long section) {
        List<Piece> all = new ArrayList<>();
        for (Shape s : SHAPES.values()) {
            all.addAll(s.solid.getOrDefault(section, List.of()));
        }
        if (all.isEmpty()) {
            SECTIONS.remove(section);
        } else {
            SECTIONS.put(section, List.copyOf(all));
        }
        LevelRenderer r = Minecraft.getInstance().levelRenderer;
        if (r != null && Minecraft.getInstance().level != null) {
            r.setSectionDirty(SectionPos.x(section), SectionPos.y(section), SectionPos.z(section));
        }
    }

    private static Shape shape(Wire w, List<Vec3> line) {
        Map<Long, List<Piece>> solid = new HashMap<>();
        Strand s = strand(w, line, solid);
        for (WirePath.Clip c : WirePath.clips(w.path(), w.lane())) {
            if (w.path().stream().noneMatch(x -> lifts.containsKey(x) && x.cell().equals(BlockPos.containing(c.at())))) {
                clip(c, solid);
            }
        }
        return new Shape(List.of(s), solid);
    }

    /** A bus: its casing, and one cable on every line that is used. */
    private static Shape shape(Bus b) {
        Map<Long, List<Piece>> solid = new HashMap<>();
        Casing.build(b, (p, q, skin, tint, cell) -> solid.computeIfAbsent(SectionPos.asLong(cell),
                k -> new ArrayList<>()).add(new Piece(Math.min(p.x, q.x), Math.min(p.y, q.y), Math.min(p.z, q.z),
                Math.max(p.x, q.x), Math.max(p.y, q.y), Math.max(p.z, q.z), tint, false, skin, cell)));
        Map<Integer, Strand> lines = new HashMap<>();
        for (Wire w : WIRES.values()) {
            int lane = w.lane(b.id());
            if (lane >= 0 && lane < b.size() && !lines.containsKey(lane)) {
                lines.put(lane, strand(w, b.line(lane), solid));
            }
        }
        return new Shape(List.copyOf(lines.values()), solid);
    }

    /** Cuts a cable's line into pixel boxes: runs of two pixels, cut again where it passes from block to block. */
    private static Strand strand(Wire w, List<Vec3> line, Map<Long, List<Piece>> solid) {
        List<Piece> lit = new ArrayList<>();
        AABB bounds = new AABB(line.get(0), line.get(0));
        double along = 0;
        for (int i = 0; i + 1 < line.size(); i++) {
            Vec3 a = line.get(i);
            Vec3 d = line.get(i + 1).subtract(a);
            double len = d.length();
            Vec3 dir = d.scale(1 / len);
            bounds = bounds.minmax(new AABB(a, line.get(i + 1)));
            double t = i == 0 ? -HALF : HALF;
            double end = len + HALF;
            while (t < end - 1e-6) {
                int run = (int) Math.floor((along + t + HALF) / (2 * PX) + 1e-6);
                double stop = Math.min(end, (run + 1) * 2 * PX - along - HALF);
                Vec3 p = a.add(dir.scale(t));
                Vec3 q = a.add(dir.scale(stop));
                BlockPos in = BlockPos.containing(p.add(q).scale(0.5));
                Direction.Axis axis = Direction.getNearest(dir).getAxis();
                double hx = axis == Direction.Axis.X ? 0 : HALF;
                double hy = axis == Direction.Axis.Y ? 0 : HALF;
                double hz = axis == Direction.Axis.Z ? 0 : HALF;
                double x0 = Math.min(p.x, q.x) - hx;
                double y0 = Math.min(p.y, q.y) - hy;
                double z0 = Math.min(p.z, q.z) - hz;
                double x1 = Math.max(p.x, q.x) + hx;
                double y1 = Math.max(p.y, q.y) + hy;
                double z1 = Math.max(p.z, q.z) + hz;
                boolean glows = w.kind() == Signal.NUMBER;
                solid.computeIfAbsent(SectionPos.asLong(in), k -> new ArrayList<>()).add(new Piece(x0, y0, z0, x1, y1,
                        z1, WireLook.run(w.color(), w.kind(), run, false), glows, null, in));
                if (w.kind() == Signal.SWITCH && (run & 1) == 1) {
                    double e = 0.002;
                    lit.add(new Piece(x0 - e, y0 - e, z0 - e, x1 + e, y1 + e, z1 + e,
                            WireLook.run(w.color(), w.kind(), run, true), true, null, in));
                }
                t = stop;
            }
            along += len;
        }
        return new Strand(w, line, lit, bounds.inflate(PX));
    }

    /** A bronze staple over the cable: two legs and a bar, one pixel along it. */
    private static void clip(WirePath.Clip c, Map<Long, List<Piece>> solid) {
        Vec3 up = Vec3.atLowerCornerOf(c.face().getOpposite().getNormal());
        Vec3 way = Vec3.atLowerCornerOf(c.along().getNormal());
        Vec3 side = up.cross(way);
        Vec3 ground = c.at().subtract(up.scale(c.height()));
        double top = c.height() + HALF;
        BlockPos in = BlockPos.containing(c.at());
        double t = PX * 0.5;
        double[][] parts = {{-HALF - t, -HALF, 0, top + t}, {HALF, HALF + t, 0, top + t}, {-HALF, HALF, top, top + t}};
        for (double[] p : parts) {
            Vec3 a = ground.add(side.scale(p[0])).add(up.scale(p[2])).add(way.scale(-HALF));
            Vec3 b = ground.add(side.scale(p[1])).add(up.scale(p[3])).add(way.scale(HALF));
            solid.computeIfAbsent(SectionPos.asLong(in), k -> new ArrayList<>()).add(new Piece(Math.min(a.x, b.x),
                    Math.min(a.y, b.y), Math.min(a.z, b.z), Math.max(a.x, b.x), Math.max(a.y, b.y),
                    Math.max(a.z, b.z), CLIP, false, null, in));
        }
    }

    // ------------------------------------------------------------------ in the world's meshes

    @SubscribeEvent
    public static void bake(AddSectionGeometryEvent event) {
        BlockPos o = event.getSectionOrigin();
        List<Piece> pieces = SECTIONS.get(SectionPos.asLong(o));
        if (pieces == null || event.getLevel() != Minecraft.getInstance().level) {
            return;
        }
        event.addRenderer(ctx -> draw(ctx.getOrCreateChunkBuffer(RenderType.solid()), ctx.getPoseStack().last(),
                ctx.getRegion(), pieces, Vec3.atLowerCornerOf(o)));
    }

    private static void draw(VertexConsumer out, PoseStack.Pose pose, BlockAndTintGetter level, List<Piece> pieces,
            Vec3 o) {
        TextureAtlasSprite tex = Boxes.sprite();
        for (Piece p : pieces) {
            int light = p.glows ? Boxes.BRIGHT : LevelRenderer.getLightColor(level, p.light);
            if (p.skin != null) {
                Boxes.skin(out, pose, p.skin, p.x0 - o.x, p.y0 - o.y, p.z0 - o.z, p.x1 - o.x, p.y1 - o.y, p.z1 - o.z,
                        p.color, light, false);
                continue;
            }
            int grain = (int) Math.floor((p.x0 + p.y0 * 3 + p.z0 * 7) * 16);
            Boxes.box(out, pose, tex, p.x0 - o.x, p.y0 - o.y, p.z0 - o.z, p.x1 - o.x, p.y1 - o.y, p.z1 - o.z, p.color,
                    light, p.glows, grain);
        }
    }

    // ------------------------------------------------------------------ each frame

    private static long tried;

    @SubscribeEvent
    public static void render(RenderLevelStageEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_BLOCK_ENTITIES || mc.level == null
                || mc.player == null) {
            return;
        }
        if (!WAITING.isEmpty() && mc.level.getGameTime() / 5 != tried) {
            tried = mc.level.getGameTime() / 5;
            shape();
        }
        Vec3 eye = event.getCamera().getPosition();
        PoseStack stack = event.getPoseStack();
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        TextureAtlasSprite tex = Boxes.sprite();
        stack.pushPose();
        stack.translate(-eye.x, -eye.y, -eye.z);
        VertexConsumer solid = buffers.getBuffer(RenderType.solid());
        for (Strand s : strands()) {
            if (s.wire.kind() == Signal.SWITCH && Signal.on(VALUES.getOrDefault(s.wire.id(), 0.0))
                    && s.bounds.distanceToSqr(eye) < SEE_LIT * SEE_LIT && event.getFrustum().isVisible(s.bounds)) {
                for (Piece p : s.lit) {
                    Boxes.box(solid, stack.last(), tex, p.x0, p.y0, p.z0, p.x1, p.y1, p.z1, p.color, Boxes.BRIGHT,
                            true, 0);
                }
            }
        }
        buffers.endBatch(RenderType.solid());
        ItemStack tool = WireSpoolItem.tool(mc.player.getMainHandItem()) ? mc.player.getMainHandItem()
                : WireSpoolItem.tool(mc.player.getOffhandItem()) ? mc.player.getOffhandItem() : ItemStack.EMPTY;
        CoverModel.see(!tool.isEmpty());
        if (!tool.isEmpty() && !mc.options.hideGui) {
            tool(mc, tool, stack, buffers, eye);
        } else {
            ghost = null;
            ghostKey = null;
        }
        stack.popPose();
    }

    // ------------------------------------------------------------------ with the wiring tool in hand

    /** The preview: worked out again only when what it joins changes. */
    private static Shape ghost;
    private static Object ghostKey;

    private static void tool(Minecraft mc, ItemStack tool, PoseStack stack, MultiBufferSource.BufferSource buffers,
            Vec3 eye) {
        WireSpoolItem.Spool s = WireSpoolItem.spool(tool);
        BusItem bus = tool.getItem() instanceof BusItem b ? b : null;
        Optional<End> start = s.startIn(mc.level);
        SignalPorts first = start.map(e -> Ports.of(mc.level, e.pos())).orElse(null);
        SignalPorts.Port begin = first == null ? null : first.port(start.get().port());
        SignalPorts.Port aim = null;
        BlockPos home = null;
        SignalPorts ports = null;
        if (mc.hitResult instanceof BlockHitResult hit && hit.getType() == HitResult.Type.BLOCK) {
            home = WireSpoolItem.home(mc.level, hit.getBlockPos());
            ports = Ports.of(mc.level, home);
            if (ports != null && bus == null) {
                aim = Ports.aim(ports, home, hit.getLocation(), begin == null ? null : !begin.output());
            }
        }
        if (ports != null) {
            for (SignalPorts.Port p : ports.ports()) {
                mark(stack, buffers, home, ports, p, p.equals(aim) ? 0xFFFFFFFF : p.output() ? 0xFFFFC24A : 0xFF62C8F0,
                        p.equals(aim) ? 1.2 : 0.7);
            }
        }
        if (begin != null) {
            mark(stack, buffers, start.get().pos(), first, begin, 0xFF7BE07B, 1.6);
        }
        covers(stack, buffers, eye);
        if (bus != null) {
            preview(mc, bus, s, start.orElse(null), ports == null ? null : home);
        } else {
            preview(mc, s, start.orElse(null), begin, home, aim);
        }
        if (ghost != null) {
            VertexConsumer out = buffers.getBuffer(RenderType.translucent());
            for (List<Piece> l : ghost.solid.values()) {
                for (Piece p : l) {
                    if (p.color != CLIP) {
                        Boxes.box(out, stack.last(), Boxes.sprite(), p.x0, p.y0, p.z0, p.x1, p.y1, p.z1,
                                (p.skin == Boxes.Skin.BACK ? 0x302A36 : p.color) & 0xFFFFFF | 0xA0000000, Boxes.BRIGHT, true, 0);
                    }
                }
            }
            buffers.endBatch(RenderType.translucent());
        }
        if (start.isEmpty()) {
            End here = aim == null ? null : new End(home, aim.id());
            Wire wire = Inspector.aimed(mc, eye, here);
            if (wire != null) {
                Inspector.Signals run = Inspector.follow(mc.level, wire);
                Inspector.draw(stack, buffers, run, eye);
                Inspector.ends(mc, stack, buffers, run, eye, here);
                if (aim == null) {
                    Vec3 way = mc.player.getViewVector(1);
                    board(mc, stack, buffers, eye.add(way.scale(1.2)).add(0, 0.12, 0), Inspector.words(mc.level, run));
                }
            }
        }
        if (aim != null) {
            label(mc, stack, buffers, home, ports, aim);
        } else if (bus != null && ports != null) {
            lines(mc, stack, buffers, home, ports, bus);
        }
        buffers.endBatch();
    }

    /** The small square that shows where a port is. */
    private static void mark(PoseStack stack, MultiBufferSource buffers, BlockPos home, SignalPorts ports,
            SignalPorts.Port p, int color, double size) {
        Vec3 c = ports.face(p).add(Vec3.atLowerCornerOf(home));
        double h = HALF * size + 0.004;
        Boxes.box(buffers.getBuffer(RenderType.solid()), stack.last(), Boxes.sprite(), c.x - h, c.y - h, c.z - h,
                c.x + h, c.y + h, c.z + h, color, Boxes.BRIGHT, true, 0);
    }

    private static void preview(Minecraft mc, WireSpoolItem.Spool s, End start, SignalPorts.Port begin, BlockPos home,
            SignalPorts.Port aim) {
        if (start == null || begin == null || aim == null) {
            ghost = null;
            ghostKey = null;
            return;
        }
        End here = new End(home, aim.id());
        Object key = List.of(start, here, s.via(), SHAPES.size(), s.dye(), mc.level.getGameTime() / 20);
        if (key.equals(ghostKey)) {
            return;
        }
        ghostKey = key;
        ghost = null;
        boolean forward = begin.output();
        SignalPorts.Port out = forward ? begin : aim;
        SignalPorts.Port in = forward ? aim : begin;
        End from = forward ? start : here;
        End to = forward ? here : start;
        if (start.equals(here) || !in.kind().takes(out.kind() == Signal.ANY ? Signal.NUMBER : out.kind())) {
            return;
        }
        WirePath.find(mc.level, from.pos(), out, to.pos(), in, forward ? s.via() : s.via().reversed(),
                new WirePath.Lanes(loose(), w -> lines(w).isEmpty() ? null : lines(w).get(0)), BUSES.values(),
                LogicTuning.get().wireReach())
                .ifPresent(way -> {
                    Wire w = new Wire(0, from, to, out.kind() == Signal.ANY ? Signal.NUMBER : out.kind(), s.dye(),
                            way.lane(), way.path(), List.of());
                    ghost = shape(w, WirePath.line(way.path(), way.lane(), from.pos(), out, to.pos(), in, lifts));
                });
    }

    /** The loose wires that are shown. */
    private static List<Wire> loose() {
        return WIRES.values().stream().filter(w -> w.runs().isEmpty() && SHAPES.containsKey(w.id())).toList();
    }

    private static void preview(Minecraft mc, BusItem bus, WireSpoolItem.Spool s, End start, BlockPos home) {
        if (start == null || home == null || home.equals(start.pos())) {
            ghost = null;
            ghostKey = null;
            return;
        }
        Object key = List.of(start, home, s.via(), SHAPES.size(), bus.lines(), mc.level.getGameTime() / 20);
        if (!key.equals(ghostKey)) {
            ghostKey = key;
            ghost = WirePath.findBus(mc.level, start.pos(), home, bus.lines(), s.via(),
                    WirePath.Ground.forBus(loose(), BUSES.values()), LogicTuning.get().wireReach())
                    .map(WireClient::shape).orElse(null);
        }
    }

    /** With a bus in hand: how many lines there are to carry here, and whether this one holds them. */
    private static void lines(Minecraft mc, PoseStack stack, MultiBufferSource.BufferSource buffers, BlockPos home,
            SignalPorts ports, BusItem bus) {
        int n = 0;
        int machines = 0;
        for (BlockPos p : ports.bank(home)) {
            SignalPorts one = Ports.of(mc.level, p);
            if (one != null) {
                machines++;
                n += (int) one.ports().stream().filter(x -> !one.blank(x.id()) || x.output() && one.line(x.id()))
                        .count();
            }
        }
        List<Component> say = new ArrayList<>();
        if (ports.hub()) {
            say.add(Component.translatable("tardis_rb.bus.hub"));
        } else {
            say.add(machines > 1 ? Component.translatable("tardis_rb.bus.lines_of", n, machines)
                    : Component.translatable("tardis_rb.bus.lines", n));
            say.add(Component.translatable("tardis_rb.bus.carries", bus.lines()).withStyle(n > bus.lines()
                    ? ChatFormatting.RED : ChatFormatting.GRAY));
        }
        board(mc, stack, buffers, mc.hitResult.getLocation().add(0, 0.2, 0), say);
    }

    /** Where plates hide wires, a thin outline stands in for them. */
    private static void covers(PoseStack stack, MultiBufferSource.BufferSource buffers, Vec3 eye) {
        Level level = Minecraft.getInstance().level;
        for (BlockPos p : com.porcupinestudios.tardisrb.wiring.CoverBlockEntity.SHOWN) {
            net.minecraft.world.level.block.state.BlockState b = level.getBlockState(p);
            if (p.closerToCenterThan(eye, 12) && b.getBlock() instanceof com.porcupinestudios.tardisrb.wiring.CoverBlock) {
                LevelRenderer.renderVoxelShape(stack, buffers.getBuffer(RenderType.lines()), b.getCollisionShape(level, p),
                        p.getX(), p.getY(), p.getZ(), 0.9F, 0.75F, 0.5F, 0.35F, true);
            }
        }
        buffers.endBatch(RenderType.lines());
    }

    /** The port's name, what it takes or gives, and what its wire carries, floating beside it. */
    private static void label(Minecraft mc, PoseStack stack, MultiBufferSource.BufferSource buffers, BlockPos home,
            SignalPorts ports, SignalPorts.Port p) {
        List<Component> lines = new ArrayList<>();
        lines.add(p.name());
        lines.add(Component.translatable(p.output() ? "tardis_rb.wire.gives" : "tardis_rb.wire.takes",
                Component.translatable("logic.kind." + p.kind().getSerializedName())).withStyle(ChatFormatting.GRAY));
        End end = new End(home, p.id());
        int n = 0;
        for (Wire w : WIRES.values()) {
            if (w.from().equals(end) || w.to().equals(end)) {
                if (n++ == 0) {
                    lines.add(Component.translatable("tardis_rb.wire.carries", WireSpoolItem.show(w.kind(),
                            VALUES.getOrDefault(w.id(), Signal.NONE)), Ports.name(mc.level, w.from().equals(end)
                            ? w.to() : w.from())).withStyle(ChatFormatting.GOLD));
                }
            }
        }
        if (n > 1) {
            lines.add(Component.translatable("tardis_rb.wire.more", n - 1).withStyle(ChatFormatting.GRAY));
        }
        board(mc, stack, buffers, ports.face(p).add(Vec3.atLowerCornerOf(home)).add(0, 0.14, 0), lines);
    }

    /** Lines of text on a dark backing that face the player, seen through everything. */
    static void board(Minecraft mc, PoseStack stack, MultiBufferSource.BufferSource buffers, Vec3 at,
            List<Component> lines) {
        stack.pushPose();
        stack.translate(at.x, at.y, at.z);
        stack.mulPose(mc.gameRenderer.getMainCamera().rotation());
        float s = (float) (0.0035 * Math.max(1, Math.min(4, at.distanceTo(mc.gameRenderer.getMainCamera()
                .getPosition()))));
        stack.scale(s, -s, s);
        // the dark backing first, on its own: in one go it would be drawn over the letters
        for (int back : new int[] {0xC0100E14, 0}) {
            for (int i = 0; i < lines.size(); i++) {
                mc.font.drawInBatch(lines.get(i), -mc.font.width(lines.get(i)) / 2F, (i - lines.size()) * 10,
                        0xFFFFFFFF, false, stack.last().pose(), buffers, Font.DisplayMode.SEE_THROUGH, back,
                        LightTexture.FULL_BRIGHT);
            }
            buffers.endBatch();
        }
        stack.popPose();
    }

    /** The spool wears the colour it will lay next. */
    @SubscribeEvent
    public static void colors(RegisterColorHandlersEvent.Item event) {
        event.register((stack, layer) -> {
            int c = WireLook.rgb(WireSpoolItem.spool(stack).dye());
            return layer == 1 ? WireLook.shade(c, 0.8) : layer == 0 ? c : -1;
        }, Wiring.SPOOL.get());
    }

    @SubscribeEvent
    public static void left(ClientPlayerNetworkEvent.LoggingOut event) {
        clear();
    }

    /** For the development client's check: how many wires are shown, and how many still wait for their machines. */
    static int[] counts() {
        return new int[] {WIRES.size(), WAITING.size(), BUSES.size()};
    }
}
