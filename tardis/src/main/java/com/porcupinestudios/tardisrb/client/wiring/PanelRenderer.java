package com.porcupinestudios.tardisrb.client.wiring;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.porcupinestudios.ringbearer.api.logic.Board;
import com.porcupinestudios.ringbearer.api.logic.BoardRoutes;
import com.porcupinestudios.ringbearer.api.logic.Circuit;
import com.porcupinestudios.ringbearer.api.logic.LogicTuning;
import com.porcupinestudios.ringbearer.api.logic.PartType;
import com.porcupinestudios.ringbearer.api.logic.Signal;
import com.porcupinestudios.tardisrb.wiring.LogicPanelBlock;
import com.porcupinestudios.tardisrb.wiring.LogicPanelBlockEntity;
import com.porcupinestudios.tardisrb.wiring.WirePath;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * The board on the wall: the panel's real circuit in small, its parts raised blocks and its wires raised cables laid
 * exactly as on the breadboard screen, on/off strands lit while they are on.
 */
public final class PanelRenderer implements BlockEntityRenderer<LogicPanelBlockEntity> {
    private static final double PX = WirePath.PX;
    /** The board's edge, in from the panel's, and how far its face is from the wall. */
    private static final double RIM = PX;
    private static final double FACE = 3 * PX;
    private static final double WIRES = 28;
    private static final double TEXT = 6;

    private record Laid(Map<Circuit.Wire, List<int[]>> routes, BoardRoutes.Marks marks) {
        static Laid of(Circuit c, LogicTuning.Panel size) {
            Map<Circuit.Wire, List<int[]>> routes = BoardRoutes.lay(c, size.width(), size.height());
            return new Laid(routes, BoardRoutes.marks(routes));
        }
    }

    private static final Map<Circuit, Laid> ROUTES = new WeakHashMap<>();

    private final Font font;

    public PanelRenderer(BlockEntityRendererProvider.Context c) {
        font = c.getFont();
    }

    @Override
    public void render(LogicPanelBlockEntity be, float partial, PoseStack stack, MultiBufferSource buffers, int light,
            int overlay) {
        Circuit c = be.circuit();
        if (c.parts().isEmpty() && c.wires().isEmpty()) {
            return;
        }
        LogicTuning.Panel size = be.limits();
        Board board = be.board();
        Direction front = be.getBlockState().getValue(LogicPanelBlock.FACING);
        double away = Math.sqrt(be.getBlockPos().distToCenterSqr(net.minecraft.client.Minecraft.getInstance()
                .gameRenderer.getMainCamera().getPosition()));
        double w = be.block().width() - 2 * RIM;
        double h = be.block().height() - 2 * RIM;
        double unit = Math.min(w / size.width(), h / size.height());
        stack.pushPose();
        // from here: x to the reader's right from the panel's left edge, y up from its bottom, z out of the wall
        stack.translate(0.5, 0, 0.5);
        stack.mulPose(Axis.YP.rotationDegrees(180 - front.toYRot() + 180));
        stack.translate(-0.5 + RIM + (w - unit * size.width()) / 2, RIM + h - (h - unit * size.height()) / 2,
                -0.5 + FACE);
        int lit = net.minecraft.client.renderer.LevelRenderer.getLightColor(be.getLevel(), be.getBlockPos());
        VertexConsumer out = buffers.getBuffer(RenderType.solid());
        TextureAtlasSprite tex = Boxes.sprite();
        PoseStack.Pose pose = stack.last();
        for (Circuit.Part p : c.parts()) {
            part(out, pose, tex, p, unit, lit);
        }
        if (away < WIRES) {
            Laid laid = ROUTES.computeIfAbsent(c, k -> Laid.of(k, size));
            for (Circuit.Wire x : c.wires()) {
                wire(out, pose, tex, laid.routes.getOrDefault(x, List.of()), x, c.kindOut(x.from(), x.out()),
                        board.value(x.from(), x.out()), unit, lit);
                plugs(out, pose, tex, laid.routes.getOrDefault(x, List.of()), x, unit, lit);
            }
            for (BoardRoutes.Spot k : laid.marks.knots()) {
                double kx = (k.x() + 0.5) * unit;
                double ky = -(k.y() + 0.5) * unit;
                Boxes.box(out, pose, tex, kx - unit * 0.36, ky - unit * 0.36, 0, kx + unit * 0.36, ky + unit * 0.36,
                        unit * 0.8, WireLook.shade(WireLook.rgb(k.wire().color()), 0.8), lit, false, k.x());
            }
        }
        if (away < TEXT) {
            for (Circuit.Part p : c.parts()) {
                String t = p.label().isEmpty() ? p.type().title().getString() : p.label();
                float s = (float) Math.min(unit * 0.1, unit * (BoardRoutes.PART_WIDTH - 1) / Math.max(1, font.width(t)));
                stack.pushPose();
                stack.translate((p.x() + 0.5) * unit, -(p.y() + 0.2) * unit, unit * 0.95);
                stack.scale(s, -s, s);
                font.drawInBatch(t, 0, 0, 0xFFEFE6D6, false, stack.last().pose(), buffers,
                        Font.DisplayMode.POLYGON_OFFSET, 0, lit);
                stack.popPose();
                String does = c.does(p).getString();
                s = (float) Math.min(unit * 0.12, unit * (BoardRoutes.PART_WIDTH - 0.8) / Math.max(1, font.width(does)));
                stack.pushPose();
                stack.translate((p.x() + BoardRoutes.PART_WIDTH / 2.0) * unit, -(p.y() + 1.6) * unit, unit * 0.85);
                stack.scale(s, -s, s);
                font.drawInBatch(does, -font.width(does) / 2F, -4, 0xFFFFF3D0, false, stack.last().pose(), buffers,
                        Font.DisplayMode.POLYGON_OFFSET, 0, lit);
                stack.popPose();
            }
        }
        stack.popPose();
    }

