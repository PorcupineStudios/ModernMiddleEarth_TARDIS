package com.porcupinestudios.stormlight.world;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.FeatureConfiguration;

/**
 * Urithiru, the tower city of the Knights Radiant ({@code stormlight_archive:urithiru}; docs/plans/roshar-regions/urithiru.md).
 * Canon (Oathbringer 4, 8, 25 and the Coppermind's Urithiru page via search; paraphrased): a tower as wide as a city and
 * as tall as a small mountain, of ten tiers, each smaller than the one below; the tiers look round from the front but are
 * half circles, flat on the east, the stormward side; the roofs of the wider lower tiers held gardens and fields, and the
 * bottom tier juts out in sections each the size of a plateau, grooved with old furrows; its stone is carved in smooth
 * bands of brown, yellow, red, orange and emerald; a shaft as wide as a ballroom rises through the middle from the first
 * floor to the last, lined with balcony lifts that crawl along trenches in its walls; many balconies and windows; the ten
 * Oathgate platforms stand in a ring round a great plaza before the tower (east), each about ten feet high with wide
 * ramps, a round building at its middle with a curved wall, a lock plate in it and glyph mosaics on its floor
 * (Oathbringer 58).
 *
 * <p>Ours: scaled to fit the world's height (the real tower would be some 800 blocks); every column follows from
 * {@link #tiers}, so each chunk builds its own part. The tiers' storeys are hollow with floors, pillars and sphere lamps,
 * the outer walls banded in the five strata, windows on every storey, big glazed bays on the flat east face; terraces of
 * cold, empty furrows on the roofs; on each Oathgate platform its round building with a mosaic floor (the dome, the strata
 * bands on it and the ramps' direction are guesses; no lock plate). The east-facing front plaza is levelled stone; canon's
 * lower tiers meld into mountains to the north and south, which the flat land leaves out. Rooms, corridors and the lifts' workings are not built.
 */
