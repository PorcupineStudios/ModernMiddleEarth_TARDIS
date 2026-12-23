package com.porcupinestudios.stormlight.client.spren;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.porcupinestudios.stormlight.entity.spren.RadiantSpren;
import com.porcupinestudios.stormlight.entity.spren.SprenKind;
import com.porcupinestudios.stormlight.entity.spren.SprenTrail;
import javax.annotation.Nullable;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FastColor;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

/**
 * Draws one kind of intelligent spren in the form it has where it is: a person in Shadesmar ({@link #person}), and in
 * Roshar what people there see ({@link #small}).
 */
final class SprenRenderer extends EntityRenderer<RadiantSpren> {
    private static final float MODEL_HEIGHT = 2.0f; // every rig is 32 pixels tall
    private static final int ASH_STAGES = 6;        // tools/spren.py

    private final SprenKind kind;
    private final SprenModel[] bodies;
    @Nullable
    private final SprenModel inner; // an ashspren's bones, a mistspren's fog

    SprenRenderer(EntityRendererProvider.Context context, SprenKind kind) {
        super(context);
        this.kind = kind;
        bodies = new SprenModel[kind == SprenKind.CRYPTIC ? 0 : kind.looks()]; // a Cryptic is drawn, not a rig (SprenRobe)
        for (int i = 0; i < bodies.length; i++) {
            bodies[i] = new SprenModel(context.bakeLayer(SprenClient.layer(kind.id() + "_" + i)));
        }
        inner = switch (kind) {
            case ASHSPREN -> new SprenModel(context.bakeLayer(SprenClient.layer("ashspren_bones")));
            case MISTSPREN -> new SprenModel(context.bakeLayer(SprenClient.layer("mistspren_fog")));
            default -> null;
        };
        shadowRadius = 0.4f;
    }

    @Override
    public boolean shouldRender(RadiantSpren spren, Frustum frustum, double x, double y, double z) {
        return !SprenClient.hidden(spren) && super.shouldRender(spren, frustum, x, y, z);
    }

    @Override
    protected float getShadowRadius(RadiantSpren spren) {
        return spren.inPerson() ? shadowRadius : 0;
    }

    @Override
    public ResourceLocation getTextureLocation(RadiantSpren spren) {
        return kind == SprenKind.CRYPTIC ? SprenClient.texture("white") : SprenClient.texture(kind.id() + "_" + spren.look() + (spren.isDeadeye() ? "_dead" : ""));
    }

    @Override
    public void render(RadiantSpren spren, float yaw, float partial, PoseStack pose, MultiBufferSource buffers, int light) {
        float age = spren.tickCount + partial;
        if (spren.inPerson()) {
            person(spren, age, partial, pose, buffers, light);
        } else if (!spren.isDeadeye()) { // a dead one's body in Roshar is its Blade
            small(spren, age, partial, pose, buffers, light);
        } else {
            return;
        }
        super.render(spren, yaw, partial, pose, buffers, light);
    }

    // ---------------------------------------------------------------- Shadesmar

    private void person(RadiantSpren spren, float age, float partial, PoseStack pose, MultiBufferSource buffers, int light) {
        if (kind == SprenKind.CRYPTIC) {
            robe(spren, age, partial, pose, buffers, light);
            return;
        }
        pose.pushPose();
        body(spren, partial, spren.bodyHeight(true), pose);
        SprenModel model = bodies[spren.look()];
        animate(model, spren, age, partial);
        boolean dead = spren.isDeadeye();
        int overlay = LivingEntityRenderer.getOverlayCoords(spren, 0);
        ResourceLocation skin = getTextureLocation(spren);
        switch (kind) {
            case HIGHSPREN -> stars(model, dead, pose, buffers);
            case ASHSPREN -> {
                animate(inner, spren, age, partial);
                inner.renderToBuffer(pose, buffers.getBuffer(RenderType.entityCutoutNoCull(SprenClient.texture("ashspren_bones"))),
                        light, overlay, -1);
                ResourceLocation shown = dead ? skin
                        : SprenClient.texture("ashspren_" + spren.look() + "_" + ashStage(spren, age, partial));
                model.renderToBuffer(pose, buffers.getBuffer(RenderType.entityCutoutNoCull(shown)), light, overlay, -1);
            }
            case MISTSPREN -> {
                model.renderToBuffer(pose, buffers.getBuffer(RenderType.entityCutoutNoCull(skin)), light, overlay, -1);
                animate(inner, spren, age, partial);
                int fogLight = lit(light, 13);
                float drift = dead ? 0 : age * 0.006f;
                for (int i = 0; i < 3; i++) { // skins of fog, drifting apart, the outer ones thin wisps
                    inner.showTrunk(i == 0); // the wisps go round what is bare, not over its clothes
                    pose.pushPose();
                    float grow = 0.985f + i * 0.1f;
                    pose.scale(grow, 0.995f + i * 0.012f, grow);
                    VertexConsumer fog = buffers.getBuffer(RenderType.entityTranslucent(SprenClient.texture("fog")));
                    inner.renderToBuffer(pose, new SprenSkins.Fog(fog, i * 0.4f + drift * (1 + i * 0.6f) * (i == 1 ? -1 : 1),
                            FastColor.ARGB32.color(235 - i * 75, dead ? 0x8A8A92 : 0xF0F5FF)), fogLight, overlay, -1);
                    pose.popPose();
                }
            }
            case INKSPREN -> {
                model.renderToBuffer(pose, buffers.getBuffer(RenderType.entityCutoutNoCull(skin)), light, overlay, -1);
                if (!dead) {
                    sheen(model, 0, 0.3f, lit(light, 7), overlay, pose, buffers);
                }
            }
            case REACHER -> {
                model.renderToBuffer(pose, buffers.getBuffer(RenderType.entityCutoutNoCull(skin)), light, overlay, -1);
                if (!dead) {
                    sheen(model, 0xFFD890, 0.22f, light, overlay, pose, buffers);
                }
            }
            case PEAKSPREN -> {
                model.renderToBuffer(pose, buffers.getBuffer(RenderType.entityCutoutNoCull(skin)), light, overlay, -1);
                if (!dead) {
                    molten(model, spren, age, pose, buffers);
                }
            }
            case HONORSPREN -> model.renderToBuffer(pose, buffers.getBuffer(RenderType.entityCutoutNoCull(skin)),
                    dead ? light : lit(light, 11), overlay, -1);
            default -> model.renderToBuffer(pose, buffers.getBuffer(RenderType.entityCutoutNoCull(skin)), light, overlay, -1);
        }
        pose.popPose();
    }

