package com.porcupinestudios.tardisrb.time.gear;

import com.porcupinestudios.ringbearer.api.time.WorldClock;
import com.porcupinestudios.tardisrb.net.TimeNet;
import com.porcupinestudios.tardisrb.time.PastWorlds;
import com.porcupinestudios.tardisrb.time.TimeTravel;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * A passage through time on foot, so the traveller never waits at a loading screen: the place they land in (a past
 * world's chunks are made from the recorder, which takes a while) is made in the background while they travel. Where
 * the recorder holds the way ({@link #timelapse}), they watch the world round them play backwards to the moment (forwards
 * going home): the Chrono-Glasses' view ({@link PastView#script}) with its playhead steered from the present to the
 * moment over {@code transit.rewind.ticks}, starting slow, speeding up and slowing into the moment; then a flash
 * ({@code flash_ticks}) covers the step into the other world, which looks as the timelapse left it. Otherwise (deep
 * time, a world with no record, or the timelapse turned off) the clock unwinds and they fall through the vortex, its
 * date counter running with how much of the landing place is ready. They land when it is ready and the passage has run
 * its shortest time ({@link GearTuning.Transit#ticks}), or after {@code transit.max_ticks} whatever. While travelling
 * they can't be hurt and don't move (their client holds still). Anything that moves a player through time without a
 * TARDIS can use it: {@link #begin} with the level and the step that does the move.
 */
public final class TimeTransit {
    /** Keeps the landing place loaded while it is made (and a little after, until the player's own tickets hold). */
    private static final TicketType<ChunkPos> LANDING = TicketType.create("tardis_rb_time_transit",
            Comparator.comparingLong(ChunkPos::toLong), 6400);

    /**
     * One player's passage.
     *
     * @param go the move itself, run on landing: empty when it went, else why it didn't (the passage is called off)
     * @param state [0] its age in ticks, [1] ticks of the flash left before landing (-1: not landing yet)
     * @param head the timelapse's playhead (its last moment)
     */
    private record Passage(ServerLevel from, ServerLevel to, ChunkPos at, int radius, boolean back, long fromMoment,
            long toMoment, long fromDay, long toDay, int minTicks, int maxTicks, boolean timelapse,
            GearTuning.Rewind rewind, Function<ServerPlayer, Optional<Component>> go, int[] state, long[] head) {}

    private static final Map<UUID, Passage> PASSAGES = new ConcurrentHashMap<>();

    private TimeTransit() {}

    static void register() {
        NeoForge.EVENT_BUS.addListener((ServerTickEvent.Post e) -> tick(e.getServer()));
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedOutEvent e) -> PASSAGES.remove(e.getEntity()
                .getUUID()));
        // between times nothing reaches you
        NeoForge.EVENT_BUS.addListener((LivingIncomingDamageEvent e) -> {
            if (e.getEntity() instanceof ServerPlayer p && PASSAGES.containsKey(p.getUUID())) {
                e.setCanceled(true);
            }
        });
    }

    /** Whether a player is on their way through time. */
    public static boolean travelling(ServerPlayer player) {
        return PASSAGES.containsKey(player.getUUID());
    }

    /**
     * Whether a passage to {@code target} (a moment; the present going home) plays as a timelapse: the timelapse is
     * on, the moment is in the world's time (not deep time) and the world the player stands in keeps a record.
     */
    public static boolean timelapse(ServerPlayer player, long target) {
        ServerLevel here = player.serverLevel();
        return GearTuning.get().transit().rewind().enabled() && target >= 0
                && TimeTravel.timeOf(player).orElse(0L) >= 0
                && (PastWorlds.isPast(here.dimension()) || !PastWorlds.timeless(player.server, here));
    }

    /** The shortest a passage to {@code moment} (empty: the present) lasts. */
    public static int shortest(ServerPlayer player, Optional<Long> moment) {
        long now = TimeTravel.now(player.server);
        long target = moment.orElse(now);
        long from = TimeTravel.timeOf(player).orElse(now);
        boolean lapse = timelapse(player, target);
        GearTuning.Transit t = GearTuning.get().transit();
        return t.ticks(target < from, lapse) + (lapse ? t.rewind().flashTicks() : 0);
    }

    /**
     * Starts a passage. {@code to} is the level the player will be in (open a past first: its chunks start being made
     * now, round the player's own x and z); {@code moment} the moment they reach (empty: the present).
     *
     * @return false if they are already on their way
     */
    public static boolean begin(ServerPlayer player, ServerLevel to, Optional<Long> moment,
            Function<ServerPlayer, Optional<Component>> go) {
        if (travelling(player)) {
            return false;
        }
        MinecraftServer server = player.server;
        GearTuning.Transit t = GearTuning.get().transit();
        long now = TimeTravel.now(server);
        long from = TimeTravel.timeOf(player).orElse(now);
        long target = moment.orElse(now);
        boolean back = target < from;
        boolean lapse = timelapse(player, target);
        int min = t.ticks(back, lapse);
        int max = Math.max(min, t.maxTicks());
        ChunkPos at = player.chunkPosition();
        to.getChunkSource().addRegionTicket(LANDING, at, t.radius(), at);
        if (PastWorlds.isPast(to.dimension())) {
            PastWorlds.hold(to.dimension(), now + max + t.rewind().flashTicks() + 100); // nobody is in it yet
        }
        if (lapse) {
            ResourceKey<Level> record = PastWorlds.present(server, player.serverLevel().dimension());
            PastView.script(player, record, from, t.rewind().radius(), t.rewind().loadPerTick());
        }
        Passage p = new Passage(player.serverLevel(), to, at, t.radius(), back, from, target,
                WorldClock.dayTimeAt(server, from), WorldClock.dayTimeAt(server, target), min, max, lapse,
                t.rewind(), go, new int[] {0, -1}, new long[] {from});
        PASSAGES.put(player.getUUID(), p);
        send(player, p, TimeNet.Transit.START, 0, 0, ready(p), "");
        return true;
    }

    /**
     * The timelapse's playhead at {@code f} (0-1) of the way from {@code from} to {@code to}: eased at both ends, and
     * over a curve that gives the time nearest the present as much room as the far past ({@code scale} ticks set how
     * much), so the newest changes are seen undone, not skipped.
     */
    public static long playhead(long from, long to, float f, long scale) {
        long span = Math.abs(to - from);
        if (span == 0) {
            return to;
        }
        float x = Math.max(0, Math.min(1, f));
        double e = x * x * (3 - 2 * x);
        double k = Math.log1p(span / (double) Math.max(1, scale));
        // how far from the present end: 0 at the present, span at the far end
        java.util.function.DoubleUnaryOperator out = u -> k < 1e-6 ? u * span : span * Math.expm1(k * u)
                / Math.expm1(k);
        return to < from ? from - Math.round(out.applyAsDouble(e)) : to - Math.round(out.applyAsDouble(1 - e));
    }

    /** How much of the landing place is made (0-1): its chunks loaded in full. */
    private static float ready(Passage p) {
        int total = 0;
        int done = 0;
        for (int dx = -p.radius; dx <= p.radius; dx++) {
            for (int dz = -p.radius; dz <= p.radius; dz++) {
                total++;
                if (p.to.getChunkSource().getChunkNow(p.at.x + dx, p.at.z + dz) != null) {
                    done++;
                }
            }
        }
        return total == 0 ? 1 : done / (float) total;
    }

    private static void tick(MinecraftServer server) {
        if (PASSAGES.isEmpty()) {
            return;
        }
        for (UUID id : List.copyOf(PASSAGES.keySet())) {
            Passage p = PASSAGES.get(id);
            ServerPlayer player = server.getPlayerList().getPlayer(id);
            if (p == null || player == null) {
                PASSAGES.remove(id);
                continue;
            }
            if (player.isDeadOrDying() || player.serverLevel() != p.from) {
                PASSAGES.remove(id);
                end(player, p);
                send(player, p, TimeNet.Transit.ABORT, 0, 0, 0, Component.translatableWithFallback(
                        "tardis_rb.transit.lost", "The way through time closed").getString());
                continue;
            }
            int age = ++p.state[0];
            float progress = Math.min(1, age / (float) Math.max(1, p.minTicks));
            float speed = 0;
            if (p.timelapse) {
                long head = playhead(p.fromMoment, p.toMoment, progress, p.rewind.scale());
                speed = Math.abs(head - p.head[0]);
                p.head[0] = head;
                PastView.steer(player, head);
            }
            float ready = ready(p);
            if (p.state[1] > 0) {
                p.state[1]--; // the flash: the step into the other world comes when it has covered the screen
                if (p.state[1] > 0) {
                    continue;
                }
            } else if (!(age >= p.minTicks && (ready >= 1 || age >= p.maxTicks))) {
                if (age % 2 == 0) {
                    send(player, p, TimeNet.Transit.PROGRESS, speed, progress, ready, "");
                }
                continue;
            } else if (p.timelapse && p.rewind.flashTicks() > 0 && p.state[1] < 0) {
                p.state[1] = p.rewind.flashTicks();
                send(player, p, TimeNet.Transit.LAND, 0, 1, ready, "");
                continue;
            }
            PASSAGES.remove(id);
            Optional<Component> no = p.go.apply(player);
            end(player, p);
            if (no.isPresent()) {
                send(player, p, TimeNet.Transit.ABORT, 0, 1, ready, no.get().getString());
            } else {
                send(player, p, TimeNet.Transit.ARRIVE, 0, 1, 1, "");
            }
        }
    }

    /** The timelapse's view ends (the world it showed is now the one the traveller stands in, or the trip is off). */
    private static void end(ServerPlayer player, Passage p) {
        if (p.timelapse && PastView.scripted(player)) {
            PastView.end(player);
        }
    }

    private static void send(ServerPlayer player, Passage p, int stage, float speed, float progress, float ready,
            String message) {
        MinecraftServer server = player.server;
        long head = p.head[0];
        PacketDistributor.sendToPlayer(player, new TimeNet.Transit(stage, p.back, p.timelapse, p.fromDay, p.toDay,
                head, WorldClock.dayTimeAt(server, head), TimeTravel.now(server), speed, progress, ready, p.minTicks,
                p.rewind.sunCycles(), p.timelapse && p.rewind.fog() ? p.rewind.radius() * 16 + 8 : 0, message));
    }
}