public class UrithiruFeature extends Feature<UrithiruFeature.Config> {
    public record Config(int x, int z, int baseY, int radius, int tiers, int tierHeight, int storey,
                         List<BlockState> strata, BlockState floor, BlockState glass, BlockState lamp,
                         BlockState furrow, BlockState plaza, BlockState platform, int band, BlockState mosaic) implements FeatureConfiguration {
        public static final Codec<Config> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.INT.fieldOf("x").forGetter(Config::x),
                Codec.INT.fieldOf("z").forGetter(Config::z),
                Codec.INT.optionalFieldOf("base_y", Integer.MIN_VALUE).forGetter(Config::baseY),
                Codec.intRange(24, 200).fieldOf("radius").forGetter(Config::radius),
                Codec.intRange(2, 12).fieldOf("tiers").forGetter(Config::tiers),
                Codec.intRange(6, 40).fieldOf("tier_height").forGetter(Config::tierHeight),
                Codec.intRange(3, 8).fieldOf("storey").forGetter(Config::storey),
                BlockState.CODEC.listOf().fieldOf("strata").forGetter(Config::strata),
                BlockState.CODEC.fieldOf("floor").forGetter(Config::floor),
                BlockState.CODEC.fieldOf("glass").forGetter(Config::glass),
                BlockState.CODEC.fieldOf("lamp").forGetter(Config::lamp),
                BlockState.CODEC.fieldOf("furrow").forGetter(Config::furrow),
                BlockState.CODEC.fieldOf("plaza").forGetter(Config::plaza),
                BlockState.CODEC.fieldOf("platform").forGetter(Config::platform),
                Codec.intRange(1, 24).optionalFieldOf("band", 5).forGetter(Config::band),
                BlockState.CODEC.optionalFieldOf("mosaic", Blocks.CHISELED_STONE_BRICKS.defaultBlockState()).forGetter(Config::mosaic)).apply(i, Config::new));

        /** The radius of tier {@code t}: from the full radius down to a third at the top. */
        double r(int t) {
            return radius * (1 - 0.68 * t / Math.max(1, tiers - 1));
        }

        double lobeR() {
            return radius * 0.2;
        }

        double lobeD() {
            return radius * 1.07;
        }

        /** The shaft: its middle (x offset; z is 0) and radius, inside the top tier. */
        int shaftX() {
            return -(int) (r(tiers - 1) / 2);
        }

        int shaftR() {
            return Math.max(3, (int) (r(tiers - 1) / 5));
        }

        /** The Oathgate ring: its middle east of the face, its radius, each platform's radius. */
        double gateX() {
            return radius * 0.7;
        }

        double gateRing() {
            return radius * 0.4;
        }

        double padR() {
            return Math.max(4, radius * 0.07);
        }

        double reach() {
            return Math.max(lobeD() + lobeR(), gateX() + gateRing() + padR() + 8) + 2;
        }
    }

    private static final int LOBES = 5, GATES = 10, RAMP = 6;

    public UrithiruFeature() {
        super(Config.CODEC);
    }

    /** Whether a column is inside tier {@code t}: the west half disc (flat face at x = 0); the bottom tier's lobes. */
    static boolean inside(Config c, int t, int rx, int rz) {
        if (rx > 0) {
            return false;
        }
        if (Math.hypot(rx, rz) <= c.r(t)) {
            return true;
        }
        if (t == 0) {
            for (int i = 0; i < LOBES; i++) {
                double a = Math.PI / 2 + Math.PI * (i + 0.5) / LOBES;
                if (Math.hypot(rx - Math.cos(a) * c.lobeD(), rz - Math.sin(a) * c.lobeD()) <= c.lobeR()) {
                    return true;
                }
            }
        }
        return false;
    }

    /** How many tiers stand over a column. */
    static int tiers(Config c, int rx, int rz) {
        int n = 0;
        while (n < c.tiers() && inside(c, n, rx, rz)) {
            n++;
        }
        return n;
    }

    private static boolean edge(Config c, int t, int rx, int rz) {
        return !inside(c, t, rx + 1, rz) || !inside(c, t, rx - 1, rz) || !inside(c, t, rx, rz + 1) || !inside(c, t, rx, rz - 1);
    }

    private int base(Config c) {
        return c.baseY() != Integer.MIN_VALUE ? c.baseY() : Math.max(64, Mth.floor(RosharMap.get().surfaceAt(c.x(), c.z())));
    }

    @Override
    public boolean place(FeaturePlaceContext<Config> ctx) {
        WorldGenLevel level = ctx.level();
        Config c = ctx.config();
        int x0 = (ctx.origin().getX() >> 4) << 4, z0 = (ctx.origin().getZ() >> 4) << 4;
        double near = Math.hypot(Math.max(0, Math.abs(x0 + 8 - c.x()) - 8), Math.max(0, Math.abs(z0 + 8 - c.z()) - 8));
        if (near > c.reach() + c.gateX()) {
            return false;
        }
        int base = base(c);
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
        boolean any = false;
        for (int x = x0; x < x0 + 16; x++) {
            for (int z = z0; z < z0 + 16; z++) {
                any |= column(level, c, x, z, x - c.x(), z - c.z(), base, m);
            }
        }
        return any;
    }

    private static boolean column(WorldGenLevel level, Config c, int x, int z, int rx, int rz, int base, BlockPos.MutableBlockPos m) {
        int n = tiers(c, rx, rz);
        boolean plaza = rx > 0 && (rx <= 10 && Math.abs(rz) <= c.r(0) || Math.hypot(rx - c.gateX(), rz) <= c.gateRing() + c.padR() + 8);
        if (n == 0 && !plaza) {
            return false;
        }
        int ground = FeatureSurface.height(level, x, z);
        int T = c.tierHeight(), S = c.storey();
        int top = base + n * T;
        for (int y = Math.min(ground, base) - 1; y < base; y++) {                // the levelled plateau
            level.setBlock(m.set(x, y, z), y == base - 1 && n == 0 ? c.plaza() : strata(c, y), 2);
        }
        for (int y = base; y < Math.max(ground, top) + 3; y++) {
            level.setBlock(m.set(x, y, z), Blocks.AIR.defaultBlockState(), 2);
        }
        if (n == 0) {
            gates(level, c, x, z, rx, rz, base, m);
            return true;
        }
        double sd = Math.hypot(rx - c.shaftX(), rz);
        int sr = c.shaftR();
        for (int y = base; y < top; y++) {
            int h = y - base, t = h / T, local = h % T;
            if (sd <= sr) {                                                       // the open shaft
                double a = Math.atan2(rz, rx - c.shaftX());
                int lift = Math.floorMod((int) Math.floor(a / (Math.PI / 4)), 8);
                if (sd > sr - 2 && Math.floorMod(h - lift * 23, 37) == 0) {
                    level.setBlock(m.set(x, y, z), c.floor(), 2);                // a balcony lift
                }
                continue;
            }
            if (sd <= sr + 1) {
                level.setBlock(m.set(x, y, z), strata(c, y), 2);                  // the shaft's wall
                continue;
            }
            if (edge(c, t, rx, rz)) {
                level.setBlock(m.set(x, y, z), window(c, t, rx, rz, local) ? c.glass() : strata(c, y), 2);
                continue;
            }
            if (local % S == 0) {
                level.setBlock(m.set(x, y, z), c.floor(), 2);
            } else if (Math.floorMod(rx, 10) == 0 && Math.floorMod(rz, 10) == 0) {
                level.setBlock(m.set(x, y, z), strata(c, y), 2);                  // pillars
            } else if (local % S == S - 1 && Math.floorMod(rx, 10) == 5 && Math.floorMod(rz, 10) == 5) {
                level.setBlock(m.set(x, y, z), c.lamp(), 2);
            }
        }
        if (sd <= sr) {
            return true;
        }
        // the roof: furrowed terraces on the lower tiers, a parapet at each edge; the crown on the top tier
        level.setBlock(m.set(x, top, z), n < c.tiers() && Math.floorMod(rx, 3) == 0 ? c.furrow() : strata(c, top), 2);
        if (edge(c, n - 1, rx, rz)) {
            level.setBlock(m.set(x, top + 1, z), strata(c, top + 1), 2);
            if (n == c.tiers() && Math.floorMod(rx + rz, 2) == 0) {
                level.setBlock(m.set(x, top + 2, z), strata(c, top + 2), 2);
            }
        }
        return true;
    }

    private static boolean window(Config c, int t, int rx, int rz, int local) {
        int s = local % c.storey();
        if (s == 0 || local < c.storey() && t == 0 && rx < 0 && Math.abs(rz) < 3) {
            return false;
        }
        if (rx == 0) {                                                            // the stormward face: wide bays
            return Math.floorMod(rz, 6) != 0;
        }
        int around = (int) Math.round(Math.atan2(rz, rx) * c.r(t));
        return s <= 2 && Math.floorMod(around, 4) < 2;
    }

    /** The Oathgate platforms in a ring on the plateau before the tower, ramps toward the ring's middle, a small
     *  domed building on each. */
    private static void gates(WorldGenLevel level, Config c, int x, int z, int rx, int rz, int base, BlockPos.MutableBlockPos m) {
        double pr = c.padR();
        for (int g = 0; g < GATES; g++) {
            double a = 2 * Math.PI * g / GATES;
            double gx = c.gateX() + Math.cos(a) * c.gateRing(), gz = Math.sin(a) * c.gateRing();
            double dx = rx - gx, dz = rz - gz, d = Math.hypot(dx, dz);
            double ix = -Math.cos(a), iz = -Math.sin(a);                         // toward the ring's middle
            double along = dx * ix + dz * iz, across = Math.abs(-dx * iz + dz * ix);
            int height = 0;
            if (d <= pr) {
                height = 3;
            } else if (across <= 1.5 && along > 0 && along <= pr + RAMP) {
                height = Math.max(0, (int) Math.ceil(3 * (pr + RAMP - along) / RAMP));
            }
            for (int y = base; y < base + height; y++) {
                level.setBlock(m.set(x, y, z), c.platform(), 2);
            }
            if (d <= pr && d > 1.5 && d <= 2.5) {                                 // the little building
                boolean door = along > 1.5 && across < 1;
                for (int y = base + 3; y < base + 6; y++) {
                    if (!(door && y < base + 5)) {
                        level.setBlock(m.set(x, y, z), strata(c, base + 6 + g), 2);
                    }
                }
            }
            if (d <= 1.5) {
                level.setBlock(m.set(x, base + 2, z), c.mosaic(), 2);              // the glyph mosaic floor
            }
            if (d <= 2.5) {
                level.setBlock(m.set(x, base + 6, z), strata(c, base + 6 + g), 2);
                if (d <= 1.5) {
                    level.setBlock(m.set(x, base + 7, z), strata(c, base + 6 + g), 2);
                }
            }
        }
    }

    /** The carved bands: {@code band} blocks each, through the strata list in order (repeat a colour to weight it). */
    private static BlockState strata(Config c, int y) {
        return c.strata().get(Math.floorMod(Math.floorDiv(y, c.band()), c.strata().size()));
    }
}
