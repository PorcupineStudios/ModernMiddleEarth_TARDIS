package com.porcupinestudios.tardisrb.creature.kantrofarri.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.porcupinestudios.tardisrb.TardisRB;
import com.porcupinestudios.tardisrb.creature.kantrofarri.DreamNet;
import com.porcupinestudios.tardisrb.creature.kantrofarri.Kantrofarri;
import com.porcupinestudios.tardisrb.creature.kantrofarri.dream.Dreams;
import java.util.Optional;
import java.util.function.BooleanSupplier;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.ReceivingLevelScreen;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.player.Input;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.level.dimension.BuiltinDimensionTypes;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.MovementInputUpdateEvent;
import net.neoforged.neoforge.client.event.RegisterDimensionSpecialEffectsEvent;
import net.neoforged.neoforge.client.event.RegisterDimensionTransitionScreenEvent;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * A dreamer's screen: the crab over their eyes, eyelids, the ache in the right temple, the mist round the dream and
 * its stopped sun. And the question {@link DreamNet.Doubt}.
 */
@Mod(value = TardisRB.MOD_ID, dist = Dist.CLIENT)
public final class DreamClient {
    static final ModelLayerLocation CRAB = new ModelLayerLocation(TardisRB.id("kantrofarri"), "main");
    static final ModelLayerLocation FATHER_CHRISTMAS = new ModelLayerLocation(TardisRB.id("father_christmas"), "main");
    private static final ResourceLocation GRIP = TardisRB.id("textures/gui/kantrofarri/grip.png");
    /** After a crab comes off, won or lost: this long in the dark, then this long opening the eyes. */
    private static final int DAZED = 14;
    private static final int OPENING = 24;

    private static DreamNet.State state = DreamNet.State.AWAKE;
    /** Ticks since the eyes last changed. */
    private static int since = 1000;
    private static byte before = DreamNet.State.OPEN;
    private static float waking;
    private static float wakingO;
    private static float pain;
    private static int ticks;

    public DreamClient(IEventBus modBus) {
        modBus.addListener((EntityRenderersEvent.RegisterLayerDefinitions e) -> {
            e.registerLayerDefinition(CRAB, () -> JsonModel.read("kantrofarri"));
            e.registerLayerDefinition(FATHER_CHRISTMAS, () -> JsonModel.read("father_christmas"));
        });
        modBus.addListener((EntityRenderersEvent.RegisterRenderers e) -> {
            e.registerEntityRenderer(Kantrofarri.CRAB.get(), DreamCrabRenderer::new);
            e.registerEntityRenderer(Kantrofarri.SLEEPER.get(), SleeperRenderer::new);
            e.registerEntityRenderer(Kantrofarri.FATHER_CHRISTMAS.get(), FatherChristmasRenderer::new);
        });
        modBus.addListener((RegisterGuiLayersEvent e) -> e.registerAboveAll(TardisRB.id("dream"),
                DreamClient::render));
        // no loading screen on the way in or out: only the dark behind the eyelids
        modBus.addListener((RegisterDimensionTransitionScreenEvent e) -> {
            e.registerIncomingEffect(Dreams.DIMENSION, Dark::new);
            e.registerOutgoingEffect(Dreams.DIMENSION, Dark::new);
        });
        modBus.addListener((RegisterDimensionSpecialEffectsEvent e) -> e.register(Dreams.DIMENSION.location(),
                new DreamSky(DreamClient::like)));
        DreamNet.clientHandler = DreamClient::accept;
        var bus = NeoForge.EVENT_BUS;
        bus.addListener((ClientTickEvent.Post e) -> tick());
        bus.addListener((ClientPlayerNetworkEvent.LoggingOut e) -> accept(DreamNet.State.AWAKE));
        bus.addListener(DreamClient::input);
        bus.addListener(DreamClient::use);
        bus.addListener(DreamClient::fog);
    }

    /** Nothing at all, until the world is there. */
    private static final class Dark extends ReceivingLevelScreen {
        Dark(BooleanSupplier received, Reason reason) {
            super(received, reason);
        }

        @Override
        public void render(GuiGraphics g, int mouseX, int mouseY, float partial) {
            g.fill(0, 0, width, height, 0xFF000000);
            since = Math.min(since, 0); // the eyes open once there is something to see
        }

