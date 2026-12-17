package com.porcupinestudios.stormlight.world;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.FeatureConfiguration;

/**
 * The Skybreakers' stronghold on the Purelake ({@code stormlight_archive:skybreaker_compound};
 * docs/plans/roshar-regions/purelake.md). Canon (Coppermind's Purelake page via search; paraphrased): the Skybreakers
 * keep a stronghold on the lake's northern edge, in Marabethia, where they train their squires, often using the lake
 * itself, as by setting things in the water for the squires to fetch; Marabethia's rulers call on them to enforce the
 * law, as when prisoners broke out of a small north-shore town's jail (1174; the squires hunted them as a test); the
 * squires' fighting test was held on the lake, on poles topped with pouches of coloured powder reached by Lashing
 * (Oathbringer 98).
 *
 * <p>Ours (all guesses past where it is, what it is for and the powder poles): a square walled compound of smooth
 * basalt, austere as the order's law, with a gate to the lake; barracks along the west wall, a cell block with barred
 * windows on the east (canon's jail was the town's, not the order's); a bare training yard; a slender spire in the
 * middle with ledges jutting out at every few storeys for squires learning to fly; a pier from the gate out over the
 * lake, its posts hung with lanterns and barrels sunk on the lakebed beside it for the fetching drills; and east of the
 * pier, in the water, a field of tall poles each topped with a pouch of coloured powder. Every column follows from its place in the plan, so each chunk builds its own part.
 */
