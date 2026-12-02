package com.porcupinestudios.lotrport.npc.behaviour;

import com.porcupinestudios.lotrport.npc.LotrNpc;
import com.porcupinestudios.lotrport.npc.RiggedNpc;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Optional;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.DoubleTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.phys.Vec3;

/**
 * A king on his throne (the Great Goblin, Aaron 2026-12-02): he sits on his seat almost all the time; now and then
 * (one tick in {@code throne_rise_chance}) he gets up, walks part of the loop round his court ({@code
 * throne_walk_min}..{@code throne_walk_max} points, pausing {@code throne_pause_min}..{@code throne_pause_max} ticks at
 * each to look about), comes back, turns and sits down again. Something to fight gets him up and the usual fighting
 * goals take over; when it's gone he goes back to his seat. Where his seat and walk are is his {@link Home}, given by
 * {@code ThroneKings} when it seats him; without one he behaves as any NPC. Dying tells {@code ThroneKings}, which
 * seats a new king after its respawn time.
 */
public final class ThroneBehaviour implements CreatureBehaviour {
    /** The entity's persistent data key holding its {@link Home}. */
    public static final String TAG = "lotr_port:throne";
    /** Told when a king dies: {@code (level, home key)}. Set by {@code ThroneKings}. */
    public static java.util.function.BiConsumer<ServerLevel, String> onDeath = (level, key) -> { };

    /**
     * Where a king sits and walks.
     *
     * @param key which throne this is (the {@code throne_kings} file's id)
     * @param seat where he stands on his seat (block centre, a little back), at the seat's top
     * @param yaw which way he faces sitting
     * @param walk the loop round his court, in order, starting in front of his seat
     */
    public record Home(String key, Vec3 seat, float yaw, List<Vec3> walk) {
        CompoundTag save() {
            CompoundTag t = new CompoundTag();
            t.putString("key", key);
            t.put("seat", vec(seat));
            t.putFloat("yaw", yaw);
            ListTag w = new ListTag();
            walk.forEach(p -> w.add(vec(p)));
            t.put("walk", w);
            return t;
        }

        static Optional<Home> load(CompoundTag t) {
            if (!t.contains("seat")) {
                return Optional.empty();
            }
            List<Vec3> walk = new ArrayList<>();
            ListTag w = t.getList("walk", Tag.TAG_LIST);
            for (int i = 0; i < w.size(); i++) {
                walk.add(vec(w.getList(i)));
            }
            return Optional.of(new Home(t.getString("key"), vec(t.getList("seat", Tag.TAG_DOUBLE)), t.getFloat("yaw"),
                    List.copyOf(walk)));
        }

        private static ListTag vec(Vec3 v) {
            ListTag l = new ListTag();
            l.add(DoubleTag.valueOf(v.x));
            l.add(DoubleTag.valueOf(v.y));
            l.add(DoubleTag.valueOf(v.z));
            return l;
        }

        private static Vec3 vec(ListTag l) {
            return new Vec3(l.getDouble(0), l.getDouble(1), l.getDouble(2));
        }
    }

    public static Optional<Home> home(LotrNpc npc) {
        return Home.load(npc.getPersistentData().getCompound(TAG));
    }

    public static void setHome(LotrNpc npc, Home home) {
        npc.getPersistentData().put(TAG, home.save());
    }

    /** Whether it sits (or is sitting down); true for an NPC without a rig only by its state. */
    public static boolean seated(LotrNpc npc) {
        return npc instanceof RiggedNpc r ? r.seated() : npc.state(RiggedNpc.SEATED) > 0.5f;
    }

    /** 0 standing up to 1 sat down. */
    public static float sitProgress(LotrNpc npc) {
        return npc instanceof RiggedNpc r ? r.sitProgress(1) : seated(npc) ? 1 : 0;
    }

    /** State that has a seated king get up for a walk round his court at once (tests, commands). */
    public static final String WALK_NOW = "throne_walk_now";

    /** Has a seated king get up and walk round his court now, as he does now and then of himself. */
    public static void walkNow(LotrNpc npc) {
        npc.setState(WALK_NOW, 1f);
    }

