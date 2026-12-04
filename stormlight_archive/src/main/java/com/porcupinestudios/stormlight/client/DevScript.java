package com.porcupinestudios.stormlight.client;

import com.porcupinestudios.stormlight.StormlightArchive;
import java.nio.file.Files;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.neoforged.neoforge.client.event.ClientTickEvent;

/**
 * Dev only, like the LOTR port's: drives the client from a script to check screens with no mouse or keyboard (a
 * Claude session, the cloud sandbox). Off unless the JVM has {@code -Dstormlight_archive.devscript=<file in the run
 * folder>}; with {@code -PquickPlay=<save>} the client opens the save and runs it once the player is in. One step per
 * line: {@code wait <ticks>}, {@code /<command>}, {@code map} (the shared map key, as if pressed), {@code mouse <x> <y>}
 * (window pixels), {@code click <x> <y>} (GUI-scaled, in the open screen), {@code key <glfw key>} (in the open screen),
 * {@code scroll <n>} (in the open screen), {@code shot <name>} ({@code screenshots/<name>.png}), {@code quit};
 * {@code #} starts a comment.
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
