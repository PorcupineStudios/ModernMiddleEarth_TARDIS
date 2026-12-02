package com.porcupinestudios.lotrport.npc.boss;

import com.porcupinestudios.lotrport.LotrPort;
import com.porcupinestudios.lotrport.npc.LotrNpc;
import com.porcupinestudios.lotrport.npc.RiggedNpc;
import com.porcupinestudios.lotrport.npc.behaviour.ThroneBehaviour;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.BossEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import org.joml.Vector3f;

/**
 * One running boss fight (plan: {@code docs/plans/goblin-king-fight.md}, notes: {@code lotr/docs/boss-fights.md}):
 * who is in it, his phase, the attack he is making, the rings of his slams spreading over the floor, whom he holds,
 * his stagger and the horde climbing in. {@link BossFights} makes, ticks and ends these; nothing here is saved (a
 * restart ends the fight, and the horde left behind is removed as it loads).
 */
public final class BossFight {
    /** How a fight ended. WIPED: no one was left in it for its leash time. */
    public enum Outcome { KILLED, STOPPED, WIPED }

    /** What he is doing. */
    public enum Mode { RISING, CHASE, ATTACK, STAGGER }

    /** The tag on every goblin of the horde (they drop nothing and go when the fight ends). */
    public static final String HORDE_TAG = "lotr_port:horde";
    /** Synced state on a horde goblin while it climbs (the client draws it reaching up the face). */
    public static final String CLIMB_STATE = "horde_climb";
    static final ResourceLocation HEALTH_ID = LotrPort.id("boss_fight_players");
    private static final DustParticleOptions MARK = new DustParticleOptions(new Vector3f(0.85f, 0.12f, 0.06f), 1.4f);
    private static final DustParticleOptions MARK_HOT = new DustParticleOptions(new Vector3f(1f, 0.55f, 0.1f), 1.8f);

    /** A slam's ring spreading over the floor. */
    private static final class Ring {
        final Vec3 at;
        final BossFightDef.Hit hit;
        final Set<UUID> struck = new HashSet<>();
        float radius;

        Ring(Vec3 at, BossFightDef.Hit hit) {
            this.at = at;
            this.hit = hit;
            this.radius = hit.ringStart();
        }
    }

    /** A place on the arena's edge over a drop: goblins climb from {@code bottom} to {@code top} and leap {@code in}. */
    record ClimbPoint(Vec3 bottom, Vec3 top, Vec3 in, BlockState face) {}

    /** A horde goblin on its way in. */
    private static final class Climber {
        final LotrNpc npc;
        final ClimbPoint point;
        final float phase;
        boolean leapt;
        int ticks;

        Climber(LotrNpc npc, ClimbPoint point) {
            this.npc = npc;
            this.point = point;
            this.phase = npc.getRandom().nextFloat() * 6.28f;
        }
    }

    private final BossFightDef def;
    private final LotrNpc boss;
    private final ServerLevel level;
    private final Vec3 centre;
    private final double deckY;
    private final ServerBossEvent bar;
    private final String reason;
    private final Set<UUID> players = new LinkedHashSet<>();
    private final Map<UUID, Float> threat = new HashMap<>();
    private final Map<String, Long> ready = new HashMap<>();
    private final List<Ring> rings = new ArrayList<>();
    private final Deque<double[]> recent = new ArrayDeque<>();
    private final Set<UUID> horde = new LinkedHashSet<>();
    private final List<Climber> climbers = new ArrayList<>();
    /** Goblins of a wave still to come: when. */
    private final List<long[]> pending = new ArrayList<>();
    private final Map<UUID, Float> slots = new HashMap<>();
    /** Fallen goblins of the horde lying below the edge: when they climb again. */
    private final Map<UUID, Long> fallen = new HashMap<>();
    private final List<ClimbPoint> climbPoints;
    private int phase;
    private Mode mode = Mode.RISING;
    @Nullable
    private BossFightDef.Attack attack;
    @Nullable
    private String queued;
    private int attackTick;
    private int attackLength;
    private float attackYaw;
    private boolean landed;
    private long nextAttackAt;
    private long retargetAt;
    @Nullable
    private UUID held;
    private float breakDealt;
    private int staggerLeft;
    private long staggerRestUntil;
    private long nextWaveAt;
    private int empty;
    private int ticks;
    private boolean ended;

    BossFight(BossFightDef def, LotrNpc boss, Vec3 centre, String reason) {
        this.def = def;
        this.boss = boss;
        this.level = (ServerLevel) boss.level();
        this.centre = centre;
        this.deckY = centre.y;
        this.reason = reason;
        BossEvent.BossBarColor color = BossEvent.BossBarColor.byName(def.bar());
        this.bar = new ServerBossEvent(boss.getDisplayName(), color, BossEvent.BossBarOverlay.NOTCHED_10);
        this.bar.setDarkenScreen(true);
        this.climbPoints = scanClimbPoints();
    }

    // ---------------------------------------------------------------- what other code reads

    public LotrNpc boss() {
        return boss;
    }

    public BossFightDef def() {
        return def;
    }

    public Vec3 centre() {
        return centre;
    }

    public String reason() {
        return reason;
    }

    /** 1-based, as in the data. */
    public int phase() {
        return phase + 1;
    }

    public Mode mode() {
        return mode;
    }

    @Nullable
    public String attackName() {
        return attack == null ? null : attack.name();
    }

    /** The players in the fight now. */
    public Set<UUID> players() {
        return Set.copyOf(players);
    }

    public ServerBossEvent bar() {
        return bar;
    }

    /** Whom he holds, or empty. */
    public Optional<UUID> held() {
        return Optional.ofNullable(held);
    }

    public boolean staggered() {
        return mode == Mode.STAGGER;
    }

    /** The horde goblins still alive. */
    public List<LotrNpc> horde() {
        List<LotrNpc> out = new ArrayList<>();
        for (UUID id : horde) {
            if (level.getEntity(id) instanceof LotrNpc n && n.isAlive()) {
                out.add(n);
            }
        }
        return out;
    }

    /** How many places round the edge the horde can climb in at. */
    public int climbPoints() {
        return climbPoints.size();
    }

    public boolean ended() {
        return ended;
    }

    // ---------------------------------------------------------------- what other code can do

    /** Has him make an attack now, whatever he was doing (commands, tests, scripts); false if there's none so named. */
    public boolean forceAttack(String name) {
        BossFightDef.Attack a = def.attack(name);
        if (a == null || ended) {
            return false;
        }
        releaseHeld(false);
        LivingEntity t = boss.getTarget();
        startAttack(a, t == null ? boss.getYRot() : yawTo(t.position()));
        return true;
    }

