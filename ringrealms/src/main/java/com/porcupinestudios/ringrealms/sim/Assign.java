package com.porcupinestudios.ringrealms.sim;

import com.porcupinestudios.ringrealms.def.Defs;
import com.porcupinestudios.ringrealms.def.JobDef;
import com.porcupinestudios.ringrealms.def.RaceDef;
import com.porcupinestudios.ringrealms.def.RoomTypeDef;
import com.porcupinestudios.ringrealms.state.Colonist;
import com.porcupinestudios.ringrealms.state.Colony;
import com.porcupinestudios.ringrealms.state.Room;
import com.porcupinestudios.ringrealms.state.Site;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.resources.ResourceLocation;

/** Beds to homes, colonists to jobs. Stable: people keep their bed and job while it's still wanted. */
public final class Assign {
    private Assign() {}

    /**
     * Beds to colonists. People keep a bed they may still use, then everyone moves to the best home they may live in
     * that has room: slaves to slave quarters first, everyone to the highest ranked type (a house over a dormitory).
     */
    public static void homes(Colony colony) {
        Map<Integer, Integer> used = new HashMap<>();
        for (Colonist c : colony.colonists) {
            if (!c.alive) {
                continue;
            }
            if (c.is(Colonist.PRISONER)) {
                c.home = -1; // prisoners sleep in the cells
                continue;
            }
            Room r = c.home >= 0 ? colony.room(c.home).orElse(null) : null;
            if (r == null || !isHome(r) || !mayLive(colony, r, c) || used.getOrDefault(r.id(), 0) >= r.beds().size()) {
                c.home = -1;
            } else {
                used.merge(r.id(), 1, Integer::sum);
            }
        }
        List<Room> homes = new ArrayList<>(colony.openRooms().stream().filter(Assign::isHome).toList());
        for (Colonist c : colony.colonists) {
            if (!c.alive || c.is(Colonist.PRISONER)) {
                continue;
            }
            int now = c.home >= 0 ? colony.room(c.home).map(r -> score(r, c)).orElse(Integer.MIN_VALUE)
                    : Integer.MIN_VALUE;
            Room best = null;
            int bestScore = now;
            for (Room r : homes) {
                int sc = score(r, c);
                if (sc > bestScore && mayLive(colony, r, c) && used.getOrDefault(r.id(), 0) < r.beds().size()) {
                    best = r;
                    bestScore = sc;
                }
            }
            if (best != null) {
                if (c.home >= 0) {
                    used.merge(c.home, -1, Integer::sum);
                }
                c.home = best.id();
                used.merge(best.id(), 1, Integer::sum);
            }
        }
    }

    /** How much a colonist would rather live in a room: slaves in slave-only homes first, then the type's rank. */
    private static int score(Room r, Colonist c) {
        RoomTypeDef t = Defs.ROOMS.entries().get(r.type());
        if (t == null) {
            return Integer.MIN_VALUE;
        }
        return (c.is(Colonist.SLAVE) && t.residents().equals("slave") ? 1000 : 0) + t.rank();
    }

    /** The room is in use, its type takes this colonist, and its plaque lets their race live there. */
    private static boolean mayLive(Colony colony, Room r, Colonist c) {
        var pc = colony.control(r.id());
        RoomTypeDef t = Defs.ROOMS.entries().get(r.type());
        return pc.usable() && pc.mayLive(c.who.race()) && t != null && t.admits(c.is(Colonist.SLAVE));
    }

    private static boolean isHome(Room r) {
        RoomTypeDef t = Defs.ROOMS.entries().get(r.type());
        return t != null && t.home();
    }

    public static int beds(Colony colony) {
        return colony.openRooms().stream().filter(Assign::isHome).mapToInt(r -> r.beds().size()).sum();
    }

    public static int freeBeds(Colony colony) {
        return beds(colony) - (int) colony.colonists.stream().filter(c -> c.alive).count();
    }

    /** How many workers a job can use: its quota from rules, else its default, else what its places allow. */
    public static int wanted(Colony colony, ResourceLocation id, JobDef job) {
        if (!Research.unlocked(colony, "job", id)) {
            return 0;
        }
        int capacity = capacity(colony, job);
        Integer quota = colony.quotas.get(id);
        if (quota != null && quota >= 0) {
            return Math.min(quota, capacity);
        }
        return job.defaultQuota() >= 0 ? Math.min(job.defaultQuota(), capacity) : capacity;
    }

