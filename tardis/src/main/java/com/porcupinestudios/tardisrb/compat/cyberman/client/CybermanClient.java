package com.porcupinestudios.tardisrb.compat.cyberman.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.porcupinestudios.tardisrb.client.TardisBodyRenderer;
import com.porcupinestudios.tardisrb.entity.TardisBody;
import com.sapphic.zetaverse.cybus.mod.tardis.TardisExteriorBlockEntity;
import com.sapphic.zetaverse.cybus.mod.tardis.TardisExteriorContent;
import com.sapphic.zetaverse.cybus.mod.tardis.client.TardisDoorRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * The Cyberman Mod's exterior on our loose box (free flight, the time vortex, a crash): Kayla 2026-12-11, their flight
 * "compatible in our vortex". Drawn the way their own flying box is: a block entity of their exterior that stands in no
 * world, given to their renderer, turned so its doors face the way the box does. Client only (TardisClient).
 */
public final class CybermanClient {
    private static TardisDoorRenderer renderer;
    private static TardisExteriorBlockEntity shell;
    private static String model;
    private static Level shellLevel;
    /** Which way the doors of an unturned exterior face (yaw). */
    private static float doorYaw = 180;

    private CybermanClient() {}

    public static void register() {
        TardisBodyRenderer.setShellDrawer(CybermanClient::draw);
    }

    private static boolean draw(TardisBody body, String id, float yaw, float partialTick, PoseStack pose,
            MultiBufferSource buffers, int light) {
        try {
            if (renderer == null) {
                renderer = new TardisDoorRenderer();
            }
            if (shell == null || shellLevel != body.level() || !id.equals(model)) {
                shell = new TardisExteriorBlockEntity(BlockPos.ZERO,
                        TardisExteriorContent.EXTERIOR_BLOCK.get().defaultBlockState());
                shell.setLevel(body.level());
                CompoundTag tag = new CompoundTag();
                tag.putString("ExteriorId", id);
                tag.putBoolean("Open", false);
                shell.loadWithComponents(tag, body.registryAccess());
                model = id;
                shellLevel = body.level();
                Vec3 n = shell.portalFrame().normal();
                doorYaw = Direction.getNearest(n.x, 0, n.z).toYRot();
            }
            pose.pushPose();
            pose.mulPose(Axis.YP.rotationDegrees(doorYaw - yaw));
            pose.translate(-0.5, 0, -0.5);
            renderer.render(shell, partialTick, pose, buffers, light, OverlayTexture.NO_OVERLAY);
            pose.popPose();
            return true;
        } catch (RuntimeException e) {
            shell = null; // their alpha changed under us: our own box is drawn instead
            return false;
        }
    }
}
