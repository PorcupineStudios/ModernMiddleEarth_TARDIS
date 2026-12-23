package com.porcupinestudios.tardisrb.creature.kantrofarri.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.porcupinestudios.tardisrb.creature.kantrofarri.Sleeper;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;

/** A host, on its back or up and walking, with the crab over its face: a player in their own skin, or the creature. */
final class SleeperRenderer extends EntityRenderer<Sleeper> {
    private static final float LIES_AT = 0.16F;

    /** The creature drawn for a sleeper; never in the world. */
    private static final class Stand {
        CompoundTag look;
        LivingEntity body;
        int ticked;
    }

    private final PlayerModel<Sleeper> wide;
    private final PlayerModel<Sleeper> slim;
    private final CrabModel crab;
    private final Map<Sleeper, Stand> stands = new WeakHashMap<>();

    SleeperRenderer(EntityRendererProvider.Context context) {
        super(context);
        wide = new PlayerModel<>(context.bakeLayer(ModelLayers.PLAYER), false);
        slim = new PlayerModel<>(context.bakeLayer(ModelLayers.PLAYER_SLIM), true);
        crab = new CrabModel(context.bakeLayer(DreamClient.CRAB));
        shadowRadius = 0.4F;
    }

    @Override
    public void render(Sleeper s, float entityYaw, float partial, PoseStack stack, MultiBufferSource buffers, int light) {
        stack.pushPose();
        LivingEntity creature = creature(s);
        float height = creature != null ? creature.getBbHeight() : 1.8F;
        // from here +z is the way it faces, y is up along its body
        stack.mulPose(Axis.YP.rotationDegrees(-Mth.rotLerp(partial, s.yBodyRotO, s.yBodyRot)));
        if (!s.up()) {
            stack.translate(0, LIES_AT, height / 2);
            stack.mulPose(Axis.XP.rotationDegrees(-90));
        }
        int overlay = OverlayTexture.pack(0, s.hurtTime > 0 || s.deathTime > 0);
        float swing = s.walkAnimation.position(partial);
        float amount = s.up() ? s.walkAnimation.speed(partial) : 0;
        if (creature != null) {
            Minecraft.getInstance().getEntityRenderDispatcher().getRenderer(creature).render(creature, 0, partial,
                    stack, buffers, light);
        } else {
            person(s, swing, amount, s.tickCount + partial, stack, buffers, light, overlay);
        }
        if (s.hasCrab()) {
            stack.pushPose();
            float eyes = creature != null ? creature.getEyeHeight() : 1.6F;
            stack.translate(0, eyes, 0.29F);
            stack.mulPose(Axis.YP.rotationDegrees(180));
            stack.scale(-0.5F, -0.5F, 0.5F);
            crab.grip(s.tickCount + partial, 0);
            crab.renderToBuffer(stack, buffers.getBuffer(RenderType.entityCutoutNoCull(DreamCrabRenderer.TEXTURE)),
                    light, overlay);
            stack.popPose();
        }
        stack.popPose();
        super.render(s, entityYaw, partial, stack, buffers, light);
    }

    private void person(Sleeper s, float swing, float amount, float age, PoseStack stack, MultiBufferSource buffers,
            int light, int overlay) {
        PlayerSkin skin = skin(s);
        PlayerModel<Sleeper> model = skin.model() == PlayerSkin.Model.SLIM ? slim : wide;
        model.young = false;
        model.crouching = false;
        model.setupAnim(s, swing, amount, age, 0, s.up() ? 12 + 6 * Mth.sin(age * 0.05F) : 0);
        if (s.up()) { // hands out, feeling for whoever it can't see
            model.rightArm.xRot = -1.35F + Mth.sin(age * 0.07F) * 0.12F;
            model.leftArm.xRot = -1.35F - Mth.sin(age * 0.07F) * 0.12F;
            model.rightArm.yRot = -0.12F;
            model.leftArm.yRot = 0.12F;
        } else {
            model.rightArm.zRot = 0.12F;
            model.leftArm.zRot = -0.12F;
        }
        model.rightSleeve.copyFrom(model.rightArm);
        model.leftSleeve.copyFrom(model.leftArm);
        stack.pushPose();
        stack.mulPose(Axis.YP.rotationDegrees(180));
        stack.scale(-0.9375F, -0.9375F, 0.9375F);
        stack.translate(0, -1.501F, 0);
        model.renderToBuffer(stack, buffers.getBuffer(RenderType.entityTranslucent(skin.texture())), light, overlay);
        stack.popPose();
    }

    private static PlayerSkin skin(Sleeper s) {
        UUID owner = s.owner().orElse(s.getUUID());
        var connection = Minecraft.getInstance().getConnection();
        PlayerInfo info = connection == null ? null : connection.getPlayerInfo(owner);
        return info != null ? info.getSkin() : DefaultPlayerSkin.get(owner);
    }

    /** The creature inside, drawn standing at the origin and facing +z; null for a person. */
    private LivingEntity creature(Sleeper s) {
        CompoundTag look = s.look();
        if (look.isEmpty()) {
            return null;
        }
        Stand stand = stands.computeIfAbsent(s, k -> new Stand());
        if (!look.equals(stand.look)) {
            stand.look = look;
            stand.body = EntityType.create(look, s.level()).orElse(null) instanceof LivingEntity l ? l : null;
        }
        LivingEntity b = stand.body;
        if (b == null) {
            return null;
        }
        b.setCustomName(null);
        b.setYRot(0);
        b.yRotO = b.yBodyRot = b.yBodyRotO = b.yHeadRot = b.yHeadRotO = 0;
        b.setXRot(0);
        b.xRotO = 0;
        b.hurtTime = s.hurtTime;
        b.tickCount = s.tickCount;
        if (stand.ticked != s.tickCount) {
            stand.ticked = s.tickCount;
            b.walkAnimation.update(s.up() ? s.walkAnimation.speed() : 0, 0.4F);
        }
        return b;
    }

    @Override
    protected boolean shouldShowName(Sleeper s) {
        return s.role() == Sleeper.Role.BODY && entityRenderDispatcher.distanceToSqr(s) < 64
                && s == entityRenderDispatcher.crosshairPickEntity;
    }

    @Override
    public ResourceLocation getTextureLocation(Sleeper s) {
        return skin(s).texture();
    }
}
