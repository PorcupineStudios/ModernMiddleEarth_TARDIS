package com.porcupinestudios.tardisrb.client;

import com.porcupinestudios.tardisrb.TardisRB;
import com.porcupinestudios.tardisrb.core.TardisManager;
import com.porcupinestudios.tardisrb.core.TardisRecord;
import com.porcupinestudios.tardisrb.interior.Grid;
import com.porcupinestudios.tardisrb.interior.Interiors;
import com.porcupinestudios.tardisrb.interior.Rooms;
import com.porcupinestudios.tardisrb.net.ArchitectNet;
import com.porcupinestudios.tardisrb.progression.TardisContent;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;

/**
 * A development aid for the Architect screen in the headless client ({@code tardis/docs/headless-client.md}): with
 * {@code TARDIS_RB_ARCHITECT_PREVIEW=1}, once a single-player world is open it makes the player a TARDIS with a few
 * rooms, opens the Architect, moves the library out along new corridor tiles from the west hallway, applies it, then
 * stands the player in the new corridor; screenshots {@code run/screenshots/architect_*.png}, then quits.
 */
public final class ArchitectPreview {
    private static int tick;
    private static UUID tardis;
    private static int[] target;

    private ArchitectPreview() {}

    public static void init() {
        if (System.getenv("TARDIS_RB_ARCHITECT_PREVIEW") == null) {
            return;
        }
        NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post e) -> step());
    }

    private static void server(Consumer<ServerPlayer> task) {
        Minecraft mc = Minecraft.getInstance();
        MinecraftServer server = mc.getSingleplayerServer();
        if (server != null && mc.player != null) {
            UUID id = mc.player.getUUID();
            server.execute(() -> {
                ServerPlayer p = server.getPlayerList().getPlayer(id);
                if (p != null) {
                    task.accept(p);
                }
            });
        }
    }

    private static void shot(String name) {
        Minecraft mc = Minecraft.getInstance();
        Screenshot.grab(mc.gameDirectory, "architect_" + name + ".png", mc.getMainRenderTarget(),
                c -> TardisRB.LOG.info("Architect preview: {}", c.getString()));
    }

    private static void step() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) {
            return;
        }
        tick++;
        switch (tick) {
            case 40 -> server(p -> {
                MinecraftServer server = p.server;
                TardisRecord t = TardisManager.get(server).create(server, "Preview", Optional.of(p.getUUID()));
                tardis = t.id();
                t.passMilestone(TardisRB.id("restored_core"));
                t.passMilestone(TardisRB.id("void_anchor"));
                for (String r : new String[] {"rooms_1", "rooms_2", "rooms_3", "power_1", "power_2", "power_3"}) {
                    t.applyRepair(TardisRB.id(r), TardisContent.repair(TardisRB.id(r)).orElseThrow());
                }
                Interiors.ensure(server, t);
                for (String room : new String[] {"library", "shell_closet", "shell_hangar"}) {
                    t.addCharge(1000);
                    t.setEnergy(com.porcupinestudios.tardisrb.progression.Energy.ARTRON, 100_000);
                    var out = Rooms.add(server, t, TardisRB.id(room), Optional.empty());
                    TardisRB.LOG.info("Architect preview: {} {}", room, out.problem().map(c -> c.getString())
                            .orElse("added"));
                }
                t.addCharge(1000);
                t.setEnergy(com.porcupinestudios.tardisrb.progression.Energy.ARTRON, 100_000);
                Interiors.enter(p, t);
            });
            case 140 -> server(ArchitectNet::open);
            case 180 -> {
                if (mc.screen instanceof ArchitectScreen s) {
                    s.scriptCentre(0.5, -2, 13);
                }
            }
            case 200 -> shot("open");
            case 220 -> {
                if (mc.screen instanceof ArchitectScreen s) {
                    var v = s.view();
                    int library = 0;
                    for (int i = 0; i < v.rooms().size(); i++) {
                        if (v.rooms().get(i).name().equals("Library")) {
                            library = i;
                        }
                    }
                    // the west hallway's port: 3 values a port (x, z, facing 1 = west)
                    int wx = 0;
                    int wz = 0;
                    for (int i = 0; i + 2 < v.ports().size(); i += 3) {
                        if (v.ports().get(i + 2) == 1) {
                            wx = v.ports().get(i);
                            wz = v.ports().get(i + 1);
                        }
                    }
                    s.scriptCorridors(true);
                    if (!s.taken(wx, wz)) {
                        s.scriptTile(wx, wz);
                    }
                    s.scriptTile(wx - 1, wz);
                    s.scriptTile(wx - 2, wz);
                    s.scriptTile(wx - 2, wz + 1);
                    s.scriptMove(library, wx - 2, wz + 2, 2);
                    target = new int[] {wx - 1, wz};
                }
            }
            case 240 -> shot("edit");
            case 250 -> {
                if (mc.screen instanceof ArchitectScreen s) {
                    s.scriptApply();
                }
            }
            case 300 -> shot("applied");
            case 320 -> mc.setScreen(null);
            case 330 -> server(p -> {
                if (target == null) {
                    return;
                }
                TardisRecord t = TardisManager.get(p.server).get(tardis).orElseThrow();
                Grid.Geo g = Grid.geo(Interiors.origin(t.plot()));
                BlockPos m = g.cellMin(new TardisRecord.Cell(target[0], target[1]));
                p.teleportTo(p.serverLevel(), m.getX() + 7.5, g.floorY() + 1, m.getZ() + g.lane() + 2, 90, 8);
            });
            case 400 -> shot("corridor");
            case 410 -> server(p -> {
                TardisRecord t = TardisManager.get(p.server).get(tardis).orElseThrow();
                Grid.Geo g = Grid.geo(Interiors.origin(t.plot()));
                BlockPos m = g.cellMin(new TardisRecord.Cell(target[0] - 1, target[1]));
                p.teleportTo(p.serverLevel(), m.getX() + g.lane() + 2, g.floorY() + 1, m.getZ() + g.lane() + 1.5,
                        0, 10);
            });
            case 480 -> shot("doorway");
            case 500 -> mc.stop();
            default -> { }
        }
    }
}