    /** From the world's axes to those of a body turned to a yaw. */
    private static Vec3 turned(Vec3 v, float yaw) {
        double a = Math.toRadians(yaw);
        return own(v, new Vec3(Math.cos(a), 0, Math.sin(a)), SoftShapes.UP, new Vec3(-Math.sin(a), 0, Math.cos(a)));
    }

    /** A Cryptic: a robe of glass facets and, over it, its pattern. */
    private void robe(RadiantSpren spren, float age, float partial, PoseStack pose, MultiBufferSource buffers, int light) {
        pose.pushPose();
        float yaw = Mth.rotLerp(partial, spren.yBodyRotO, spren.yBodyRot);
        pose.mulPose(Axis.YP.rotationDegrees(-yaw));
        fall(spren, partial, pose);
        double s = spren.bodyHeight(true) / MODEL_HEIGHT * spren.getScale();
        pose.scale((float) s, (float) s, (float) s);
        Vec3 eye = turned(entityRenderDispatcher.camera.getPosition().subtract(spren.getPosition(partial)), yaw).scale(1 / s);
        double walk = Math.min(1, spren.walkAnimation.speed(partial));
        SprenRobe.draw(new WorldBrush(pose.last(), buffers, eye, light, 1), new SprenRobe.Stance(spren.look(), spren.isDeadeye(),
                (age + spren.getId() * 37 % 1000) / 20.0, Math.sin(spren.walkAnimation.position(partial) * 0.6662), walk));
        SprenFigures.symbol(spren, age, SprenRobe.HEAD, SprenRobe.HEAD_RADIUS, eye, pose.last(), buffers);
        pose.popPose();
    }

    private static void stars(SprenModel model, boolean dead, PoseStack pose, MultiBufferSource buffers) {
        VertexConsumer sky = buffers.getBuffer(RenderType.entityCutoutNoCull(SprenClient.texture(dead ? "stars_dead" : "stars")));
        model.renderToBuffer(pose, new SprenSkins.Stars(sky), LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, -1);
    }

    private static void sheen(SprenModel model, int tint, float strength, int light, int overlay, PoseStack pose,
            MultiBufferSource buffers) {
        VertexConsumer to = buffers.getBuffer(RenderType.entityTranslucent(SprenClient.texture("sheen")));
        model.renderToBuffer(pose, new SprenSkins.Sheen(to, tint, strength), light, overlay, -1);
    }

    /** The light in a peakspren's cracks, slowly brighter and darker like coals. */
    private void molten(SprenModel model, RadiantSpren spren, float age, PoseStack pose, MultiBufferSource buffers) {
        int k = (int) (255 * (0.5f + 0.14f * Mth.sin(age * 0.05f + spren.getId())));
        model.renderToBuffer(pose, buffers.getBuffer(RenderType.eyes(SprenClient.texture("peakspren_" + spren.look() + "_glow"))),
                LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, FastColor.ARGB32.color(255, k, k, k));
    }

