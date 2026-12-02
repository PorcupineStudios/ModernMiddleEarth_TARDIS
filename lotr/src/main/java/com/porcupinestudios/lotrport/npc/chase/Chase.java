package com.porcupinestudios.lotrport.npc.chase;

import com.porcupinestudios.lotrport.LotrPort;
import com.porcupinestudios.lotrport.npc.LotrNpc;
import com.porcupinestudios.lotrport.npc.behaviour.ArcherBehaviour;
import com.porcupinestudios.lotrport.npc.behaviour.RangedBehaviour;
import com.porcupinestudios.lotrport.npc.boss.BossFight;
import com.porcupinestudios.lotrport.npc.boss.BossFightDef;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.BlockParticleOption;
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
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;

/**
 * One running chase ({@link ChaseDef}): the players running (each with a bar of how near the way out is), the
 * goblins hunting them, the waves still to come out of the town, the climbers on the decks' edges. Started and
 * stopped through {@link Chases}; ticked by it.
 *
 * <p>The film's escape (feel only): goblins pour out ahead and behind, leap down from the levels above, swarm up over
 * the decks' edges from below, archers shoot from the walkways, and bridges ahead are hacked down so the way has to
 * change. Waves come quicker the longer it lasts; a goblin left far behind gives up and a fresh one comes out nearer.
 * It ends when every runner is out (a way out, or out of the delve), caught (dead) or gone (logged out), or when the
 * goblins lose the trail ({@code max_ticks}).
 */
public final class Chase {
    public enum Outcome { ESCAPED, CAUGHT, LOST, STOPPED }

    public enum RunnerState { RUNNING, ESCAPED, CAUGHT, LEFT }

    /** How a hunter came out: running out of a side way, onto a level above (it leaps down), up over a deck's edge. */
    public enum Style { RUN, DROP, CLIMB }

    /** Every chase hunter has it: no drops, no fall damage, gone if it loads with no chase. */
    public static final String TAG = "lotr_port:chase";

    static final class Runner {
        final UUID id;
        RunnerState state = RunnerState.RUNNING;
        Vec3 last;
        Vec3 heading;
        double startDist = -1;
        final ServerBossEvent bar;

        Runner(UUID id, ServerBossEvent bar) {
            this.id = id;
            this.bar = bar;
        }
    }

    private record Pending(long at, UUID runner, boolean ahead) {}

    /** A climber on a deck's edge: where it hangs, the deck's height, which way is in over the edge. */
    private static final class Climber {
        final LotrNpc npc;
        final Vec3 bottom;
        final double top;
        final Vec3 in;
        final BlockState face;
        final float phase;
        int ticks;
        boolean leapt;

        Climber(LotrNpc npc, Vec3 bottom, double top, Vec3 in, BlockState face, float phase) {
            this.npc = npc;
            this.bottom = bottom;
            this.top = top;
            this.in = in;
            this.face = face;
            this.phase = phase;
        }
    }

    private final ChaseDef def;
    private final ServerLevel level;
    private final ChaseArea area;
    private final String reason;
    private final Map<UUID, Runner> runners = new LinkedHashMap<>();
    private final Set<UUID> pursuers = new LinkedHashSet<>();
    private final Map<UUID, PursueGoal> goals = new HashMap<>();
    private final List<Pending> pending = new ArrayList<>();
    private final List<Climber> climbers = new ArrayList<>();
    private final Map<UUID, Long> farSince = new HashMap<>();
    private final Map<UUID, Style> styles = new HashMap<>();
    private long started;
    private long nextWave;
    private float interval;
    private int waves;
    private boolean ended;
    private Outcome outcome;

    Chase(ChaseDef def, ServerLevel level, ChaseArea area, String reason) {
        this.def = def;
        this.level = level;
        this.area = area;
        this.reason = reason;
    }

    // ---------------------------------------------------------------- reading

    public ChaseDef def() {
        return def;
    }

    public ServerLevel level() {
        return level;
    }

    public ChaseArea area() {
        return area;
    }

    public String reason() {
        return reason;
    }

    public boolean ended() {
        return ended;
    }

    @Nullable
    public Outcome outcome() {
        return outcome;
    }

    public int waves() {
        return waves;
    }

    public long ticks() {
        return level.getGameTime() - started;
    }

