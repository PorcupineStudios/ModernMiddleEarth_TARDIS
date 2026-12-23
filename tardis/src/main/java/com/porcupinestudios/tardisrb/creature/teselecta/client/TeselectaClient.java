package com.porcupinestudios.tardisrb.creature.teselecta.client;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.vertex.PoseStack;
import com.porcupinestudios.ringbearer.api.client.disguise.DisguiseRendering;
import com.porcupinestudios.tardisrb.TardisRB;
import com.porcupinestudios.tardisrb.creature.teselecta.Antibody;
import com.porcupinestudios.tardisrb.creature.teselecta.Teselecta;
import com.porcupinestudios.tardisrb.creature.teselecta.TeselectaContent;
import com.porcupinestudios.tardisrb.creature.teselecta.TeselectaNet;
import com.porcupinestudios.tardisrb.creature.teselecta.TeselectaNet.Order;
import com.porcupinestudios.tardisrb.creature.teselecta.TractorBeam;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.event.RenderGuiLayerEvent;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.RenderPlayerEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;
import net.neoforged.neoforge.client.settings.IKeyConflictContext;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

/** The client side of the Teselecta: renderers, the pilot's keys, visor and hidden body, the beams. */
@Mod(value = TardisRB.MOD_ID, dist = Dist.CLIENT)
public final class TeselectaClient {
    private static final String CATEGORY = "key.categories.tardis_rb.teselecta";

    /** These keys work only at the controls, so they may share a key with anything else. */
    private static final IKeyConflictContext PILOTING = new IKeyConflictContext() {
        @Override
        public boolean isActive() {
            return (machine() != null || BridgeView.seated()) && Minecraft.getInstance().screen == null;
        }

        @Override
        public boolean conflicts(IKeyConflictContext other) {
            return other == this;
        }
    };

    static final KeyMapping SCAN = key("scan", GLFW.GLFW_KEY_R);
    static final KeyMapping SHAPE = key("shape", GLFW.GLFW_KEY_V);
    static final KeyMapping WARDROBE = key("wardrobe", GLFW.GLFW_KEY_X);
    static final KeyMapping BEAM = key("beam", GLFW.GLFW_KEY_B);
    static final KeyMapping SHRINK = key("miniaturise", GLFW.GLFW_KEY_N);
    static final KeyMapping SPEAK = key("speak", GLFW.GLFW_KEY_H);
    static final List<KeyMapping> KEYS = List.of(SCAN, SHAPE, WARDROBE, BEAM, SHRINK, SPEAK);

    private static KeyMapping key(String name, int code) {
        return new KeyMapping("key.tardis_rb.teselecta." + name, PILOTING, InputConstants.Type.KEYSYM, code, CATEGORY);
    }

    public TeselectaClient(IEventBus modBus) {
        modBus.addListener((EntityRenderersEvent.RegisterLayerDefinitions e) -> {
            e.registerLayerDefinition(TeselectaModels.MACHINE, TeselectaModels::machine);
            e.registerLayerDefinition(TeselectaModels.ANTIBODY, TeselectaModels::antibody);
        });
        modBus.addListener((EntityRenderersEvent.RegisterRenderers e) -> {
            e.registerEntityRenderer(TeselectaContent.TESELECTA.get(), TeselectaRenderers.Machine::new);
            e.registerEntityRenderer(TeselectaContent.ANTIBODY.get(), TeselectaRenderers.AntibodyRenderer::new);
            e.registerEntityRenderer(TeselectaContent.TRACTOR.get(),
                    net.minecraft.client.renderer.entity.NoopRenderer::new);
            e.registerEntityRenderer(TeselectaContent.OFFICER.get(), TeselectaRenderers.OfficerRenderer::new);
        });
        modBus.addListener((RegisterKeyMappingsEvent e) -> KEYS.forEach(e::register));
        modBus.addListener((RegisterGuiLayersEvent e) -> {
            e.registerBelow(VanillaGuiLayers.CROSSHAIR, TardisRB.id("teselecta_beam"), BeamView::render);
            e.registerBelow(VanillaGuiLayers.CROSSHAIR, TardisRB.id("teselecta_visor"), VisorHud::render);
            e.registerBelow(VanillaGuiLayers.CROSSHAIR, TardisRB.id("teselecta_bridge"), BridgeView::render);
        });
        DisguiseRendering.style(Teselecta.TILES, new TileFlip());
        DisguiseRendering.hide(TeselectaRenderers::inItsHead);
        TeselectaNet.onReadout = VisorHud::show;
        TeselectaNet.onWardrobe = WardrobeScreen::show;

        IEventBus game = NeoForge.EVENT_BUS;
        game.addListener(TeselectaClient::tick);
        BridgeView.register(game);
        BeamView.register(game);
        game.addListener(TeselectaClient::beams);
        game.addListener((RenderPlayerEvent.Pre e) -> {
            if (e.getEntity().getVehicle() instanceof Teselecta) {
                e.setCanceled(true); // inside it
            }
        });
        game.addListener((RenderHandEvent e) -> {
            if (machine() != null || TractorBeam.on(Minecraft.getInstance().player) != null) {
                e.setCanceled(true);
            }
        });
        game.addListener((RenderGuiLayerEvent.Pre e) -> {
            // the machine's hull stands in for the pilot's health while they are in it
            if (machine() != null && (e.getName().equals(VanillaGuiLayers.VEHICLE_HEALTH)
                    || e.getName().equals(VanillaGuiLayers.PLAYER_HEALTH)
                    || e.getName().equals(VanillaGuiLayers.ARMOR_LEVEL)
                    || e.getName().equals(VanillaGuiLayers.FOOD_LEVEL)
                    || e.getName().equals(VanillaGuiLayers.AIR_LEVEL))) {
                e.setCanceled(true);
            }
        });
    }

