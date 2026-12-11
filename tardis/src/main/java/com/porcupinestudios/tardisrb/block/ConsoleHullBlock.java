package com.porcupinestudios.tardisrb.block;

import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * The console's body is wider than its block (the Create body is 3.6 blocks across, 2026-12-08; the Capaldi one was
 * 2.6), so these invisible blocks stand in the 24 cells of the 5 x 5 square round it, each holding its share of the
 * console's hexagon up to the rim. {@code part}
 * picks the cell ({@link #CELLS}, the same order as {@code tools/capaldi.py}'s HULL_CELLS). The console block itself
 * uses {@link #shape(int, int)} for the middle cell.
 */
public final class ConsoleHullBlock extends CollisionOnlyBlock {
    /** The cells round the console block (x, z offsets), in {@code part} order. */
    public static final int[][] CELLS = cells();
    public static final IntegerProperty PART = IntegerProperty.create("part", 0, CELLS.length - 1);
    /** The hexagon's centre (the time rotor's axis) from the console block's corner, its apothem and height. */
    private static final double CX = 0.5;
    private static final double CZ = 0.25;
    private static final double APOTHEM = 1.74;
    private static final int HEIGHT_PX = 12;
    /** The body's top (tools/create_console.py): the rim lip's height, the panels' slope, the rotor socket's reach. */
    private static final double RIM = 0.72;
    private static final double SLOPE = 15.0;
    private static final double SOCKET = 0.55;
    private static final VoxelShape[] SHAPES = new VoxelShape[CELLS.length];

    static {
        for (int i = 0; i < CELLS.length; i++) {
            SHAPES[i] = shape(CELLS[i][0], CELLS[i][1]);
        }
    }

    /** The 5 x 5 square round the console block without its middle, z rows then x (as tools/capaldi.py). */
    private static int[][] cells() {
        int[][] out = new int[24][];
        int i = 0;
        for (int z = -2; z <= 2; z++) {
            for (int x = -2; x <= 2; x++) {
                if (x != 0 || z != 0) {
                    out[i++] = new int[] {x, z};
                }
            }
        }
        return out;
    }

    public ConsoleHullBlock(Properties properties) {
        super(properties, Shapes.empty());
        registerDefaultState(stateDefinition.any().setValue(PART, 0));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(PART);
    }

    @Override
    protected VoxelShape collision(BlockState state) {
        return SHAPES[state.getValue(PART)];
    }

    /**
     * The part of the console's hexagon (flat sides facing the panels: north, south and every 60 degrees) in the cell
     * {@code dx, dz} from the console block, built from 2 px columns that follow the body's top (Kayla 2026-12-10: "the
     * Tardis console doesn't have collision": it stopped at the rim, 12 px, so a jump put players on top and inside the
     * panels and the rotor). Each column is as high as the panels over it (the rim lip at {@link #RIM}, rising
     * {@link #SLOPE} degrees inward) and the socket round the rotor stands 24 px (a jump can't clear it).
     */
    public static VoxelShape shape(int dx, int dz) {
        VoxelShape out = Shapes.empty();
        double tan = Math.tan(Math.toRadians(SLOPE));
        for (int i = 0; i < 8; i++) {
            for (int k = 0; k < 8; k++) {
                double x = dx + (i * 2 + 1) / 16.0 - CX;
                double z = dz + (k * 2 + 1) / 16.0 - CZ;
                double d = 0;                                     // hexagonal distance from the axis
                for (int side = 0; side < 6; side++) {
                    double a = Math.toRadians(side * 60);
                    d = Math.max(d, x * Math.sin(a) + z * Math.cos(a));
                }
                if (d > APOTHEM) {
                    continue;
                }
                double top = d < SOCKET ? 1.5 : Math.min(1.5, RIM + (APOTHEM - d) * tan);
                int h = Math.max(HEIGHT_PX, (int) Math.ceil(top * 16));
                out = Shapes.or(out, Block.box(i * 2, 0, k * 2, i * 2 + 2, h, k * 2 + 2));
            }
        }
        return out.optimize();
    }
}
