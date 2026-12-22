package com.porcupinestudios.tardisrb.creature.silence.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.porcupinestudios.tardisrb.TardisRB;
import com.porcupinestudios.tardisrb.creature.silence.Silence;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.HumanoidArm;
import net.neoforged.neoforge.client.event.RenderArmEvent;

/** The tally marks on a player's arms, for everyone to see, their own bare hand in first person included. */
final class TallyLayer extends RenderLayer<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> {
    /** The marks each texture shows ({@code STAGES} in {@code tools/silence_art.py}). */
    private static final int[] STAGES = {1, 2, 3, 4, 5, 8, 12, 18, 26, 40};
    private static boolean drawingArm;

    TallyLayer(RenderLayerParent<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> parent) {
        super(parent);
    }

    /** The texture for this many marks, or null for none. */
    static ResourceLocation texture(int marks) {
        int stage = 0;
        for (int s : STAGES) {
            if (marks >= s) {
                stage = s;
            }
        }
        return stage == 0 ? null : TardisRB.id("textures/entity/silent/tally_" + stage + ".png");
    }

    @Override
    public void render(PoseStack pose, MultiBufferSource buffers, int light, AbstractClientPlayer p, float swing,
            float amount, float partial, float age, float yaw, float pitch) {
        ResourceLocation t = texture(Silence.tally(p));
        if (t != null && !p.isInvisible()) {
            getParentModel().renderToBuffer(pose, buffers.getBuffer(RenderType.entityTranslucent(t)), light,
                    LivingEntityRenderer.getOverlayCoords(p, 0));
        }
    }

    /** First person: draws the arm as always, then the marks on it. */
    static void arm(RenderArmEvent event) {
        AbstractClientPlayer p = event.getPlayer();
        ResourceLocation t = texture(Silence.tally(p));
        if (drawingArm || t == null || !(Minecraft.getInstance().getEntityRenderDispatcher().getRenderer(p)
                instanceof PlayerRenderer renderer)) {
            return;
        }
        boolean right = event.getArm() == HumanoidArm.RIGHT;
        drawingArm = true;
        try {
            if (right) {
                renderer.renderRightHand(event.getPoseStack(), event.getMultiBufferSource(), event.getPackedLight(), p);
            } else {
                renderer.renderLeftHand(event.getPoseStack(), event.getMultiBufferSource(), event.getPackedLight(), p);
            }
        } finally {
            drawingArm = false;
        }
        PlayerModel<AbstractClientPlayer> m = renderer.getModel();
        ModelPart arm = right ? m.rightArm : m.leftArm;
        ModelPart sleeve = right ? m.rightSleeve : m.leftSleeve;
        var vc = event.getMultiBufferSource().getBuffer(RenderType.entityTranslucent(t));
        arm.render(event.getPoseStack(), vc, event.getPackedLight(), OverlayTexture.NO_OVERLAY);
        sleeve.render(event.getPoseStack(), vc, event.getPackedLight(), OverlayTexture.NO_OVERLAY);
        event.setCanceled(true);
    }
}
