package com.porcupinestudios.tardisrb.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.porcupinestudios.tardisrb.door.Doors;
import com.porcupinestudios.tardisrb.entity.TardisBody;
import com.porcupinestudios.tardisrb.progression.TardisContent;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import qouteall.imm_ptl.core.portal.Portal;

/**
 * Draws the loose police box ({@link TardisBody}) with the same model and looks as the block
 * ({@link ExteriorRenderer}), turned the way it faces, its doors swinging open and shut like the block's.
 */
public final class TardisBodyRenderer extends EntityRenderer<TardisBody> {
    /** Draws a box as another mod's exterior (compat/cyberman's client side); false to draw ours. */
    public interface ShellDrawer {
        /** Draws {@code shell} with its doors facing {@code yaw}, standing on the pose's origin. */
        boolean draw(TardisBody body, String shell, float yaw, float partialTick, PoseStack pose,
                MultiBufferSource buffers, int light);
    }

    private static ShellDrawer shellDrawer = (b, s, y, p, pose, buffers, light) -> false;

    public static void setShellDrawer(ShellDrawer drawer) {
        shellDrawer = drawer;
    }

    public TardisBodyRenderer(EntityRendererProvider.Context context) {
        super(context);
        shadowRadius = 0.6F;
    }

    @Override
    public void render(TardisBody body, float yaw, float partialTick, PoseStack pose, MultiBufferSource buffers,
            int light) {
        if (ExteriorRenderer.viewedFromInside(body.getBoundingBox().inflate(0.5))) {
            return;
        }
        PoliceBoxModel model = PoliceBoxModel.get();
        int look = Math.max(0, Math.min(ExteriorRenderer.LOOKS.length - 1, body.look()));
        pose.pushPose();
        float turn = Mth.rotLerp(partialTick, body.yRotO, body.getYRot());
        // flown: the box spins as it flies, for show (its collision box doesn't turn); open doors and their doorway
        // turn with it (Doors.spin, from the level's clock so the server's doorway agrees)
        float spin = Doors.spin(body, body.level().getGameTime() + partialTick);
        turn += spin;
        float shock = ShockRenderer.age(body, partialTick);
        ShockRenderer.wobble(body, shock, model.max[1] - model.min[1], pose);
        if (body.crashing()) {
            // crash landing: thrusters dead, it tumbles
            float t = body.tickCount + partialTick;
            float half = (model.max[1] - model.min[1]) / 2;
            pose.translate(0, half, 0);
            pose.mulPose(Axis.XP.rotationDegrees(32 * Mth.sin(t * 0.21F)));
            pose.mulPose(Axis.ZP.rotationDegrees(24 * Mth.sin(t * 0.16F + 1)));
            pose.translate(0, -half, 0);
        }
        if (!body.shell().isEmpty() && shellDrawer.draw(body, body.shell(), turn, partialTick, pose, buffers, light)) {
            pose.popPose();
            if (body.doorsOpen()) {
                keepDoorway(body, partialTick, spin);
            }
            super.render(body, yaw, partialTick, pose, buffers, light);
            return;
        }
        Quaternionf facing = Axis.YP.rotationDegrees(180 - turn);
        pose.mulPose(facing);
        float open = doorProgress(body, partialTick, model.swingTicks);
        float angle = model.swingDegrees * open * open * (3 - 2 * open);
        ExteriorRenderer.drawAll(model, angle, pose, buffers.getBuffer(RenderType.entityCutoutNoCull(getTextureLocation(
                body))), light);
        if (look >= model.glowFromLook) {
            ExteriorRenderer.drawAll(model, angle, pose, buffers.getBuffer(RenderType.entityCutoutNoCull(
                    ExteriorRenderer.GLOW)), LightTexture.FULL_BRIGHT);
        }
        ShockRenderer.draw(body, shock, model, facing, pose, buffers);
        pose.popPose();
        if (body.doorsOpen()) {
            keepDoorway(body, partialTick, spin);
        }
        super.render(body, yaw, partialTick, pose, buffers, light);
    }

    /**
     * Keeps the open doorway's portal on the box as drawn this frame: the server moves it too, but its update reaches
     * this client a tick or more after the box (flown from here, or lerped) has moved on.
     */
    private static void keepDoorway(TardisBody body, float partialTick, float spin) {
        Vec3 at = body.getPosition(partialTick);
        for (Portal p : body.level().getEntitiesOfClass(Portal.class, body.getBoundingBox().inflate(3),
                p -> Doors.TAG.equals(p.portalTag))) {
            Doors.place(p, null, body, at, spin);
        }
    }

    /** How far open the doors are drawn (0 shut, 1 open), moving toward the body's door state over the swing time. */
    private static float doorProgress(TardisBody body, float partialTick, float swingTicks) {
        float now = body.level().getGameTime() + partialTick;
        float delta = body.doorAnimTime < 0 ? swingTicks : Math.max(0, Math.min(swingTicks, now - body.doorAnimTime));
        body.doorAnimTime = now;
        float step = delta / Math.max(1, swingTicks);
        body.doorAnim = body.doorsDrawnOpen() ? Math.min(1, body.doorAnim + step) : Math.max(0, body.doorAnim - step);
        return body.doorAnim;
    }

    @Override
    public ResourceLocation getTextureLocation(TardisBody body) {
        return ExteriorRenderer.LOOKS[Math.max(0, Math.min(ExteriorRenderer.LOOKS.length - 1, body.look()))];
    }
}