    /** The machine the local player is at the controls of. */
    @Nullable
    static Teselecta machine() {
        var player = Minecraft.getInstance().player;
        return player != null && player.getVehicle() instanceof Teselecta m && !m.offline() ? m : null;
    }

    static void order(Order order, int arg) {
        PacketDistributor.sendToServer(new TeselectaNet.Command(order, arg));
    }

    private static void tick(ClientTickEvent.Post e) {
        Minecraft mc = Minecraft.getInstance();
        Teselecta.jumpHeld = mc.screen == null && mc.options.keyJump.isDown();
        VisorHud.tick();
        BeamView.tick();
        BridgeView.tick();
        if (machine() == null && !BridgeView.seated()) {
            return;
        }
        send(SCAN, Order.SCAN);
        send(SHAPE, Order.TOGGLE);
        send(WARDROBE, Order.WARDROBE);
        send(SHRINK, Order.MINIATURISE);
        send(SPEAK, Order.SPEAK);
        while (BEAM.consumeClick()) {
            // held, not pressed
        }
        if (BEAM.isDown()) {
            order(Order.BEAM, 0);
        }
    }

    private static void send(KeyMapping key, Order order) {
        while (key.consumeClick()) {
            order(order, 0);
        }
    }

    /** Beams are drawn apart from the bodies: a disguised machine's own renderer never runs. */
    private static void beams(RenderLevelStageEvent e) {
        Minecraft mc = Minecraft.getInstance();
        if (e.getStage() != RenderLevelStageEvent.Stage.AFTER_ENTITIES || mc.level == null) {
            return;
        }
        float partial = e.getPartialTick().getGameTimeDeltaPartialTick(false);
        Vec3 camera = e.getCamera().getPosition();
        PoseStack pose = e.getPoseStack();
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        boolean any = false;
        for (Entity entity : mc.level.entitiesForRendering()) {
            float age = entity.tickCount + partial;
            if (entity instanceof Teselecta m) {
                Vec3 mouth = m.getEyePosition(partial).add(m.getViewVector(partial).scale(m.getBbWidth() * 0.55))
                        .add(0, -0.12, 0).subtract(camera);
                if (TeselectaRenderers.inItsHead(m)) {
                    // from in here it comes up from under the visor, not out of the pilot's nose
                    mouth = mouth.add(m.getViewVector(partial).scale(0.7)).add(0, -0.45, 0);
                }
                Entity burnt = m.beamTarget();
                if (burnt != null) {
                    TeselectaRenderers.beam(pose, buffers, mouth,
                            TeselectaRenderers.middle(burnt, partial).subtract(camera), age, 0xFF9A2E, 0.07F, 0.05);
                    any = true;
                }
                Entity scanned = m.scanTarget();
                if (scanned != null) {
                    sweep(pose, buffers, scanned, mouth.add(0, 0.12, 0), camera, partial, age);
                    any = true;
                }
            } else if (entity instanceof TractorBeam t && t.machine() != null) {
                Teselecta m = t.machine();
                BeamView.draw(pose, buffers, t, m.getEyePosition(partial).add(m.getViewVector(partial)
                        .scale(m.getBbWidth() * 0.45)).subtract(camera), camera, partial);
                any = true;
            } else if (entity instanceof Antibody a && a.intruder() != null && a.distanceTo(a.intruder()) < 9) {
                Vec3 eye = a.getEyePosition(partial).subtract(camera);
                TeselectaRenderers.beam(pose, buffers, eye, TeselectaRenderers.middle(a.intruder(), partial)
                        .subtract(camera), age, a.killing() ? 0xFF3A3A : 0x45E8D2, a.killing() ? 0.05F : 0.012F, 0.03);
                any = true;
            }
        }
        if (any) {
            buffers.endBatch(net.minecraft.client.renderer.RenderType.lightning());
        }
    }

    /** A scan: a fan of light from the eyes, going up and down the target. */
    private static void sweep(PoseStack pose, MultiBufferSource buffers, Entity target, Vec3 eye, Vec3 camera,
            float partial, float age) {
        double at = 0.5 + 0.5 * Math.sin(age * 0.35);
        Vec3 feet = target.getPosition(partial).subtract(camera);
        Vec3 side = feet.subtract(eye).multiply(1, 0, 1).normalize().cross(new Vec3(0, 1, 0))
                .scale(target.getBbWidth() * 0.6);
        Vec3 line = feet.add(0, target.getBbHeight() * at, 0);
        for (int i = -1; i <= 1; i++) {
            TeselectaRenderers.beam(pose, buffers, eye, line.add(side.scale(i)), age, 0x45E8D2, 0.012F, 0);
        }
    }

}
