package com.porcupinestudios.tardisengine.world;

import com.porcupinestudios.tardisengine.EngineData;
import com.porcupinestudios.tardisengine.EngineRegistry;
import com.porcupinestudios.tardisengine.block.EnginePipe;
import com.porcupinestudios.tardisengine.block.FaceBlock;
import com.porcupinestudios.tardisengine.block.HatchBlock;
import com.porcupinestudios.tardisengine.block.HatchBlockEntity;
import com.porcupinestudios.tardisengine.block.Parts;
import com.porcupinestudios.tardisengine.block.SensorBlockEntity;
import com.porcupinestudios.tardisengine.block.ShellBlock;
import com.porcupinestudios.tardisengine.sim.Fluid;
import com.porcupinestudios.tardisengine.sim.Node;
import com.porcupinestudios.tardisengine.sim.Sim;
import it.unimi.dsi.fastutil.longs.Long2DoubleOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongArrayFIFOQueue;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.energy.IEnergyStorage;

/**
 * Every engine of a world. It finds the tanks and pipe lines from the blocks (only when something changed), runs the
 * physics ({@link Sim}) every tick, and shows the result in the blocks. Where chunks aren't loaded, time stands still.
 */
public final class EngineWorld extends SavedData {
    private static final int DATA_VERSION = 1;
    private static final double DT = 0.05;
    private static final Direction[] DIRS = Direction.values();

    private ServerLevel level;
    private final LongOpenHashSet parts = new LongOpenHashSet();
    private final Long2ObjectOpenHashMap<Node> pipes = new Long2ObjectOpenHashMap<>();
    private List<Tank> tanks = new ArrayList<>();
    private boolean dirty = true;
    private int dataVersion = -1;

    // found by rebuild()
    private Sim sim = new Sim(Map.of());
    private final Long2ObjectOpenHashMap<Tank> byCell = new Long2ObjectOpenHashMap<>();
    private final Map<Node, Object> owners = new IdentityHashMap<>();
    private final LongArrayList sensors = new LongArrayList();
    private final LongArrayList taps = new LongArrayList();
    private final LongArrayList hatches = new LongArrayList();
    private final Long2DoubleOpenHashMap lampPower = new Long2DoubleOpenHashMap();
    private final List<Node> bursting = new ArrayList<>();
    private int lampTicks;

    private EngineWorld() {
    }

    public static EngineWorld get(ServerLevel level) {
        EngineWorld w = level.getDataStorage().computeIfAbsent(new Factory<>(EngineWorld::new, EngineWorld::read,
                DataFixTypes.LEVEL), "tardis_engine");
        w.level = level;
        return w;
    }

    public void changed() {
        dirty = true;
    }

    public void add(BlockPos pos) {
        parts.add(pos.asLong());
        dirty = true;
        setDirty();
    }

    public void remove(BlockPos pos) {
        parts.remove(pos.asLong());
        Node n = pipes.remove(pos.asLong());
        if (n != null) {
            spill(n, pos);
        }
        dirty = true;
        setDirty();
    }

    /** The tank behind a wall, looking in from a side; or any tank the wall belongs to. */
    public Tank tankAt(BlockPos wall, Direction inward) {
        rebuildIfNeeded();
        if (inward != null) {
            Tank t = byCell.get(wall.relative(inward).asLong());
            if (t != null) {
                return t;
            }
        }
        for (Direction d : DIRS) {
            Tank t = byCell.get(wall.relative(d).asLong());
            if (t != null) {
                return t;
            }
        }
        return null;
    }

    /** What a block holds: its own fluids for a pipe, the tank's for a wall. */
    public Node nodeAt(BlockPos pos, Direction inward) {
        rebuildIfNeeded();
        Node n = pipes.get(pos.asLong());
        if (n != null) {
            return n;
        }
        Tank t = byCell.get(pos.asLong());
        if (t == null && level.getBlockState(pos).getBlock() instanceof ShellBlock) {
            t = tankAt(pos, inward);
        }
        return t == null ? null : t.node;
    }

    public Sim sim() {
        rebuildIfNeeded();
        return sim;
    }

    // ------------------------------------------------------------------ every tick

    public void tick() {
        if (parts.isEmpty()) {
            return;
        }
        rebuildIfNeeded();
        long time = level.getGameTime();
        sim.step(DT);
        burst();
        for (long p : taps) {
            tap(BlockPos.of(p));
        }
        lampTicks++;
        if (time % 10 == 0) {
            show();
            setDirty();
        }
        if (time % 20 == 0) {
            shocks();
        }
    }

    private void rebuildIfNeeded() {
        if (dirty || dataVersion != EngineData.version) {
            dirty = false;
            dataVersion = EngineData.version;
            rebuild();
        }
    }

