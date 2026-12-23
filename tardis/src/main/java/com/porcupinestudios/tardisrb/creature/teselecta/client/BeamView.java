package com.porcupinestudios.tardisrb.creature.teselecta.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.porcupinestudios.tardisrb.creature.teselecta.TractorBeam;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.ViewportEvent;

/**
 * The ride in and out: from outside, a funnel of light from the machine's eye with whoever is in it dwindling along it;
 * from within, the same funnel closing round you as the eye grows, tiles shutting behind and opening on the bay.
 */
final class BeamView {
    private static final int TEAL = 0x45E8D2;
    private static final int AMBER = 0xFFC46A;
    /** Ticks the tiles take to open again after the ride. */
    private static final int OPENING = 24;

    /** 0 open, 1 shut: how far the tiles are over the player's view, last tick and this. */
    private static float shut;
    private static float shutBefore;

    private BeamView() {}

    static void register(IEventBus game) {
        game.addListener(BeamView::camera);
        game.addListener(BeamView::fov);
    }

    static void tick() {
        shutBefore = shut;
        LocalPlayer p = Minecraft.getInstance().player;
        TractorBeam b = p == null ? null : TractorBeam.on(p);
        if (b == null) {
            if (p != null && p.getScale() < 0.2F) { // at the eye, about to be set down
                shut = 1;
                return;
            }
            shut = Math.max(0, shut - 1F / OPENING);
            return;
        }
        if (b.tickCount < 5) {
            Minecraft.getInstance().gui.setOverlayMessage(net.minecraft.network.chat.Component.empty(), false);
            // "press sneak to dismount": there is no getting off
        }
        float in = b.inward(0);
        shut = b.outward() ? Mth.clamp((in - 0.72F) / 0.2F, 0, 1) : Math.max(shut - 0.1F,
                Mth.clamp((in - 0.8F) / 0.13F, 0, 1));
        var m = b.machine();
        if (m == null) {
            return;
        }
        // eyes on where the light goes: the machine's eye on the way in, and back at it on the way out
        Vec3 to = m.getEyePosition().subtract(p.getEyePosition());
        if (to.lengthSqr() > 0.02) {
            float yaw = (float) (Mth.atan2(to.z, to.x) * Mth.RAD_TO_DEG) - 90;
            float pitch = (float) -(Mth.atan2(to.y, to.horizontalDistance()) * Mth.RAD_TO_DEG);
            p.setYRot(p.getYRot() + Mth.wrapDegrees(yaw - p.getYRot()) * 0.22F);
            p.setXRot(Mth.lerp(0.22F, p.getXRot(), pitch));
        }
    }

    private static TractorBeam mine() {
        var mc = Minecraft.getInstance();
        return mc.options.getCameraType().isFirstPerson() ? TractorBeam.on(mc.getCameraEntity()) : null;
    }

    private static void camera(ViewportEvent.ComputeCameraAngles e) {
        TractorBeam b = mine();
        if (b != null) {
            float in = b.inward((float) e.getPartialTick());
            float swing = Mth.sin(in * Mth.PI);
            e.setRoll(e.getRoll() + swing * 14 * Mth.sin(in * 7));
        }
    }

    /** The world draws out ahead of you. */
    private static void fov(ViewportEvent.ComputeFov e) {
        TractorBeam b = mine();
        if (b != null) {
            float in = b.inward((float) e.getPartialTick());
            e.setFOV(Math.min(150, e.getFOV() * (1 + 0.55F * in * in)));
        }
    }

    static void render(GuiGraphics g, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        float partial = delta.getGameTimeDeltaPartialTick(false);
        TractorBeam b = mine();
        float now = Mth.lerp(partial, shutBefore, shut);
        if (b != null) {
            float in = b.inward(partial);
            int glow = (int) (90 * in * in) << 24 | TEAL;
            g.fill(0, 0, g.guiWidth(), g.guiHeight(), glow);
            int sweep = (int) ((mc.player.tickCount + partial) * 9 % (g.guiHeight() + 40)) - 20;
            for (int i = 0; i < 12; i++) { // the scan that measures you for it
                g.fill(0, sweep - i, g.guiWidth(), sweep - i + 1, (int) (70 * (1 - i / 12F) * (1 - in)) << 24 | TEAL);
            }
        }
        if (now > 0.001F && mc.options.getCameraType().isFirstPerson() && mc.player != null) {
            VisorHud.frame(g, mc.player.tickCount + partial, now * 1.15F, true);
        }
    }