    /** Workers one work room fits. */
    public static final int ROOM_WORKERS = 2;

    /** Workers one site fits: its cells over what a worker tends, under its plaque's limit. */
    public static int siteCapacity(Colony colony, Site s, JobDef job) {
        return colony.control(s.id).cap((int) Math.ceil(s.cells.size() / Math.max(1.0, job.perWorker())));
    }

    public static int capacity(Colony colony, JobDef job) {
        ResourceLocation place = job.placeType().orElse(null);
        if (job.atSite()) {
            int n = 0;
            for (Site s : colony.openSites()) {
                if (s.type.equals(place)) {
                    n += siteCapacity(colony, s, job);
                }
            }
            return n;
        }
        if (job.atRoom()) {
            return colony.openRooms().stream().filter(r -> r.type().equals(place))
                    .mapToInt(r -> colony.control(r.id()).cap(ROOM_WORKERS)).sum();
        }
        return switch (job.work()) {
            case "build" -> colony.builds.isEmpty() ? 0 : 4;
            // a guard for every per_worker colonists; a handler for every per_worker slaves
            case "guard" -> (int) Math.ceil(colony.living().size() / Math.max(1.0, job.perWorker()));
            case "handle" -> (int) Math.ceil(colony.colonists.stream().filter(c -> c.alive && c.is(Colonist.SLAVE))
                    .count() / Math.max(1.0, job.perWorker()));
            case "operate" -> colony.machines.size();
            case "repair" -> colony.machines.isEmpty() ? 0 : 2;
            case "haul" -> colony.openSites().isEmpty() ? 0 : 4;
            default -> 2;
        };
    }

    public static void jobs(Colony colony) {
        List<Map.Entry<ResourceLocation, JobDef>> jobs = new ArrayList<>(Defs.JOBS.entries().entrySet());
        jobs.sort(Comparator.comparingInt((Map.Entry<ResourceLocation, JobDef> e) -> e.getValue().priority())
                .thenComparing(e -> e.getKey().toString()));
        Map<ResourceLocation, Integer> want = new HashMap<>();
        for (Map.Entry<ResourceLocation, JobDef> e : jobs) {
            want.put(e.getKey(), wanted(colony, e.getKey(), e.getValue()));
        }
        Map<ResourceLocation, Integer> have = new HashMap<>();
        for (Colonist c : colony.colonists) {
            if (!c.alive || c.job == null) {
                continue;
            }
            if (c.held != null && !c.held.secret()) {
                c.job = null; // known to be gone: someone else does their work
                continue;
            }
            int n = have.getOrDefault(c.job, 0);
            if (n < want.getOrDefault(c.job, 0) && allowed(c, c.job) && !c.is(Colonist.PRISONER)) {
                have.put(c.job, n + 1);
            } else {
                c.job = null;
            }
        }
        for (Map.Entry<ResourceLocation, JobDef> e : jobs) {
            ResourceLocation id = e.getKey();
            JobDef job = e.getValue();
            while (have.getOrDefault(id, 0) < want.get(id)) {
                Colonist best = null;
                double bestScore = -1;
                for (Colonist c : colony.colonists) {
                    if (!c.alive || c.job != null || !c.working() || !allowed(c, id)) {
                        continue;
                    }
                    double score = c.skill(job.skill()) + 3 * c.passion(job.skill());
                    if (score > bestScore) {
                        bestScore = score;
                        best = c;
                    }
                }
                if (best == null) {
                    break;
                }
                best.job = id;
                have.merge(id, 1, Integer::sum);
            }
        }
    }

    private static boolean allowed(Colonist c, ResourceLocation job) {
        if (c.is(Colonist.SLAVE)) {
            JobDef def = Defs.JOBS.entries().get(job);
            if (def != null && def.freeOnly()) {
                return false;
            }
        }
        RaceDef race = Defs.race(c.who.race()).orElse(null);
        return race == null || race.jobFactor(job) > 0;
    }
}
