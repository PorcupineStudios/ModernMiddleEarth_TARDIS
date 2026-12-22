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
 * line: {@code wait <ticks>}, {@code /<command>}, {@code goto_biome <id>} (singleplayer: the nearest column of a biome), {@code clack} (chulls nearby clack), {@code hud on|off}, {@code map} (the shared map key, as if pressed), {@code mouse <x> <y>}
 * (window pixels), {@code click <x> <y>} (GUI-scaled, in the open screen), {@code key <glfw key>} (in the open screen),
 * {@code scroll <n>} (in the open screen), {@code shot <name>} ({@code screenshots/<name>.png}),
 * {@code film <name> <ticks> [<x> <y> <z> <yaw> <pitch>]} (a picture a tick, {@code screenshots/<name>_0001.png} on, the
 * camera gliding there from where it is; slow the game with {@code /tick rate} so every tick gets its frame),
 * {@code film <name> <ticks> follow <entity type> <dx> <dy> <dz> [<dx> <dy> <dz>]} (the camera keeps that far from the
 * middle of the nearby ones of that type and looks at them, moving from the first offset to the second),
 * {@code quit};
 * {@code #} starts a comment.
 */
final class DevScript {
    private static final String FILE = System.getProperty("stormlight_archive.devscript");
    private static List<String> steps;
    private static int next;
    private static int waiting;
    private static String film;
    private static int filmed;
    private static int filmFor;
    private static double[] from;
    private static double[] to;
    private static String follow;
    private static net.minecraft.world.phys.Vec3 middle;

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
        if (film != null) {
            filmTick(mc);
            return;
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
                case "film" -> {
                    film = w[1];
                    filmed = 0;
                    filmFor = Integer.parseInt(w[2]);
                    var p = mc.player;
                    from = new double[] {p.getX(), p.getY(), p.getZ(), p.getYRot(), p.getXRot()};
                    to = from.clone();
                    follow = w.length > 7 && "follow".equals(w[3]) ? w[4] : null;
                    if (follow != null) {
                        middle = null;
                        for (int i = 0; i < 3; i++) {
                            from[i] = Double.parseDouble(w[5 + i]);
                            to[i] = w.length > 10 ? Double.parseDouble(w[8 + i]) : from[i];
                        }
                        aim(mc, 0);
                        return;
                    }
                    for (int i = 0; i < 5 && w.length > 7; i++) {
                        to[i] = Double.parseDouble(w[3 + i]);
                    }
                    return;
                }
                case "goto_biome" -> gotoBiome(mc, w[1]);
                case "hud" -> mc.options.hideGui = "off".equals(w[1]); // hud off: hide the hotbar, hand and chat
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

    /** The next frame of a {@code film} step: the picture just drawn, then the camera moved on for the next. */
    private static void filmTick(Minecraft mc) {
        filmed++;
        Screenshot.grab(mc.gameDirectory, String.format("%s_%04d.png", film, filmed), mc.getMainRenderTarget(), msg -> { });
        double t = Math.min(1, filmed / (double) filmFor);
        if (follow != null) {
            aim(mc, t);
            if (filmed >= filmFor) {
                film = null;
            }
            return;
        }
        double[] at = new double[5];
        for (int i = 0; i < 5; i++) {
            at[i] = from[i] + (to[i] - from[i]) * t;
        }
        mc.player.setPos(at[0], at[1], at[2]);
        mc.player.setYRot((float) at[3]);
        mc.player.setXRot((float) at[4]);
        mc.player.setDeltaMovement(0, 0, 0);
        if (filmed >= filmFor) {
            film = null;
        }
    }

    /** Puts the camera at its offset from the middle of the followed creatures, {@code t} (0 to 1) of the way along. */
    private static void aim(Minecraft mc, double t) {
        var sum = net.minecraft.world.phys.Vec3.ZERO;
        int n = 0;
        var near = middle == null ? mc.player.position() : middle;
        for (var e : mc.level.entitiesForRendering()) {
            if (net.minecraft.world.entity.EntityType.getKey(e.getType()).toString().equals(follow)
                    && e.position().distanceToSqr(near) < 48 * 48) { // not some other herd far off
                sum = sum.add(e.position());
                n++;
            }
        }
        if (n > 0) {
            var now = sum.scale(1.0 / n);
            middle = middle == null ? now : middle.lerp(now, 0.12); // eased, so the view doesn't twitch with their steps
        }
        if (middle == null) {
            return;
        }
        double[] off = new double[3];
        for (int i = 0; i < 3; i++) {
            off[i] = from[i] + (to[i] - from[i]) * t;
        }
        mc.player.setPos(middle.x + off[0], middle.y + off[1], middle.z + off[2]);
        mc.player.setDeltaMovement(0, 0, 0);
        mc.player.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, middle.add(0, 1, 0));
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
