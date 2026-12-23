package com.porcupinestudios.stormlight.client.radiant;

import com.mojang.blaze3d.vertex.PoseStack;
import com.porcupinestudios.stormlight.StormlightArchive;
import com.porcupinestudios.stormlight.radiant.Radiant;
import com.porcupinestudios.stormlight.radiant.RadiantView;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.EntityModelSet;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;

/** Worn Plate over a player, in their order's colour: smooth layered shells, with crests at the shoulders. */
final class PlateLayer extends RenderLayer<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> {
    static final ModelLayerLocation LAYER = new ModelLayerLocation(StormlightArchive.id("shardplate"), "main");
    private static final ResourceLocation TEXTURE = StormlightArchive.id("textures/entity/radiant/oathplate.png");

    private final HumanoidModel<AbstractClientPlayer> model;

    PlateLayer(RenderLayerParent<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> parent, EntityModelSet models) {
        super(parent);
        model = new HumanoidModel<>(models.bakeLayer(LAYER));
    }

    static LayerDefinition createLayer() {
        MeshDefinition mesh = HumanoidModel.createMesh(new CubeDeformation(0.9f), 0);
        var root = mesh.getRoot();
        root.getChild("head").addOrReplaceChild("ridge", CubeListBuilder.create().texOffs(32, 0)
                .addBox(-1, -11, -4, 2, 3, 9), PartPose.ZERO);
        root.getChild("right_arm").addOrReplaceChild("crest", CubeListBuilder.create().texOffs(0, 34)
                .addBox(-5.5f, -4.5f, -3, 5, 4, 6), PartPose.rotation(0, 0, 0.3f));
        root.getChild("left_arm").addOrReplaceChild("crest", CubeListBuilder.create().texOffs(0, 34).mirror()
                .addBox(0.5f, -4.5f, -3, 5, 4, 6), PartPose.rotation(0, 0, -0.3f));
        return LayerDefinition.create(mesh, 64, 64);
    }

    @Override
    public void render(PoseStack pose, MultiBufferSource buffers, int light, AbstractClientPlayer player, float limbSwing,
            float limbSwingAmount, float partialTick, float ageInTicks, float netHeadYaw, float headPitch) {
        RadiantView v = Radiant.view(player);
        if (!v.plate() || player.isInvisible()) {
            return;
        }
        getParentModel().copyPropertiesTo(model);
        model.hat.visible = false;
        model.renderToBuffer(pose, buffers.getBuffer(RenderType.entityCutoutNoCull(TEXTURE)), light,
                OverlayTexture.NO_OVERLAY, 0xFF000000 | v.color());
    }
}
