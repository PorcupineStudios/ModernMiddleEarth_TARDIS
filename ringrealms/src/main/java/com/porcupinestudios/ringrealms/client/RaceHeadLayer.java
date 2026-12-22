package com.porcupinestudios.ringrealms.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.porcupinestudios.ringbearer.api.client.ColonistHeads;
import com.porcupinestudios.ringrealms.body.ColonistEntity;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;

/** Draws the head a race registered with the API ({@link ColonistHeads}) in place of, or over, the player model's. */
final class RaceHeadLayer extends RenderLayer<ColonistEntity, PlayerModel<ColonistEntity>> {
    private record Baked(ModelPart part, ColonistHeads.Head head) {}

    private final Map<String, Baked> heads = new HashMap<>();

    RaceHeadLayer(RenderLayerParent<ColonistEntity, PlayerModel<ColonistEntity>> parent,
            EntityRendererProvider.Context ctx) {
        super(parent);
        ColonistHeads.all().forEach((race, h) -> heads.put(race.toString(), new Baked(ctx.bakeLayer(h.layer()), h)));
    }

    /** Whether the player model's own head is hidden for this race. */
    boolean replaces(String race) {
        Baked b = heads.get(race);
        return b != null && b.head().replaces();
    }

    @Override
    public void render(PoseStack pose, MultiBufferSource buffers, int light, ColonistEntity entity, float limbSwing,
            float limbSwingAmount, float partialTick, float age, float yaw, float pitch) {
        Baked b = heads.get(entity.race());
        if (b == null || entity.isInvisible()) {
            return;
        }
        pose.pushPose();
        getParentModel().head.translateAndRotate(pose);
        b.part().render(pose, buffers.getBuffer(RenderType.entityCutoutNoCull(b.head().texture())), light,
                LivingEntityRenderer.getOverlayCoords(entity, 0));
        pose.popPose();
    }
}