    /** Every player who has been in it, and how they stand. */
    public Map<UUID, RunnerState> runners() {
        Map<UUID, RunnerState> out = new LinkedHashMap<>();
        runners.forEach((id, r) -> out.put(id, r.state));
        return out;
    }

    /** The players running now (online). */
    public List<ServerPlayer> running() {
        List<ServerPlayer> out = new ArrayList<>();
        for (Runner r : runners.values()) {
            ServerPlayer p = r.state == RunnerState.RUNNING ? level.getServer().getPlayerList().getPlayer(r.id) : null;
            if (p != null) {
                out.add(p);
            }
        }
        return out;
    }

    public boolean isRunning(Player p) {
        Runner r = runners.get(p.getUUID());
        return r != null && r.state == RunnerState.RUNNING;
    }

    /** The goblins hunting now (alive and loaded). */
    public List<LotrNpc> pursuers() {
        List<LotrNpc> out = new ArrayList<>();
        for (UUID id : pursuers) {
            if (level.getEntity(id) instanceof LotrNpc g && g.isAlive()) {
                out.add(g);
            }
        }
        return out;
    }

    /** How a hunter came out (null: not one of this chase's). */
    @Nullable
    public Style style(LotrNpc g) {
        return styles.get(g.getUUID());
    }

    public boolean owns(UUID entity) {
        return pursuers.contains(entity);
    }

    /** The bar a runner sees, if they are in it. */
    public Optional<ServerBossEvent> bar(UUID player) {
        return Optional.ofNullable(runners.get(player)).map(r -> r.bar);
    }

    public boolean isClimbing(LotrNpc g) {
        return g.state(BossFight.CLIMB_STATE) > 0;
    }

    // ---------------------------------------------------------------- running

    void begin(List<ServerPlayer> players) {
        started = level.getGameTime();
        interval = def.pursuers().waveInterval();
        nextWave = started + def.pursuers().firstWave();
        for (ServerPlayer p : players) {
            join(p);
        }
        for (ServerPlayer p : running()) {
            play(level, def, "start", p.position(), 1f);
        }
        say("start", running());
    }

    /** Adds a player to the chase (or back into it); false if they are running already or can't be. */
    public boolean join(ServerPlayer p) {
        if (ended || !eligible(p)) {
            return false;
        }
        Runner r = runners.get(p.getUUID());
        if (r != null && r.state == RunnerState.RUNNING) {
            return false;
        }
        if (r == null) {
            Component title = def.barTitle().startsWith("lotr_port.") ? Component.translatable(def.barTitle())
                    : Component.literal(def.barTitle());
            BossEvent.BossBarColor color = BossEvent.BossBarColor.byName(def.bar());
            ServerBossEvent bar = new ServerBossEvent(title, color, BossEvent.BossBarOverlay.PROGRESS);
            bar.setPlayBossMusic(false);
            r = new Runner(p.getUUID(), bar);
            runners.put(p.getUUID(), r);
        }
        r.state = RunnerState.RUNNING;
        r.last = p.position();
        r.startDist = -1;
        r.bar.addPlayer(p);
        updateBar(r, p);
        return true;
    }

    static boolean eligible(Player p) {
        return p.isAlive() && !p.isSpectator() && !p.getAbilities().invulnerable;
    }

    void tick() {
        long now = level.getGameTime();
        for (Runner r : runners.values()) {
            if (r.state != RunnerState.RUNNING) {
                continue;
            }
            ServerPlayer p = level.getServer().getPlayerList().getPlayer(r.id);
            if (p == null || p.level() != level) {
                out(r, p, RunnerState.LEFT);
            } else if (!p.isAlive()) {
                out(r, p, RunnerState.CAUGHT);
            } else if (escaped(p)) {
                out(r, p, RunnerState.ESCAPED);
            } else if (now % 20 == 0) {
                Vec3 moved = p.position().subtract(r.last).multiply(1, 0, 1);
                if (moved.length() > 1.5) {
                    r.heading = moved.normalize();
                }
                r.last = p.position();
            }
        }
        if (now % 20 == 0) {
            joinNear();
        }
        if (runners.values().stream().noneMatch(r -> r.state == RunnerState.RUNNING)) {
            boolean anyOut = runners.values().stream().anyMatch(r -> r.state == RunnerState.ESCAPED);
            boolean anyCaught = runners.values().stream().anyMatch(r -> r.state == RunnerState.CAUGHT);
            Chases.end(this, anyOut ? Outcome.ESCAPED : anyCaught ? Outcome.CAUGHT : Outcome.STOPPED);
            return;
        }
        if (now - started > def.end().maxTicks()) {
            Chases.end(this, Outcome.LOST);
            return;
        }
        if (now >= nextWave) {
            wave();
        }
        tickPending(now);
        tickClimbers();
        if (now % 10 == 0) {
            assign();
            giveUp(now);
        }
        if (now % 5 == 0) {
            for (Runner r : runners.values()) {
                ServerPlayer p = level.getServer().getPlayerList().getPlayer(r.id);
                if (r.state == RunnerState.RUNNING && p != null) {
                    updateBar(r, p);
                }
            }
        }
    }

