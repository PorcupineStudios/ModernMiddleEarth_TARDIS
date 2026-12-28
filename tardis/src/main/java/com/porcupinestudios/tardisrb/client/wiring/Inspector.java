package com.porcupinestudios.tardisrb.client.wiring;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.porcupinestudios.ringbearer.api.logic.Signal;
import com.porcupinestudios.ringbearer.api.logic.SignalPorts;
import com.porcupinestudios.tardisrb.wiring.End;
import com.porcupinestudios.tardisrb.wiring.Ports;
import com.porcupinestudios.tardisrb.wiring.Wire;
import com.porcupinestudios.tardisrb.wiring.WirePath;
import com.porcupinestudios.tardisrb.wiring.WireSpoolItem;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.util.FastColor;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Look at a wire with a wiring tool in hand and the whole signal lights up through the walls: from the output it starts
 * at, through splitters and buses, to every input it reaches, with pulses running the way it goes and the values at its
 * ends.
 */
final class Inspector {
    private static final double PX = WirePath.PX;
    /** How many ends get a label at once, and how far the pulses are apart and go in a second, in blocks. */
    private static final int LABELS = 8;
    private static final double APART = 1.5;
    private static final double SPEED = 3;

    /** Everything one signal runs through, each wire with how far from the source it starts, in blocks. */
    record Signals(Wire aimed, Map<Integer, Double> starts, List<Wire> wires, double length) {}

    private static final class Look extends RenderType {
        static final RenderType THROUGH = create("tardis_rb_wire_through", DefaultVertexFormat.POSITION_COLOR,
                VertexFormat.Mode.QUADS, 1536, false, true, CompositeState.builder()
                        .setShaderState(POSITION_COLOR_SHADER).setTransparencyState(TRANSLUCENT_TRANSPARENCY)
                        .setDepthTestState(NO_DEPTH_TEST).setWriteMaskState(COLOR_WRITE)
                        .createCompositeState(false));

        private Look() {
            super("", DefaultVertexFormat.POSITION_COLOR, VertexFormat.Mode.QUADS, 0, false, false, () -> { }, () -> { });
        }
    }

    /** How far beside a strand one may look, in blocks. */
    private static final double REACH = 2.5 * WirePath.PX;

    private Inspector() {}

    /** The wire a player looks at, or the one on the port they point at. */
    static Wire aimed(Minecraft mc, Vec3 eye, End port) {
        double far = mc.player.blockInteractionRange() + 4;
        Vec3 way = mc.player.getViewVector(1);
        Vec3 end = mc.hitResult != null && mc.hitResult.getType() == HitResult.Type.BLOCK
                ? mc.hitResult.getLocation().add(way.scale(0.1)) : eye.add(way.scale(far));
        Wire best = null;
        double near = Double.MAX_VALUE;
        for (WireClient.Strand s : WireClient.strands()) {
            Vec3 p = s.bounds().clip(eye, end).isPresent() || s.bounds().contains(eye)
                    ? WirePath.meets(s.line(), eye, end) : null;
            if (p != null && p.distanceToSqr(eye) < near) {
                near = p.distanceToSqr(eye);
                best = s.wire();
            }
        }
        if (best == null) { // a pixel is hard to hit: the nearest strand beside the line of sight will do
            near = REACH;
            for (WireClient.Strand s : WireClient.strands()) {
                if (s.bounds().inflate(REACH).clip(eye, end).isPresent()) {
                    for (int i = 0; i + 1 < s.line().size(); i++) {
                        double d = apart(eye, end, s.line().get(i), s.line().get(i + 1));
                        if (d < near) {
                            near = d;
                            best = s.wire();
                        }
                    }
                }
            }
        }
        if (best == null && port != null) {
            best = WireClient.wires().stream().filter(w -> w.to().equals(port) || w.from().equals(port))
                    .min(Comparator.comparingInt(Wire::id)).orElse(null);
        }
        return best;
    }

