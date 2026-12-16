package com.porcupinestudios.stormlight.world;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.FeatureConfiguration;

/**
 * Kasitor, Iri's great port ({@code stormlight_archive:kasitor}; docs/plans/roshar-regions/iri.md). Canon (TWoK Interlude
 * 5; Fandom: Kasitor, Iri; Coppermind via search; paraphrased): Iri's second city after Rall Elorim, a port on a bay
 * near a small range of mountains, where the vast spren Cusicesh rises from the water each morning (the city keeps its
 * time by him) and crowds watch from a viewing platform by the docks; the Iriali have golden skin and hair and paint
 * their skin with colours and patterns.
 *
 * <p>Ours (guesses, past the bay, the docks and the viewing place; brick is unconfirmed by the canon check): brick
 * houses with hipped tile roofs and a painted band of colour, stepping gently with the land; a brick quay along the
 * shore with long warehouses behind it and moles running out into the bay round the harbour; and, where the city meets
 * the water nearest its middle, a half ring of steps facing the bay, our form of the viewing platform, where
 * the city gathers to watch Cusicesh rise. City-scale: each column follows from {@link #kind}.
 */
public class KasitorFeature extends Feature<KasitorFeature.Config> {
    public record Config(int x, int z, int radius, int baseY, BlockState brick, BlockState corner, BlockState roof,
                         BlockState street, BlockState window, BlockState door, List<BlockState> paint, BlockState cap)
            implements FeatureConfiguration {
        public static final Codec<Config> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.INT.fieldOf("x").forGetter(Config::x),
                Codec.INT.fieldOf("z").forGetter(Config::z),
                Codec.intRange(40, 300).fieldOf("radius").forGetter(Config::radius),
                Codec.INT.optionalFieldOf("base_y", Integer.MIN_VALUE).forGetter(Config::baseY),
                BlockState.CODEC.fieldOf("brick").forGetter(Config::brick),
                BlockState.CODEC.fieldOf("corner").forGetter(Config::corner),
                BlockState.CODEC.fieldOf("roof").forGetter(Config::roof),
                BlockState.CODEC.fieldOf("street").forGetter(Config::street),
                BlockState.CODEC.fieldOf("window").forGetter(Config::window),
                BlockState.CODEC.fieldOf("door").forGetter(Config::door),
                BlockState.CODEC.listOf().fieldOf("paint").forGetter(Config::paint),
                BlockState.CODEC.fieldOf("cap").forGetter(Config::cap)).apply(i, Config::new));
    }

    /** House lots LOT square, the house HOUSE square; moles every MOLE blocks out to MOLE_LEN; the watching steps'
     *  inner and outer radius; the harbour's reach round them, where the moles stand. */
    static final int LOT = 9, HOUSE = 6, MOLE = 22, MOLE_LEN = 30, HARBOUR = 60, STEPS_IN = 5, STEPS_OUT = 15, CLEAR = 12;

    private static final Map<Config, int[]> SHORES = new ConcurrentHashMap<>();

    public KasitorFeature() {
        super(Config.CODEC);
    }

    /** The point of the shore nearest the city's middle, toward the sea (from the map; in a test, west of the middle
     *  where the copy puts its water). */
    static int[] shore(Config c, WorldGenLevel level) {
        return SHORES.computeIfAbsent(c, k -> {
            if (k.baseY() != Integer.MIN_VALUE) {
                return new int[] {-k.radius() / 3, 0};
            }
            RosharMap map = RosharMap.get();
            int[] best = {0, 0};
            double bestD = 1e9;
            for (int a = 0; a < 32; a++) {
                double ang = a * Math.PI / 16;
                for (int r = 0; r < k.radius(); r += 2) {
                    int sx = (int) (r * Math.cos(ang)), sz = (int) (r * Math.sin(ang));
                    if (map.surfaceAt(k.x() + sx, k.z() + sz) < 63) {
                        if (r < bestD) {
                            bestD = r;
                            best = new int[] {sx, sz};
                        }
                        break;
                    }
                }
            }
            return best;
        });
    }

    static boolean lot(Config c, int i, int j, int[] shore) {
        int x0 = i * LOT + 1, z0 = j * LOT + 1, x1 = x0 + HOUSE - 1, z1 = z0 + HOUSE - 1;
        if (Math.hypot(Math.max(Math.abs(x0), Math.abs(x1)), Math.max(Math.abs(z0), Math.abs(z1))) > c.radius() - 2) {
            return false;
        }
        if (Math.hypot((x0 + x1) / 2.0 - shore[0], (z0 + z1) / 2.0 - shore[1]) < STEPS_OUT + 6) {
            return false;
        }
        if (Math.abs(x0 + 2) <= 5 || Math.abs(z0 + 2) <= 5) {
            return false;                                                        // the two streets through the middle
        }
        return hash(i, j, 3) > 0.12;
    }

    private int base(Config c, int x, int z) {
        return c.baseY() != Integer.MIN_VALUE ? c.baseY() : Math.max(64, Mth.floor(RosharMap.get().surfaceAt(x, z)));
    }

    @Override
    public boolean place(FeaturePlaceContext<Config> ctx) {
        WorldGenLevel level = ctx.level();
        Config c = ctx.config();
        int x0 = (ctx.origin().getX() >> 4) << 4, z0 = (ctx.origin().getZ() >> 4) << 4;
        double near = Math.hypot(Math.max(0, Math.abs(x0 + 8 - c.x()) - 8), Math.max(0, Math.abs(z0 + 8 - c.z()) - 8));
        if (near > c.radius() + MOLE_LEN + 1) {
            return false;
        }
        int[] shore = shore(c, level);
        int sea = c.baseY() != Integer.MIN_VALUE ? c.baseY() - 1 : level.getSeaLevel();
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
        boolean any = false;
        for (int x = x0; x < x0 + 16; x++) {
            for (int z = z0; z < z0 + 16; z++) {
                int rx = x - c.x(), rz = z - c.z();
                double d = Math.hypot(rx, rz);
                if (d > c.radius() + MOLE_LEN) {
                    continue;
                }
                int ground = FeatureSurface.height(level, x, z);
                boolean water = !level.getBlockState(m.set(x, ground - 1, z)).getFluidState().isEmpty();
                if (water) {
                    if (Math.hypot(rx - shore[0], rz - shore[1]) < HARBOUR) {     // the harbour round the steps
                        any |= mole(level, m, x, z, rx, rz, ground, d, c);
                    }
                    continue;
                }
                if (d > c.radius()) {
                    continue;
                }
                any = true;
                if (quay(level, x, z, ground)) {                                  // the quay along the water's edge
                    for (int y = ground - 1; y <= sea + 1; y++) {
                        level.setBlock(m.set(x, y, z), c.street(), 2);
                    }
                    continue;
                }
                double sd = Math.hypot(rx - shore[0], rz - shore[1]);
                if (sd >= STEPS_IN && sd <= STEPS_OUT) {                          // the steps facing the bay
                    int h = 1 + (int) ((sd - STEPS_IN) / 2);
                    int b = Math.max(ground, sea + 1);
                    for (int y = ground - 1; y < b + h; y++) {
                        level.setBlock(m.set(x, y, z), c.brick(), 2);
                    }
                    level.setBlock(m.set(x, b + h - 1, z), ((int) sd & 1) == 0 ? c.corner() : c.street(), 2);
                    clear(level, m, x, z, b + h, 6);
                    continue;
                }
                int i = Math.floorDiv(rx, LOT), j = Math.floorDiv(rz, LOT);
                int lx = Math.floorMod(rx, LOT), lz = Math.floorMod(rz, LOT);
                if (lx >= 1 && lx <= HOUSE && lz >= 1 && lz <= HOUSE && lot(c, i, j, shore)) {
                    int floor = base(c, c.x() + i * LOT + 3, c.z() + j * LOT + 3) + 1;
                    for (int y = Math.min(ground, floor) - 1; y < floor; y++) {
                        level.setBlock(m.set(x, y, z), c.brick(), 2);
                    }
                    clear(level, m, x, z, floor, CLEAR + Math.max(0, ground - floor));
                    house(level, m, x, z, lx - 1, lz - 1, floor, i, j, c);
                } else if (Math.abs(rx) <= 2 || Math.abs(rz) <= 2) {
                    level.setBlock(m.set(x, ground - 1, z), c.street(), 2);
                    clear(level, m, x, z, ground, 3);
                }
            }
        }
        return any;
    }

    private static boolean quay(WorldGenLevel level, int x, int z, int ground) {
        for (int[] o : new int[][] {{1, 0}, {-1, 0}, {0, 1}, {0, -1}, {2, 0}, {-2, 0}, {0, 2}, {0, -2}}) {
            int g = FeatureSurface.height(level, x + o[0], z + o[1]);
            if (!level.getBlockState(new BlockPos(x + o[0], g - 1, z + o[1])).getFluidState().isEmpty()) {
                return true;
            }
        }
        return false;
    }

    private static void clear(WorldGenLevel level, BlockPos.MutableBlockPos m, int x, int z, int from, int height) {
        for (int y = from; y < from + height; y++) {
            if (!level.getBlockState(m.set(x, y, z)).isAir()) {
                level.setBlock(m, Blocks.AIR.defaultBlockState(), 2);
            }
        }
    }

    /** The moles: brick piers running out into the bay on the diagonal, a lamp-capped post at the end. */
    private static boolean mole(WorldGenLevel level, BlockPos.MutableBlockPos m, int x, int z, int rx, int rz, int surface,
                                double d, Config c) {
        int line = Math.floorMod(rx - rz, MOLE);
        if (line > 2 || d > c.radius() + MOLE_LEN) {
            return false;
        }
        for (int y = surface; y > surface - 12; y--) {
            m.set(x, y, z);
            if (y == surface || !level.getBlockState(m).getFluidState().isEmpty()) {
                level.setBlock(m, y == surface ? c.street() : c.brick(), 2);
            } else {
                break;
            }
        }
        if (line != 1 && ((rx + rz) & 7) == 0) {
            level.setBlock(m.set(x, surface + 1, z), c.cap(), 2);                // bollards
        }
        return true;
    }

    /** An Iriali house: brick walls on mud-brick corners, a painted band of colour, windows each side, a door south or
     *  north, a hipped roof of tiles. */
    private static void house(WorldGenLevel level, BlockPos.MutableBlockPos m, int x, int z, int hx, int hz, int floor,
                              int i, int j, Config c) {
        int last = HOUSE - 1, wallH = hash(i, j, 5) < 0.3 ? 6 : 4;
        boolean west = hx == 0, east = hx == last, north = hz == 0, south = hz == last;
        boolean wall = west || east || north || south, corner = (west || east) && (north || south);
        BlockState paint = c.paint().isEmpty() ? c.brick() : c.paint().get((int) (hash(i, j, 6) * c.paint().size()) % c.paint().size());
        boolean doorSouth = j < 0;
        level.setBlock(m.set(x, floor - 1, z), c.street(), 2);
        if (wall) {
            for (int y = floor; y < floor + wallH; y++) {
                m.set(x, y, z);
                boolean door = (doorSouth ? south : north) && (hx == 2 || hx == 3) && y < floor + 2 && hx == 2;
                if (door) {
                    BlockState d = c.door();
                    if (d.hasProperty(BlockStateProperties.HORIZONTAL_FACING)) {
                        d = d.setValue(BlockStateProperties.HORIZONTAL_FACING, doorSouth ? Direction.SOUTH : Direction.NORTH);
                    }
                    if (d.hasProperty(BlockStateProperties.DOUBLE_BLOCK_HALF)) {
                        d = d.setValue(BlockStateProperties.DOUBLE_BLOCK_HALF, y == floor ? DoubleBlockHalf.LOWER : DoubleBlockHalf.UPPER);
                    }
                    level.setBlock(m, d, 2);
                } else if (corner) {
                    level.setBlock(m, c.corner(), 2);
                } else if (y == floor + 2 && (west || east ? hz % 2 == 0 : hx % 2 == 1)) {
                    BlockState w = c.window();
                    if (w.hasProperty(BlockStateProperties.NORTH)) {
                        w = (west || east) ? w.setValue(BlockStateProperties.NORTH, true).setValue(BlockStateProperties.SOUTH, true)
                                : w.setValue(BlockStateProperties.EAST, true).setValue(BlockStateProperties.WEST, true);
                    }
                    level.setBlock(m, w, 2);
                } else {
                    level.setBlock(m, y == floor + wallH - 1 ? paint : c.brick(), 2);
                }
            }
        }
        int ring = Math.min(Math.min(hx, last - hx), Math.min(hz, last - hz));
        int ry = floor + wallH + ring;
        if (ring >= 2) {
            level.setBlock(m.set(x, ry, z), c.cap(), 2);
            return;
        }
        Direction facing = ring == hx ? Direction.EAST : ring == last - hx ? Direction.WEST : ring == hz ? Direction.SOUTH : Direction.NORTH;
        BlockState s = c.roof();
        if (s.hasProperty(BlockStateProperties.HORIZONTAL_FACING)) {
            s = s.setValue(BlockStateProperties.HORIZONTAL_FACING, facing);
        }
        if (s.hasProperty(BlockStateProperties.HALF)) {
            s = s.setValue(BlockStateProperties.HALF, Half.BOTTOM);
        }
        level.setBlock(m.set(x, ry, z), s, 2);
        if (ring > 0) {
            level.setBlock(m.set(x, ry - 1, z), c.brick(), 2);
        }
    }

    private static double hash(int a, int b, int salt) {
        long h = a * 3129871L ^ b * 116129781L ^ salt * 0x9E3779B97F4A7C15L;
        h = h * h * 42317861L + h * 11L;
        return ((h >>> 16) & 0xffff) / 65536.0;
    }
}
