package com.porcupinestudios.tardisrb.interior;

import com.porcupinestudios.tardisrb.TardisRB;
import com.porcupinestudios.tardisrb.core.TardisRecord;
import com.porcupinestudios.tardisrb.progression.Energy;
import com.porcupinestudios.tardisrb.progression.InteriorVersion;
import com.porcupinestudios.tardisrb.progression.RegenTuning;
import com.porcupinestudios.tardisrb.progression.TardisContent;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.TagKey;
import net.minecraft.world.Container;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/**
 * The Regenerator (Kayla 2026-12-10: "a way to regenerate interiors without deleting player placed blocks. If a player
 * block blocks a regeneration attempt it should be highlighted red so players know which block to move.
 * force-regenerate should be allowed, deleting items replaced"; docs/regenerator.md).
 *
 * <p>A job rebuilds into a chosen console room version ({@link InteriorVersion}: original, broken, Create...; the rooms
 * and corridors stay as they are). It builds the interior afresh (that version's console room, every recorded room,
 * the Architect's corridors: the very code that
 * built it) in a scratch plot no TARDIS uses, then compares it with the real one, cell by cell, over the box all of it
 * fills, a slice a tick. A cell is changed to the fresh block when the real one is air, replaceable (grass, fluids),
 * the same block in another state (not one with a block entity or an open/closed state), one of the interior's own
 * blocks (tag {@code tardis_rb:regenerates}, and the hull's), or the block the old console room's template has there
 * (so a Create room's Create blocks go when it becomes another version). Anything else is a player's: left alone where the fresh
 * interior has air, and in the way where it has a block. A regeneration with blocks in the way changes nothing and
 * names them (the client outlines them red); a forced one replaces them too, deleting what they held. Each changed
 * block costs {@code interior.regenerator.per_block} energy, paid up front.
 */
public final class Regenerator {
    public static final ResourceLocation FEATURE = TardisRB.id("regenerator");
    /** Blocks the Regenerator may replace whatever they are: the interiors' own. */
    public static final TagKey<Block> REGENERATES = TagKey.create(Registries.BLOCK, TardisRB.id("regenerates"));
    private static final int QUIET = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS;

    public enum Mode { SCAN, REGENERATE, FORCE }

    /**
     * How a job ended: {@code changes} blocks to change (or changed), {@code blockers} the players' blocks in the way
     * (absolute positions), {@code cost} the energy it took or would take, and why it stopped if it did.
     */
    public record Report(Mode mode, String version, boolean applied, int changes, List<BlockPos> blockers, long cost,
            ResourceLocation energy, Optional<Component> problem) {}

    private static final ArrayDeque<Job> QUEUE = new ArrayDeque<>();

    /**
     * Cells the Regenerator leaves as they are, asked with (what stands there, what the fresh build has): another
     * mod's blocks in an interior it hosts (compat/cyberman: their door stands where our room's door was).
     */
    private static final List<java.util.function.BiPredicate<BlockState, BlockState>> KEEP =
            new java.util.concurrent.CopyOnWriteArrayList<>();

    public static void addKeep(java.util.function.BiPredicate<BlockState, BlockState> keep) {
        KEEP.add(keep);
    }

    private Regenerator() {}

    public static void register() {
        NeoForge.EVENT_BUS.addListener((ServerTickEvent.Post e) -> tick(e.getServer()));
        NeoForge.EVENT_BUS.addListener((ServerStoppedEvent e) -> QUEUE.clear());
    }

    /** Queues a job for the interior of {@code tardis} at {@code origin}; {@code done} hears how it ended. */
    public static Optional<Component> start(ServerLevel level, BlockPos origin, TardisRecord tardis, Mode mode,
            InteriorVersion to, Consumer<Report> done) {
        if (QUEUE.stream().anyMatch(j -> j.tardis.equals(tardis.id()))) {
            return Optional.of(Component.translatableWithFallback("tardis_rb.regenerator.busy",
                    "The Regenerator is already working on this TARDIS"));
        }
        QUEUE.add(new Job(level, origin, tardis, mode, to, done));
        return Optional.empty();
    }

