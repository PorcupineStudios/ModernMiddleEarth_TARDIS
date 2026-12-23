package com.porcupinestudios.ringbearer.api.client.race;

import com.porcupinestudios.ringbearer.api.race.RaceLook;
import com.porcupinestudios.ringbearer.api.race.Races;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer;
import net.minecraft.client.renderer.entity.layers.ItemInHandLayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RenderPlayerEvent;
import net.neoforged.neoforge.common.NeoForge;

/**
 * Draws a player whose race, or disguise, has a {@code model} on that body ({@link RaceBodies}) in place of the vanilla
 * player model: in the player's own skin converted to that body ({@link RaceSkins}) when the race has
 * {@code own_skin}, else in the race's skin. Drawn at the vanilla
 * player's size (15/16 of a model's), so the body fits the hitbox as a vanilla player's does: drawn at full size an
 * elf (scale 1.05) poked its head through a ceiling two blocks up. First person keeps vanilla's arm.
 */
public final class RaceRenderer {
    private static Renderer renderer;

    private RaceRenderer() {}

    public static void register(IEventBus modBus, ModContainer container) {
        container.registerConfig(ModConfig.Type.CLIENT, RaceClientConfig.SPEC, "ringbearer_api-race-client.toml");
        modBus.addListener(RaceRenderer::layers);
        NeoForge.EVENT_BUS.addListener((ClientPlayerNetworkEvent.LoggingOut e) -> Races.CLIENT_LOOKS.clear());
    }

    private static void layers(EntityRenderersEvent.AddLayers event) {
        if (renderer == null) { // AddLayers fires again on every resource reload
            NeoForge.EVENT_BUS.addListener(RaceRenderer::render);
        }
        renderer = new Renderer(event.getContext());
        RaceSkins.clear(); // resources reloaded: rebuild converted skins with the new rules
    }

    private static void render(RenderPlayerEvent.Pre event) {
        if (!(event.getEntity() instanceof AbstractClientPlayer player) || renderer == null
                || !RaceClientConfig.RACE_SKINS.get()) {
            return;
        }
        RaceLook look = Races.CLIENT_LOOKS.get(player.getUUID());
        if (look == null || look.model().isEmpty() || look.skin().isEmpty()
                || !renderer.models.containsKey(look.model().get())) {
            return; // vanilla draws them
        }
        ResourceLocation model = look.model().get();
        ResourceLocation skin = look.skin().get();
        if (look.ownSkin() && RaceClientConfig.OWN_SKINS.get()) {
            // getSkin() is the player's own here (RaceSkinMixin leaves own-skin races alone)
            boolean slim = player.getSkin().model() == net.minecraft.client.resources.PlayerSkin.Model.SLIM;
            skin = RaceSkins.get(player.getSkin().texture(), model, slim, look.female()).orElse(skin);
        }
        event.setCanceled(true);
        renderer.draw(player, model, skin, look.female(), event);
    }