    /** How much of an ashspren's skin is blown away: some of it, now and then, and more as it moves and stretches. */
    private static int ashStage(RadiantSpren spren, float age, float partial) {
        float t = age + spren.getId() * 37;
        float f = 0.35f + 0.35f * Mth.sin(t * 0.045f) + 0.2f * Mth.sin(t * 0.13f) + spren.walkAnimation.speed(partial) * 0.5f;
        return Mth.clamp((int) (f * ASH_STAGES), 0, ASH_STAGES - 1);
    }

    /** At least this much block light: it glows, but lights nothing else. */
    private static int lit(int light, int block) {
        return LightTexture.pack(Math.max(LightTexture.block(light), block), LightTexture.sky(light));
    }

    /** From the entity's feet to a model's own space, turned as the body is and scaled to a height in blocks. */
    private static void body(RadiantSpren spren, float partial, float height, PoseStack pose) {
        pose.mulPose(Axis.YP.rotationDegrees(180 - Mth.rotLerp(partial, spren.yBodyRotO, spren.yBodyRot)));
        fall(spren, partial, pose);
        float s = height / MODEL_HEIGHT * spren.getScale();
        pose.scale(-s, -s, s);
        pose.translate(0, -1.501f, 0);
    }

    private static void fall(RadiantSpren spren, float partial, PoseStack pose) {
        if (spren.deathTime > 0) {
            float f = Math.min(1, Mth.sqrt((spren.deathTime + partial - 1) / 20 * 1.6f));
            pose.mulPose(Axis.ZP.rotationDegrees(f * 90));
        }
    }

    private static void animate(SprenModel model, RadiantSpren spren, float age, float partial) {
        float bodyYaw = Mth.rotLerp(partial, spren.yBodyRotO, spren.yBodyRot);
        float headYaw = Mth.wrapDegrees(Mth.rotLerp(partial, spren.yHeadRotO, spren.yHeadRot) - bodyYaw);
        model.setupAnim(spren, spren.walkAnimation.position(partial), Math.min(1, spren.walkAnimation.speed(partial)), age, headYaw,
                Mth.lerp(partial, spren.xRotO, spren.getXRot()));
    }

    // ---------------------------------------------------------------- Roshar

    private void small(RadiantSpren spren, float age, float partial, PoseStack pose, MultiBufferSource buffers, int light) {
        SprenTrail trail = spren.trail();
        if (trail == null) {
            return; // not ticked yet
        }
        SprenLooks.Look look = SprenLooks.of(kind);
        Vec3 here = spren.getPosition(partial);
        if (look.figure().equals("pattern")) {
            SprenFigures.pattern(spren, trail, look, age, here, pose.last(), buffers, light);
            return;
        }
        if (kind == SprenKind.ASHSPREN) {
            SprenFigures.cracks(spren, trail, age, here, pose.last(), buffers);
        }
        double yaw = Math.toRadians(Mth.rotLerp(partial, spren.yBodyRotO, spren.yBodyRot));
        // its own space: forward, up and across, turned onto the wall when it climbs one
        Vec3 up = SoftShapes.UP;
        Vec3 ahead = new Vec3(-Math.sin(yaw), 0, Math.cos(yaw));
        if (trail.surface() != Direction.UP) {
            up = Vec3.atLowerCornerOf(trail.surface().getNormal());
            ahead = SoftShapes.UP;
        }
        Vec3 across = up.cross(ahead);
        Vec3 foot = SprenFigures.footing(spren, trail);
        double s = look.height() * spren.getScale();
        pose.pushPose();
        pose.translate(foot.x, foot.y, foot.z);
        pose.mulPose(new Matrix4f((float) across.x, (float) across.y, (float) across.z, 0, (float) up.x, (float) up.y, (float) up.z, 0,
                (float) ahead.x, (float) ahead.y, (float) ahead.z, 0, 0, 0, 0, 1));
        pose.scale((float) s, (float) s, (float) s);
        Vec3 eye = own(entityRenderDispatcher.camera.getPosition().subtract(here).subtract(foot), across, up, ahead).scale(1 / s);
        Vec3 flow = own(trail.flow(partial), across, up, ahead);
        double stride = Math.min(1, trail.flow(partial).length() * 2.5);
        var moment = new SprenWisps.Moment((age + spren.getId() * 37 % 1000) / 20.0, flow, trail.walked(partial) / s * 7, stride, trail.still(partial),
                spren.getId());
        // by day a halo only bleaches what is behind it
        double day = LightTexture.sky(light) / 15.0 * Mth.clamp(Mth.cos(spren.level().getSunAngle(partial)) * 3 + 0.5, 0, 1);
        SprenLooks.FIGURES.get(look.figure()).draw(new WorldBrush(pose.last(), buffers, eye, light, look.halo() * (1 - 0.6 * day)), moment, look.tint());
        pose.popPose();
    }

    private static Vec3 own(Vec3 v, Vec3 across, Vec3 up, Vec3 ahead) {
        return new Vec3(v.dot(across), v.dot(up), v.dot(ahead));
    }
}