    /** Runs a job to its end now (game tests and commands that want the answer at once). */
    public static Report runNow(ServerLevel level, BlockPos origin, TardisRecord tardis, Mode mode,
            InteriorVersion to) {
        Report[] out = new Report[1];
        Job job = new Job(level, origin, tardis, mode, to, r -> out[0] = r);
        while (!job.step(Integer.MAX_VALUE)) {
            // every phase runs whole with an unbounded budget
        }
        return out[0];
    }

    private static void tick(MinecraftServer server) {
        Job job = QUEUE.peek();
        if (job != null && job.step(TardisContent.tuning().interior().regenerator().blocksPerTick())) {
            QUEUE.poll();
        }
    }

    /** The box an interior fills, relative to its origin: the console room, every room and every corridor cell. */
    static BoundingBox box(MinecraftServer server, BlockPos origin, TardisRecord t, ResourceLocation to) {
        List<BoundingBox> parts = new ArrayList<>();
        Grid.Geo g = Grid.geo(origin);
        for (ResourceLocation room : List.of(Interiors.room(t), to)) {                       // the old and the new
            Grid.consoleBox(server, origin, room).ifPresent(b -> parts.add(b.inflatedBy(g.cell())));   // + stubs
        }
        for (TardisRecord.PlacedRoom p : t.rooms()) {
            Rooms.placement(server, origin, p).ifPresent(at -> parts.add(Grid.box(at)));
        }
        for (TardisRecord.Cell c : t.corridors()) {
            BlockPos m = g.cellMin(c);
            parts.add(new BoundingBox(m.getX(), g.floorY() - Rooms.DUCT_DEPTH - 1, m.getZ(), m.getX() + g.cell(),
                    g.floorY() + g.height() + 2, m.getZ() + g.cell()));
        }
        BoundingBox all = BoundingBox.encapsulatingBoxes(parts).orElse(new BoundingBox(origin)).inflatedBy(1);
        return all.moved(-origin.getX(), -origin.getY(), -origin.getZ());
    }

    /** Whether a block standing in the interior is the interior's own (or nothing), so regenerating may replace it. */
    static boolean ours(BlockState have) {
        return have.isAir() || have.canBeReplaced() || have.is(REGENERATES)
                || Themes.allHullBlocks().contains(have.getBlock());
    }

    private enum Phase { CLEAN, BUILD, COMPARE, PAY, APPLY, TIDY, DONE }

    private static final class Job {
        final ServerLevel level;
        final BlockPos origin;
        final BlockPos scratch;
        final UUID tardis;
        final TardisRecord record;
        final Mode mode;
        final InteriorVersion to;
        final java.util.Map<BlockPos, Block> was;                // the console room standing now, by cell from origin
        final Consumer<Report> done;
        final BoundingBox box;
        final long volume;
        Phase phase = Phase.CLEAN;
        long cursor;
        final LongArrayList at = new LongArrayList();          // relative positions to change
        final List<BlockState> want = new ArrayList<>();
        final BitSet blocked = new BitSet();
        final List<BlockPos> blockers = new ArrayList<>();
        final LongArrayList built = new LongArrayList();        // scratch cells the fresh build filled
        long cost;
        final boolean free = com.porcupinestudios.tardisrb.progression.Overrides.inCommand();   // command or operator

        Job(ServerLevel level, BlockPos origin, TardisRecord tardis, Mode mode, InteriorVersion to,
                Consumer<Report> done) {
            this.level = level;
            this.origin = origin.immutable();
            RegenTuning r = TardisContent.tuning().interior().regenerator();
            int spacing = TardisContent.tuning().interior().plotSpacing();
            // the same place in the scratch plot as the origin has in its own
            this.scratch = this.origin.offset((r.scratchPlot() - Interiors.plotAt(origin)) * spacing, 0, 0);
            this.tardis = tardis.id();
            this.record = tardis;
            this.mode = mode;
            this.to = to;
            this.done = done;
            ResourceLocation from = Interiors.room(tardis);
            BlockPos fromOffset = Interiors.roomOffset(level.getServer(), from);
            this.was = new java.util.HashMap<>();
            Protection.blocks(level, from).forEach((p, b) -> was.put(p.offset(fromOffset), b));
            this.box = box(level.getServer(), origin, tardis, to.room());
            this.volume = (long) box.getXSpan() * box.getYSpan() * box.getZSpan();
        }

