package com.porcupinestudios.tardisrb.creature.silence.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.porcupinestudios.tardisrb.TardisRB;
import com.porcupinestudios.tardisrb.creature.silence.OrderAgent;
import com.porcupinestudios.tardisrb.creature.silence.item.EyeDriveItem;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.HumanoidMobRenderer;
import net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;

/** Draws an agent of the Order: a person like any player, one of several faces, sidearm up when it takes aim. */
final class OrderAgentRenderer extends HumanoidMobRenderer<OrderAgent, OrderAgentRenderer.Model> {
    /** How many skins {@code tools/silence_art.py} paints (its AGENTS table). */
    private static final int FACES = 4;
    private static final ResourceLocation[] SKINS = new ResourceLocation[FACES];

    private final Map<OrderAgent, Look> looks = new WeakHashMap<>();

    static {
        for (int i = 0; i < FACES; i++) {
            SKINS[i] = TardisRB.id("textures/entity/silent/agent_" + i + ".png");
        }
    }

    OrderAgentRenderer(EntityRendererProvider.Context context) {
        super(context, new Model(context.bakeLayer(ModelLayers.PLAYER)), 0.5F);
        addLayer(new HumanoidArmorLayer<>(this, new HumanoidModel<>(context.bakeLayer(ModelLayers.PLAYER_INNER_ARMOR)),
                new HumanoidModel<>(context.bakeLayer(ModelLayers.PLAYER_OUTER_ARMOR)), context.getModelManager()));
    }

    /** Under cover it is drawn as who it passes for, but not to somebody whose eye drive remembers its face. */
    @Override
    public void render(OrderAgent e, float yaw, float partial, PoseStack pose, MultiBufferSource buffers, int light) {
        LivingEntity look = e.covered() && !(Minecraft.getInstance().player != null
                && EyeDriveItem.working(Minecraft.getInstance().player)) ? look(e) : null;
        if (look == null) {
            super.render(e, yaw, partial, pose, buffers, light);
            return;
        }
        if (look.tickCount != e.tickCount) {
            look.tickCount = e.tickCount;
            look.walkAnimation.update(e.walkAnimation.speed(), 1);
        }
        look.setCustomName(e.getCustomName());
        // attributes aren't read from saved data on the client: the size comes from the agent, who has taken it on
        look.getAttribute(Attributes.SCALE).setBaseValue(e.getAttributeValue(Attributes.SCALE));
        look.setCustomNameVisible(entityRenderDispatcher.crosshairPickEntity == e);
        look.setPos(e.position());
        look.setYRot(e.getYRot());
        look.yRotO = e.yRotO;
        look.setXRot(e.getXRot());
        look.xRotO = e.xRotO;
        look.yBodyRot = e.yBodyRot;
        look.yBodyRotO = e.yBodyRotO;
        look.yHeadRot = e.yHeadRot;
        look.yHeadRotO = e.yHeadRotO;
        entityRenderDispatcher.getRenderer(look).render(look, yaw, partial, pose, buffers, light);
    }

    private LivingEntity look(OrderAgent e) {
        Look had = looks.get(e);
        if (had == null || !had.cover.equals(e.cover())) {
            had = new Look(e.cover(), EntityType.byString(e.cover().getString("id")).map(t -> t.create(e.level()))
                    .map(made -> {
                        made.load(e.cover());
                        return made instanceof LivingEntity l ? l : null;
                    }).orElse(null));
            looks.put(e, had);
        }
        return had.body;
    }

    /** A stand-in that is only drawn. */
    private record Look(CompoundTag cover, LivingEntity body) {}

    @Override
    public ResourceLocation getTextureLocation(OrderAgent e) {
        return SKINS[(int) Math.floorMod(e.getUUID().getLeastSignificantBits(), (long) FACES)];
    }

    static final class Model extends PlayerModel<OrderAgent> {
        Model(ModelPart root) {
            super(root, false);
        }

        @Override
        public void setupAnim(OrderAgent e, float swing, float amount, float age, float yaw, float pitch) {
            super.setupAnim(e, swing, amount, age, yaw, pitch);
            if (e.aiming()) {
                rightArm.xRot = -Mth.HALF_PI + head.xRot;
                rightArm.yRot = head.yRot - 0.06F;
                rightArm.zRot = 0;
                leftArm.xRot = -1.35F + head.xRot;
                leftArm.yRot = head.yRot + 0.72F;
                leftArm.zRot = 0;
            } else {
                // hands low and still: people drilled to stand and wait
                rightArm.zRot += 0.05F;
                leftArm.zRot -= 0.05F;
            }
            rightSleeve.copyFrom(rightArm);
            leftSleeve.copyFrom(leftArm);
        }
    }
}
