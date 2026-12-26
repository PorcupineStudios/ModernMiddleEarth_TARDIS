package com.porcupinestudios.tardisrb.client;

import com.porcupinestudios.tardisrb.TardisRB;
import com.porcupinestudios.tardisrb.net.BlindNet.Order;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.server.MinecraftServer;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

/**
 * A development aid for seeing the blind flight screen without a mouse (docs/headless-client.md): with
 * {@code TARDIS_RB_BLIND_PREVIEW=1} in the environment, once a single-player world is open it makes a TARDIS, goes in,
 * plans a route, flies it, lands, saves a screenshot of each step ({@code run/screenshots/blind_*.png}) and quits.
 */
final class BlindFlightPreview {
    private static int tick;

    private BlindFlightPreview() {}

    static void init() {
        if (System.getenv("TARDIS_RB_BLIND_PREVIEW") != null) {
            NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post e) -> step());
        }
    }

    private static void command(String command) {
        Minecraft mc = Minecraft.getInstance();
        MinecraftServer server = mc.getSingleplayerServer();
        var id = mc.player.getUUID();
        server.execute(() -> {
            var p = server.getPlayerList().getPlayer(id);
            server.getCommands().performPrefixedCommand(p.createCommandSourceStack().withPermission(4), command);
        });
    }

    private static void shot(String name) {
        Minecraft mc = Minecraft.getInstance();
        Screenshot.grab(mc.gameDirectory, "blind_" + name + ".png", mc.getMainRenderTarget(),
                c -> TardisRB.LOG.info("Blind preview: {}", c.getString()));
    }

    private static void step() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null || mc.getSingleplayerServer() == null) {
            return;
        }
        tick++;
        BlindFlightScreen screen = mc.screen instanceof BlindFlightScreen s ? s : null;
        switch (tick) {
            case 60 -> command("gamemode survival");
            case 80 -> command("tardis create Preview");
            case 100 -> command("tardis summon");
            case 400 -> command("tardis charge 100");
            case 420 -> command("tardis enter");
            case 600 -> command("tardis chart");
            case 640, 1700 -> {
                if (screen == null) {
                    TardisRB.LOG.error("Blind preview: the screen isn't open");
                }
                shot(tick == 640 ? "1_chart" : "5_landed");
            }
            case 650 -> {
                if (screen != null) {
                    screen.addLegFromStart(500, -400);
                    screen.addLegFromStart(900, 100);
                }
            }
            case 670 -> shot("2_planned");
            case 680 -> PacketDistributor.sendToServer(new Order(Order.LAUNCH));
            case 740 -> {
                if (screen != null) {
                    for (int i = 0; i < 10; i++) {
                        screen.keyPressed(GLFW.GLFW_KEY_D, 0, 0);
                    }
                    for (int i = 0; i < 4; i++) {
                        screen.keyPressed(GLFW.GLFW_KEY_W, 0, 0);
                    }
                }
            }
            case 1100 -> PacketDistributor.sendToServer(new Order(Order.FIX));
            case 1120 -> shot("3_flying");
            case 1200, 1300, 1400, 1500 -> PacketDistributor.sendToServer(new Order(Order.LAND));
            case 1220 -> shot("4_down");
            case 1720 -> mc.stop();
            default -> { }
        }
    }
}
