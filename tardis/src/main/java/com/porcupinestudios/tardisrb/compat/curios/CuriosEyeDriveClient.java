package com.porcupinestudios.tardisrb.compat.curios;

import com.mojang.blaze3d.vertex.PoseStack;
import com.porcupinestudios.tardisrb.creature.silence.Silence;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ItemStack;
import top.theillusivec4.curios.api.SlotContext;
import top.theillusivec4.curios.api.client.CuriosRendererRegistry;
import top.theillusivec4.curios.api.client.ICurioRenderer;

/** Draws an eye drive worn in Curios' slot the way it looks as a helmet. */
public final class CuriosEyeDriveClient implements ICurioRenderer {
    private HumanoidModel<LivingEntity> model;

    private CuriosEyeDriveClient() {}

    public static void init() {
        CuriosRendererRegistry.register(Silence.EYE_DRIVE.get(), CuriosEyeDriveClient::new);
        CuriosRendererRegistry.register(Silence.CONFESSOR_DRIVE.get(), CuriosEyeDriveClient::new);
    }

    @Override
    public <T extends LivingEntity, M extends EntityModel<T>> void render(ItemStack stack, SlotContext slot,
            PoseStack pose, RenderLayerParent<T, M> parent, MultiBufferSource buffers, int light, float swing,
            float amount, float partial, float age, float yaw, float pitch) {
        if (!(parent.getModel() instanceof HumanoidModel<?> body) || !(stack.getItem() instanceof ArmorItem armor)) {
            return;
        }
        if (model == null) {
            model = new HumanoidModel<>(Minecraft.getInstance().getEntityModels().bakeLayer(
                    ModelLayers.PLAYER_OUTER_ARMOR));
        }
        model.setAllVisible(false);
        model.head.visible = true;
        model.head.copyFrom(body.head);
        model.young = body.young;
        for (var layer : armor.getMaterial().value().layers()) {
            model.renderToBuffer(pose, buffers.getBuffer(RenderType.armorCutoutNoCull(layer.texture(false))), light,
                    OverlayTexture.NO_OVERLAY);
        }
    }
}
