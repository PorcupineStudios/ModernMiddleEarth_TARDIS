package com.porcupinestudios.lotrport.client;

import com.porcupinestudios.lotrport.LotrPort;
import java.nio.file.Files;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

/**
 * Dev only: drives the client from a script, to check rendering with no mouse or keyboard (a Claude session, the cloud
 * sandbox). Off unless the JVM has {@code -Dlotr_port.devscript=<file in the run folder>}; with
 * {@code -PquickPlay=<save>} the client opens the save and runs it once the player is in. One step per line:
 * {@code wait <ticks>}, {@code /<command>} (sent as the player), {@code use <x> <y> <z> [face]} (right-click that block's
 * face, up by default, with the main hand), {@code interact} (right-click the nearest NPC), {@code mouse <x> <y>} (move the pointer, window pixels), {@code click <x> <y>} (left-click the open screen at
 * GUI-scaled x, y), {@code close} (the open screen), {@code noscreen} (any screen, e.g. the race picker), {@code tab <id>} (turn the open colony book to that
 * ribbon), {@code view first|back|front} (the camera, as F5), {@code hud on|off}, {@code floor <x> <z> <yaw> <pitch> [up]} (stand on the real ground there, under any
 * canopy: leaves, trunks, webs and plants are looked through; single player only), {@code turn <yaw> <pitch>} (turn
 * the camera that many degrees every tick until {@code turn 0 0}: camera-motion checks), {@code shot <name>}
 * ({@code screenshots/<name>.png}), {@code keybind <glfw key>} (a key binding as if pressed: 77 opens the map),
 * {@code key <glfw key>} (a key in the open screen), {@code bolt [km]} (a sky lightning bolt that far ahead),
 * {@code quit}; {@code #} starts a comment.
 */
@EventBusSubscriber(modid = LotrPort.MOD_ID, value = Dist.CLIENT)
public final class DevScript {
    private static double lastX;
    private static double lastY;
    private static final String FILE = System.getProperty("lotr_port.devscript");
    private static List<String> steps;
    private static int next;
    private static int waiting;
    private static float turnYaw;
    private static float turnPitch;