    /** What he is doing about his throne now (for tests): the running goal's phase, or empty. */
    public static Optional<String> phase(LotrNpc npc) {
        return npc.goals().getAvailableGoals().stream().map(g -> g.getGoal())
                .filter(ThroneGoal.class::isInstance).map(g -> ((ThroneGoal) g).phase.name()).findFirst();
    }

    public static void setSeated(LotrNpc npc, boolean sit, float yaw) {
        if (npc instanceof RiggedNpc r) {
            r.setSeated(sit, yaw);
        } else {
            if (sit) {
                npc.setState(RiggedNpc.SEAT_YAW, yaw);
            }
            npc.setState(RiggedNpc.SEATED, sit ? 1f : 0f);
        }
    }

    @Override
    public void addGoals(LotrNpc npc) {
        npc.goals().addGoal(2, new ThroneGoal(npc));
    }

    @Override
    public void died(LotrNpc npc, DamageSource source) {
        if (npc.level() instanceof ServerLevel level) {
            home(npc).ifPresent(h -> onDeath.accept(level, h.key()));
        }
    }

    /** What the king is doing about his throne. */
    enum Phase { SEATED, RISING, WALKING, PAUSED, RETURNING, APPROACH, TURNING, SITTING }

    /** Sits, gets up now and then to walk round his court, and comes back to sit. */
    static final class ThroneGoal extends Goal {
        private final LotrNpc npc;
        private Phase phase = Phase.RETURNING;
        private final List<Vec3> route = new ArrayList<>();
        private int next;
        private int timer;
        private int stuck;

        ThroneGoal(LotrNpc npc) {
            this.npc = npc;
            setFlags(EnumSet.of(Flag.MOVE, Flag.JUMP));
        }

        private float data(String key, float fallback) {
            return CreatureBehaviour.data(npc, key, fallback);
        }

        private boolean free() {
            LivingEntity target = npc.getTarget();
            return npc.isAlive() && !npc.isPassenger() && (target == null || !target.isAlive());
        }

        @Override
        public boolean canUse() {
            return free() && home(npc).isPresent();
        }

        @Override
        public boolean canContinueToUse() {
            return canUse();
        }

        @Override
        public boolean requiresUpdateEveryTick() {
            return true;
        }

        @Override
        public void start() {
            Home h = home(npc).orElseThrow();
            if (seated(npc)) {
                phase = sitProgress(npc) >= 1 ? Phase.SEATED : Phase.SITTING;
                if (flat(npc.position(), h.seat()) > 0.75) { // seated somewhere else (moved while loaded): go home
                    setSeated(npc, false, h.yaw());
                    phase = Phase.RISING;
                    route.clear();
                }
            } else {
                phase = Phase.RETURNING;
            }
            stuck = 0;
        }

        @Override
        public void stop() {
            npc.getNavigation().stop();
            if (seated(npc)) { // something to fight: up off the throne
                setSeated(npc, false, npc.getYRot());
            }
            phase = Phase.RETURNING;
        }