    private boolean loaded(long p) {
        return level.isLoaded(BlockPos.of(p));
    }

    private void rebuild() {
        sim = new Sim(EngineData.fluids);
        sim.onBurst = bursting::add;
        sensors.clear();
        taps.clear();
        hatches.clear();
        owners.clear();
        List<BlockPos> shell = new ArrayList<>();
        for (long p : parts.toLongArray()) {
            if (!loaded(p)) {
                continue;
            }
            BlockPos pos = BlockPos.of(p);
            BlockState s = level.getBlockState(pos);
            if (s.getBlock() instanceof EnginePipe) {
                Node n = pipes.computeIfAbsent(p, k -> new Node());
                EngineData.Part d = EngineData.part(s);
                n.bottom = pos.getY();
                n.volume = Math.max(0.05, EngineData.num("tank", "buckets_per_pipe"));
                n.metal = Math.max(0.02, d.metal());
                n.strength = d.strength();
                n.area = 0.5;
                n.leak = s.getValue(Parts.BROKEN) ? 2 : d.leak();
                n.catchesGunk = d.catches();
                known(n);
                sim.nodes.add(n);
                owners.put(n, pos);
            } else if (s.getBlock() instanceof ShellBlock) {
                shell.add(pos);
                if (s.getBlock() instanceof HatchBlock) {
                    hatches.add(p);
                }
            } else if (s.getBlock() instanceof FaceBlock.Sensor) {
                sensors.add(p);
            } else if (s.getBlock() instanceof FaceBlock.Tap) {
                taps.add(p);
            } else {
                parts.remove(p); // replaced without the block being told (a structure, a command)
                pipes.remove(p);
            }
        }
        findTanks(shell);
        for (Long2ObjectMap.Entry<Node> e : pipes.long2ObjectEntrySet()) {
            if (loaded(e.getLongKey())) {
                joinPipe(BlockPos.of(e.getLongKey()), e.getValue());
            }
        }
        for (Tank t : tanks) {
            wallHeat(t);
        }
    }

    /** A fluid that a data pack took away is dropped instead of stopping the game. */
    private void known(Node n) {
        n.fluids.keySet().removeIf(k -> !sim.knows(k));
    }

    private void findTanks(List<BlockPos> shell) {
        List<Tank> old = tanks;
        List<Tank> found = new ArrayList<>();
        byCell.clear();
        LongOpenHashSet seen = new LongOpenHashSet();
        int largest = (int) EngineData.num("tank", "largest");
        for (BlockPos w : shell) {
            for (Direction d : DIRS) {
                BlockPos start = w.relative(d);
                if (!seen.contains(start.asLong()) && !boundary(level.getBlockState(start))) {
                    Tank t = fill(start, largest, seen);
                    if (t != null) {
                        found.add(t);
                        t.cells.forEach(c -> byCell.put(c, t));
                    }
                }
            }
        }
        List<Tank> kept = new ArrayList<>();
        for (Tank o : old) {
            boolean here = true;
            for (long c : o.cells) {
                here &= loaded(c);
            }
            if (!here) {
                // part of it is far away: it waits, unchanged
                kept.add(o);
                found.removeIf(t -> {
                    boolean same = t.touches(o);
                    if (same) {
                        t.cells.forEach(byCell::remove);
                    }
                    return same;
                });
                continue;
            }
            Tank now = null;
            for (Tank t : found) {
                if (t.touches(o)) {
                    now = t;
                    break;
                }
            }
            if (now == null) {
                spill(o.node, o.middle());
            } else if (now.node.total() <= 0 && now.node.crust <= 0) {
                now.node = o.node;
                now.before = o.before;
            } else {
                // two tanks became one
                Node a = now.node;
                o.node.fluids.forEach((k, v) -> sim.add(a, k, v.liquid, v.gas, o.node.temperature, v.mark));
                a.crust += o.node.crust;
                a.loose += o.node.loose;
            }
        }
        for (Tank t : found) {
            measure(t);
            known(t.node);
            sim.nodes.add(t.node);
            owners.put(t.node, t);
        }
        kept.addAll(found);
        tanks = kept;
    }

    private static boolean boundary(BlockState s) {
        return s.getBlock() instanceof ShellBlock || s.getBlock() instanceof EnginePipe;
    }

