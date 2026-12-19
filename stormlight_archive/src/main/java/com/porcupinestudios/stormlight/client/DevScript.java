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
 * {@code scroll <n>} (in the open screen), {@code shot <name>} ({@code screenshots/<name>.png}), {@code quit};
 * {@code #} starts a comment.
 */
final class DevScript {
    private static final String FILE = System.getProperty("stormlight_archive.devscript");
    private static List<String> steps;
    private static int next;
    private static int waiting;
    private static net.minecraft.client.KeyMapping held;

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
        if (held != null) {
            held.setDown(false);
            held = null;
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
                // Sable spike: press use / attack as the keys would (the next tick's keybind handling picks them up,
                // so a block on a ship is reached through the game's own ray), hold a movement key, and log state
                case "use" -> net.minecraft.client.KeyMapping.click(mc.options.keyUse.getKey());
                case "attack" -> net.minecraft.client.KeyMapping.click(mc.options.keyAttack.getKey());
                case "hold" -> {
                    var key = switch (w[1]) {
                        case "forward" -> mc.options.keyUp;
                        case "back" -> mc.options.keyDown;
                        case "left" -> mc.options.keyLeft;
                        case "right" -> mc.options.keyRight;
                        default -> mc.options.keyJump;
                    };
                    key.setDown(true);
                    held = key;
                    waiting = Integer.parseInt(w[2]);
                    return;
                }
                case "report" -> report(mc, line.length() > 7 ? line.substring(7) : "");
                case "navigate" -> navigate(mc, w);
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

    /** Sable spike: where the player is, what they look at, which screen is open, and the mobs near them. */
    private static void report(Minecraft mc, String label) {
        var p = mc.player;
        String hit = "none";
        if (mc.hitResult instanceof net.minecraft.world.phys.BlockHitResult b
                && b.getType() != net.minecraft.world.phys.HitResult.Type.MISS) {
            hit = mc.level.getBlockState(b.getBlockPos()) + " at " + b.getBlockPos().toShortString();
        }
        StormlightArchive.LOG.info("[devscript] report {}: player {} {} {} onGround={} inBlock={} screen={} looking at {}",
                label, String.format("%.2f", p.getX()), String.format("%.2f", p.getY()), String.format("%.2f", p.getZ()),
                p.onGround(), mc.level.getBlockState(p.blockPosition()).getBlock(),
                mc.screen == null ? "none" : mc.screen.getClass().getSimpleName(), hit);
        var server = mc.getSingleplayerServer();
        java.util.UUID who = p.getUUID();
        if (server != null) {
            server.execute(() -> {
                var sp = server.getPlayerList().getPlayer(who);
                if (sp == null) {
                    return;
                }
                for (var m : sp.serverLevel().getEntitiesOfClass(net.minecraft.world.entity.Mob.class,
                        sp.getBoundingBox().inflate(48))) {
                    var nav = m.getNavigation();
                    StormlightArchive.LOG.info("[devscript] report {}: mob {} {} {} {} onGround={} path={} target={}",
                            label, m.getType().getDescriptionId(), String.format("%.2f", m.getX()),
                            String.format("%.2f", m.getY()), String.format("%.2f", m.getZ()), m.onGround(),
                            nav.isDone() ? "done" : "walking", nav.getTargetPos());
                }
            });
        }
    }

    /** Sable spike: {@code navigate <x> <y> <z>}: every mob near the player paths to that block. */
    private static void navigate(Minecraft mc, String[] w) {
        var server = mc.getSingleplayerServer();
        if (server == null) {
            return;
        }
        double x = Double.parseDouble(w[1]);
        double y = Double.parseDouble(w[2]);
        double z = Double.parseDouble(w[3]);
        java.util.UUID who = mc.player.getUUID();
        server.execute(() -> {
            var sp = server.getPlayerList().getPlayer(who);
            if (sp == null) {
                return;
            }
            for (var m : sp.serverLevel().getEntitiesOfClass(net.minecraft.world.entity.Mob.class,
                    sp.getBoundingBox().inflate(48))) {
                boolean ok = m.getNavigation().moveTo(x, y, z, 1.0);
                var path = m.getNavigation().getPath();
                StormlightArchive.LOG.info("[devscript] navigate {} to {} {} {}: started={} nodes={} reaches={}",
                        m.getType().getDescriptionId(), x, y, z, ok, path == null ? 0 : path.getNodeCount(),
                        path != null && path.canReach());
            }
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