public class SkybreakerCompoundFeature extends Feature<SkybreakerCompoundFeature.Config> {
    public record Config(int x, int z, int baseY, BlockState wall, BlockState pillar, BlockState roof, BlockState yard,
                         BlockState deck, BlockState post, BlockState bars, BlockState lantern, BlockState sunk,
                         BlockState ledge, java.util.List<BlockState> pouches) implements FeatureConfiguration {
        public static final Codec<Config> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.INT.fieldOf("x").forGetter(Config::x),
                Codec.INT.fieldOf("z").forGetter(Config::z),
                Codec.INT.optionalFieldOf("base_y", Integer.MIN_VALUE).forGetter(Config::baseY),
                BlockState.CODEC.fieldOf("wall").forGetter(Config::wall),
                BlockState.CODEC.fieldOf("pillar").forGetter(Config::pillar),
                BlockState.CODEC.fieldOf("roof").forGetter(Config::roof),
                BlockState.CODEC.fieldOf("yard").forGetter(Config::yard),
                BlockState.CODEC.fieldOf("deck").forGetter(Config::deck),
                BlockState.CODEC.fieldOf("post").forGetter(Config::post),
                BlockState.CODEC.fieldOf("bars").forGetter(Config::bars),
                BlockState.CODEC.fieldOf("lantern").forGetter(Config::lantern),
                BlockState.CODEC.fieldOf("sunk").forGetter(Config::sunk),
                BlockState.CODEC.fieldOf("ledge").forGetter(Config::ledge),
                BlockState.CODEC.listOf().fieldOf("pouches").forGetter(Config::pouches)).apply(i, Config::new));
    }

    /** The wall's half size and height; the spire's radius, height and middle (z); the pier's furthest reach. */
    static final int HALF = 22, WALL = 7, SPIRE_R = 3, SPIRE_H = 42, SPIRE_Z = -6, PIER = 90;
    /** The powder poles: east of the pier from POLES_X0 to POLES_X1, every POLE_GAP blocks. */
    static final int POLES_X0 = 8, POLES_X1 = 32, POLE_GAP = 6;

    public SkybreakerCompoundFeature() {
        super(Config.CODEC);
    }

    private static int base(Config c) {
        return c.baseY() != Integer.MIN_VALUE ? c.baseY() : Math.max(64, Mth.floor(RosharMap.get().surfaceAt(c.x(), c.z())));
    }

    @Override
    public boolean place(FeaturePlaceContext<Config> ctx) {
        WorldGenLevel level = ctx.level();
        Config c = ctx.config();
        int x0 = (ctx.origin().getX() >> 4) << 4, z0 = (ctx.origin().getZ() >> 4) << 4;
        if (x0 + 16 < c.x() - HALF - 2 || x0 > c.x() + Math.max(HALF + 2, POLES_X1) || z0 + 16 < c.z() - HALF - 2 || z0 > c.z() + PIER) {
            return false;
        }
        int base = base(c), sea = c.baseY() != Integer.MIN_VALUE ? c.baseY() - 2 : level.getSeaLevel();
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
        for (int x = x0; x < x0 + 16; x++) {
            for (int z = z0; z < z0 + 16; z++) {
                int dx = x - c.x(), dz = z - c.z();
                if (Math.abs(dx) <= HALF + 1 && Math.abs(dz) <= HALF + 1) {
                    inside(level, c, x, z, dx, dz, base, m);
                } else if (dz > HALF + 1 && dz <= PIER && Math.abs(dx) <= 5) {
                    pier(level, c, x, z, dx, dz, base, sea, m);
                } else if (dz > HALF + 1 && dz <= PIER && dx >= POLES_X0 && dx <= POLES_X1
                        && Math.floorMod(dx - POLES_X0, POLE_GAP) == 0 && Math.floorMod(dz, POLE_GAP) == 3) {
                    pole(level, c, x, z, dx, dz, m);
                }
            }
        }
        return true;
    }

    private static void inside(WorldGenLevel level, Config c, int x, int z, int dx, int dz, int base, BlockPos.MutableBlockPos m) {
        int ground = FeatureSurface.height(level, x, z);
        for (int y = Math.min(ground, base) - 1; y < base; y++) {
            level.setBlock(m.set(x, y, z), y == base - 1 ? c.yard() : c.wall(), 2);
        }
        for (int y = base; y < Math.max(ground, base + SPIRE_H) + 3; y++) {
            level.setBlock(m.set(x, y, z), Blocks.AIR.defaultBlockState(), 2);
        }
        int ax = Math.abs(dx), az = Math.abs(dz);
        if (ax == HALF + 1 || az == HALF + 1) {
            return;                                                               // a clear strip round the outside
        }
        if (ax == HALF || az == HALF) {                                           // the wall, the lake gate south
            boolean gate = dz == HALF && ax <= 2;
            boolean corner = ax == HALF && az == HALF;
            for (int y = base; y < base + WALL + (corner ? 3 : 0); y++) {
                if (gate && y < base + 4) {
                    continue;
                }
                level.setBlock(m.set(x, y, z), corner || ax == HALF && Math.floorMod(dz, 8) == 0
                        || az == HALF && Math.floorMod(dx, 8) == 0 ? c.pillar() : c.wall(), 2);
            }
            if (!corner && Math.floorMod(ax + az, 2) == 0) {
                level.setBlock(m.set(x, base + WALL, z), c.wall(), 2);              // merlons
            }
            return;
        }
        if (dx >= -HALF + 2 && dx <= -HALF + 8 && dz >= -HALF + 2 && dz <= -HALF + 34) {
            house(level, c, x, z, dx - (-HALF + 2), 6, dz - (-HALF + 2), 32, base, false, m);              // barracks
            return;
        }
        if (dx >= HALF - 8 && dx <= HALF - 2 && dz >= -HALF + 2 && dz <= -HALF + 12) {
            house(level, c, x, z, dx - (HALF - 8), 6, dz - (-HALF + 2), 10, base, true, m);                // cells
            return;
        }
        double sd = Math.hypot(dx, dz - SPIRE_Z);
        if (sd <= SPIRE_R + 0.5) {                                                // the spire
            boolean ring = sd > SPIRE_R - 0.7;
            for (int y = base; y < base + SPIRE_H; y++) {
                int h = y - base;
                boolean door = dz > SPIRE_Z && ax <= 0 && h < 3;
                boolean slit = ring && h % 6 == 3 && (ax == 0 || dz == SPIRE_Z);
                if (ring && !door && !slit) {
                    level.setBlock(m.set(x, y, z), h >= SPIRE_H - 2 ? c.pillar() : c.wall(), 2);
                } else if (!ring && h % 6 == 5) {
                    level.setBlock(m.set(x, y, z), c.roof(), 2);                     // a floor every storey
                }
            }
            level.setBlock(m.set(x, base + SPIRE_H, z), c.roof(), 2);
            if (ring && Math.floorMod(dx + dz, 2) == 0) {
                level.setBlock(m.set(x, base + SPIRE_H + 1, z), c.wall(), 2);
            }
            return;
        }
        // ledges jutting from the spire on a turning side every six blocks, for flying drills
        for (int k = 1; k * 6 < SPIRE_H - 2; k++) {
            double a = k * 2.3;
            double ux = Math.cos(a), uz = Math.sin(a);
            double along = dx * ux + (dz - SPIRE_Z) * uz, across = Math.abs(-dx * uz + (dz - SPIRE_Z) * ux);
            if (along > SPIRE_R && along <= SPIRE_R + 3 && across <= 1) {
                level.setBlock(m.set(x, base + k * 6, z), c.ledge(), 2);
            }
        }
    }

    /** A long flat-roofed hall: walls, slit windows (barred for the cells), a door on the yard side, a lantern in it. */
    private static void house(WorldGenLevel level, Config c, int x, int z, int lx, int w, int lz, int len, int base,
                              boolean cells, BlockPos.MutableBlockPos m) {
        int height = 5;
        boolean edge = lx == 0 || lx == w || lz == 0 || lz == len;
        for (int y = base; y < base + height; y++) {
            int h = y - base;
            if (edge) {
                boolean yardSide = cells ? lx == 0 : lx == w;
                boolean door = yardSide && lz == len / 2 && h < 2;
                boolean window = h == 2 && Math.floorMod(lz, 3) == 1 && !(lx == 0 && lz == 0);
                if (door) {
                    continue;
                }
                level.setBlock(m.set(x, y, z), window ? (cells ? c.bars() : Blocks.AIR.defaultBlockState()) : c.wall(), 2);
            } else if (cells && Math.floorMod(lz, 3) == 0 && lx >= 3) {
                level.setBlock(m.set(x, y, z), h < height - 1 ? c.bars() : c.wall(), 2);    // the cells' bars
            } else if (h == height - 1 && lz == len / 2 && lx == w / 2) {
                level.setBlock(m.set(x, y, z), c.lantern().hasProperty(net.minecraft.world.level.block.state.properties.BlockStateProperties.HANGING)
                        ? c.lantern().setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.HANGING, true) : c.lantern(), 2);
            }
        }
        level.setBlock(m.set(x, base + height, z), c.roof(), 2);
    }

    /** A powder pole standing in the water, 5 to 10 high, a pouch of coloured powder on top. */
    private static void pole(WorldGenLevel level, Config c, int x, int z, int dx, int dz, BlockPos.MutableBlockPos m) {
        int ground = FeatureSurface.height(level, x, z);
        if (level.getBlockState(m.set(x, ground - 1, z)).getFluidState().isEmpty() || c.pouches().isEmpty()) {
            return;
        }
        int bed = ground - 1;
        while (bed > level.getMinBuildHeight() && !level.getBlockState(m.set(x, bed, z)).getFluidState().isEmpty()) {
            bed--;
        }
        int h = 5 + Math.floorMod(dx * 31 + dz * 17, 6);
        for (int y = bed + 1; y < ground + h; y++) {
            level.setBlock(m.set(x, y, z), c.post(), 2);
        }
        level.setBlock(m.set(x, ground + h, z), c.pouches().get(Math.floorMod(dx * 7 + dz * 3, c.pouches().size())), 2);
    }

    /** The pier from the gate out over the lake: a path on land, a deck on posts over water, lanterns, sunk barrels. */
    private static void pier(WorldGenLevel level, Config c, int x, int z, int dx, int dz, int base, int sea, BlockPos.MutableBlockPos m) {
        int ground = FeatureSurface.height(level, x, z);
        boolean water = !level.getBlockState(m.set(x, ground - 1, z)).getFluidState().isEmpty();
        int ax = Math.abs(dx);
        if (!water) {
            if (ax <= 1) {
                level.setBlock(m.set(x, ground - 1, z), c.yard(), 2);
                level.setBlock(m.set(x, ground, z), Blocks.AIR.defaultBlockState(), 2);
            }
            return;
        }
        int deckY = ground;                                                       // one above the water
        if (ax <= 1) {
            level.setBlock(m.set(x, deckY, z), c.deck(), 2);
            for (int y = deckY + 1; y < deckY + 4; y++) {
                level.setBlock(m.set(x, y, z), Blocks.AIR.defaultBlockState(), 2);
            }
        } else if (ax == 2 && Math.floorMod(dz, 6) == 0) {
            int bed = ground - 1;
            while (bed > level.getMinBuildHeight() && !level.getBlockState(m.set(x, bed, z)).getFluidState().isEmpty()) {
                bed--;
            }
            for (int y = bed + 1; y <= deckY + 1; y++) {
                level.setBlock(m.set(x, y, z), c.post(), 2);
            }
            level.setBlock(m.set(x, deckY + 2, z), c.lantern(), 2);
        } else if (ax == 4 && Math.floorMod(dz * 7 + dx, 11) == 0) {
            int bed = ground - 1;
            while (bed > level.getMinBuildHeight() && !level.getBlockState(m.set(x, bed, z)).getFluidState().isEmpty()) {
                bed--;
            }
            level.setBlock(m.set(x, bed + 1, z), c.sunk(), 2);                     // a barrel on the bed to fetch
        }
    }
}
