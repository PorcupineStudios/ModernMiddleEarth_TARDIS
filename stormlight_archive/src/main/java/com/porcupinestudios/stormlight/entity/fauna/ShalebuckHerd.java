package com.porcupinestudios.stormlight.entity.fauna;

import com.porcupinestudios.stormlight.StormlightArchive;
import com.porcupinestudios.stormlight.weather.Highstorms;
import com.porcupinestudios.ringbearer.api.weather.StormWalls;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.WeakHashMap;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySelector;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;

/**
 * The mind of a shalebuck herd (docs/plans/roshar-fauna.md, Shalebucks): one choice for all of them, so none ever goes
 * off alone. It grazes a while, two lookouts at its edges and the young in its middle, then walks on together, each
 * following the leader's own footsteps so the herd narrows through a gap and widens after it. A wild one runs, all
 * together, from any player it notices in clear weather. Before a highstorm the grown ones gather, face east and lock
 * their shells ({@link ShalebuckMound}); three or more make a calm behind them where the young huddle and players
 * can sit the storm out, if they come up to a wild herd the right way (each mistake makes it warier until it breaks).
 * Three storms sat out with a herd and it is tame, to everyone.
 * <p>
 * Not saved itself: every member remembers which herd it is of, its storms, whether it is tame and where it settled.
 */
public final class ShalebuckHerd {
    public enum State {
        GRAZE, TRAVEL, FOLLOW, ALARM, STAMPEDE, GATHER, STORM
    }

    /** One mound: where, and who has which place in it. */
    private static final class Mound {
        final Vec3 anchor;
        final Map<UUID, Integer> places = new HashMap<>();
        final List<Vec3> spots = new ArrayList<>();
        final List<ShalebuckMound.Place> shape;
        final Set<UUID> locked = new HashSet<>();
        @Nullable
        AABB zone;

        Mound(Vec3 anchor, List<ShalebuckMound.Place> shape) {
            this.anchor = anchor;
            this.shape = shape;
        }
    }

    private static final Map<ServerLevel, Map<UUID, ShalebuckHerd>> HERDS = new WeakHashMap<>();

    private final ServerLevel level;
    private final UUID id;
    private final Map<UUID, Shalebuck> members = new HashMap<>();
    private long ticked = -1;
    private State state = State.GRAZE;
    private int stateTicks;
    // what it has been through
    private int storms;
    private boolean tame;
    @Nullable
    private BlockPos home;
    // grazing
    private Vec3 middle = Vec3.ZERO;
    private int grazeFor;
    private final Map<UUID, Vec3> spots = new HashMap<>();
    private final Set<UUID> lookouts = new HashSet<>();
    // moving
    @Nullable
    private UUID leader;
    private double heading;
    @Nullable
    private Vec3 goal;
    private final Deque<Vec3> route = new ArrayDeque<>();
    /** On its way where it was sent, not on a walk of its own. */
    private boolean sent;
    /** Those it waited for too long (down a chasm, say) and walks on without, till they catch up. */
    private final Set<UUID> leftBehind = new HashSet<>();
    private int waited;
    private int arriving;
    /** The leader's footsteps, oldest first, and how far along them each is. */
    private final List<Vec3> trail = new ArrayList<>();
    private final List<Double> along = new ArrayList<>();
    private final Map<UUID, Integer> rank = new HashMap<>();
    private final Map<UUID, Double> progress = new HashMap<>();
    private int stuck;
    private int zigzag;
    @Nullable
    private Player following;
    // fright
    @Nullable
    private LivingEntity threat;
    private int grace;
    private int calmDown;
    private double wariness;
    private int warned;
    // storms
    private double untilStorm = StormSense.NEVER;
    private boolean storming;
    private boolean seenStorm;
    private final List<Mound> mounds = new ArrayList<>();
    private int noMound;
    private final Map<UUID, BlockPos> shelters = new HashMap<>();
    private final Set<UUID> riders = new HashSet<>();
    /** Tests: ticks until the storm (0: on now), instead of the world's. */
    @Nullable
    private Double stormSet;
    private final Map<String, Double> tune = new HashMap<>();

    private ShalebuckHerd(ServerLevel level, UUID id) {
        this.level = level;
        this.id = id;
        this.heading = level.random.nextDouble() * Math.PI * 2;
    }

    // ---------------------------------------------------------------- which herd

    static ShalebuckHerd of(ServerLevel level, UUID id) {
        return HERDS.computeIfAbsent(level, l -> new HashMap<>()).computeIfAbsent(id, i -> new ShalebuckHerd(level, i));
    }

    private static Collection<ShalebuckHerd> all(ServerLevel level) {
        Map<UUID, ShalebuckHerd> m = HERDS.get(level);
        return m == null ? List.of() : m.values();
    }

    /** The herd nearest a new shalebuck to join, or a new one. */
    static UUID near(Shalebuck s) {
        double r = Shalebuck.num("join_radius", 16);
        Shalebuck best = null;
        for (Shalebuck o : s.level().getEntitiesOfClass(Shalebuck.class, s.getBoundingBox().inflate(r),
                o -> o != s && o.isAlive() && o.herdId() != null)) {
            if (best == null || o.distanceToSqr(s) < best.distanceToSqr(s)) {
                best = o;
            }
        }
        return best != null ? best.herdId() : UUID.randomUUID();
    }

    /** The herd nearest a place, or null. */
    @Nullable
    public static ShalebuckHerd nearest(ServerLevel level, Vec3 at) {
        ShalebuckHerd best = null;
        for (ShalebuckHerd h : all(level)) {
            if (!h.members.isEmpty() && (best == null || h.middle().distanceToSqr(at) < best.middle().distanceToSqr(at))) {
                best = h;
            }
        }
        return best;
    }

    /**
     * Whether an entity is out of a highstorm's reach among shalebucks: in the calm behind a locked mound, or locked in
     * one that holds.
     */
    public static boolean shelters(Level level, Entity e) {
        if (!(level instanceof ServerLevel sl)) {
            return false;
        }
        for (ShalebuckHerd h : all(sl)) {
            if (!h.mounds.isEmpty() && h.sheltered(e)) {
                return true;
            }
        }
        return false;
    }

    // ---------------------------------------------------------------- what others may ask

    public UUID id() {
        return id;
    }

    public State state() {
        return state;
    }

    public boolean tame() {
        return tame;
    }

    /** Storms sat out with a player since it last took fright at one. */
    public int storms() {
        return storms;
    }

    public double wariness() {
        return wariness;
    }

    public Collection<Shalebuck> members() {
        return List.copyOf(members.values());
    }

    /** Where it has settled (a tame herd: where it was last led), or null. */
    @Nullable
    public BlockPos home() {
        return home;
    }

    public void setHome(@Nullable BlockPos home) {
        this.home = home;
        remember();
    }

