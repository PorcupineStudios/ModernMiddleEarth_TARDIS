package com.porcupinestudios.lotrport.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.porcupinestudios.lotrport.LotrPort;
import java.util.Optional;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ShieldItem;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;

/**
 * The LOTR shield a player wears, on their back (LOTRRenderShield): further out over a chestplate, and not while they
 * hold a real shield (that one draws in their hand, with its own stamped design if it has one).
 */
@EventBusSubscriber(modid = LotrPort.MOD_ID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public class ShieldLayer<M extends HumanoidModel<AbstractClientPlayer>> extends RenderLayer<AbstractClientPlayer, M> {
    /** How far the shield stands off the back, in blocks: bare, and over a chestplate (LOTR's 0.16 and 0.24 x 1.5). */
    static final float OFFSET = 0.24f;
    static final float OFFSET_ARMOUR = 0.36f;

    public ShieldLayer(RenderLayerParent<AbstractClientPlayer, M> parent) {
        super(parent);
    }

    @SubscribeEvent
    public static void addLayers(EntityRenderersEvent.AddLayers event) {
        for (PlayerSkin.Model skin : event.getSkins()) {
            if (event.getSkin(skin) instanceof PlayerRenderer renderer) {
                renderer.addLayer(new ShieldLayer<>(renderer));
            }
        }
    }

    /** Adds the layer to another player renderer (the race bodies, {@link RacePlayers}). */
    public static <M extends HumanoidModel<AbstractClientPlayer>> void addTo(
            LivingEntityRenderer<AbstractClientPlayer, M> renderer) {
        renderer.addLayer(new ShieldLayer<>(renderer));
    }

    @Override
    public void render(PoseStack pose, MultiBufferSource buffers, int light, AbstractClientPlayer player,
            float limbSwing, float limbSwingAmount, float partialTick, float ageInTicks, float netHeadYaw,
            float headPitch) {
        if (player.isInvisible()) {
            return;
        }
        Optional<String> shield = ShieldDesigns.worn(player.getId());
        if (shield.isEmpty() || player.getMainHandItem().getItem() instanceof ShieldItem
                || player.getOffhandItem().getItem() instanceof ShieldItem) {
            return;
        }
        boolean armour = !player.getItemBySlot(EquipmentSlot.CHEST).isEmpty();
        pose.pushPose();
        getParentModel().body.translateAndRotate(pose);
        ShieldDesigns.renderOnBack(shield.get(), pose, buffers, light, OverlayTexture.NO_OVERLAY,
                armour ? OFFSET_ARMOUR : OFFSET);
        pose.popPose();
    }
}
