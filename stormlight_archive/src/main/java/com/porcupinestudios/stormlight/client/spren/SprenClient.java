package com.porcupinestudios.stormlight.client.spren;

import com.porcupinestudios.stormlight.StormlightArchive;
import com.porcupinestudios.stormlight.client.JsonEntityModel;
import com.porcupinestudios.stormlight.entity.spren.RadiantSpren;
import com.porcupinestudios.stormlight.entity.spren.RadiantSprens;
import com.porcupinestudios.stormlight.entity.spren.SprenKind;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RegisterClientReloadListenersEvent;

/** The intelligent spren as seen: their rigs ({@code models/entity/spren}, from tools/spren.py) and renderer. */
public final class SprenClient {
    private SprenClient() {
    }

    public static void init(IEventBus modBus) {
        modBus.addListener((EntityRenderersEvent.RegisterLayerDefinitions e) -> {
            for (SprenKind kind : SprenKind.values()) {
                for (int look = 0; kind != SprenKind.CRYPTIC && look < kind.looks(); look++) { // a Cryptic is drawn (SprenRobe)
                    rig(e, kind.id() + "_" + look);
                }
            }
            rig(e, "ashspren_bones");
            rig(e, "mistspren_fog");
        });
        modBus.addListener((EntityRenderersEvent.RegisterRenderers e) -> {
            for (SprenKind kind : SprenKind.values()) {
                e.registerEntityRenderer(RadiantSprens.type(kind), c -> new SprenRenderer(c, kind));
            }
        });
        modBus.addListener((RegisterClientReloadListenersEvent e) -> e.registerReloadListener(new SprenLooks()));
        RadiantSpren.hiddenHere = SprenClient::hidden;
    }

    private static void rig(EntityRenderersEvent.RegisterLayerDefinitions e, String name) {
        e.registerLayerDefinition(layer(name), () -> JsonEntityModel.load("spren/" + name));
    }

    static ModelLayerLocation layer(String name) {
        return new ModelLayerLocation(StormlightArchive.id("spren/" + name), "main");
    }

    static ResourceLocation texture(String name) {
        return StormlightArchive.id("textures/entity/spren/" + name + ".png");
    }

    /** Whether this client's player must not see it. */
    static boolean hidden(RadiantSpren spren) {
        var player = Minecraft.getInstance().player;
        return player != null && spren.hiddenFrom(player);
    }
}