    private static final class Renderer extends LivingEntityRenderer<AbstractClientPlayer,
            HumanoidModel<AbstractClientPlayer>> {
        private final Map<ResourceLocation, HumanoidModel<AbstractClientPlayer>> models = new HashMap<>();
        private ResourceLocation skin;

        Renderer(EntityRendererProvider.Context context) {
            super(context, new HumanoidModel<>(context.bakeLayer(ModelLayers.PLAYER)), 0.5f);
            RaceBodies.all().forEach((id, body) ->
                    models.put(id, body.model().apply(context.bakeLayer(body.layer()))));
            addLayer(new HumanoidArmorLayer<>(this,
                    new HumanoidModel<>(context.bakeLayer(ModelLayers.PLAYER_INNER_ARMOR)),
                    new HumanoidModel<>(context.bakeLayer(ModelLayers.PLAYER_OUTER_ARMOR)),
                    context.getModelManager()));
            addLayer(new ItemInHandLayer<>(this, context.getItemInHandRenderer()));
            addLayer(new CapeLayer<>(this)); // the humanoid model has no cloak
            RaceBodies.layers().forEach(layer -> addLayer(layer.apply(this)));
        }

        void draw(AbstractClientPlayer player, ResourceLocation body, ResourceLocation skin, boolean female,
                RenderPlayerEvent.Pre event) {
            this.skin = skin;
            model = models.get(body);
            model.crouching = player.isCrouching();
            RaceBodies.get(body).ifPresent(b -> b.fit().fit(model, player, female));
            HumanoidModel.ArmPose main = pose(player, InteractionHand.MAIN_HAND);
            HumanoidModel.ArmPose off = pose(player, InteractionHand.OFF_HAND);
            boolean right = player.getMainArm() == HumanoidArm.RIGHT;
            model.rightArmPose = right ? main : off;
            model.leftArmPose = right ? off : main;
            float yaw = Mth.lerp(event.getPartialTick(), player.yRotO, player.getYRot());
            render(player, yaw, event.getPartialTick(), event.getPoseStack(), event.getMultiBufferSource(),
                    event.getPackedLight());
        }

        /** The vanilla player renderer's arm poses, short of its spyglass, horn and brush cases. */
        private static HumanoidModel.ArmPose pose(AbstractClientPlayer player, InteractionHand hand) {
            ItemStack stack = player.getItemInHand(hand);
            if (stack.isEmpty()) {
                return HumanoidModel.ArmPose.EMPTY;
            }
            if (player.getUsedItemHand() == hand && player.getUseItemRemainingTicks() > 0) {
                switch (stack.getUseAnimation()) {
                    case BLOCK: return HumanoidModel.ArmPose.BLOCK;
                    case BOW: return HumanoidModel.ArmPose.BOW_AND_ARROW;
                    case SPEAR: return HumanoidModel.ArmPose.THROW_SPEAR;
                    case CROSSBOW: return HumanoidModel.ArmPose.CROSSBOW_CHARGE;
                    default: break;
                }
            }
            return HumanoidModel.ArmPose.ITEM;
        }

        /** PlayerRenderer's body tilts: elytra flight, and swimming or crawling (LivingEntityRenderer has neither). */
        @Override
        protected void setupRotations(AbstractClientPlayer player, com.mojang.blaze3d.vertex.PoseStack pose, float bob,
                float yBodyRot, float partialTick, float scale) {
            super.setupRotations(player, pose, bob, yBodyRot, partialTick, scale);
            float swim = player.getSwimAmount(partialTick);
            float xRot = player.getViewXRot(partialTick);
            if (player.isFallFlying()) {
                float t = player.getFallFlyingTicks() + partialTick;
                float lean = Mth.clamp(t * t / 100f, 0f, 1f);
                if (!player.isAutoSpinAttack()) {
                    pose.mulPose(com.mojang.math.Axis.XP.rotationDegrees(lean * (-90f - xRot)));
                }
                net.minecraft.world.phys.Vec3 look = player.getViewVector(partialTick);
                net.minecraft.world.phys.Vec3 move = player.getDeltaMovementLerped(partialTick);
                double m = move.horizontalDistanceSqr();
                double l = look.horizontalDistanceSqr();
                if (m > 0 && l > 0) {
                    double cos = (move.x * look.x + move.z * look.z) / Math.sqrt(m * l);
                    double side = move.x * look.z - move.z * look.x;
                    pose.mulPose(com.mojang.math.Axis.YP.rotation((float) (Math.signum(side) * Math.acos(cos))));
                }
            } else if (swim > 0f) {
                float target = player.isInWater() ? -90f - xRot : -90f;
                pose.mulPose(com.mojang.math.Axis.XP.rotationDegrees(Mth.lerp(swim, 0f, target)));
                if (player.isVisuallySwimming()) {
                    pose.translate(0f, -1f, 0.3f);
                }
            }
        }

        /** PlayerRenderer's 15/16: the player model is drawn a little smaller than a mob's. */
        @Override
        protected void scale(AbstractClientPlayer player, com.mojang.blaze3d.vertex.PoseStack pose, float partialTick) {
            pose.scale(0.9375f, 0.9375f, 0.9375f);
        }

        @Override
        public ResourceLocation getTextureLocation(AbstractClientPlayer player) {
            return skin;
        }
    }
}