        @Override
        public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partial) {}
    }

    private static void accept(DreamNet.State s) {
        if (s.eyes() != state.eyes()) {
            before = state.eyes();
            since = 0;
        }
        state = s;
    }

    /** The dimension type of the place dreamt of. */
    private static DimensionType like() {
        var types = Minecraft.getInstance().level.registryAccess().registryOrThrow(Registries.DIMENSION_TYPE);
        DimensionType t = types.get(state.like());
        return t != null ? t : types.getOrThrow(BuiltinDimensionTypes.OVERWORLD);
    }

    private static boolean dreaming() {
        Minecraft mc = Minecraft.getInstance();
        return mc.level != null && mc.level.dimension().equals(Dreams.DIMENSION);
    }

    private static void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.isPaused()) {
            return;
        }
        ticks++;
        since++;
        wakingO = waking;
        waking += (state.waking() - waking) * 0.3F;
        pain += (state.pain() - pain) * 0.05F;
        if (dreaming() && state.sun() >= 0) {
            mc.level.setDayTime(state.sun());
        }
    }

    /** Eyes shut, on the way from one place to another: nothing the player presses does anything. */
    private static void input(MovementInputUpdateEvent e) {
        if (state.eyes() == DreamNet.State.SHUT) {
            Input in = e.getInput();
            in.forwardImpulse = in.leftImpulse = 0;
            in.up = in.down = in.left = in.right = in.jumping = in.shiftKeyDown = false;
        }
    }

    private static void use(InputEvent.InteractionKeyMappingTriggered e) {
        Minecraft mc = Minecraft.getInstance();
        if (state.eyes() == DreamNet.State.SHUT) {
            e.setCanceled(true);
            e.setSwingHand(false);
        } else if (e.isUseItem() && e.getHand() == InteractionHand.MAIN_HAND && mc.player != null
                && mc.player.isShiftKeyDown() && mc.player.getMainHandItem().isEmpty()) {
            HitResult hit = mc.hitResult;
            if (hit instanceof BlockHitResult b && hit.getType() == HitResult.Type.BLOCK) {
                PacketDistributor.sendToServer(new DreamNet.Doubt(Optional.of(b.getBlockPos())));
            } else if (hit == null || hit.getType() == HitResult.Type.MISS) {
                PacketDistributor.sendToServer(new DreamNet.Doubt(Optional.empty()));
            }
        }
    }

    /** The dream thins out into mist before its edge, wherever the dreamer stands. */
    private static void fog(ViewportEvent.RenderFog e) {
        if (state.fog() <= 0 || !dreaming()) {
            return;
        }
        Vec3 at = e.getCamera().getPosition();
        double off = Math.max(Math.abs(at.x - state.middle().getX() - 0.5), Math.abs(at.z - state.middle().getZ() - 0.5));
        float far = (float) Mth.clamp(state.fog() - off + 4, 14, state.fog());
        if (far < e.getFarPlaneDistance()) {
            e.setFarPlaneDistance(far);
            e.setNearPlaneDistance(Math.min(e.getNearPlaneDistance(), far * 0.35F));
            e.setCanceled(true);
        }
    }

    // ---------------------------------------------------------------- the screen

    private static void render(GuiGraphics g, DeltaTracker delta) {
        float partial = delta.getGameTimeDeltaPartialTick(false);
        float t = since + partial;
        int w = g.guiWidth();
        int h = g.guiHeight();
        if (pain > 0.01F && dreaming()) {
            ache(g, w, h, partial);
        }
        switch (state.eyes()) {
            case DreamNet.State.GRIPPED -> {
                // it lands: from too big to fitting, then it works at its hold
                float in = Mth.clamp(t / 5, 0, 1);
                float size = 1.02F + (1 - in) * (1 - in) * 1.4F + Mth.sin((ticks + partial) * 0.5F) * 0.015F;
                float shake = Mth.sin((ticks + partial) * 1.7F) * 3;
                g.pose().pushPose();
                g.pose().translate(w / 2F + shake, h / 2F, 0);
                g.pose().scale(size, size, 1);
                RenderSystem.enableBlend();
                g.blit(GRIP, -w / 2, -h / 2, w, h, 0, 0, 512, 288, 512, 288);
                RenderSystem.disableBlend();
                g.pose().popPose();
            }
            case DreamNet.State.SHUT -> lids(g, w, h, before == DreamNet.State.GRIPPED ? 1 : Mth.clamp(t / 6, 0, 1));
            default -> {
                float shut = Mth.lerp(partial, wakingO, waking);
                if (before != DreamNet.State.OPEN) {
                    // the same after a grip that was won as after one that was lost
                    float dark = before == DreamNet.State.GRIPPED ? DAZED : 0;
                    shut = Math.max(shut, 1 - Mth.clamp((t - dark) / OPENING, 0, 1));
                }
                if (shut > 0.004F) {
                    lids(g, w, h, shut);
                }
            }
        }
    }

    /** Eyelids: curved, soft at the edge. {@code shut} 0 open to 1 closed. */
    private static void lids(GuiGraphics g, int w, int h, float shut) {
        if (shut >= 0.995F) {
            g.fill(0, 0, w, h, 0xFF000000);
            return;
        }
        float gap = 1 - shut * shut * (3 - 2 * shut);
        int step = Math.max(1, w / 160);
        int soft = h / 9;
        for (int x = 0; x < w; x += step) {
            float c = (x + step * 0.5F) / w * 2 - 1;
            float half = h * 0.62F * gap * Mth.sqrt(Math.max(0, 1.15F - c * c * (1.15F - 0.55F * gap)));
            if (half >= h / 2F + soft) {
                continue;
            }
            int top = (int) (h / 2F - half);
            int bottom = (int) (h / 2F + half);
            g.fill(x, 0, x + step, top - soft, 0xFF000000);
            g.fillGradient(x, top - soft, x + step, top, 0xFF000000, 0x00000000);
            g.fillGradient(x, bottom, x + step, bottom + soft, 0x00000000, 0xFF000000);
            g.fill(x, bottom + soft, x + step, h, 0xFF000000);
        }
    }

    /** The ache: cold light coming and going at the right temple. */
    private static void ache(GuiGraphics g, int w, int h, float partial) {
        float beat = Mth.sin((ticks + partial) * (0.05F + pain * 0.1F));
        float a = pain * (0.35F + 0.25F * Math.max(0, beat));
        int wide = (int) (w * (0.12F + 0.22F * pain));
        int step = Math.max(1, wide / 48);
        for (int i = 0; i < wide; i += step) {
            float f = 1 - (float) i / wide;
            int alpha = (int) (Mth.clamp(a * f * f, 0, 1) * 255);
            int x = w - i - step;
            g.fillGradient(x, 0, x + step, h * 2 / 5, alpha << 24 | 0xDCE8FF, alpha << 24 | 0xE8B4B4);
            g.fillGradient(x, h * 2 / 5, x + step, h, alpha << 24 | 0xE8B4B4, (alpha / 6) << 24 | 0x802020);
        }
    }
}
