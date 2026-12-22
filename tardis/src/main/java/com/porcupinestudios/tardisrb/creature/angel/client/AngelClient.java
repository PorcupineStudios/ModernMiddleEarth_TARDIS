package com.porcupinestudios.tardisrb.creature.angel.client;

import com.mojang.blaze3d.platform.InputConstants;
import com.porcupinestudios.tardisrb.TardisRB;
import com.porcupinestudios.tardisrb.creature.angel.AngelContent;
import com.porcupinestudios.tardisrb.creature.angel.AngelNet;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;
import net.neoforged.neoforge.client.settings.KeyConflictContext;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

/**
 * The player's eyes: keys side by side as eyes are (V the left, B both, N the right), told to the server together with
 * how wide the view is. Never referenced from common code.
 */
@EventBusSubscriber(modid = TardisRB.MOD_ID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class AngelClient {
    private static final String CATEGORY = "key.categories.tardis_rb.angels";
    /** A tap shuts the eyes at least this long, in ticks: long enough to rest them, and for an angel to use. */
    private static final int LEAST = 3;

    static final KeyMapping LEFT = key("wink_left", GLFW.GLFW_KEY_V);
    static final KeyMapping BLINK = key("blink", GLFW.GLFW_KEY_B);
    static final KeyMapping RIGHT = key("wink_right", GLFW.GLFW_KEY_N);

    static AngelNet.Gaze gaze = AngelNet.Gaze.NOTHING;
    static boolean leftShut;
    static boolean rightShut;
    private static int tap;
    private static int forced;
    private static boolean hinted;
    private static AngelNet.Eyes told;

    private AngelClient() {}

    private static KeyMapping key(String name, int code) {
        return new KeyMapping("key.tardis_rb." + name, KeyConflictContext.IN_GAME, InputConstants.Type.KEYSYM, code,
                CATEGORY);
    }

    @SubscribeEvent
    public static void layers(EntityRenderersEvent.RegisterLayerDefinitions event) {
        event.registerLayerDefinition(AngelRenderer.LAYER, AngelModel::layer);
    }

    @SubscribeEvent
    public static void renderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(AngelContent.ANGEL.get(), AngelRenderer::new);
    }

    @SubscribeEvent
    public static void keys(RegisterKeyMappingsEvent event) {
        event.register(LEFT);
        event.register(BLINK);
        event.register(RIGHT);
    }

    /** The lids go over the world and under the HUD: eyes shut, you still know how you are. */
    @SubscribeEvent
    public static void gui(RegisterGuiLayersEvent event) {
        event.registerBelow(VanillaGuiLayers.CROSSHAIR, TardisRB.id("eyelids"), AngelHud::lids);
        event.registerAbove(VanillaGuiLayers.CROSSHAIR, TardisRB.id("eye"), AngelHud::eye);
    }

    @SubscribeEvent
    public static void setup(FMLClientSetupEvent event) {
        event.enqueueWork(() -> net.minecraft.client.renderer.item.ItemProperties.register(AngelContent.DRAWING.get(),
                TardisRB.id("grown"), (stack, level, holder, seed) -> {
                    var likeness = stack.get(AngelContent.LIKENESS.get());
                    var world = level != null ? level : Minecraft.getInstance().level;
                    return likeness == null || world == null ? 0 : likeness.at(world.getGameTime());
                }));
        AngelNet.gazeHandler = g -> {
            gaze = g;
            forced = g.blink();
        };
        NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post e) -> tick());
        NeoForge.EVENT_BUS.addListener((ClientPlayerNetworkEvent.LoggingOut e) -> {
            gaze = AngelNet.Gaze.NOTHING;
            told = null;
            forced = 0;
            tap = 0;
            leftShut = false;
            rightShut = false;
        });
    }

    /** Whether a blink they couldn't hold back has the eyes shut. */
    static boolean forced() {
        return forced > 0;
    }

    private static void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.getConnection() == null) {
            return;
        }
        if (mc.isPaused()) {
            return;
        }
        while (BLINK.consumeClick()) {
            tap = LEAST;
        }
        boolean both = BLINK.isDown() || tap > 0;
        tap = Math.max(0, tap - 1);
        forced = Math.max(0, forced - 1);
        leftShut = both || LEFT.isDown();
        rightShut = both || RIGHT.isDown();
        AngelHud.tick();
        if (gaze.watching() && !hinted) {
            hinted = true;
            mc.gui.setOverlayMessage(Component.translatable("tardis_angels.hint", LEFT.getTranslatedKeyMessage(),
                    BLINK.getTranslatedKeyMessage(), RIGHT.getTranslatedKeyMessage()), false);
        }
        double fov = mc.options.fov().get() * mc.player.getFieldOfViewModifier();
        float tanY = (float) Math.tan(Math.toRadians(Math.min(170, fov) / 2));
        float tanX = tanY * mc.getWindow().getWidth() / Math.max(1, mc.getWindow().getHeight());
        AngelNet.Eyes now = new AngelNet.Eyes(leftShut, rightShut, tanX, tanY);
        if (told == null || told.leftShut() != leftShut || told.rightShut() != rightShut
                || Math.abs(told.tanX() - tanX) > 0.05 || Math.abs(told.tanY() - tanY) > 0.05) {
            told = now;
            PacketDistributor.sendToServer(now);
        }
    }
}