    // ---- the light

    /** From the machine's eye to whoever is on {@code b}, camera-relative. */
    static void draw(PoseStack pose, MultiBufferSource buffers, TractorBeam b, Vec3 eye, Vec3 camera, float partial) {
        Entity who = b.getFirstPassenger();
        if (who == null) {
            return;
        }
        VertexConsumer out = buffers.getBuffer(RenderType.lightning());
        float age = b.tickCount + partial;
        float in = b.inward(partial);
        float size = who.getBbHeight();
        Vec3 to = who.getPosition(partial).add(0, size * 0.5, 0).subtract(camera);
        Vec3 along = to.subtract(eye);
        double length = along.length();
        if (length < 0.02) {
            return;
        }
        Vec3 dir = along.scale(1 / length);
        Vec3 side = Math.abs(dir.y) > 0.95 ? new Vec3(1, 0, 0) : dir.cross(new Vec3(0, 1, 0)).normalize();
        Vec3 up = side.cross(dir);
        // it runs past them, so they hang inside the light rather than on the end of it
        double reach = length + size * 0.6;
        float grow = Mth.clamp(b.outward() ? 1 : b.progress(partial) * 8, 0, 1);
        double wide = Math.max(0.03, size * 0.72) * grow;
        for (int i = 0; i < 9; i++) { // rings, running to the eye (or from it)
            double k = Mth.frac(i / 9F + (b.outward() ? 1 : -1) * age * 0.035F);
            ring(out, pose, eye.add(dir.scale(reach * k)), side, up, dir, radius(k, wide), 0.012 + 0.05 * k * size,
                    i % 3 == 0 ? AMBER : TEAL, (int) (150 * Math.sin(Math.PI * Math.min(1, k * 1.1))));
        }
        for (int s = 0; s < 6; s++) { // strands wound round it, tighter towards the eye
            Vec3 last = null;
            for (int i = 0; i <= 26; i++) {
                double k = i / 26.0;
                double a = s * Math.PI / 3 + k * 5 + age * 0.16;
                Vec3 n = side.scale(Math.cos(a)).add(up.scale(Math.sin(a)));
                Vec3 p = eye.add(dir.scale(reach * k)).add(n.scale(radius(k, wide)));
                if (last != null) {
                    Vec3 t = p.subtract(last).normalize().cross(n).scale(0.006 + 0.016 * k * size);
                    quad(out, pose, last.subtract(t), last.add(t), p.add(t), p.subtract(t), s % 3 == 0 ? AMBER : TEAL,
                            (int) (190 * (1 - k * 0.55)));
                }
                last = p;
            }
        }
        if (who != Minecraft.getInstance().getCameraEntity() || mine() == null) {
            TeselectaRenderers.beam(pose, buffers, eye, to, age, TEAL, 0.05F * (1.2F - in), 0.02);
        }
    }

    /** The funnel: narrow at the eye, opening late. */
    private static double radius(double k, double wide) {
        return 0.03 + (wide - 0.03) * k * k * (3 - 2 * k);
    }

    private static void ring(VertexConsumer out, PoseStack pose, Vec3 at, Vec3 side, Vec3 up, Vec3 dir, double r,
            double thick, int colour, int alpha) {
        Vec3 last = null;
        Vec3 d = dir.scale(thick);
        for (int i = 0; i <= 18; i++) {
            double a = i * Math.PI / 9;
            Vec3 p = at.add(side.scale(Math.cos(a) * r)).add(up.scale(Math.sin(a) * r));
            if (last != null) {
                quad(out, pose, last.subtract(d), last.add(d), p.add(d), p.subtract(d), colour, alpha);
            }
            last = p;
        }
    }

    private static void quad(VertexConsumer out, PoseStack pose, Vec3 a, Vec3 b, Vec3 c, Vec3 d, int colour, int alpha) {
        for (Vec3 v : new Vec3[] {a, b, c, d, d, c, b, a}) { // both sides
            TeselectaRenderers.vertex(out, pose, v, colour, alpha);
        }
    }
}
