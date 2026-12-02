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
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.level.ChunkPos;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * A passage through time on foot, so the traveller never waits at a loading screen: the place they land in (a past
 * world's chunks are made from the recorder, which takes a while) is made in the background while their client plays
 * the transition (the clock unwinds, then the fall through the vortex, its date counter running with how much of the
 * landing place is ready). They land when it is ready and the transition has run its shortest time
 * ({@code transit.min_ticks}), or after {@code transit.max_ticks} whatever. While falling they can't be hurt and don't
 * move (their client holds still). Anything that moves a player through time without a TARDIS can use it:
 * {@link #begin} with the level and the step that does the move.
 */
public final class TimeTransit {
    /** Keeps the landing place loaded while it is made (and a little after, until the player's own tickets hold). */
    private static final TicketType<ChunkPos> LANDING = TicketType.create("tardis_rb_time_transit",
            Comparator.comparingLong(ChunkPos::toLong), 6400);

    /**
     * One player's passage.
     *
     * @param go the move itself, run on landing: empty when it went, else why it didn't (the passage is called off)
     */
    private record Passage(ServerLevel from, ServerLevel to, ChunkPos at, int radius, boolean back, long fromDay,
            long toDay, int minTicks, int maxTicks, Function<ServerPlayer, Optional<Component>> go, int[] age) {}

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
     * Starts a passage. {@code to} is the level the player will be in (open a past first: its chunks start being made
     * now, round the player's own x and z); {@code moment} the moment they reach (empty: the present).
     *
     * @return false if they are already on their way
     */
    public static boolean begin(ServerPlayer player, ServerLevel to, Optional<Long> moment, int minTicks,
            Function<ServerPlayer, Optional<Component>> go) {
        if (travelling(player)) {
            return false;
        }
        MinecraftServer server = player.server;
        GearTuning.Transit t = GearTuning.get().transit();
        long now = TimeTravel.now(server);
        long from = TimeTravel.timeOf(player).orElse(now);
        long target = moment.orElse(now);
        ChunkPos at = player.chunkPosition();
        to.getChunkSource().addRegionTicket(LANDING, at, t.radius(), at);
        if (PastWorlds.isPast(to.dimension())) {
            PastWorlds.hold(to.dimension(), now + Math.max(minTicks, t.maxTicks()) + 100); // nobody is in it yet
        }
        Passage p = new Passage(player.serverLevel(), to, at, t.radius(), target < from,
                WorldClock.dayTimeAt(server, from), WorldClock.dayTimeAt(server, target), minTicks,
                Math.max(minTicks, t.maxTicks()), go, new int[1]);
        PASSAGES.put(player.getUUID(), p);
        send(player, p, TimeNet.Transit.START, ready(p), "");
        return true;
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
                send(player, p, TimeNet.Transit.ABORT, 0, Component.translatableWithFallback(
                        "tardis_rb.transit.lost", "The way through time closed").getString());
                continue;
            }
            int age = ++p.age[0];
            float ready = ready(p);
            boolean landed = age >= p.minTicks && (ready >= 1 || age >= p.maxTicks);
            if (!landed) {
                if (age % 2 == 0) {
                    send(player, p, TimeNet.Transit.PROGRESS, ready, "");
                }
                continue;
            }
            PASSAGES.remove(id);
            Optional<Component> no = p.go.apply(player);
            if (no.isPresent()) {
                send(player, p, TimeNet.Transit.ABORT, ready, no.get().getString());
            } else {
                send(player, p, TimeNet.Transit.ARRIVE, 1, "");
            }
        }
    }

    private static void send(ServerPlayer player, Passage p, int stage, float ready, String message) {
        PacketDistributor.sendToPlayer(player, new TimeNet.Transit(stage, p.back, p.fromDay, p.toDay, ready,
                p.minTicks, message));
    }
}