    /** The least distance between two lines, a to b and c to d. */
    private static double apart(Vec3 a, Vec3 b, Vec3 c, Vec3 d) {
        Vec3 u = b.subtract(a);
        Vec3 v = d.subtract(c);
        Vec3 w = a.subtract(c);
        double uu = Math.max(u.lengthSqr(), 1e-9);
        double vv = Math.max(v.lengthSqr(), 1e-9);
        double uv = u.dot(v);
        double flat = uu * vv - uv * uv;
        double s = flat < 1e-9 ? 0 : Mth.clamp((uv * v.dot(w) - vv * u.dot(w)) / flat, 0, 1);
        double t = Mth.clamp((v.dot(w) + s * uv) / vv, 0, 1);
        s = Mth.clamp((t * uv - u.dot(w)) / uu, 0, 1);
        return a.add(u.scale(s)).distanceTo(c.add(v.scale(t)));
    }

    /** Back from a wire to where its signal comes from, then on to everywhere it goes. */
    static Signals follow(Level level, Wire aimed) {
        Wire first = aimed;
        Set<Integer> seen = new HashSet<>();
        while (seen.add(first.id())) {
            Wire w = first;
            SignalPorts at = Ports.of(level, w.from().pos());
            Wire before = at == null ? null : WireClient.wires().stream().filter(o -> o.to().pos().equals(w.from().pos())
                    && at.onward(o.to().port()).contains(w.from().port())).findFirst().orElse(null);
            if (before == null) {
                break;
            }
            first = before;
        }
        Map<Integer, Double> starts = new LinkedHashMap<>();
        List<Wire> out = new ArrayList<>();
        ArrayDeque<End> todo = new ArrayDeque<>();
        Map<End, Double> from = new LinkedHashMap<>();
        todo.add(first.from());
        from.put(first.from(), 0.0);
        double far = 0;
        while (!todo.isEmpty()) {
            End e = todo.poll();
            for (Wire w : WireClient.wires()) {
                if (w.from().equals(e) && !starts.containsKey(w.id())) {
                    starts.put(w.id(), from.get(e));
                    out.add(w);
                    double end = from.get(e) + WireClient.length(w);
                    far = Math.max(far, end);
                    SignalPorts at = Ports.of(level, w.to().pos());
                    if (at != null) {
                        for (String o : at.onward(w.to().port())) {
                            End next = new End(w.to().pos(), o);
                            if (from.putIfAbsent(next, end) == null) {
                                todo.add(next);
                            }
                        }
                    }
                }
            }
        }
        return new Signals(aimed, starts, out, far);
    }

    static void draw(PoseStack stack, MultiBufferSource.BufferSource buffers, Signals s, Vec3 eye) {
        double time = System.nanoTime() / 1e9 * SPEED % APART;
        VertexConsumer out = buffers.getBuffer(Look.THROUGH);
        for (Wire w : s.wires()) {
            double along = s.starts().get(w.id());
            int c = WireLook.rgb(w.color());
            boolean dead = Signal.none(WireClient.value(w.id()));
            for (List<Vec3> line : WireClient.lines(w)) {
                for (int i = 0; i + 1 < line.size(); i++) {
                    Vec3 a = line.get(i);
                    Vec3 b = line.get(i + 1);
                    double len = a.distanceTo(b);
                    double h = (w == s.aimed() ? 0.75 : 0.62) * PX * Math.max(1, a.distanceTo(eye) / 14);
                    box(out, stack.last(), a, b, h, FastColor.ARGB32.color(w == s.aimed() ? 0xB0 : 0x78, c));
                    if (!dead) {
                        Vec3 way = b.subtract(a).scale(1 / len);
                        double t = Math.ceil((along - time) / APART) * APART + time - along;
                        for (; t < len; t += APART) {
                            box(out, stack.last(), a.add(way.scale(t)), a.add(way.scale(Math.min(len, t + 3 * PX))),
                                    h * 1.35, 0xE0FFFFFF);
                        }
                    }
                    along += len;
                }
            }
        }
        buffers.endBatch(Look.THROUGH);
    }