    /** Grazing in peace. */
    public boolean settled() {
        return state == State.GRAZE;
    }

    public boolean gathering() {
        return state == State.GATHER || state == State.STORM;
    }

    /** The calms behind its mounds that hold now. */
    public List<AABB> calms() {
        List<AABB> out = new ArrayList<>();
        for (Mound m : mounds) {
            if (m.zone != null) {
                out.add(m.zone);
            }
        }
        return out;
    }

    /** How many stand locked in mounds that hold. */
    public int lockedTogether() {
        int n = 0;
        for (Mound m : mounds) {
            if (m.zone != null) {
                n += m.locked.size();
            }
        }
        return n;
    }

    boolean sheltered(Entity e) {
        for (Mound m : mounds) {
            if (m.zone != null && (m.locked.contains(e.getUUID()) || m.zone.contains(e.position()))) {
                return true;
            }
        }
        return false;
    }

    /** Sends it along a way, point after point, together (commands, and whoever herds it). */
    public void drive(List<Vec3> way) {
        route.addAll(way);
        if (!route.isEmpty() && (settled() || state == State.TRAVEL && !sent)) { // a walk of its own can wait
            depart(route.poll());
            sent = true;
        }
    }

    public void setTame(boolean tame) {
        this.tame = tame;
        if (tame && home == null) {
            home = BlockPos.containing(middle());
        }
        remember();
    }

    /** Tests: the storm as if {@code ticks} away (0: on now; null: the world's own). */
    public void setStorm(@Nullable Double ticks) {
        stormSet = ticks;
        senseStorm();
    }

    /** Overrides one number for this herd only (tests). */
    public void tune(String key, double value) {
        tune.put(key, value);
    }

    private double num(String key, double fallback) {
        Double o = tune.get(key);
        return o != null ? o : Shalebuck.num(key, fallback);
    }

    private int ticks(String key, int fallback) {
        return (int) Math.round(num(key, fallback));
    }

    // ---------------------------------------------------------------- members

    /** Called by every member each tick; the first to call moves the herd's mind on. */
    void tick(Shalebuck s) {
        if (members.put(s.getUUID(), s) == null) {
            storms = Math.max(storms, s.rememberedStorms());
            tame |= s.rememberedTame();
            if (home == null) {
                home = s.rememberedHome();
            }
            s.remember(storms, tame, home);
            if (members.size() == 1) {
                middle = s.position();
            }
        }
        long now = level.getGameTime();
        if (now != ticked) {
            ticked = now;
            think();
        }
    }

    void lost(Shalebuck s) {
        members.remove(s.getUUID());
        for (Mound m : mounds) {
            m.places.remove(s.getUUID());
            m.locked.remove(s.getUUID());
        }
        holdMounds();
        if (members.isEmpty()) {
            Map<UUID, ShalebuckHerd> m = HERDS.get(level);
            if (m != null) {
                m.remove(id, this);
            }
        }
    }

    private void remember() {
        for (Shalebuck s : members.values()) {
            s.remember(storms, tame, home);
        }
    }

    private List<Shalebuck> grown() {
        List<Shalebuck> out = new ArrayList<>();
        for (Shalebuck s : members.values()) {
            if (!s.isBaby()) {
                out.add(s);
            }
        }
        out.sort(Comparator.comparingInt(Entity::getId));
        return out;
    }

    private List<Shalebuck> young() {
        List<Shalebuck> out = new ArrayList<>();
        for (Shalebuck s : members.values()) {
            if (s.isBaby()) {
                out.add(s);
            }
        }
        out.sort(Comparator.comparingInt(Entity::getId));
        return out;
    }

    /** The middle of the herd. */
    public Vec3 middle() {
        if (members.isEmpty()) {
            return middle;
        }
        Vec3 sum = Vec3.ZERO;
        for (Shalebuck s : members.values()) {
            sum = sum.add(s.position());
        }
        return sum.scale(1.0 / members.size());
    }

    /** How far the furthest of it is from its middle. */
    public double spread() {
        Vec3 c = middle();
        double most = 0;
        for (Shalebuck s : members.values()) {
            most = Math.max(most, s.position().distanceTo(c));
        }
        return most;
    }

    @Nullable
    private Shalebuck leader() {
        Shalebuck l = leader == null ? null : members.get(leader);
        if (l == null || !l.isAlive()) {
            List<Shalebuck> g = grown();
            l = g.isEmpty() ? members.values().stream().findFirst().orElse(null) : g.get(0);
            leader = l == null ? null : l.getUUID();
        }
        return l;
    }

    // ---------------------------------------------------------------- the mind

    private void become(State next) {
        if (gathering() && next != State.GATHER && next != State.STORM) {
            breakMounds();
        }
        state = next;
        stateTicks = 0;
        spots.clear();
        if (next != State.GRAZE) {
            lookouts.clear();
        }
        if (next == State.GRAZE) {
            middle = middle();
            grazeFor = ticks("graze_ticks", 700) + level.random.nextInt(Math.max(1, ticks("graze_ticks", 700)));
            if (tame) {
                grazeFor *= Math.max(1, ticks("tame_rest", 3));
            }
            goal = null;
            following = null;
        }
    }

    private void think() {
        members.values().removeIf(s -> !s.isAlive() || s.isRemoved() || s.level() != level);
        if (members.isEmpty()) {
            return;
        }
        stateTicks++;
        if (grace > 0) {
            grace--;
        }
        if (warned > 0) {
            warned--;
        }
        if (calmDown > 0) {
            calmDown--;
        }
        long now = level.getGameTime();
        int phase = Math.floorMod(id.hashCode(), 20);
        if (now % 20 == phase) {
            senseStorm();
            if (now % 100 == phase) {
                joinUp();
            }
        }
        if (!gathering() && state != State.STAMPEDE && state != State.ALARM && now % 5 == phase % 5) {
            LivingEntity t = senseThreat();
            if (t != null) {
                alarm(t);
            }
        }
        if (!gathering() && state != State.ALARM && state != State.STAMPEDE && stormDue() && now % 20 == phase) {
            gather();
        }
        switch (state) {
            case GRAZE -> graze(now);
            case TRAVEL, STAMPEDE, FOLLOW -> travel();
            case ALARM -> {
                if (stateTicks >= ticks("alarm_ticks", 22)) {
                    stampede();
                }
            }
            case GATHER, STORM -> weather(now);
        }
    }