    /** Players in the town near a runner join (or come back into) the chase. */
    private void joinNear() {
        List<ServerPlayer> running = running();
        for (ServerPlayer p : level.players()) {
            if (isRunning(p) || !eligible(p) || !inChaseZone(p.blockPosition())
                    || Chases.of(p).filter(c -> c != this).isPresent()) {
                continue;
            }
            double r = def.start().joinRadius();
            if (running.stream().anyMatch(o -> o.distanceToSqr(p) < r * r)) {
                join(p);
            }
        }
    }

    private void out(Runner r, @Nullable ServerPlayer p, RunnerState state) {
        r.state = state;
        r.bar.removeAllPlayers();
        for (LotrNpc g : pursuers()) {
            if (g.getTarget() != null && g.getTarget().getUUID().equals(r.id)) {
                g.setTarget(null);
            }
        }
        if (p != null && state == RunnerState.ESCAPED) {
            play(level, def, "escape", p.position(), 1f);
            say("escape", List.of(p));
        } else if (p != null && state == RunnerState.CAUGHT) {
            say("caught", running());
        }
        NeoForge.EVENT_BUS.post(new ChaseEvent.RunnerOut(this, r.id, state));
        LotrPort.LOG.info("[chase] {} {} ({})", area.key(), state, p == null ? r.id : p.getGameProfile().getName());
    }

    /** Out: past a way out, or out of the delve. */
    public boolean escaped(Player p) {
        if (area.zoneAt(p.blockPosition()) == null) {
            return true;
        }
        double r = def.exitRadius();
        return area.exits().stream().anyMatch(e -> e.distanceToSqr(p.position()) < r * r);
    }

    public boolean inChaseZone(BlockPos pos) {
        String z = area.zoneAt(pos);
        return z != null && (def.zones().isEmpty() || def.zones().contains(z));
    }

    private void updateBar(Runner r, ServerPlayer p) {
        Optional<Vec3> exit = nearestExit(p.position());
        if (exit.isEmpty()) {
            r.bar.setProgress(1);
            return;
        }
        double d = exit.get().distanceTo(p.position());
        if (r.startDist < d) {
            r.startDist = Math.max(d, 1);
        }
        r.bar.setProgress((float) Mth.clamp(1 - d / r.startDist, 0, 1));
    }

    private Optional<Vec3> nearestExit(Vec3 from) {
        Vec3 best = null;
        for (Vec3 e : area.exits()) {
            if (best == null || e.distanceToSqr(from) < best.distanceToSqr(from)) {
                best = e;
            }
        }
        return Optional.ofNullable(best);
    }

    /** Which way a runner is going: as they move, else towards the nearest way out, else as they look. */
    private Vec3 heading(Runner r, ServerPlayer p) {
        if (r.heading != null) {
            return r.heading;
        }
        Optional<Vec3> exit = nearestExit(p.position());
        Vec3 to = exit.map(e -> e.subtract(p.position()).multiply(1, 0, 1)).orElse(Vec3.ZERO);
        if (to.lengthSqr() < 1) {
            to = p.getLookAngle().multiply(1, 0, 1);
        }
        return to.lengthSqr() < 1e-4 ? new Vec3(1, 0, 0) : to.normalize();
    }

    // ---------------------------------------------------------------- waves

