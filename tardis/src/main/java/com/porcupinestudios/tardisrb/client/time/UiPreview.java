package com.porcupinestudios.tardisrb.client.time;

import com.porcupinestudios.tardisrb.TardisRB;
import com.porcupinestudios.tardisrb.block.TardisBlocks;
import com.porcupinestudios.tardisrb.net.TimeNet;
import com.porcupinestudios.tardisrb.time.TimeTravel;
import java.util.List;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;

/**
 * A development aid for checking the time screens' look without a mouse (the cloud sandbox's headless client,
 * {@code tardis/docs/headless-client.md}): with {@code TARDIS_RB_UI_PREVIEW=1} in the environment, once a single-player
 * world is open it builds a wall, lets the recorder see it, takes it down, looks at the past through the
 * Chrono-Glasses, opens the timeline and the watch, shows the HUD at a few paradox stages, saves a screenshot of
 * each ({@code run/screenshots/ui_*.png}) and quits. Does nothing otherwise.
 */
public final class UiPreview {
    private static int tick;
    private static long built;
    private static BlockPos wall;

    private UiPreview() {}

    public static void init() {
        if (System.getenv("TARDIS_RB_UI_PREVIEW") == null) {
            return;
        }
        NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post e) -> step());
    }

    private static void server(java.util.function.Consumer<ServerPlayer> task) {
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
        Screenshot.grab(mc.gameDirectory, "ui_" + name + ".png", mc.getMainRenderTarget(),
                c -> TardisRB.LOG.info("UI preview: {}", c.getString()));
    }

    private static void step() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) {
            return;
        }
        tick++;
        switch (tick) {
            // a run that ended in a past saved the player there: start from the present
            case 10 -> server(p -> {
                if (TimeTravel.timeOf(p).isPresent()) {
                    TimeTravel.home(p);
                }
            });
            case 40 -> server(p -> {
                ServerLevel level = p.serverLevel();
                p.setItemSlot(EquipmentSlot.HEAD, new ItemStack(TardisBlocks.CHRONO_GLASSES.get()));
                level.setDayTime(6000);
                p.teleportTo(p.getX(), level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types
                        .MOTION_BLOCKING, p.getBlockX(), p.getBlockZ()), p.getZ());
                p.setYRot(0);
                p.setXRot(10);
                Direction f = Direction.SOUTH;
                wall = p.blockPosition().relative(f, 6);
                // as a player's changes: natural ones this close together merge into none
                com.porcupinestudios.ringbearer.api.record.BlockLog log =
                        com.porcupinestudios.ringbearer.api.record.BlockLog.get(p.server);
                String me = com.porcupinestudios.ringbearer.api.record.BlockLog.player(p.getUUID());
                for (int dx = -3; dx <= 3; dx++) {
                    for (int dy = 0; dy < 4; dy++) {
                        log.claim(level, wall.offset(dx, dy, 0), me);
                        level.setBlockAndUpdate(wall.offset(dx, dy, 0), dy == 3 && dx % 2 == 0
                                ? Blocks.GLOWSTONE.defaultBlockState() : Blocks.STONE_BRICKS.defaultBlockState());
                    }
                }
                for (int i = 0; i < 3; i++) {
                    Mob cow = EntityType.COW.create(level);
                    if (cow != null) {
                        cow.moveTo(wall.getX() - 2 + i * 2 + 0.5, wall.getY(), wall.getZ() - 2.5, i * 60, 0);
                        cow.setNoAi(true);
                        cow.finalizeSpawn(level, level.getCurrentDifficultyAt(wall), MobSpawnType.COMMAND, null);
                        level.addFreshEntity(cow);
                    }
                }
                built = TimeTravel.now(p.server);
            });
            case 160 -> server(p -> {
                ServerLevel level = p.serverLevel();
                for (int dx = -3; dx <= 3; dx++) {
                    for (int dy = 0; dy < 4; dy++) {
                        if (dx > -2 || dy > 0) {
                            com.porcupinestudios.ringbearer.api.record.BlockLog.get(p.server).claim(level,
                                    wall.offset(dx, dy, 0), com.porcupinestudios.ringbearer.api.record.BlockLog
                                            .player(p.getUUID()));
                            level.setBlockAndUpdate(wall.offset(dx, dy, 0), Blocks.AIR.defaultBlockState());
                        }
                    }
                }
                level.getEntitiesOfClass(Mob.class, p.getBoundingBox().inflate(16)).forEach(m -> m.kill());
            });
            case 220 -> server(p -> {
                // step back so your own past self is in view too, then look at the wall, paused
                p.teleportTo(p.getX(), p.getY(), p.getZ() - 4);
                p.setYRot(0);
                p.setXRot(10);
                com.porcupinestudios.tardisrb.time.gear.PastView.start(p, built + 60);
                com.porcupinestudios.tardisrb.time.gear.PastView.speed(p, 0);
            });
            case 300 -> {
                shot("glasses_view");
                TardisRB.LOG.info("UI preview: overlay sections {}, wall now {}", PastOverlay.size(),
                        mc.level.getBlockState(wall.above()));
                server(p -> TardisRB.LOG.info("UI preview: past at wall {}, head {}",
                        com.porcupinestudios.tardisrb.time.gear.PastView.pastAt(p, wall.above()),
                        com.porcupinestudios.tardisrb.time.gear.PastView.head(p)));
            }
            case 310 -> TimeClient.send(TimeNet.Control.TIMELINE, TimeNet.Timeline.FROM_GLASSES);
            case 340 -> shot("timeline_live");
            case 350 -> mc.setScreen(new TimelineScreen(sampleTimeline()));
            case 370 -> shot("timeline_sample");
            case 380 -> {
                mc.setScreen(null);
                TimeClient.send(TimeNet.Control.STOP, 0);
            }
            case 400 -> {
                TimeClient.status = sampleStatus(27, 1);
                TimeClient.statusAt = TimeClient.ticks;
            }
            case 410 -> shot("hud_unease");
            case 420 -> TimeClient.status = sampleStatus(66, 3);
            case 430 -> shot("hud_unravelling");
            case 440 -> mc.setScreen(new WatchScreen(sampleWatch()));
            case 450 -> {
                if (mc.screen instanceof WatchScreen w) {
                    w.mouseScrolled(0, 0, 0, -1);
                    w.mouseScrolled(0, 0, 0, -1);
                }
            }
            case 470 -> shot("watch");
            case 480 -> {
                mc.setScreen(null);
                TimeClient.status = TimeNet.Status.PRESENT;
                server(p -> p.setItemSlot(EquipmentSlot.MAINHAND,
                        new ItemStack(TardisBlocks.TIME_WATCH.get())));
            }
            case 490 -> TimeClient.send(TimeNet.Control.WATCH, 0);
            case 510 -> shot("watch_live");
            // the passage back to when the wall stood
            case 520 -> TimeClient.send(TimeNet.Control.JUMP, built + 5); // early in the wall's 120 ticks
            // the timelapse back to it
            case 534, 570, 600, 625, 645 -> {
                shot("lapse_" + tick);
                TardisRB.LOG.info("UI preview: lapse at {}: {}; overlay sections {}, ghosts {}, sky {}", tick,
                        TransitFx.lapseState(), PastOverlay.size(), Ghosts.count(), mc.level.getDayTime());
            }
            default -> {
                if (tick > 520) {
                    arrival(mc);
                }
            }
        }
    }

    private static int shotsTaken;
    private static int quitAt;

    /** Shots of the arrival as it plays, then quits. */
    private static void arrival(Minecraft mc) {
        String phase = TransitFx.phaseName();
        float s = TransitFx.phaseSeconds();
        if (shotsTaken == 0 && phase.equals("ARRIVING") && s > 0.08F) {
            shot("transit_4_flash");
            TardisRB.LOG.info("UI preview: arriving: {}", TransitFx.lapseState());
            shotsTaken++;
        } else if (shotsTaken == 1 && phase.equals("ARRIVING") && s > 0.45F) {
            shot("transit_5_opening");
            shotsTaken++;
        } else if (shotsTaken == 2 && phase.equals("NONE")) {
            shotsTaken++;
            quitAt = tick + 30;
        } else if (shotsTaken == 3 && tick == quitAt) {
            shot("transit_6_arrived");
            TardisRB.LOG.info("UI preview: landed in {} at {}, chunk here {}, drawn {}", mc.level.dimension().location(),
                    mc.player.blockPosition(), mc.level.hasChunk(mc.player.getBlockX() >> 4,
                            mc.player.getBlockZ() >> 4), mc.levelRenderer.isSectionCompiled(mc.player
                                    .blockPosition()));
            TardisRB.LOG.info("UI preview: the wall in this past: {} at {} ({} from here)", mc.level.getBlockState(
                    wall.above()), wall.above(), wall.subtract(mc.player.blockPosition()));
            shotsTaken++;
        } else if (shotsTaken == 4 && tick == quitAt + 120) {
            shot("transit_7_later");
            shotsTaken++;
        } else if (shotsTaken == 5 && tick > quitAt + 125 || tick > 2400) {
            mc.stop();
        }
    }

    private static TimeNet.Status sampleStatus(float paradox, int stage) {
        return new TimeNet.Status(true, 182_400, 260_000, 182_400 + 6_000, 260_000, paradox, 100,
                new float[] {20, 40, 60, 80}, stage, stage == 1);
    }

    private static TimeNet.Watch sampleWatch() {
        return new TimeNet.Watch(260_000, 260_000, 236_000, 236_000 + 3_000, true, 31, 100, 1,
                new long[] {3, 100, 40, 0}, new long[] {4, 0, 0, 0}, 2, new long[] {0, 0, 0, 900, 0, 0, 0, 0, 0},
                24_000L * 30, false, 0, true, false, "");
    }

    private static TimeNet.Timeline sampleTimeline() {
        UUID a = UUID.nameUUIDFromBytes("Kayla".getBytes());
        UUID b = UUID.nameUUIDFromBytes("Aaron".getBytes());
        UUID c = UUID.nameUUIDFromBytes("Merry".getBytes());
        long now = 260_000;
        long[] days = new long[11];
        for (int i = 0; i < days.length; i++) {
            days[i] = i * 24_000L;
        }
        return new TimeNet.Timeline(now, 0, days,
                List.of(new TimeNet.Timeline.Row(a, "Kayla", new long[] {2_000, 30_000, 60_000, 95_000, 150_000,
                    now}),
                        new TimeNet.Timeline.Row(b, "Aaron", new long[] {20_000, 64_000, 120_000, 175_000, 230_000,
                            now}),
                        new TimeNet.Timeline.Row(c, "Merry", new long[] {90_000, 110_000})),
                List.of(new TimeNet.Timeline.Trip(a, 240_000, 70_000, 9_000),
                        new TimeNet.Timeline.Trip(b, 172_000, 130_000, 2_400)),
                List.of(new TimeNet.Timeline.Mark(1, 45_000, "Built the first forge", "Kayla", true),
                        new TimeNet.Timeline.Mark(2, 200_000, "Dragon attack", "Aaron", false)),
                List.of(new TimeNet.Timeline.Age("The Age of the Forge", 0, 130_000),
                        new TimeNet.Timeline.Age("The Age of Wanderers", 130_000, now)),
                70_000 + 4_000, TimeNet.Timeline.FROM_WATCH, false);
    }
}
