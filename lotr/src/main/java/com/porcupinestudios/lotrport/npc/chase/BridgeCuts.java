package com.porcupinestudios.lotrport.npc.chase;

import com.mojang.math.Transformation;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.porcupinestudios.lotrport.LotrPort;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.ExtraCodecs;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * Bridges the goblins cut in a chase (Aaron 2026-12-02, the film's escape): a rope bridge creaks and is hacked at,
 * then parts in the middle and each half swings down from its end, hanging against the far side until it is put back
 * ({@link ChaseDef.Bridges}). The halves are block displays turned about their hinge line, as the Front Porch's trap
 * floor is. Cut bridges are saved ({@code lotr_port_cut_bridges}, Codec with {@code data_version}) so a restart puts
 * them back too; one being hacked at when the server stops is simply left whole.
 */
public final class BridgeCuts extends SavedData {
    public static final String FILE = "lotr_port_cut_bridges";
    public static final int DATA_VERSION = 1;

    /** One block of a cut bridge: where it was, what it was, its display, its place from the hinge, which way down. */
    record Leaf(BlockPos pos, BlockState state, UUID display, Vector3f offset, boolean alongX, float sign) {
        static final Codec<Leaf> CODEC = RecordCodecBuilder.create(i -> i.group(
                BlockPos.CODEC.fieldOf("pos").forGetter(Leaf::pos),
                BlockState.CODEC.fieldOf("state").forGetter(Leaf::state),
                UUIDUtil.CODEC.fieldOf("display").forGetter(Leaf::display),
                ExtraCodecs.VECTOR3F.fieldOf("offset").forGetter(Leaf::offset),
                Codec.BOOL.fieldOf("along_x").forGetter(Leaf::alongX),
                Codec.FLOAT.fieldOf("sign").forGetter(Leaf::sign)).apply(i, Leaf::new));
    }

    /** A cut bridge: its leaves, the swing (degrees per step), the step it is on, and when it may be put back. */
    public static final class Cut {
        static final Codec<Cut> CODEC = RecordCodecBuilder.create(i -> i.group(
                Leaf.CODEC.listOf().fieldOf("leaves").forGetter(c -> c.leaves),
                Codec.FLOAT.listOf().fieldOf("swing").forGetter(c -> c.swing),
                Codec.INT.fieldOf("step_ticks").forGetter(c -> c.stepTicks),
                Codec.INT.fieldOf("step").forGetter(c -> c.step),
                Codec.LONG.fieldOf("restore_at").forGetter(c -> c.restoreAt),
                Codec.FLOAT.fieldOf("clear").forGetter(c -> c.clear),
                Codec.STRING.optionalFieldOf("owner", "").forGetter(c -> c.owner))
                .apply(i, (l, sw, st, step, at, clear, owner) -> {
                    Cut c = new Cut(new ArrayList<>(l), sw, st, at, clear, owner);
                    c.step = step;
                    return c;
                }));

        final List<Leaf> leaves;
        final List<Float> swing;
        final int stepTicks;
        final long restoreAt;
        final float clear;
        /** The chase's area key, so a chase can count its own. */
        final String owner;
        int step;
        long nextStep;

        Cut(List<Leaf> leaves, List<Float> swing, int stepTicks, long restoreAt, float clear, String owner) {
            this.leaves = leaves;
            this.swing = List.copyOf(swing);
            this.stepTicks = Math.max(1, stepTicks);
            this.restoreAt = restoreAt;
            this.clear = clear;
            this.owner = owner;
        }

        public List<BlockPos> blocks() {
            return leaves.stream().map(Leaf::pos).toList();
        }

        public List<UUID> displays() {
            return leaves.stream().map(Leaf::display).toList();
        }

        public AABB area() {
            AABB box = null;
            for (Leaf l : leaves) {
                AABB b = new AABB(l.pos);
                box = box == null ? b : box.minmax(b);
            }
            return box == null ? new AABB(BlockPos.ZERO) : box;
        }

        public boolean swinging() {
            return step < swing.size();
        }
    }

    /** A bridge being hacked at: cut when {@code at} comes (not saved). */
    record Pending(ServerLevel level, List<BlockPos> blocks, BlockPos anchorA, BlockPos anchorB, long at,
                   ChaseDef.Bridges def, String owner, ChaseDef chase) {}

    private static final Codec<List<Cut>> CUTS = Cut.CODEC.listOf();
    private static final List<Pending> PENDING = new ArrayList<>();
    private final List<Cut> cuts = new ArrayList<>();

    public static void register() {
        NeoForge.EVENT_BUS.addListener(BridgeCuts::onTick);
    }

    public static BridgeCuts get(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(new SavedData.Factory<>(BridgeCuts::new, BridgeCuts::load, null),
                FILE);
    }

    public List<Cut> cuts() {
        return List.copyOf(cuts);
    }

    /** How many bridges an owner (a chase's area) has down or being hacked at. */
    public static int count(ServerLevel level, String owner) {
        return (int) (get(level).cuts.stream().filter(c -> c.owner.equals(owner)).count()
                + PENDING.stream().filter(p -> p.level == level && p.owner.equals(owner)).count());
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        tag.putInt("data_version", DATA_VERSION);
        tag.put("cuts", CUTS.encodeStart(NbtOps.INSTANCE, cuts).getOrThrow());
        return tag;
    }

    static BridgeCuts load(CompoundTag tag, HolderLookup.Provider registries) {
        BridgeCuts b = new BridgeCuts();
        if (!tag.contains("cuts")) {
            return b;
        }
        // data_version 1 is the only one so far
        CUTS.parse(NbtOps.INSTANCE, tag.get("cuts")).resultOrPartial(e -> LotrPort.LOG.warn("[chase] cut bridges: {}", e))
                .ifPresent(b.cuts::addAll);
        return b;
    }

    // ---------------------------------------------------------------- finding

    /** The blocks of a bridge from one of its deck blocks: deck and {@code with} blocks joined to it. */
    public static List<BlockPos> bridgeAt(ServerLevel level, BlockPos start, ChaseDef.Bridges def) {
        Predicate<BlockState> deck = ids(def.deck());
        Predicate<BlockState> any = deck.or(ids(def.with()));
        List<BlockPos> out = new ArrayList<>();
        if (!deck.test(level.getBlockState(start))) {
            return out;
        }
        Set<BlockPos> seen = new HashSet<>();
        ArrayDeque<BlockPos> q = new ArrayDeque<>();
        q.add(start.immutable());
        seen.add(start.immutable());
        while (!q.isEmpty()) {
            BlockPos p = q.poll();
            if (!level.hasChunkAt(p) || !any.test(level.getBlockState(p))) {
                continue;
            }
            out.add(p);
            if (out.size() > def.maxBlocks()) {
                return List.of(); // too big to be a bridge (or a whole deck of it)
            }
            for (int dx = -1; dx <= 1; dx++) {
                for (int dy = -1; dy <= 1; dy++) {
                    for (int dz = -1; dz <= 1; dz++) {
                        BlockPos n = p.offset(dx, dy, dz);
                        if (seen.add(n)) {
                            q.add(n);
                        }
                    }
                }
            }
        }
        return out;
    }

    private static Predicate<BlockState> ids(List<ResourceLocation> ids) {
        Set<Block> blocks = new HashSet<>();
        for (ResourceLocation id : ids) {
            BuiltInRegistries.BLOCK.getOptional(id).ifPresent(blocks::add);
        }
        return s -> blocks.contains(s.getBlock());
    }

    /**
     * A bridge to cut near {@code from}, ahead along {@code dir} (flat, unit; null: any way): the nearest
     * qualifying one's blocks, or empty. Nobody may be within {@code clear} of it.
     */
    public static List<BlockPos> findAhead(ServerLevel level, Vec3 from, Vec3 dir, ChaseDef.Bridges def) {
        Predicate<BlockState> deck = ids(def.deck());
        BlockPos c = BlockPos.containing(from);
        Set<BlockPos> tried = new HashSet<>();
        List<BlockPos> best = List.of();
        double bestScore = Double.MAX_VALUE;
        int r = def.maxDistance();
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int dx = -r; dx <= r; dx += 2) {
            for (int dz = -r; dz <= r; dz += 2) {
                double d = Math.hypot(dx, dz);
                if (d < def.minDistance() || d > def.maxDistance()) {
                    continue;
                }
                if (dir != null && (dx * dir.x + dz * dir.z) / d < 0.35) {
                    continue; // not ahead
                }
                for (int dy = -def.height(); dy <= def.height(); dy++) {
                    p.set(c.getX() + dx, c.getY() + dy, c.getZ() + dz);
                    if (!level.hasChunkAt(p) || !deck.test(level.getBlockState(p)) || tried.contains(p)) {
                        continue;
                    }
                    List<BlockPos> bridge = bridgeAt(level, p.immutable(), def);
                    tried.addAll(bridge);
                    tried.add(p.immutable());
                    if (bridge.isEmpty() || length(bridge) < def.minLength() || occupied(level, bridge, def.clear())) {
                        continue;
                    }
                    double score = d + Math.abs(dy) * 2;
                    if (score < bestScore) {
                        bestScore = score;
                        best = bridge;
                    }
                }
            }
        }
        return best;
    }

    static int length(List<BlockPos> blocks) {
        AABB box = box(blocks);
        return (int) Math.max(box.getXsize(), box.getZsize());
    }

    private static AABB box(List<BlockPos> blocks) {
        AABB box = new AABB(blocks.get(0));
        for (BlockPos b : blocks) {
            box = box.minmax(new AABB(b));
        }
        return box;
    }

    private static boolean occupied(ServerLevel level, List<BlockPos> blocks, float clear) {
        AABB box = box(blocks).inflate(clear, 2, clear);
        return !level.getEntitiesOfClass(net.minecraft.world.entity.player.Player.class, box,
                pl -> !pl.isSpectator()).isEmpty();
    }

    // ---------------------------------------------------------------- cutting

    /**
     * Starts hacking at a bridge: it creaks for {@code warn_ticks}, then parts. False if it isn't one (too short,
     * someone on it, already being cut).
     */
    public static boolean cut(ServerLevel level, List<BlockPos> blocks, ChaseDef.Bridges def, String owner,
            ChaseDef chase) {
        if (blocks.isEmpty() || length(blocks) < Math.max(2, def.minLength())
                || PENDING.stream().anyMatch(p -> p.blocks.stream().anyMatch(blocks::contains))) {
            return false;
        }
        AABB box = box(blocks);
        boolean alongX = box.getXsize() >= box.getZsize();
        BlockPos a = null;
        BlockPos b = null;
        for (BlockPos p : blocks) {
            int u = alongX ? p.getX() : p.getZ();
            if (a == null || u < (alongX ? a.getX() : a.getZ())) {
                a = p;
            }
            if (b == null || u > (alongX ? b.getX() : b.getZ())) {
                b = p;
            }
        }
        PENDING.add(new Pending(level, List.copyOf(blocks), a, b, level.getGameTime() + Math.max(0, def.warnTicks()),
                def, owner, chase));
        return true;
    }

    /** Parts a bridge now: its blocks become two halves of displays swinging down from its ends. */
    static Cut part(ServerLevel level, List<BlockPos> blocks, ChaseDef.Bridges def, String owner) {
        AABB box = box(blocks);
        boolean alongX = box.getXsize() >= box.getZsize();
        int uMin = (int) Math.floor(alongX ? box.minX : box.minZ);
        int uMax = (int) Math.floor(alongX ? box.maxX : box.maxZ) - 1;
        double mid = (uMin + uMax + 1) / 2.0;
        // each half hangs from the top of its end's deck block
        Predicate<BlockState> deck = ids(def.deck());
        float hingeLow = Float.NaN;
        float hingeHigh = Float.NaN;
        int lowU = Integer.MAX_VALUE;
        int highU = Integer.MIN_VALUE;
        for (BlockPos p : blocks) {
            if (!deck.test(level.getBlockState(p))) {
                continue;
            }
            int u = alongX ? p.getX() : p.getZ();
            if (u < lowU || u == lowU && p.getY() + 1 > hingeLow) {
                lowU = u;
                hingeLow = p.getY() + 1;
            }
            if (u > highU || u == highU && p.getY() + 1 > hingeHigh) {
                highU = u;
                hingeHigh = p.getY() + 1;
            }
        }
        if (Float.isNaN(hingeLow)) {
            hingeLow = (float) box.maxY;
            hingeHigh = (float) box.maxY;
        }
        List<Leaf> leaves = new ArrayList<>();
        for (BlockPos p : blocks) {
            BlockState state = level.getBlockState(p);
            int u = alongX ? p.getX() : p.getZ();
            boolean low = u + 0.5 < mid;
            float hu = low ? uMin : uMax + 1;
            float hy = low ? hingeLow : hingeHigh;
            double ex = alongX ? hu : p.getX();
            double ez = alongX ? p.getZ() : hu;
            Vector3f offset = alongX ? new Vector3f(p.getX() - hu, p.getY() - hy, 0)
                    : new Vector3f(0, p.getY() - hy, p.getZ() - hu);
            // down: about +z a point at +x drops for a negative angle; about +x a point at +z for a positive one
            float sign = alongX ? (low ? -1 : 1) : (low ? 1 : -1);
            Display.BlockDisplay d = new Display.BlockDisplay(EntityType.BLOCK_DISPLAY, level);
            d.setPos(ex, hy, ez);
            CompoundTag tag = d.saveWithoutId(new CompoundTag());
            tag.put("block_state", NbtUtils.writeBlockState(state));
            tag.put("transformation", transformation(alongX, offset, 0));
            CompoundTag light = new CompoundTag();
            light.putInt("block", level.getBrightness(LightLayer.BLOCK, p));
            light.putInt("sky", level.getBrightness(LightLayer.SKY, p));
            tag.put("brightness", light);
            d.load(tag);
            level.addFreshEntity(d);
            leaves.add(new Leaf(p.immutable(), state, d.getUUID(), offset, alongX, sign));
        }
        for (BlockPos p : blocks) {
            level.setBlock(p, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
        }
        Cut cut = new Cut(leaves, def.swing(), def.stepTicks(), level.getGameTime() + def.restoreTicks(), def.clear(),
                owner);
        cut.nextStep = level.getGameTime() + 1;
        BridgeCuts data = get(level);
        data.cuts.add(cut);
        data.setDirty();
        return cut;
    }

    private static Tag transformation(boolean alongX, Vector3f offset, float angle) {
        Quaternionf q = alongX ? new Quaternionf().rotateZ(angle) : new Quaternionf().rotateX(angle);
        Vector3f translation = new Vector3f(offset).rotate(q);
        Transformation t = new Transformation(translation, q, new Vector3f(1, 1, 1), new Quaternionf());
        return Transformation.EXTENDED_CODEC.encodeStart(NbtOps.INSTANCE, t).getOrThrow();
    }

    private static void pose(ServerLevel level, Cut c, float degrees) {
        float angle = (float) Math.toRadians(degrees);
        for (Leaf l : c.leaves) {
            if (level.getEntity(l.display) instanceof Display.BlockDisplay d) {
                CompoundTag tag = d.saveWithoutId(new CompoundTag());
                tag.put("transformation", transformation(l.alongX, l.offset, angle * l.sign));
                tag.putInt("interpolation_duration", c.stepTicks);
                tag.putInt("start_interpolation", 0);
                d.load(tag);
            }
        }
    }

    /** Puts a cut bridge back: displays gone, blocks back where nothing has been built since. */
    static void mend(ServerLevel level, Cut c) {
        for (Leaf l : c.leaves) {
            Entity e = level.getEntity(l.display);
            if (e != null) {
                e.discard();
            }
            if (level.getBlockState(l.pos).isAir()) {
                level.setBlock(l.pos, l.state, Block.UPDATE_ALL);
            }
        }
    }

    /** Puts back every cut bridge in a level now (and forgets those being hacked at); how many. */
    public static int mendAll(ServerLevel level) {
        PENDING.removeIf(p -> p.level == level);
        BridgeCuts data = get(level);
        int n = data.cuts.size();
        for (Cut c : data.cuts) {
            mend(level, c);
        }
        data.cuts.clear();
        data.setDirty();
        return n;
    }

    // ---------------------------------------------------------------- ticking

    private static void onTick(ServerTickEvent.Post event) {
        for (Iterator<Pending> it = PENDING.iterator(); it.hasNext(); ) {
            Pending p = it.next();
            long now = p.level.getGameTime();
            if (now % 4 == 0) { // hacked at from both ends: chips and dust, the rope creaking
                for (BlockPos a : new BlockPos[] {p.anchorA, p.anchorB}) {
                    BlockState s = p.level.getBlockState(a);
                    if (!s.isAir()) {
                        p.level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, s), a.getX() + 0.5,
                                a.getY() + 0.6, a.getZ() + 0.5, 4, 0.3, 0.2, 0.3, 0.05);
                    }
                    if (now % 12 == 0) {
                        Chase.play(p.level, p.chase, "cut", Vec3.atCenterOf(a), 0.9f
                                + p.level.random.nextFloat() * 0.3f);
                    }
                }
            }
            if (now < p.at) {
                continue;
            }
            it.remove();
            List<BlockPos> still = p.blocks.stream().filter(b -> !p.level.getBlockState(b).isAir()).toList();
            if (still.size() < 2) {
                continue;
            }
            Cut c = part(p.level, still, p.def, p.owner);
            AABB box = c.area();
            Vec3 mid = box.getCenter();
            Chase.play(p.level, p.chase, "snap", mid, 0.8f);
            for (Leaf l : c.leaves) {
                if (p.level.random.nextInt(3) == 0) {
                    p.level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, l.state), l.pos.getX() + 0.5,
                            l.pos.getY() + 0.5, l.pos.getZ() + 0.5, 3, 0.3, 0.3, 0.3, 0.1);
                }
            }
            NeoForge.EVENT_BUS.post(new ChaseEvent.BridgeCut(p.level, c.blocks()));
        }
        for (ServerLevel level : event.getServer().getAllLevels()) {
            BridgeCuts data = level.getDataStorage().get(new SavedData.Factory<>(BridgeCuts::new, BridgeCuts::load,
                    null), FILE);
            if (data == null || data.cuts.isEmpty()) {
                continue;
            }
            long now = level.getGameTime();
            for (Iterator<Cut> it = data.cuts.iterator(); it.hasNext(); ) {
                Cut c = it.next();
                if (c.leaves.isEmpty() || !level.hasChunkAt(c.leaves.get(0).pos)) {
                    continue; // waits while unloaded
                }
                if (c.swinging() && now >= c.nextStep) {
                    pose(level, c, c.swing.get(c.step));
                    c.step++;
                    c.nextStep = now + c.stepTicks;
                    data.setDirty();
                } else if (!c.swinging() && now >= c.restoreAt && now % 20 == 0
                        && level.getEntitiesOfClass(net.minecraft.world.entity.player.Player.class,
                        c.area().inflate(c.clear * 2, 4, c.clear * 2)).isEmpty()) {
                    mend(level, c);
                    it.remove();
                    data.setDirty();
                }
            }
        }
    }

    /** The cuts whose leaves include this block (tests). */
    public static List<Cut> at(ServerLevel level, BlockPos pos) {
        return get(level).cuts.stream().filter(c -> c.leaves.stream().anyMatch(l -> l.pos.equals(pos))).toList();
    }

    /** Whether one is being hacked at that includes this block (tests). */
    public static boolean hacking(ServerLevel level, BlockPos pos) {
        return PENDING.stream().anyMatch(p -> p.level == level && p.blocks.contains(pos));
    }

    /** Forgets what is being hacked at (server stopping). */
    static void clearPending() {
        PENDING.clear();
    }
}