    private DevScript() {}

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (FILE == null || mc.player == null || mc.level == null || mc.gameMode == null) {
            return;
        }
        if (steps == null) {
            try {
                steps = Files.readAllLines(mc.gameDirectory.toPath().resolve(FILE));
            } catch (Exception e) {
                LotrPort.LOG.error("[devscript] can't read {}", FILE, e);
                steps = List.of();
            }
        }
        if (turnYaw != 0 || turnPitch != 0) {
            mc.player.setYRot(mc.player.getYRot() + turnYaw);
            mc.player.setXRot(net.minecraft.util.Mth.clamp(mc.player.getXRot() + turnPitch, -90, 90));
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
            LotrPort.LOG.info("[devscript] {}", line);
            String[] w = line.split(" ");
            switch (w[0]) {
                case "wait" -> {
                    waiting = Integer.parseInt(w[1]);
                    return;
                }
                case "shot" -> {
                    LotrPort.LOG.info("[devscript] {} fps", mc.getFps());
                    Screenshot.grab(mc.gameDirectory, w[1] + ".png", mc.getMainRenderTarget(),
                            msg -> LotrPort.LOG.info("[devscript] {}", msg.getString()));
                    return;
                }
                case "walk" -> mc.options.keyUp.setDown(w[1].equals("on")); // hold forward (view bobbing films)
                case "use" -> {
                    BlockPos p = new BlockPos(Integer.parseInt(w[1]), Integer.parseInt(w[2]), Integer.parseInt(w[3]));
                    // an optional face (north, south, ...): which side is clicked, so held blocks go on walls
                    Direction face = w.length > 4 ? Direction.byName(w[4]) : Direction.UP;
                    mc.gameMode.useItemOn(mc.player, InteractionHand.MAIN_HAND,
                            new BlockHitResult(Vec3.atCenterOf(p), face == null ? Direction.UP : face, p, false));
                }
                case "interact" -> { // right-click the nearest NPC within 8 blocks (talk, trade)
                    mc.level.getEntitiesOfClass(com.porcupinestudios.lotrport.npc.LotrNpc.class,
                                    mc.player.getBoundingBox().inflate(8)).stream()
                            .min(java.util.Comparator.comparingDouble(mc.player::distanceToSqr))
                            .ifPresent(n -> mc.gameMode.interact(mc.player, n, InteractionHand.MAIN_HAND));
                }
                case "mouse" -> mouse(mc, Double.parseDouble(w[1]), Double.parseDouble(w[2]));
                case "click" -> {
                    if (mc.screen != null) {
                        double x = Double.parseDouble(w[1]);
                        double y = Double.parseDouble(w[2]);
                        mc.screen.mouseClicked(x, y, 0);
                        mc.screen.mouseReleased(x, y, 0);
                    }
                }
                case "scroll" -> {
                    if (mc.screen != null) {
                        mc.screen.mouseScrolled(Double.parseDouble(w[1]), Double.parseDouble(w[2]), 0,
                                Double.parseDouble(w[3]));
                    }
                }
                case "press" -> {
                    if (mc.screen != null) {
                        lastX = Double.parseDouble(w[1]);
                        lastY = Double.parseDouble(w[2]);
                        double k = mc.getWindow().getGuiScale();
                        mouse(mc, lastX * k, lastY * k);
                        mc.screen.mouseClicked(lastX, lastY, 0);
                    }
                }
                case "move" -> {
                    if (mc.screen != null) {
                        double x = Double.parseDouble(w[1]);
                        double y = Double.parseDouble(w[2]);
                        // in steps, like a hand
                        for (int i = 1; i <= 8; i++) {
                            double mx = lastX + (x - lastX) * i / 8;
                            double my = lastY + (y - lastY) * i / 8;
                            double k = mc.getWindow().getGuiScale();
                            mouse(mc, mx * k, my * k);
                            mc.screen.mouseDragged(mx, my, 0, (x - lastX) / 8, (y - lastY) / 8);
                        }
                        lastX = x;
                        lastY = y;
                    }
                }
                case "step" -> {
                    // one small drag step (for frame-by-frame films)
                    if (mc.screen != null) {
                        double x = Double.parseDouble(w[1]);
                        double y = Double.parseDouble(w[2]);
                        double k = mc.getWindow().getGuiScale();
                        mouse(mc, x * k, y * k);
                        mc.screen.mouseDragged(x, y, 0, x - lastX, y - lastY);
                        lastX = x;
                        lastY = y;
                    }
                }
                case "release" -> {
                    if (mc.screen != null) {
                        mc.screen.mouseReleased(lastX, lastY, 0);
                    }
                }
                case "turn" -> {
                    turnYaw = Float.parseFloat(w[1]);
                    turnPitch = Float.parseFloat(w[2]);
                }
                case "keybind" -> net.minecraft.client.KeyMapping.click( // a key binding, as if pressed (map: 77)
                        com.mojang.blaze3d.platform.InputConstants.Type.KEYSYM.getOrCreate(Integer.parseInt(w[1])));
                case "key" -> { // a key in the open screen (GLFW code)
                    if (mc.screen != null) {
                        mc.screen.keyPressed(Integer.parseInt(w[1]), 0, 0);
                    }
                }
                case "bolt" -> com.porcupinestudios.lotrport.client.vfx.SkyStorms.strikeAhead( // a sky bolt ahead
                        w.length > 1 ? Double.parseDouble(w[1]) : 3);
                case "close" -> mc.player.closeContainer();
                case "noscreen" -> mc.setScreen(null); // any screen (the race picker on joining)
                // the camera, as F5 turns it: first person, third person behind, third person in front
                case "view" -> mc.options.setCameraType(switch (w[1]) {
                    case "back" -> net.minecraft.client.CameraType.THIRD_PERSON_BACK;
                    case "front" -> net.minecraft.client.CameraType.THIRD_PERSON_FRONT;
                    default -> net.minecraft.client.CameraType.FIRST_PERSON;
                });
                // turn the open colony book to a tab (its ribbon), by id
                case "tab" -> com.porcupinestudios.lotrport.client.book.BookScreen.turnTo(w[1]);
                case "hud" -> mc.options.hideGui = w[1].equals("off");
                case "floor" -> floor(mc, Integer.parseInt(w[1]), Integer.parseInt(w[2]), w[3], w[4],
                        w.length > 5 ? Double.parseDouble(w[5]) : 0);
                case "quit" -> {
                    mc.stop();
                    return;
                }
                default -> {
                    if (line.startsWith("/")) {
                        mc.player.connection.sendCommand(line.substring(1));
                    } else {
                        LotrPort.LOG.warn("[devscript] unknown step {}", line);
                    }
                }
            }
        }
    }

    /** Stands the player on the ground at x, z (the integrated server finds it, generating the chunk if need be). */
    private static void floor(Minecraft mc, int x, int z, String yaw, String pitch, double up) {
        var server = mc.getSingleplayerServer();
        if (server == null) {
            return;
        }
        var dim = mc.level.dimension();
        server.execute(() -> {
            var level = server.getLevel(dim);
            level.getChunk(x >> 4, z >> 4);
            BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos(x, level.getHeight(
                    net.minecraft.world.level.levelgen.Heightmap.Types.WORLD_SURFACE, x, z), z);
            while (p.getY() > level.getMinBuildHeight()) {
                var s = level.getBlockState(p);
                if (!s.getFluidState().isEmpty()) {
                    break; // stand on water, not on the river bed
                }
                if (!(s.isAir() || s.is(net.minecraft.tags.BlockTags.LEAVES) || s.is(net.minecraft.tags.BlockTags.LOGS)
                        || s.is(net.minecraft.world.level.block.Blocks.COBWEB) || s.canBeReplaced())) {
                    break;
                }
                p.move(Direction.DOWN);
            }
            var player = server.getPlayerList().getPlayers().get(0);
            server.getCommands().performPrefixedCommand(player.createCommandSourceStack(),
                    "tp @s " + (x + 0.5) + " " + (p.getY() + 1 + up) + " " + (z + 0.5) + " " + yaw + " " + pitch);
        });
    }

    /** Moves the pointer. GLFW drops the event of its own cursor warp on X11, so set the handler's fields too. */
    private static void mouse(Minecraft mc, double x, double y) {
        org.lwjgl.glfw.GLFW.glfwSetCursorPos(mc.getWindow().getWindow(), x, y);
        try {
            for (String f : new String[] {"xpos", "ypos"}) {
                var field = net.minecraft.client.MouseHandler.class.getDeclaredField(f);
                field.setAccessible(true);
                field.setDouble(mc.mouseHandler, f.equals("xpos") ? x : y);
            }
        } catch (ReflectiveOperationException e) {
            LotrPort.LOG.warn("[devscript] can't move the mouse", e);
        }
    }
}