    /** Has him make an attack facing {@code yaw} (degrees, as an entity's) and not turn while winding up. */
    public boolean forceAttack(String name, float yaw) {
        BossFightDef.Attack a = def.attack(name);
        if (a == null || ended) {
            return false;
        }
        releaseHeld(false);
        startAttack(a, yaw);
        attackTick = Math.max(attackTick, a.turnUntil() + 1); // committed: no tracking
        return true;
    }

    /** Puts the fight into a phase (1-based) now, as if his health had fallen to it. */
    public void setPhase(int phase) {
        int p = Mth.clamp(phase - 1, 0, def.phases().size() - 1);
        if (p != this.phase) {
            enterPhase(p);
        }
    }

    /**
     * Sends a horde wave in: they pour in over the next {@code wave_spread} ticks, most of them at the stretch of edge
     * nearest a player. Returns how many are coming.
     */
    public int wave() {
        int n = Math.round(def.horde().base() + def.horde().perPlayer() * Math.max(0, players.size() - 1));
        n = Math.min(n, def.horde().maxAlive() - horde().size() - pending.size());
        if (n <= 0 || def.horde().npcs().isEmpty()) {
            return 0;
        }
        long now = level.getGameTime();
        for (int i = 0; i < n; i++) {
            long at = now + (long) i * def.horde().spread() / n + boss.getRandom().nextInt(8);
            pending.add(new long[] {at});
        }
        level.playSound(null, centre.x, centre.y - 3, centre.z, sound("lotr_port:orc.say"), SoundSource.HOSTILE, 3f,
                0.6f); // the shrieking from below before they show
        return n;
    }

    /** The goblins whose time to come has come. */
    private void tickPending() {
        long now = level.getGameTime();
        for (Iterator<long[]> it = pending.iterator(); it.hasNext(); ) {
            if (it.next()[0] > now) {
                continue;
            }
            it.remove();
            if (horde.size() >= def.horde().maxAlive()) {
                continue;
            }
            ResourceLocation type = pickHorde();
            if (climbPoints.isEmpty()) { // a closed room: they run in from round the edge instead
                Vec3 at = edgeFloor();
                if (at != null) {
                    spawnHorde(type, at, null);
                }
                continue;
            }
            ClimbPoint p = pickClimbPoint();
            double jitter = (boss.getRandom().nextDouble() - 0.5) * 1.5; // a few on one face, not in a stack
            Vec3 along = new Vec3(-p.in().z, 0, p.in().x).scale(jitter);
            Vec3 face = p.in().scale(0.2); // hugging the face
            Vec3 at = p.bottom().add(along).add(face).add(0, boss.getRandom().nextInt(3) * 0.7, 0);
            spawnHorde(type, at, new ClimbPoint(at, p.top().add(along).add(face), p.in(), p.face()));
        }
    }

    /** Mostly the climb point nearest one of the players (they come at you), else any. */
    private ClimbPoint pickClimbPoint() {
        List<UUID> ps = new ArrayList<>(players);
        if (!ps.isEmpty() && boss.getRandom().nextFloat() < def.horde().towardPlayers()
                && level.getEntity(ps.get(boss.getRandom().nextInt(ps.size()))) instanceof Player pl) {
            ClimbPoint best = null;
            double bestD = Double.MAX_VALUE;
            for (ClimbPoint c : climbPoints) {
                // not right under their feet: a few points along the edge, so they see them coming
                double d = flat(c.top(), pl.position()) + boss.getRandom().nextDouble() * 4;
                if (d < bestD) {
                    bestD = d;
                    best = c;
                }
            }
            if (best != null) {
                return best;
            }
        }
        return climbPoints.get(boss.getRandom().nextInt(climbPoints.size()));
    }

    // ---------------------------------------------------------------- the fight, a tick at a time

    void begin() {
        ThroneBehaviour.setSeated(boss, false, boss.getYRot());
        boss.getNavigation().stop();
        updatePlayers();
        say("start");
        long now = level.getGameTime();
        nextAttackAt = now + 10;
        queued = firstOfShape("roar"); // on his feet he roars and the first wave climbs in
        int interval = def.phases().get(0).waveInterval();
        nextWaveAt = interval > 0 ? now + interval : Long.MAX_VALUE;
    }

    void tick() {
        if (ended) {
            return;
        }
        ticks++;
        long now = level.getGameTime();
        updatePlayers();
        if (players.isEmpty()) {
            if (++empty >= def.leashTicks()) {
                BossFights.end(this, Outcome.WIPED);
                return;
            }
        } else {
            empty = 0;
        }
        float frac = boss.getHealth() / Math.max(1, boss.getMaxHealth());
        bar.setProgress(Mth.clamp(frac, 0, 1));
        while (phase + 1 < def.phases().size() && frac < def.phases().get(phase + 1).below()) {
            enterPhase(phase + 1);
        }
        while (!recent.isEmpty() && now - recent.peekFirst()[0] > def.stagger().window()) {
            recent.pollFirst();
        }
        tickRings();
        tickPending();
        tickClimbers();
        if (ticks % 10 == 0) {
            tickSwarm();
        }
        tickHeld();
        if (now >= nextWaveAt) {
            wave();
            int interval = def.phases().get(phase).waveInterval();
            nextWaveAt = interval > 0 ? now + interval : Long.MAX_VALUE;
        }
        switch (mode) {
            case RISING -> {
                if (ThroneBehaviour.sitProgress(boss) <= 0) {
                    mode = Mode.CHASE;
                }
            }
            case CHASE -> chase(now);
            case ATTACK -> tickAttack(now);
            case STAGGER -> {
                boss.getNavigation().stop();
                if (--staggerLeft <= 0) {
                    mode = Mode.CHASE;
                    nextAttackAt = now + Math.round(pause());
                }
            }
        }
    }

    private void updatePlayers() {
        double reach = def.arenaRadius() + 8;
        Set<UUID> now = new LinkedHashSet<>();
        for (ServerPlayer p : level.players()) {
            if (p.isAlive() && !p.isSpectator() && flat(p.position(), centre) <= reach
                    && Math.abs(p.getY() - centre.y) <= reach) {
                now.add(p.getUUID());
                if (!players.contains(p.getUUID())) {
                    bar.addPlayer(p);
                }
            }
        }
        for (UUID id : players) {
            if (!now.contains(id)) {
                ServerPlayer p = level.getServer().getPlayerList().getPlayer(id);
                if (p != null) {
                    bar.removePlayer(p);
                }
            }
        }
        boolean changed = !now.equals(players);
        players.clear();
        players.addAll(now);
        if (changed) {
            scaleHealth(Math.max(1, players.size()));
        }
    }

