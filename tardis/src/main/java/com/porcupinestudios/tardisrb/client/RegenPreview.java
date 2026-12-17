package com.porcupinestudios.tardisrb.client;

import com.porcupinestudios.tardisrb.TardisRB;
import com.porcupinestudios.tardisrb.core.TardisManager;
import com.porcupinestudios.tardisrb.core.TardisRecord;
import com.porcupinestudios.tardisrb.interior.Interiors;
import com.porcupinestudios.tardisrb.interior.Regenerator;
import com.porcupinestudios.tardisrb.net.RegenNet;
import com.porcupinestudios.tardisrb.progression.Energy;
import com.porcupinestudios.tardisrb.progression.TardisContent;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;

/**
 * A development aid for the Regenerator in the headless client ({@code tardis/docs/headless-client.md}): with
 * {@code TARDIS_RB_REGEN_PREVIEW=1}, once a single-player world is open it makes the player a TARDIS, knocks two
 * blocks out of the console room's north wall and puts a chest and a crafting table in their place (and a
 * barrel in open floor, which stays), opens the Regenerator and checks, then forces it; screenshots
 * {@code run/screenshots/regen_*.png}, then quits.
 */
public final class RegenPreview {
    private static int tick;

    private RegenPreview() {}

    public static void init() {
        if (System.getenv("TARDIS_RB_REGEN_PREVIEW") == null) {
            return;
        }
        NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post e) -> step());
    }

    private static void server(Consumer<ServerPlayer> task) {
        Minecraft mc = Minecraft.getInstance();
        MinecraftServer server = mc.getSingleplayerServer();
        if (server != null && mc.player != null) {
            var id = mc.player.getUUID();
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
        Screenshot.grab(mc.gameDirectory, "regen_" + name + ".png", mc.getMainRenderTarget(),
                c -> TardisRB.LOG.info("Regen preview: {}", c.getString()));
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
                for (String r : new String[] {"rooms_1", "power_1", "power_2"}) {
                    t.applyRepair(TardisRB.id(r), TardisContent.repair(TardisRB.id(r)).orElseThrow());
                }
                t.setEnergy(Energy.ARTRON, 100_000);
                Interiors.ensure(server, t);
                Interiors.enter(p, t);
            });
            case 80 -> server(p -> {
                ServerLevel level = p.serverLevel();
                BlockPos origin = Interiors.origin(Interiors.plotAt(p.blockPosition()));
                List<BlockPos> walls = new ArrayList<>();
                for (BlockPos q : BlockPos.betweenClosed(origin.offset(-8, 1, -16), origin.offset(8, 2, -4))) {
                    if (level.getBlockState(q).is(Regenerator.REGENERATES) && level.getBlockState(q.south())
                            .isAir()) {
                        walls.add(q.immutable());
                    }
                }
                walls.sort(Comparator.comparingInt((BlockPos q) -> Math.abs(q.getX() - 2) + Math.abs(q.getY() - origin
                        .getY() - 1)));
                level.setBlockAndUpdate(walls.get(0), Blocks.CHEST.defaultBlockState());
                ((ChestBlockEntity) level.getBlockEntity(walls.get(0))).setItem(0, new ItemStack(Items.DIAMOND, 5));
                BlockPos second = walls.stream().filter(q -> q.distManhattan(walls.get(0)) >= 3).findFirst()
                        .orElse(walls.get(1));
                level.setBlockAndUpdate(second, Blocks.CRAFTING_TABLE.defaultBlockState());
                level.setBlockAndUpdate(origin.offset(5, 0, -7), Blocks.BARREL.defaultBlockState());
                p.teleportTo(level, origin.getX() - 4.5, origin.getY(), origin.getZ() + 3.5, 207, -4);
            });
            case 120 -> server(RegenNet::open);
            case 140 -> server(p -> RegenNet.run(p, Regenerator.Mode.SCAN, "original"));
            case 200 -> shot("check");
            case 210 -> mc.setScreen(null);
            case 240 -> shot("outlined");
            case 250 -> server(RegenNet::open);
            case 270 -> server(p -> RegenNet.run(p, Regenerator.Mode.REGENERATE, "original"));
            case 330 -> shot("blocked");
            case 340 -> server(p -> RegenNet.run(p, Regenerator.Mode.FORCE, "original"));
            case 400 -> shot("forced_screen");
            case 410 -> mc.setScreen(null);
            case 440 -> shot("forced");
            case 460 -> mc.stop();
            default -> { }
        }
    }
}
