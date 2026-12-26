package com.porcupinestudios.tardisrb.client.wiring;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.porcupinestudios.ringbearer.api.logic.LogicTuning;
import com.porcupinestudios.ringbearer.api.logic.Signal;
import com.porcupinestudios.ringbearer.api.logic.SignalPorts;
import com.porcupinestudios.tardisrb.TardisRB;
import com.porcupinestudios.tardisrb.net.WiringNet;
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
            BlockPos light) {}

    private record Shape(Wire wire, List<Vec3> line, Map<Long, List<Piece>> solid, List<Piece> lit, AABB bounds) {}

    private static final Map<Integer, Shape> SHAPES = new HashMap<>();
    /** Wires whose machines weren't here yet when they arrived: tried again as chunks load. */
    private static final Map<Integer, Wire> WAITING = new HashMap<>();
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
        for (int id : p.gone()) {
            remove(id);
            VALUES.remove(id);
        }
        for (Wire w : p.laid()) {
            remove(w.id());
            WAITING.put(w.id(), w);
        }
        shape();
    }

    private static void clear() {
        List.copyOf(SHAPES.keySet()).forEach(WireClient::remove);
        WAITING.clear();
        VALUES.clear();
        SECTIONS.clear();
        ghost = null;
    }

    private static void remove(int id) {
        WAITING.remove(id);
        Shape s = SHAPES.remove(id);
        if (s != null) {
            s.solid.keySet().forEach(WireClient::rebuild);
        }
    }

    /** Works out the shape of every wire whose two machines are here. */
    private static void shape() {
        Level level = Minecraft.getInstance().level;
        if (level == null || WAITING.isEmpty()) {
            return;
        }
        for (Wire w : List.copyOf(WAITING.values())) {
            List<Vec3> line = WireNet.line(level, w);
            if (line == null) {
                continue; // a block entity comes a moment after its chunk
            }
            WAITING.remove(w.id());
            Shape s = shape(w, line);
            SHAPES.put(w.id(), s);
            s.solid.keySet().forEach(WireClient::rebuild);
        }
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

    /** Cuts a wire's line into pixel boxes: runs of two pixels, cut again where it passes from block to block. */
    private static Shape shape(Wire w, List<Vec3> line) {
        Map<Long, List<Piece>> solid = new HashMap<>();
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
                        z1, WireLook.run(w.color(), w.kind(), run, false), glows, in));
                if (w.kind() == Signal.SWITCH && (run & 1) == 1) {
                    double e = 0.002;
                    lit.add(new Piece(x0 - e, y0 - e, z0 - e, x1 + e, y1 + e, z1 + e,
                            WireLook.run(w.color(), w.kind(), run, true), true, in));
                }
                t = stop;
            }
            along += len;
        }
        for (WirePath.Clip c : WirePath.clips(w.path(), w.lane())) {
            clip(c, solid);
        }
        return new Shape(w, line, solid, lit, bounds.inflate(PX));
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
                    Math.max(a.z, b.z), CLIP, false, in));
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
        for (Shape s : SHAPES.values()) {
            if (s.wire.kind() == Signal.SWITCH && Signal.on(VALUES.getOrDefault(s.wire.id(), 0.0))
                    && s.bounds.distanceToSqr(eye) < SEE_LIT * SEE_LIT && event.getFrustum().isVisible(s.bounds)) {
                for (Piece p : s.lit) {
                    Boxes.box(solid, stack.last(), tex, p.x0, p.y0, p.z0, p.x1, p.y1, p.z1, p.color, Boxes.BRIGHT,
                            true, 0);
                }
            }
        }
        buffers.endBatch(RenderType.solid());
        ItemStack spool = mc.player.getMainHandItem().getItem() instanceof WireSpoolItem ? mc.player.getMainHandItem()
                : mc.player.getOffhandItem().getItem() instanceof WireSpoolItem ? mc.player.getOffhandItem()
                : ItemStack.EMPTY;
        if (!spool.isEmpty() && !mc.options.hideGui) {
            tool(mc, WireSpoolItem.spool(spool), stack, buffers, event);
        } else {
            ghost = null;
        }
        stack.popPose();
    }

    // ------------------------------------------------------------------ with the wiring tool in hand

    /** The preview: worked out again only when what it joins changes. */
    private static Shape ghost;
    private static Object ghostKey;

    private static void tool(Minecraft mc, WireSpoolItem.Spool s, PoseStack stack, MultiBufferSource.BufferSource buffers,
            RenderLevelStageEvent event) {
        Optional<End> start = s.startIn(mc.level);
        SignalPorts first = start.map(e -> Ports.of(mc.level, e.pos())).orElse(null);
        SignalPorts.Port begin = first == null ? null : first.port(start.get().port());
        SignalPorts.Port aim = null;
        BlockPos home = null;
        SignalPorts ports = null;
        if (mc.hitResult instanceof BlockHitResult hit && hit.getType() == HitResult.Type.BLOCK) {
            home = WireSpoolItem.home(mc.level, hit.getBlockPos());
            ports = Ports.of(mc.level, home);
            if (ports != null) {
                aim = Ports.aim(ports, home, hit.getLocation(), begin == null ? null : !begin.output());
            }
        }
        Set<SignalPorts.Port> shown = new HashSet<>();
        if (ports != null) {
            for (SignalPorts.Port p : ports.ports()) {
                mark(stack, buffers, home, p, p.equals(aim) ? 0xFFFFFFFF : p.output() ? 0xFFFFC24A : 0xFF62C8F0,
                        p.equals(aim) ? 1.4 : 1);
                shown.add(p);
            }
        }
        if (begin != null) {
            mark(stack, buffers, start.get().pos(), begin, 0xFF7BE07B, 1.6);
        }
        preview(mc, s, start.orElse(null), begin, home, aim);
        if (ghost != null) {
            VertexConsumer out = buffers.getBuffer(RenderType.translucent());
            for (List<Piece> l : ghost.solid.values()) {
                for (Piece p : l) {
                    if (p.color != CLIP) {
                        Boxes.box(out, stack.last(), Boxes.sprite(), p.x0, p.y0, p.z0, p.x1, p.y1, p.z1,
                                p.color & 0xFFFFFF | 0xA0000000, Boxes.BRIGHT, true, 0);
                    }
                }
            }
            buffers.endBatch(RenderType.translucent());
        }
        if (aim != null) {
            label(mc, stack, buffers, home, aim);
        }
        buffers.endBatch();
    }

    /** The small square that shows where a port is. */
    private static void mark(PoseStack stack, MultiBufferSource buffers, BlockPos home, SignalPorts.Port p, int color,
            double size) {
        Vec3 c = p.at().add(Vec3.atLowerCornerOf(home));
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
                new WirePath.Lanes(SHAPES.values().stream().map(Shape::wire).toList(),
                w -> SHAPES.get(w.id()).line()), LogicTuning.get().wireReach())
                .ifPresent(way -> {
                    Wire w = new Wire(0, from, to, out.kind() == Signal.ANY ? Signal.NUMBER : out.kind(), s.dye(),
                            way.lane(), way.path(), List.of());
                    ghost = shape(w, WirePath.line(way.path(), way.lane(), from.pos(), out, to.pos(), in));
                });
    }

    /** The port's name, what it takes or gives, and what its wire carries, floating beside it. */
    private static void label(Minecraft mc, PoseStack stack, MultiBufferSource.BufferSource buffers, BlockPos home,
            SignalPorts.Port p) {
        List<Component> lines = new ArrayList<>();
        lines.add(p.name());
        lines.add(Component.translatable(p.output() ? "tardis_rb.wire.gives" : "tardis_rb.wire.takes",
                Component.translatable("logic.kind." + p.kind().getSerializedName())).withStyle(ChatFormatting.GRAY));
        End end = new End(home, p.id());
        int n = 0;
        for (Shape s : SHAPES.values()) {
            Wire w = s.wire;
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
        Vec3 at = p.at().add(Vec3.atLowerCornerOf(home)).add(0, 0.14, 0);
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
        return new int[] {SHAPES.size(), WAITING.size()};
    }
}
