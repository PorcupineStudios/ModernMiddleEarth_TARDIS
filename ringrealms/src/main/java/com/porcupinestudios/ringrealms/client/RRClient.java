package com.porcupinestudios.ringrealms.client;

import com.porcupinestudios.ringrealms.RRContent;
import com.porcupinestudios.ringrealms.RingRealms;
import com.porcupinestudios.ringrealms.net.ColonyView;
import com.porcupinestudios.ringrealms.net.RRNet;
import net.minecraft.client.Minecraft;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.gui.ConfigurationScreen;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;

/** Client entry: the config screen (Mods > Config), the colonist renderer and animations, and the colony screens. */
@Mod(value = RingRealms.MOD_ID, dist = Dist.CLIENT)
public final class RRClient {
    public RRClient(IEventBus modBus, ModContainer container) {
        container.registerExtensionPoint(IConfigScreenFactory.class, ConfigurationScreen::new);
        modBus.addListener((EntityRenderersEvent.RegisterRenderers e) ->
                e.registerEntityRenderer(RRContent.COLONIST.get(), ColonistRenderer::new));
        modBus.addListener((net.neoforged.neoforge.client.event.RegisterClientReloadListenersEvent e) ->
                e.registerReloadListener(new ColonistAnimations()));
        modBus.addListener((net.neoforged.neoforge.client.event.RegisterMenuScreensEvent e) ->
                e.register(com.porcupinestudios.ringrealms.menu.ColonistMenu.TYPE.get(), ColonistScreen::new));
        RRNet.clientView = RRClient::view;
        RRNet.clientPlaque = RRClient::plaque;
        RRNet.clientMarket = RRClient::market;
        RRNet.clientLabels = PlaqueLabelRenderer::accept;
        RRNet.clientBark = BarkBubbles::accept;
        RRNet.clientPlanHud = PlanHud::accept;
        PlanHud.register(modBus);
        PlaqueLabelRenderer.register();
        ColonyKey.register(modBus);
    }

    private static void market(com.porcupinestudios.ringrealms.net.MarketView view) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.screen instanceof MarketScreen s && s.plaque().equals(view.plaque())) {
            s.update(view);
        } else {
            mc.setScreen(new MarketScreen(view));
        }
    }

    private static void plaque(com.porcupinestudios.ringrealms.net.PlaqueView view) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.screen instanceof PlaqueScreen s && (s.plaque().equals(view.plaque())
                || s.planning() && view.planning())) {
            s.update(view);
        } else {
            mc.setScreen(new PlaqueScreen(view));
        }
    }

    private static void view(ColonyView view) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.screen instanceof ColonyScreen s && s.colonyId().equals(view.head().id())) {
            s.update(view);
        } else if (mc.screen instanceof RuleEditorScreen r && r.colonyId().equals(view.head().id())) {
            r.update(view);
        } else {
            mc.setScreen(new ColonyScreen(view));
        }
    }
}
