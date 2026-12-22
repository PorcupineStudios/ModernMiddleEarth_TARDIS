package com.porcupinestudios.tardisrb.creature.teselecta.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.porcupinestudios.tardisrb.TardisRB;
import com.porcupinestudios.tardisrb.creature.teselecta.Antibody;
import com.porcupinestudios.tardisrb.creature.teselecta.JusticeOfficer;
import com.porcupinestudios.tardisrb.creature.teselecta.Teselecta;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.HumanoidMobRenderer;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.layers.EyesLayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;
import qouteall.imm_ptl.core.render.context_management.PortalRendering;

/** Draws the machine (its own form), its antibodies, its officers, and every beam. */
final class TeselectaRenderers {
    private TeselectaRenderers() {}

    private static ResourceLocation entity(String name) {
        return TardisRB.id("textures/entity/teselecta/" + name + ".png");
    }

    /** Whether this view is from inside {@code e}'s head: its pilot's, or the one through its bridge's windows. */
    static boolean inItsHead(LivingEntity e) {
        if (!(e instanceof Teselecta m)) {
            return false;
        }
        if (PortalRendering.isRendering()) {
            return m.getBoundingBox().inflate(0.5).contains(PortalRendering.getRenderingPortal().getDestPos());
        }
        var mc = Minecraft.getInstance();
        return mc.player != null && mc.player.getVehicle() == m && mc.options.getCameraType().isFirstPerson();
    }

    static final class Machine extends HumanoidMobRenderer<Teselecta, TeselectaModels.Machine> {
        private static final ResourceLocation SKIN = entity("teselecta");
        private static final RenderType EYES = RenderType.eyes(entity("teselecta_eyes"));

        Machine(EntityRendererProvider.Context context) {
            super(context, new TeselectaModels.Machine(context.bakeLayer(TeselectaModels.MACHINE)), 0.45F);
            addLayer(new EyesLayer<>(this) {
                @Override
                public void render(PoseStack pose, MultiBufferSource buffers, int light, Teselecta m, float swing,
                        float amount, float partial, float age, float yaw, float pitch) {
                    if (!m.offline()) {
                        super.render(pose, buffers, light, m, swing, amount, partial, age, yaw, pitch);
                    }
                }

                @Override
                public RenderType renderType() {
                    return EYES;
                }
            });
        }

        @Override
        public ResourceLocation getTextureLocation(Teselecta m) {
            return SKIN;
        }
    }

    static final class AntibodyRenderer extends MobRenderer<Antibody, TeselectaModels.AntibodyModel> {
        private static final ResourceLocation SKIN = entity("antibody");
        private static final RenderType EYES = RenderType.eyes(entity("antibody_eyes"));

        AntibodyRenderer(EntityRendererProvider.Context context) {
            super(context, new TeselectaModels.AntibodyModel(context.bakeLayer(TeselectaModels.ANTIBODY)), 0.3F);
            addLayer(new EyesLayer<>(this) {
                @Override
                public RenderType renderType() {
                    return EYES;
                }
            });
        }

        @Override
        public ResourceLocation getTextureLocation(Antibody a) {
            return SKIN;
        }
    }

    static final class OfficerRenderer extends HumanoidMobRenderer<JusticeOfficer, HumanoidModel<JusticeOfficer>> {
        private static final ResourceLocation[] SKINS = {entity("officer_captain"), entity("officer_1"),
                entity("officer_2"), entity("officer_3")};

        OfficerRenderer(EntityRendererProvider.Context context) {
            super(context, new HumanoidModel<>(context.bakeLayer(ModelLayers.PLAYER)), 0.5F);
        }

        @Override
        public ResourceLocation getTextureLocation(JusticeOfficer o) {
            return o.captain() ? SKINS[0] : SKINS[1 + Math.floorMod(o.getUUID().hashCode(), SKINS.length - 1)];
        }
    }

    // ---- beams

    /**
     * A beam from {@code from} to {@code to} (camera-relative): a bright core in a wide, slowly turning glow, wavering
     * more the further it goes.
     */
    static void beam(PoseStack pose, MultiBufferSource buffers, Vec3 from, Vec3 to, float age, int colour,
            float width, double sway) {
        VertexConsumer out = buffers.getBuffer(RenderType.lightning());
        Vec3 along = to.subtract(from);
        Vec3 dir = along.normalize();
        Vec3 side = Math.abs(dir.y) > 0.95 ? new Vec3(1, 0, 0) : dir.cross(new Vec3(0, 1, 0)).normalize();
        Vec3 up = side.cross(dir);
        int parts = Mth.clamp((int) (along.length() * 3), 4, 40);
        for (int layer = 0; layer < 3; layer++) {
            float w = width * (layer == 0 ? 0.35F : layer == 1 ? 0.8F : 1.7F);
            int alpha = layer == 0 ? 220 : layer == 1 ? 80 : 28;
            int c = layer == 0 ? 0xFFFFFF : colour;
            for (int face = 0; face < 3; face++) {
                double a = face * Math.PI / 3 + age * 0.09;
                Vec3 n = side.scale(Math.cos(a) * w).add(up.scale(Math.sin(a) * w));
                Vec3 last = from;
                for (int i = 1; i <= parts; i++) {
                    float t = (float) i / parts;
                    double bow = sway * Math.sin(t * Math.PI);
                    Vec3 p = from.add(along.scale(t)).add(up.scale(Math.sin(t * 9 - age * 0.9) * bow))
                            .add(side.scale(Math.cos(t * 7 - age * 0.7) * bow));
                    vertex(out, pose, last.subtract(n), c, alpha);
                    vertex(out, pose, last.add(n), c, alpha);
                    vertex(out, pose, p.add(n), c, alpha);
                    vertex(out, pose, p.subtract(n), c, alpha);
                    // and the back of it: this render type draws only the side that faces you
                    vertex(out, pose, p.subtract(n), c, alpha);
                    vertex(out, pose, p.add(n), c, alpha);
                    vertex(out, pose, last.add(n), c, alpha);
                    vertex(out, pose, last.subtract(n), c, alpha);
                    last = p;
                }
            }
        }
    }

    private static void vertex(VertexConsumer out, PoseStack pose, Vec3 p, int colour, int alpha) {
        Vector3f v = pose.last().pose().transformPosition((float) p.x, (float) p.y, (float) p.z, new Vector3f());
        out.addVertex(v.x, v.y, v.z).setColor(colour >> 16 & 255, colour >> 8 & 255, colour & 255, alpha);
    }

    static Vec3 middle(Entity e, float partial) {
        return e.getPosition(partial).add(0, e.getBbHeight() * 0.6, 0);
    }

}