    /** Too few to lock on its own, it joins a herd of its kind near (wild to wild, tame to tame). */
    private void joinUp() {
        if (grown().size() >= ticks("lock_min", 3) || gathering() && !mounds.isEmpty()) {
            return;
        }
        double r = num("merge_radius", 48);
        ShalebuckHerd best = null;
        for (ShalebuckHerd h : all(level)) {
            if (h == this || h.members.isEmpty() || h.tame != tame || h.middle().distanceTo(middle()) > r
                    || h.state == State.STAMPEDE || h.state == State.STORM || h.members.size() < members.size()
                    || h.members.size() == members.size() && h.id.compareTo(id) < 0) {
                continue;
            }
            if (best == null || h.middle().distanceToSqr(middle()) < best.middle().distanceToSqr(middle())) {
                best = h;
            }
        }
        if (best == null) {
            return;
        }
        for (Shalebuck s : List.copyOf(members.values())) {
            s.release();
            s.join(best.id);
            s.remember(0, tame, best.home);
        }
        members.clear();
        HERDS.get(level).remove(id, this);
        if (best.gathering()) {
            best.gather(); // room is made for them
        }
    }

    // ---------------------------------------------------------------- grazing

    private void graze(long now) {
        if (grazeFor == 0) { // just met: it grazes first
            become(State.GRAZE);
        }
        if (spots.isEmpty() || now % 300 == 0) {
            shareOut();
        }
        Player lure = lure();
        if (lure != null) {
            following = lure;
            depart(lure.position());
            state = State.FOLLOW;
            return;
        }
        if (!route.isEmpty()) {
            depart(route.poll());
            sent = true;
            return;
        }
        if (stateTicks < grazeFor || spread() > num("graze_radius", 5.5) * 2.5) {
            return;
        }
        double turn = Math.toRadians(num("turn_degrees", 50));
        for (int k = 0; k < 6; k++) {
            double a = heading + (level.random.nextDouble() * 2 - 1) * turn * (1 + k * 0.6);
            double d = num("roam_min", 24) + level.random.nextDouble() * (num("roam_max", 56) - num("roam_min", 24));
            Vec3 c = middle();
            if (tame) {
                c = home == null ? c : Vec3.atBottomCenterOf(home);
                a = level.random.nextDouble() * Math.PI * 2;
                d = level.random.nextDouble() * num("tame_radius", 12);
            }
            Vec3 to = ground(c.add(Math.cos(a) * d, 0, Math.sin(a) * d));
            Shalebuck l = leader();
            if (to == null || l == null) {
                continue;
            }
            var path = l.getNavigation().createPath(BlockPos.containing(to), 2);
            if (path != null && (path.canReach() || path.getDistToTarget() < d * 0.5)) {
                heading = a;
                depart(to);
                return;
            }
        }
        heading += Math.PI * (0.5 + level.random.nextDouble()); // hemmed in this way: another, next time
        grazeFor += 100;
    }

