package com.porcupinestudios.tardisrb.client.time;

import com.mojang.blaze3d.platform.InputConstants;
import com.porcupinestudios.tardisrb.TardisRB;
import com.porcupinestudios.tardisrb.net.TimeNet;
import com.porcupinestudios.tardisrb.time.gear.ChronoGlassesItem;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.entity.EquipmentSlot;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.settings.KeyConflictContext;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

/**
 * The client side of the personal time gear: what the server last said (the time HUD's status, the glasses' view),
 * the keys (1.7.10's: K timeline, [ rewind, ] fast-forward, \ pause), and the wiring of the overlay, ghosts and
 * screens. Never referenced from common code.
 */
public final class TimeClient {
    private static final String CATEGORY = "key.categories.tardis_rb.time";
    public static final KeyMapping TIMELINE = new KeyMapping("key.tardis_rb.timeline", KeyConflictContext.IN_GAME,
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_K, CATEGORY);
    public static final KeyMapping REWIND = new KeyMapping("key.tardis_rb.rewind", KeyConflictContext.IN_GAME,
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_LEFT_BRACKET, CATEGORY);
    public static final KeyMapping FORWARD = new KeyMapping("key.tardis_rb.forward", KeyConflictContext.IN_GAME,
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_RIGHT_BRACKET, CATEGORY);
    public static final KeyMapping PAUSE = new KeyMapping("key.tardis_rb.pause", KeyConflictContext.IN_GAME,
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_BACKSLASH, CATEGORY);

    static TimeNet.Status status = TimeNet.Status.PRESENT;
    static long statusAt;
    static TimeNet.View view = TimeNet.View.OFF;
    static long viewAt;
    /** Client ticks (pausing stops them): the HUD runs the clocks on between the server's samples. */
    static long ticks;
    private static ClientLevel level;

    private TimeClient() {}

    public static void keys(RegisterKeyMappingsEvent event) {
        event.register(TIMELINE);
        event.register(REWIND);
        event.register(FORWARD);
        event.register(PAUSE);
    }

    public static void layers(RegisterGuiLayersEvent event) {
        event.registerAboveAll(TardisRB.id("time_hud"), TimeHud::render);
        event.registerAboveAll(TardisRB.id("time_transit"), TransitFx::render);
    }

    /** Client setup: the handlers and the game-bus listeners. */
    public static void init() {
        TimeNet.statusHandler = s -> {
            status = s;
            statusAt = ticks;
        };
        TimeNet.viewHandler = v -> {
            if (!v.active() && view.active()) {
                Ghosts.clear();
            }
            view = v;
            viewAt = ticks;
        };
        TimeNet.overlayHandler = PastOverlay::apply;
        TimeNet.ghostHandler = Ghosts::apply;
        TimeNet.timelineHandler = TimelineScreen::show;
        TimeNet.watchHandler = WatchScreen::show;
        TimeNet.levelsHandler = l -> {
            Minecraft mc = Minecraft.getInstance();
            if (mc.getConnection() != null) {
                var known = mc.getConnection().levels();
                known.clear();
                l.levels().forEach(id -> known.add(net.minecraft.resources.ResourceKey.create(
                        net.minecraft.core.registries.Registries.DIMENSION, id)));
            }
        };
        NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post e) -> tick());
        NeoForge.EVENT_BUS.addListener((RenderLevelStageEvent e) -> {
            if (e.getStage() == RenderLevelStageEvent.Stage.AFTER_ENTITIES) {
                Ghosts.render(e.getPoseStack(), e.getCamera().getPosition(),
                        e.getPartialTick().getGameTimeDeltaPartialTick(false),
                        Minecraft.getInstance().renderBuffers().bufferSource());
            }
        });
        NeoForge.EVENT_BUS.addListener((ClientPlayerNetworkEvent.LoggingOut e) -> reset());
        TransitFx.init();
        UiPreview.init();
        com.porcupinestudios.tardisrb.client.ArchitectPreview.init();
        com.porcupinestudios.tardisrb.client.RegenPreview.init();
    }

    static void reset() {
        status = TimeNet.Status.PRESENT;
        view = TimeNet.View.OFF;
        PastOverlay.clear();
        Ghosts.clear();
    }

    private static void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level != level) {
            level = mc.level; // a new world or dimension: the past belonged to the old one
            PastOverlay.clear();
            Ghosts.clear();
            view = TimeNet.View.OFF;
        }
        if (mc.isPaused()) {
            return;
        }
        ticks++;
        Ghosts.tick();
        if (mc.player == null) {
            return;
        }
        while (TIMELINE.consumeClick()) {
            if (wearing()) {
                send(TimeNet.Control.TIMELINE, TimeNet.Timeline.FROM_GLASSES);
            }
        }
        while (REWIND.consumeClick()) {
            if (view.active()) {
                send(TimeNet.Control.SLOWER, 0);
            }
        }
        while (FORWARD.consumeClick()) {
            if (view.active()) {
                send(TimeNet.Control.FASTER, 0);
            }
        }
        while (PAUSE.consumeClick()) {
            if (view.active()) {
                send(TimeNet.Control.PAUSE, 0);
            }
        }
    }

    static boolean wearing() {
        Minecraft mc = Minecraft.getInstance();
        return mc.player != null && mc.player.getItemBySlot(EquipmentSlot.HEAD).getItem() instanceof ChronoGlassesItem;
    }

    public static void send(int action, long value) {
        send(action, value, "");
    }

    public static void send(int action, long value, String text) {
        PacketDistributor.sendToServer(new TimeNet.Control(action, value, text));
    }

    /** The present now, run on from the last status or view. */
    static long now() {
        if (view.active()) {
            return view.now() + ticks - viewAt;
        }
        return status.now() + ticks - statusAt;
    }
}
