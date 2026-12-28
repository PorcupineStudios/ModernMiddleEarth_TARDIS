package com.porcupinestudios.tardisrb.wiring;

import com.porcupinestudios.tardisrb.net.WiringNet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.phys.Vec3;

/**
 * Which values on a level's screens changed and who has yet to hear of it. Players close by get them ten times a second,
 * all others who have the screen's chunk once a second, so nobody walks up to an old value. However often a value changed,
 * only what it is now is sent, and all screens go in one packet.
 */
final class DisplayNews {
    private static final int CLOSE_TICKS = 2;
    private static final int FAR_TICKS = 20;
    private static final double CLOSE = 48;
    /**
     * Nobody has a chunk that is further off than this, so a screen that is stands on a moving ship, whose blocks are kept
     * far from where it is seen.
     */
    private static final double SHIP = 1024;

    /** By screen block, a bit for each line ({@code LogicTuning.LINES} at most). */
    private final Map<BlockPos, Long> close = new HashMap<>();
    private final Map<BlockPos, Long> far = new HashMap<>();

    void add(BlockPos pos, int line) {
        close.merge(pos.immutable(), 1L << line, (a, b) -> a | b);
    }

    void send(ServerLevel level) {
        long t = level.getGameTime();
        if (t % CLOSE_TICKS == 0 && !close.isEmpty()) {
            send(level, close, true);
            close.forEach((p, lines) -> far.merge(p, lines, (a, b) -> a | b));
            close.clear();
        }
        if (t % FAR_TICKS == 0 && !far.isEmpty()) {
            send(level, far, false);
            far.clear();
        }
    }

    private static void send(ServerLevel level, Map<BlockPos, Long> news, boolean closeOnly) {
        Map<ServerPlayer, Map<BlockPos, Map<Integer, Double>>> to = new HashMap<>();
        news.forEach((pos, lines) -> {
            List<ServerPlayer> players = level.getChunkSource().chunkMap.getPlayers(new ChunkPos(pos), false);
            if (players.isEmpty() || !(level.getBlockEntity(pos) instanceof DisplayBlockEntity be)) {
                return;
            }
            Map<Integer, Double> values = null;
            for (ServerPlayer p : players) {
                double away = p.distanceToSqr(Vec3.atCenterOf(pos));
                if (closeOnly && away > CLOSE * CLOSE && away < SHIP * SHIP) {
                    continue;
                }
                if (values == null) {
                    values = be.values(lines);
                }
                to.computeIfAbsent(p, k -> new HashMap<>()).put(pos, values);
            }
        });
        to.forEach(WiringNet::sendScreens);
    }
}