    /** Where to stand on the ground at a place near the herd's height, or null (water, a cliff, not loaded). */
    @Nullable
    private Vec3 ground(Vec3 at) {
        BlockPos p = BlockPos.containing(at);
        if (!level.isLoaded(p)) {
            return null;
        }
        BlockPos top = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, p);
        if (Math.abs(top.getY() - at.y) > 14 || !level.getFluidState(top.below()).isEmpty()) {
            return null;
        }
        return Vec3.atBottomCenterOf(top);
    }

    /** Each its own patch: the young in the middle, two lookouts on opposite edges, the rest between. */
    private void shareOut() {
        spots.clear();
        lookouts.clear();
        double r = num("graze_radius", 5.5);
        List<Shalebuck> g = grown();
        double turn = level.random.nextDouble() * Math.PI * 2;
        int n = g.size();
        int watch = n >= 4 ? 2 : n >= 2 ? 1 : 0;
        int turnOf = (int) (level.getGameTime() / 600);
        for (int k = 0; k < n; k++) {
            Shalebuck s = g.get((k + turnOf) % n);
            boolean out = k < watch;
            // spread evenly over the disc by the golden angle, which never lines two up behind one another
            double a = out ? turn + Math.PI * k : turn + 2.39996 * (k - watch) + 1;
            double d = out ? r * 1.15 : r * Math.sqrt((k - watch + 1.2) / Math.max(1.0, n - watch + 0.6));
            if (out) {
                lookouts.add(s.getUUID());
            }
            spots.put(s.getUUID(), middle.add(Math.cos(a) * d, 0, Math.sin(a) * d));
        }
        for (Shalebuck s : young()) {
            double a = level.random.nextDouble() * Math.PI * 2;
            spots.put(s.getUUID(), middle.add(Math.cos(a) * r * 0.3, 0, Math.sin(a) * r * 0.3));
        }
    }

    // ---------------------------------------------------------------- moving together

    private void depart(Vec3 to) {
        become(State.TRAVEL);
        sent = false;
        leftBehind.clear();
        waited = 0;
        arriving = 0;
        goal = to;
        stuck = 0;
        Vec3 c = middle();
        Vec3 dir = flat(to.subtract(c));
        // whoever is furthest that way already leads
        Shalebuck best = null;
        for (Shalebuck s : grown()) {
            if (best == null || s.position().dot(dir) > best.position().dot(dir)) {
                best = s;
            }
        }
        if (best != null) {
            leader = best.getUUID();
        }
        lineUp(dir);
    }

    private static Vec3 flat(Vec3 v) {
        Vec3 f = v.multiply(1, 0, 1);
        return f.lengthSqr() < 1e-6 ? new Vec3(1, 0, 0) : f.normalize();
    }

    /** A fresh trail from behind the herd to its leader, and everyone's place along it. */
    private void lineUp(Vec3 dir) {
        trail.clear();
        along.clear();
        rank.clear();
        progress.clear();
        Shalebuck l = leader();
        if (l == null) {
            return;
        }
        double back = 0;
        List<Shalebuck> rest = new ArrayList<>();
        for (Shalebuck s : grown()) {
            if (s != l) {
                rest.add(s);
            }
            back = Math.max(back, l.position().subtract(s.position()).dot(dir));
        }
        for (double d = back + 4; d > 0; d -= 1) {
            step(l.position().subtract(dir.scale(d)));
        }
        step(l.position());
        rest.sort(Comparator.comparingDouble(s -> -s.position().dot(dir)));
        // the young go in the middle of the column
        rest.addAll((rest.size() + 1) / 2, young());
        for (int k = 0; k < rest.size(); k++) {
            rank.put(rest.get(k).getUUID(), k);
        }
        // in each row, whoever is furthest left walks on the left
        int w = Math.max(1, ticks("file_width", 3));
        Vec3 right = new Vec3(-dir.z, 0, dir.x);
        for (int row = 0; row * w < rest.size(); row++) {
            List<Shalebuck> file = new ArrayList<>(rest.subList(row * w, Math.min(rest.size(), row * w + w)));
            file.sort(Comparator.comparingDouble(s -> s.position().dot(right)));
            for (int i = 0; i < file.size(); i++) {
                rank.put(file.get(i).getUUID(), row * w + i);
            }
        }
    }

    private void step(Vec3 at) {
        double s = trail.isEmpty() ? 0 : along.get(along.size() - 1) + trail.get(trail.size() - 1).distanceTo(at);
        trail.add(at);
        along.add(s);
        if (trail.size() > 256) {
            trail.subList(0, 64).clear();
            along.subList(0, 64).clear();
        }
    }

    private void travel() {
        Shalebuck l = leader();
        if (l == null || goal == null) {
            become(State.GRAZE);
            return;
        }
        if (trail.isEmpty() || trail.get(trail.size() - 1).distanceToSqr(l.position()) > 0.36) {
            step(l.position());
        }
        if (stateTicks % 10 == 0) {
            reorder();
        }
        if (state == State.STAMPEDE) {
            boolean safe = threat == null || !threat.isAlive() || threat.distanceToSqr(middle()) > sq(num("safe_distance", 34));
            if (stateTicks > ticks("stampede_ticks", 160) || safe && stateTicks > 40) {
                calmDown = 40;
                threat = null;
                become(State.GRAZE);
                return;
            }
            if (l.position().subtract(goal).horizontalDistance() < 3 || stuck > 20) {
                bolt(l);
            }
            return;
        }
        if (state == State.FOLLOW) {
            following = lure();
            if (following == null) {
                home = BlockPos.containing(middle());
                remember();
                become(State.GRAZE);
                return;
            }
            goal = following.position();
            return;
        }
        if (l.position().subtract(goal).horizontalDistance() < 2.5 || stuck > 60) {
            if (!route.isEmpty()) {
                goal = route.poll();
                sent = true;
                stuck = 0;
            } else if (closedUp(l) || ++arriving > ticks("arrive_ticks", 200)) {
                become(State.GRAZE);
                middle = l.position(); // round the leader: the middle of a herd half through a gap is in the wall
            }
        }
    }

    /**
     * Whoever is clearly further along has the place further forward: otherwise one held up behind the rest would keep
     * a place in front of them while they stand in theirs, in its way, and the leader waits for it.
     */
    private void reorder() {
        List<UUID> file = new ArrayList<>(rank.keySet());
        file.removeIf(id -> !members.containsKey(id));
        file.sort(Comparator.comparingInt(rank::get));
        double slack = num("reorder_slack", 2.5);
        for (int i = 0; i < file.size(); i++) {
            for (int j = i + 1; j < file.size(); j++) {
                Double front = progress.get(file.get(i));
                Double back = progress.get(file.get(j));
                if (front != null && back != null && front < back - slack) {
                    Collections.swap(file, i, j);
                }
            }
        }
        for (int k = 0; k < file.size(); k++) {
            rank.put(file.get(k), k);
        }
    }

    /** Where each has got to along the trail, for tests and debugging. */
    public String report() {
        StringBuilder b = new StringBuilder(String.format("%s trail %.1f-%.1f", state, along.isEmpty() ? 0 : along.get(0),
                along.isEmpty() ? 0 : along.get(along.size() - 1)));
        for (Shalebuck s : members.values()) {
            b.append(String.format(" [%s%s at %.1f,%.1f place %s progress %.1f nav %s]", s == leader() ? "leader " : "",
                    s.isBaby() ? "young" : "grown", s.getX(), s.getZ(), rank.get(s.getUUID()),
                    progress.getOrDefault(s.getUUID(), -1.0), s.getNavigation().isDone() ? "done" : "going"));
        }
        return b.toString();
    }

    /** Whether all but those left behind have come up to the leader. */
    private boolean closedUp(Shalebuck l) {
        double end = along.isEmpty() ? 0 : along.get(along.size() - 1);
        double near = row(Math.max(0, rank.size() - 1)) * num("row_spacing", 2.0) + 1.5;
        for (Shalebuck s : members.values()) {
            if (s != l && !leftBehind.contains(s.getUUID()) && end - progress.getOrDefault(s.getUUID(), end) > near) {
                return false;
            }
        }
        return true;
    }

    /** One too far behind its place to go on without, or null. */
    @Nullable
    private Shalebuck straggler(Shalebuck l, double slack) {
        double end = along.isEmpty() ? 0 : along.get(along.size() - 1);
        for (Shalebuck s : members.values()) {
            Integer k = rank.get(s.getUUID());
            if (s == l || k == null) {
                continue;
            }
            // in a narrow place they are strung out one by one: that isn't falling behind
            double place = Math.max(row(k) * num("row_spacing", 2.0), (k + 1) * num("file_gap", 1.8));
            double behind = end - progress.getOrDefault(s.getUUID(), end) - place;
            if (behind > slack || s.distanceToSqr(l) > sq(num("wait_spread", 20))) {
                if (!leftBehind.contains(s.getUUID())) {
                    return s;
                }
            } else {
                leftBehind.remove(s.getUUID());
            }
        }
        return null;
    }

    private int row(int k) {
        return 1 + k / Math.max(1, ticks("file_width", 3));
    }

    // ---------------------------------------------------------------- what each does

    /** Tells one member what to do this tick. */
    void guide(Shalebuck s) {
        switch (state) {
            case GRAZE -> guideGrazing(s);
            case ALARM -> {
                s.halt();
                s.stand("alert");
                if (threat != null) {
                    s.getLookControl().setLookAt(threat, 30, 30);
                }
            }
            case TRAVEL, FOLLOW, STAMPEDE -> guideMoving(s);
            case GATHER, STORM -> guideStorm(s);
        }
    }

    private void guideGrazing(Shalebuck s) {
        s.release();
        Vec3 spot = spots.get(s.getUUID());
        if (spot == null) {
            return;
        }
        double off = s.position().subtract(spot).horizontalDistance();
        int t = s.tickCount + s.getId();
        if (off > 1.6) {
            s.stand(null);
            // there or as near as it gets
            if (t % 10 == 0 && (off > 4 || s.getNavigation().isDone())) {
                Vec3 to = new Vec3(spot.x, s.getY(), spot.z);
                s.walk(to, off > 10 ? 1.1 : num("roam_speed", 0.75) * 0.8);
            } else if (s.getNavigation().isDone() && off > 1.6 && s.clearWay(new Vec3(spot.x, s.getY(), spot.z))) {
                s.walk(new Vec3(spot.x, s.getY(), spot.z), num("roam_speed", 0.75) * 0.8);
            }
            return;
        }
        s.halt();
        if (lookouts.contains(s.getUUID())) {
            s.stand("alert");
            if (t % 90 == 0) { // looking about, outward mostly
                Vec3 out = flat(s.position().subtract(middle)).yRot((float) (s.getRandom().nextGaussian() * 0.7));
                s.getLookControl().setLookAt(s.getX() + out.x * 8, s.getEyeY(), s.getZ() + out.z * 8, 10, 10);
            }
            return;
        }
        s.stand(null);
        if (s.rig().action() == null && s.getRandom().nextInt(90) == 0) {
            crop(s);
        } else if (s.getRandom().nextInt(400) == 0) {
            // a step on to the next mouthful
            spots.put(s.getUUID(), spot.add(s.getRandom().nextGaussian() * 1.2, 0, s.getRandom().nextGaussian() * 1.2));
        }
    }

    /** Head down to feed; a rockbud in reach is cropped now and then (a trail sign). */
    private void crop(Shalebuck s) {
        s.rig().playAction("graze", s.getYRot());
        RigBits.sound(s, Fauna.SHALEBUCK_GRAZE.get(), 0.5f, s.isBaby() ? 1.4f : 1f);
        if (s.getRandom().nextDouble() < num("crop_chance", 0.25) && level.getGameRules().getBoolean(GameRules.RULE_MOBGRIEFING)) {
            BlockPos feet = s.blockPosition();
            for (BlockPos p : BlockPos.betweenClosed(feet.offset(-2, -1, -2), feet.offset(2, 1, 2))) {
                if (new net.minecraft.world.item.ItemStack(level.getBlockState(p).getBlock())
                        .is(Fauna.SHALEBUCK_FOOD)) {
                    s.getLookControl().setLookAt(Vec3.atCenterOf(p));
                    s.heal(2);
                    if (s.getRandom().nextDouble() < num("crop_eats", 0.2)) {
                        level.destroyBlock(p.immutable(), false, s);
                    }
                    return;
                }
            }
        }
    }

    private void guideMoving(Shalebuck s) {
        s.release();
        boolean run = state == State.STAMPEDE;
        s.stand(run ? "run" : null);
        Shalebuck l = leader();
        if (l == null || goal == null) {
            return;
        }
        double base = run ? num("stampede_speed", 1.75)
                : state == State.FOLLOW ? num("follow_speed", 1.0) : num("roam_speed", 0.75);
        if (s == l) {
            lead(s, base, run);
            return;
        }
        Integer k = rank.get(s.getUUID());
        if (k == null || trail.size() < 2) {
            if (k == null) {
                rank.put(s.getUUID(), rank.size()); // joined on the way
            }
            return;
        }
        double end = along.get(along.size() - 1);
        double mine = nearestAlong(s);
        progress.put(s.getUUID(), mine);
        double behind = end - row(k) * num("row_spacing", 2.0) - mine;
        if (behind < -0.4 && !run) {
            s.halt(); // ahead of its place: let the others come up
            return;
        }
        double catchUp = num("catch_speed", 1.35);
        double speed = base * Mth.clamp(1 + behind * 0.12, 0.6, catchUp);
        // far enough on to be somewhere else: where the leader sidestepped, 2.2 along can be back where it stands
        Vec3 here = pointAt(mine);
        double aim = Math.min(end, mine + 2.2);
        while (aim < end && pointAt(aim).subtract(here).horizontalDistanceSqr() < 1.0) {
            aim = Math.min(end, aim + 0.5);
        }
        int w = Math.max(1, ticks("file_width", 3));
        double side = (k % w - (w - 1) / 2.0) * num("file_spacing", 1.9);
        Vec3 at = pointAt(aim);
        Vec3 dir = flat(pointAt(Math.min(end, aim + 0.8)).subtract(pointAt(Math.max(along.get(0), aim - 1.2))));
        Vec3 right = new Vec3(-dir.z, 0, dir.x);
        // abreast where there is room; where there isn't, in toward the leader's own footsteps
        for (double share : new double[] {1, 0.6, 0.3, 0}) {
            Vec3 to = at.add(right.scale(side * share));
            // and not along the very edge of a drop or a wall, where a shoulder from a neighbour sends it over
            boolean room = share == 0 || s.clearWay(to)
                    && s.clearWay(to.add(right.scale(Math.signum(side) * num("edge_room", 1.0))));
            if (room) {
                if (share < 0.6 && !run && side != 0 && crowded(s, mine)) {
                    s.halt(); // one after another through a narrow place
                    return;
                }
                if (share == 0 && !s.clearWay(at)) {
                    // a corner in the way: a footprint of the leader's a little nearer, or aside to where it is open
                    for (double on : new double[] {1.6, 1.0}) {
                        Vec3 print = pointAt(Math.min(end, mine + on));
                        Vec3 by = s.clearWay(print) ? print : s.sidestep(print);
                        if (by != null) {
                            s.walk(by, speed);
                            return;
                        }
                    }
                }
                if (share == 0 && s.position().subtract(at).horizontalDistance() > 7) {
                    to = pointAt(Math.max(along.get(0), mine)); // cut off: back to the trail first
                }
                s.walk(to, speed);
                return;
            }
        }
    }

    /** Which of two has the place further forward while the herd is on its way, or null when it isn't. */
    @Nullable
    Shalebuck inFront(Shalebuck a, Shalebuck b) {
        if (state != State.TRAVEL && state != State.FOLLOW) {
            return null;
        }
        Shalebuck l = leader();
        if (a == l || b == l) {
            return l;
        }
        return rank.getOrDefault(a.getUUID(), 99) < rank.getOrDefault(b.getUUID(), 99) ? a : b;
    }

    /** Whether another goes just ahead of it along the trail (which then has the place in front too). */
    private boolean crowded(Shalebuck s, double mine) {
        double gap = num("file_gap", 1.8);
        for (Shalebuck o : members.values()) {
            Double theirs = progress.get(o.getUUID());
            if (o != s && theirs != null && theirs - mine < gap && o.distanceToSqr(s) < sq(gap + 0.6)
                    && (theirs > mine + 0.05 || theirs > mine - 0.05 && rank.getOrDefault(o.getUUID(), 0)
                            < rank.getOrDefault(s.getUUID(), 0))) {
                Integer mineNow = rank.get(s.getUUID());
                Integer theirsNow = rank.get(o.getUUID());
                if (mineNow != null && theirsNow != null && mineNow < theirsNow) {
                    rank.put(s.getUUID(), theirsNow); // it got ahead: they swap places, or each would wait for the other
                    rank.put(o.getUUID(), mineNow);
                }
                return true;
            }
        }
        return false;
    }

    private void lead(Shalebuck l, double base, boolean run) {
        if (goal == null) {
            return;
        }
        Shalebuck late = run ? null : straggler(l, num("straggle", 6));
        if (late != null && state != State.FOLLOW || state == State.FOLLOW
                && l.position().subtract(goal).horizontalDistance() < num("follow_stop", 3.0)) {
            l.halt();
            l.getLookControl().setLookAt(late != null ? late : following != null ? following : l);
            if (late != null && ++waited > ticks("wait_ticks", 300)) {
                leftBehind.add(late.getUUID());
                waited = 0;
            }
            return;
        }
        waited = 0;
        var nav = l.getNavigation();
        if (nav.isDone() || (l.tickCount + l.getId()) % 20 == 0) {
            nav.moveTo(goal.x, goal.y, goal.z, base);
        }
        nav.setSpeedModifier(base);
        if (l.getDeltaMovement().horizontalDistance() < 0.01) {
            stuck++;
        } else if (stuck > 0) {
            stuck--;
        }
    }

    private double nearestAlong(Shalebuck s) {
        double was = progress.getOrDefault(s.getUUID(), -1.0);
        double best = Double.MAX_VALUE;
        double at = along.get(0);
        for (int i = 0; i < trail.size(); i++) {
            double a = along.get(i);
            if (was >= 0 && (a < was - 3 || a > was + 6)) {
                continue; // where the trail doubles back, the stretch it is on
            }
            double d = trail.get(i).distanceToSqr(s.position());
            if (d < best) {
                best = d;
                at = a;
            }
        }
        return best == Double.MAX_VALUE ? Math.max(along.get(0), was) : at;
    }

    private Vec3 pointAt(double s) {
        int n = trail.size();
        for (int i = 1; i < n; i++) {
            if (along.get(i) >= s) {
                double span = along.get(i) - along.get(i - 1);
                double f = span < 1e-6 ? 0 : Mth.clamp((s - along.get(i - 1)) / span, 0, 1);
                return trail.get(i - 1).lerp(trail.get(i), f);
            }
        }
        return trail.get(n - 1);
    }

    private static double sq(double v) {
        return v * v;
    }

    // ---------------------------------------------------------------- fright

    /** Someone holding food a tame herd will follow, the nearest, or null. */
    @Nullable
    private Player lure() {
        if (!tame) {
            return null;
        }
        Vec3 c = middle();
        Player best = null;
        for (Player p : level.players()) {
            double d = p.position().distanceTo(c);
            if (p.isAlive() && !p.isSpectator() && d < num("follow_radius", 14)
                    && (p.getMainHandItem().is(Fauna.SHALEBUCK_FOOD) || p.getOffhandItem().is(Fauna.SHALEBUCK_FOOD))
                    && (best == null || d < best.position().distanceTo(c))) {
                best = p;
            }
        }
        return best;
    }

    /** How near a wild herd lets a player come in clear weather: less far off for each storm sat out together. */
    public double fearRadius() {
        return Math.max(4, num("fear_radius", 18) - storms * num("fear_tame_step", 3.5));
    }

    /** What it should run from now: a hunter near, or (wild) any player it notices, crouching or not. */
    @Nullable
    private LivingEntity senseThreat() {
        double hunt = num("predator_radius", 14);
        double fear = fearRadius();
        for (Shalebuck s : members.values()) {
            if ((s.tickCount + s.getId()) % 2 == 0 && members.size() > 4) {
                continue; // half of them look at a time
            }
            for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, s.getBoundingBox().inflate(hunt),
                    e -> e.isAlive() && e.getType().is(Fauna.SHALEBUCK_FEARS)
                            && !(e instanceof TamableAnimal t && t.isTame()))) {
                if (s.hasLineOfSight(e)) {
                    return e;
                }
            }
            if (tame || grace > 0) {
                continue;
            }
            for (Player p : level.players()) {
                double d = p.distanceTo(s);
                if (d < fear && EntitySelector.NO_CREATIVE_OR_SPECTATOR.test(p) && p.isAlive()
                        && (d < num("fear_blind_radius", 7) || s.hasLineOfSight(p))) {
                    return p;
                }
            }
        }
        return null;
    }

    /** The warning goes round: shells click, every head comes up; a moment later they run. */
    private void alarm(LivingEntity at) {
        threat = at;
        become(State.ALARM);
        cry();
        if (calmDown > 0) {
            stateTicks = ticks("alarm_ticks", 22); // still on edge from the last time
        }
        NeoForge.EVENT_BUS.post(new ShalebuckAlarmEvent(level, id, at, middle()));
    }

    private void cry() {
        int n = 0;
        for (Shalebuck s : members.values()) {
            if (!s.isBaby() && n++ < 3) {
                if (!s.locked()) {
                    s.rig().playAction("click", s.getYRot());
                }
                RigBits.sound(s, Fauna.SHALEBUCK_CLICK.get(), 1.4f, 1f);
            }
        }
    }

    /** Off, all of them, away from it, dodging one way then the other. */
    private void stampede() {
        become(State.STAMPEDE);
        Vec3 c = middle();
        Vec3 from = threat != null ? threat.position() : c.add(1, 0, 0);
        Vec3 away = flat(c.subtract(from));
        Shalebuck best = null;
        for (Shalebuck s : grown()) {
            if (best == null || s.position().dot(away) > best.position().dot(away)) {
                best = s;
            }
        }
        if (best != null) {
            leader = best.getUUID();
        }
        lineUp(away);
        Shalebuck l = leader();
        if (l != null) {
            bolt(l);
        }
    }

    private void bolt(Shalebuck l) {
        stuck = 0;
        Vec3 from = threat != null ? threat.position() : l.position().add(1, 0, 0);
        Vec3 away = flat(l.position().subtract(from));
        double leg = num("stampede_leg", 14);
        zigzag = zigzag > 0 ? -1 : 1;
        Vec3 fallback = l.position().add(away.scale(leg));
        // the dodge first; blocked that way, wider and wider either side
        for (double deg : new double[] {1, -1, 0, 2, -2, 3}) {
            double a = Math.toRadians(num("zigzag_degrees", 32)) * deg * zigzag;
            Vec3 to = ground(l.position().add(away.yRot((float) a).scale(leg)));
            if (to != null) {
                var path = l.getNavigation().createPath(BlockPos.containing(to), 1);
                if (path != null && path.canReach()) {
                    goal = to;
                    return;
                }
            }
        }
        goal = fallback;
    }

    /** One of them was struck by a living thing: the mound breaks, trust is lost, and they run. */
    void struck(LivingEntity by) {
        if (by instanceof Player p && !tame && !p.isCreative()) {
            storms = 0;
            remember();
        }
        threat = by;
        riders.clear();
        if (state != State.STAMPEDE) {
            cry();
            NeoForge.EVENT_BUS.post(new ShalebuckAlarmEvent(level, id, by, middle()));
            grace = 0;
            stampede();
        }
    }

    // ---------------------------------------------------------------- storms

    private void senseStorm() {
        Vec3 c = middle();
        untilStorm = stormSet != null ? stormSet : StormSense.untilStorm(level, c.x, c.z);
        storming = stormSet != null ? stormSet <= 0 : StormSense.storming(level, c.x, c.z);
    }

    private boolean stormDue() {
        return untilStorm <= num("storm_lead_ticks", 1800);
    }

    /** How hard a storm blows where a member stands, 0 to 1. */
    double stormOver(Shalebuck s) {
        if (stormSet != null) {
            return stormSet <= 0 ? 1 : 0;
        }
        StormWalls.Passage p = Highstorms.at(level, s.getX(), s.getZ());
        return p == null ? 0 : p.intensity();
    }

    /** Chooses where its mounds will stand and who goes where in them. */
    private void gather() {
        if (!gathering()) {
            become(State.GATHER);
            wariness = 0;
            seenStorm = false;
            noMound = 0;
        }
        shelters.clear();
        for (Shalebuck s : members.values()) {
            s.release();
        }
        mounds.clear();
        List<Shalebuck> g = grown();
        int least = ticks("lock_min", 3);
        int most = Math.max(least, ticks("mound_max", 12));
        int count = Math.max(1, Mth.ceil(g.size() / (double) most));
        for (int i = 0; i < count && g.size() >= least; i++) {
            int n = g.size() / count + (i < g.size() % count ? 1 : 0);
            Mound m = place(n);
            if (m == null) {
                break;
            }
            mounds.add(m);
            assign(m, g, n);
            g = new ArrayList<>(g.stream().filter(s -> !m.places.containsKey(s.getUUID())).toList());
            if (g.isEmpty()) {
                break;
            }
        }
    }

    /** Ground level enough for a mound of {@code n} and its calm, the nearest to the herd; null if none is. */
    @Nullable
    private Mound place(int n) {
        List<ShalebuckMound.Place> shape = ShalebuckMound.places(n, this::num);
        Vec3 c = middle();
        Shalebuck body = leader();
        if (body == null) {
            return null;
        }
        Mound best = null;
        double least = Double.MAX_VALUE;
        double reach = num("anchor_radius", 12) * (1 + noMound * 0.5);
        int samples = ticks("anchor_samples", 40);
        for (int k = 0; k < samples; k++) {
            double r = reach * Math.sqrt(k / (double) samples);
            double a = 2.39996 * k;
            Vec3 at = c.add(Math.cos(a) * r + 1.5, 0, Math.sin(a) * r);
            double y = floor(body, at.x, c.y, at.z);
            if (Double.isNaN(y)) {
                continue;
            }
            Vec3 anchor = new Vec3(at.x, y, at.z);
            Mound m = new Mound(anchor, shape);
            double uneven = 0;
            boolean fits = true;
            for (ShalebuckMound.Place p : shape) {
                double g = floor(body, anchor.x + p.x(), y, anchor.z + p.z());
                if (Double.isNaN(g) || Math.abs(g - y) > 1.05) {
                    fits = false;
                    break;
                }
                uneven += Math.abs(g - y);
                m.spots.add(new Vec3(anchor.x + p.x(), g, anchor.z + p.z()));
            }
            if (!fits) {
                continue;
            }
            // room for the young behind
            AABB calm = ShalebuckMound.zone(anchor, n, this::num);
            Vec3 mid = calm.getCenter();
            if (Double.isNaN(floor(body, mid.x, y, mid.z))) {
                continue;
            }
            for (Mound other : mounds) {
                if (other.anchor.distanceTo(anchor) < 14) {
                    fits = false;
                }
            }
            double score = uneven * 3 + r * 0.3;
            if (fits && score < least) {
                least = score;
                best = m;
            }
        }
        return best;
    }

    private static double floor(Shalebuck body, double x, double y, double z) {
        for (double dy : new double[] {0, 1.5, -1.5, 3, -3}) {
            double g = Shalebuck.footing(body.level(), body, x, y + dy, z);
            if (!Double.isNaN(g)) {
                return g;
            }
        }
        return Double.NaN;
    }

    /** The nearest free of the grown ones to each place, the front row first. */
    private void assign(Mound m, List<Shalebuck> from, int n) {
        List<Shalebuck> free = new ArrayList<>(from);
        for (int i = 0; i < n; i++) {
            Vec3 spot = m.spots.get(i);
            Shalebuck s = free.stream().min(Comparator.comparingDouble(o -> o.distanceToSqr(spot))).orElse(null);
            if (s == null) {
                return;
            }
            free.remove(s);
            m.places.put(s.getUUID(), i);
        }
    }

    private void breakMounds() {
        mounds.clear();
        shelters.clear();
        for (Shalebuck s : members.values()) {
            s.release();
        }
    }

    /** Which mounds hold now: enough locked, and the calm as wide as their number makes it. */
    private void holdMounds() {
        int least = ticks("lock_min", 3);
        for (Mound m : mounds) {
            boolean holds = m.locked.size() >= least;
            m.zone = holds ? ShalebuckMound.zone(m.anchor, m.locked.size(), this::num) : null;
            // the calm starts behind the rows as they stand, whoever has not come up yet
            if (holds) {
                double back = ShalebuckMound.back(m.shape.size(), this::num) - ShalebuckMound.back(m.locked.size(), this::num);
                m.zone = m.zone.move(-back, 0, 0);
            }
            for (UUID u : m.locked) {
                Shalebuck s = members.get(u);
                if (s != null) {
                    s.setHem(holds);
                }
            }
        }
    }

    private void weather(long now) {
        if (mounds.isEmpty() && !storming && now % 40 == 0 && grown().size() >= ticks("lock_min", 3) && noMound < 6) {
            noMound++;
            gather(); // no room found: look wider
        }
        // one lost: those left close up, unless the storm is on them
        if (!storming && now % 40 == 0) {
            for (Mound m : mounds) {
                if (m.places.size() < m.shape.size() && m.places.size() >= ticks("lock_min", 3)
                        || grown().stream().anyMatch(s -> mounds.stream().noneMatch(o -> o.places.containsKey(s.getUUID())))
                                && m.shape.size() < ticks("mound_max", 12)) {
                    gather();
                    break;
                }
            }
        }
        holdMounds();
        if (storming && !seenStorm) { // the wall
            seenStorm = true;
            state = State.STORM;
            stateTicks = 0;
            riders.clear();
            for (Player p : level.players()) {
                if (!p.isSpectator() && sheltered(p)) {
                    riders.add(p.getUUID());
                }
            }
        }
        if (seenStorm && !storming) {
            weathered();
            return;
        }
        if (!seenStorm && untilStorm > num("storm_lead_ticks", 1800) * 1.2) {
            become(State.GRAZE); // it passed them by
            return;
        }
        if (!tame && warily()) {
            storms = 0;
            remember();
            cry();
            stampede();
        }
    }

    /** The storm is past: up, shake off, and count it with whoever sat it out with them. */
    private void weathered() {
        List<Player> with = new ArrayList<>();
        for (Player p : level.players()) {
            if (riders.contains(p.getUUID()) && p.isAlive() && sheltered(p)) {
                with.add(p);
            }
        }
        riders.clear();
        grace = ticks("grace_ticks", 120);
        if (!with.isEmpty() && !tame) {
            storms++;
            int need = ticks("storms_to_tame", 3);
            if (storms >= need) {
                setTame(true);
            }
            for (Player p : with) {
                p.displayClientMessage(tame ? Component.translatable("message." + StormlightArchive.MOD_ID + ".shalebuck.tame")
                        : Component.translatable("message." + StormlightArchive.MOD_ID + ".shalebuck.storm", storms, need), true);
            }
        }
        remember();
        become(State.GRAZE);
        for (Shalebuck s : members.values()) {
            s.rig().playAction("shake", s.getYRot());
        }
    }

    /**
     * A wild herd readying for a storm bears a player who comes from behind, crouched, empty-handed and on foot, and
     * keeps their hands off its young. Each mistake adds to its wariness; it clicks once at the half, and at the full
     * the mound breaks. Whether it does now.
     */
    private boolean warily() {
        double add = 0;
        boolean soothed = false;
        double near = num("crouch_radius", 12);
        for (Player p : level.players()) {
            if (!p.isAlive() || !EntitySelector.NO_CREATIVE_OR_SPECTATOR.test(p)) {
                continue;
            }
            Shalebuck close = null;
            for (Shalebuck s : members.values()) {
                if (close == null || s.distanceToSqr(p) < close.distanceToSqr(p)) {
                    close = s;
                }
            }
            if (close == null || close.distanceTo(p) > near) {
                continue;
            }
            if (p.isPassenger()) {
                add += num("wary_mount", 0.03);
            } else if (p.isSprinting()) {
                add += num("wary_running", 0.03);
            } else if (!p.isCrouching()) {
                add += num("wary_standing", 0.012);
            }
            if (!level.getEntitiesOfClass(TamableAnimal.class, p.getBoundingBox().inflate(near),
                    t -> t.isTame() && t.getType().is(Fauna.SHALEBUCK_FEARS)).isEmpty()) {
                add += num("wary_mount", 0.03); // a hunting beast of theirs along
            }
            boolean ahead = !mounds.isEmpty() && mounds.stream().allMatch(m -> p.getX() > m.anchor.x + 0.8);
            if (ahead) {
                add += num("wary_front", 0.015);
            }
            if (p.getMainHandItem().is(Fauna.SHALEBUCK_ALARMING) || p.getOffhandItem().is(Fauna.SHALEBUCK_ALARMING)) {
                add += num("wary_weapon", 0.015);
            }
            for (Shalebuck s : members.values()) {
                if (s.isBaby() && s.getBoundingBox().inflate(num("touch_radius", 0.35) - 0.3).intersects(p.getBoundingBox())) {
                    add += num("wary_touch", 0.02);
                    break;
                }
            }
            soothed |= p.getMainHandItem().is(Fauna.SHALEBUCK_FOOD) || p.getOffhandItem().is(Fauna.SHALEBUCK_FOOD);
        }
        if (add > 0) {
            wariness += add * (soothed ? num("wary_food", 0.5) : 1) * (lockedTogether() > 0 ? num("wary_locked", 0.35) : 1);
        } else {
            wariness = Math.max(0, wariness - num("calm_rate", 0.005) * (soothed ? 2 : 1));
        }
        if (wariness >= num("warn_at", 0.5) && warned == 0) {
            warned = ticks("warn_ticks", 60);
            cry();
        }
        if (wariness >= 1) {
            Player p = level.getNearestPlayer(middle().x, middle().y, middle().z, near * 2, false);
            threat = p;
            wariness = 0;
            return true;
        }
        return false;
    }

    private void guideStorm(Shalebuck s) {
        for (Mound m : mounds) {
            Integer k = m.places.get(s.getUUID());
            if (k == null) {
                continue;
            }
            Vec3 spot = m.spots.get(k);
            double off = s.position().subtract(spot).horizontalDistance();
            if (off > 1.4) {
                m.locked.remove(s.getUUID());
                s.release();
                s.walk(spot, num("gather_speed", 1.4));
                return;
            }
            boolean there = s.settle(spot, Shalebuck.EAST, num("settle_speed", 0.12));
            if (there && m.locked.add(s.getUUID())) {
                s.stand(m.shape.get(k).stance());
                RigBits.sound(s, Fauna.SHALEBUCK_LOCK.get(), 0.9f, 1f);
            } else if (!there && off > 0.5) {
                m.locked.remove(s.getUUID());
            }
            return;
        }
        if (s.isBaby()) {
            huddle(s);
            return;
        }
        shelter(s);
    }

    /** A young one runs in behind the back row, squeezes up to the others and lies flat, shivering in the gusts. */
    private void huddle(Shalebuck s) {
        Mound m = null;
        for (Mound o : mounds) {
            if (m == null || s.position().distanceToSqr(o.anchor) < s.position().distanceToSqr(m.anchor)) {
                m = o;
            }
        }
        if (m == null) {
            shelter(s);
            return;
        }
        List<Shalebuck> all = young();
        int i = Math.max(0, all.indexOf(s));
        // against the back row, side by side, a second line behind the first when they are many
        double x1 = m.anchor.x - ShalebuckMound.back(m.shape.size(), this::num);
        int abreast = Math.max(1, (int) (ShalebuckMound.width(m.shape.size(), this::num) / 1.0));
        int inLine = Math.min(abreast, all.size() - i / abreast * abreast);
        Vec3 spot = new Vec3(x1 - 0.55 - i / abreast * 1.05, m.anchor.y, m.anchor.z + (i % abreast - (inLine - 1) / 2.0) * 0.95);
        double off = s.position().subtract(spot).horizontalDistance();
        if (s.rig().seated()) {
            if (off > 0.8) {
                s.release();
            } else if ((s.tickCount + s.getId() * 7) % Math.max(20, ticks("gust_shuffle", 90)) == 0) {
                s.rig().playAction(s.getRandom().nextInt(3) == 0 ? "shuffle" : "shiver", Shalebuck.EAST);
            }
            return;
        }
        if (off > 1.4) {
            s.walk(spot, num("gather_speed", 1.4));
        } else if (s.settle(spot, Shalebuck.EAST, num("settle_speed", 0.12))) {
            s.rig().setSeated(true, Shalebuck.EAST);
        }
    }

    /** No one to lock with: whatever lee the land gives. */
    private void shelter(Shalebuck s) {
        BlockPos to = shelters.get(s.getUUID());
        if (to == null && (s.tickCount + s.getId()) % 40 == 0) {
            to = StormSense.shelter(s, 24, 30);
            if (to != null) {
                shelters.put(s.getUUID(), to);
            }
        }
        if (to != null && s.distanceToSqr(Vec3.atBottomCenterOf(to)) > 1.5) {
            if (s.getNavigation().isDone()) {
                s.getNavigation().moveTo(to.getX() + 0.5, to.getY(), to.getZ() + 0.5, num("gather_speed", 1.4));
            }
        }
    }
}
