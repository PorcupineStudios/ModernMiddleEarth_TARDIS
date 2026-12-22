package com.porcupinestudios.stormlight.client;

import com.porcupinestudios.stormlight.StormlightArchive;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.List;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.neoforged.neoforge.client.event.ClientTickEvent;

/**
 * Dev only, like the LOTR port's: drives the client from a script to check screens with no mouse or keyboard (a
 * Claude session, the cloud sandbox). Off unless the JVM has {@code -Dstormlight_archive.devscript=<file in the run
 * folder>}; with {@code -PquickPlay=<save>} the client opens the save and runs it once the player is in. One step per
 * line: {@code wait <ticks>}, {@code /<command>}, {@code goto_biome <id>} (singleplayer: the nearest column of a biome), {@code clack} (chulls nearby clack), {@code hud on|off}, {@code view first|back}, {@code interact} (right-click
 * the nearest intelligent spren), {@code map} (the shared map key, as if pressed), {@code mouse <x> <y>}
 * (window pixels), {@code click <x> <y>} (GUI-scaled, in the open screen), {@code key <glfw key>} (in the open screen),
 * {@code scroll <n>} (in the open screen), {@code shot <name>} ({@code screenshots/<name>.png}), {@code quit};
 * {@code #} starts a comment.
 * <p>Playing with the keys: {@code press <key mapping>} (once, as {@code key.use} or {@code key.stormlight_archive.oaths}),
 * {@code hold <key mapping> on|off}, {@code say <words>} (in chat).
 */
final class DevScript {
    private static final String FILE = System.getProperty("stormlight_archive.devscript");
    private static List<String> steps;
    private static int next;
    private static int waiting;

    private DevScript() {
    }

