package com.porcupinestudios.tardisrb.creature.kantrofarri.dream;

import com.porcupinestudios.tardisrb.creature.kantrofarri.Kantrofarri;
import com.porcupinestudios.tardisrb.creature.kantrofarri.KantrofarriTuning;
import it.unimi.dsi.fastutil.longs.LongArrays;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.QuartPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Container;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.decoration.HangingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;

/**
 * Makes and clears dreams' places a few thousand blocks a tick, column by column from the middle out. Jobs aren't
 * kept: {@link Dreams} starts them again when the server does.
 */
final class DreamPlaces {
    /** Told to clients, no neighbour updates, no drops. */
    private static final int QUIET = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS;

    private final ArrayDeque<Job> jobs = new ArrayDeque<>();

    /** A walk over a dream's columns; returns blocks looked at for each. */
    private abstract static class Job {
        final Dream dream;
        final Runnable done;
        final long[] columns;
        int at;

        Job(Dream dream, Runnable done) {
            this.dream = dream;
            this.done = done;
            int r = dream.radius();
            columns = new long[(2 * r + 1) * (2 * r + 1)];
            int n = 0;
            for (int x = -r; x <= r; x++) {
                for (int z = -r; z <= r; z++) {
                    columns[n++] = ChunkPos.asLong(x, z);
                }
            }
            LongArrays.quickSort(columns, (a, b) -> Integer.compare(far(a), far(b)));
        }

        static int far(long c) {
            int x = ChunkPos.getX(c);
            int z = ChunkPos.getZ(c);
            return x * x + z * z;
        }

        abstract int column(int dx, int dz);

        void finish() {
            done.run();
        }
    }

    void make(ServerLevel from, ServerLevel to, Dream dream, Runnable done) {
        jobs.addFirst(new Copy(from, to, dream, done)); // somebody is waiting with their eyes shut
    }

    void clear(ServerLevel level, Dream dream, Runnable done) {
        jobs.addLast(new Clear(level, dream, done));
    }

    void tick() {
        int left = KantrofarriTuning.get().dream().blocksPerTick();
        while (left > 0 && !jobs.isEmpty()) {
            Job j = jobs.peekFirst();
            while (left > 0 && j.at < j.columns.length) {
                long c = j.columns[j.at++];
                left -= 8 + j.column(ChunkPos.getX(c), ChunkPos.getZ(c));
            }
            if (j.at >= j.columns.length) {
                jobs.remove(j);
                j.finish();
            }
        }
    }

    private static final class Copy extends Job {
        private final ServerLevel from;
        private final ServerLevel to;
        private final List<Tells.Tell> swaps;
        private final boolean tangerines;
        private final LongSet coloured = new LongOpenHashSet();
        private final int up = KantrofarriTuning.get().dream().up();

        Copy(ServerLevel from, ServerLevel to, Dream dream, Runnable done) {
            super(dream, done);
            this.from = from;
            this.to = to;
            this.swaps = Tells.of(dream).filter(t -> t.type() == Tells.Type.SWAP).toList();
            this.tangerines = Tells.of(dream).anyMatch(t -> t.type() == Tells.Type.TANGERINES);
        }

        @Override
        int column(int dx, int dz) {
            BlockPos c = dream.centre();
            BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos(c.getX() + dx, 0, c.getZ() + dz);
            biomes(dream.in(p));
            from.getChunk(p); // loads it, should the sleeper's friends have wandered off
            int bottom = Math.max(from.getMinBuildHeight(), c.getY() - dream.down());
            int top = Math.min(from.getHeight(Heightmap.Types.WORLD_SURFACE, p.getX(), p.getZ()), c.getY() + up);
            boolean edge = Math.abs(dx) == dream.radius() || Math.abs(dz) == dream.radius();
            BlockState haze = Kantrofarri.HAZE.get().defaultBlockState();
            // the underside: a floor of haze a block under the lowest layer copied, so nothing falls out
            to.setBlock(dream.in(p.setY(bottom - 1)), haze, QUIET);
            for (int y = bottom; y < top; y++) {
                BlockState s = from.getBlockState(p.setY(y));
                if (s.isAir()) {
                    continue;
                }
                s = !Kantrofarri.dreamable(s) || edge && !s.getFluidState().isEmpty() ? haze
                        : Tells.change(swaps, s, net.minecraft.util.Mth.getSeed(p) + dream.id()).mirror(dream.mirror());
                BlockPos at = dream.in(p);
                to.setBlock(at, s, QUIET);
                if (s.hasBlockEntity()) {
                    fill(p, at);
                }
            }
            return Math.max(0, top - bottom);
        }

        /** The real place's biomes, for its colours, sky and fog, a chunk at a time. */
        private void biomes(BlockPos at) {
            var chunk = to.getChunkAt(at);
            if (coloured.add(chunk.getPos().toLong())) {
                chunk.fillBiomesFromNoise((x, y, z, sampler) -> from.getBiome(dream.out(new BlockPos(
                        QuartPos.toBlock(x) + 2, QuartPos.toBlock(y) + 2, QuartPos.toBlock(z) + 2))),
                        to.getChunkSource().randomState().sampler());
                chunk.setUnsaved(true);
            }
        }