    private static void part(VertexConsumer out, PoseStack.Pose pose, TextureAtlasSprite tex, Circuit.Part p, double u,
            int light) {
        double x0 = p.x() * u;
        double x1 = (p.x() + BoardRoutes.PART_WIDTH) * u;
        double y1 = -p.y() * u;
        double y0 = -(p.y() + p.height()) * u;
        Boxes.box(out, pose, tex, x0, y0, 0, x1, y1, u * 0.8, 0xFF3A3541, light, false, p.id() * 5);
        Boxes.box(out, pose, tex, x0, y1 - u, 0, x1, y1, u * 0.9, 0xFF554C5E, light, false, p.id() * 3);
        Boxes.box(out, pose, tex, x0, y1 - u * 0.2, 0, x1, y1 + 0.0005, u * 0.95, WireLook.tint(p.type()), light,
                false, 7);
    }

    /** Brass plugs where a wire leaves one part and enters another. */
    private static void plugs(VertexConsumer out, PoseStack.Pose pose, TextureAtlasSprite tex, List<int[]> path,
            Circuit.Wire x, double u, int light) {
        if (path.isEmpty()) {
            return;
        }
        int[] a = path.get(0);
        int[] b = path.get(path.size() - 1);
        if (x.from() >= 0) {
            Boxes.box(out, pose, tex, a[0] * u, -(a[1] + 0.85) * u, 0, (a[0] + 0.45) * u, -(a[1] + 0.15) * u, u * 0.65,
                    0xFFC79A54, light, false, 3);
        }
        if (x.to() >= 0) {
            Boxes.box(out, pose, tex, (b[0] + 0.55) * u, -(b[1] + 0.85) * u, 0, (b[0] + 1) * u, -(b[1] + 0.15) * u,
                    u * 0.65, 0xFFC79A54, light, false, 3);
        }
    }

    /** A square cable: stretches across lie on the board and those going down pass over them. */
    private static void wire(VertexConsumer out, PoseStack.Pose pose, TextureAtlasSprite tex, List<int[]> path,
            Circuit.Wire x, Signal kind, double value, double u, int light) {
        double t = u * 0.22;
        boolean on = kind == Signal.SWITCH && Signal.on(value);
        for (int i = 0; i + 1 < path.size(); i++) {
            int[] a = path.get(i);
            int[] b = path.get(i + 1);
            boolean down = a[0] == b[0];
            double z = down ? t * 1.2 : 0;
            double x0 = (Math.min(a[0], b[0]) + 0.5) * u - t;
            double x1 = (Math.max(a[0], b[0]) + 0.5) * u + t;
            double y0 = -(Math.max(a[1], b[1]) + 0.5) * u - t;
            double y1 = -(Math.min(a[1], b[1]) + 0.5) * u + t;
            if (i == 0 && !down) {
                x0 -= a[0] <= b[0] ? u * 0.5 : 0;
            }
            if (i + 2 == path.size() && !down) {
                x1 += a[0] <= b[0] ? u * 0.5 : 0;
            }
            int c = kind == Signal.SWITCH ? on ? WireLook.pale(WireLook.rgb(x.color()))
                    : WireLook.shade(WireLook.rgb(x.color()), 0.45) : WireLook.rgb(x.color());
            boolean glows = on || kind == Signal.NUMBER;
            Boxes.box(out, pose, tex, x0, y0, z, x1, y1, z + 2 * t, c, glows ? Boxes.BRIGHT : light, glows,
                    x.to() * 7 + i);
        }
    }

    @Override
    public AABB getRenderBoundingBox(LogicPanelBlockEntity be) {
        Direction right = LogicPanelBlock.right(be.getBlockState());
        BlockPos p = be.getBlockPos();
        return new AABB(p).minmax(new AABB(p.relative(right, be.block().width() - 1).above(be.block().height() - 1)));
    }

    @Override
    public boolean shouldRender(LogicPanelBlockEntity be, Vec3 eye) {
        return Vec3.atCenterOf(be.getBlockPos()).closerThan(eye, getViewDistance());
    }
}
