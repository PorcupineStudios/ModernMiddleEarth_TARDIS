package com.porcupinestudios.lotrport.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.porcupinestudios.lotrport.faction.Alignment;
import com.porcupinestudios.lotrport.net.HudNet;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;

/**
 * LOTR's floating alignment pop-ups (LOTREntityAlignmentBonus, LOTRRenderAlignmentBonus), from LOTR's art: over a kill
 * or a quest giver, the alignment ring from {@code gui/alignment.png} beside the change ("+2.0") in LOTR's gold
 * bordered text, and under it what earned it ("Gondor Soldier", "Mini-quest"). A faction other than the one on the
 * bar draws at half size with its name ("+2.0 (Rohan...)"). It hangs where it appeared, seen through walls, for 80
 * ticks (longer for big changes) and fades over its last quarter. The server picks the faction (see
 * {@code AlignmentHud.popup}). Client only.
 */
@EventBusSubscriber(modid = "lotr_port", value = Dist.CLIENT)
public final class AlignmentPopups {
    private static final List<Popup> ACTIVE = new ArrayList<>();

    private record Popup(HudNet.AlignmentBonus bonus, long start) {}

    private AlignmentPopups() {}

    public static void receive(HudNet.AlignmentBonus bonus) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level != null) {
            ACTIVE.add(new Popup(bonus, mc.level.getGameTime()));
        }
    }

    @SubscribeEvent
    static void render(RenderLevelStageEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES || mc.level == null || ACTIVE.isEmpty()) {
            return;
        }
        float now = mc.level.getGameTime() + event.getPartialTick().getGameTimeDeltaPartialTick(false);
        Camera camera = event.getCamera();
        Vec3 cam = camera.getPosition();
        PoseStack pose = event.getPoseStack();
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        Font font = mc.font;
        for (Iterator<Popup> it = ACTIVE.iterator(); it.hasNext(); ) {
            Popup p = it.next();
            HudNet.AlignmentBonus b = p.bonus();
            float age = now - p.start();
            int life = Math.max(1, b.life());
            if (age >= life || age < -life) { // a new level's clock: drop old ones
                it.remove();
                continue;
            }
            float health = age / life;
            float alpha = Mth.clamp(health < 0.75f ? 1f : (1f - health) / 0.25f, 0f, 1f);
            pose.pushPose();
            pose.translate(b.x() - cam.x, b.y() - cam.y, b.z() - cam.z);
            pose.mulPose(camera.rotation());
            pose.scale(0.025f, -0.025f, 0.025f);
            draw(pose, buffers, font, b, alpha);
            pose.popPose();
        }
        buffers.endBatch();
    }

    /** LOTR's renderBonusText: the ring and the change, then the title under it. */
    private static void draw(PoseStack pose, MultiBufferSource.BufferSource buffers, Font font,
            HudNet.AlignmentBonus b, float alpha) {
        String amount = Alignment.format(b.amount());
        Component line = b.watched() ? Component.literal(amount)
                : Component.literal(amount + " (").append(b.faction()).append("...)");
        pose.pushPose();
        if (!b.watched()) {
            pose.scale(0.5f, 0.5f, 1f);
        }
        int x = -Mth.floor((font.width(line) + 18) / 2.0);
        int y = -16;
        ring(pose.last().pose(), buffers, x, y - 5, alpha);
        text(pose.last().pose(), buffers, font, line, x + 18, y, alpha);
        y += 14;
        text(pose.last().pose(), buffers, font, b.title(), -Mth.floor(font.width(b.title()) / 2.0), y, alpha);
        pose.popPose();
    }

    /** The alignment ring (alignment.png, 0, 36), seen through walls. */
    private static void ring(Matrix4f m, MultiBufferSource buffers, int x, int y, float alpha) {
        VertexConsumer vc = buffers.getBuffer(RenderType.textSeeThrough(AlignmentBarArt.TEXTURE));
        float u0 = 0f;
        float u1 = 16f / 256f;
        float v0 = 36f / 256f;
        float v1 = 52f / 256f;
        int a = Math.round(alpha * 255);
        vc.addVertex(m, x, y + 16, 0).setColor(255, 255, 255, a).setUv(u0, v1).setLight(LightTexture.FULL_BRIGHT);
        vc.addVertex(m, x + 16, y + 16, 0).setColor(255, 255, 255, a).setUv(u1, v1).setLight(LightTexture.FULL_BRIGHT);
        vc.addVertex(m, x + 16, y, 0).setColor(255, 255, 255, a).setUv(u1, v0).setLight(LightTexture.FULL_BRIGHT);
        vc.addVertex(m, x, y, 0).setColor(255, 255, 255, a).setUv(u0, v0).setLight(LightTexture.FULL_BRIGHT);
    }

    /**
     * LOTR's drawAlignmentText in the world: gold, bordered in black, seen through walls. The see-through text type
     * sorts its quads by distance when drawn, so the border is drawn first on its own, or it could land on the gold.
     */
    private static void text(Matrix4f m, MultiBufferSource.BufferSource buffers, Font font, Component text, int x,
            int y, float alpha) {
        int a = Mth.clamp((int) (alpha * 255f), 4, 255) << 24;
        for (int dx = -1; dx <= 1; dx++) {
            for (int dy = -1; dy <= 1; dy++) {
                if (dx != 0 || dy != 0) {
                    font.drawInBatch(text.getString(), x + dx, y + dy, a, false, m, buffers,
                            Font.DisplayMode.SEE_THROUGH, 0, LightTexture.FULL_BRIGHT);
                }
            }
        }
        buffers.endBatch();
        font.drawInBatch(text, x, y, a | AlignmentBarArt.TEXT_COLOUR, false, m, buffers, Font.DisplayMode.SEE_THROUGH,
                0, LightTexture.FULL_BRIGHT);
        buffers.endBatch();
    }
}
