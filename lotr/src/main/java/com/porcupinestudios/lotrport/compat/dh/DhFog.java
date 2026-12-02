package com.porcupinestudios.lotrport.compat.dh;

import com.porcupinestudios.lotrport.LotrClientConfig;
import com.porcupinestudios.lotrport.LotrPort;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.FogRenderer;
import net.minecraft.world.level.material.FogType;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;

/**
 * Distant Horizons (optional): its far terrain is drawn past the vanilla view with DH's own fog, so where a region
 * look, a storm or the weather model's fog closes the vanilla fog in (Mordor's ash haze), the land beyond showed
 * clear. Each frame this reads the vanilla fog's final distance (after {@code client/Atmosphere} and
 * {@code client/vfx/Storms} have set it) and, while it is closed in, has DH's far fog end at the same distance in the
 * world's fog colour ({@link DhBridge}, through DH's config API, which overrides the player's settings only while it
 * is set and gives them back when cleared). Client config {@code compat.distantHorizonsFog}.
 */
@EventBusSubscriber(modid = LotrPort.MOD_ID, bus = EventBusSubscriber.Bus.GAME, value = Dist.CLIENT)
public final class DhFog {
    private static Boolean loaded;
    /** The vanilla terrain fog's far distance this frame (blocks), and the view distance (blocks). */
    private static float far = -1;
    private static float view = -1;

    private DhFog() {}

    private static boolean loaded() {
        if (loaded == null) {
            loaded = ModList.get() != null && ModList.get().isLoaded("distanthorizons");
        }
        return loaded;
    }

    @SubscribeEvent(priority = EventPriority.LOWEST, receiveCanceled = true)
    public static void fog(ViewportEvent.RenderFog event) {
        if (event.getMode() == FogRenderer.FogMode.FOG_TERRAIN && event.getType() == FogType.NONE) {
            far = event.getFarPlaneDistance();
            view = Minecraft.getInstance().gameRenderer.getRenderDistance();
        }
    }

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post event) {
        if (!loaded()) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        // closed in: the fog ends well short of the view (a look's fog, a storm, the model's fog)
        boolean closed = LotrClientConfig.COMPAT_DH_FOG.get() && mc.level != null && far > 0 && view > 0
                && far < view * 0.9f;
        try {
            DhBridge.apply(closed, far, view);
        } catch (LinkageError e) {
            LotrPort.LOG.warn("[dh] Distant Horizons' API isn't as expected, its fog is left alone: {}", e.toString());
            loaded = false;
        }
    }
}