        BlockPos rel(long i) {
            int xs = box.getXSpan();
            int zs = box.getZSpan();
            int x = (int) (i % xs);
            int z = (int) ((i / xs) % zs);
            int y = (int) (i / ((long) xs * zs));
            return new BlockPos(box.minX() + x, box.minY() + y, box.minZ() + z);
        }

        /** Works through up to {@code budget} cells; true once the job is over. */
        boolean step(int budget) {
            switch (phase) {
                case CLEAN -> {                                   // whatever an earlier job left in the scratch plot
                    long end = Math.min(volume, cursor + budget);
                    for (; cursor < end; cursor++) {
                        BlockPos p = scratch.offset(rel(cursor));
                        if (!level.getBlockState(p).isAir()) {
                            clear(p);
                        }
                    }
                    if (cursor >= volume) {
                        phase = Phase.BUILD;
                        cursor = 0;
                    }
                }
                case BUILD -> {
                    // the chosen version's room, except that rebuilding the version it already has keeps the room
                    // this interior was built from (another mod's interior may hold another of ours)
                    boolean same = Interiors.version(record).map(v -> v.id().equals(to.id())).orElse(false);
                    ResourceLocation roomId = !same ? to.room() : Interiors.home(level.getServer(), record)
                            .filter(h -> h.level() == level && h.origin().equals(origin)).map(Interiors.Home::room)
                            .orElse(to.room());
                    Optional<StructureTemplate> room = level.getServer().getStructureManager().get(roomId);
                    if (room.isEmpty()) {
                        return finish(false, Optional.of(Component.translatableWithFallback(
                                "tardis_rb.regenerator.no_room", "The console room's template is missing")));
                    }
                    Interiors.build(level, scratch, room.get());
                    Rooms.rebuild(level, scratch, record);
                    phase = Phase.COMPARE;
                }
                case COMPARE -> {
                    long end = Math.min(volume, cursor + budget);
                    for (; cursor < end; cursor++) {
                        compare(rel(cursor));
                    }
                    if (cursor >= volume) {
                        phase = Phase.PAY;
                        cursor = 0;
                    }
                }
                case PAY -> {
                    RegenTuning r = TardisContent.tuning().interior().regenerator();
                    cost = (long) Math.ceil(at.size() * r.perBlock());
                    if (mode == Mode.SCAN) {
                        phase = Phase.TIDY;
                    } else if (mode == Mode.REGENERATE && !blockers.isEmpty()) {
                        problem = Optional.of(Component.translatableWithFallback("tardis_rb.regenerator.blocked",
                                "%s of your blocks are in the way (outlined red): move them, or force it",
                                blockers.size()));
                        phase = Phase.TIDY;
                    } else if (cost > 0 && !free && !record.useEnergy(r.energy(), cost)) {
                        problem = Optional.of(Component.translatableWithFallback("tardis_rb.regenerator.short",
                                "Needs %s %s (has %s)", cost, Energy.nameOf(r.energy()), record.energy(r.energy())));
                        phase = Phase.TIDY;
                    } else {
                        phase = Phase.APPLY;
                    }
                }
                case APPLY -> {
                    long end = Math.min(at.size(), cursor + budget);
                    for (; cursor < end; cursor++) {
                        int i = (int) cursor;
                        BlockPos p = origin.offset(BlockPos.of(at.getLong(i)));
                        if (blocked.get(i) || level.getBlockEntity(p) != null) {
                            wipe(p);                              // force: what it held goes with it
                        }
                        level.setBlock(p, want.get(i), QUIET);
                    }
                    if (cursor >= at.size()) {
                        applied = true;
                        Interiors.setVersion(record, to.id());
                        Themes.restyle(level, origin, record);        // rooms and corridors take its theme
                        unstick();
                        phase = Phase.TIDY;
                        cursor = 0;
                    }
                }
                case TIDY -> {
                    long end = Math.min(built.size(), cursor + budget);
                    for (; cursor < end; cursor++) {
                        clear(scratch.offset(BlockPos.of(built.getLong((int) cursor))));
                    }
                    if (cursor >= built.size()) {
                        BlockPos lo = scratch.offset(box.minX(), box.minY(), box.minZ());
                        BlockPos hi = scratch.offset(box.maxX() + 1, box.maxY() + 1, box.maxZ() + 1);
                        for (Entity e : level.getEntities((Entity) null, AABB.encapsulatingFullBlocks(lo, hi),
                                e -> !(e instanceof Player))) {
                            e.discard();                          // anything a template brought along
                        }
                        return finish(applied, problem);
                    }
                }
                case DONE -> {
                    return true;
                }
            }
            return false;
        }

