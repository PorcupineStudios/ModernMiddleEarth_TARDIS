package com.porcupinestudios.stormlight.client.radiant;

import com.mojang.blaze3d.platform.InputConstants;
import com.porcupinestudios.stormlight.StormlightArchive;
import com.porcupinestudios.stormlight.radiant.Blade;
import com.porcupinestudios.stormlight.radiant.Radiant;
import com.porcupinestudios.stormlight.radiant.RadiantNet;
import com.porcupinestudios.stormlight.radiant.RadiantNet.Act;
import com.porcupinestudios.stormlight.radiant.RadiantNet.Action;
import com.porcupinestudios.stormlight.radiant.RadiantView;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.client.renderer.item.ItemProperties;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

/** The Radiants on the client: the keys, the Stormlight bar, the oath screen, the Blade's shapes and worn Plate. */
public final class RadiantClient {
    private static final String CATEGORY = "key.stormlight_archive.category";
    static final KeyMapping BREATHE = key("breathe", GLFW.GLFW_KEY_G);
    static final KeyMapping BLADE = key("blade", GLFW.GLFW_KEY_V);
    static final KeyMapping PLATE = key("plate", GLFW.GLFW_KEY_H);
    static final KeyMapping OATHS = key("oaths", GLFW.GLFW_KEY_O);

    private RadiantClient() {}

    private static KeyMapping key(String name, int code) {
        return new KeyMapping("key.stormlight_archive." + name, InputConstants.Type.KEYSYM, code, CATEGORY);
    }

    public static void init(IEventBus modBus) {
        modBus.addListener((RegisterKeyMappingsEvent e) -> {
            e.register(BREATHE);
            e.register(BLADE);
            e.register(PLATE);
            e.register(OATHS);
        });
        modBus.addListener((RegisterGuiLayersEvent e) ->
                e.registerAbove(VanillaGuiLayers.EXPERIENCE_BAR, StormlightArchive.id("stormlight_bar"), (g, delta) -> bar(g)));
        modBus.addListener((FMLClientSetupEvent e) -> e.enqueueWork(() -> {
            ItemProperties.register(Blade.ITEM.get(), StormlightArchive.id("shape"), (stack, level, entity, seed) -> {
                Blade.Mark m = stack.get(Blade.MARK.get());
                if (m == null) {
                    return 0;
                }
                return m.dead() ? 1 : switch (m.shape()) {
                    case "spear" -> 0.25f;
                    case "hammer" -> 0.5f;
                    case "shield" -> 0.75f;
                    default -> 0;
                };
            });
        }));
        modBus.addListener((EntityRenderersEvent.RegisterLayerDefinitions e) ->
                e.registerLayerDefinition(PlateLayer.LAYER, PlateLayer::createLayer));
        modBus.addListener((EntityRenderersEvent.AddLayers e) -> e.getSkins().forEach(skin -> {
            if (e.getSkin(skin) instanceof PlayerRenderer r) {
                r.addLayer(new PlateLayer(r, e.getEntityModels()));
            }
        }));
        NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post e) -> keys());
        RadiantNet.clientHandler = oaths -> {
            Minecraft mc = Minecraft.getInstance();
            if (mc.screen instanceof OathScreen s) {
                s.update(oaths);
            } else if (mc.screen == null) {
                mc.setScreen(new OathScreen(oaths));
            }
        };
    }

    private static void keys() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) {
            return;
        }
        boolean sneak = mc.player.isShiftKeyDown();
        while (BREATHE.consumeClick()) {
            send(sneak ? Action.RELEASE : Action.BREATHE);
        }
        while (BLADE.consumeClick()) {
            send(sneak ? Action.DEAD_BLADE : Action.BLADE);
        }
        while (PLATE.consumeClick()) {
            send(Action.PLATE);
        }
        while (OATHS.consumeClick()) {
            send(Action.OPEN);
        }
    }

    static void send(Action action) {
        PacketDistributor.sendToServer(new Act(action));
    }

    /** Held Stormlight, to the right of the hotbar; under it, Plate while it is worn or cracked. */
    private static void bar(GuiGraphics g) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.options.hideGui || mc.player.isSpectator()) {
            return;
        }
        RadiantView v = Radiant.view(mc.player);
        if (v.capacity() <= 0) {
            return;
        }
        int x = g.guiWidth() / 2 + 98;
        int y = g.guiHeight() - 20;
        strip(g, x, y, v.stormlight() / v.capacity(), 0xFFBFE9FF);
        if (v.unlocks().contains("shardplate") && (v.plate() || v.plateIntegrity() < 1)) {
            strip(g, x, y + 8, v.plateIntegrity(), 0xFF000000 | v.color());
        }
    }

    private static void strip(GuiGraphics g, int x, int y, float share, int color) {
        g.fill(x, y, x + 62, y + 6, 0xA0101820);
        g.fill(x + 1, y + 1, x + 1 + Math.round(60 * Math.clamp(share, 0, 1)), y + 5, color);
    }
}
