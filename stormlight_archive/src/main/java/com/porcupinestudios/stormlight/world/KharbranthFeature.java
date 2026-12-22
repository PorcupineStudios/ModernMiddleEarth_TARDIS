package com.porcupinestudios.stormlight.world;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.BellBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BellAttachType;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.FeatureConfiguration;
import com.porcupinestudios.stormlight.world.KharbranthPlan.Frame;
import com.porcupinestudios.stormlight.world.KharbranthPlan.Kind;
import com.porcupinestudios.stormlight.world.KharbranthPlan.Layout;
import com.porcupinestudios.stormlight.world.KharbranthPlan.Port;

import static com.porcupinestudios.stormlight.world.KharbranthPlan.*;

/**
 * Kharbranth, the City of Bells ({@code stormlight_archive:kharbranth}; docs/plans/roshar-regions/kharbranth.md). Canon
 * (TWoK 3, 5, 7, 33; Oathbringer 58; paraphrased): a city-state on a natural harbour, built up the sides of a wide,
 * wedge-shaped crack in a steep slope that opens onto the sea; its houses blocky, of daub, mostly painted red and orange,
 * now and then blue or yellow; bells everywhere, great and small; a mountain behind it takes the highstorms, so the city
 * hardly feels them, and the city faces a little south; free docks open to every ship; the Conclave, the king's palace,
 * stands at the top of the city, set into the rock; beneath it the Palanaeum, the great library, cut into the rock as an
 * upside-down pyramid with balcony walkways sloping down round its four walls, and lifts; hospitals paid for by its
 * fees; palace gardens of shalebark (TWoK 39); the Conclave's entrance painted white, cut into the rock, no gate, squat
 * metal-coloured domes on the ledges above it; the Veil an entry hall of small balconies rented by scholars, the
 * Palanaeum on its far side behind a steel door (TWoK 7).
 *
 * <p>Ours (guesses past those): the mountain is a massif of rock built up from the flat land, its cliffs falling sheer into
 * the crack; the crack's floor rises inland in terraces curved back like seats round a stage, a stair street climbing
 * its middle; on the terraces, packed daub houses of one to three storeys, many with a bell hung under a beam over the
 * door, and a few open belfries; quays and piers at the mouth; the Conclave's columned front in the cliff at the crack's
 * narrow end, a great hall behind it cut into the mountain, its gardens on the terrace in front; the great hall is the
 * Veil, with three rows of balconies cut into its side walls; past it, behind the steel door, the Palanaeum as a square
 * pit narrowing downward, its walkway sloping down round the walls and stepping one band in each turn, shelves along
 * the back, three lifts' chains; a hospital on the lowest terrace. Kharbranth is on the Frostlands' west coast in canon;
 * ours stands where the map's label is, which the map draws on an isle. The city faces whichever
 * way its harbour lies (from the map), snapped to the nearest compass direction. City-scale: each column follows from
 * its place in the plan, so each chunk builds its own part.
 */
public class KharbranthFeature extends Feature<KharbranthFeature.Config> {

    public record Palette(BlockState rock, BlockState band, BlockState snow, BlockState trim, BlockState floor,
                          BlockState street, BlockState window, BlockState door, BlockState shelf, BlockState lamp,
                          BlockState rail, BlockState deck, BlockState pier, BlockState hospital, List<BlockState> garden) {
        public static final Codec<Palette> CODEC = RecordCodecBuilder.create(i -> i.group(
                BlockState.CODEC.fieldOf("rock").forGetter(Palette::rock),
                BlockState.CODEC.fieldOf("band").forGetter(Palette::band),
                BlockState.CODEC.fieldOf("snow").forGetter(Palette::snow),
                BlockState.CODEC.fieldOf("trim").forGetter(Palette::trim),
                BlockState.CODEC.fieldOf("floor").forGetter(Palette::floor),
                BlockState.CODEC.fieldOf("street").forGetter(Palette::street),
                BlockState.CODEC.fieldOf("window").forGetter(Palette::window),
                BlockState.CODEC.fieldOf("door").forGetter(Palette::door),
                BlockState.CODEC.fieldOf("shelf").forGetter(Palette::shelf),
                BlockState.CODEC.fieldOf("lamp").forGetter(Palette::lamp),
                BlockState.CODEC.fieldOf("rail").forGetter(Palette::rail),
                BlockState.CODEC.fieldOf("deck").forGetter(Palette::deck),
                BlockState.CODEC.fieldOf("pier").forGetter(Palette::pier),
                BlockState.CODEC.fieldOf("hospital").forGetter(Palette::hospital),
                BlockState.CODEC.listOf().fieldOf("garden").forGetter(Palette::garden)).apply(i, Palette::new));
    }

    /** The small things: window lintels, shutters, balcony and pier decks, odds and ends on roofs and quays; the
     *  houses' cornices (upside-down stairs, a top slab at the corners), window sills, roof awnings (cloth, one picked
     *  per house), the cranes' chains, the Palanaeum's steel door, the Conclave's white front and its
     *  domes, and the houses' daub: colour families, each two or three shades (the first the main one), picked by
     *  {@code shade_weights}. */
    public record Detail(BlockState beam, BlockState shutter, BlockState deck, List<BlockState> clutter,
                         List<BlockState> cargo, BlockState cornice, BlockState corniceCorner, BlockState sill,
                         List<BlockState> awning, List<List<BlockState>> shades, List<Integer> shadeWeights, BlockState chain,
                         BlockState steelDoor, BlockState facade, BlockState dome) {
        public static final Codec<Detail> CODEC = RecordCodecBuilder.create(i -> i.group(
                BlockState.CODEC.fieldOf("beam").forGetter(Detail::beam),
                BlockState.CODEC.fieldOf("shutter").forGetter(Detail::shutter),
                BlockState.CODEC.fieldOf("deck").forGetter(Detail::deck),
                BlockState.CODEC.listOf().fieldOf("clutter").forGetter(Detail::clutter),
                BlockState.CODEC.listOf().fieldOf("cargo").forGetter(Detail::cargo),
                BlockState.CODEC.fieldOf("cornice").forGetter(Detail::cornice),
                BlockState.CODEC.fieldOf("cornice_corner").forGetter(Detail::corniceCorner),
                BlockState.CODEC.fieldOf("sill").forGetter(Detail::sill),
                BlockState.CODEC.listOf().fieldOf("awning").forGetter(Detail::awning),
                BlockState.CODEC.listOf().listOf().fieldOf("shades").forGetter(Detail::shades),
                Codec.intRange(0, 1000).listOf().fieldOf("shade_weights").forGetter(Detail::shadeWeights),
                BlockState.CODEC.fieldOf("chain").forGetter(Detail::chain),
                BlockState.CODEC.fieldOf("steel_door").forGetter(Detail::steelDoor),
                BlockState.CODEC.fieldOf("facade").forGetter(Detail::facade),
                BlockState.CODEC.fieldOf("dome").forGetter(Detail::dome)).apply(i, Detail::new));

        /** The colour family of house (i, j), by the weights. */
        List<BlockState> family(int i, int j) {
            java.util.List<Integer> w = new java.util.ArrayList<>();
            for (int k = 0; k < shades.size(); k++) {
                w.add(k < shadeWeights.size() ? shadeWeights.get(k) : 1);
            }
            return shades.get(familyIndex(i, j, w));
        }
    }

    /** The terrace walls: faced in {@code face} with {@code accent} mixed in ({@code accent_share} of the blocks), a
     *  light {@code cap} along the top, and a buttress ({@code buttress_top} on top) every {@code buttress_min} to
     *  {@code buttress_max} blocks along the foot of any wall at least three high. */
    public record Terrace(BlockState face, BlockState accent, float accentShare, BlockState cap, BlockState buttressTop,
                          int buttressMin, int buttressMax) {
        public static final Codec<Terrace> CODEC = RecordCodecBuilder.create(i -> i.group(
                BlockState.CODEC.fieldOf("face").forGetter(Terrace::face),
                BlockState.CODEC.fieldOf("accent").forGetter(Terrace::accent),
                Codec.floatRange(0, 1).fieldOf("accent_share").forGetter(Terrace::accentShare),
                BlockState.CODEC.fieldOf("cap").forGetter(Terrace::cap),
                BlockState.CODEC.fieldOf("buttress_top").forGetter(Terrace::buttressTop),
                Codec.intRange(2, 40).fieldOf("buttress_min").forGetter(Terrace::buttressMin),
                Codec.intRange(2, 40).fieldOf("buttress_max").forGetter(Terrace::buttressMax)).apply(i, Terrace::new));
    }

