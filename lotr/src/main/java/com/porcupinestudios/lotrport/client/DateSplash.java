package com.porcupinestudios.lotrport.client;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.porcupinestudios.lotrport.LotrClientConfig;
import com.porcupinestudios.lotrport.LotrPort;
import com.porcupinestudios.lotrport.progress.Calendar;
import java.io.Reader;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.GsonHelper;
import net.minecraft.util.Mth;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;

/**
 * LOTR's morning date: when a new Middle-earth day dawns (and on joining), today's Shire Reckoning date
 * ({@link Calendar#describe}) fades in near the top of the screen and away again. Timing, size and colour from
 * {@code assets/<ns>/hud/date_splash.json}; client config {@code hud.dateSplash}. Client only.
 */
@EventBusSubscriber(modid = LotrPort.MOD_ID, bus = EventBusSubscriber.Bus.GAME, value = Dist.CLIENT)
public final class DateSplash {
    private static final ResourceLocation FILE = LotrPort.id("hud/date_splash.json");
    private static JsonObject data;
    /** The last day seen (-1 = none yet this session). */
    private static long lastDay = -1;
    private static Component text;
    private static int age = -1;

    private DateSplash() {}

    static void layers(RegisterGuiLayersEvent event) {
        event.registerAbove(VanillaGuiLayers.TITLE, LotrPort.id("date_splash"), DateSplash::render);
    }

    static JsonObject data() {
        if (data == null) {
            data = new JsonObject();
            try {
                var res = Minecraft.getInstance().getResourceManager().getResource(FILE);
                if (res.isPresent()) {
                    try (Reader r = res.get().openAsReader()) {
                        data = JsonParser.parseReader(r).getAsJsonObject();
                    }
                }
            } catch (Exception e) {
                LotrPort.LOG.warn("[hud] couldn't read the date splash: {}", e.toString());
            }
        }
        return data;
    }

    /** Forgets the data (a resource reload). */
    public static void reload() {
        data = null;
    }

    /** Shows today's date now (also the devscript's {@code date} hook). */
    public static void show() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level != null) {
            text = Calendar.describe(mc.level);
            age = 0;
        }
    }

    /** Ticks left on screen, or -1 when none is showing. */
    public static int age() {
        return age;
    }

    @SubscribeEvent
    public static void loggedOut(ClientPlayerNetworkEvent.LoggingOut event) {
        lastDay = -1;
        age = -1;
    }

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null || mc.isPaused()) {
            return;
        }
        if (age >= 0 && ++age > total()) {
            age = -1;
        }
        if (!LotrClientConfig.DATE_SPLASH.get()
                || !LotrAmbience.inMiddleEarth(mc.level, mc.player.blockPosition())) {
            return;
        }
        // the day turns at the data's dawn tick (0 = sunrise in Minecraft's day)
        long day = Math.floorDiv(mc.level.getDayTime() - GsonHelper.getAsInt(data(), "dawn_tick", 0), 24000L);
        if (lastDay < 0) {
            lastDay = day;
            if (GsonHelper.getAsBoolean(data(), "on_join", true)) {
                show();
            }
        } else if (day != lastDay) {
            // a new day (or /time set): show it once; a step back in time also shows the date there
            lastDay = day;
            show();
        }
    }

    private static int total() {
        JsonObject d = data();
        return GsonHelper.getAsInt(d, "fade_in", 20) + GsonHelper.getAsInt(d, "hold", 100)
                + GsonHelper.getAsInt(d, "fade_out", 40);
    }

    /** How opaque the text is at an age (ticks, with partial ticks). */
    static float alpha(float t) {
        JsonObject d = data();
        float in = Math.max(1, GsonHelper.getAsInt(d, "fade_in", 20));
        float hold = GsonHelper.getAsInt(d, "hold", 100);
        float out = Math.max(1, GsonHelper.getAsInt(d, "fade_out", 40));
        if (t < in) {
            return t / in;
        }
        if (t < in + hold) {
            return 1;
        }
        return Mth.clamp(1 - (t - in - hold) / out, 0, 1);
    }

    private static void render(GuiGraphics g, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        if (age < 0 || text == null || mc.options.hideGui) {
            return;
        }
        float a = alpha(age + delta.getGameTimeDeltaPartialTick(false));
        int alpha = (int) (a * 255);
        if (alpha < 8) {
            return; // the font draws alpha under 4 as opaque
        }
        JsonObject d = data();
        float scale = GsonHelper.getAsFloat(d, "scale", 1.5f);
        int rgb = 0xF0E2B6;
        try {
            rgb = Integer.parseInt(GsonHelper.getAsString(d, "color", "#f0e2b6").replace("#", ""), 16);
        } catch (NumberFormatException ignored) {
        }
        var pose = g.pose();
        pose.pushPose();
        pose.translate(g.guiWidth() / 2f, g.guiHeight() * GsonHelper.getAsFloat(d, "y", 0.36f), 0);
        pose.scale(scale, scale, 1);
        int w = mc.font.width(text);
        g.drawString(mc.font, text, -w / 2, 0, alpha << 24 | rgb & 0xFFFFFF, true);
        pose.popPose();
    }
}
