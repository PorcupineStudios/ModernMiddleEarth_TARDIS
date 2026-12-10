package com.porcupinestudios.tardisrb.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.porcupinestudios.tardisrb.TardisRB;
import com.porcupinestudios.tardisrb.block.ConsoleBlockEntity;
import com.porcupinestudios.tardisrb.progression.Control;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * Draws the Capaldi console room's models (Aaron, 2026-11-04): the console with its pedestal down to the lower deck,
 * the time rotor (glass and column bob, the ceiling rings turn opposite ways) and the arches. The room's walls and
 * floors are real blocks. The console's body is one plain colour (Aaron, 2026-11-08: a blank slate) with the small
 * control models standing on its six panels ({@link ControlModels}): each is drawn only once it is on the console
 * (repaired), posed from the console's state (levers over while on, dials at their notch, buttons pressing, gauges at
 * their value) with its lamps in a second, full-bright pass. The monitor stands over the side it was last turned to
 * and shows that side's readout, like the 1.7.10 mod's monitor.
 */
public final class ConsoleRenderer implements BlockEntityRenderer<ConsoleBlockEntity> {
    private static final ResourceLocation TEXTURE = TardisRB.id("textures/entity/capaldi/console.png");
    private static final ResourceLocation GLOW = TardisRB.id("textures/entity/capaldi/console_glow.png");
    private static final ResourceLocation PLAIN = TardisRB.id("textures/entity/capaldi/console_plain.png");

    private final Font font;

    public ConsoleRenderer(BlockEntityRendererProvider.Context context) {
        font = context.getFont();
    }