        boolean applied;
        Optional<Component> problem = Optional.empty();

        void compare(BlockPos r) {
            BlockState fresh = level.getBlockState(scratch.offset(r));
            if (!fresh.isAir()) {
                built.add(r.asLong());
            }
            BlockPos p = origin.offset(r);
            BlockState have = level.getBlockState(p);
            if (have == fresh || KEEP.stream().anyMatch(k -> k.test(have, fresh))) {
                return;
            }
            if (have.getBlock() == fresh.getBlock()) {
                if (!have.hasBlockEntity() && !have.hasProperty(BlockStateProperties.OPEN)) {
                    at.add(r.asLong());
                    want.add(fresh);
                }
                return;
            }
            if (ours(have) || was.get(r) == have.getBlock()) {          // or the old console room's own block
                at.add(r.asLong());
                want.add(fresh);
                return;
            }
            if (fresh.isAir()) {
                return;                                           // a player's block in open space: theirs to keep
            }
            if (mode == Mode.FORCE) {
                blocked.set(at.size());
                at.add(r.asLong());
                want.add(fresh);
            }
            blockers.add(p);
        }

        void wipe(BlockPos p) {
            BlockEntity be = level.getBlockEntity(p);
            if (be instanceof Container c) {
                c.clearContent();
            }
            if (be != null) {
                level.removeBlockEntity(p);
            }
        }

        void clear(BlockPos p) {
            wipe(p);
            level.setBlock(p, Blocks.AIR.defaultBlockState(), QUIET);
        }

        /** Players the new blocks closed round go to the spawn point. */
        void unstick() {
            BlockPos lo = origin.offset(box.minX(), box.minY(), box.minZ());
            BlockPos hi = origin.offset(box.maxX() + 1, box.maxY() + 1, box.maxZ() + 1);
            BlockPos spawn = origin.offset(TardisContent.tuning().interior().spawn());
            for (ServerPlayer pl : level.getEntitiesOfClass(ServerPlayer.class, AABB.encapsulatingFullBlocks(lo, hi))) {
                if (!level.noCollision(pl, pl.getBoundingBox())) {
                    pl.teleportTo(level, spawn.getX() + 0.5, spawn.getY(), spawn.getZ() + 0.5, pl.getYRot(), 0F);
                }
            }
        }

        boolean finish(boolean applied, Optional<Component> problem) {
            phase = Phase.DONE;
            RegenTuning r = TardisContent.tuning().interior().regenerator();
            done.accept(new Report(mode, to.id(), applied, at.size(), List.copyOf(blockers), cost, r.energy(), problem));
            if (applied) {
                TardisRB.LOG.info("[regenerator] {} regenerated into {} ({}): {} blocks, {} forced", record.name(),
                        to.id(), mode, at.size(), blocked.cardinality());
            }
            return true;
        }
    }
}
