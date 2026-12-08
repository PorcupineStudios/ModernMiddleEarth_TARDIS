package com.porcupinestudios.ringrealms.sim;

import com.porcupinestudios.ringrealms.def.Defs;
import com.porcupinestudios.ringrealms.state.Colonies;
import com.porcupinestudios.ringrealms.state.Colony;
import com.porcupinestudios.ringrealms.state.Room;
import com.porcupinestudios.ringrealms.state.Site;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/**
 * Buildings measure themselves (Aaron, 2026-12-06: "make things intuitive without needing a wiki"): a block changed in
 * or next to a registered room or site has that building measured again {@code buildings.remeasure_ticks} later, so a
 * player who mends a wall or adds a bed sees it count without pressing anything. The slow recheck of every building
 * ({@code sim.recheck_periods}) still catches what this misses (land changed while unloaded).
 */
public final class Remeasure {
    private record Key(UUID colony, int place) {}

    /** Buildings waiting to be measured, and the tick they are due. */
    private static final Map<Key, Long> DUE = new HashMap<>();
    /** When each building was last measured here, so none is measured more often than the setting. */
    private static final Map<Key, Long> LAST = new HashMap<>();

    private Remeasure() {}

    public static void register() {
        NeoForge.EVENT_BUS.addListener((BlockEvent.NeighborNotifyEvent e) -> {
            if (e.getLevel() instanceof ServerLevel level) {
                changed(level, e.getPos());
            }
        });
        NeoForge.EVENT_BUS.addListener((ServerTickEvent.Post e) -> tick(e.getServer()));
        NeoForge.EVENT_BUS.addListener((ServerStoppingEvent e) -> {
            DUE.clear();
            LAST.clear();
        });
    }

    /** A block changed: every registered building it is in or next to is due to be measured. */
    public static void changed(ServerLevel level, BlockPos pos) {
        Colonies all = Colonies.get(level.getServer());
        if (all.all().isEmpty()) {
            return;
        }
        int radius = Defs.settings().sim().colonyRadius() + 64;
        long now = level.getServer().overworld().getGameTime();
        int wait = Math.max(1, Defs.settings().buildings().remeasureTicks());
        for (Colony c : all.all()) {
            if (!c.charter.dimension().equals(level.dimension())
                    || c.charter.hall().distSqr(pos) > (double) radius * radius) {
                continue;
            }
            for (Room r : c.rooms) {
                if (near(pos, r.min(), r.max()) || pos.distManhattan(r.marker()) <= 2) {
                    due(new Key(c.id(), r.id()), now, wait);
                }
            }
            for (Site s : c.sites) {
                var b = s.bounds();
                if (near(pos, new BlockPos(b.minX(), b.minY(), b.minZ()), new BlockPos(b.maxX(), b.maxY(), b.maxZ()))
                        || pos.distManhattan(s.marker) <= 2) {
                    due(new Key(c.id(), s.id), now, wait);
                }
            }
        }
    }

    /** Whether {@code pos} is in the box or one block outside it (the walls, the fence, the roof). */
    private static boolean near(BlockPos pos, BlockPos min, BlockPos max) {
        return pos.getX() >= min.getX() - 1 && pos.getX() <= max.getX() + 1
                && pos.getY() >= min.getY() - 1 && pos.getY() <= max.getY() + 1
                && pos.getZ() >= min.getZ() - 1 && pos.getZ() <= max.getZ() + 1;
    }

    private static void due(Key k, long now, int wait) {
        if (DUE.containsKey(k)) {
            return; // already waiting: changes keep coming, it is measured when due all the same
        }
        long last = LAST.getOrDefault(k, Long.MIN_VALUE / 2);
        DUE.put(k, Math.max(now + wait, last + wait));
    }

    /** Whether a building is waiting to be measured (for tests). */
    public static boolean pending(Colony colony, int place) {
        return DUE.containsKey(new Key(colony.id(), place));
    }

    private static void tick(MinecraftServer server) {
        if (DUE.isEmpty()) {
            return;
        }
        long now = server.overworld().getGameTime();
        Colonies all = Colonies.get(server);
        boolean any = false;
        for (Iterator<Map.Entry<Key, Long>> it = DUE.entrySet().iterator(); it.hasNext();) {
            Map.Entry<Key, Long> e = it.next();
            if (e.getValue() > now) {
                continue;
            }
            it.remove();
            Key k = e.getKey();
            LAST.put(k, now);
            Colony c = all.get(k.colony()).orElse(null);
            ServerLevel level = c == null ? null : server.getLevel(c.charter.dimension());
            if (level == null) {
                continue;
            }
            String before = c.controls.containsKey(k.place()) ? c.controls.get(k.place()).problem : "";
            if (Places.recheck(level, c, k.place())) {
                String after = c.controls.containsKey(k.place()) ? c.controls.get(k.place()).problem : "";
                if (!before.equals(after)) {
                    Assign.homes(c);
                    Assign.jobs(c);
                }
                any = true;
            }
        }
        if (any) {
            all.setDirty();
        }
        if (LAST.size() > 4096) {
            LAST.values().removeIf(t -> t < now - 1200);
        }
    }
}
