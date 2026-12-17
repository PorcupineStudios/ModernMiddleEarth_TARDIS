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
 * The ten Monasteries of Truth ({@code stormlight_archive:shin_monastery}; docs/plans/roshar-regions/shinovar.md).
 * Canon (Wind and Truth; Coppermind's monastery pages, paraphrased): ten Shin monasteries, one for each Herald, seats of
 * government where the Honorbearers keep the Honorblades; tall stone buildings made to stand against attack, each with a
 * great hall whose stone floor carries a mural of its Herald; most have a town round them. The Windrunners' is in the
 * north on the mountains' leeward slopes; the Dustbringers' is in the east by the Misted Mountains, on a hill beside a
 * pond that freezes over, a big stone block with slit windows lit by gemstones set in its walls; the Skybreakers' is at
 * the mountains' foot in the east, its roof broken and its chimney fallen; the Lightweavers' is cut down into a ravine,
 * lit from above, with no town (canon: in the west, by the western mountains); the Elsecallers' stands in the middle of
 * the city of Mokdown (our south is inferred).
 *
 * <p>Ours: a tall block of stone with a corner tower and battlements, slit windows, gem lamps in the walls, a dais for
 * the Honorblade at the north end and the Herald's figure in a ring on the floor, in that order's colours. The stone is
 * the holy place's; the way up to the door and the town round it are earth and timber, since the Shin will not walk on
 * stone. Kinds: {@code hall} (with a town), {@code pond}, {@code broken}, {@code ravine}, {@code city} (a bigger town),
 * {@code rock} (canon: the Bondsmiths' is a natural rock formation in the northern highlands: ours is the hall walled in
 * rough rock with no tower) and {@code watch} (canon: the Willshapers' in the south is a fortress and watchtower against
 * raiders from the coast: ours has a tower twice as tall).
 * Each column follows from the site's plan, so a chunk builds only its own part.
 */
public class ShinMonasteryFeature extends Feature<ShinMonasteryFeature.Config> {
    public record Site(String order, String kind, int x, int z, List<BlockState> mural) {
        public static final Codec<Site> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.STRING.fieldOf("order").forGetter(Site::order),
                Codec.STRING.fieldOf("kind").forGetter(Site::kind),
                Codec.INT.fieldOf("x").forGetter(Site::x),
                Codec.INT.fieldOf("z").forGetter(Site::z),
                BlockState.CODEC.listOf().fieldOf("mural").forGetter(Site::mural)).apply(i, Site::new));
    }

    public record Config(List<Site> sites, int baseY, BlockState wall, BlockState floor, BlockState trim,
                         BlockState roof, BlockState glass, BlockState lamp, BlockState path, BlockState rubble,
                         BlockState water, BlockState rock, ShinFarmsteadFeature.Config house) implements FeatureConfiguration {
        public static final Codec<Config> CODEC = RecordCodecBuilder.create(i -> i.group(
                Site.CODEC.listOf().fieldOf("sites").forGetter(Config::sites),
                Codec.INT.optionalFieldOf("base_y", Integer.MIN_VALUE).forGetter(Config::baseY),
                BlockState.CODEC.fieldOf("wall").forGetter(Config::wall),
                BlockState.CODEC.fieldOf("floor").forGetter(Config::floor),
                BlockState.CODEC.fieldOf("trim").forGetter(Config::trim),
                BlockState.CODEC.fieldOf("roof").forGetter(Config::roof),
                BlockState.CODEC.fieldOf("glass").forGetter(Config::glass),
                BlockState.CODEC.fieldOf("lamp").forGetter(Config::lamp),
                BlockState.CODEC.fieldOf("path").forGetter(Config::path),
                BlockState.CODEC.fieldOf("rubble").forGetter(Config::rubble),
                BlockState.CODEC.fieldOf("water").forGetter(Config::water),
                BlockState.CODEC.fieldOf("rock").forGetter(Config::rock),
                ShinFarmsteadFeature.Config.CODEC.fieldOf("house").forGetter(Config::house)).apply(i, Config::new));
    }

    /** The hall's half sizes and height; the tower's corner box and its height over the roof; the town's reach. */
    static final int HX = 9, HZ = 7, H = 13, TOWER = 8, REACH = 44;
    /** Town houses, by kind: offsets of each house's middle from the hall's. */
    private static final int[][] TOWN = {{-15, 15}, {15, 15}, {-14, 25}, {14, 25}};
    private static final int[][] POND_TOWN = {{15, 15}, {14, 25}, {-6, 26}};
    private static final int[][] CITY_TOWN = {{-15, 15}, {15, 15}, {-14, 25}, {14, 25}, {-22, -2}, {22, -2},
            {-24, 9}, {24, 9}, {-6, 35}, {6, 35}, {-20, 35}, {20, 35}};
    private static final int POND_X = -20, POND_Z = -2;

    public ShinMonasteryFeature() {
        super(Config.CODEC);
    }

    static int[][] town(Site s) {
        return switch (s.kind()) {
            case "ravine" -> new int[0][];
            case "pond" -> POND_TOWN;
            case "city" -> CITY_TOWN;
            default -> TOWN;
        };
    }

    /** The floor level of a site's hall (the ground it stands on; a ravine hall stands sunk below it). */
    private static int base(Config c, Site s) {
        int ground = c.baseY() != Integer.MIN_VALUE ? c.baseY() : Math.max(64, Mth.floor(RosharMap.get().surfaceAt(s.x(), s.z())));
        return s.kind().equals("ravine") ? ground - H + 1 : ground;
    }

    @Override
    public boolean place(FeaturePlaceContext<Config> ctx) {
        WorldGenLevel level = ctx.level();
        Config c = ctx.config();
        int x0 = (ctx.origin().getX() >> 4) << 4, z0 = (ctx.origin().getZ() >> 4) << 4;
        boolean any = false;
        for (Site s : c.sites()) {
            if (Math.abs(x0 + 8 - s.x()) > REACH + 8 || Math.abs(z0 + 8 - s.z()) > REACH + 8) {
                continue;
            }
            any = true;
            int y0 = base(c, s);
            for (int x = x0; x < x0 + 16; x++) {
                for (int z = z0; z < z0 + 16; z++) {
                    column(level, c, s, x, z, x - s.x(), z - s.z(), y0);
                }
            }
            for (int[] h : town(s)) {        // each house from the chunk its middle is in
                int hx = s.x() + h[0], hz = s.z() + h[1];
                if (hx >> 4 == x0 >> 4 && hz >> 4 == z0 >> 4) {
                    BlockPos at = ShinFarmsteadFeature.top(level, hx, hz);
                    if (!level.getBlockState(at.below()).getFluidState().isEmpty()) {
                        continue;
                    }
                    ShinFarmsteadFeature.farmhouse(level, at, c.house());
                }
            }
        }
        return any;
    }

    private static void column(WorldGenLevel level, Config c, Site s, int x, int z, int dx, int dz, int y0) {
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
        int ground = FeatureSurface.height(level, x, z);
        boolean ravine = s.kind().equals("ravine");
        if (ravine && Math.abs(dx) <= HX + 2 && Math.abs(dz) <= HZ + 2) {
            for (int y = y0; y < Math.max(ground, y0 + H) + 3; y++) {         // the cut the hall stands in
                level.setBlock(m.set(x, y, z), Blocks.AIR.defaultBlockState(), 2);
            }
            level.setBlock(m.set(x, y0 - 1, z), c.path(), 2);
            if (Math.abs(dx) <= HX && Math.abs(dz) <= HZ) {
                hall(level, c, s, x, z, dx, dz, y0, m);
            }
            return;
        }
        if (ravine && Math.abs(dx) <= 1 && dz > HZ + 2 && dz <= HZ + 2 + H) {
            int floor = Math.min(ground, y0 + dz - HZ - 2);                    // the earth ramp down into the cut
            for (int y = floor; y < ground + 3; y++) {
                level.setBlock(m.set(x, y, z), Blocks.AIR.defaultBlockState(), 2);
            }
            level.setBlock(m.set(x, floor - 1, z), c.path(), 2);
            return;
        }
        if (ravine) {
            return;
        }
        if (Math.abs(dx) <= HX + 1 && Math.abs(dz) <= HZ + 1) {               // the levelled yard and the hall on it
            for (int y = Math.min(ground, y0) - 1; y < y0; y++) {
                level.setBlock(m.set(x, y, z), y == y0 - 1 ? c.path() : c.house().footing(), 2);
            }
            for (int y = y0; y < y0 + H + 2 * TOWER + 4; y++) {
                level.setBlock(m.set(x, y, z), Blocks.AIR.defaultBlockState(), 2);
            }
            if (Math.abs(dx) <= HX && Math.abs(dz) <= HZ) {
                hall(level, c, s, x, z, dx, dz, y0, m);
            } else if (s.kind().equals("rock") && !(dz > 0 && Math.abs(dx) <= 1)) {
                int h = H - 4 + (int) (hash(dx, dz, 13) * 7);                   // the rough rock the hall sits in
                for (int y = y0; y < y0 + h; y++) {
                    level.setBlock(m.set(x, y, z), c.rock(), 2);
                }
            }
            return;
        }
        if (s.kind().equals("pond")) {
            double e = sq((dx - POND_X) / 6.5) + sq((dz - POND_Z) / 5.0);
            if (e < 1) {                                                          // the pond beside the hall
                int depth = e < 0.45 ? 3 : e < 0.8 ? 2 : 1;
                for (int y = ground - depth; y < ground + 2; y++) {
                    level.setBlock(m.set(x, y, z), y < y0 ? c.water() : Blocks.AIR.defaultBlockState(), 2);
                }
                return;
            }
        }
        if (path(s, dx, dz)) {
            BlockPos g = m.set(x, ground - 1, z);
            BlockState below = level.getBlockState(g);
            if (below.is(Blocks.GRASS_BLOCK) || below.is(Blocks.DIRT) || below.is(Blocks.COARSE_DIRT)) {
                level.setBlock(g, c.path(), 2);
                level.setBlock(m.set(x, ground, z), Blocks.AIR.defaultBlockState(), 2);
            }
        }
    }

    /** The earth ways: from the door south through the town, and lanes along the house rows. */
    static boolean path(Site s, int dx, int dz) {
        int[][] t = town(s);
        if (t.length == 0) {
            return false;
        }
        int far = s.kind().equals("city") ? 39 : 30;
        if (Math.abs(dx) <= 1 && dz > HZ && dz <= far) {
            return true;
        }
        int reach = s.kind().equals("city") ? 28 : 19;
        if (Math.abs(dx) <= reach && (dz == 19 || dz == 29 || (s.kind().equals("city") && (dz == 39 || dz == 4)))) {
            return !(s.kind().equals("city") && dz == 4 && Math.abs(dx) <= HX + 1);
        }
        return false;
    }

    private static void hall(WorldGenLevel level, Config c, Site s, int x, int z, int dx, int dz, int y0,
                             BlockPos.MutableBlockPos m) {
        boolean broken = s.kind().equals("broken");
        BlockState wall = s.kind().equals("rock") ? c.rock() : c.wall();
        int tower = s.kind().equals("watch") ? TOWER * 2 : TOWER;
        boolean edgeX = Math.abs(dx) == HX, edgeZ = Math.abs(dz) == HZ;
        int top = y0 + H - 1;                                                     // the roof's level
        level.setBlock(m.set(x, y0 - 1, z), mural(c, s, dx, dz), 2);
        if (edgeX || edgeZ) {
            int along = edgeZ ? dx : dz;
            boolean corner = edgeX && edgeZ;
            for (int y = y0; y <= top; y++) {
                int h = y - y0;
                boolean door = edgeZ && dz > 0 && Math.abs(dx) <= 1 && h < 4;
                boolean slit = !corner && Math.floorMod(along, 3) == 0 && along != 0 && (h >= 3 && h <= 5 || h >= 8 && h <= 9);
                if (door || slit) {
                    continue;
                }
                boolean lamp = !corner && Math.floorMod(along + 2, 4) == 0 && (h == 2 || h == 7);
                level.setBlock(m.set(x, y, z), lamp ? c.lamp() : (h == 6 || h == H - 1) && wall == c.wall() ? c.trim() : wall, 2);
            }
            if (Math.floorMod(along, 2) == 0 || corner) {                          // battlements
                level.setBlock(m.set(x, top + 1, z), wall, 2);
            }
        } else {
            if (dz <= -HZ + 2) {                                                  // the dais of the Honorblade
                level.setBlock(m.set(x, y0, z), c.floor(), 2);
                if (dz == -HZ + 2 && Math.abs(dx) == 3) {
                    level.setBlock(m.set(x, y0 + 1, z), c.lamp(), 2);
                }
            }
            if (Math.abs(dx) == HX - 2 && Math.floorMod(dz, 4) == 0 && dz > -HZ + 2) {   // pillars down the hall
                for (int y = y0; y < top; y++) {
                    level.setBlock(m.set(x, y, z), wall, 2);
                }
            }
            boolean hole = broken && sq((dx - 2) / 4.5) + sq((dz + 1) / 3.5) < 1 + 0.4 * (hash(dx, dz, 7) - 0.5);
            boolean sky = s.kind().equals("ravine") && Math.abs(dx) <= 3 && Math.abs(dz) <= 2;
            if (hole) {
                if (hash(dx, dz, 9) < 0.35) {
                    level.setBlock(m.set(x, y0, z), c.rubble(), 2);              // the fallen roof on the floor
                }
            } else {
                level.setBlock(m.set(x, top, z), sky ? c.glass() : c.roof(), 2);
            }
        }
        if (dx >= HX - 4 && dz <= -HZ + 4 && !s.kind().equals("rock")) {
            boolean ring = dx == HX - 4 || dx == HX || dz == -HZ || dz == -HZ + 4;
            for (int y = top + 1; y <= top + tower; y++) {
                int h = y - top;
                boolean slit = (dx == HX - 2 || dz == -HZ + 2) && (h == 4 || h == 5);
                if (ring && !slit) {
                    level.setBlock(m.set(x, y, z), h == tower ? c.trim() : c.wall(), 2);
                } else if (!ring && h == tower) {
                    level.setBlock(m.set(x, y, z), c.roof(), 2);
                }
            }
            if (ring && (Math.floorMod(dx + dz, 2) == 0)) {
                level.setBlock(m.set(x, top + tower + 1, z), c.wall(), 2);
            }
        }
        if (dx == -HX + 2 && dz == -HZ + 2) {                                    // the chimney
            int h = broken ? 1 : 4;
            for (int y = top + 1; y <= top + h; y++) {
                level.setBlock(m.set(x, y, z), c.wall(), 2);
            }
        }
        if (broken && !edgeX && !edgeZ && Math.abs(dx + HX - 4) <= 2 && Math.abs(dz + HZ - 4) <= 2
                && hash(dx, dz, 11) < 0.55 && !(dx == -HX + 2 && dz == -HZ + 2)) {
            level.setBlock(m.set(x, top + 1, z), c.rubble(), 2);                 // the chimney fallen on the roof
        }
    }

    /** The great hall's floor: the Herald with arms raised, in a ring, in the order's colours (figure, ring, field). */
    static BlockState mural(Config c, Site s, int dx, int dz) {
        List<BlockState> col = s.mural();
        if (col.isEmpty() || dz <= -HZ + 2) {
            return c.floor();
        }
        int fz = dz - 1;                                                          // the figure's rows, head first
        int ax = Math.abs(dx);
        boolean figure = switch (fz) {
            case -4 -> ax == 0 || ax == 3;
            case -3 -> ax == 0 || ax == 2;
            case -2 -> ax <= 1;
            case -1, 0 -> ax == 0;
            case 1 -> ax == 1;
            case 2 -> ax == 2;
            default -> false;
        };
        double e = sq(dx / 6.5) + sq((dz - 0.5) / 4.6);
        if (figure && e < 1) {
            return col.get(0);
        }
        if (e >= 0.74 && e < 1.05 && col.size() > 1) {
            return col.get(1);
        }
        if (e < 0.74 && col.size() > 2) {
            return col.get(2);
        }
        return c.floor();
    }

    private static double sq(double v) {
        return v * v;
    }

    private static double hash(int a, int b, int salt) {
        long h = a * 3129871L ^ b * 116129781L ^ salt * 0x9E3779B97F4A7C15L;
        h = h * h * 42317861L + h * 11L;
        return ((h >>> 16) & 0xffff) / 65536.0;
    }
}