    /** A wave now (it also sets when the next comes); how many goblins it brings out. */
    public int wave() {
        long now = level.getGameTime();
        List<ServerPlayer> running = running();
        ChaseDef.Pursuers pd = def.pursuers();
        waves++;
        interval = Math.max(pd.waveIntervalMin(), interval * pd.waveRamp());
        nextWave = now + Math.round(waves == 1 ? pd.waveInterval() : interval);
        if (running.isEmpty() || pd.npcs().isEmpty()) {
            return 0;
        }
        int n = running.size();
        int cap = pd.maxAlive() + pd.maxAlivePerPlayer() * (n - 1);
        int alive = pursuers().size();
        int want = Math.round(pd.waveBase() + pd.wavePerPlayer() * (n - 1) + pd.waveGrowth() * (waves - 1));
        int size = Math.max(0, Math.min(want, cap - alive - pending.size()));
        for (int i = 0; i < size; i++) {
            ServerPlayer p = running.get(i % n);
            long at = now + (pd.waveSpread() > 0 ? level.random.nextInt(pd.waveSpread()) : 0);
            pending.add(new Pending(at, p.getUUID(), level.random.nextFloat() < def.spawn().ahead()));
        }
        if (size > 0) {
            for (ServerPlayer p : running) {
                play(level, def, "wave", p.position().add(heading(runners.get(p.getUUID()), p).scale(12)), 1f);
            }
            if (level.random.nextInt(2) == 0) {
                say("wave", running);
            }
        }
        ChaseDef.Bridges b = def.bridges();
        if (b.chance() > 0 && level.random.nextFloat() < b.chance()
                && BridgeCuts.count(level, area.key()) < b.maxCut()) {
            cutBridge(running.get(level.random.nextInt(n)));
        }
        NeoForge.EVENT_BUS.post(new ChaseEvent.Wave(this, size));
        return size;
    }

    /** Hacks down a bridge ahead of a runner (the way they are going); false if there is none to cut. */
    public boolean cutBridge(ServerPlayer p) {
        Runner r = runners.get(p.getUUID());
        Vec3 dir = r == null ? null : heading(r, p);
        List<BlockPos> bridge = BridgeCuts.findAhead(level, p.position(), dir, def.bridges());
        if (bridge.isEmpty() || !BridgeCuts.cut(level, bridge, def.bridges(), area.key(), def)) {
            return false;
        }
        say("cut", running());
        return true;
    }

    private void tickPending(long now) {
        for (Iterator<Pending> it = pending.iterator(); it.hasNext(); ) {
            Pending pd = it.next();
            if (pd.at > now) {
                continue;
            }
            it.remove();
            ServerPlayer p = level.getServer().getPlayerList().getPlayer(pd.runner);
            if (p != null && isRunning(p)) {
                spawnFor(p, pd.ahead);
            }
        }
    }

    /** One hunter out near a runner, ahead of them or behind; null if no spot was found. */
    @Nullable
    public LotrNpc spawnFor(ServerPlayer p, boolean ahead) {
        Vec3 at = findSpot(p, ahead);
        if (at == null) {
            return null;
        }
        ResourceLocation type = pick();
        BlockPos feet = BlockPos.containing(at);
        if (at.y - p.getY() < def.spawn().dropMin() && level.random.nextFloat() < def.spawn().climb()) {
            for (Direction d : shuffled()) {
                LotrNpc g = climbAt(type, feet, d);
                if (g != null) {
                    return g;
                }
            }
        }
        return spawnAt(type, at);
    }

    private List<Direction> shuffled() {
        List<Direction> ds = new ArrayList<>(Direction.Plane.HORIZONTAL.stream().toList());
        java.util.Collections.shuffle(ds, new java.util.Random(level.random.nextLong()));
        return ds;
    }

    @Nullable
    private Vec3 findSpot(ServerPlayer p, boolean ahead) {
        ChaseDef.Spawn s = def.spawn();
        Runner r = runners.get(p.getUUID());
        Vec3 h = r == null ? p.getLookAngle() : heading(r, p);
        double base = Math.atan2(h.z, h.x) + (ahead ? 0 : Math.PI);
        Vec3 fallback = null;
        for (int t = 0; t < s.tries(); t++) {
            double a = base + level.random.nextGaussian() * s.spread();
            double d = s.minDistance() + level.random.nextDouble() * Math.max(0, s.maxDistance() - s.minDistance());
            int x = Mth.floor(p.getX() + Math.cos(a) * d);
            int z = Mth.floor(p.getZ() + Math.sin(a) * d);
            int y = Mth.floor(p.getY()) + s.height() - level.random.nextInt(2 * s.height() + 1);
            BlockPos floor = floorBelow(new BlockPos(x, y, z), 2 * s.height() + 1);
            if (floor == null || !inChaseZone(floor)) {
                continue;
            }
            Vec3 at = Vec3.atBottomCenterOf(floor);
            if (at.distanceToSqr(p.position()) < s.minDistance() * s.minDistance() * 0.5) {
                continue;
            }
            if (!seen(p, at)) {
                return at;
            }
            if (fallback == null) {
                fallback = at;
            }
        }
        return fallback;
    }

