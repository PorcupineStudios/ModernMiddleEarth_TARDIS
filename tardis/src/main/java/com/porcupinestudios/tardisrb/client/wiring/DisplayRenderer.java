package com.porcupinestudios.tardisrb.client.wiring;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.porcupinestudios.ringbearer.api.logic.Signal;
import com.porcupinestudios.tardisrb.wiring.DisplayBlock;
import com.porcupinestudios.tardisrb.wiring.DisplayBlockEntity;
import com.porcupinestudios.tardisrb.wiring.DisplayBlockEntity.Cell;
import com.porcupinestudios.tardisrb.wiring.DisplayBlockEntity.Shown;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * What a joined screen shows, drawn by its lower left block over all of them. The glass and rim are block models. Players
 * have many screens (the owner, 2026-12-28), so a value is worked out once and kept until it changes, nothing is drawn for
 * a screen seen from the back, and what is too small to make out is left away.
 */
public final class DisplayRenderer implements BlockEntityRenderer<DisplayBlockEntity> {
    private static final int RED = 0xFFFF5A44;
    private static final int DIM = 0xFF8D8698;
    private static final int GROOVE = 0xFF2C2734;

    /** Blocks away up to which the thin edges of what is raised are drawn. */
    private static final double CLOSE = 4;
    /** Writing smaller than its distance over this (about 3 pixels on a screen of 1080) can't be read and is left out. */
    private static final double READABLE = 250;

    /** What a screen looks like, value by value, and which of its looks ({@code DisplayBlockEntity.looks}) that was. */
    private record Baked(int looks, Map<Cell, Mesh> cells) {}

    private final Font font;
    /** Dropped with this renderer when resources reload, so the places on the texture stay right. */
    private final Map<DisplayBlockEntity, Baked> baked = new WeakHashMap<>();

    public DisplayRenderer(BlockEntityRendererProvider.Context c) {
        font = c.getFont();
    }

    @Override
    public void render(DisplayBlockEntity be, float partial, PoseStack stack, MultiBufferSource buffers, int light,
            int overlay) {
        if (!be.corner()) {
            return;
        }
        Vec3 right = Vec3.atLowerCornerOf(DisplayBlock.right(be.getBlockState()).getNormal());
        Vec3 out = Vec3.atLowerCornerOf(be.getBlockState().getValue(DisplayBlock.FACING).getNormal());
        Vec3 o = new Vec3(0.5, be.height(), 0.5).add(right.scale(-0.5)).add(out.scale(-0.5 + (DisplayBlock.DEPTH - 0.9)
                / 16));
        stack.pushPose();
        stack.mulPose(new Matrix4f((float) right.x, 0, (float) right.z, 0, 0, 1, 0, 0, (float) out.x, 0, (float) out.z, 0,
                (float) o.x, (float) o.y, (float) o.z, 1));
        Matrix4f pose = stack.last().pose();
        // from the pose, not the block's place, so that it holds on moving ships and through portals: the eye is at 0
        Vector3f middle = Mesh.from(pose, be.width() / 2.0, -be.height() / 2.0);
        if (middle.dot(pose.transformDirection(new Vector3f(0, 0, 1))) < 0) {
            double away = Math.max(0, middle.length() - Math.hypot(be.width(), be.height()) / 2);
            Baked b = baked.get(be);
            if (b == null || b.looks != be.looks()) {
                b = bake(be, b == null ? Map.of() : b.cells);
                baked.put(be, b);
            }
            VertexConsumer solid = buffers.getBuffer(RenderType.solid());
            for (Mesh m : b.cells.values()) {
                m.draw(solid, pose, away < CLOSE);
            }
            stack.scale(1 / 16F, 1 / 16F, 1 / 16F);
            for (Mesh m : b.cells.values()) {
                m.write(stack, buffers, font, away / READABLE);
            }
        }
        stack.popPose();
    }

    /** Draws what changed and keeps the rest of {@code was}. */
    private Baked bake(DisplayBlockEntity be, Map<Cell, Mesh> was) {
        int looks = be.looks();
        Map<Cell, Mesh> cells = new LinkedHashMap<>();
        for (Cell c : be.cells()) {
            Mesh m = was.get(c);
            cells.put(c, m != null ? m : Mesh.of(font, e -> draw(e, c)));
        }
        if (cells.isEmpty()) {
            cells.put(new Cell(be.getBlockPos(), null, 0, 0, be.width(), be.height()), Mesh.of(font, e -> e.text(
                    Component.translatable("tardis_rb.display.empty").getString(), be.width() * 8, be.height() * 8, 0.1,
                    be.width() * 11, 1.6, DIM, true)));
        }
        return new Baked(looks, cells);
    }

