package com.porcupinestudios.tardisrb.creature.angel.client;

import com.porcupinestudios.tardisrb.TardisRB;
import com.porcupinestudios.tardisrb.creature.angel.AngelContent;
import com.porcupinestudios.tardisrb.creature.angel.AngelNet;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.item.ItemProperties;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.network.PacketDistributor;

/** Draws angels and statues, and tells the server how wide the player's view is. Never referenced from common code. */
@EventBusSubscriber(modid = TardisRB.MOD_ID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class AngelClient {
    private static AngelNet.View told;

    private AngelClient() {}

    @SubscribeEvent
    public static void layers(EntityRenderersEvent.RegisterLayerDefinitions event) {
        event.registerLayerDefinition(AngelRenderer.LAYER, AngelModel::layer);
    }

    @SubscribeEvent
    public static void renderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(AngelContent.ANGEL.get(), AngelRenderer::new);
        event.registerBlockEntityRenderer(AngelContent.STATUE_ENTITY.get(), AngelStatueRenderer::new);
    }

    @SubscribeEvent
    public static void setup(FMLClientSetupEvent event) {
        event.enqueueWork(() -> ItemProperties.register(AngelContent.DRAWING.get(), TardisRB.id("grown"),
                (stack, level, holder, seed) -> {
                    var likeness = stack.get(AngelContent.LIKENESS.get());
                    var world = level != null ? level : Minecraft.getInstance().level;
                    return likeness == null || world == null ? 0 : likeness.at(world.getGameTime());
                }));
        NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post e) -> tick());
        NeoForge.EVENT_BUS.addListener((ClientPlayerNetworkEvent.LoggingOut e) -> told = null);
    }

    private static void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.getConnection() == null || mc.isPaused()) {
            return;
        }
        double fov = mc.options.fov().get() * mc.player.getFieldOfViewModifier();
        float tanY = (float) Math.tan(Math.toRadians(Math.min(170, fov) / 2));
        float tanX = tanY * mc.getWindow().getWidth() / Math.max(1, mc.getWindow().getHeight());
        if (told == null || Math.abs(told.tanX() - tanX) > 0.05 || Math.abs(told.tanY() - tanY) > 0.05) {
            told = new AngelNet.View(tanX, tanY);
            PacketDistributor.sendToServer(told);
        }
    }
}