    static void tick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (FILE == null || mc.player == null || mc.level == null) {
            return;
        }
        if (steps == null) {
            try {
                steps = Files.readAllLines(mc.gameDirectory.toPath().resolve(FILE));
            } catch (Exception e) {
                StormlightArchive.LOG.error("[devscript] can't read {}", FILE, e);
                steps = List.of();
            }
        }
        if (waiting > 0) {
            waiting--;
            return;
        }
        while (next < steps.size()) {
            String line = steps.get(next++).trim();
            if (line.isEmpty() || line.startsWith("#")) {
                continue;
            }
            StormlightArchive.LOG.info("[devscript] {}", line);
            String[] w = line.split(" ");
            switch (w[0]) {
                case "wait" -> {
                    waiting = Integer.parseInt(w[1]);
                    return;
                }
                case "shot" -> {
                    Screenshot.grab(mc.gameDirectory, w[1] + ".png", mc.getMainRenderTarget(),
                            msg -> StormlightArchive.LOG.info("[devscript] {}", msg.getString()));
                    return;
                }
                case "goto_biome" -> gotoBiome(mc, w[1]);
                case "hud" -> mc.options.hideGui = "off".equals(w[1]); // hud off: hide the hotbar, hand and chat
                case "view" -> mc.options.setCameraType("back".equals(w[1]) ? net.minecraft.client.CameraType.THIRD_PERSON_BACK
                        : net.minecraft.client.CameraType.FIRST_PERSON);
                case "interact" -> // right-click the nearest intelligent spren within 8 blocks
                        mc.level.getEntitiesOfClass(com.porcupinestudios.stormlight.entity.spren.RadiantSpren.class,
                                        mc.player.getBoundingBox().inflate(8)).stream()
                                .min(java.util.Comparator.comparingDouble(mc.player::distanceToSqr))
                                .ifPresentOrElse(s -> StormlightArchive.LOG.info("[devscript] {} answers {}", s.getName().getString(),
                                                mc.gameMode.interact(mc.player, s, net.minecraft.world.InteractionHand.MAIN_HAND)),
                                        () -> StormlightArchive.LOG.warn("[devscript] no spren here"));
                case "clack" -> {
                    var server = mc.getSingleplayerServer();
                    java.util.UUID who = mc.player.getUUID();
                    if (server != null) {
                        server.execute(() -> {
                            var sp = server.getPlayerList().getPlayer(who);
                            if (sp != null) {
                                sp.serverLevel().getEntitiesOfClass(com.porcupinestudios.stormlight.entity.Chull.class,
                                        sp.getBoundingBox().inflate(24)).forEach(c -> c.clack());
                            }
                        });
                    }
                }
                case "health" -> StormlightArchive.LOG.info("[devscript] health {} at {} {} {}, wall {}", // a sample
                        mc.player.getHealth(), Math.round(mc.player.getX()), Math.round(mc.player.getY()),
                        Math.round(mc.player.getZ()), com.porcupinestudios.ringbearer.api.client.ClientWeather.wall());
                case "bolt" -> HighstormSky.devStrike(); // a flash and bolt in the highstorm's wall now
                case "map" -> com.porcupinestudios.ringbearer.api.client.MapKey.request();
                case "mouse" -> mouse(mc, Double.parseDouble(w[1]), Double.parseDouble(w[2]));
                case "click" -> {
                    if (mc.screen != null) {
                        double x = Double.parseDouble(w[1]);
                        double y = Double.parseDouble(w[2]);
                        mc.screen.mouseClicked(x, y, 0);
                        mc.screen.mouseReleased(x, y, 0);
                    }
                }
                case "drag" -> { // drag x y dx dy: a left-button drag on the open screen, in GUI pixels
                    if (mc.screen != null) {
                        double x = Double.parseDouble(w[1]);
                        double y = Double.parseDouble(w[2]);
                        double dx = Double.parseDouble(w[3]);
                        double dy = Double.parseDouble(w[4]);
                        mc.screen.mouseClicked(x, y, 0);
                        mc.screen.mouseDragged(x + dx, y + dy, 0, dx, dy);
                        mc.screen.mouseReleased(x + dx, y + dy, 0);
                    }
                }
                case "key" -> {
                    if (mc.screen != null) {
                        mc.screen.keyPressed(Integer.parseInt(w[1]), 0, 0);
                    }
                }
                case "scroll" -> {
                    if (mc.screen != null) {
                        mc.screen.mouseScrolled(0, 0, 0, Double.parseDouble(w[1]));
                    }
                }
                case "press" -> KeyMapping.click(mapping(mc, w[1]).getKey());
                case "hold" -> mapping(mc, w[1]).setDown("on".equals(w[2]));
                case "say" -> mc.player.connection.sendChat(line.substring(4));
                case "quit" -> {
                    mc.stop();
                    return;
                }
                default -> {
                    if (line.startsWith("/")) {
                        mc.player.connection.sendCommand(line.substring(1));
                    } else {
                        StormlightArchive.LOG.warn("[devscript] unknown step {}", line);
                    }
                }
            }
        }
    }

    private static KeyMapping mapping(Minecraft mc, String name) {
        return Arrays.stream(mc.options.keyMappings).filter(k -> k.getName().equals(name)).findFirst().orElseThrow();
    }

    /** Singleplayer only: moves the player to the nearest column of a biome (within 6400 blocks), on its surface. */
    private static void gotoBiome(Minecraft mc, String id) {
        var server = mc.getSingleplayerServer();
        if (server == null) {
            return;
        }
        var key = net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.BIOME,
                net.minecraft.resources.ResourceLocation.parse(id));
        java.util.UUID who = mc.player.getUUID();
        server.execute(() -> {
            var sp = server.getPlayerList().getPlayer(who);
            if (sp == null) {
                return;
            }
            var level = sp.serverLevel();
            var found = level.findClosestBiome3d(h -> h.is(key), sp.blockPosition(), 6400, 32, 64);
            if (found == null) {
                StormlightArchive.LOG.warn("[devscript] no {} nearby", id);
                return;
            }
            var pos = found.getFirst();
            level.getChunk(pos.getX() >> 4, pos.getZ() >> 4);
            int y = level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                    pos.getX(), pos.getZ());
            sp.teleportTo(level, pos.getX() + 0.5, y + 1, pos.getZ() + 0.5, sp.getYRot(), 20f);
            StormlightArchive.LOG.info("[devscript] {} at {} {} {}", id, pos.getX(), y, pos.getZ());
        });
    }

    private static void mouse(Minecraft mc, double x, double y) {
        org.lwjgl.glfw.GLFW.glfwSetCursorPos(mc.getWindow().getWindow(), x, y);
        try {
            for (String f : new String[] {"xpos", "ypos"}) {
                var field = net.minecraft.client.MouseHandler.class.getDeclaredField(f);
                field.setAccessible(true);
                field.setDouble(mc.mouseHandler, f.equals("xpos") ? x : y);
            }
        } catch (ReflectiveOperationException e) {
            StormlightArchive.LOG.warn("[devscript] can't move the mouse", e);
        }
    }
}
