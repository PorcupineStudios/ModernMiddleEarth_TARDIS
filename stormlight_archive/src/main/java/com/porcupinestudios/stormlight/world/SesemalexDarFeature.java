package com.porcupinestudios.stormlight.world;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.FeatureConfiguration;

/**
 * Sesemalex Dar, the trough city of Emul ({@code stormlight_archive:sesemalex_dar}; docs/plans/roshar-regions/makabak.md).
 * Canon (The Way of Kings 46, 54, 55): Emul's capital and one of the oldest cities on Roshar (Au-nak thinks it a Dawncity; it has no Oathgate), built in giant troughs on a
 * stone plain in a pattern that guards it from highstorms and that the Emuli hold sacred; each trough has a lip at its
 * edge so water off the plain doesn't pour in, and a system of cracks drains it; the city is at the heart of the long war
 * between Emul and Tukar. Ours (guesses): a square glyph of broad straight troughs on a grid, crossed by two diagonals,
 * round a sunken plaza with a raised dais of glyph-cut stone, a shrine to the pattern; a raised lip along every trough edge; a
 * drain crack down the middle of each trough with water at its bottom; flat-roofed houses of cut stone set against the
 * trough walls, their roofs below the plain so the storm passes over; log barricades with a gate across the troughs'
 * outer ends for the war. Like Yeddaw it works out each column from its place, so every chunk builds its own part.
 */