    private Tank fill(BlockPos start, int largest, LongOpenHashSet seen) {
        LongOpenHashSet cells = new LongOpenHashSet();
        LongArrayFIFOQueue todo = new LongArrayFIFOQueue();
        LongOpenHashSet walls = new LongOpenHashSet();
        cells.add(start.asLong());
        todo.enqueue(start.asLong());
        boolean closed = true;
        int walled = 0;
        int piped = 0;
        while (!todo.isEmpty() && closed) {
            BlockPos p = BlockPos.of(todo.dequeueLong());
            for (Direction d : DIRS) {
                BlockPos o = p.relative(d);
                long k = o.asLong();
                if (cells.contains(k)) {
                    continue;
                }
                if (!level.isLoaded(o) || cells.size() >= largest || seen.contains(k)) {
                    closed = false;
                    break;
                }
                BlockState s = level.getBlockState(o);
                if (s.getBlock() instanceof ShellBlock) {
                    walls.add(k);
                    walled++;
                } else if (s.getBlock() instanceof EnginePipe) {
                    piped++;
                } else {
                    cells.add(k);
                    todo.enqueue(k);
                }
            }
        }
        seen.addAll(cells);
        // a gap between pipes isn't a tank
        if (!closed || walled == 0 || walled < piped && walls.size() < 6) {
            return null;
        }
        Tank t = new Tank(cells);
        t.walls.addAll(walls);
        for (long c : cells) {
            BlockPos at = BlockPos.of(c);
            for (BlockPos o : BlockPos.betweenClosed(at.offset(-1, -1, -1), at.offset(1, 1, 1))) {
                if (!walls.contains(o.asLong()) && level.isLoaded(o) && level.getBlockState(o).getBlock() instanceof ShellBlock) {
                    t.frame.add(o.asLong());
                }
            }
        }
        return t;
    }

    /** What its shape and its walls make of a tank. */
    private void measure(Tank t) {
        int low = Integer.MAX_VALUE;
        int high = Integer.MIN_VALUE;
        int space = 0;
        for (long c : t.cells) {
            low = Math.min(low, BlockPos.getY(c));
            high = Math.max(high, BlockPos.getY(c));
            // a hot block in the tank takes up room
            space += level.getBlockState(BlockPos.of(c)).canBeReplaced() ? 1 : 0;
        }
        Node n = t.node;
        n.bottom = low;
        n.height = high - low + 1;
        n.volume = Math.max(1, space * EngineData.num("tank", "buckets_per_block"));
        n.metal = 0;
        n.strength = Double.MAX_VALUE;
        n.leak = 0;
        n.area = Math.max(1, t.walls.size());
        t.shock = Double.MAX_VALUE;
        for (long w : t.walls) {
            BlockState s = level.getBlockState(BlockPos.of(w));
            EngineData.Part d = EngineData.part(s);
            n.metal += d.metal();
            n.strength = Math.min(n.strength, d.strength());
            t.shock = Math.min(t.shock, d.shock());
            if (s.getValue(Parts.BROKEN) || s.hasProperty(BlockStateProperties.OPEN) && s.getValue(BlockStateProperties.OPEN)) {
                n.leak = 2;
            }
        }
    }

    // ------------------------------------------------------------------ joints and touching faces

    private void joinPipe(BlockPos pos, Node n) {
        BlockState s = level.getBlockState(pos);
        double own = EngineData.part(s).conduct();
        for (Direction d : DIRS) {
            BlockPos o = pos.relative(d);
            BlockState other = level.getBlockState(o);
            boolean joined = s.getValue(Parts.side(d));
            Node pipe = pipes.get(o.asLong());
            if (pipe != null && other.getBlock() instanceof EnginePipe) {
                if (d.getAxisDirection() == Direction.AxisDirection.POSITIVE) {
                    if (joined) {
                        flow(n, pipe, pos, s, o, other, d, pos.getY() + (d == Direction.UP ? 1 : 0));
                    }
                    sim.heats.add(new Sim.Heat(n, pipe, both(own, EngineData.part(other).conduct())));
                }
                continue;
            }
            Tank inside = byCell.get(o.asLong());
            if (inside != null) {
                // a tube in the tank, or the end of a pipe that sits in the wall: it is sealed, only heat passes
                Sim.Heat h = new Sim.Heat(n, inside.node, own);
                h.wetY = o.getY() + 0.5;
                sim.heats.add(h);
            } else if (other.getBlock() instanceof ShellBlock) {
                Tank behind = byCell.get(o.relative(d).asLong());
                if (behind != null) {
                    sim.heats.add(new Sim.Heat(n, behind.node, both(own, EngineData.part(other).conduct())));
                    if (joined) {
                        double y = d == Direction.DOWN ? pos.getY() : d == Direction.UP ? pos.getY() + 1 : pos.getY();
                        // the opening goes through the wall, so its height is where it comes out
                        y = d == Direction.UP ? behind.node.bottom : d == Direction.DOWN ? o.getY() : y;
                        flow(n, behind.node, pos, s, null, null, d, y);
                    }
                }
            } else if (!s.getValue(EnginePipe.COLLAR)) {
                outside(n, other, d, own, 1);
            }
        }
    }