    @Override
    public void render(ConsoleBlockEntity be, float partialTick, PoseStack pose, MultiBufferSource buffers, int light,
            int overlay) {
        ConsoleModel model = ConsoleModel.get(be.style());
        float time = (be.getLevel() == null ? 0 : be.getLevel().getGameTime()) + partialTick;
        // the monitor glides round the rotor toward the angle it was last turned to
        float target = model.monitorTurn(be.monitorAngle());
        if (Float.isNaN(be.drawnAngle)) {
            be.drawnAngle = target;
        }
        be.drawnAngle += ConsoleModel.wrap(target - be.drawnAngle) * 0.12F;
        Matrix4f monitor = model.monitorMatrix(be.drawnAngle);
        boolean hasMonitor = be.shown().stream().anyMatch(c -> c.model().equals(Control.MONITOR));

        // Shader packs (Iris/Oculus) (2026-12-08: "make everything shader compatible"): only vanilla entity render
        // types, solid parts as cutout, glass as one translucent pass, and everything that glows drawn a second time
        // as RenderType.eyes (emissive, additive, no depth write), so packs light it as emissive and nothing z-fights.
        ResourceLocation bodyTex = model.bodyTexture.orElse(PLAIN);
        ResourceLocation bodyGlow = ResourceLocation.fromNamespaceAndPath(bodyTex.getNamespace(),
                bodyTex.getPath().replace(".png", "_glow.png"));
        // the machinery's drive speeds up in flight and slows when standing, without jumps
        float flight = be.value("flight");
        float now = time;
        float dt = Float.isNaN(be.drawnAt) ? 0 : Math.max(0, Math.min(5, now - be.drawnAt));
        be.drawnAt = now;
        float wanted = model.driveIdle + (model.driveFlight - model.driveIdle) * flight;
        be.driveSpeed += (wanted - be.driveSpeed) * Math.min(1, dt * 0.04F);
        be.drive = (be.drive + be.driveSpeed * dt) % 360000F;
        float glowLevel = model.glowIdle + (model.glowFlight - model.glowIdle) * flight;
        glowLevel *= 0.92F + 0.08F * (float) Math.sin(time * (0.21 + flight * 0.5)); // the valve's filament breathes

        VertexConsumer bodyVc = buffers.getBuffer(RenderType.entityCutoutNoCull(bodyTex));
        draw(model.part("body"), pose, bodyVc, light);
        for (ConsoleModel.Machine m : model.machines) {
            machine(model, m, be.drive, pose, bodyVc, light, 255);
        }
        VertexConsumer bodyLit = buffers.getBuffer(RenderType.eyes(bodyGlow));
        int g = Math.round(255 * Math.max(0, Math.min(1, glowLevel)));
        for (String e : model.emissive) {
            ConsoleModel.Machine moving = model.machines.stream().filter(m -> m.part().equals(e)).findFirst()
                    .orElse(null);
            if (moving != null) {
                machine(model, moving, be.drive, pose, bodyLit, LightTexture.FULL_BRIGHT, g);
            } else {
                draw(model.part(e), pose, bodyLit, LightTexture.FULL_BRIGHT, g);
            }
        }
        // each buffer is fetched just before it is drawn into: asking the source for another render type ends the
        // buffer before it, so a held VertexConsumer throws "Not building!" (crashed the Create console, 2026-12-10)
        for (int pass = 0; pass < 2; pass++) {
            boolean glow = pass == 1;
            int l = glow ? LightTexture.FULL_BRIGHT : light;
            RenderType solid = glow ? RenderType.eyes(GLOW) : RenderType.entityCutoutNoCull(TEXTURE);
            boolean shell = be.value("no_shell") == 0;
            // a console with its own texture (Create) draws its own shell on it (2026-12-09: the dome framework)
            RenderType shellType = model.ownRotor
                    ? glow ? RenderType.eyes(bodyGlow) : RenderType.entityCutoutNoCull(bodyTex)
                    : solid;
            if (shell) {
                draw(model.part("arches"), pose, buffers.getBuffer(shellType), l);
            }
            if (hasMonitor) {
                pose.pushPose();
                mul(pose, monitor);
                draw(model.part("ctl_" + ConsoleModel.MONITOR), pose, buffers.getBuffer(solid), l);
                pose.popPose();
            }
            // the rotor: the ceiling rings turn opposite ways, the column rises and falls inside the glass
            if (shell) {
                spin(model, "rotor_spinners", time * 0.6F, pose, buffers.getBuffer(shellType), l);
                spin(model, "rotor_spinner_mid", -time * 0.9F, pose, buffers.getBuffer(shellType), l);
            }
            ResourceLocation rotorTex = model.ownRotor ? glow ? bodyGlow : bodyTex : glow ? GLOW : TEXTURE;
            pose.pushPose();
            pose.translate(0, Math.sin(time * 0.08) * model.rotorBob, 0);
            draw(model.part("rotor_column"), pose, buffers.getBuffer(model.ownRotor
                    ? glow ? RenderType.eyes(rotorTex) : RenderType.entityCutoutNoCull(rotorTex)
                    : solid), l);
            pose.popPose();
        }
        // the rotor's glass: one translucent pass, after the solid parts
        draw(model.part("rotor_glass"), pose, buffers.getBuffer(RenderType.entityTranslucent(
                model.ownRotor ? bodyTex : TEXTURE)), light);
        // the small controls on the panels
        for (ConsoleBlockEntity.Shown c : be.shown()) {
            Optional<ControlModels.Model> m = ControlModels.get(c);
            Matrix4f place = c.model().equals(Control.MONITOR) ? null : model.placement(c);
            if (m.isEmpty() || place == null) {
                continue;
            }
            ControlModels.Pose posed = ControlModels.pose(m.get(), be, c, time);
            pose.pushPose();
            mul(pose, place);
            VertexConsumer vc = buffers.getBuffer(RenderType.entityCutoutNoCull(m.get().texture()));
            for (Map.Entry<String, ControlModels.Part> p : m.get().parts().entrySet()) {
                pose.pushPose();
                mul(pose, posed.of(p.getKey()));
                draw(p.getValue().quads(), pose, vc, light);
                pose.popPose();
            }
            VertexConsumer lamps = buffers.getBuffer(RenderType.eyes(m.get().glow()));
            for (Map.Entry<String, ControlModels.Part> p : m.get().parts().entrySet()) {
                if (!posed.lit().contains(p.getKey())) {
                    continue;
                }
                pose.pushPose();
                mul(pose, posed.of(p.getKey()));
                draw(p.getValue().quads(), pose, lamps, LightTexture.FULL_BRIGHT);
                pose.popPose();
            }
            pose.popPose();
        }
        // text last: asking for the font's buffer ends the batches above
        if (hasMonitor) {
            pose.pushPose();
            mul(pose, monitor);
            readout(be, model, pose, buffers);
            pose.popPose();
        }
    }

    /** Multiplies the pose (and its normals) by a rigid transform with an even scale. */
    private static void mul(PoseStack pose, Matrix4f m) {
        pose.last().pose().mul(m);
        pose.last().normal().mul(new Matrix3f(m).normal());
    }

    private static void spin(ConsoleModel model, String part, float degrees, PoseStack pose, VertexConsumer vc,
            int light) {
        pose.pushPose();
        pose.translate(model.pivotX, 0, model.pivotZ);
        pose.mulPose(Axis.YP.rotationDegrees(degrees));
        pose.translate(-model.pivotX, 0, -model.pivotZ);
        draw(model.part(part), pose, vc, light);
        pose.popPose();
    }