public class SesemalexDarFeature extends Feature<SesemalexDarFeature.Config> {
    public record Config(int x, int z, int half, int spacing, int width, int depth, BlockState floor, BlockState house,
                         BlockState roof, BlockState lip, BlockState dais, BlockState lamp, BlockState barricade)
            implements FeatureConfiguration {
        public static final Codec<Config> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.INT.fieldOf("x").forGetter(Config::x),
                Codec.INT.fieldOf("z").forGetter(Config::z),
                Codec.intRange(40, 600).fieldOf("half").forGetter(Config::half),
                Codec.intRange(24, 120).fieldOf("spacing").forGetter(Config::spacing),
                Codec.intRange(4, 12).fieldOf("width").forGetter(Config::width),
                Codec.intRange(6, 30).fieldOf("depth").forGetter(Config::depth),
                BlockState.CODEC.fieldOf("floor").forGetter(Config::floor),
                BlockState.CODEC.fieldOf("house").forGetter(Config::house),
                BlockState.CODEC.fieldOf("roof").forGetter(Config::roof),
                BlockState.CODEC.fieldOf("lip").forGetter(Config::lip),
                BlockState.CODEC.fieldOf("dais").forGetter(Config::dais),
                BlockState.CODEC.fieldOf("lamp").forGetter(Config::lamp),
                BlockState.CODEC.fieldOf("barricade").forGetter(Config::barricade)).apply(i, Config::new));
    }

    /** What a column of the city is. */
    public enum Kind { OUTSIDE, PLAIN, TROUGH, CRACK, PLAZA, DAIS, HOUSE_WALL, HOUSE_INSIDE, DOOR, BARRICADE, GATE }

    private static final int PLAZA = 22, DAIS = 9, HOUSE_DEEP = 4, HOUSE_LONG = 7, HOUSE_STEP = 9, HOUSE_HIGH = 5;

    public SesemalexDarFeature() {
        super(Config.CODEC);
    }

    /** Offset from the nearest grid line, if that line is one of the city's (else MAX_VALUE). */
    private static int offGrid(Config c, int a) {
        int k = Math.round((float) a / c.spacing());
        if (Math.abs(k) * c.spacing() > c.half() - c.width()) {
            return Integer.MAX_VALUE;
        }
        return a - k * c.spacing();
    }

    private static boolean gridTrough(Config c, int across) {
        int d = offGrid(c, across);
        return d != Integer.MAX_VALUE && Math.abs(d) <= c.width();
    }

    private static boolean diagonal(Config c, int u, int v) {
        return Math.min(Math.abs(u - v), Math.abs(u + v)) <= c.width() * 1.2;
    }

    private static boolean inside(Config c, int u, int v) {
        return Math.abs(u) <= c.half() && Math.abs(v) <= c.half();
    }

    /** Whether this column is sunk to the trough floor (pure: any chunk asks it of any column). */
    public static boolean sunk(Config c, int u, int v) {
        if (!inside(c, u, v)) {
            return false;
        }
        return (Math.abs(u) <= PLAZA && Math.abs(v) <= PLAZA) || gridTrough(c, u) || gridTrough(c, v) || diagonal(c, u, v);
    }

    /** What the column at u, v from the middle is (pure). */
    public static Kind kind(Config c, int u, int v) {
        if (!inside(c, u, v)) {
            return Kind.OUTSIDE;
        }
        if (Math.abs(u) <= PLAZA && Math.abs(v) <= PLAZA) {
            return u * u + v * v <= DAIS * DAIS ? Kind.DAIS : Kind.PLAZA;
        }
        if (!sunk(c, u, v)) {
            return Kind.PLAIN;
        }
        // in one straight trough only: across is the offset across it, along runs down it
        boolean byU = gridTrough(c, u), byV = gridTrough(c, v);
        if (byU != byV && !diagonal(c, u, v)) {
            int across = byU ? offGrid(c, u) : offGrid(c, v), along = byU ? v : u;
            int outer = Math.abs(along);
            if (outer >= c.half() - 4 && outer <= c.half() - 3) {
                return Math.abs(across) <= 1 ? Kind.GATE : Kind.BARRICADE;
            }
            if (across == 0) {
                return Kind.CRACK;
            }
            Kind h = house(c, u, v, byU, across, along);
            if (h != null) {
                return h;
            }
        }
        return Kind.TROUGH;
    }

    /** A house against the trough wall, if this column is one; houses only stand where nothing crosses their plot. */
    private static Kind house(Config c, int u, int v, boolean byU, int across, int along) {
        int inner = c.width() - HOUSE_DEEP + 1;        // the house's face toward the trough's middle
        if (Math.abs(across) < inner) {
            return null;
        }
        int seg = Math.floorMod(along, HOUSE_STEP);
        if (seg >= HOUSE_LONG) {
            return null;                                // an alley between houses
        }
        int start = along - seg, sign = across > 0 ? 1 : -1, base = (byU ? u : v) - across;
        for (int a = 0; a < HOUSE_LONG; a++) {
            for (int b = inner; b <= c.width(); b++) {
                int pu = byU ? base + sign * b : start + a, pv = byU ? start + a : base + sign * b;
                boolean other = byU ? gridTrough(c, pv) : gridTrough(c, pu);
                if (other || diagonal(c, pu, pv) || (Math.abs(pu) <= PLAZA + 2 && Math.abs(pv) <= PLAZA + 2)
                        || Math.abs(byU ? pv : pu) >= c.half() - 6) {
                    return null;
                }
            }
        }
        boolean edge = Math.abs(across) == inner || Math.abs(across) == c.width() || seg == 0 || seg == HOUSE_LONG - 1;
        if (Math.abs(across) == inner && seg == HOUSE_LONG / 2) {
            return Kind.DOOR;
        }
        return edge ? Kind.HOUSE_WALL : Kind.HOUSE_INSIDE;
    }

    @Override
    public boolean place(FeaturePlaceContext<Config> ctx) {
        WorldGenLevel level = ctx.level();
        Config c = ctx.config();
        int x0 = (ctx.origin().getX() >> 4) << 4, z0 = (ctx.origin().getZ() >> 4) << 4;
        boolean any = false;
        BlockState air = Blocks.AIR.defaultBlockState();
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
        for (int x = x0; x < x0 + 16; x++) {
            for (int z = z0; z < z0 + 16; z++) {
                int u = x - c.x(), v = z - c.z();
                Kind k = kind(c, u, v);
                if (k == Kind.OUTSIDE) {
                    continue;
                }
                any = true;
                int ground = ground(level, x, z), floor = ground - c.depth();
                if (k == Kind.PLAIN) {
                    // the lip: a raised kerb along every trough edge, keeping the plain's water out (canon)
                    for (Direction d : Direction.Plane.HORIZONTAL) {
                        if (sunk(c, u + d.getStepX(), v + d.getStepZ())) {
                            level.setBlock(m.set(x, ground, z), c.lip(), 2);
                            break;
                        }
                    }
                    continue;
                }
                level.setBlock(m.set(x, floor, z), c.floor(), 2);
                for (int y = floor + 1; y <= ground + 2; y++) {
                    level.setBlock(m.set(x, y, z), air, 2);
                }
                switch (k) {
                    case CRACK -> {      // the drain: a crack down the trough's middle, water at the bottom
                        for (int y = floor - 3; y <= floor; y++) {
                            level.setBlock(m.set(x, y, z), y == floor - 3 ? Blocks.WATER.defaultBlockState() : air, 2);
                        }
                    }
                    case DAIS -> {
                        int r2 = u * u + v * v, h = r2 <= (DAIS - 3) * (DAIS - 3) ? 3 : r2 <= (DAIS - 1) * (DAIS - 1) ? 2 : 1;
                        for (int y = floor + 1; y <= floor + h; y++) {
                            level.setBlock(m.set(x, y, z), c.dais(), 2);
                        }
                        // ten lamps round the dais's rim (ten, the Vorin and Emuli holy number, is our guess)
                        double a = Math.atan2(v, u) / (Math.PI * 2) * 10;
                        if (h == 1 && Math.abs(a - Math.round(a)) < 0.06 && r2 >= (DAIS - 1) * (DAIS - 1) + 1) {
                            level.setBlock(m.set(x, floor + 2, z), c.lamp(), 2);
                        }
                    }
                    case HOUSE_WALL, DOOR, HOUSE_INSIDE -> {
                        for (int y = floor + 1; y <= floor + HOUSE_HIGH; y++) {
                            boolean opening = k == Kind.DOOR && y <= floor + 2;
                            level.setBlock(m.set(x, y, z), k == Kind.HOUSE_INSIDE || opening ? air : c.house(), 2);
                        }
                        level.setBlock(m.set(x, floor + HOUSE_HIGH + 1, z), c.roof(), 2);
                        if (k == Kind.HOUSE_INSIDE && Math.floorMod(x * 7 + z * 13, 23) == 0) {
                            level.setBlock(m.set(x, floor + HOUSE_HIGH, z), c.lamp().hasProperty(BlockStateProperties.HANGING)
                                    ? c.lamp().setValue(BlockStateProperties.HANGING, true) : c.lamp(), 2);
                        }
                    }
                    case BARRICADE -> {      // the war with Tukar: logs piled across the trough's mouth
                        BlockState log = c.barricade();
                        if (log.hasProperty(BlockStateProperties.AXIS)) {
                            log = log.setValue(BlockStateProperties.AXIS, gridTrough(c, u) ? Direction.Axis.X : Direction.Axis.Z);
                        }
                        for (int y = floor + 1; y <= floor + 3; y++) {
                            level.setBlock(m.set(x, y, z), log, 2);
                        }
                    }
                    default -> { }
                }
            }
        }
        return any;
    }

    /** The first open block over the rock (plants count as open). */
    private static int ground(WorldGenLevel level, int x, int z) {
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos(x, FeatureSurface.height(level, x, z), z);
        while (m.getY() > level.getMinBuildHeight() + 1) {
            BlockState below = level.getBlockState(m.below());
            if (!below.isAir() && !below.canBeReplaced()) {
                break;
            }
            m.move(0, -1, 0);
        }
        return m.getY();
    }
}
