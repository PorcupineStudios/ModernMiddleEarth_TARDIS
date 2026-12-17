package com.porcupinestudios.ringbearer.api.client.map;

import com.porcupinestudios.ringbearer.api.map.ink.MapRegion;
import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;

/**
 * Reads the chunks this client has into the map: each column's top block (its texture's colour, tinted), the height,
 * water depth and biome. Chunks are read as they arrive, a few each tick, and those round the player again every few
 * seconds so building shows. What a client has seen is what its map knows: the fog of war is this.
 */
public final class ChunkScanner {
    private static final int RESCAN_TICKS = 100;
    private static final int MAX_WATER = 64;

    private static final ArrayDeque<Long> QUEUE = new ArrayDeque<>();
    private static final Set<Long> QUEUED = new HashSet<>();
    private static ResourceKey<net.minecraft.world.level.Level> queuedFor;
    private static int ticks;

    private ChunkScanner() {}

    /** A chunk arrived. */
    public static void loaded(ClientLevel level, ChunkPos pos) {
        if (queuedFor != level.dimension()) {
            reset(level.dimension());
        }
        if (QUEUED.add(pos.toLong())) {
            QUEUE.add(pos.toLong());
        }
    }

    private static void reset(ResourceKey<net.minecraft.world.level.Level> dim) {
        QUEUE.clear();
        QUEUED.clear();
        queuedFor = dim;
    }

    public static void tick(Minecraft mc) {
        ClientLevel level = mc.level;
        MapStore store = MapStore.current();
        if (level == null || mc.player == null || store == null) {
            return;
        }
        if (queuedFor != level.dimension()) {
            reset(level.dimension());
        }
        if (++ticks % RESCAN_TICKS == 0) {
            int r = MapClientConfig.RESCAN_RADIUS.get();
            ChunkPos at = mc.player.chunkPosition();
            for (int dz = -r; dz <= r; dz++) {
                for (int dx = -r; dx <= r; dx++) {
                    long k = ChunkPos.asLong(at.x + dx, at.z + dz);
                    if (QUEUED.add(k)) {
                        QUEUE.add(k);
                    }
                }
            }
        }
        MapStore.Dim dim = store.dim(level.dimension());
        int budget = MapClientConfig.CHUNKS_PER_TICK.get();
        int tries = QUEUE.size();
        while (budget > 0 && tries-- > 0 && !QUEUE.isEmpty()) {
            long k = QUEUE.poll();
            int cx = ChunkPos.getX(k);
            int cz = ChunkPos.getZ(k);
            LevelChunk chunk = level.getChunkSource().getChunk(cx, cz, false);
            if (chunk == null || chunk.isEmpty()) {
                QUEUED.remove(k);
                continue;
            }
            MapRegion region = dim.get(cx >> 5, cz >> 5);
            if (region == null) {
                QUEUE.add(k); // its region is still loading: later
                continue;
            }
            QUEUED.remove(k);
            scan(level, chunk, region);
            dim.noteKnown(region.key());
            budget--;
        }
    }

    /** Reads one chunk's columns into its region. */
    static void scan(ClientLevel level, LevelChunk chunk, MapRegion region) {
        ChunkPos cp = chunk.getPos();
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        int minY = level.getMinBuildHeight();
        for (int z = 0; z < 16; z++) {
            for (int x = 0; x < 16; x++) {
                int wx = cp.getMinBlockX() + x;
                int wz = cp.getMinBlockZ() + z;
                int y = chunk.getHeight(Heightmap.Types.WORLD_SURFACE, x, z);
                int lx = wx & (MapRegion.SIZE - 1);
                int lz = wz & (MapRegion.SIZE - 1);
                int surface = Integer.MIN_VALUE;
                int depth = 0;
                int color = 0;
                BlockState top = null;
                while (y >= minY) {
                    pos.set(wx, y, wz);
                    BlockState s = chunk.getBlockState(pos);
                    if (s.isAir() || s.getRenderShape() == RenderShape.INVISIBLE && s.getFluidState().isEmpty()) {
                        y--;
                        continue;
                    }
                    if (isWater(s)) {
                        if (surface == Integer.MIN_VALUE) {
                            surface = y;
                        }
                        depth++;
                        if (depth > MAX_WATER) {
                            top = s;
                            break;
                        }
                        y--;
                        continue;
                    }
                    int c = MapBlockColors.color(s, level, pos);
                    if (c == 0) {
                        y--;
                        continue;
                    }
                    color = c;
                    top = s;
                    if (surface == Integer.MIN_VALUE) {
                        surface = y;
                    }
                    break;
                }
                if (top == null || surface == Integer.MIN_VALUE) {
                    continue;
                }
                if (color == 0) {
                    color = 0xFF2A3A55; // deep water's dark bed
                }
                Holder<Biome> biome = chunk.getNoiseBiome(x >> 2, (surface - (depth > 0 ? depth : 0)) >> 2, z >> 2);
                ResourceLocation biomeId = biome.unwrapKey().map(ResourceKey::location).orElse(null);
                ResourceLocation blockId = BuiltInRegistries.BLOCK.getKey(top.getBlock());
                region.set(lx, lz, surface, color, depth, biomeId, blockId);
            }
        }
        region.explore((cp.x & (MapRegion.CHUNKS - 1)), (cp.z & (MapRegion.CHUNKS - 1)));
    }

    /** Water to look through: water itself and plants that live in it, not a waterlogged stair. */
    private static boolean isWater(BlockState s) {
        if (!s.getFluidState().is(FluidTags.WATER)) {
            return false;
        }
        return s.getRenderShape() == RenderShape.INVISIBLE || s.is(net.minecraft.world.level.block.Blocks.WATER)
                || s.is(net.minecraft.world.level.block.Blocks.BUBBLE_COLUMN)
                || s.is(net.minecraft.world.level.block.Blocks.SEAGRASS)
                || s.is(net.minecraft.world.level.block.Blocks.TALL_SEAGRASS)
                || s.is(net.minecraft.world.level.block.Blocks.KELP)
                || s.is(net.minecraft.world.level.block.Blocks.KELP_PLANT);
    }
}