    private void flow(Node a, Node b, BlockPos pa, BlockState sa, BlockPos pb, BlockState sb, Direction d, double y) {
        Sim.Flow f = new Sim.Flow(a, b, y);
        f.open = Math.min(opening(sa, a), sb == null ? 1 : opening(sb, b));
        pump(f, sa, d, true);
        if (sb != null) {
            pump(f, sb, d, false);
        }
        sim.flows.add(f);
    }

    /** A pump pushes on its outlet and pulls on its inlet; half each, so two joints make one pump. */
    private static void pump(Sim.Flow f, BlockState s, Direction aToB, boolean isA) {
        if (!(s.getBlock() instanceof EnginePipe p) || p.kind != EnginePipe.Kind.PUMP) {
            return;
        }
        if (s.getValue(EnginePipe.POWERED)) {
            double half = EngineData.part(s).push() / 2;
            f.push += s.getValue(EnginePipe.FACING) == aToB ? half : -half;
        }
    }

    private static double opening(BlockState s, Node n) {
        if (!EnginePipe.isOpen(s)) {
            return 0;
        }
        boolean filter = s.getBlock() instanceof EnginePipe p && p.kind == EnginePipe.Kind.FILTER;
        double clog = EngineData.num("gunk", filter ? "clogs_filter" : "clogs_pipe");
        return clog <= 0 ? 1 : Math.clamp(1 - n.crust / clog, 0.02, 1);
    }

    private static double both(double a, double b) {
        return a <= 0 || b <= 0 ? 0 : 1 / (1 / a + 1 / b);
    }

    /** A face that touches something that isn't a pipe or a tank: a hot block, insulation, air. */
    private void outside(Node n, BlockState other, Direction d, double own, double faces) {
        EngineData.Source hot = EngineData.sourceOf(other);
        if (hot != null) {
            sim.heats.add(new Sim.Heat(n, hot.temperature(), both(own, hot.conduct()) * faces));
            return;
        }
        double air = other.is(EngineRegistry.INSULATION.get()) ? EngineData.num("air", "covered")
                : other.canBeReplaced() || !other.canOcclude() ? EngineData.num("air", "bare") : EngineData.num("air", "blocked");
        sim.heats.add(new Sim.Heat(n, Sim.ROOM, both(own, air) * faces));
    }

    private void wallHeat(Tank t) {
        boolean here = true;
        for (long c : t.cells) {
            here &= loaded(c);
        }
        t.node.frozen = !here;
        if (!here) {
            return;
        }
        for (long w : t.walls) {
            BlockPos pos = BlockPos.of(w);
            double own = EngineData.part(level.getBlockState(pos)).conduct();
            for (Direction d : DIRS) {
                // only through the wall, straight out
                if (!t.cells.contains(pos.relative(d.getOpposite()).asLong())) {
                    continue;
                }
                BlockPos o = pos.relative(d);
                BlockState other = level.getBlockState(o);
                Tank next = byCell.get(o.asLong());
                if (next != null && next != t) {
                    if (d.getAxisDirection() == Direction.AxisDirection.POSITIVE) {
                        sim.heats.add(new Sim.Heat(t.node, next.node, own));
                    }
                } else if (next == null && !(other.getBlock() instanceof EnginePipe)) {
                    outside(t.node, other, d, own, 1);
                }
            }
        }
        // a hot block inside the tank
        for (long c : t.cells) {
            BlockPos pos = BlockPos.of(c);
            EngineData.Source hot = EngineData.sourceOf(level.getBlockState(pos));
            if (hot != null) {
                sim.heats.add(new Sim.Heat(t.node, hot.temperature(), hot.conduct() * 6));
            }
        }
    }

    // ------------------------------------------------------------------ things going wrong

    private void burst() {
        for (Node n : bursting) {
            Object o = owners.get(n);
            if (o instanceof BlockPos pos) {
                fail(n, pos);
            } else if (o instanceof Tank t) {
                fail(n, weakest(t));
            }
        }
        bursting.clear();
    }

    /** The same cause always breaks the same piece: the weakest wall, and of those the highest in the middle. */
    private BlockPos weakest(Tank t) {
        BlockPos middle = t.middle();
        BlockPos best = null;
        double worst = Double.MAX_VALUE;
        for (long w : t.walls) {
            BlockPos p = BlockPos.of(w);
            double v = EngineData.part(level.getBlockState(p)).strength() * 1000 - p.getY() * 10
                    + Math.abs(p.getX() - middle.getX()) + Math.abs(p.getZ() - middle.getZ());
            if (v < worst) {
                worst = v;
                best = p;
            }
        }
        return best == null ? middle : best;
    }

