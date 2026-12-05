package com.porcupinestudios.ringrealms.sim;

import com.porcupinestudios.ringrealms.def.Defs;
import com.porcupinestudios.ringrealms.def.JobDef;
import com.porcupinestudios.ringrealms.def.RaceDef;
import com.porcupinestudios.ringrealms.def.RoomTypeDef;
import com.porcupinestudios.ringrealms.def.ScheduleDef;
import com.porcupinestudios.ringrealms.def.ScheduleDef.Activity;
import com.porcupinestudios.ringrealms.state.Colonist;
import com.porcupinestudios.ringrealms.state.Colony;
import com.porcupinestudios.ringrealms.state.Room;
import com.porcupinestudios.ringrealms.state.Site;
import java.util.List;
import net.minecraft.core.BlockPos;

/**
 * Where a colonist is and what they're doing at an hour: their race's schedule (shifted 12 hours for nocturnal
 * races) bent by their state (the sick stay in bed, sulkers stay home, wanderers roam). Cheap, so bodies can be put
 * in the right place the moment a player arrives (Cities: Skylines' trick).
 */
public final class Schedules {
    private Schedules() {}

    /** Hour 0-23 from the day time; hour 0 is sunrise, as the game's day begins. */
    public static int hour(long dayTime) {
        return (int) ((dayTime % ColonySim.DAY + ColonySim.DAY) % ColonySim.DAY / 1000);
    }

    public static Activity activity(Colonist c, long dayTime) {
        if (c.state.equals("sick")) {
            return Activity.SLEEP;
        }
        RaceDef race = Defs.race(c.who.race()).orElse(null);
        ScheduleDef s = race == null ? ScheduleDef.FALLBACK : Defs.schedule(race);
        int h = hour(dayTime);
        if (race != null && race.extra().nocturnal()) {
            h = (h + 12) % 24;
        }
        Activity a = s.at(h);
        if (a == Activity.WORK && (c.state.equals("sulk") || c.state.equals("wander") || c.job == null)) {
            return Activity.LEISURE;
        }
        return a;
    }

    /** Where the activity happens for this colonist. */
    public static BlockPos place(Colony colony, Colonist c, Activity a) {
        long seed = c.id().getLeastSignificantBits();
        switch (a) {
            case SLEEP -> {
                Room home = c.home >= 0 ? colony.room(c.home).orElse(null) : null;
                if (home != null && !home.beds().isEmpty()) {
                    List<Colonist> housed = colony.colonists.stream().filter(o -> o.alive && o.home == c.home).toList();
                    int i = Math.max(0, housed.indexOf(c)) % home.beds().size();
                    return home.beds().get(i);
                }
                return near(colony.hall(), seed, 3);
            }
            case WORK -> {
                JobDef job = c.job == null ? null : Defs.JOBS.entries().get(c.job);
                if (job != null && job.atSite()) {
                    List<Site> sites = colony.openSites().stream().filter(s -> job.placeType().map(s.type::equals)
                            .orElse(false)).toList();
                    if (!sites.isEmpty()) {
                        Site site = sites.get((int) Math.floorMod(seed, sites.size()));
                        if (!site.cells.isEmpty()) {
                            return site.cell((int) Math.floorMod(seed >> 8, site.cells.size())).above();
                        }
                    }
                }
                if (job != null && job.atRoom()) {
                    for (Room r : colony.openRooms()) {
                        if (job.placeType().map(r.type()::equals).orElse(false)) {
                            return r.center();
                        }
                    }
                }
                if (job != null && job.work().equals("build") && !colony.builds.isEmpty()) {
                    return colony.builds.get(0).anchor;
                }
                return near(colony.hall(), seed, 4);
            }
            case LEISURE -> {
                if (c.state.equals("wander")) {
                    return near(colony.hall(), seed, 24);
                }
                for (Room r : colony.openRooms()) {
                    RoomTypeDef t = Defs.ROOMS.entries().get(r.type());
                    if (t != null && t.kind().equals("common")) {
                        return r.center();
                    }
                }
                return near(colony.hall(), seed, 6);
            }
            default -> {
                return near(colony.hall(), seed, 3);
            }
        }
    }

    private static BlockPos near(BlockPos p, long seed, int r) {
        int dx = (int) Math.floorMod(seed, 2L * r + 1) - r;
        int dz = (int) Math.floorMod(seed >> 16, 2L * r + 1) - r;
        return p.offset(dx, 0, dz);
    }
}
