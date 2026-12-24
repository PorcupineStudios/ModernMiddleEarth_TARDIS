package com.porcupinestudios.tardisrb.creature.silurian.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.porcupinestudios.tardisrb.creature.silurian.SilurianNet;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

/** Heat ray beams: a white-hot line in an orange glow, gone in a third of a second. */
final class BeamRenderer {
    private static final float LIFE = 7;
    private static final List<Shot> SHOTS = new ArrayList<>();

    private record Shot(Vec3 from, Vec3 to, long born) {}

    private BeamRenderer() {}

    static void add(SilurianNet.Beam beam) {
        if (Minecraft.getInstance().level != null) {
            SHOTS.add(new Shot(beam.from(), beam.to(), Minecraft.getInstance().level.getGameTime()));
        }
    }

    static void render(RenderLevelStageEvent event) {
        var level = Minecraft.getInstance().level;
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES || SHOTS.isEmpty()) {
            return;
        }
        if (level == null) {
            SHOTS.clear();
            return;
        }
        float now = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        long time = level.getGameTime();
        SHOTS.removeIf(s -> time - s.born > LIFE || time < s.born);
        Vec3 eye = event.getCamera().getPosition();
        PoseStack pose = event.getPoseStack();
        pose.pushPose();
        pose.translate(-eye.x, -eye.y, -eye.z);
        MultiBufferSource.BufferSource buffers = Minecraft.getInstance().renderBuffers().bufferSource();
        VertexConsumer out = buffers.getBuffer(RenderType.lightning());
        for (Shot s : SHOTS) {
            float left = Math.max(0, 1 - (time - s.born + now) / LIFE);
            strip(out, pose.last(), s, eye, 0.16F * left, 255, 90, 20, (int) (110 * left));
            strip(out, pose.last(), s, eye, 0.045F, 255, 225, 170, (int) (255 * left));
        }
        buffers.endBatch(RenderType.lightning());
        pose.popPose();
    }

    /** A flat strip turned to the eye. */
    private static void strip(VertexConsumer out, PoseStack.Pose pose, Shot s, Vec3 eye, float half, int r, int g, int b, int a) {
        Vec3 side = s.to.subtract(s.from).cross(s.from.subtract(eye)).normalize().scale(half);
        // both ways round, since the back of a face isn't drawn
        for (Vec3 v : new Vec3[] {s.from.add(side), s.to.add(side), s.to.subtract(side), s.from.subtract(side),
                s.from.subtract(side), s.to.subtract(side), s.to.add(side), s.from.add(side)}) {
            out.addVertex(pose, (float) v.x, (float) v.y, (float) v.z).setColor(r, g, b, a);
        }
    }
}