    /** The first standing place at or below {@code from} (air for two, a sturdy floor), within {@code depth}. */
    @Nullable
    BlockPos floorBelow(BlockPos from, int depth) {
        BlockPos.MutableBlockPos p = from.mutable();
        for (int k = 0; k < depth; k++, p.move(Direction.DOWN)) {
            if (!level.hasChunkAt(p)) {
                return null;
            }
            if (open(p) && open(p.above()) && level.getBlockState(p.below()).isFaceSturdy(level, p.below(),
                    Direction.UP)) {
                return p.immutable();
            }
        }
        return null;
    }

    private boolean open(BlockPos p) {
        return level.getBlockState(p).getCollisionShape(level, p).isEmpty() && level.getFluidState(p).isEmpty();
    }

    private boolean seen(Player p, Vec3 at) {
        return level.clip(new ClipContext(p.getEyePosition(), at.add(0, 1.5, 0), ClipContext.Block.COLLIDER,
                ClipContext.Fluid.NONE, p)).getType() == HitResult.Type.MISS;
    }

    private ResourceLocation pick() {
        List<BossFightDef.Weighted> npcs = def.pursuers().npcs();
        int total = 0;
        for (BossFightDef.Weighted w : npcs) {
            total += Math.max(0, w.weight());
        }
        int r = level.random.nextInt(Math.max(1, total));
        for (BossFightDef.Weighted w : npcs) {
            r -= Math.max(0, w.weight());
            if (r < 0) {
                return w.npc();
            }
        }
        return npcs.get(0).npc();
    }

    /** A hunter out at a spot (running, or a drop when it is over the runners). */
    @Nullable
    public LotrNpc spawnAt(ResourceLocation type, Vec3 at) {
        LotrNpc g = make(type, at);
        if (g == null) {
            return null;
        }
        boolean above = running().stream().anyMatch(p -> at.y - p.getY() >= def.spawn().dropMin());
        add(g, above ? Style.DROP : Style.RUN);
        // out of a side way with a yell
        if (level.random.nextInt(3) == 0) {
            play(level, def, "shout", at, 1.1f + level.random.nextFloat() * 0.3f);
        }
        return g;
    }

    /**
     * A hunter climbing up over a deck's edge: the deck is the floor at {@code feet}; it comes up the side {@code
     * side} of it, from as far down as {@code climb_depth} (there must be at least 3 blocks of drop). Null if that
     * side is no edge.
     */
    @Nullable
    public LotrNpc climbAt(ResourceLocation type, BlockPos feet, Direction side) {
        BlockPos n = feet.relative(side);
        if (!level.hasChunkAt(n) || !open(n) || !open(n.above())) {
            return null;
        }
        int depth = 0;
        for (int k = 1; k <= def.spawn().climbDepth(); k++) {
            if (!open(n.below(k))) {
                break;
            }
            depth = k;
        }
        if (depth < 3) {
            return null;
        }
        Vec3 in = Vec3.atLowerCornerOf(side.getOpposite().getNormal());
        Vec3 bottom = new Vec3(n.getX() + 0.5 + in.x * 0.25, n.getY() - depth, n.getZ() + 0.5 + in.z * 0.25);
        LotrNpc g = make(type, bottom);
        if (g == null) {
            return null;
        }
        g.setNoGravity(true);
        float yaw = (float) Math.toDegrees(Math.atan2(-in.x, in.z));
        g.moveTo(bottom.x, bottom.y, bottom.z, yaw, 0);
        g.setYHeadRot(yaw);
        g.setYBodyRot(yaw);
        g.setState(BossFight.CLIMB_STATE, 1);
        climbers.add(new Climber(g, bottom, feet.getY(), in, level.getBlockState(feet.below()),
                level.random.nextFloat() * 6));
        add(g, Style.CLIMB);
        return g;
    }