    /**
     * What the console knows (for the side the monitor stands over), written on the monitor's glass, sized to fit
     * (2026-11-19, Aaron: neater): the first line is a title, centred and underlined; each other line is "label<TAB>
     * value", drawn as two aligned columns (labels dim, values bright; ON green, off grey, warnings red).
     */
    private void readout(ConsoleBlockEntity be, ConsoleModel model, PoseStack pose, MultiBufferSource buffers) {
        List<String> lines = be.readout();
        if (model.glass.isEmpty() || lines.isEmpty()) {
            return;
        }
        ConsoleModel.Glass g = model.glass.get();
        net.minecraft.network.chat.Component title = net.minecraft.network.chat.Component.literal(lines.get(0))
                .withStyle(net.minecraft.ChatFormatting.UNDERLINE);
        int labelW = 0;
        int valueW = 0;
        for (int i = 1; i < lines.size(); i++) {
            String[] cols = lines.get(i).split("\t", 2);
            labelW = Math.max(labelW, font.width(cols[0]));
            valueW = Math.max(valueW, cols.length > 1 ? font.width(cols[1]) : 0);
        }
        int gap = labelW > 0 && valueW > 0 ? 10 : 0;
        int widest = Math.max(1, Math.max(font.width(title), labelW + gap + valueW));
        int height = 14 + (lines.size() - 1) * 10;
        float k = (float) Math.min(g.height() * 0.82 / height, g.width() * 0.86 / widest);
        pose.pushPose();
        Vec3 c = g.centre().add(g.normal().scale(0.004));
        pose.translate(c.x, c.y, c.z);
        Vec3 r = g.right();
        Vec3 u = g.up();
        Vec3 n = g.normal();
        Matrix4f basis = new Matrix4f((float) r.x, (float) r.y, (float) r.z, 0, (float) u.x, (float) u.y,
                (float) u.z, 0, (float) n.x, (float) n.y, (float) n.z, 0, 0, 0, 0, 1);
        pose.last().pose().mul(basis);
        pose.last().normal().mul(new Matrix3f(basis));
        pose.scale(k, -k, k);
        float left = -widest / 2F;
        float top = -height / 2F;
        font.drawInBatch(title, -font.width(title) / 2F, top, TITLE_COLOUR, false, pose.last().pose(), buffers,
                Font.DisplayMode.POLYGON_OFFSET, 0, LightTexture.FULL_BRIGHT);
        for (int i = 1; i < lines.size(); i++) {
            String[] cols = lines.get(i).split("\t", 2);
            float y = top + 14 + (i - 1) * 10;
            font.drawInBatch(cols[0], left, y, LABEL_COLOUR, false, pose.last().pose(), buffers,
                    Font.DisplayMode.POLYGON_OFFSET, 0, LightTexture.FULL_BRIGHT);
            if (cols.length > 1) {
                font.drawInBatch(cols[1], left + labelW + gap, y, valueColour(cols[1]), false, pose.last().pose(),
                        buffers, Font.DisplayMode.POLYGON_OFFSET, 0, LightTexture.FULL_BRIGHT);
            }
        }
        pose.popPose();
    }

    private static final int TITLE_COLOUR = 0xFFE8D088;
    private static final int LABEL_COLOUR = 0xFF9DB8D8;

    private static int valueColour(String value) {
        if (value.equals("ON")) {
            return 0xFF8CF08C;
        }
        if (value.equals("off")) {
            return 0xFF8A94A0;
        }
        if (value.endsWith("!")) {
            return 0xFFFF6A6A;
        }
        return 0xFFF2F6FA;
    }

    /** Draws a machine part turned (or pushed) by the drive angle. */
    private static void machine(ConsoleModel model, ConsoleModel.Machine m, float drive, PoseStack pose,
            VertexConsumer vc, int light, int colour) {
        pose.pushPose();
        float a = drive * m.ratio();
        if (m.move().isPresent()) {
            float k = 0.5F - 0.5F * (float) Math.cos(Math.toRadians(a));
            Vector3f d = m.move().get();
            pose.translate(d.x * k, d.y * k, d.z * k);
        } else {
            Vector3f p = m.pivot();
            pose.translate(p.x, p.y, p.z);
            pose.mulPose(new Quaternionf().rotateAxis((float) Math.toRadians(a), m.axis()));
            pose.translate(-p.x, -p.y, -p.z);
        }
        draw(model.part(m.part()), pose, vc, light, colour);
        pose.popPose();
    }

    private static void draw(List<ConsoleModel.Quad> quads, PoseStack pose, VertexConsumer vc, int light) {
        draw(quads, pose, vc, light, 255);
    }

    /** Draws quads; {@code colour} dims them evenly (for RenderType.eyes, where it sets how bright they glow). */
    private static void draw(List<ConsoleModel.Quad> quads, PoseStack pose, VertexConsumer vc, int light,
            int colour) {
        PoseStack.Pose p = pose.last();
        for (ConsoleModel.Quad q : quads) {
            for (int i = 0; i < 4; i++) {
                float[] v = q.v()[i];
                vc.addVertex(p, v[0], v[1], v[2]).setColor(colour, colour, colour, 255).setUv(v[3], v[4])
                        .setOverlay(OverlayTexture.NO_OVERLAY).setLight(light)
                        .setNormal(p, q.n()[0], q.n()[1], q.n()[2]);
            }
        }
    }

    @Override
    public boolean shouldRenderOffScreen(ConsoleBlockEntity be) {
        return true;
    }

    @Override
    public int getViewDistance() {
        return 96;
    }

    @Override
    public AABB getRenderBoundingBox(ConsoleBlockEntity be) {
        // the arches span the whole room and the pedestal reaches the lower deck
        return new AABB(be.getBlockPos()).inflate(12, 0, 12).expandTowards(0, 8, 0).expandTowards(0, -4, 0);
    }
}