    /** The mountain's rock: {@code rock} (the palette's) with {@code second} mixed in ({@code second_share}); low down
     *  (under {@code low_top} over the base) patches of {@code low} ({@code low_share} at the foot, fading up); high
     *  up (over {@code high_from}) streaks of {@code high} ({@code high_share}); {@code scree} in patches round the
     *  foot; snow on tops over {@code snow_line} no steeper than {@code snow_slope}. */
    public record Rock(List<BlockState> second, float secondShare, List<BlockState> low, int lowTop, float lowShare,
                       List<BlockState> high, int highFrom, float highShare, BlockState scree, int snowLine, int snowSlope) {
        public static final Codec<Rock> CODEC = RecordCodecBuilder.create(i -> i.group(
                BlockState.CODEC.listOf().fieldOf("second").forGetter(Rock::second),
                Codec.floatRange(0, 1).fieldOf("second_share").forGetter(Rock::secondShare),
                BlockState.CODEC.listOf().fieldOf("low").forGetter(Rock::low),
                Codec.intRange(0, 200).fieldOf("low_top").forGetter(Rock::lowTop),
                Codec.floatRange(0, 1).fieldOf("low_share").forGetter(Rock::lowShare),
                BlockState.CODEC.listOf().fieldOf("high").forGetter(Rock::high),
                Codec.intRange(0, 300).fieldOf("high_from").forGetter(Rock::highFrom),
                Codec.floatRange(0, 1).fieldOf("high_share").forGetter(Rock::highShare),
                BlockState.CODEC.fieldOf("scree").forGetter(Rock::scree),
                Codec.intRange(0, 300).fieldOf("snow_line").forGetter(Rock::snowLine),
                Codec.intRange(0, 20).fieldOf("snow_slope").forGetter(Rock::snowSlope)).apply(i, Rock::new));
    }

    /** Rockslides on the mountain's east (world +x) slopes, where the storms' lee lets loose rock pile up: in bands
     *  {@code band} blocks wide across north-south, a {@code share} of bands carry a fan; inside one, slopes that fall
     *  east between {@code min_height} and {@code max_height} over the base are rubble ({@code rubble}, picked at
     *  random), and a {@code boulder} share of them have a loose block lying on top. */
    public record Slide(List<BlockState> rubble, int band, float share, float boulder, int minHeight, int maxHeight) {
        public static final Slide NONE = new Slide(List.of(), 16, 0f, 0f, 0, 0);
        public static final Codec<Slide> CODEC = RecordCodecBuilder.create(i -> i.group(
                BlockState.CODEC.listOf().fieldOf("rubble").forGetter(Slide::rubble),
                Codec.intRange(4, 64).fieldOf("band").forGetter(Slide::band),
                Codec.floatRange(0, 1).fieldOf("share").forGetter(Slide::share),
                Codec.floatRange(0, 1).fieldOf("boulder").forGetter(Slide::boulder),
                Codec.intRange(0, 300).fieldOf("min_height").forGetter(Slide::minHeight),
                Codec.intRange(0, 300).fieldOf("max_height").forGetter(Slide::maxHeight)).apply(i, Slide::new));
    }

    public record Config(Layout layout, Palette palette, Detail detail, Terrace terrace, Rock rock, Slide slide) implements FeatureConfiguration {
        public static final Codec<Config> CODEC = RecordCodecBuilder.create(i -> i.group(
                Layout.CODEC.fieldOf("layout").forGetter(Config::layout),
                Palette.CODEC.fieldOf("palette").forGetter(Config::palette),
                Detail.CODEC.fieldOf("detail").forGetter(Config::detail),
                Terrace.CODEC.fieldOf("terrace").forGetter(Config::terrace),
                Rock.CODEC.fieldOf("rock").forGetter(Config::rock),
                Slide.CODEC.optionalFieldOf("slide", Slide.NONE).forGetter(Config::slide)).apply(i, Config::new));

        public Config(Layout layout, Palette palette, Detail detail, Terrace terrace, Rock rock) {
            this(layout, palette, detail, terrace, rock, Slide.NONE);
        }
    }

    /** The mountain's height over the base at a world column. */
    static int mountainAt(Layout l, Frame f, int x, int z) {
        int u = f.u(x, z);
        return mountain(l, u, f.v(x, z) - centre(l, u));
    }

    /** Whether a mountain column is part of an east-side rockslide (see {@link Slide}). */
    static boolean slide(Slide s, Layout l, Frame f, int x, int z, int mh) {
        if (s.rubble().isEmpty() || x <= f.mx() || mh < s.minHeight() || mh > s.maxHeight()       // the east flank only
                || hash(Math.floorDiv(z, s.band()), 0, 91) >= s.share()) {
            return false;
        }
        return mountainAt(l, f, x - 1, z) - mountainAt(l, f, x + 1, z) >= 2;     // the slope falls east
    }

    public KharbranthFeature() {
        super(Config.CODEC);
    }