    private void fail(Node n, BlockPos pos) {
        BlockState s = level.getBlockState(pos);
        if (!s.hasProperty(Parts.BROKEN) || s.getValue(Parts.BROKEN)) {
            return;
        }
        level.setBlockAndUpdate(pos, s.setValue(Parts.BROKEN, true));
        n.leak = 2;
        blast(n, pos);
        dirty = true;
    }

    private void blast(Node n, BlockPos pos) {
        double x = pos.getX() + 0.5;
        double y = pos.getY() + 0.5;
        double z = pos.getZ() + 0.5;
        level.playSound(null, pos, SoundEvents.GENERIC_EXPLODE.value(), SoundSource.BLOCKS, (float) Math.min(2, 0.4 + n.pressure / 15), 1.3f);
        level.sendParticles(ParticleTypes.CLOUD, x, y, z, 40, 0.6, 0.6, 0.6, 0.12);
        if (n.pressure > 1 || n.temperature > 60) {
            level.sendParticles(ParticleTypes.EXPLOSION, x, y, z, 2, 0.4, 0.4, 0.4, 0);
            float hurt = (float) Math.min(16, n.pressure * 0.3 + Math.max(0, n.temperature - 60) / 100);
            for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, new AABB(pos).inflate(3))) {
                e.hurt(level.damageSources().explosion(null, null), hurt);
            }
        }
    }

    private void spill(Node n, BlockPos pos) {
        if (n.total() > 0.05) {
            n.pressure = sim.knows("water") ? sim.pressure(n) : 0;
            blast(n, pos);
        }
    }

    /** Cold liquid on hot walls cracks them. */
    private void shocks() {
        for (Tank t : tanks) {
            double now = t.node.temperature;
            if (!t.node.frozen && t.before - now > t.shock && t.before > 200) {
                fail(t.node, weakest(t));
            }
            t.before = now;
        }
    }

    /** Opening a hatch on a tank that is in use. True: it ruptured. */
    public boolean ruptureIfUsed(BlockPos hatch) {
        Tank t = tankAt(hatch, null);
        if (t == null || t.node.pressure <= EngineData.num("tank", "hatch_pressure")
                && t.node.total() <= EngineData.num("tank", "hatch_contents")) {
            return false;
        }
        fail(t.node, hatch);
        return true;
    }

    // ------------------------------------------------------------------ by hand

    /** Null when the load can go in, or the reason why not. */
    public String loadProblem(BlockPos hatch, EngineData.Load load) {
        Tank t = tankAt(hatch, null);
        BlockState s = level.getBlockState(hatch);
        if (t == null) {
            return "no_tank";
        }
        if (s.getValue(BlockStateProperties.OPEN)) {
            return "open";
        }
        if (t.node.pressure > EngineData.num("tank", "load_pressure")) {
            return "pressure";
        }
        return t.node.liquid() + load.buckets() > t.node.volume * 0.97 ? "full" : null;
    }

    public String load(BlockPos hatch, EngineData.Load load) {
        String problem = loadProblem(hatch, load);
        if (problem == null && sim.knows(load.fluid())) {
            sim.add(tankAt(hatch, null).node, load.fluid(), load.buckets(), 0, load.temperature(), 0);
            setDirty();
        }
        return problem;
    }

    /** One stroke with a shovel on an inside face, through an open hatch; or on a pipe. */
    public boolean scrape(BlockPos pos, Direction face) {
        rebuildIfNeeded();
        Node n = pipes.get(pos.asLong());
        Tank t = byCell.get(pos.relative(face).asLong());
        if (t != null) {
            boolean open = false;
            for (long w : t.walls) {
                BlockState s = level.getBlockState(BlockPos.of(w));
                open |= s.getBlock() instanceof HatchBlock && s.getValue(BlockStateProperties.OPEN);
            }
            if (!open) {
                return false;
            }
            if (n == null) {
                n = t.node;
            }
        }
        if (n == null || n.crust < 0.001) {
            return false;
        }
        n.crust = n.crust < 0.01 ? 0 : n.crust * (1 - EngineData.num("gunk", "scrape"));
        dirty = true;
        show();
        return true;
    }

    public boolean changeFilter(BlockPos pos) {
        Node n = nodeAt(pos, null);
        if (n == null || n.crust < 0.01) {
            return false;
        }
        n.crust = 0;
        dirty = true;
        return true;
    }

    // ------------------------------------------------------------------ power

    private void tap(BlockPos pos) {
        BlockState s = level.getBlockState(pos);
        if (!(s.getBlock() instanceof FaceBlock.Tap)) {
            return;
        }
        double made = 0;
        Direction out = s.getValue(FaceBlock.FACING);
        if (FaceBlock.Tap.isOn(s)) {
            Node n = nodeAt(pos.relative(out.getOpposite()), out.getOpposite());
            if (n != null && !n.frozen && n.surface() > pos.getY() - 0.01) {
                for (String id : List.copyOf(n.fluids.keySet())) {
                    Fluid f = sim.fluid(id);
                    if (f.power() > 0) {
                        // good Artron lets go of its energy faster: more of it at once, and harder on the conduits
                        double grade = n.amount(id).mark;
                        double want = EngineData.num("tap", "buckets_per_second") * DT
                                * (EngineData.num("tap", "calm") + EngineData.num("tap", "punch") * grade * grade);
                        made += sim.take(n, id, want) * f.power() * grade;
                    }
                }
                double left = made - send(pos, out.getOpposite(), made);
                // what nobody takes stays behind as heat
                n.temperature += left * EngineData.num("tap", "excess_heat") / sim.capacity(n);
            }
        }
        if (s.getValue(BlockStateProperties.LIT) != made > 0) {
            level.setBlock(pos, s.setValue(BlockStateProperties.LIT, made > 0), 2);
        }
    }

    /** Shares power over the lines on a tap's free sides. Each receiver gets its share along the shortest way. */
    private double send(BlockPos tap, Direction back, double power) {
        if (power <= 0) {
            return 0;
        }
        List<BlockPos> starts = new ArrayList<>();
        for (Direction d : DIRS) {
            if (d != back && conducts(level.getBlockState(tap.relative(d)))) {
                starts.add(tap.relative(d));
            }
        }
        double used = 0;
        Long2DoubleOpenHashMap load = new Long2DoubleOpenHashMap();
        for (BlockPos start : starts) {
            used += line(start, tap, power / starts.size(), load);
        }
        double limit = EngineData.num("conduit", "limit");
        long worst = 0;
        double most = limit;
        for (var e : load.long2DoubleEntrySet()) {
            BlockPos p = BlockPos.of(e.getLongKey());
            BlockState s = level.getBlockState(p);
            if (!s.getValue(BlockStateProperties.LIT)) {
                level.setBlock(p, s.setValue(BlockStateProperties.LIT, true), 2);
            }
            lit.put(e.getLongKey(), level.getGameTime());
            if (e.getDoubleValue() > most) {
                most = e.getDoubleValue();
                worst = e.getLongKey();
            }
        }
        if (most > limit) {
            BlockPos p = BlockPos.of(worst);
            level.setBlockAndUpdate(p, level.getBlockState(p).setValue(Parts.BROKEN, true).setValue(BlockStateProperties.LIT, false));
            level.playSound(null, p, SoundEvents.FIRE_EXTINGUISH, SoundSource.BLOCKS, 1, 0.6f);
            level.sendParticles(ParticleTypes.ELECTRIC_SPARK, p.getX() + 0.5, p.getY() + 0.5, p.getZ() + 0.5, 30, 0.3, 0.3, 0.3, 0.2);
        }
        return used;
    }

    private final it.unimi.dsi.fastutil.longs.Long2LongOpenHashMap lit = new it.unimi.dsi.fastutil.longs.Long2LongOpenHashMap();

    private static boolean conducts(BlockState s) {
        return s.is(EngineRegistry.CONDUIT.get()) && !s.getValue(Parts.BROKEN);
    }

    private double line(BlockPos start, BlockPos tap, double power, Long2DoubleOpenHashMap load) {
        Long2ObjectOpenHashMap<BlockPos> from = new Long2ObjectOpenHashMap<>();
        LongArrayFIFOQueue todo = new LongArrayFIFOQueue();
        List<BlockPos[]> ends = new ArrayList<>();
        LongOpenHashSet taken = new LongOpenHashSet();
        from.put(start.asLong(), start);
        todo.enqueue(start.asLong());
        while (!todo.isEmpty() && from.size() < 2048) {
            BlockPos p = BlockPos.of(todo.dequeueLong());
            for (Direction d : DIRS) {
                BlockPos o = p.relative(d);
                if (from.containsKey(o.asLong()) || o.equals(tap) || !level.isLoaded(o)) {
                    continue;
                }
                BlockState s = level.getBlockState(o);
                if (conducts(s)) {
                    from.put(o.asLong(), p);
                    todo.enqueue(o.asLong());
                } else if (!taken.contains(o.asLong()) && (s.is(EngineRegistry.LAMP.get()) || energy(s, o, d.getOpposite()) != null)) {
                    taken.add(o.asLong());
                    ends.add(new BlockPos[] {o, p});
                }
            }
        }
        double left = power;
        for (int i = 0; i < ends.size(); i++) {
            BlockPos o = ends.get(i)[0];
            BlockPos p = ends.get(i)[1];
            double got = receive(o, p, left / (ends.size() - i));
            left -= got;
            while (got > 0) {
                load.addTo(p.asLong(), got);
                BlockPos before = from.get(p.asLong());
                if (before.equals(p)) {
                    break;
                }
                p = before;
            }
        }
        return power - left;
    }

    private IEnergyStorage energy(BlockState s, BlockPos pos, Direction side) {
        return !s.hasBlockEntity() || s.getBlock() instanceof FaceBlock || s.getBlock() instanceof HatchBlock ? null
                : level.getCapability(Capabilities.EnergyStorage.BLOCK, pos, side);
    }

    private double receive(BlockPos pos, BlockPos from, double offer) {
        BlockState s = level.getBlockState(pos);
        if (s.is(EngineRegistry.LAMP.get())) {
            double already = lampPower.get(pos.asLong());
            double room = EngineData.num("lamp", "uses") * (lampTicks + 1) - already;
            double got = Math.clamp(offer, 0, Math.max(0, room));
            lampPower.put(pos.asLong(), already + got);
            return got;
        }
        Direction side = Direction.getNearest(from.getX() - pos.getX(), from.getY() - pos.getY(), from.getZ() - pos.getZ());
        IEnergyStorage e = energy(s, pos, side);
        return e == null ? 0 : e.receiveEnergy((int) offer, false);
    }

    // ------------------------------------------------------------------ showing it

    private void show() {
        for (Long2ObjectMap.Entry<Node> e : pipes.long2ObjectEntrySet()) {
            if (loaded(e.getLongKey())) {
                Node n = e.getValue();
                glow(BlockPos.of(e.getLongKey()), n.temperature);
                // a pipe that clogs up needs its joints worked out again now and then
                if (n.crust > 0.05 && level.getGameTime() % 200 == 0) {
                    dirty = true;
                }
                leaking(BlockPos.of(e.getLongKey()), e.getValue());
            }
        }
        // a wall between two tanks shows the hotter one
        Long2DoubleOpenHashMap shell = new Long2DoubleOpenHashMap();
        for (Tank t : tanks) {
            if (t.node.frozen) {
                continue;
            }
            for (long w : t.frame) {
                shell.merge(w, t.node.temperature, Math::max);
            }
            for (long w : t.walls) {
                BlockPos p = BlockPos.of(w);
                shell.merge(w, t.node.temperature, Math::max);
                if (level.getBlockState(p).getValue(Parts.BROKEN)) {
                    leaking(p, t.node);
                }
            }
            if (t.node.pressure > t.node.limit() * 0.85 && t.node.leak <= 0) {
                BlockPos p = weakest(t);
                level.playSound(null, p, SoundEvents.COPPER_BULB_STEP, SoundSource.BLOCKS, 1.5f, 0.5f);
                level.sendParticles(ParticleTypes.WHITE_SMOKE, p.getX() + 0.5, p.getY() + 0.6, p.getZ() + 0.5, 4, 0.5, 0.5, 0.5, 0.02);
            }
        }
        shell.long2DoubleEntrySet().fastForEach(e -> glow(BlockPos.of(e.getLongKey()), e.getDoubleValue()));
        for (long h : hatches) {
            BlockPos p = BlockPos.of(h);
            if (level.isLoaded(p) && level.getBlockEntity(p) instanceof HatchBlockEntity b) {
                Tank t = tankAt(p, null);
                if (t != null && level.getBlockState(p).getValue(BlockStateProperties.OPEN)) {
                    b.show(t.cells.toLongArray(), (float) Math.min(1, t.node.crust / t.node.area * 4));
                }
            }
        }
        for (long p : sensors) {
            sense(BlockPos.of(p));
        }
        long now = level.getGameTime();
        lit.long2LongEntrySet().removeIf(e -> {
            if (now - e.getLongValue() < 10) {
                return false;
            }
            BlockPos p = BlockPos.of(e.getLongKey());
            if (level.isLoaded(p) && level.getBlockState(p).is(EngineRegistry.CONDUIT.get())) {
                level.setBlock(p, level.getBlockState(p).setValue(BlockStateProperties.LIT, false), 2);
            }
            return true;
        });
        int ticks = Math.max(1, lampTicks);
        lampPower.long2DoubleEntrySet().removeIf(e -> {
            BlockPos p = BlockPos.of(e.getLongKey());
            double got = e.getDoubleValue() / ticks;
            if (level.isLoaded(p) && level.getBlockState(p).is(EngineRegistry.LAMP.get())) {
                int l = (int) Math.clamp(Math.ceil(got / EngineData.num("lamp", "uses") * 15), 0, 15);
                if (level.getBlockState(p).getValue(BlockStateProperties.LEVEL) != l) {
                    level.setBlockAndUpdate(p, level.getBlockState(p).setValue(BlockStateProperties.LEVEL, l));
                }
            }
            e.setValue(0);
            return got <= 0;
        });
        lampTicks = 0;
    }

    private void glow(BlockPos p, double temperature) {
        BlockState s = level.getBlockState(p);
        int g = EngineData.glow(temperature);
        if (s.hasProperty(Parts.GLOW) && s.getValue(Parts.GLOW) != g) {
            level.setBlock(p, s.setValue(Parts.GLOW, g), 2);
        }
    }

    private void leaking(BlockPos p, Node n) {
        if (n.leak > 0 && n.total() > 0.001) {
            level.sendParticles(ParticleTypes.CLOUD, p.getX() + 0.5, p.getY() + 0.5, p.getZ() + 0.5, 3, 0.2, 0.2, 0.2, 0.08);
            level.playSound(null, p, SoundEvents.LAVA_EXTINGUISH, SoundSource.BLOCKS, 0.25f, 1.6f);
        }
    }

    private void sense(BlockPos pos) {
        if (!(level.getBlockEntity(pos) instanceof SensorBlockEntity b)) {
            return;
        }
        Direction in = level.getBlockState(pos).getValue(FaceBlock.FACING).getOpposite();
        Node n = nodeAt(pos.relative(in), in);
        b.read(n == null ? Double.NaN : value(n, b.reads()));
    }

    private double value(Node n, String what) {
        return switch (what) {
            case "temperature" -> n.temperature;
            case "pressure" -> n.pressure;
            case "level" -> n.liquid() / n.volume * 100;
            case "gunk" -> n.crust + n.loose;
            case "grade" -> {
                double most = 0;
                double grade = Double.NaN;
                for (var e : n.fluids.entrySet()) {
                    if (sim.fluid(e.getKey()).power() > 0 && e.getValue().total() > Math.max(most, 0.001)) {
                        most = e.getValue().total();
                        grade = e.getValue().mark * 100;
                    }
                }
                yield grade;
            }
            default -> Double.NaN;
        };
    }

    // ------------------------------------------------------------------ saving

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider r) {
        tag.putInt("dataVersion", DATA_VERSION);
        tag.putLongArray("parts", parts.toLongArray());
        ListTag p = new ListTag();
        pipes.long2ObjectEntrySet().forEach(e -> {
            CompoundTag t = write(e.getValue());
            t.putLong("pos", e.getLongKey());
            p.add(t);
        });
        tag.put("pipes", p);
        ListTag k = new ListTag();
        for (Tank t : tanks) {
            CompoundTag c = write(t.node);
            c.putLongArray("cells", t.cells.toLongArray());
            c.putLongArray("walls", t.walls.toLongArray());
            k.add(c);
        }
        tag.put("tanks", k);
        return tag;
    }

    private static CompoundTag write(Node n) {
        CompoundTag t = new CompoundTag();
        t.putDouble("temperature", n.temperature);
        t.putDouble("loose", n.loose);
        t.putDouble("crust", n.crust);
        CompoundTag f = new CompoundTag();
        n.fluids.forEach((id, a) -> {
            CompoundTag x = new CompoundTag();
            x.putDouble("liquid", a.liquid);
            x.putDouble("gas", a.gas);
            x.putDouble("mark", a.mark);
            f.put(id, x);
        });
        t.put("fluids", f);
        return t;
    }

    private static void readInto(Node n, CompoundTag t) {
        n.temperature = t.getDouble("temperature");
        n.loose = t.getDouble("loose");
        n.crust = t.getDouble("crust");
        CompoundTag f = t.getCompound("fluids");
        for (String id : f.getAllKeys()) {
            CompoundTag x = f.getCompound(id);
            Node.Amount a = n.amount(id);
            a.liquid = x.getDouble("liquid");
            a.gas = x.getDouble("gas");
            a.mark = x.getDouble("mark");
        }
    }

    private static EngineWorld read(CompoundTag tag, HolderLookup.Provider r) {
        EngineWorld w = new EngineWorld();
        for (long p : tag.getLongArray("parts")) {
            w.parts.add(p);
        }
        for (Tag t : tag.getList("pipes", Tag.TAG_COMPOUND)) {
            Node n = new Node();
            readInto(n, (CompoundTag) t);
            w.pipes.put(((CompoundTag) t).getLong("pos"), n);
        }
        for (Tag t : tag.getList("tanks", Tag.TAG_COMPOUND)) {
            CompoundTag c = (CompoundTag) t;
            Tank tank = new Tank(new LongOpenHashSet(c.getLongArray("cells")));
            tank.walls.addAll(new LongOpenHashSet(c.getLongArray("walls")));
            readInto(tank.node, c);
            w.tanks.add(tank);
        }
        return w;
    }
}