    /** His max health for {@code n} players; his health keeps its share of it. */
    private void scaleHealth(int n) {
        AttributeInstance max = boss.getAttribute(Attributes.MAX_HEALTH);
        if (max == null) {
            return;
        }
        float frac = boss.getHealth() / Math.max(1, boss.getMaxHealth());
        double extra = def.healthPerPlayer() * (n - 1);
        max.removeModifier(HEALTH_ID);
        if (extra > 0) {
            max.addTransientModifier(new AttributeModifier(HEALTH_ID, extra, AttributeModifier.Operation.ADD_MULTIPLIED_BASE));
        }
        boss.setHealth(Math.max(1, frac * boss.getMaxHealth()));
    }

    private void enterPhase(int p) {
        phase = p;
        NeoForge.EVENT_BUS.post(new BossFightEvent.PhaseChange(this, phase + 1));
        say("phase_" + (phase + 1));
        queued = firstOfShape("roar");
        wave();
        int interval = def.phases().get(phase).waveInterval();
        nextWaveAt = interval > 0 ? level.getGameTime() + interval : Long.MAX_VALUE;
    }

    // ---------------------------------------------------------------- choosing whom to hit and how

    @Nullable
    private LivingEntity pickTarget(long now) {
        LivingEntity t = boss.getTarget();
        if (t != null && t.isAlive() && inArena(t, 4) && now < retargetAt && canTarget(t)) {
            return t;
        }
        LivingEntity best = null;
        double bestScore = -Double.MAX_VALUE;
        double reach = def.arenaRadius() + 4;
        for (UUID id : players) {
            if (level.getEntity(id) instanceof Player p && canTarget(p) && inArena(p, 4)) {
                double s = threat.getOrDefault(id, 0f) + (reach - p.distanceTo(boss)) * 2
                        + boss.getRandom().nextDouble() * 6;
                if (s > bestScore) {
                    bestScore = s;
                    best = p;
                }
            }
        }
        for (Map.Entry<UUID, Float> e : threat.entrySet()) { // hired men and other NPCs fighting him
            if (!players.contains(e.getKey()) && level.getEntity(e.getKey()) instanceof LivingEntity l && l.isAlive()
                    && inArena(l, 4)) {
                double s = e.getValue() + (reach - l.distanceTo(boss)) * 2;
                if (s > bestScore) {
                    bestScore = s;
                    best = l;
                }
            }
        }
        // threat fades, so he doesn't fix on whoever hit hardest once
        threat.replaceAll((k, v) -> v * 0.6f);
        retargetAt = now + def.retargetTicks();
        boss.setTarget(best);
        return best;
    }

    private static boolean canTarget(LivingEntity e) {
        return !(e instanceof Player p) || !p.isSpectator() && !p.getAbilities().invulnerable;
    }

    private boolean inArena(Entity e, double margin) {
        return flat(e.position(), centre) <= def.arenaRadius() + margin && Math.abs(e.getY() - deckY) < 8;
    }

    private void chase(long now) {
        LivingEntity t = pickTarget(now);
        if (queued != null && now >= nextAttackAt) {
            BossFightDef.Attack q = def.attack(queued);
            queued = null;
            if (q != null) {
                startAttack(q, t == null ? boss.getYRot() : yawTo(t.position()));
                return;
            }
        }
        double speed = def.speed() * def.phases().get(phase).speed();
        if (flat(boss.position(), centre) > def.arenaRadius() + 1) { // never chases anyone down the tunnels
            boss.getNavigation().moveTo(centre.x, centre.y, centre.z, speed);
            return;
        }
        if (t == null) {
            if (boss.getNavigation().isDone() && flat(boss.position(), centre) > 2) {
                boss.getNavigation().moveTo(centre.x, centre.y, centre.z, speed * 0.6);
            }
            return;
        }
        boss.getLookControl().setLookAt(t, 20, 20);
        double d = flat(boss.position(), t.position());
        if (now >= nextAttackAt) {
            BossFightDef.Attack a = choose(d, now);
            if (a != null) {
                startAttack(a, yawTo(t.position()));
                return;
            }
        }
        if (d > reachNow()) {
            Vec3 goal = t.position();
            if (flat(goal, centre) > def.arenaRadius()) { // to the edge towards them, no further
                Vec3 dir = goal.subtract(centre).multiply(1, 0, 1).normalize();
                goal = centre.add(dir.scale(def.arenaRadius() - 1));
            }
            if (boss.getNavigation().isDone() || ticks % 10 == 0) {
                boss.getNavigation().moveTo(goal.x, goal.y, goal.z, speed);
            }
        } else {
            boss.getNavigation().stop();
            // squares up to them, a few degrees a tick (his feet step round)
            float diff = Mth.wrapDegrees(yawTo(t.position()) - boss.getYRot());
            float yaw = boss.getYRot() + Mth.clamp(diff, -6, 6);
            boss.setYRot(yaw);
            boss.setYBodyRot(yaw);
        }
    }

    /** How near he wants to be: inside the shortest reach of the attacks he can make now. */
    private double reachNow() {
        double r = 3;
        boolean any = false;
        for (BossFightDef.Attack a : def.attacks()) {
            if (a.phases().contains(phase + 1) && a.range().size() > 1 && a.weight() > 0
                    && !"roar".equals(a.hit().shape())) {
                r = any ? Math.min(r, a.range().get(1)) : a.range().get(1);
                any = true;
            }
        }
        return Math.max(1.5, r - 0.5);
    }

    @Nullable
    private BossFightDef.Attack choose(double distance, long now) {
        List<BossFightDef.Attack> can = new ArrayList<>();
        float total = 0;
        for (BossFightDef.Attack a : def.attacks()) {
            float min = a.range().isEmpty() ? 0 : a.range().get(0);
            float max = a.range().size() > 1 ? a.range().get(1) : 99;
            if (a.phases().contains(phase + 1) && a.weight() > 0 && distance >= min && distance <= max
                    && now >= ready.getOrDefault(a.name(), 0L) && !(held != null && "grab".equals(a.hit().shape()))) {
                can.add(a);
                total += a.weight();
            }
        }
        float r = boss.getRandom().nextFloat() * total;
        for (BossFightDef.Attack a : can) {
            r -= a.weight();
            if (r <= 0) {
                return a;
            }
        }
        return can.isEmpty() ? null : can.get(can.size() - 1);
    }

    @Nullable
    private String firstOfShape(String shape) {
        for (BossFightDef.Attack a : def.attacks()) {
            if (shape.equals(a.hit().shape())) {
                return a.name();
            }
        }
        return null;
    }

