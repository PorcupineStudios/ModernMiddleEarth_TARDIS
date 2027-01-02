package com.porcupinestudios.tardisengine.world;

import com.porcupinestudios.tardisengine.EngineRegistry;
import com.porcupinestudios.tardisengine.block.FaceBlock;
import com.porcupinestudios.tardisengine.block.Parts;
import com.porcupinestudios.tardisengine.block.SensorBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/**
 * The guide's first engine, block by block as a player places it: {@code /engine example} and the tests. One of many that
 * work, and not a good one.
 */
public final class FirstEngine {
    public static final BlockPos HOT_HATCH = new BlockPos(2, 4, 2);
    public static final BlockPos BATH_HATCH = new BlockPos(8, 4, 3);
    public static final BlockPos STORE_HATCH = new BlockPos(13, 3, 2);
    public static final BlockPos VALVE = new BlockPos(4, 3, 2);
    public static final BlockPos TAP = new BlockPos(13, 1, 4);
    public static final BlockPos HEAT_SENSOR = new BlockPos(2, 2, 0);
    public static final BlockPos PRESSURE_SENSOR = new BlockPos(2, 3, 0);
    public static final BlockPos HOT = new BlockPos(2, 2, 2);
    public static final BlockPos BATH = new BlockPos(7, 3, 1);
    public static final BlockPos STORE = new BlockPos(13, 1, 2);

    private final ServerLevel level;
    private final BlockPos at;

    private FirstEngine(ServerLevel level, BlockPos at) {
        this.level = level;
        this.at = at;
    }

    public static void build(ServerLevel level, BlockPos at) {
        new FirstEngine(level, at).all();
    }

    private void all() {
        box(1, 0, 1, 3, 0, 3, Blocks.STONE);
        set(2, 0, 2, Blocks.LAVA.defaultBlockState());
        tank(1, 1, 1, 3, 4, 3);
        tank(6, 1, 0, 10, 4, 4);
        tank(12, 0, 1, 14, 3, 3);
        set(HOT_HATCH, EngineRegistry.HATCH.get().defaultBlockState());
        set(BATH_HATCH, EngineRegistry.HATCH.get().defaultBlockState());
        set(STORE_HATCH, EngineRegistry.HATCH.get().defaultBlockState());
        line(new BlockPos(3, 3, 2), EngineRegistry.VALVE.get(), VALVE, EngineRegistry.PIPE.get(), p(5, 3, 2), EngineRegistry.REACTIVE_PIPE.get(),
                p(6, 3, 2), p(7, 3, 2), p(8, 3, 2), p(9, 3, 2), p(9, 3, 1), p(9, 2, 1), p(8, 2, 1), p(8, 2, 2), p(9, 2, 2), p(10, 2, 2),
                EngineRegistry.INSULATED_PIPE.get(), p(11, 2, 2), p(11, 1, 2));
        join(p(11, 1, 2), Direction.EAST);
        for (int y = 2; y <= 3; y++) {
            set(0, y, 2, EngineRegistry.INSULATION.get().defaultBlockState());
            set(2, y, 4, EngineRegistry.INSULATION.get().defaultBlockState());
        }
        sensor(HEAT_SENSOR, Direction.NORTH, 0);
        sensor(PRESSURE_SENSOR, Direction.NORTH, 1);
        sensor(p(13, 2, 0), Direction.NORTH, 4);
        set(TAP, EngineRegistry.TAP.get().defaultBlockState().setValue(FaceBlock.FACING, Direction.SOUTH));
        for (int[] c : new int[][] {{12, 1}, {13, 2}, {14, 1}}) {
            // three lines: one alone would burn out
            int z = c[0] == 13 ? 5 : 4;
            set(c[0], 1, z, EngineRegistry.CONDUIT.get().defaultBlockState());
            set(c[0], 0, z, EngineRegistry.LAMP.get().defaultBlockState());
        }
        for (BlockPos q : new BlockPos[] {p(12, 1, 4), p(13, 1, 5), p(14, 1, 4)}) {
            BlockPos w = at.offset(q);
            level.setBlockAndUpdate(w, Block.updateFromNeighbourShapes(level.getBlockState(w), level, w));
        }
    }

    private static BlockPos p(int x, int y, int z) {
        return new BlockPos(x, y, z);
    }

    private void set(int x, int y, int z, BlockState s) {
        set(p(x, y, z), s);
    }

    private void set(BlockPos p, BlockState s) {
        level.setBlockAndUpdate(at.offset(p), s);
        if (s.getBlock() instanceof com.porcupinestudios.tardisengine.block.ShellBlock) {
            BlockPos w = at.offset(p);
            level.setBlockAndUpdate(w, Block.updateFromNeighbourShapes(s, level, w));
        }
    }

    private void box(int x0, int y0, int z0, int x1, int y1, int z1, Block b) {
        for (BlockPos p : BlockPos.betweenClosed(x0, y0, z0, x1, y1, z1)) {
            set(p.immutable(), b.defaultBlockState());
        }
    }

    private void tank(int x0, int y0, int z0, int x1, int y1, int z1) {
        for (BlockPos p : BlockPos.betweenClosed(x0, y0, z0, x1, y1, z1)) {
            boolean inside = p.getX() > x0 && p.getX() < x1 && p.getY() > y0 && p.getY() < y1 && p.getZ() > z0 && p.getZ() < z1;
            if (!inside) {
                set(p.immutable(), EngineRegistry.TANK_WALL.get().defaultBlockState());
            } else {
                set(p.immutable(), Blocks.AIR.defaultBlockState());
            }
        }
    }

    /** Pipes one after the other, each placed against the last. */
    private void line(BlockPos from, Object... run) {
        BlockPos last = from;
        Block now = null;
        for (Object o : run) {
            if (o instanceof Block b) {
                now = b;
            } else {
                BlockPos q = (BlockPos) o;
                set(q, now.defaultBlockState());
                join(q, Direction.fromDelta(last.getX() - q.getX(), last.getY() - q.getY(), last.getZ() - q.getZ()));
                last = q;
            }
        }
    }

    private void join(BlockPos q, Direction d) {
        BlockPos w = at.offset(q);
        level.setBlockAndUpdate(w, level.getBlockState(w).setValue(Parts.side(d), true));
    }

    private void sensor(BlockPos q, Direction face, int head) {
        set(q, EngineRegistry.SENSOR.get().defaultBlockState().setValue(FaceBlock.FACING, face));
        if (level.getBlockEntity(at.offset(q)) instanceof SensorBlockEntity b) {
            b.fit(new ItemStack(EngineRegistry.HEADS.get(head).get()));
        }
    }
}
