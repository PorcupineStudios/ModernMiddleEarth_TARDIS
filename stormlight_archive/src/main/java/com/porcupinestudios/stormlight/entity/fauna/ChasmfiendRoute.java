package com.porcupinestudios.stormlight.entity.fauna;

import com.porcupinestudios.ringbearer.api.navigation.LevelVoxels;
import com.porcupinestudios.ringbearer.api.navigation.RoutePlanner;
import com.porcupinestudios.ringbearer.api.navigation.RoutePlanner.Kind;
import com.porcupinestudios.ringbearer.api.navigation.RoutePlanner.Move;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.world.phys.Vec3;

/**
 * A chasmfiend's way to somewhere its walking path can't reach (a player up on a plateau, down in a chasm, across a
 * rockfall): a route from the api's {@link RoutePlanner}, which knows what it can do (walk, step, climb a wall head
 * first, go head first down a cliff), followed a move at a time. Walks are steered along the route's spots (pure
 * pursuit, through its {@code SteeringMoveControl}); climbs and descents hand over to the chasmfiend's own
 * {@code climbUp}/{@code climbDown}, which come back here when done. Numbers in {@code fauna/chasmfiend.json}
 * ({@code route_*}). The same planner runs in {@code api/tools/rig_course/Roam.java}, which drives the rig along random
 * routes on real Shattered Plains terrain.
 */
final class ChasmfiendRoute {
    private final Chasmfiend fiend;
    @Nullable
    private List<Move> moves;
    private int at;
    /** Where it was going, and when it last got nearer to it. */
    private Vec3 goal = Vec3.ZERO;
    private double best;
    private int sinceBest;
    private int replans;
    /** Ticks before it may plan again after giving up. */
    private int cooldown;
    private String lastPlan = "none";

    ChasmfiendRoute(Chasmfiend fiend) {
        this.fiend = fiend;
    }

    boolean active() {
        return moves != null;
    }

    void clear() {
        moves = null;
    }

    /** The goal it is routing to, or null. */
    @Nullable
    Vec3 goal() {
        return moves == null ? null : goal;
    }

    /**
     * Works out a route to {@code to}; whether it found one that gets there (or nearer than it is, {@code partial}). A
     * route that is all walking is left to the navigation, which follows the same ground more cheaply.
     */
    boolean plan(Vec3 to, boolean partial) {
        if (cooldown > 0) {
            return false;
        }
        FaunaTuning t = Chasmfiend.T;
        RoutePlanner.Route r = RoutePlanner.plan(new LevelVoxels(fiend.level()), fiend.ability(), fiend.getX(),
                fiend.getY(), fiend.getZ(), to.x, to.y, to.z, Math.max(2, fiend.getBbWidth()),
                (int) t.num("route_range", 96), (int) t.num("route_nodes", 60000));
        lastPlan = r == null ? "can't stand" : (r.reached() ? "reaches" : "short") + (r.climbs() ? ", climbs" : ", walks") + " ("
                + r.visited() + " spots)";
        if (r == null || r.moves().isEmpty() || !r.climbs() || !r.reached() && !partial) {
            cooldown = (int) t.num("route_cooldown", 60);
            return false;
        }
        moves = r.moves();
        at = 0;
        goal = to;
        best = Double.MAX_VALUE;
        sinceBest = 0;
        return true;
    }

    /** One tick while it follows the route (in PROWL): walking, or starting the next climb. */
    void tick() {
        if (cooldown > 0) {
            cooldown--;
        }
        if (moves == null) {
            return;
        }
        if (at >= moves.size()) {
            moves = null;
            replans = 0;
            return;
        }
        Move m = moves.get(at);
        if (m.kind() != Kind.WALK) {
            at++;
            Vec3 dir = new Vec3(m.dx(), 0, m.dz()).normalize();
            if (m.kind() == Kind.CLIMB_UP) {
                fiend.routeClimbUp(dir);
            } else {
                fiend.routeClimbDown(dir, m.y());
            }
            return;
        }
        // walking: toward a spot a look-ahead along the route, never past the next climb
        double look = Math.max(2.5, fiend.getBbWidth() * 1.5);
        int target = at;
        while (target + 1 < moves.size() && moves.get(target + 1).kind() == Kind.WALK
                && flat(moves.get(target)) < look) {
            target++;
        }
        // passed: the next spot is within reach, on to the one after
        while (at < moves.size() && moves.get(at).kind() == Kind.WALK && flat(moves.get(at)) < Math.max(1, fiend.getBbWidth() * 0.5)) {
            at++;
        }
        Move aim = moves.get(Math.min(target, moves.size() - 1));
        fiend.getNavigation().stop();
        fiend.getMoveControl().setWantedPosition(aim.x() + 0.5, aim.y(), aim.z() + 0.5, Chasmfiend.T.num("route_speed", 1.1));
        // stuck: no nearer the end of this walk for a while; plan again, and after a few tries give up
        Move end = moves.get(Math.min(moves.size() - 1, lastWalk()));
        double d = Math.sqrt(sq(end.x() + 0.5 - fiend.getX()) + sq(end.z() + 0.5 - fiend.getZ())) + Math.abs(end.y() - fiend.getY());
        if (d < best - 0.5) {
            best = d;
            sinceBest = 0;
        } else if (++sinceBest > Chasmfiend.T.num("route_stuck_ticks", 100)) {
            moves = null;
            if (++replans <= 2) {
                plan(goal, true);
            } else {
                replans = 0;
                cooldown = (int) Chasmfiend.T.num("route_cooldown", 60) * 4;
            }
        }
    }

    /** What it is doing, for tests' failure messages. */
    String debug() {
        return "route " + (moves == null ? "none" : "move " + at + " of " + moves.size()
                + (at < moves.size() ? " (" + moves.get(at).kind() + ")" : "")) + ", cooldown " + cooldown + ", replans "
                + replans + ", last plan " + lastPlan;
    }

    /** A climb finished: on with the route, measuring progress afresh. */
    void climbed() {
        best = Double.MAX_VALUE;
        sinceBest = 0;
    }

    /** A climb gave up: plan again from where it is. */
    void climbFailed() {
        moves = null;
        if (++replans <= 2) {
            plan(goal, true);
        }
    }

    private int lastWalk() {
        int k = at;
        while (k + 1 < moves.size() && moves.get(k + 1).kind() == Kind.WALK) {
            k++;
        }
        return k;
    }

    private double flat(Move m) {
        return Math.sqrt(sq(m.x() + 0.5 - fiend.getX()) + sq(m.z() + 0.5 - fiend.getZ()));
    }

    private static double sq(double v) {
        return v * v;
    }
}