    // ---------------------------------------------------------------- attacks

    private void startAttack(BossFightDef.Attack a, float yaw) {
        attack = a;
        attackTick = 0;
        attackYaw = yaw;
        landed = false;
        mode = Mode.ATTACK;
        boss.getNavigation().stop();
        boss.setYRot(yaw);
        boss.setYBodyRot(yaw);
        boss.setYHeadRot(yaw);
        int len = boss instanceof RiggedNpc r ? r.playAction(a.action(), yaw) : -1;
        attackLength = len > 0 ? len : a.hitTick() + 20;
    }

    private void tickAttack(long now) {
        BossFightDef.Attack a = attack;
        if (a == null) {
            mode = Mode.CHASE;
            return;
        }
        attackTick++;
        LivingEntity t = boss.getTarget();
        if (attackTick <= a.turnUntil() && t != null && t.isAlive()) { // tracks them through the windup
            float diff = Mth.wrapDegrees(yawTo(t.position()) - attackYaw);
            attackYaw += Mth.clamp(diff, -5, 5);
            boss.setState(RiggedNpc.ACTION_YAW, attackYaw);
            boss.setYRot(attackYaw);
            boss.setYBodyRot(attackYaw);
            boss.getLookControl().setLookAt(t, 30, 30);
        }
        if (!landed && attackTick < a.hitTick() && attackTick % 2 == 0) {
            telegraph(a, attackTick >= a.hitTick() - 6);
        }
        if (!landed && attackTick >= a.hitTick()) {
            landed = true;
            resolve(a);
        }
        if (held != null && "grab".equals(a.hit().shape()) && attackTick == def.grab().throwTick()) {
            throwHeld();
        }
        if (attackTick >= attackLength) {
            releaseHeld(false);
            attack = null;
            BossFightDef.Phase ph = def.phases().get(phase);
            ready.put(a.name(), now + Math.round(a.cooldown() * ph.cooldown()));
            mode = Mode.CHASE;
            nextAttackAt = now + Math.round(ph.pause() * ph.cooldown());
            if (a.chains() && ph.chain() > 0 && boss.getRandom().nextFloat() < ph.chain()) {
                queued = a.name(); // straight into another
                nextAttackAt = now;
            }
        }
    }

    private Vec3 forward(float yaw) {
        float r = yaw * Mth.DEG_TO_RAD;
        return new Vec3(-Mth.sin(r), 0, Mth.cos(r));
    }

    /** The attack's area marked on the floor, so everyone can read what's coming. */
    private void telegraph(BossFightDef.Attack a, boolean hot) {
        BossFightDef.Hit h = a.hit();
        ParticleOptions p = hot ? MARK_HOT : MARK;
        Vec3 o = boss.position();
        Vec3 f = forward(attackYaw);
        double y = deckY + 0.15;
        switch (h.shape()) {
            case "arc" -> {
                float half = h.arc() / 2;
                for (float deg = -half; deg <= half; deg += 9) {
                    Vec3 d = f.yRot(deg * Mth.DEG_TO_RAD);
                    dust(p, o.x + d.x * h.radius(), y, o.z + d.z * h.radius());
                    dust(p, o.x + d.x * h.radius() * 0.6, y, o.z + d.z * h.radius() * 0.6);
                }
            }
            case "ring" -> {
                Vec3 c = o.add(f.scale(h.offset()));
                for (int i = 0; i < 24; i++) {
                    double ang = i * Math.PI / 12;
                    dust(p, c.x + Math.cos(ang) * h.ringStart(), y, c.z + Math.sin(ang) * h.ringStart());
                    if (i % 2 == 0) {
                        dust(p, c.x + Math.cos(ang) * h.radius(), y, c.z + Math.sin(ang) * h.radius());
                    }
                }
            }
            case "line" -> {
                Vec3 side = new Vec3(-f.z, 0, f.x).scale(h.width() / 2);
                for (double s = 1; s <= h.radius(); s += 0.7) {
                    Vec3 c = o.add(f.scale(s));
                    dust(p, c.x + side.x, y, c.z + side.z);
                    dust(p, c.x - side.x, y, c.z - side.z);
                }
            }
            case "grab" -> {
                Vec3 c = o.add(f.scale(h.radius() * 0.6));
                dust(p, c.x, y, c.z);
            }
            default -> { }
        }
    }

    private void dust(ParticleOptions p, double x, double y, double z) {
        level.sendParticles(p, x, y, z, 1, 0.05, 0, 0.05, 0);
    }

