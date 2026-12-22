package com.porcupinestudios.tardisrb.creature.vashta.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.porcupinestudios.tardisrb.creature.vashta.VashtaTuning;
import com.porcupinestudios.tardisrb.creature.vashta.gear.PhotonTorchItem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

/** The photon torch's beam: a soft cone of light from the hand that holds it to what it meets. */
final class TorchBeam {
    private static final int SIDES = 16;

    private TorchBeam() {}

    static void render(RenderLevelStageEvent e) {
        Minecraft mc = Minecraft.getInstance();
        if (e.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES || mc.level == null) {
            return;
        }
        float partial = e.getPartialTick().getGameTimeDeltaPartialTick(false);
        Vec3 camera = e.getCamera().getPosition();
        RenderType type = RenderType.lightning(); // additive, untextured
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        VertexConsumer out = null;
        for (Player p : mc.level.players()) {
            if (!p.isUsingItem() || !(p.getUseItem().getItem() instanceof PhotonTorchItem)) {
                continue;
            }
            out = out == null ? buffers.getBuffer(type) : out;
            boolean mine = p == mc.player && mc.options.getCameraType().isFirstPerson();
            Vec3 look = p.getViewVector(partial);
            Vec3 side = look.cross(new Vec3(0, 1, 0));
            side = side.lengthSqr() < 1e-4 ? new Vec3(1, 0, 0) : side.normalize();
            Vec3 up = side.cross(look);
            boolean right = (p.getUsedItemHand() == InteractionHand.MAIN_HAND)
                    == (p.getMainArm() == net.minecraft.world.entity.HumanoidArm.RIGHT);
            double range = VashtaTuning.get().gear().torchRange();
            double length = PhotonTorchItem.length(p, range);
            Vec3 eye = p.getEyePosition(partial);
            Vec3 from = eye.add(side.scale(right ? 0.35 : -0.35)).add(up.scale(mine ? -0.28 : -0.55))
                    .add(look.scale(0.6));
            Vec3 to = eye.add(look.scale(length));
            float wide = (float) (length * Math.sqrt(1 / Mth.square(VashtaTuning.get().gear().torchCone()) - 1));
            PoseStack pose = e.getPoseStack();
            pose.pushPose();
            pose.translate(-camera.x, -camera.y, -camera.z);
            for (int shell = 1; shell <= 3; shell++) {
                cone(pose.last(), out, from, to, side, up, 0.05F * shell, wide * shell / 3F, 0.16F / shell);
            }
            pose.popPose();
        }
        if (out != null) {
            buffers.endBatch(type);
        }
    }

    private static void cone(PoseStack.Pose pose, VertexConsumer out, Vec3 from, Vec3 to, Vec3 side, Vec3 up, float r0,
            float r1, float alpha) {
        for (int i = 0; i < SIDES; i++) {
            Vec3 a = ring(side, up, i), b = ring(side, up, i + 1);
            point(pose, out, from.add(a.scale(r0)), alpha);
            point(pose, out, from.add(b.scale(r0)), alpha);
            point(pose, out, to.add(b.scale(r1)), 0.01F);
            point(pose, out, to.add(a.scale(r1)), 0.01F);
        }
    }

    private static Vec3 ring(Vec3 side, Vec3 up, int i) {
        float a = i * Mth.TWO_PI / SIDES;
        return side.scale(Mth.cos(a)).add(up.scale(Mth.sin(a)));
    }

    private static void point(PoseStack.Pose pose, VertexConsumer out, Vec3 p, float alpha) {
        out.addVertex(pose, (float) p.x, (float) p.y, (float) p.z).setColor(1, 0.95F, 0.75F, alpha);
    }
}