    private static void draw(Easel e, Cell c) {
        Shown s = c.shown();
        double pad = Math.min(c.w(), c.h()) * 0.07;
        double x0 = c.x() + pad;
        double x1 = c.x() + c.w() - pad;
        double y0 = c.y() + pad;
        double y1 = c.y() + c.h() - pad;
        double mx = (x0 + x1) / 2;
        double w = x1 - x0;
        double h = y1 - y0;
        double small = Math.min(h * 0.16, 2.6);
        boolean dead = Signal.none(s.value());
        int own = WireLook.pale(WireLook.rgb(s.color()));
        int color = dead ? DIM : s.warns() ? RED : own;
        String value = dead ? "- - -" : s.kind().show(s.value());
        e.box(Boxes.Skin.PLAIN, c.x() + pad / 2, c.y() + pad / 2, x1 + pad / 2, y1 + pad / 2, 0, 0.04, 0xFF1D1924, true);
        switch (s.style()) {
            case NUMBER -> {
                e.text(s.name(), mx, y0 + small * 0.7, 0.08, w * 0.94, small, 0xFFB9B1C4, true);
                e.text(value, mx, y0 + h * 0.6, 0.08, w * 0.9, h * 0.46, color, true);
            }
            case BAR -> {
                e.text(s.name(), mx, y0 + small * 0.7, 0.08, w * 0.94, small, 0xFFB9B1C4, true);
                e.text(value, mx, y0 + h * 0.38, 0.08, w * 0.9, h * 0.24, color, true);
                double a = y0 + h * 0.6;
                double b = y0 + h * 0.86;
                e.box(Boxes.Skin.PLAIN, x0, a, x1, b, 0.04, 0.1, GROOVE, true);
                int blocks = 20;
                for (int i = 0; i < blocks; i++) {
                    double part = (i + 0.5) / blocks;
                    boolean lit = !dead && part <= s.part();
                    double at = s.low() + (s.high() - s.low()) * part;
                    boolean hot = !Signal.none(s.warn()) && at >= s.warn();
                    int full = hot ? RED : own;
                    double t = w / blocks;
                    e.box(Boxes.Skin.PLAIN, x0 + i * t + t * 0.12, a + 0.15, x0 + (i + 1) * t - t * 0.12, b - 0.15, 0.1, 0.25,
                            lit ? full : WireLook.shade(full, 0.28), true);
                }
            }
            case DIAL -> dial(e, s, mx, y0, w, h, small, color, own, value, dead);
            case LIGHT -> {
                double r = Math.min(w, h - small * 1.8) * 0.36;
                double my = y0 + (h - small * 1.5) / 2;
                boolean on = !dead && s.lit();
                int full = s.warns() ? RED : own;
                e.round(Boxes.Skin.PLAIN, mx, my, r * 1.2, 0.04, 0.12, 0, GROOVE, true);
                e.round(Boxes.Skin.GLASS, mx, my, r, 0.12, 0.3, 0, on ? full : WireLook.shade(full, 0.22), true);
                e.round(Boxes.Skin.GLASS, mx, my, r * 0.6, 0.3, 0.42, 0, on ? 0xFFFFF6E4 : WireLook.shade(full, 0.3), true);
                e.text(s.name(), mx, y1 - small * 0.6, 0.08, w * 0.94, small, on ? full : 0xFFB9B1C4, true);
            }
        }
    }

    /** Three quarters of a turn of marks that light up to the value, and a needle. */
    private static void dial(Easel e, Shown s, double mx, double y0, double w, double h, double small, int color, int own,
            String value, boolean dead) {
        double r = Math.min(w / 2, (h - small * 1.3) * 0.56) * 0.95;
        double my = y0 + small * 1.5 + r;
        e.text(s.name(), mx, y0 + small * 0.6, 0.08, w * 0.94, small, 0xFFB9B1C4, true);
        int marks = 31;
        for (int i = 0; i < marks; i++) {
            double part = i / (marks - 1.0);
            boolean lit = !dead && part <= s.part() + 1e-6;
            boolean hot = !Signal.none(s.warn()) && s.low() + (s.high() - s.low()) * part >= s.warn();
            int full = hot ? RED : own;
            double in = i % 5 == 0 ? 0.76 : 0.84;
            e.turned(mx, my, -135 + 270 * part, () -> e.box(Boxes.Skin.PLAIN, -r * 0.035, -r, r * 0.035, -r * in, 0.04,
                    0.2, lit ? full : WireLook.shade(full, 0.28), true));
        }
        e.turned(mx, my, -135 + 270 * s.part(), () -> e.box(Boxes.Skin.PLAIN, -r * 0.03, -r * 0.7, r * 0.03, r * 0.12, 0.2,
                0.3, dead ? DIM : 0xFFF4EEE2, true));
        e.box(Boxes.Skin.PLAIN, mx - r * 0.09, my - r * 0.09, mx + r * 0.09, my + r * 0.09, 0.2, 0.4, 0xFFB9B1C4, true);
        e.text(value, mx, my + r * 0.62, 0.32, r * 1.1, r * 0.34, color, true);
    }

    @Override
    public AABB getRenderBoundingBox(DisplayBlockEntity be) {
        BlockPos p = be.getBlockPos();
        return !be.corner() ? new AABB(p) : new AABB(p).minmax(new AABB(p.relative(DisplayBlock.right(be.getBlockState()),
                be.width() - 1).above(be.height() - 1)));
    }
}