        /**
         * What is in a dreamt container, sign or machine: the same as in the real one, or the first chest opened would
         * give the dream away. It is all lost on waking.
         */
        private void fill(BlockPos real, BlockPos at) {
            BlockEntity be = to.getBlockEntity(at);
            BlockEntity was = from.getBlockEntity(real);
            if (be != null && was != null && be.getType() == was.getType()) {
                CompoundTag tag = was.saveCustomOnly(from.registryAccess());
                tag.remove("linked"); // a dreamt machine has nothing to do with a real TARDIS
                be.loadWithComponents(tag, to.registryAccess());
                be.setChanged();
            }
            if (be instanceof SignBlockEntity sign) {
                sign.updateText(t -> t.setMessage(1, Component.translatable("tardis_rb.dream.long_story")), true);
            } else if (tangerines && be instanceof Container box && box.getContainerSize() >= 5) {
                int slot = box.getContainerSize() / 2;
                for (int i = 0; i < box.getContainerSize() && !box.getItem(slot).isEmpty(); i++) {
                    slot = i;
                }
                box.setItem(slot, new ItemStack(Kantrofarri.TANGERINE.get()));
            }
        }

        @Override
        void finish() {
            creatures();
            super.finish();
        }

        /** Dream copies of the harmless creatures that were about. */
        private void creatures() {
            int left = 32;
            BlockPos c = dream.centre();
            for (Entity e : from.getEntities((Entity) null, new net.minecraft.world.phys.AABB(c)
                    .inflate(dream.radius() - 2, dream.down() - 2, dream.radius() - 2),
                    x -> !(x instanceof Player) && x.getType().is(Kantrofarri.COPIED))) {
                CompoundTag tag = new CompoundTag();
                if (left-- <= 0 || !e.saveAsPassenger(tag)) {
                    continue;
                }
                for (String own : new String[] {"UUID", "Passengers", "leash", "Brain", "Offers",
                        "neoforge:attachments"}) {
                    tag.remove(own);
                }
                tag.put("Pos", pos(dream.in(e.position())));
                if (tag.contains("TileX")) { // pictures and frames: the block they are in
                    BlockPos in = dream.in(new BlockPos(tag.getInt("TileX"), tag.getInt("TileY"), tag.getInt("TileZ")));
                    tag.putInt("TileX", in.getX());
                    tag.putInt("TileY", in.getY());
                    tag.putInt("TileZ", in.getZ());
                }
                EntityType.create(tag, to).ifPresent(copy -> {
                    if (copy instanceof HangingEntity) {
                        copy.mirror(dream.mirror());
                    } else {
                        copy.setYRot(dream.in(e.getYRot()));
                        copy.setYHeadRot(copy.getYRot());
                    }
                    to.addFreshEntity(copy);
                });
            }
        }

        private static ListTag pos(net.minecraft.world.phys.Vec3 v) {
            ListTag l = new ListTag();
            l.add(net.minecraft.nbt.DoubleTag.valueOf(v.x));
            l.add(net.minecraft.nbt.DoubleTag.valueOf(v.y));
            l.add(net.minecraft.nbt.DoubleTag.valueOf(v.z));
            return l;
        }
    }

    private static final class Clear extends Job {
        private final ServerLevel level;

        Clear(ServerLevel level, Dream dream, Runnable done) {
            super(dream, done);
            this.level = level;
        }

        @Override
        int column(int dx, int dz) {
            BlockPos m = dream.middle();
            BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos(m.getX() + dx, 0, m.getZ() + dz);
            level.getChunk(p);
            int bottom = Math.max(level.getMinBuildHeight(), m.getY() - dream.down() - 1);
            int top = level.getHeight(Heightmap.Types.WORLD_SURFACE, p.getX(), p.getZ());
            for (int y = top - 1; y >= bottom; y--) {
                if (!level.getBlockState(p.setY(y)).isAir()) {
                    level.removeBlockEntity(p);
                    level.setBlock(p, Blocks.AIR.defaultBlockState(), QUIET);
                }
            }
            return Math.max(0, top - bottom);
        }

        @Override
        void finish() {
            List<Entity> left = new ArrayList<>(level.getEntities((Entity) null, dream.bounds(8),
                    e -> !(e instanceof Player)));
            left.forEach(Entity::discard);
            super.finish();
        }
    }

    /** Somewhere to stand near a place in a dream: on top of the ground at that spot. */
    static net.minecraft.world.phys.Vec3 standing(ServerLevel level, BlockPos near, RandomSource random, int from, int to) {
        for (int i = 0; i < 24; i++) {
            double a = random.nextDouble() * Math.PI * 2;
            double d = from + random.nextDouble() * (to - from);
            BlockPos.MutableBlockPos p = BlockPos.containing(near.getX() + Math.cos(a) * d, near.getY() + 4,
                    near.getZ() + Math.sin(a) * d).mutable();
            for (int k = 0; k < 10; k++, p.move(Direction.DOWN)) {
                if (level.getBlockState(p.below()).isFaceSturdy(level, p.below(), Direction.UP)
                        && level.getBlockState(p).getCollisionShape(level, p).isEmpty()
                        && level.getBlockState(p.above()).getCollisionShape(level, p.above()).isEmpty()) {
                    return p.getBottomCenter();
                }
            }
        }
        return null;
    }
}