        @Override
        public void tick() {
            Home h = home(npc).orElse(null);
            if (h == null) {
                return;
            }
            double speed = data("throne_walk_speed", 0.55f);
            switch (phase) {
                case SEATED -> {
                    boolean asked = npc.state(WALK_NOW) > 0.5f;
                    if (!seated(npc) || flat(npc.position(), h.seat()) > 0.75) { // stood up, or moved off his seat
                        setSeated(npc, false, h.yaw());
                        route.clear();
                        phase = Phase.RISING;
                    } else if (asked
                            || npc.getRandom().nextInt(Math.max(1, (int) data("throne_rise_chance", 4000))) == 0) {
                        npc.setState(WALK_NOW, 0f);
                        setSeated(npc, false, h.yaw());
                        plan(h);
                        phase = Phase.RISING;
                    }
                }
                case RISING -> {
                    if (sitProgress(npc) <= 0) {
                        next = 0;
                        stuck = 0;
                        phase = route.isEmpty() ? Phase.RETURNING : Phase.WALKING;
                    }
                }
                case WALKING -> {
                    Vec3 p = route.get(next);
                    if (flat(npc.position(), p) < 1.3) {
                        npc.getNavigation().stop();
                        timer = range("throne_pause_min", 40, "throne_pause_max", 160);
                        phase = Phase.PAUSED;
                    } else {
                        if (npc.getNavigation().isDone() || npc.tickCount % 40 == 0) {
                            npc.getNavigation().moveTo(p.x, p.y, p.z, speed);
                        }
                        if (++stuck > 400) { // can't get there (junk, a player in the way): on to the next
                            timer = 0;
                            phase = Phase.PAUSED;
                        }
                    }
                }
                case PAUSED -> {
                    if (timer % 50 == 10) { // looks about his court
                        double a = npc.getRandom().nextDouble() * Math.PI * 2;
                        npc.getLookControl().setLookAt(npc.getX() + Math.cos(a) * 8, npc.getEyeY() - 1,
                                npc.getZ() + Math.sin(a) * 8);
                    }
                    if (--timer <= 0) {
                        next++;
                        stuck = 0;
                        phase = next >= route.size() ? Phase.RETURNING : Phase.WALKING;
                    }
                }
                case RETURNING -> {
                    if (flat(npc.position(), h.seat()) < 1.2) {
                        npc.getNavigation().stop();
                        stuck = 0;
                        phase = Phase.APPROACH;
                    } else {
                        if (npc.getNavigation().isDone() || npc.tickCount % 40 == 0) {
                            npc.getNavigation().moveTo(h.seat().x, h.seat().y, h.seat().z, speed);
                        }
                        if (++stuck > 900) { // lost the way back (knocked off the deck, a bridge gone): home anyway
                            npc.moveTo(h.seat().x, h.seat().y, h.seat().z, npc.getYRot(), 0);
                            stuck = 0;
                            phase = Phase.TURNING;
                        }
                    }
                }
                case APPROACH -> {
                    // the last steps straight onto the spot, slowly
                    npc.getMoveControl().setWantedPosition(h.seat().x, h.seat().y, h.seat().z, speed * 0.5);
                    if (flat(npc.position(), h.seat()) < 0.12 || ++stuck > 120) {
                        npc.moveTo(h.seat().x, Math.max(npc.getY(), h.seat().y), h.seat().z, npc.getYRot(), 0);
                        npc.setDeltaMovement(Vec3.ZERO);
                        phase = Phase.TURNING;
                    }
                }
                case TURNING -> {
                    // turn round to face out over the court, a few degrees a tick (the feet step round)
                    npc.getNavigation().stop();
                    npc.getMoveControl().strafe(0, 0); // drop the approach's target, which would turn him back
                    float diff = Mth.wrapDegrees(h.yaw() - npc.getYRot());
                    float turn = Mth.clamp(diff, -4f, 4f);
                    float yaw = npc.getYRot() + turn;
                    npc.setYRot(yaw);
                    npc.setYBodyRot(yaw);
                    npc.setYHeadRot(yaw);
                    if (Math.abs(diff) <= 4f) {
                        setSeated(npc, true, h.yaw());
                        phase = Phase.SITTING;
                    }
                }
                case SITTING -> {
                    if (!seated(npc)) {
                        phase = Phase.RETURNING;
                    } else if (sitProgress(npc) >= 1) {
                        phase = Phase.SEATED;
                    }
                }
            }
        }

        /** Part of the loop round the court, either way from the point in front of the throne, and back there. */
        private void plan(Home h) {
            route.clear();
            List<Vec3> w = h.walk();
            if (w.isEmpty()) {
                return;
            }
            int n = w.size();
            int k = range("throne_walk_min", 3, "throne_walk_max", 6);
            int dir = npc.getRandom().nextBoolean() ? 1 : -1;
            for (int i = 1; i <= Math.min(k, n - 1); i++) {
                route.add(w.get(Math.floorMod(dir * i, n)));
            }
            route.add(w.get(0));
        }

        private int range(String minKey, int min, String maxKey, int max) {
            int a = (int) data(minKey, min);
            int b = Math.max(a, (int) data(maxKey, max));
            return a + npc.getRandom().nextInt(b - a + 1);
        }
    }

    private static double flat(Vec3 a, Vec3 b) {
        double dx = a.x - b.x;
        double dz = a.z - b.z;
        return Math.sqrt(dx * dx + dz * dz);
    }
}