    /** The attack lands. */
    private void resolve(BossFightDef.Attack a) {
        BossFightDef.Hit h = a.hit();
        Vec3 o = boss.position();
        Vec3 f = forward(attackYaw);
        level.playSound(null, o.x, o.y, o.z, sound(a.sound()), SoundSource.HOSTILE, 2f, 0.6f);
        switch (h.shape()) {
            case "arc" -> {
                double cos = Math.cos(Math.toRadians(h.arc() / 2));
                for (LivingEntity e : victims(o, h.radius() + 1)) {
                    Vec3 d = e.position().subtract(o).multiply(1, 0, 1);
                    double dist = d.length();
                    if (dist - e.getBbWidth() / 2 > h.radius() || dist > 0.3 && d.normalize().dot(f) < cos) {
                        continue;
                    }
                    if (dodged(e, h)) {
                        whoosh(e);
                        continue;
                    }
                    strike(e, h, dist > 0.01 ? d.normalize() : f);
                }
                sweepTrail(o, f, h);
            }
            case "ring" -> {
                Ring r = new Ring(o.add(f.scale(h.offset())), h);
                for (LivingEntity e : victims(r.at, h.ringStart() + 1)) { // under the staff: no jumping that
                    if (flat(e.position(), r.at) <= h.ringStart()) {
                        r.struck.add(e.getUUID());
                        strike(e, h, away(r.at, e, f));
                    }
                }
                level.sendParticles(ParticleTypes.EXPLOSION, r.at.x, deckY + 0.3, r.at.z, 2, 0.4, 0.1, 0.4, 0);
                level.playSound(null, r.at.x, r.at.y, r.at.z, sound("minecraft:entity.generic.explode"),
                        SoundSource.HOSTILE, 1.4f, 0.55f);
                rings.add(r);
            }
            case "line" -> {
                for (LivingEntity e : victims(o.add(f.scale(h.radius() / 2)), h.radius() / 2 + 1)) {
                    Vec3 d = e.position().subtract(o).multiply(1, 0, 1);
                    double along = d.dot(f);
                    double off = d.subtract(f.scale(along)).length();
                    if (along < 0 || along > h.radius() || off > h.width() / 2 + e.getBbWidth() / 2) {
                        continue;
                    }
                    if (dodged(e, h)) {
                        whoosh(e);
                        continue;
                    }
                    strike(e, h, f);
                }
                for (double s = 1; s <= h.radius(); s += 0.5) {
                    Vec3 c = o.add(f.scale(s));
                    level.sendParticles(ParticleTypes.SWEEP_ATTACK, c.x, deckY + 1.2, c.z, 1, 0, 0, 0, 0);
                }
            }
            case "grab" -> {
                LivingEntity best = null;
                double bestD = Double.MAX_VALUE;
                for (LivingEntity e : victims(o, h.radius() + 1)) {
                    Vec3 d = e.position().subtract(o).multiply(1, 0, 1);
                    double dist = d.length();
                    if (dist <= h.radius() + e.getBbWidth() / 2 && (dist < 0.5 || d.normalize().dot(f) > 0.5)
                            && dist < bestD && e.getBbHeight() < 2.6f) {
                        best = e;
                        bestD = dist;
                    }
                }
                if (best != null) {
                    held = best.getUUID();
                    breakDealt = 0;
                    say("grab");
                    level.playSound(null, best.getX(), best.getY(), best.getZ(),
                            sound("minecraft:entity.player.hurt"), SoundSource.HOSTILE, 1f, 0.7f);
                }
            }
            case "roar" -> {
                for (LivingEntity e : victims(o, h.radius())) {
                    if (e instanceof Player && h.slowTicks() > 0) {
                        e.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, h.slowTicks(), 1));
                    }
                }
                say("roar");
                wave();
            }
            default -> { }
        }
    }

    private static Vec3 away(Vec3 from, Entity e, Vec3 fallback) {
        Vec3 d = e.position().subtract(from).multiply(1, 0, 1);
        return d.lengthSqr() < 1.0E-4 ? fallback : d.normalize();
    }

    /** Who an attack can hit near {@code at}: anyone but him, his horde and his own side. */
    private List<LivingEntity> victims(Vec3 at, double reach) {
        return level.getEntitiesOfClass(LivingEntity.class, new AABB(at, at).inflate(reach, 4, reach), e -> e != boss
                && e.isAlive() && !horde.contains(e.getUUID()) && !(e instanceof Player p && p.isSpectator())
                && !(e instanceof LotrNpc n && n.faction().isPresent() && n.faction().equals(boss.faction()))
                && e.getY() > deckY - 1.5 && e.getY() < deckY + 4);
    }

    /** Off the ground and high enough that the swing passes under. */
    private boolean dodged(LivingEntity e, BossFightDef.Hit h) {
        return h.jumpDodges() && !e.onGround() && e.getY() > deckY + 0.4;
    }

    private void strike(LivingEntity e, BossFightDef.Hit h, Vec3 dir) {
        float dmg = h.damage();
        if (e instanceof Player) {
            dmg = Math.min(dmg, e.getMaxHealth() * def.maxHitFraction());
        }
        DamageSource src = boss.damageSources().mobAttack(boss);
        if (e.hurt(src, dmg) || h.knockback() > 0) {
            Vec3 push = dir.scale(h.knockback()).add(0, h.lift() * h.knockback(), 0);
            e.setDeltaMovement(e.getDeltaMovement().add(push));
            e.hurtMarked = true; // a player's client takes the push
        }
        level.sendParticles(ParticleTypes.DAMAGE_INDICATOR, e.getX(), e.getY(0.6), e.getZ(), 4, 0.2, 0.2, 0.2, 0.1);
    }

    private void whoosh(LivingEntity e) {
        level.sendParticles(ParticleTypes.CLOUD, e.getX(), deckY + 0.3, e.getZ(), 6, 0.4, 0.05, 0.4, 0.02);
    }

    private void sweepTrail(Vec3 o, Vec3 f, BossFightDef.Hit h) {
        float half = h.arc() / 2;
        for (float deg = -half; deg <= half; deg += 15) {
            Vec3 d = f.yRot(deg * Mth.DEG_TO_RAD).scale(h.radius() * 0.8);
            level.sendParticles(ParticleTypes.SWEEP_ATTACK, o.x + d.x, deckY + 1, o.z + d.z, 1, 0, 0, 0, 0);
        }
    }

    private void tickRings() {
        for (Iterator<Ring> it = rings.iterator(); it.hasNext(); ) {
            Ring r = it.next();
            r.radius += r.hit.ringSpeed();
            if (r.radius > r.hit.radius()) {
                it.remove();
                continue;
            }
            double in = r.radius - r.hit.ringWidth() / 2;
            double out = r.radius + r.hit.ringWidth() / 2;
            int n = Math.max(12, (int) (r.radius * 5));
            BlockState floor = level.getBlockState(BlockPos.containing(r.at.x, deckY - 0.5, r.at.z));
            ParticleOptions dust = floor.isAir() ? ParticleTypes.POOF : new BlockParticleOption(ParticleTypes.BLOCK, floor);
            for (int i = 0; i < n; i++) {
                double ang = i * Math.PI * 2 / n;
                level.sendParticles(dust, r.at.x + Math.cos(ang) * r.radius, deckY + 0.1,
                        r.at.z + Math.sin(ang) * r.radius, 1, 0.05, 0.1, 0.05, 0.05);
            }
            for (LivingEntity e : victims(r.at, out + 1)) {
                double d = flat(e.position(), r.at);
                if (d < in - e.getBbWidth() / 2 || d > out + e.getBbWidth() / 2 || r.struck.contains(e.getUUID())) {
                    continue;
                }
                r.struck.add(e.getUUID()); // one chance per ring: jumped it or not
                if (dodged(e, r.hit)) {
                    whoosh(e);
                } else {
                    strike(e, r.hit, away(r.at, e, Vec3.ZERO));
                }
            }
        }
    }

    // ---------------------------------------------------------------- the grab

    private void tickHeld() {
        if (held == null) {
            return;
        }
        Entity e = level.getEntity(held);
        if (!(e instanceof LivingEntity v) || !v.isAlive() || attack == null || !"grab".equals(attack.hit().shape())) {
            releaseHeld(false);
            return;
        }
        BossFightDef.Grab g = def.grab();
        List<Float> hp = g.holdPoint();
        Vec3 hand = boss instanceof RiggedNpc r && !g.holdBone().isEmpty()
                ? r.bonePoint(g.holdBone(), hp.get(0), hp.get(1), hp.get(2))
                : boss.position().add(forward(attackYaw).scale(1.5)).add(0, 2.5, 0);
        double y = hand.y - v.getBbHeight() * 0.55;
        if (v instanceof ServerPlayer sp) {
            sp.teleportTo(level, hand.x, y, hand.z, sp.getYRot(), sp.getXRot());
        } else {
            v.teleportTo(hand.x, y, hand.z);
        }
        v.setDeltaMovement(Vec3.ZERO);
        v.fallDistance = 0;
        if (g.squeezeEvery() > 0 && attackTick % g.squeezeEvery() == 0 && g.squeeze() > 0) {
            v.hurt(boss.damageSources().mobAttack(boss), g.squeeze());
        }
    }

    private void throwHeld() {
        Entity e = held == null ? null : level.getEntity(held);
        held = null;
        if (e instanceof LivingEntity v) {
            Vec3 push = forward(attackYaw).scale(def.grab().throwSpeed()).add(0, 0.55, 0);
            v.setDeltaMovement(push);
            v.hurtMarked = true;
            level.playSound(null, v.getX(), v.getY(), v.getZ(), sound("minecraft:entity.player.attack.knockback"),
                    SoundSource.HOSTILE, 1.5f, 0.6f);
        }
    }

    /** Lets go of whoever he holds: dropped in front of him ({@code gently}) or just let go. */
    private void releaseHeld(boolean gently) {
        Entity e = held == null ? null : level.getEntity(held);
        held = null;
        if (e instanceof LivingEntity v && gently) {
            v.setDeltaMovement(forward(attackYaw).scale(0.3).add(0, 0.2, 0));
            v.hurtMarked = true;
        }
    }

    // ---------------------------------------------------------------- hurting him

    /** Damage to him: the weak spots' crit while he reels, threat, stagger, breaking his grab. */
    float onHurt(DamageSource source, float amount) {
        if (ended || amount <= 0) {
            return amount;
        }
        long now = level.getGameTime();
        float a = amount;
        if (mode == Mode.STAGGER && boss instanceof RiggedNpc r) {
            String part = r.lastPartHit(0);
            if (part != null && def.stagger().parts().contains(part)) {
                a *= def.stagger().crit();
                level.sendParticles(ParticleTypes.CRIT, boss.getX(), boss.getY() + boss.getBbHeight() * 0.8,
                        boss.getZ(), 20, 0.5, 0.5, 0.5, 0.3);
                level.playSound(null, boss.getX(), boss.getY(), boss.getZ(), sound("minecraft:entity.player.attack.crit"),
                        SoundSource.PLAYERS, 1.5f, 0.8f);
            }
        }
        Entity by = source.getEntity();
        if (by instanceof LivingEntity l && l != boss) {
            threat.merge(l.getUUID(), a, Float::sum);
        }
        recent.addLast(new double[] {now, a});
        float sum = 0;
        for (double[] r : recent) {
            sum += r[1];
        }
        boolean stagger = sum >= def.stagger().damage();
        if (attack != null && attack.exposed() && landed && mode == Mode.ATTACK) {
            stagger = true; // caught him in the recovery of his slam
        }
        if (held != null && by != null && !held.equals(by.getUUID())) {
            breakDealt += a;
            if (breakDealt >= def.grab().breakDamage()) {
                releaseHeld(true);
                stagger(true);
                return a;
            }
        }
        if (stagger) {
            stagger(false);
        }
        return a;
    }

    private void stagger(boolean force) {
        long now = level.getGameTime();
        if (mode == Mode.STAGGER || !force && now < staggerRestUntil || def.stagger().ticks() <= 0) {
            return;
        }
        releaseHeld(true);
        attack = null;
        recent.clear();
        mode = Mode.STAGGER;
        staggerLeft = def.stagger().ticks();
        staggerRestUntil = now + def.stagger().ticks() + def.stagger().rest();
        boss.getNavigation().stop();
        if (boss instanceof RiggedNpc r) {
            if (r.playAction(def.stagger().action(), boss.getYRot()) < 0) {
                r.stopAction();
            }
        }
        say("stagger");
        level.playSound(null, boss.getX(), boss.getY(), boss.getZ(), sound("lotr_port:orc.hurt"), SoundSource.HOSTILE,
                2f, 0.5f);
    }

    // ---------------------------------------------------------------- the horde

    /** The deck's edge over a drop, round the arena: where goblins can climb in. */
    private List<ClimbPoint> scanClimbPoints() {
        List<ClimbPoint> out = new ArrayList<>();
        int depth = Math.max(1, def.horde().climbDepth());
        int floorY = Mth.floor(deckY) - 1;
        for (int step = 0; step < 48; step++) {
            double ang = step * Math.PI * 2 / 48;
            Vec3 dir = new Vec3(Math.cos(ang), 0, Math.sin(ang));
            BlockPos lastFloor = null;
            for (double r = 2; r <= def.arenaRadius() + 3; r += 0.5) {
                BlockPos col = BlockPos.containing(centre.x + dir.x * r, floorY, centre.z + dir.z * r);
                if (!level.hasChunkAt(col)) {
                    break;
                }
                BlockState f = level.getBlockState(col);
                if (!f.isAir()) {
                    if (!level.getBlockState(col.above()).isAir() || !level.getBlockState(col.above(2)).isAir()) {
                        break; // a wall: not this way
                    }
                    lastFloor = col;
                    continue;
                }
                if (lastFloor == null) {
                    break;
                }
                boolean drop = true; // open from below the climb's start to above the deck
                for (int y = floorY - depth; y <= floorY + 2 && drop; y++) {
                    drop = level.getBlockState(new BlockPos(col.getX(), y, col.getZ())).isAir();
                }
                if (drop) {
                    Vec3 in = Vec3.atCenterOf(lastFloor).subtract(Vec3.atCenterOf(col)).multiply(1, 0, 1).normalize();
                    Vec3 bottom = new Vec3(col.getX() + 0.5, floorY - depth + 0.5, col.getZ() + 0.5);
                    Vec3 top = new Vec3(col.getX() + 0.5, deckY + 0.3, col.getZ() + 0.5);
                    boolean near = false;
                    for (ClimbPoint p : out) {
                        near |= flat(p.bottom(), bottom) < 2.5;
                    }
                    if (!near) {
                        out.add(new ClimbPoint(bottom, top, in, level.getBlockState(lastFloor)));
                    }
                }
                break;
            }
        }
        return List.copyOf(out);
    }

    /** A free spot on the floor round the arena's edge (for a room with no drop to climb from). */
    @Nullable
    private Vec3 edgeFloor() {
        for (int tries = 0; tries < 16; tries++) {
            double ang = boss.getRandom().nextDouble() * Math.PI * 2;
            double r = def.arenaRadius() - 1 - boss.getRandom().nextDouble() * 2;
            BlockPos p = BlockPos.containing(centre.x + Math.cos(ang) * r, deckY, centre.z + Math.sin(ang) * r);
            if (level.hasChunkAt(p) && !level.getBlockState(p.below()).isAir() && level.getBlockState(p).isAir()
                    && level.getBlockState(p.above()).isAir()) {
                return Vec3.atBottomCenterOf(p);
            }
        }
        return null;
    }

    private ResourceLocation pickHorde() {
        List<BossFightDef.Weighted> npcs = def.horde().npcs();
        int total = 0;
        for (BossFightDef.Weighted w : npcs) {
            total += Math.max(0, w.weight());
        }
        int r = boss.getRandom().nextInt(Math.max(1, total));
        for (BossFightDef.Weighted w : npcs) {
            r -= Math.max(0, w.weight());
            if (r < 0) {
                return w.npc();
            }
        }
        return npcs.get(0).npc();
    }

    private boolean spawnHorde(ResourceLocation type, Vec3 at, @Nullable ClimbPoint climb) {
        Optional<LotrNpc> made = LotrNpc.create(level, type, at.x, at.y, at.z, boss.getRandom());
        if (made.isEmpty()) {
            return false;
        }
        LotrNpc g = made.get();
        g.addTag(HORDE_TAG);
        g.setPersistenceRequired();
        if (climb != null) {
            g.setNoGravity(true);
            float yaw = (float) Math.toDegrees(Math.atan2(-climb.in().x, climb.in().z));
            g.moveTo(at.x, at.y, at.z, yaw, 0);
            g.setYHeadRot(yaw);
            g.setYBodyRot(yaw);
        }
        if (climb != null) {
            g.setState(CLIMB_STATE, 1);
        }
        level.addFreshEntity(g);
        horde.add(g.getUUID());
        if (g.behaviours().stream().noneMatch(b -> b instanceof com.porcupinestudios.lotrport.npc.behaviour.ArcherBehaviour
                || b instanceof com.porcupinestudios.lotrport.npc.behaviour.RangedBehaviour)) {
            g.goals().addGoal(0, new SwarmGoal(this, g)); // archers stay back and shoot, as their own AI has them
        }
        if (climb != null) {
            climbers.add(new Climber(g, climb));
        } else {
            aimAtSomeone(g);
        }
        return true;
    }

    private void tickClimbers() {
        horde.removeIf(id -> !(level.getEntity(id) instanceof LivingEntity l) || !l.isAlive());
        for (Iterator<Climber> it = climbers.iterator(); it.hasNext(); ) {
            Climber c = it.next();
            LotrNpc g = c.npc;
            c.ticks++;
            if (!g.isAlive() || g.isRemoved()) {
                it.remove();
                continue;
            }
            if (!c.leapt) {
                if (g.hurtTime > 0 && c.ticks > 2) { // hit on the face: it loses its grip and drops
                    g.setNoGravity(false);
                    g.setState(CLIMB_STATE, 0);
                    g.setDeltaMovement(c.point.in().scale(-0.25).add(0, 0.1, 0));
                    level.playSound(null, g.getX(), g.getY(), g.getZ(), sound("lotr_port:orc.hurt"),
                            SoundSource.HOSTILE, 1f, 1.4f);
                    fallen.put(g.getUUID(), level.getGameTime() + def.horde().regrip());
                    it.remove();
                    continue;
                }
                // up the face hand over hand, in lurches (a pull, a pause), a little sway, dust falling from the boards
                float pull = Math.max(0, Mth.sin(c.ticks * 0.45f + c.phase));
                double sway = Mth.sin(c.ticks * 0.225f + c.phase) * 0.06;
                Vec3 side = new Vec3(-c.point.in().z, 0, c.point.in().x).scale(sway);
                double y = Math.min(c.point.top().y, g.getY() + def.horde().climbSpeed() * 1.6 * pull + 0.02);
                g.getNavigation().stop();
                g.setPos(c.point.bottom().x + side.x, y, c.point.bottom().z + side.z);
                g.setDeltaMovement(0, 0, 0);
                if (c.ticks % 7 == 0 && !c.point.face().isAir()) {
                    level.sendParticles(new BlockParticleOption(ParticleTypes.FALLING_DUST, c.point.face()),
                            g.getX() + c.point.in().x * 0.4, g.getY() + 1.6, g.getZ() + c.point.in().z * 0.4, 2,
                            0.2, 0.1, 0.2, 0);
                }
                if (c.ticks % 40 == 13 && boss.getRandom().nextInt(3) == 0) {
                    level.playSound(null, g.getX(), g.getY(), g.getZ(), sound("lotr_port:orc.say"), SoundSource.HOSTILE,
                            0.8f, 1.3f + boss.getRandom().nextFloat() * 0.3f);
                }
                if (y >= c.point.top().y || c.ticks > 400) { // over the edge: a leap in
                    c.leapt = true;
                    g.setNoGravity(false);
                    g.setState(CLIMB_STATE, 0);
                    Vec3 in = c.point.in().scale(def.horde().leap());
                    g.setDeltaMovement(in.x, 0.5, in.z);
                    g.hurtMarked = true;
                    level.playSound(null, g.getX(), g.getY(), g.getZ(), sound("lotr_port:orc.say"), SoundSource.HOSTILE,
                            1f, 1.2f);
                }
            } else if (g.onGround() || c.ticks > 600) {
                aimAtSomeone(g);
                it.remove();
            }
        }
        // the fallen: after a while on the ground below, back up the nearest face (or gone if none is near)
        long now = level.getGameTime();
        for (Iterator<Map.Entry<UUID, Long>> it = fallen.entrySet().iterator(); it.hasNext(); ) {
            Map.Entry<UUID, Long> e = it.next();
            if (!(level.getEntity(e.getKey()) instanceof LotrNpc g) || !g.isAlive()) {
                it.remove();
                continue;
            }
            if (now < e.getValue() || !g.onGround()) {
                continue;
            }
            it.remove();
            if (g.getY() > deckY - 1.5) {
                continue; // landed on the deck after all
            }
            ClimbPoint best = null;
            double bestD = 8;
            for (ClimbPoint c : climbPoints) {
                double d = flat(c.bottom(), g.position());
                if (d < bestD) {
                    bestD = d;
                    best = c;
                }
            }
            if (best == null) {
                g.discard();
                continue;
            }
            Vec3 at = new Vec3(best.bottom().x, Math.max(g.getY(), best.bottom().y), best.bottom().z);
            g.setNoGravity(true);
            g.setState(CLIMB_STATE, 1);
            g.moveTo(at.x, at.y, at.z, (float) Math.toDegrees(Math.atan2(-best.in().x, best.in().z)), 0);
            climbers.add(new Climber(g, new ClimbPoint(at, best.top(), best.in(), best.face())));
        }
    }

    /**
     * The horde on the deck spreads over the players: each goes for whoever has fewest on them (up to
     * {@code max_per_target}, nearest first), and those on one player take places round them, so they surround
     * rather than queue (their {@link SwarmGoal} runs to the place).
     */
    private void tickSwarm() {
        List<Player> targets = new ArrayList<>();
        for (UUID id : players) {
            if (level.getEntity(id) instanceof Player p && canTarget(p) && inArena(p, 2)) {
                targets.add(p);
            }
        }
        slots.clear();
        if (targets.isEmpty()) {
            return;
        }
        Map<UUID, List<LotrNpc>> on = new HashMap<>();
        List<LotrNpc> free = new ArrayList<>();
        for (LotrNpc g : horde()) {
            if (isClimbing(g)) {
                continue;
            }
            LivingEntity t = g.getTarget();
            if (t instanceof Player p && targets.contains(p)) {
                on.computeIfAbsent(p.getUUID(), k -> new ArrayList<>()).add(g);
            } else {
                free.add(g);
            }
        }
        // too many on one while another has room: the farthest of them moves on
        for (Player p : targets) {
            List<LotrNpc> list = on.getOrDefault(p.getUUID(), new ArrayList<>());
            while (list.size() > def.horde().maxPerTarget() && targets.stream().anyMatch(o ->
                    on.getOrDefault(o.getUUID(), List.of()).size() < def.horde().maxPerTarget())) {
                LotrNpc far = list.stream().max(java.util.Comparator.comparingDouble(g -> g.distanceToSqr(p))).get();
                list.remove(far);
                free.add(far);
            }
            on.put(p.getUUID(), list);
        }
        for (LotrNpc g : free) {
            Player best = null;
            double bestScore = Double.MAX_VALUE;
            for (Player p : targets) {
                int n = on.getOrDefault(p.getUUID(), List.of()).size();
                double score = (n >= def.horde().maxPerTarget() ? 1000 : n * 6) + g.distanceTo(p);
                if (score < bestScore) {
                    bestScore = score;
                    best = p;
                }
            }
            if (best != null) {
                g.setTarget(best);
                on.computeIfAbsent(best.getUUID(), k -> new ArrayList<>()).add(g);
            }
        }
        // places round each player, starting from the side facing the boss (they drive you towards him)
        for (Player p : targets) {
            List<LotrNpc> list = on.getOrDefault(p.getUUID(), List.of());
            float base = (float) Math.atan2(p.getZ() - boss.getZ(), p.getX() - boss.getX());
            for (int i = 0; i < list.size(); i++) {
                slots.put(list.get(i).getUUID(), base + (float) (i * Math.PI * 2 / Math.max(1, list.size())));
            }
        }
    }

    /** Where round its player a horde goblin should be (an angle), or null to just run at them. */
    @Nullable
    Float slot(LotrNpc g) {
        return slots.get(g.getUUID());
    }

    boolean isClimbing(LotrNpc g) {
        for (Climber c : climbers) {
            if (c.npc == g) {
                return true;
            }
        }
        return fallen.containsKey(g.getUUID());
    }

    /** Points a goblin of the horde at the nearest player in the fight. */
    private void aimAtSomeone(LotrNpc g) {
        LivingEntity best = null;
        double bestD = Double.MAX_VALUE;
        for (UUID id : players) {
            if (level.getEntity(id) instanceof Player p && canTarget(p) && p.distanceTo(g) < bestD) {
                best = p;
                bestD = p.distanceTo(g);
            }
        }
        if (best != null) {
            g.setTarget(best);
        }
    }

    /** Whether a horde goblin belongs to this fight. */
    boolean ownsHorde(UUID id) {
        return horde.contains(id);
    }

    // ---------------------------------------------------------------- ending

    void finish(Outcome outcome) {
        if (ended) {
            return;
        }
        ended = true;
        releaseHeld(true);
        rings.clear();
        if (outcome == Outcome.KILLED) {
            say("death");
        } else if (outcome == Outcome.WIPED) {
            say("win");
        }
        bar.removeAllPlayers();
        AttributeInstance max = boss.getAttribute(Attributes.MAX_HEALTH);
        if (max != null && boss.isAlive()) {
            float frac = boss.getHealth() / Math.max(1, boss.getMaxHealth());
            max.removeModifier(HEALTH_ID);
            boss.setHealth(outcome == Outcome.WIPED ? boss.getMaxHealth() : Math.max(1, frac * boss.getMaxHealth()));
        } else if (max != null) {
            max.removeModifier(HEALTH_ID);
        }
        if (boss instanceof RiggedNpc r && boss.isAlive()) {
            r.stopAction();
        }
        boss.setTarget(null);
        for (LotrNpc g : horde()) {
            level.sendParticles(ParticleTypes.POOF, g.getX(), g.getY() + 1, g.getZ(), 6, 0.3, 0.5, 0.3, 0.02);
            g.discard();
        }
        horde.clear();
        climbers.clear();
        pending.clear();
        fallen.clear();
        slots.clear();
    }

    // ---------------------------------------------------------------- helpers

    /** One of his lines for a moment ({@code lines} in the data), to everyone in the fight. */
    private void say(String moment) {
        List<String> lines = def.lines().get(moment);
        if (lines == null || lines.isEmpty()) {
            return;
        }
        String line = lines.get(boss.getRandom().nextInt(lines.size()));
        Component msg = Component.literal("<").append(boss.getDisplayName()).append("> ").append(
                line.startsWith("lotr_port.") ? Component.translatable(line) : Component.literal(line));
        for (UUID id : players) {
            ServerPlayer p = level.getServer().getPlayerList().getPlayer(id);
            if (p != null) {
                p.sendSystemMessage(msg);
            }
        }
    }

    private float pause() {
        BossFightDef.Phase ph = def.phases().get(phase);
        return ph.pause() * ph.cooldown();
    }

    private float yawTo(Vec3 p) {
        return (float) Math.toDegrees(Math.atan2(-(p.x - boss.getX()), p.z - boss.getZ()));
    }

    private static double flat(Vec3 a, Vec3 b) {
        return Math.hypot(a.x - b.x, a.z - b.z);
    }

    private static SoundEvent sound(String id) {
        ResourceLocation rl = ResourceLocation.tryParse(id);
        SoundEvent s = rl == null ? null : BuiltInRegistries.SOUND_EVENT.get(rl);
        return s != null ? s : SoundEvent.createVariableRangeEvent(rl == null ? LotrPort.id("missing") : rl);
    }
}