    private static void box(VertexConsumer out, PoseStack.Pose pose, Vec3 a, Vec3 b, double h, int argb) {
        float x0 = (float) (Math.min(a.x, b.x) - h);
        float y0 = (float) (Math.min(a.y, b.y) - h);
        float z0 = (float) (Math.min(a.z, b.z) - h);
        float x1 = (float) (Math.max(a.x, b.x) + h);
        float y1 = (float) (Math.max(a.y, b.y) + h);
        float z1 = (float) (Math.max(a.z, b.z) + h);
        float[][] q = {
            {x0, y0, z1, x0, y0, z0, x1, y0, z0, x1, y0, z1}, {x0, y1, z0, x0, y1, z1, x1, y1, z1, x1, y1, z0},
            {x1, y1, z0, x1, y0, z0, x0, y0, z0, x0, y1, z0}, {x0, y1, z1, x0, y0, z1, x1, y0, z1, x1, y1, z1},
            {x0, y1, z0, x0, y0, z0, x0, y0, z1, x0, y1, z1}, {x1, y1, z1, x1, y0, z1, x1, y0, z0, x1, y1, z0}};
        for (float[] f : q) {
            for (int k = 0; k < 4; k++) {
                out.addVertex(pose, f[k * 3], f[k * 3 + 1], f[k * 3 + 2]).setColor(argb);
            }
        }
    }

    /** What is read at the wire looked at. */
    static List<Component> words(Level level, Signals s) {
        Wire w = s.aimed();
        List<Component> out = new ArrayList<>();
        End source = s.wires().get(0).from();
        out.add(Ports.name(level, source));
        out.add(reading(w));
        MutableComponent far = Component.translatable("tardis_rb.inspect.length", Math.round(s.length()),
                s.wires().size() == 1 ? 1 : (int) s.wires().stream().filter(x -> ends(level, x)).count());
        if (!w.runs().isEmpty()) {
            far.append(" ").append(Component.translatable("tardis_rb.inspect.line", w.runs().get(0).lane() + 1));
        }
        out.add(far.withStyle(ChatFormatting.GRAY));
        return out;
    }

    private static boolean ends(Level level, Wire w) {
        SignalPorts at = Ports.of(level, w.to().pos());
        return at == null || at.onward(w.to().port()).isEmpty();
    }

    private static Component reading(Wire w) {
        double v = WireClient.value(w.id());
        return Component.translatable("tardis_rb.inspect.reading", Component.translatable("logic.kind."
                + w.kind().getSerializedName()), WireSpoolItem.show(w.kind(), v))
                .withStyle(Signal.none(v) ? ChatFormatting.RED : ChatFormatting.GOLD);
    }

    /** The source and the nearest inputs, each with its name and what arrives there. */
    static void ends(Minecraft mc, PoseStack stack, MultiBufferSource.BufferSource buffers, Signals s, Vec3 eye,
            End skip) {
        Map<End, List<Component>> all = new LinkedHashMap<>();
        Wire first = s.wires().get(0);
        all.put(first.from(), List.of(Component.translatable("tardis_rb.inspect.starts", Ports.name(mc.level, first.from())),
                reading(first)));
        s.wires().stream().filter(w -> ends(mc.level, w)).sorted(Comparator.comparingDouble(w -> w.to().pos()
                .distToCenterSqr(eye))).limit(LABELS).forEach(w -> all.put(w.to(), List.of(
                Component.translatable("tardis_rb.inspect.goes", Ports.name(mc.level, w.to())), reading(w))));
        all.forEach((e, lines) -> {
            SignalPorts at = Ports.of(mc.level, e.pos());
            SignalPorts.Port p = at == null ? null : at.port(e.port());
            if (p != null && !e.equals(skip)) {
                WireClient.board(mc, stack, buffers, at.face(p).add(Vec3.atLowerCornerOf(e.pos())).add(0, 0.14, 0), lines);
            }
        });
    }
}