    @Nullable
    private LotrNpc make(ResourceLocation type, Vec3 at) {
        Optional<LotrNpc> made = LotrNpc.create(level, type, at.x, at.y, at.z, level.random);
        if (made.isEmpty()) {
            return null;
        }
        LotrNpc g = made.get();
        g.addTag(TAG);
        AttributeInstance follow = g.getAttribute(Attributes.FOLLOW_RANGE);
        if (follow != null && follow.getBaseValue() < def.pursuit().followRange()) {
            follow.setBaseValue(def.pursuit().followRange());
        }
        return g;
    }

    private void add(LotrNpc g, Style style) {
        level.addFreshEntity(g);
        pursuers.add(g.getUUID());
        styles.put(g.getUUID(), style);
        if (g.behaviours().stream().noneMatch(b -> b instanceof ArcherBehaviour || b instanceof RangedBehaviour)) {
            PursueGoal goal = new PursueGoal(this, g);
            g.goals().addGoal(0, goal); // archers keep their own way: they stop and shoot from where they are
            goals.put(g.getUUID(), goal);
        }
        aim(g);
    }

    /** Points a hunter at the runner with fewest on them, nearest first. */
    private void aim(LotrNpc g) {
        List<ServerPlayer> running = running();
        Map<UUID, Integer> load = new HashMap<>();
        for (LotrNpc o : pursuers()) {
            if (o != g && o.getTarget() != null) {
                load.merge(o.getTarget().getUUID(), 1, Integer::sum);
            }
        }
        ServerPlayer best = best(g, running, load);
        if (best != null) {
            g.setTarget(best);
        }
    }

    @Nullable
    private ServerPlayer best(LotrNpc g, List<ServerPlayer> running, Map<UUID, Integer> load) {
        ServerPlayer best = null;
        double bestScore = Double.MAX_VALUE;
        for (ServerPlayer p : running) {
            int l = load.getOrDefault(p.getUUID(), 0);
            double score = g.distanceTo(p) + 6 * l + (l >= def.pursuit().maxPerTarget() ? 1000 : 0);
            if (score < bestScore) {
                bestScore = score;
                best = p;
            }
        }
        return best;
    }

    /** Spreads the hunters over the runners (fewest first, nearest first, at most {@code max_per_target}). */
    private void assign() {
        List<ServerPlayer> running = running();
        if (running.isEmpty()) {
            return;
        }
        List<LotrNpc> all = pursuers();
        all.sort(java.util.Comparator.comparingDouble(g -> running.stream().mapToDouble(g::distanceToSqr).min()
                .orElse(0)));
        Map<UUID, Integer> load = new HashMap<>();
        for (LotrNpc g : all) {
            ServerPlayer best = best(g, running, load);
            if (best != null) {
                if (g.getTarget() != best) {
                    g.setTarget(best);
                }
                load.merge(best.getUUID(), 1, Integer::sum);
            }
        }
    }

    /** A hunter left far behind every runner gives up, once nobody can see it go, so a nearer one can come out. */
    private void giveUp(long now) {
        List<ServerPlayer> running = running();
        double lose = def.pursuit().loseDistance();
        for (LotrNpc g : pursuers()) {
            double d = running.stream().mapToDouble(g::distanceTo).min().orElse(Double.MAX_VALUE);
            if (d < lose) {
                farSince.remove(g.getUUID());
                continue;
            }
            long since = farSince.computeIfAbsent(g.getUUID(), k -> now);
            if (now - since >= def.pursuit().loseTicks()
                    && level.players().stream().noneMatch(p -> p.distanceTo(g) < 48 && seen(p, g.position()))) {
                forget(g);
                g.discard();
            }
        }
        pursuers.removeIf(id -> !(level.getEntity(id) instanceof LivingEntity l) || !l.isAlive());
    }

    private void forget(LotrNpc g) {
        pursuers.remove(g.getUUID());
        farSince.remove(g.getUUID());
        PursueGoal goal = goals.remove(g.getUUID());
        if (goal != null) {
            g.goals().removeGoal(goal);
        }
    }

    // ---------------------------------------------------------------- climbers