    @Override
    public boolean place(FeaturePlaceContext<Config> ctx) {
        WorldGenLevel level = ctx.level();
        Layout l = ctx.config().layout();
        Palette c = ctx.config().palette();
        Terrace tr = ctx.config().terrace();
        Rock rk = ctx.config().rock();
        Frame f = frame(l);
        int x0 = (ctx.origin().getX() >> 4) << 4, z0 = (ctx.origin().getZ() >> 4) << 4;
        int reach = (int) (l.length() * 1.6 + l.width() + 60);
        if (Math.abs(x0 + 8 - f.mx()) > reach + 8 || Math.abs(z0 + 8 - f.mz()) > reach + 8) {
            return false;
        }
        boolean test = l.baseY() != Integer.MIN_VALUE;
        int sea = test ? l.baseY() - 1 : level.getSeaLevel();
        int base = sea + 2;
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
        boolean any = false;
        for (int x = x0; x < x0 + 16; x++) {
            for (int z = z0; z < z0 + 16; z++) {
                int u = f.u(x, z), v = f.v(x, z);
                v -= centre(l, u);                                               // the crack's wandering middle
                Kind k = kind(l, u, v);
                if (k == Kind.OUTSIDE) {
                    continue;
                }
                int ground = FeatureSurface.height(level, x, z);
                boolean water = !level.getBlockState(m.set(x, ground - 1, z)).getFluidState().isEmpty();
                int floor = ground;                                              // the sea bed under water
                while (floor > level.getMinBuildHeight() + 1 && !level.getBlockState(m.set(x, floor - 1, z)).getFluidState().isEmpty()) {
                    floor--;
                }
                switch (k) {
                    case PIER -> any |= harbourColumn(level, m, c, ctx.config().detail(), f, l, x, z, u, v, ground, floor, base);
                    case MOUNTAIN -> {
                        if (water && u < 0) {
                            continue;
                        }
                        int mh = mountain(l, u, v), h = base + mh;
                        int steep = Math.max(Math.max(Math.abs(mountain(l, u + 1, v) - mh), Math.abs(mountain(l, u - 1, v) - mh)),
                                Math.max(Math.abs(mountain(l, u, v + 1) - mh), Math.abs(mountain(l, u, v - 1) - mh)));
                        boolean snow = mh > rk.snowLine() && steep <= rk.snowSlope();
                        // the crack's walls notched in ledges, up to rough + 1 deep, above the city's ground
                        double into = u >= 0 && u <= l.length() ? Math.abs(v) - halfWidth(l, u, v) : 99;
                        int sideSalt = v < 0 ? 0 : 1;
                        for (int y = floor - 1; y < h; y++) {
                            boolean notch = into <= l.rough() + 1 && y > base + city(l, u) + 4 && y < h - 3
                                    && hash(Math.floorDiv(y, 3), Math.floorDiv(u, 4), 77 + sideSalt) < 0.22
                                    && into <= 1 + 2 * hash(Math.floorDiv(y, 3), Math.floorDiv(u, 4), 79);
                            level.setBlock(m.set(x, y, z), notch ? Blocks.AIR.defaultBlockState() : rockAt(c, rk, x, y, z, base, h, snow), 2);
                        }
                        if (mh <= 5 && hash(Math.floorDiv(u, 5), Math.floorDiv(v, 5), 46) < 0.35 && hash(x, z, 47) < 0.8) {
                            level.setBlock(m.set(x, h - 1, z), rk.scree(), 2);        // scree round the foot
                        }
                        Slide sl = ctx.config().slide();
                        if (into > 2 && slide(sl, l, f, x, z, mh) && !level.getBlockState(m.set(x, h - 1, z)).isAir()) {   // outer slopes only, never the crack's walls
                            List<BlockState> rb = sl.rubble();
                            for (int y = h - 1; y >= Math.max(floor, h - 1 - steep); y--) {     // down the face, so a fan shows on steep slopes too
                                level.setBlock(m.set(x, y, z), rb.get((int) (hash(x, y * 31 + z, 92) * rb.size()) % rb.size()), 2);
                            }
                            if (steep <= 2 && hash(x, z, 93) < sl.boulder() && level.getBlockState(m.set(x, h, z)).isAir()) {
                                level.setBlock(m, rb.get((int) (hash(z, x, 94) * rb.size()) % rb.size()), 2);   // a loose block on top
                            }
                        }
                        any = true;
                    }
                    case CITY -> {
                        if (hospital(u, v)) {
                            hospitalColumn(level, m, c, f, x, z, u - HOSP_U, v - HOSP_V, floor, base + top(l, HOSP_U, HOSP_V));
                            any = true;
                            continue;
                        }
                        int r = road(l, u, v);
                        if (r >= 0) {                                            // the Ralinsa, on its own walls
                            int t = base + r;
                            fill(level, m, x, z, floor, t, c.trim());
                            clear(level, m, x, z, t, Math.max(ground, t) + CLEAR + 40);
                            level.setBlock(m.set(x, t - 1, z), c.floor(), 2);
                            for (Direction dir : Direction.Plane.HORIZONTAL) {        // a step up where the road rises
                                int nu = u + dir.getStepX() * f.ix() + dir.getStepZ() * f.iz();
                                int nv = v - dir.getStepX() * f.iz() + dir.getStepZ() * f.ix();
                                if (road(l, nu, nv) == r + 1) {
                                    level.setBlock(m.set(x, t, z), stairs(Blocks.POLISHED_ANDESITE_STAIRS.defaultBlockState(), dir), 2);
                                    break;
                                }
                            }
                            double[] ri = roadAt(l, u, v);
                            if (ri[1] >= ROAD - 0.7) {                           // a parapet where the road stands over a drop
                                boolean drop = false;
                                for (int[] d : new int[][] {{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
                                    if (road(l, u + d[0], v + d[1]) < 0 && top(l, u + d[0], v + d[1]) < r - 1
                                            && Math.abs(v + d[1]) <= halfWidth(l, u + d[0], v + d[1])) {
                                        drop = true;
                                    }
                                }
                                if (drop) {
                                    level.setBlock(m.set(x, t, z), c.rail(), 2);
                                    if (Math.floorMod((int) ri[2], l.roadLamp()) == 0) {
                                        level.setBlock(m.set(x, t + 1, z), c.lamp(), 2);
                                    }
                                }
                            }
                            any = true;
                            continue;
                        }
                        int tt = top(l, u, v), t = base + tt;
                        fill(level, m, x, z, floor, t, c.rock());
                        clear(level, m, x, z, t, Math.max(ground, t) + CLEAR + 40);
                        overhang(level, m, c, rk, l, x, z, u, v, t, base);
                        int low = Math.min(Math.min(top(l, u + 1, v), top(l, u - 1, v)), Math.min(top(l, u, v + 1), top(l, u, v - 1)));
                        if (low < tt) {                                          // a retaining wall's face, capped
                            for (int y = base + low - 1; y < t - 1; y++) {
                                level.setBlock(m.set(x, y, z), hash(x * 31 + y, z, 78) < tr.accentShare() ? tr.accent() : tr.face(), 2);
                            }
                            level.setBlock(m.set(x, t - 1, z), tr.cap(), 2);
                        } else {
                            level.setBlock(m.set(x, t - 1, z), c.street(), 2);
                        }
                        any = true;
                        if (!stair(l, u, v) && u < front(l) - GARDEN && !houseAt(l, u, v)) {
                            buttress(level, m, tr, f, l, x, z, u, v, tt, base);
                        }
                        if (stair(l, u, v)) {
                            if (top(l, u + 1, v) > top(l, u, v)) {
                                level.setBlock(m.set(x, t, z), stairs(Blocks.STONE_BRICK_STAIRS.defaultBlockState(), f.inland()), 2);
                            }
                            continue;
                        }
                        if (u >= front(l) - GARDEN) {
                            garden(level, m, c, x, z, v, t);
                            continue;
                        }
                        int i = Math.floorDiv(u, CU), j = slotOf(l, v);
                        int[] rc = plot(l, i, j);
                        int hu = rc.length == 0 ? -1 : u - rc[0], hv = rc.length == 0 ? -1 : v - rc[1];
                        int i2 = Math.floorDiv(u + 1, CU);
                        int[] next = plot(l, i2, j);
                        if (hu >= 0 && hu < rc[2] && hv >= 0 && hv < rc[3]) {
                            int[] sh = houseShape(l, rc);
                            int hf = base + sh[0];                               // at its lane's level, cut into the ground behind
                            fill(level, m, x, z, t, hf, c.trim());
                            clear(level, m, x, z, hf, t + 1);
                            house(level, m, c, ctx.config().detail(), f, x, z, hu, hv, rc[2], rc[3], hf, i, j, sh[1], sh[2]);
                        } else if (next.length > 0 && u + 1 == next[0] && v == next[1] + (next[3] - 1) / 2 && doorBell(i2, j)) {
                            t = Math.max(t, base + houseShape(l, next)[0]);
                            // a beam out over the next house's door, a bell under it
                            level.setBlock(m.set(x, t + 3, z), c.trim(), 2);
                            level.setBlock(m.set(x, t + 2, z), Blocks.BELL.defaultBlockState()
                                    .setValue(BellBlock.ATTACHMENT, BellAttachType.CEILING).setValue(BellBlock.FACING, f.inland().getClockWise()), 2);
                        }
                    }
                    case CONCLAVE -> {
                        conclaveColumn(level, m, c, ctx.config().detail(), tr, rk, f, l, x, z, u, v, floor, base);
                        any = true;
                    }
                    default -> {
                    }
                }
            }
        }
        return any;
    }

    /** A buttress against the terrace wall beside (u, v), if one stands here: where a neighbour rises three or more
     *  over this column (and is not a house, the stair or the Ralinsa), one every buttress_min to buttress_max blocks
     *  along the wall's foot, its spacing the terrace's own. */
    private static void buttress(WorldGenLevel level, BlockPos.MutableBlockPos m, Terrace tr, Frame f, Layout l, int x, int z,
                                 int u, int v, int tt, int base) {
        int lvl = level(l, u, v);
        for (Direction dir : Direction.Plane.HORIZONTAL) {
            int du = dir.getStepX() * f.ix() + dir.getStepZ() * f.iz(), dv = -dir.getStepX() * f.iz() + dir.getStepZ() * f.ix();
            int nu = u + du, nv = v + dv, tn = top(l, nu, nv);
            if (tn - tt < 3 || stair(l, nu, nv) || road(l, nu, nv) >= 0 || houseAt(l, nu, nv) || Math.abs(nv) > halfWidth(l, nu, nv)) {
                continue;
            }
            int salt = du != 0 ? 0 : 1, s = du != 0 ? v : u;
            int p = tr.buttressMin() + (int) (hash(lvl, salt, 75) * (Math.max(0, tr.buttressMax() - tr.buttressMin()) + 1));
            if (Math.floorMod(s + (int) (hash(lvl, salt, 76) * p), p) != 0) {
                continue;
            }
            for (int y = base + tt; y < base + tn - 2; y++) {
                level.setBlock(m.set(x, y, z), tr.face(), 2);
            }
            BlockState top = tr.buttressTop().hasProperty(BlockStateProperties.HORIZONTAL_FACING)
                    ? tr.buttressTop().setValue(BlockStateProperties.HORIZONTAL_FACING, dir) : tr.buttressTop();
            level.setBlock(m.set(x, base + tn - 2, z), top, 2);
            return;
        }
    }

    /** The crack's walls lean in over the city here and there, high up: up to {@code rough} blocks of overhang, never
     *  lower than 16 over the street. */
    private static void overhang(WorldGenLevel level, BlockPos.MutableBlockPos m, Palette c, Rock rk, Layout l, int x, int z, int u,
                                 int v, int t, int base) {
        if (l.rough() <= 0 || u < 0 || u > l.length()) {
            return;
        }
        double hw = halfWidth(l, u, v), gap = hw - Math.abs(v);
        if (gap >= l.rough()) {
            return;
        }
        int side = v < 0 ? -1 : 1;
        int mh = base + mountain(l, u, (int) Math.round(side * (hw + 2)));
        for (int y = t + 16; y < mh - 2; y++) {
            double bulge = l.rough() * (0.5 + 0.5 * Math.sin(y * 0.7 + u * 0.9 + side)) * Math.min(1, (y - t - 16) / 6.0);
            if (gap < bulge) {
                level.setBlock(m.set(x, y, z), rockAt(c, rk, x, y, z, base, mh, false), 2);
            }
        }
    }

    /** The mountain's rock at y in a column h high: snow on top where it may lie, a strata band every nine; darker
     *  patches low down, pale streaks high up, the second rock mixed through, in blocky lumps rather than speckle. */
    private static BlockState rockAt(Palette c, Rock rk, int x, int y, int z, int base, int h, boolean snow) {
        if (y == h - 1 && snow) {
            return c.snow();
        }
        int dy = y - base;
        int band = Math.floorMod(dy + (int) Math.round(2 * Math.sin(x * 0.05 + z * 0.03)), 9);
        if (band == 0) {
            return c.band();
        }
        double n = hash(Math.floorDiv(x, 3) + Math.floorDiv(y, 2) * 7919, Math.floorDiv(z, 3), 110);
        if (dy < rk.lowTop() && !rk.low().isEmpty() && n < rk.lowShare() * 2 * (1 - dy / (double) rk.lowTop())) {
            return rk.low().get((int) (hash(x, y, 111) * rk.low().size()));
        }
        if (dy > rk.highFrom() && !rk.high().isEmpty() && hash(y, Math.floorDiv(x + z, 4), 112) < rk.highShare()) {
            return rk.high().get((int) (hash(z, y, 113) * rk.high().size()));
        }
        if (!rk.second().isEmpty() && hash(Math.floorDiv(x, 4) + Math.floorDiv(y, 3) * 131, Math.floorDiv(z, 4), 114) < rk.secondShare()) {
            return rk.second().get((int) (hash(x, z, 115) * rk.second().size()));
        }
        return c.rock();
    }

    private static void fill(WorldGenLevel level, BlockPos.MutableBlockPos m, int x, int z, int from, int to, BlockState s) {
        for (int y = Math.min(from, to - 1) - 1; y < to; y++) {
            level.setBlock(m.set(x, y, z), s, 2);
        }
    }

    private static void clear(WorldGenLevel level, BlockPos.MutableBlockPos m, int x, int z, int from, int to) {
        for (int y = from; y < to; y++) {
            if (!level.getBlockState(m.set(x, y, z)).isAir()) {
                level.setBlock(m, Blocks.AIR.defaultBlockState(), 2);
            }
        }
    }

    /** The palace gardens: shalebark of many kinds on the terrace before the Conclave, a path down its middle. */
    private static void garden(WorldGenLevel level, BlockPos.MutableBlockPos m, Palette c, int x, int z, int v, int t) {
        if (Math.abs(v) <= 4 || c.garden().isEmpty()) {
            return;
        }
        double h = hash(x, z, 21);
        if (h < 0.55) {
            level.setBlock(m.set(x, t, z), c.garden().get((int) (hash(x, z, 22) * c.garden().size())), 2);
        }
    }

    /** A Kharbranthian house (canon, TWoK 3: blocky, of daub, square windows, painted bright, red and orange most,
     *  sometimes blue or yellow; people hang bells near their homes). Ours, built per column from the house's own dice
     *  (about eight independent choices): storeys four high; the walls set one block in from the footprint, the ring
     *  outside them carrying stone pilasters at the corners (and every three or four blocks on some), storey bands,
     *  window sills, a recessed door under a beam lintel, and an overhanging cornice at the roof; daub in one shade of
     *  the house's colour, speckled with another; windows glazed, open or shuttered, one or two high; the top storey set
     *  back from the front or a side on some, leaving a roof terrace; a roof that is plain (a few odds and ends), a
     *  terrace behind a parapet, a small rooftop room, a cloth awning on posts, or a belfry. A house cut into the
     *  terrace behind has a back door onto it. */
    private static void house(WorldGenLevel level, BlockPos.MutableBlockPos m, Palette c, Detail dt, Frame f, int x, int z,
                              int hu, int hv, int su, int sv, int floor, int i, int j, int n, int backK) {
        int[] lk = look(i, j, n);
        boolean belfry = belfry(i, j);
        int stepping = lk[0], sideCut = lk[1], roofKind = lk[2], windowKind = lk[3], rhythm = lk[8];
        boolean tall = lk[4] == 1, bands = lk[5] == 1, sills = lk[6] == 1, plinth = lk[7] == 1;
        List<BlockState> fam = dt.family(i, j);
        int main = fam.size() > 1 ? lk[9] : 0;
        int[][] r = new int[n][];
        for (int k = 0; k < n; k++) {
            int fr = 0, lo = 0, hi = 0;
            if (k == n - 1 && k > 0 && stepping == 1) {
                fr = Math.max(0, Math.min(3, su - 5));
            } else if (k == n - 1 && k > 0 && stepping == 2) {
                int cut = Math.max(0, Math.min(3, sv - 5));
                lo = sideCut < 0 ? cut : 0;
                hi = sideCut < 0 ? 0 : cut;
            }
            r[k] = new int[] {fr, lo, hi};
        }
        int top = -1;
        for (int k = 0; k < n; k++) {
            if (inside(r[k], hu, hv, su, sv)) {
                top = k;
            }
        }
        level.setBlock(m.set(x, floor - 1, z), c.floor(), 2);
        if (top < 0) {
            return;
        }
        Direction inl = f.inland(), across = Direction.fromDelta(-f.iz(), 0, f.ix());   // +u, +v
        for (int k = 0; k <= top; k++) {
            int y0 = floor + k * STOREY, fu = r[k][0], lo = r[k][1], hi = sv - 1 - r[k][2], mid = (lo + hi) / 2;
            boolean fR = hu == fu, bR = hu == su - 1, lR = hv == lo, rR = hv == hi;
            boolean ring = fR || bR || lR || rR;
            boolean fW = !ring && hu == fu + 1, bW = !ring && hu == su - 2, lW = !ring && hv == lo + 1, rW = !ring && hv == hi - 1;
            boolean wall = fW || bW || lW || rW, last = k == top;
            boolean frontDoor = hv == mid && (k == 0 || stepping == 1 && k == n - 1 && k > 0);
            boolean backDoor = hv == mid && k == backK;
            for (int row = 0; row < STOREY; row++) {
                int y = y0 + row;
                BlockState b = Blocks.AIR.defaultBlockState();
                if (ring) {
                    boolean corner = (fR || bR) && (lR || rR), onSide = !(fR || bR);
                    int ri = onSide ? hu - fu : hv - lo, len = onSide ? su - fu : hi - lo + 1;
                    boolean pil = corner || rhythm > 0 && ri % rhythm == 0 && ri < len - 1;
                    boolean door = !onSide && (fR && frontDoor || bR && backDoor);
                    if (row == STOREY - 1) {
                        if (last) {
                            Direction in = fR ? inl : bR ? inl.getOpposite() : lR ? across : across.getOpposite();
                            b = corner ? dt.corniceCorner() : dt.cornice().hasProperty(BlockStateProperties.HORIZONTAL_FACING)
                                    ? dt.cornice().setValue(BlockStateProperties.HORIZONTAL_FACING, in) : dt.cornice();
                        } else if (pil) {
                            b = c.trim();
                        } else if (bands) {
                            b = dt.beam();                                      // a timber storey band
                        }
                    } else if (door) {
                        b = row == 2 ? dt.beam() : b;                           // the door's recess, a lintel over it
                    } else if (pil) {
                        b = c.trim();
                    } else if (row == 0 && k == 0 && plinth) {
                        b = c.trim();
                    } else if (row == 0 && sills && windowAt(ri, len, rhythm)) {
                        b = dt.sill();
                    }
                } else if (wall) {
                    boolean onSide = !(fW || bW), corner = (fW || bW) && (lW || rW);
                    int ri = onSide ? hu - fu : hv - lo, len = onSide ? su - fu : hi - lo + 1;
                    b = shade(fam, main, x, y, z);
                    if (!corner && row < 2 && fW && frontDoor) {
                        b = door(c, inl, row == 0);
                    } else if (!corner && row < 2 && bW && backDoor) {
                        b = door(c, inl.getOpposite(), row == 0);
                    } else if (!corner && (row == 1 || tall && row == 2) && windowAt(ri, len, rhythm)
                            && !((fW && frontDoor || bW && backDoor) && Math.abs(hv - mid) <= 1)) {
                        b = window(c, dt, f, onSide, windowKind);
                    }
                } else if (row == STOREY - 1) {
                    b = !last ? c.floor() : shade(fam, main, x, y, z);
                }
                level.setBlock(m.set(x, y, z), b, 2);
            }
        }
        // on the roof
        int roof = floor + STOREY * (top + 1);
        int fu = r[top][0], lo = r[top][1], hi = sv - 1 - r[top][2];
        boolean ringT = hu == fu || hu == su - 1 || hv == lo || hv == hi;
        boolean innerT = !ringT && (hu == fu + 1 || hu == su - 2 || hv == lo + 1 || hv == hi - 1);
        int kind = top < n - 1 ? 1 : roofKind;
        if (kind == 2 && (su - 4 - (fu + 3) < 1 || hi - 3 - (lo + 3) < 1)) {
            kind = 1;                                                            // too small for a room: a terrace
        }
        if (kind == 1 || kind == 2) {
            if (ringT) {
                level.setBlock(m.set(x, roof, z), top < n - 1 || kind == 2 ? c.rail() : shade(fam, main, x, roof, z), 2);
            }
        }
        if (kind == 2) {                                                         // a small room set back two from the walls
            int ru0 = fu + 3, ru1 = su - 4, rv0 = lo + 3, rv1 = hi - 3;
            if (hu >= ru0 && hu <= ru1 && hv >= rv0 && hv <= rv1) {
                boolean edge = hu == ru0 || hu == ru1 || hv == rv0 || hv == rv1;
                for (int row = 0; row < 3 && edge; row++) {
                    BlockState b = shade(fam, main, x, roof + row, z);
                    if (hu == ru0 && hv == (rv0 + rv1) / 2 && row < 2) {
                        b = door(c, inl, row == 0);
                    } else if (row == 1 && (hu == ru1 || hv == rv0 || hv == rv1) && (hu + hv) % 2 == 0
                            && !((hu == ru0 || hu == ru1) && (hv == rv0 || hv == rv1))) {
                        b = window(c, dt, f, hv == rv0 || hv == rv1, windowKind);
                    }
                    level.setBlock(m.set(x, roof + row, z), b, 2);
                }
                level.setBlock(m.set(x, roof + 3, z), shade(fam, main, x, roof + 3, z), 2);
            }
        } else if (kind == 3 && !dt.awning().isEmpty()) {                       // a cloth awning on posts over the front of the roof
            int au0 = fu + 1, au1 = Math.min(su - 2, fu + 5), av0 = lo + 1, av1 = hi - 1;
            if (hu >= au0 && hu <= au1 && hv >= av0 && hv <= av1) {
                boolean post = (hu == au0 || hu == au1) && (hv == av0 || hv == av1);
                if (post) {
                    level.setBlock(m.set(x, roof, z), dt.beam(), 2);
                    level.setBlock(m.set(x, roof + 1, z), dt.beam(), 2);
                }
                level.setBlock(m.set(x, roof + 2, z), dt.awning().get((int) (hash(i, j, 27) * dt.awning().size())), 2);
            }
        } else if (kind == 4) {                                                  // a belfry on the walls' corners
            int bu0 = fu + 1, bu1 = su - 2, bv0 = lo + 1, bv1 = hi - 1;
            if (hu >= bu0 && hu <= bu1 && hv >= bv0 && hv <= bv1) {
                boolean corner = (hu == bu0 || hu == bu1) && (hv == bv0 || hv == bv1), wall = hu == bu0 || hu == bu1 || hv == bv0 || hv == bv1;
                for (int y = roof; y < roof + 4 && corner; y++) {
                    level.setBlock(m.set(x, y, z), c.trim(), 2);
                }
                if (wall && !corner) {
                    level.setBlock(m.set(x, roof + 3, z), c.trim(), 2);         // the arch heads
                }
                level.setBlock(m.set(x, roof + 4, z), shade(fam, main, x, roof + 4, z), 2);
                if (hu == (bu0 + bu1) / 2 && hv == (bv0 + bv1) / 2) {
                    level.setBlock(m.set(x, roof + 2, z), Blocks.BELL.defaultBlockState()
                            .setValue(BellBlock.ATTACHMENT, BellAttachType.CEILING).setValue(BellBlock.FACING, inl), 2);
                    level.setBlock(m.set(x, roof + 3, z), c.trim(), 2);
                }
            }
        } else if (kind == 0 && !ringT && !innerT && hash(x, z, 14) < 0.06 && !dt.clutter().isEmpty()) {
            level.setBlock(m.set(x, roof, z), dt.clutter().get((int) (hash(x, z, 15) * dt.clutter().size())), 2);
        }
    }

    /** Whether the bay ri (of len, counted along the ring from its corner) holds a window: midway between pilasters. */
    private static boolean windowAt(int ri, int len, int rhythm) {
        if (ri < 1 || ri > len - 2) {
            return false;
        }
        return rhythm == 0 ? ri % 2 == 1 : ri % rhythm == rhythm / 2;
    }

    /** The house's daub: its own shade, speckled about one block in seven with another of its colour. */
    private static BlockState shade(List<BlockState> fam, int main, int x, int y, int z) {
        if (fam.size() > 1 && hash(x * 7 + y * 13, z, 23) < 1 / 7.0) {
            int o = (main + 1 + (int) (hash(x, y * 5 + z, 24) * (fam.size() - 1))) % fam.size();
            return fam.get(o);
        }
        return fam.get(main);
    }

    private static boolean inside(int[] r, int hu, int hv, int su, int sv) {
        return hu >= r[0] && hv >= r[1] && hv <= sv - 1 - r[2] && hu <= su - 1;
    }

    private static boolean perimeter(int[] r, int hu, int hv, int su, int sv) {
        return hu == r[0] || hu == su - 1 || hv == r[1] || hv == sv - 1 - r[2];
    }

    private static BlockState door(Palette c, Frame f, boolean lower) {
        return door(c, f.inland(), lower);
    }

    private static BlockState door(Palette c, Direction facing, boolean lower) {
        BlockState d = c.door();
        if (d.hasProperty(BlockStateProperties.HORIZONTAL_FACING)) {
            d = d.setValue(BlockStateProperties.HORIZONTAL_FACING, facing);
        }
        if (d.hasProperty(BlockStateProperties.DOUBLE_BLOCK_HALF)) {
            d = d.setValue(BlockStateProperties.DOUBLE_BLOCK_HALF, lower ? DoubleBlockHalf.LOWER : DoubleBlockHalf.UPPER);
        }
        return d;
    }

    /** A square window: a pane, an open hole, or a shutter (an open trapdoor folded against one side of the hole). */
    private static BlockState window(Palette c, Detail dt, Frame f, boolean side, int kind) {
        boolean alongX = side == (f.ix() != 0);
        if (kind == 1) {
            return Blocks.AIR.defaultBlockState();
        }
        if (kind == 2) {
            BlockState t = dt.shutter();
            if (t.hasProperty(BlockStateProperties.HORIZONTAL_FACING)) {
                t = t.setValue(BlockStateProperties.HORIZONTAL_FACING, alongX ? Direction.NORTH : Direction.EAST);
            }
            if (t.hasProperty(BlockStateProperties.OPEN)) {
                t = t.setValue(BlockStateProperties.OPEN, true);
            }
            return t;
        }
        BlockState w = c.window();
        if (w.hasProperty(BlockStateProperties.NORTH)) {
            w = alongX ? w.setValue(BlockStateProperties.EAST, true).setValue(BlockStateProperties.WEST, true)
                    : w.setValue(BlockStateProperties.NORTH, true).setValue(BlockStateProperties.SOUTH, true);
        }
        return w;
    }

    /** The hospital: two storeys of pale walls with tall windows, a wide door onto the stair street, a flat roof. */
    private static void hospitalColumn(WorldGenLevel level, BlockPos.MutableBlockPos m, Palette c, Frame f, int x, int z,
                                       int hu, int hv, int seabed, int floor) {
        fill(level, m, x, z, seabed, floor, c.rock());
        clear(level, m, x, z, floor, floor + HOSP_H + CLEAR);
        level.setBlock(m.set(x, floor - 1, z), c.floor(), 2);
        boolean front = hu == 0, back = hu == HOSP_DEEP - 1, side = hv == 0 || hv == HOSP_WIDE - 1;
        boolean door = hv == 0 && Math.abs(hu - HOSP_DEEP / 2) <= 1;           // the door faces the stair street
        if (front || back || side) {
            for (int y = floor; y < floor + HOSP_H; y++) {
                boolean corner = (front || back) && side;
                boolean window = !corner && (y - floor) % 4 >= 1 && (y - floor) % 4 <= 2 && ((front || back) ? hv % 3 == 1 : hu % 3 == 1);
                BlockState st = door && y < floor + 3 ? Blocks.AIR.defaultBlockState() : window ? c.window() : corner ? c.trim() : c.hospital();
                if (window && st.hasProperty(BlockStateProperties.NORTH)) {
                    boolean alongV = front || back;
                    boolean alongX = alongV == (f.ix() == 0);
                    st = alongX ? st.setValue(BlockStateProperties.EAST, true).setValue(BlockStateProperties.WEST, true)
                            : st.setValue(BlockStateProperties.NORTH, true).setValue(BlockStateProperties.SOUTH, true);
                }
                level.setBlock(m.set(x, y, z), st, 2);
            }
        } else {
            level.setBlock(m.set(x, floor + 3, z), c.floor(), 2);               // the upper floor
            if (hu % 4 == 2 && hv % 4 == 2) {
                level.setBlock(m.set(x, floor + 2, z), c.lamp(), 2);
                level.setBlock(m.set(x, floor + HOSP_H - 2, z), c.lamp(), 2);
            }
        }
        level.setBlock(m.set(x, floor + HOSP_H, z), c.trim(), 2);
    }

    /** The Conclave (canon, TWoK 3 and 7: the palace cut into the mountain at the top of the city, the Veil inside it,
     *  the Palanaeum beneath). Ours, built to read from the harbour: before it a forecourt cut back into the cliff; a
     *  stepped arch frame three deep in the terrace walls' brick, buttresses at its sides, squat copper domes on its top
     *  (canon); set back inside it the facade, painted white (canon), HALL_H high, pilasters standing proud every four, three tiers of windows, a great door seven wide and
     *  nine high, a stepped pediment. Behind, the Veil: a hall HALL_H high with three rows of balconies cut into its
     *  smooth side walls and lamps hanging from its ceiling; a steel double door in its back wall. */
    private static void conclaveColumn(WorldGenLevel level, BlockPos.MutableBlockPos m, Palette c, Detail dt, Terrace tr, Rock rk,
                                       Frame f, Layout l, int x, int z, int u, int v, int seabed, int base) {
        int du = u - front(l), tc = base + hallFloor(l), av = Math.abs(v);
        if (du < 0) {
            forecourtColumn(level, m, c, dt, tr, x, z, du, av, seabed, tc);
            return;
        }
        if (du > HALL_LEN) {
            palanaeumColumn(level, m, c, dt, rk, l, x, z, u, v, du - HALL_LEN - 1 - (PIT + 2), seabed, base, tc);
            return;
        }
        boolean frontWall = du == 0, backWall = du == HALL_LEN, sideWall = av == HALL_HALF;
        int mtn = mountain(l, u, v);
        int rockTop = mtn > 0 ? base + mtn : tc + HALL_H + 1;
        int roof = Math.max(rockTop, tc + HALL_H + 1);
        for (int y = Math.min(seabed, tc - 1) - 1; y < roof; y++) {              // solid first, then carve
            level.setBlock(m.set(x, y, z), mtn > 0 ? rockAt(c, rk, x, y, z, base, roof, false) : c.trim(), 2);
        }
        if (av > HALL_HALF) {                                                    // the Veil's balconies, cut into the walls
            for (int row : BALCONIES) {
                if (balcony(du)) {
                    for (int y = tc + row; y < tc + row + 3; y++) {
                        level.setBlock(m.set(x, y, z), Blocks.AIR.defaultBlockState(), 2);
                    }
                    level.setBlock(m.set(x, tc + row - 1, z), c.floor(), 2);
                    if (av == HALL_HALF + ALCOVE && Math.floorMod(du - 1, 6) == 2) {
                        level.setBlock(m.set(x, tc + row + 1, z), c.lamp(), 2);
                    }
                }
            }
            return;
        }
        if (mtn <= 0 && !(frontWall || backWall || sideWall)) {
            clear(level, m, x, z, tc + HALL_H + 1, roof + CLEAR);
        }
        if (frontWall) {
            for (int y = tc; y <= tc + HALL_H; y++) {
                int row = y - tc;
                BlockState s = dt.facade();
                boolean pil = Math.floorMod(v, 4) == 0;
                boolean tier = row >= 12 && row <= 15 || row >= 18 && row <= 21 || row >= 24 && row <= 27;
                if (av <= 3 && row < 9) {
                    s = Blocks.AIR.defaultBlockState();                          // the great door
                } else if (av <= 4 && row == 9) {
                    s = c.trim();
                } else if (row == HALL_H || row == 10 || row == 16 || row == 22) {
                    s = c.trim();                                                // the bands between the tiers
                } else if (!pil && Math.floorMod(v, 4) == 2 && (tier || av >= 6 && row >= 2 && row <= 6)) {
                    s = c.window();
                    if (s.hasProperty(BlockStateProperties.NORTH)) {
                        s = f.ix() != 0 ? s.setValue(BlockStateProperties.NORTH, true).setValue(BlockStateProperties.SOUTH, true)
                                : s.setValue(BlockStateProperties.EAST, true).setValue(BlockStateProperties.WEST, true);
                    }
                }
                level.setBlock(m.set(x, y, z), s, 2);
            }
            level.setBlock(m.set(x, tc + HALL_H + 1, z), c.trim(), 2);         // the pediment, stepped
            for (int k = 1; k <= (HALL_HALF - av) / 5; k++) {
                level.setBlock(m.set(x, tc + HALL_H + 1 + k, z), c.trim(), 2);
            }
            level.setBlock(m.set(x, tc - 1, z), c.trim(), 2);
        } else if (backWall || sideWall) {
            for (int y = tc; y <= tc + HALL_H; y++) {
                BlockState s = c.floor();                                        // smooth stone walls
                if (sideWall && balcony(du)) {
                    for (int row : BALCONIES) {
                        if (y == tc + row) {
                            s = c.rail();                                        // the balcony's parapet
                        } else if (y > tc + row && y < tc + row + 3) {
                            s = Blocks.AIR.defaultBlockState();
                        } else if (y == tc + row - 1) {
                            s = c.trim();
                        }
                    }
                } else if (backWall && (v == -1 || v == 0) && y < tc + 2) {
                    s = steelDoor(dt, f, y == tc, v == -1);                      // the steel door to the Palanaeum
                } else if (backWall && Math.abs(v) <= 2 && y < tc + 4) {
                    s = c.trim();                                                // its frame
                }
                level.setBlock(m.set(x, y, z), s, 2);
            }
            level.setBlock(m.set(x, tc - 1, z), c.trim(), 2);
        } else {
            level.setBlock(m.set(x, tc - 1, z), ((du + v) & 3) == 0 ? c.trim() : c.floor(), 2);
            int pillar = KharbranthPlan.veilPillar(du, v);
            for (int y = tc; y < tc + HALL_H; y++) {
                int row = y - tc;                                                // a colonnade down each side of the Veil:
                boolean stone = pillar == 2 || pillar == 1 && (row < 2 || row >= HALL_H - 2);   // shafts, wider foot and head
                level.setBlock(m.set(x, y, z), stone ? c.trim() : Blocks.AIR.defaultBlockState(), 2);
            }
            level.setBlock(m.set(x, tc + HALL_H, z), c.rock(), 2);
            if (Math.floorMod(du, 6) == 3 && Math.floorMod(v, 6) == 3) {
                for (int y = tc + HALL_H - 8; y < tc + HALL_H; y++) {
                    level.setBlock(m.set(x, y, z), dt.chain(), 2);
                }
                level.setBlock(m.set(x, tc + HALL_H - 9, z), c.lamp(), 2);
            }
        }
    }

    private static BlockState steelDoor(Detail dt, Frame f, boolean lower, boolean left) {
        BlockState b = dt.steelDoor();
        if (b.hasProperty(BlockStateProperties.HORIZONTAL_FACING)) {
            b = b.setValue(BlockStateProperties.HORIZONTAL_FACING, f.inland());
        }
        if (b.hasProperty(BlockStateProperties.DOUBLE_BLOCK_HALF)) {
            b = b.setValue(BlockStateProperties.DOUBLE_BLOCK_HALF, lower ? DoubleBlockHalf.LOWER : DoubleBlockHalf.UPPER);
        }
        if (b.hasProperty(BlockStateProperties.DOOR_HINGE)) {
            b = b.setValue(BlockStateProperties.DOOR_HINGE, left ? net.minecraft.world.level.block.state.properties.DoorHingeSide.LEFT
                    : net.minecraft.world.level.block.state.properties.DoorHingeSide.RIGHT);
        }
        return b;
    }

    /** The Palanaeum (canon, TWoK 7 and 33: past the Veil, behind its steel door; the library cut into the rock as an
     *  upside-down pyramid, balcony walkways sloping down round its four walls, lifts): a square chamber, a walk round
     *  the pit's mouth with a rail at its lip; in the pit, a walkway sloping down round the four walls, one band in per
     *  turn (the seam where p wraps joins a band to the next one in), shelves along its back, a rail at its lip; three
     *  lifts' chains. pu is along the chamber from its middle. */
    private static void palanaeumColumn(WorldGenLevel level, BlockPos.MutableBlockPos m, Palette c, Detail dt, Rock rk, Layout l,
                                        int x, int z, int u, int v, int pu, int seabed, int base, int tc) {
        int mtn = mountain(l, u, v), roof = Math.max(base + mtn, tc + PAL_H + 2);
        for (int y = Math.min(seabed, tc - 1) - 1; y < roof; y++) {
            level.setBlock(m.set(x, y, z), mtn > 0 ? rockAt(c, rk, x, y, z, base, roof, false) : c.trim(), 2);
        }
        int s = Math.max(Math.abs(pu), Math.abs(v));
        if (s >= PIT + 2 && !(pu == -(PIT + 2) && Math.abs(v) <= 1)) {
            return;                                                              // the chamber's walls, solid rock
        }
        if (s >= PIT + 2) {                                                      // the way in from the steel door
            level.setBlock(m.set(x, tc - 1, z), c.trim(), 2);
            for (int y = tc; y < tc + 4; y++) {
                level.setBlock(m.set(x, y, z), Blocks.AIR.defaultBlockState(), 2);
            }
            return;
        }
        level.setBlock(m.set(x, tc - 1, z), c.floor(), 2);
        for (int y = tc; y < tc + PAL_H; y++) {
            level.setBlock(m.set(x, y, z), Blocks.AIR.defaultBlockState(), 2);
        }
        level.setBlock(m.set(x, tc + PAL_H, z), c.trim(), 2);
        if (Math.floorMod(pu, 6) == 3 && Math.floorMod(v, 6) == 3) {
            level.setBlock(m.set(x, tc + PAL_H - 1, z), c.lamp(), 2);
        }
        if (s == PIT + 1) {
            level.setBlock(m.set(x, tc, z), c.rail(), 2);                        // the rail round the pit's mouth
            return;
        }
        int n = 0;
        while (n < LEVELS && PIT - n * LEDGE >= s) {
            n++;
        }
        double p = (Math.atan2(v, pu) + Math.PI) / (2 * Math.PI);
        int ledge = tc - 2 - (int) Math.round((n - 1 + p) * LEVEL_H);
        if (n == 0) {
            return;
        }
        for (int y = ledge + 1; y < tc; y++) {
            level.setBlock(m.set(x, y, z), Blocks.AIR.defaultBlockState(), 2);
        }
        level.setBlock(m.set(x, ledge, z), c.floor(), 2);
        double outer = PIT - (n - 1) * LEDGE, inner = PIT - n * LEDGE;
        boolean seam = p < 0.04 || p > 0.96;
        boolean lift = pu == 0 && (v == 0 || Math.abs(v) == LIFT);
        if (lift) {
            for (int y = ledge + 1; y < tc + PAL_H; y++) {
                level.setBlock(m.set(x, y, z), dt.chain(), 2);
            }
        } else if (s > outer - 1) {
            for (int y = ledge + 1; y <= Math.min(ledge + 3, tc - 2); y++) {
                level.setBlock(m.set(x, y, z), y == ledge + 3 && hash(x, z, 31) < 0.15 ? c.lamp() : c.shelf(), 2);
            }
        } else if (n < LEVELS && s <= inner + 1 && !seam) {
            level.setBlock(m.set(x, ledge + 1, z), c.rail(), 2);
        }
    }

    /** Before the Conclave's front (du from -FORE to -1): the forecourt's paving; the arch frame, three steps deep, in
     *  the terrace walls' brick, its opening widening and rising a step at a time outward, arched over the top; the
     *  facade's pilasters, one proud; buttresses at the frame's sides, sloping down outward from its top; lamps. */
    private static void forecourtColumn(WorldGenLevel level, BlockPos.MutableBlockPos m, Palette c, Detail dt, Terrace tr, int x,
                                        int z, int du, int av, int seabed, int tc) {
        fill(level, m, x, z, seabed, tc, c.rock());
        level.setBlock(m.set(x, tc - 1, z), c.floor(), 2);
        clear(level, m, x, z, tc, tc + HALL_H + 40);
        int k = -du;                                                             // 1 at the facade, outward from there
        int top = tc + HALL_H + 8;
        if (k <= 3 && av <= HALL_HALF + FRAME) {                                 // the frame
            int open = HALL_HALF + k - 1;
            double t = Math.min(1, av / (double) (open + 1));
            int arch = tc + HALL_H + 1 + k + (int) Math.round(4 * (1 - t * t));
            for (int y = tc; y < top; y++) {
                boolean hole = av <= open && y < arch;
                if (!hole) {
                    level.setBlock(m.set(x, y, z), hash(x * 31 + y, z, 78) < tr.accentShare() ? tr.accent() : tr.face(), 2);
                }
            }
            if (k == 1 && av <= HALL_HALF && Math.floorMod(av, 4) == 0) {        // a pilaster, one proud of the facade
                fill(level, m, x, z, av <= 4 ? tc + 10 : tc, tc + HALL_H + 1, c.trim());   // none across the great door
            }
            for (int dv : DOMES) {                                               // squat domes on the ledge above
                double d = Math.pow((av - dv) / 2.5, 2) + Math.pow((k - 2) / 1.5, 2);
                if (d <= 1) {
                    fill(level, m, x, z, top, top + (d < 0.35 ? 3 : d < 0.75 ? 2 : 1), dt.dome());
                }
            }
        } else if (av > HALL_HALF + FRAME && av <= HALL_HALF + FRAME + BUTT) {   // a buttress
            int h = top - (k - 1) * 3;
            if (h > tc) {
                fill(level, m, x, z, tc, h, tr.face());
                BlockState cap = tr.buttressTop();
                level.setBlock(m.set(x, h, z), cap, 2);
            }
        } else if (av == HALL_HALF + 2 && (k == 5 || k == FORE)) {              // lamps on posts
            fill(level, m, x, z, tc, tc + 3, c.rail());
            level.setBlock(m.set(x, tc + 3, z), c.lamp(), 2);
        }
    }

    /** The harbour (canon, TWoK 3: a natural harbour; its docks are free to every ship), column by column from the plan:
     *  the wharf, walled in stone at its edge, with warehouses along its back, cranes and steps down to the water along
     *  its edge, bollards and cargo; piers of five kinds out from it; and the breakwater with its light. No ships. */
    private static boolean harbourColumn(WorldGenLevel level, BlockPos.MutableBlockPos m, Palette c, Detail dt, Frame f, Layout l,
                                         int x, int z, int u, int v, int ground, int floor, int base) {
        Port p = l.port();
        int eu = edge(l, v), deck = base - 1;
        boolean any = false;
        if (wharf(l, v) > 0 && u >= eu) {                                        // the wharf and the quay
            fill(level, m, x, z, floor, base, u == eu ? c.trim() : c.rock());
            level.setBlock(m.set(x, deck, z), u == eu ? c.trim() : c.street(), 2);
            clear(level, m, x, z, base, Math.max(ground, base) + CLEAR);
            any = true;
            int[] store = storeAt(l, u, v);
            if (store != null) {
                storeColumn(level, m, c, dt, f, x, z, -QUAY - 1 - u, v - store[0], store[2], store[1] - store[0] + 1, base);
            } else if (steps(l, v) && (u == eu || u == eu + 1)) {
                level.setBlock(m.set(x, deck, z), u == eu ? Blocks.AIR.defaultBlockState() : stairs(Blocks.STONE_BRICK_STAIRS.defaultBlockState(), f.inland()), 2);
                if (u == eu) {
                    level.setBlock(m.set(x, deck - 1, z), stairs(Blocks.STONE_BRICK_STAIRS.defaultBlockState(), f.inland()), 2);
                }
            } else if (u == eu && Math.floorMod(v, p.bollard()) == 0 && pierAt(l, u - 1, v) == null && !crane(l, v)) {
                level.setBlock(m.set(x, base, z), c.rail(), 2);
            } else if (u < -QUAY && u > eu && !crane(l, v) && hash(x, z, 89) < p.cargo() && !dt.cargo().isEmpty()) {
                level.setBlock(m.set(x, base, z), dt.cargo().get((int) (hash(x, z, 90) * dt.cargo().size())), 2);
            }
        } else {
            int bw = breakwater(l, u, v);
            int[] pa = pierAt(l, u, v);
            if (bw > 0) {                                                        // the breakwater, and its light at the end
                fill(level, m, x, z, floor, base, c.trim());
                level.setBlock(m.set(x, deck, z), c.street(), 2);
                clear(level, m, x, z, base, Math.max(ground, base) + CLEAR);
                if (bw == 2) {
                    int h = p.light().pick(hash(l.x(), l.z(), 100));
                    fill(level, m, x, z, base, base + h, c.trim());
                    if (breakwater(l, u + 1, v) == 2 && breakwater(l, u - 1, v) == 2 && breakwater(l, u, v + 1) == 2
                            && breakwater(l, u, v - 1) == 2) {
                        level.setBlock(m.set(x, base + h, z), c.lamp(), 2);
                    } else {
                        level.setBlock(m.set(x, base + h, z), c.rail(), 2);
                    }
                } else if (Math.floorMod(u + v, p.bollard() * 2) == 0 && breakwater(l, u, v + 1) * breakwater(l, u, v - 1) == 0) {
                    level.setBlock(m.set(x, base, z), c.rail(), 2);
                }
                any = true;
            } else if (pa != null) {
                any = pier(level, m, c, dt, l, x, z, u, v, piers(l)[pa[0]], pa[1] == 2, ground, floor, base);
            }
        }
        // a crane: a timber mast two blocks in from the edge, its boom out over the water, a chain with a load
        int cu = eu + 2;
        if (crane(l, v) && u >= cu - 4 && u <= cu + 1 && wharf(l, v) > 4) {
            BlockState boom = dt.beam().hasProperty(BlockStateProperties.AXIS)
                    ? dt.beam().setValue(BlockStateProperties.AXIS, f.ix() != 0 ? Direction.Axis.X : Direction.Axis.Z) : dt.beam();
            if (u == cu) {
                fill(level, m, x, z, base, base + 8, dt.beam());
            } else {
                level.setBlock(m.set(x, base + 7, z), boom, 2);
            }
            if (u == cu - 4) {
                for (int y = base + 3; y < base + 7; y++) {
                    level.setBlock(m.set(x, y, z), dt.chain(), 2);
                }
                if (!dt.cargo().isEmpty()) {
                    level.setBlock(m.set(x, base + 2, z), dt.cargo().get((int) (hash(x, z, 101) * dt.cargo().size())), 2);
                }
            }
            any = true;
        }
        return any;
    }

    /** A pier: wooden decks on posts every three (plain, T-head, L-head), a solid stone mole with lamps at its end, or a
     *  stone deck on pillars every four or five; bollards every few blocks along its edges. */
    private static boolean pier(WorldGenLevel level, BlockPos.MutableBlockPos m, Palette c, Detail dt, Layout l, int x, int z,
                                int u, int v, int[] p, boolean head, int ground, int floor, int base) {
        int v0 = p[0], w = p[1], kind = p[3], root = edge(l, v0 + w / 2), end = root - p[2], out = root - u, deck = base - 1;
        boolean sideEdge = v == v0 || v == v0 + w - 1 || head;
        if (kind == 3) {
            fill(level, m, x, z, floor, base, c.trim());
            level.setBlock(m.set(x, deck, z), c.street(), 2);
            if (u == end && (v == v0 || v == v0 + w - 1)) {
                level.setBlock(m.set(x, base, z), c.lamp(), 2);
            } else if (sideEdge && out % l.port().bollard() == 0) {
                level.setBlock(m.set(x, base, z), c.rail(), 2);
            }
            return true;
        }
        if (kind == 4) {
            int span = 4 + (int) (hash(v0, w, 102) * 2);
            boolean pillar = (v == v0 || v == v0 + w - 1) && (out % span == 0 || u == end);
            if (pillar) {
                fill(level, m, x, z, floor, base, c.trim());
            }
            level.setBlock(m.set(x, deck, z), c.trim(), 2);
            if (sideEdge && out % l.port().bollard() == 0 && !pillar) {
                level.setBlock(m.set(x, base, z), c.rail(), 2);
            }
            return true;
        }
        boolean post = sideEdge && (out % 3 == 0 || u == end);
        if (post) {
            for (int y = deck; y >= floor - 1; y--) {
                level.setBlock(m.set(x, y, z), c.pier(), 2);
            }
            if (out % l.port().bollard() == 0 || u == end) {
                level.setBlock(m.set(x, base, z), c.pier(), 2);                  // the post runs up as a bollard
            }
        } else {
            level.setBlock(m.set(x, deck, z), dt.deck(), 2);
            if (hash(x, z, 91) < l.port().cargo() && !dt.cargo().isEmpty()) {
                level.setBlock(m.set(x, base, z), dt.cargo().get((int) (hash(x, z, 92) * dt.cargo().size())), 2);
            }
        }
        return true;
    }

    /** A warehouse: two storeys, stone below and daub above, a wide door onto the wharf in its seaward face, windows in
     *  the upper storey, a flat roof behind a parapet. hu runs from its back (0) to its front (deep - 1). */
    private static void storeColumn(WorldGenLevel level, BlockPos.MutableBlockPos m, Palette c, Detail dt, Frame f, int x, int z,
                                    int hu, int hv, int deep, int len, int base) {
        List<BlockState> fam = dt.family(hu - hv, deep * 31 + len);
        boolean front = hu == deep - 1, back = hu == 0, side = hv == 0 || hv == len - 1, wall = front || back || side;
        boolean corner = (front || back) && side;
        for (int row = 0; row < 2 * STOREY; row++) {
            int y = base + row;
            BlockState b = Blocks.AIR.defaultBlockState();
            if (wall) {
                b = row < STOREY ? c.trim() : shade(fam, 0, x, y, z);
                if (front && !corner && Math.abs(hv - (len - 1) / 2) <= 1 && row < 3) {
                    b = Blocks.AIR.defaultBlockState();                          // the wide door
                } else if (front && !corner && Math.abs(hv - (len - 1) / 2) <= 1 && row == 3) {
                    b = dt.beam();
                } else if (!corner && row == STOREY + 1 && (side ? hu % 2 == 1 : hv % 3 == 1)) {
                    b = window(c, dt, f, side, 0);
                }
            } else if (row == STOREY - 1) {
                b = c.floor();
            }
            level.setBlock(m.set(x, y, z), b, 2);
        }
        level.setBlock(m.set(x, base + 2 * STOREY, z), c.floor(), 2);
        if (wall) {
            level.setBlock(m.set(x, base + 2 * STOREY + 1, z), c.rail(), 2);
        }
    }

    private static BlockState stairs(BlockState s, Direction facing) {
        if (s.hasProperty(BlockStateProperties.HORIZONTAL_FACING)) {
            s = s.setValue(BlockStateProperties.HORIZONTAL_FACING, facing);
        }
        if (s.hasProperty(BlockStateProperties.HALF)) {
            s = s.setValue(BlockStateProperties.HALF, Half.BOTTOM);
        }
        return s;
    }

}
