package com.porcupinestudios.stormlight.world;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.FeatureConfiguration;

/**
 * Rossen Dar, Marat's port ({@code stormlight_archive:rossen_dar}; docs/plans/roshar-regions/hexi.md). Canon (Coppermind's
 * Rossen Dar and Marat pages via search; paraphrased): a city on the Southern Depths coast near the Tukari border, west
 * of Jabom, perhaps Marat's capital and the centre of its trade; foreign merchants crowd its bazaar for fine housewares;
 * a cluster of luxury villas built entirely of crem stands in its northern reaches; Marat's cities are loosely tied and
 * tribally run under one highprince, whom they call "elder brother" (Oathbringer 106).
 *
 * <p>Ours (guesses past those): low flat-roofed courtyard houses of dried crem on a grid of earth streets, each round a
 * small open court, with a parapet of hardened crem; by the harbour an open-air bazaar of canopied stalls laid with
 * wares; a crem quay and piers running south into the sea; and in the north the villas, walled compounds of fresh and
 * hardened crem round a garden court of Marat grain, a domed hall at the back. City-scale: each column follows from
 * its place in the plan.
 */
public class RossenDarFeature extends Feature<RossenDarFeature.Config> {
    public record Config(int x, int z, int radius, int baseY, BlockState dried, BlockState hard, BlockState fresh,
                         BlockState street, BlockState garden, List<BlockState> canopies, List<BlockState> wares, String style,
                         int stagger)
            implements FeatureConfiguration {
        public static final Codec<Config> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.INT.fieldOf("x").forGetter(Config::x),
                Codec.INT.fieldOf("z").forGetter(Config::z),
                Codec.intRange(40, 300).fieldOf("radius").forGetter(Config::radius),
                Codec.INT.optionalFieldOf("base_y", Integer.MIN_VALUE).forGetter(Config::baseY),
                BlockState.CODEC.fieldOf("dried").forGetter(Config::dried),
                BlockState.CODEC.fieldOf("hard").forGetter(Config::hard),
                BlockState.CODEC.fieldOf("fresh").forGetter(Config::fresh),
                BlockState.CODEC.fieldOf("street").forGetter(Config::street),
                BlockState.CODEC.fieldOf("garden").forGetter(Config::garden),
                BlockState.CODEC.listOf().fieldOf("canopies").forGetter(Config::canopies),
                BlockState.CODEC.listOf().fieldOf("wares").forGetter(Config::wares),
                Codec.STRING.optionalFieldOf("style", "courtyard").forGetter(Config::style),
                Codec.intRange(0, 9).optionalFieldOf("stagger", 0).forGetter(Config::stagger)).apply(i, Config::new));
    }

    /** Town cells CELL square (a 2-wide street on the north and west of each); villa cells twice that; the bazaar's
     *  radius and how far inland of the shore point it sits; piers every PIER_GAP, PIER_LEN out. */
    static final int CELL = 10, VILLA = 20, BAZAAR = 22, BAZAAR_IN = 30, PIER_GAP = 24, PIER_LEN = 26, CLEAR = 10;

    private static final Map<Config, int[]> SHORES = new ConcurrentHashMap<>();

    public RossenDarFeature() {
        super(Config.CODEC);
    }

    /** The point of the shore nearest the middle (from the map; in a test, south of the middle where its water is). */
    static int[] shore(Config c) {
        return SHORES.computeIfAbsent(c, k -> {
            if (k.baseY() != Integer.MIN_VALUE) {
                return new int[] {0, k.radius() / 2};
            }
            RosharMap map = RosharMap.get();
            int[] best = {0, k.radius() / 2};
            double bestD = 1e9;
            for (int a = 0; a < 32; a++) {
                double ang = a * Math.PI / 16;
                for (int r = 0; r < k.radius() + PIER_LEN; r += 2) {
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

    private static int base(Config c, int x, int z) {
        return c.baseY() != Integer.MIN_VALUE ? c.baseY() : Math.max(64, Mth.floor(RosharMap.get().surfaceAt(x, z)));
    }

    static boolean villaZone(Config c, int rz) {
        return rz < -c.radius() * 0.4;
    }

    static int[] bazaar(Config c) {
        int[] s = shore(c);
        double d = Math.max(1, Math.hypot(s[0], s[1]));
        return new int[] {(int) (s[0] - s[0] / d * BAZAAR_IN), (int) (s[1] - s[1] / d * BAZAAR_IN)};
    }

    @Override
    public boolean place(FeaturePlaceContext<Config> ctx) {
        WorldGenLevel level = ctx.level();
        Config c = ctx.config();
        int x0 = (ctx.origin().getX() >> 4) << 4, z0 = (ctx.origin().getZ() >> 4) << 4;
        double near = Math.hypot(Math.max(0, Math.abs(x0 + 8 - c.x()) - 8), Math.max(0, Math.abs(z0 + 8 - c.z()) - 8));
        if (near > c.radius() + PIER_LEN + 1) {
            return false;
        }
        int[] baz = bazaar(c);
        int sea = c.baseY() != Integer.MIN_VALUE ? c.baseY() - 1 : level.getSeaLevel();
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
        boolean any = false;
        for (int x = x0; x < x0 + 16; x++) {
            for (int z = z0; z < z0 + 16; z++) {
                int rx = x - c.x(), rz = z - c.z();
                double d = Math.hypot(rx, rz);
                if (d > c.radius() + PIER_LEN) {
                    continue;
                }
                int ground = FeatureSurface.height(level, x, z);
                boolean water = !level.getBlockState(m.set(x, ground - 1, z)).getFluidState().isEmpty();
                if (water) {
                    any |= pier(level, c, m, x, z, rx, rz, ground, d);
                    continue;
                }
                if (d > c.radius()) {
                    continue;
                }
                any = true;
                if (nearWater(level, x, z)) {                                      // the quay
                    for (int y = ground - 1; y <= sea + 1; y++) {
                        level.setBlock(m.set(x, y, z), c.hard(), 2);
                    }
                    clear(level, m, x, z, Math.max(ground, sea + 2), 4);
                    continue;
                }
                if (Math.hypot(rx - baz[0], rz - baz[1]) <= BAZAAR) {
                    bazaar(level, c, m, x, z, rx - baz[0], rz - baz[1], ground);
                    continue;
                }
                if (villaZone(c, rz)) {
                    int lx = Math.floorMod(rx, VILLA), lz = Math.floorMod(rz, VILLA);
                    int i = Math.floorDiv(rx, VILLA), j = Math.floorDiv(rz, VILLA);
                    int floor = base(c, c.x() + i * VILLA + VILLA / 2, c.z() + j * VILLA + VILLA / 2) + 1;
                    if (lx >= 1 && lz >= 1 && insideAll(c, i * VILLA, j * VILLA, VILLA)) {
                        level(level, c, m, x, z, ground, floor);
                        villa(level, c, m, x, z, lx - 1, lz - 1, floor);
                    } else {
                        street(level, c, m, x, z, ground);
                    }
                    continue;
                }
                // each row of cells slides along by its own amount, so lanes jog and meet in T-junctions instead of
                // running straight across the town (config "stagger": the most a row slides)
                int row = Math.floorDiv(rz, CELL);
                int shift = c.stagger() == 0 ? 0 : (int) (hash(row, 7, 15) * (c.stagger() + 1));
                int sx = rx + shift;
                int lx = Math.floorMod(sx, CELL), lz = Math.floorMod(rz, CELL);
                int i = Math.floorDiv(sx, CELL), j = row;
                boolean avenue = Math.abs(rx) <= 2 || Math.abs(rz) <= 2;
                if (!avenue && lx >= 2 && lz >= 2 && insideAll(c, i * CELL - shift, j * CELL, CELL) && hash(i, j, 3) > 0.18
                        && Math.hypot(i * CELL - shift + 5 - baz[0], j * CELL + 5 - baz[1]) > BAZAAR + 6) {
                    int floor = base(c, c.x() + i * CELL - shift + 5, c.z() + j * CELL + 5) + 1;
                    level(level, c, m, x, z, ground, floor);
                    house(level, c, m, x, z, lx - 2, lz - 2, floor, i, j);
                } else if (avenue || lx < 2 || lz < 2) {
                    street(level, c, m, x, z, ground);
                }
            }
        }
        return any;
    }

    private static boolean insideAll(Config c, int x0, int z0, int size) {
        return Math.hypot(Math.max(Math.abs(x0), Math.abs(x0 + size)), Math.max(Math.abs(z0), Math.abs(z0 + size))) <= c.radius() - 2;
    }

    private static void level(WorldGenLevel level, Config c, BlockPos.MutableBlockPos m, int x, int z, int ground, int floor) {
        for (int y = Math.min(ground, floor) - 1; y < floor; y++) {
            level.setBlock(m.set(x, y, z), y == floor - 1 ? c.street() : c.dried(), 2);
        }
        clear(level, m, x, z, floor, CLEAR + Math.max(0, ground - floor));
    }

    private static void street(WorldGenLevel level, Config c, BlockPos.MutableBlockPos m, int x, int z, int ground) {
        level.setBlock(m.set(x, ground - 1, z), c.street(), 2);
        clear(level, m, x, z, ground, 3);
    }

    /** A courtyard house, 8 square: dried-crem walls four high (seven for a third of them) round a 2x2 open court, a
     *  flat roof with a parapet of hardened crem, a door on the west, small windows; some roofs carry a cloth awning. */
    private static void house(WorldGenLevel level, Config c, BlockPos.MutableBlockPos m, int x, int z, int hx, int hz,
                              int floor, int i, int j) {
        if (c.style().equals("domed")) {
            domed(level, c, m, x, z, hx, hz, floor, i, j);
            return;
        }
        if (c.style().equals("stilted")) {
            stilted(level, c, m, x, z, hx, hz, floor, i, j);
            return;
        }
        int last = 7, h = hash(i, j, 4) < 0.33 ? 7 : 4;
        if (c.style().equals("towered")) {
            // a corner tower on half the houses, rising four over the roof (the tribe's look, ours)
            int corner = (int) (hash(i, j, 11) * 4);
            int tx = (corner & 1) == 0 ? 0 : last - 2, tz = (corner & 2) == 0 ? 0 : last - 2;
            if (hash(i, j, 12) < 0.5 && hx >= tx && hx <= tx + 2 && hz >= tz && hz <= tz + 2) {
                int top = floor + h + 4;
                boolean rim = hx == tx || hx == tx + 2 || hz == tz || hz == tz + 2;
                for (int y = floor; y <= top; y++) {
                    boolean slit = rim && y == top - 2 && (hx == tx + 1 || hz == tz + 1);
                    if ((rim || y == floor + h || y == top) && !slit) {
                        level.setBlock(m.set(x, y, z), y == top ? c.hard() : c.dried(), 2);
                    }
                }
                if (rim && ((hx + hz) & 1) == 0) {
                    level.setBlock(m.set(x, top + 1, z), c.hard(), 2);
                }
                return;
            }
        }
        boolean outer = hx == 0 || hx == last || hz == 0 || hz == last;
        boolean court = hx >= 3 && hx <= 4 && hz >= 3 && hz <= 4;
        boolean courtWall = !court && hx >= 2 && hx <= 5 && hz >= 2 && hz <= 5;
        if (court) {
            level.setBlock(m.set(x, floor - 1, z), c.street(), 2);
            return;
        }
        if (outer || courtWall) {
            for (int y = floor; y < floor + h; y++) {
                boolean door = hx == 0 && hz == 3 && y < floor + 2 || courtWall && hz == 2 && hx == 3 && y < floor + 2;
                boolean window = (y == floor + 2 || y == floor + 5) && outer && ((hx == 0 || hx == last) ? hz == 5 : hx == 2 || hx == 5);
                if (!door && !window) {
                    level.setBlock(m.set(x, y, z), c.dried(), 2);
                }
            }
        }
        level.setBlock(m.set(x, floor + h, z), c.dried(), 2);
        if (outer && ((hx + hz) & 1) == 0) {
            level.setBlock(m.set(x, floor + h + 1, z), c.hard(), 2);
        }
        if (hash(i, j, 8) < 0.3 && !c.canopies().isEmpty() && hx >= 4 && hz >= 4 && !court && hx <= 6 && hz <= 6) {
            boolean post = (hx == 4 || hx == 6) && (hz == 4 || hz == 6);         // a roof awning on posts
            if (post) {
                level.setBlock(m.set(x, floor + h + 1, z), c.hard(), 2);
            }
            level.setBlock(m.set(x, floor + h + 2, z), c.canopies().get((int) (hash(i, j, 9) * c.canopies().size()) % c.canopies().size()), 2);
        }
    }

    /** A house on stilts (style "stilted", ours, for wet jungle country): posts three high at the corners and the middle,
     *  a plank floor over them, walls three high set in one from the edge, a hipped roof stepping in to a ridge, and a
     *  ladder up the west side to the door. */
    private static void stilted(WorldGenLevel level, Config c, BlockPos.MutableBlockPos m, int x, int z, int hx, int hz,
                                int floor, int i, int j) {
        int last = 7, deck = floor + 3;
        boolean post = (hx == 0 || hx == last || hx == 3) && (hz == 0 || hz == last || hz == 3) || hx == 1 && hz == 3;
        if (post) {
            for (int y = floor; y < deck; y++) {
                level.setBlock(m.set(x, y, z), c.hard(), 2);
            }
        }
        boolean ladder = hx == 0 && hz == 3;
        if (ladder) {
            for (int y = floor; y <= deck; y++) {
                level.setBlock(m.set(x, y, z), net.minecraft.world.level.block.Blocks.LADDER.defaultBlockState()
                        .setValue(net.minecraft.world.level.block.LadderBlock.FACING, net.minecraft.core.Direction.WEST), 2);
            }
        } else {
            level.setBlock(m.set(x, deck, z), c.dried(), 2);
        }
        boolean wall = (hx == 1 || hx == last - 1) && hz >= 1 && hz <= last - 1 || (hz == 1 || hz == last - 1) && hx >= 1 && hx <= last - 1;
        if (wall) {
            for (int y = deck + 1; y <= deck + 3; y++) {
                boolean door = hx == 1 && hz == 3 && y <= deck + 2;
                boolean window = y == deck + 2 && (hz == 1 || hz == last - 1) && (hx == 3 || hx == 4);
                if (!door && !window) {
                    level.setBlock(m.set(x, y, z), c.dried(), 2);
                }
            }
        }
        int inset = Math.min(Math.min(hx, last - hx), Math.min(hz, last - hz));
        level.setBlock(m.set(x, deck + 4 + inset, z), c.hard(), 2);
        if (inset == 3 && hash(i, j, 14) < 0.3 && !c.canopies().isEmpty() && hx == 3 && hz == 3) {
            level.setBlock(m.set(x, deck + 8, z), c.canopies().get((int) (hash(i, j, 9) * c.canopies().size()) % c.canopies().size()), 2);
        }
    }

    /** A round house under a crem dome (style "domed", ours): walls 3 or 4 high on a circle in the 8-square cell, a door
     *  on the west, a hardened-crem dome over it, some with a cloth flag on a pole. */
    private static void domed(WorldGenLevel level, Config c, BlockPos.MutableBlockPos m, int x, int z, int hx, int hz,
                              int floor, int i, int j) {
        double dx = hx - 3.5, dz = hz - 3.5, d = Math.sqrt(dx * dx + dz * dz), r = hash(i, j, 13) < 0.4 ? 4.0 : 3.3;
        if (d > r) {
            return;
        }
        int wall = hash(i, j, 4) < 0.5 ? 4 : 3;
        boolean rim = d > r - 1;
        for (int y = floor; y < floor + wall; y++) {
            boolean door = rim && hx == 0 + (r < 4 ? 1 : 0) && (hz == 3 || hz == 4) && y < floor + 2;
            boolean window = rim && y == floor + 2 && (hz == 0 || hz == 7 || hx == 7) && ((hx + hz) & 1) == 0;
            if (rim && !door && !window) {
                level.setBlock(m.set(x, y, z), c.dried(), 2);
            }
        }
        int dome = (int) Math.round(Math.sqrt(Math.max(0, r * r - d * d)) * 0.8);
        for (int y = 0; y <= dome; y++) {
            level.setBlock(m.set(x, floor + wall + y, z), y == dome ? c.hard() : (rim || y == dome - 1 ? c.hard() : net.minecraft.world.level.block.Blocks.AIR.defaultBlockState()), 2);
        }
        if (hx == 3 && hz == 3 && hash(i, j, 14) < 0.3 && !c.canopies().isEmpty()) {
            int top = floor + wall + dome + 1;
            level.setBlock(m.set(x, top, z), c.hard(), 2);
            level.setBlock(m.set(x, top + 1, z), c.canopies().get((int) (hash(i, j, 9) * c.canopies().size()) % c.canopies().size()), 2);
        }
    }

    /** A villa, 19 square: a hardened-crem wall five high with a south gate; rooms of fresh crem round three sides; a
     *  garden court of grain in the middle; a domed hall at the back (north). */
    private static void villa(WorldGenLevel level, Config c, BlockPos.MutableBlockPos m, int x, int z, int vx, int vz, int floor) {
        int last = VILLA - 2;
        boolean wall = vx == 0 || vx == last || vz == 0 || vz == last;
        boolean gate = vz == last && Math.abs(vx - last / 2) <= 1;
        boolean rooms = !wall && (vz <= 5 || vx <= 4 || vx >= last - 4);
        if (wall) {
            if (!gate) {
                for (int y = floor; y < floor + 5; y++) {
                    level.setBlock(m.set(x, y, z), c.hard(), 2);
                }
                if (((vx + vz) & 1) == 0) {
                    level.setBlock(m.set(x, floor + 5, z), c.fresh(), 2);
                }
            }
            return;
        }
        if (rooms) {
            boolean inner = vz == 6 && vx > 4 && vx < last - 4 || vx == 5 && vz > 5 || vx == last - 5 && vz > 5;
            for (int y = floor; y < floor + 4; y++) {
                boolean door = inner && y < floor + 2 && (vz == 6 ? vx == last / 2 : vz == last / 2 + 2);
                boolean arch = inner && y < floor + 3 && Math.floorMod(vx + vz, 3) == 0;
                if (inner && !door && !arch) {
                    level.setBlock(m.set(x, y, z), c.fresh(), 2);
                }
            }
            level.setBlock(m.set(x, floor + 4, z), c.hard(), 2);
            double dd = Math.hypot(vx - last / 2.0, vz - 2.5);
            if (dd <= 3.2) {                                                      // the domed hall
                int dh = (int) Math.round(Math.sqrt(Math.max(0, 3.2 * 3.2 - dd * dd)));
                for (int y = floor + 5; y <= floor + 4 + dh; y++) {
                    level.setBlock(m.set(x, y, z), c.fresh(), 2);
                }
            }
            return;
        }
        level.setBlock(m.set(x, floor - 1, z), c.dried(), 2);                      // the garden court
        if (Math.floorMod(vx, 2) == 0 && Math.floorMod(vz, 2) == 1) {
            level.setBlock(m.set(x, floor, z), c.garden(), 2);
        }
    }

    /** The bazaar: an open square of hardened crem with rows of canopied stalls, wares on their counters. */
    private static void bazaar(WorldGenLevel level, Config c, BlockPos.MutableBlockPos m, int x, int z, int bx, int bz, int ground) {
        level.setBlock(m.set(x, ground - 1, z), c.hard(), 2);
        clear(level, m, x, z, ground, 5);
        int sx = Math.floorMod(bx, 7), sz = Math.floorMod(bz, 6);
        if (Math.hypot(bx, bz) > BAZAAR - 3 || sx > 3 || sz > 2) {
            return;
        }
        int i = Math.floorDiv(bx, 7), j = Math.floorDiv(bz, 6);
        BlockState canopy = c.canopies().isEmpty() ? c.hard() : c.canopies().get(Math.floorMod(i * 5 + j * 3, c.canopies().size()));
        boolean pole = (sx == 0 || sx == 3) && (sz == 0 || sz == 2);
        if (pole) {
            for (int y = ground; y < ground + 3; y++) {
                level.setBlock(m.set(x, y, z), c.hard(), 2);
            }
        } else if (sz == 1 && !c.wares().isEmpty()) {
            level.setBlock(m.set(x, ground, z), c.wares().get(Math.floorMod(i * 7 + j * 11 + sx, c.wares().size())), 2);
        }
        level.setBlock(m.set(x, ground + 3, z), canopy, 2);
    }

    /** Piers of crem running south into the sea every PIER_GAP, with posts at the end. */
    private static boolean pier(WorldGenLevel level, Config c, BlockPos.MutableBlockPos m, int x, int z, int rx, int rz,
                                int surface, double d) {
        int[] s = shore(c);
        if (Math.floorMod(rx, PIER_GAP) > 2 || rz < s[1] - 8 || rz > s[1] + PIER_LEN || Math.abs(rx - s[0]) > c.radius()) {
            return false;
        }
        for (int y = surface; y > surface - 12; y--) {
            m.set(x, y, z);
            if (y == surface || !level.getBlockState(m).getFluidState().isEmpty()) {
                level.setBlock(m, c.hard(), 2);
            } else {
                break;
            }
        }
        if (Math.floorMod(rx, PIER_GAP) != 1 && (rz & 3) == 0) {
            level.setBlock(m.set(x, surface + 1, z), c.fresh(), 2);
        }
        return true;
    }

    private static boolean nearWater(WorldGenLevel level, int x, int z) {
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

    private static double hash(int a, int b, int salt) {
        long h = a * 3129871L ^ b * 116129781L ^ salt * 0x9E3779B97F4A7C15L;
        h = h * h * 42317861L + h * 11L;
        return ((h >>> 16) & 0xffff) / 65536.0;
    }
}