    private void tickClimbers() {
        ChaseDef.Spawn s = def.spawn();
        for (Iterator<Climber> it = climbers.iterator(); it.hasNext(); ) {
            Climber c = it.next();
            LotrNpc g = c.npc;
            c.ticks++;
            if (!g.isAlive() || g.isRemoved()) {
                it.remove();
                continue;
            }
            if (!c.leapt) {
                if (g.hurtTime > 0 && c.ticks > 2) { // hit on the edge: it loses its grip and drops
                    g.setNoGravity(false);
                    g.setState(BossFight.CLIMB_STATE, 0);
                    g.setDeltaMovement(c.in.scale(-0.25).add(0, 0.1, 0));
                    it.remove();
                    continue;
                }
                // hand over hand in lurches, swaying, dust off the deck's edge
                float pull = Math.max(0, Mth.sin(c.ticks * 0.45f + c.phase));
                double sway = Mth.sin(c.ticks * 0.225f + c.phase) * 0.06;
                Vec3 side = new Vec3(-c.in.z, 0, c.in.x).scale(sway);
                double y = Math.min(c.top, g.getY() + s.climbSpeed() * 1.6 * pull + 0.02);
                g.getNavigation().stop();
                g.setPos(c.bottom.x + side.x, y, c.bottom.z + side.z);
                g.setDeltaMovement(0, 0, 0);
                if (c.ticks % 7 == 0 && !c.face.isAir()) {
                    level.sendParticles(new BlockParticleOption(ParticleTypes.FALLING_DUST, c.face),
                            g.getX() + c.in.x * 0.4, g.getY() + 1.6, g.getZ() + c.in.z * 0.4, 2, 0.2, 0.1, 0.2, 0);
                }
                if (y >= c.top || c.ticks > 400) { // over the edge
                    c.leapt = true;
                    g.setNoGravity(false);
                    g.setState(BossFight.CLIMB_STATE, 0);
                    Vec3 in = c.in.scale(s.leap());
                    g.setPos(g.getX(), c.top + 0.05, g.getZ());
                    g.setDeltaMovement(in.x, 0.42, in.z);
                    g.hurtMarked = true;
                    play(level, def, "shout", g.position(), 1.2f);
                }
            } else if (g.onGround() || c.ticks > 600) {
                aim(g);
                it.remove();
            }
        }
    }

    // ---------------------------------------------------------------- ending

    void finish(Outcome how) {
        ended = true;
        outcome = how;
        for (Runner r : runners.values()) {
            r.bar.removeAllPlayers();
        }
        pending.clear();
        for (Climber c : climbers) {
            c.npc.setNoGravity(false);
            c.npc.setState(BossFight.CLIMB_STATE, 0);
        }
        climbers.clear();
        double keep = def.end().keepRange();
        for (LotrNpc g : pursuers()) {
            PursueGoal goal = goals.get(g.getUUID());
            if (goal != null) {
                g.goals().removeGoal(goal);
            }
            boolean near = level.players().stream().anyMatch(p -> !p.isSpectator() && p.distanceTo(g) < keep);
            if (!near || how == Outcome.STOPPED) {
                g.discard();
            } else if (g.getTarget() instanceof Player p && !isRunning(p)) {
                g.setTarget(null);
            }
        }
        goals.clear();
        pursuers.clear();
        farSince.clear();
    }

    // ---------------------------------------------------------------- helpers

    private void say(String moment, List<ServerPlayer> to) {
        List<String> lines = def.lines().get(moment);
        if (lines == null || lines.isEmpty() || to.isEmpty()) {
            return;
        }
        String line = lines.get(level.random.nextInt(lines.size()));
        Component msg = line.startsWith("lotr_port.") ? Component.translatable(line) : Component.literal(line);
        for (ServerPlayer p : to) {
            p.displayClientMessage(msg, true);
        }
    }

    /** The sound a chase has for a moment ({@code sounds} in its data), at a place. */
    static void play(ServerLevel level, ChaseDef def, String moment, Vec3 at, float pitch) {
        String id = def.sounds().get(moment);
        ResourceLocation rl = id == null ? null : ResourceLocation.tryParse(id);
        if (rl == null) {
            return;
        }
        SoundEvent s = BuiltInRegistries.SOUND_EVENT.getOptional(rl)
                .orElseGet(() -> SoundEvent.createVariableRangeEvent(rl));
        level.playSound(null, at.x, at.y, at.z, s, SoundSource.HOSTILE, 2f, pitch);
    }
}
