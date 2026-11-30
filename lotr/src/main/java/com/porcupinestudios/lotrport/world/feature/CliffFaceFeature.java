package com.porcupinestudios.lotrport.world.feature;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.porcupinestudios.lotrport.world.map.MiddleEarthMap;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.VineBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.FeatureConfiguration;
import net.minecraft.world.level.material.Fluids;

/**
 * Feature {@code lotr_port:cliff_face}, once per chunk before structures and plants: dresses the faces of the steep
 * places the map makes on purpose ({@link MiddleEarthMap#steepAt}: sea cliffs, Rivendell's walls, the river gorges,
 * canyon rivers; natural slopes are left alone). After the reference Nora gave (2026-11-30, the cliffs under Dol Amroth:
 * weathered rock in bands, green ledges, rocks in the surf; Rivendell's walls with falls):
 * <ul>
 * <li>the exposed face under a cliff top (stone, soil, sand, gravel with air or water beside it) becomes rock in
 * horizontal bands of {@code band} blocks, picked by weight from the biome's palette ({@code palettes},
 * {@code biomes}, else {@code fallback}), with {@code speckle} of the blocks picked at random for a weathered look;</li>
 * <li>a step in the face (rock with air over it) becomes a green ledge ({@code ledges}: grass or moss, with a plant);</li>
 * <li>vines hang from the top few blocks ({@code vines}, in palettes that allow them);</li>
 * <li>waterfalls: as many per chunk as the steep place's own rate, a source set into the face near its top where
 * rock holds it on three sides, so it pours down the face;</li>
 * <li>at sea cliffs, rocks break the surf ({@code surf} per chunk) in the shallows near the foot.</li>
 * </ul>
 * Writes stay inside the chunk. Numbers and blocks: the configured feature JSON.
 */
public final class CliffFaceFeature extends Feature<CliffFaceFeature.Config> {
    /** A block and its weight in a palette. */
    public record Weighted(BlockState block, int weight) {
        public static final Codec<Weighted> CODEC = RecordCodecBuilder.create(i -> i.group(
                BlockState.CODEC.fieldOf("block").forGetter(Weighted::block),
                Codec.INT.fieldOf("weight").forGetter(Weighted::weight)).apply(i, Weighted::new));
    }

    /** A palette: its rock, whether vines grow on it. */
    public record Palette(List<Weighted> rock, boolean vines) {
        public static final Codec<Palette> CODEC = RecordCodecBuilder.create(i -> i.group(
                Weighted.CODEC.listOf().fieldOf("rock").forGetter(Palette::rock),
                Codec.BOOL.optionalFieldOf("vines", true).forGetter(Palette::vines)).apply(i, Palette::new));

        BlockState pick(double r) {
            int total = 0;
            for (Weighted w : rock) {
                total += w.weight();
            }
            double x = r * total;
            for (Weighted w : rock) {
                x -= w.weight();
                if (x < 0) {
                    return w.block();
                }
            }
            return rock.get(rock.size() - 1).block();
        }
    }

    public record Config(Map<String, Palette> palettes, Map<ResourceLocation, String> biomes, String fallback,
            int band, float speckle, float ledges, float vines, int surf, int minDrop)
            implements FeatureConfiguration {
        public static final Codec<Config> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.unboundedMap(Codec.STRING, Palette.CODEC).fieldOf("palettes").forGetter(Config::palettes),
                Codec.unboundedMap(ResourceLocation.CODEC, Codec.STRING).fieldOf("biomes").forGetter(Config::biomes),
                Codec.STRING.fieldOf("fallback").forGetter(Config::fallback),
                Codec.INT.optionalFieldOf("band", 3).forGetter(Config::band),
                Codec.FLOAT.optionalFieldOf("speckle", 0.2f).forGetter(Config::speckle),
                Codec.FLOAT.optionalFieldOf("ledges", 0.6f).forGetter(Config::ledges),
                Codec.FLOAT.optionalFieldOf("vines", 0.1f).forGetter(Config::vines),
                Codec.INT.optionalFieldOf("surf", 3).forGetter(Config::surf),
                Codec.INT.optionalFieldOf("min_drop", 5).forGetter(Config::minDrop)).apply(i, Config::new));
    }

    public CliffFaceFeature() {
        super(Config.CODEC);
    }

    /** A dressed column of a face: where it stands, its top and the steep place it belongs to. */
    private record Face(int x, int z, int top, int foot, MiddleEarthMap.Steep steep, Palette palette) {}

    @Override
    public boolean place(FeaturePlaceContext<Config> context) {
        WorldGenLevel level = context.level();
        if (!(context.chunkGenerator().getBiomeSource()
                instanceof com.porcupinestudios.lotrport.world.map.MapBiomeSource)) {
            return false;
        }
        Config config = context.config();
        RandomSource random = context.random();
        BlockPos origin = context.origin();
        int x0 = origin.getX() & ~15;
        int z0 = origin.getZ() & ~15;
        MiddleEarthMap map = MiddleEarthMap.get();
        int sea = level.getSeaLevel();
        int[] tops = new int[18 * 18];
        for (int dx = -1; dx <= 16; dx++) {
            for (int dz = -1; dz <= 16; dz++) {
                tops[(dx + 1) * 18 + dz + 1] = level.getHeight(Heightmap.Types.OCEAN_FLOOR, x0 + dx, z0 + dz) - 1;
            }
        }
        List<Face> faces = new ArrayList<>();
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int dx = 0; dx < 16; dx++) {
            for (int dz = 0; dz < 16; dz++) {
                int top = tops[(dx + 1) * 18 + dz + 1];
                int low = top;
                for (Direction d : Direction.Plane.HORIZONTAL) {
                    low = Math.min(low, tops[(dx + 1 + d.getStepX()) * 18 + dz + 1 + d.getStepZ()]);
                }
                if (top - low < config.minDrop() || top <= sea - 2) {
                    continue;
                }
                int x = x0 + dx;
                int z = z0 + dz;
                MiddleEarthMap.Steep steep = map.steepAt(x, z);
                if (steep == null) {
                    continue;
                }
                Palette palette = palette(level, config, p.set(x, top, z));
                int foot = Math.max(low - 1, sea - 6);
                dress(level, config, palette, random, x, z, top, foot, p);
                faces.add(new Face(x, z, top, foot, steep, palette));
            }
        }
        if (faces.isEmpty()) {
            return false;
        }
        ledgesAndVines(level, config, random, faces, x0, z0, p);
        falls(level, random, faces, x0, z0, p);
        if (faces.stream().anyMatch(f -> f.steep().kind().equals("sea_cliff"))) {
            surf(level, config, random, faces, x0, z0, sea, p);
        }
        return true;
    }

    private static Palette palette(WorldGenLevel level, Config config, BlockPos pos) {
        String name = level.getBiome(pos).unwrapKey().map(k -> config.biomes().get(k.location())).orElse(null);
        Palette palette = config.palettes().get(name == null ? config.fallback() : name);
        return palette != null ? palette : config.palettes().get(config.fallback());
    }

    /** Whether a block is natural ground a face may be made of (not a building, ore, tree or plant). */
    private static boolean natural(BlockState s) {
        return s.is(BlockTags.BASE_STONE_OVERWORLD) || s.is(BlockTags.DIRT) || s.is(Blocks.GRASS_BLOCK)
                || s.is(BlockTags.SAND) || s.is(Blocks.GRAVEL) || s.is(Blocks.SANDSTONE) || s.is(Blocks.CLAY)
                || s.is(Blocks.SNOW_BLOCK) || s.is(Blocks.PACKED_ICE);
    }

    /** Whether a block lets a face show: air or water beside it. */
    private static boolean open(BlockState s) {
        return s.isAir() || s.getFluidState().is(Fluids.WATER) || s.canBeReplaced();
    }

    /** The face of one column: its exposed blocks under the top become banded rock. */
    private static void dress(WorldGenLevel level, Config config, Palette palette, RandomSource random, int x, int z,
            int top, int foot, BlockPos.MutableBlockPos p) {
        // the bands lean and wander a little so they don't read as a ruler
        double tilt = Math.sin(x * 0.045 + z * 0.031) * 1.6 + Math.sin(x * 0.013 - z * 0.017) * 2.4;
        for (int y = top - 1; y >= foot; y--) {
            BlockState s = level.getBlockState(p.set(x, y, z));
            if (!natural(s)) {
                continue;
            }
            boolean exposed = false;
            for (Direction d : Direction.Plane.HORIZONTAL) {
                if (open(level.getBlockState(p.set(x + d.getStepX(), y, z + d.getStepZ())))) {
                    exposed = true;
                    break;
                }
            }
            if (!exposed) {
                continue;
            }
            int band = Math.floorDiv((int) Math.floor(y + tilt), Math.max(1, config.band()));
            double r = random.nextFloat() < config.speckle() ? random.nextDouble() : bandUnit(band);
            level.setBlock(p.set(x, y, z), palette.pick(r), 2);
        }
    }

    private static double bandUnit(int band) {
        long h = band * 0x9E3779B97F4A7C15L;
        h ^= h >>> 31;
        h *= 0xBF58476D1CE4E5B9L;
        h ^= h >>> 29;
        return (h >>> 11) * 0x1.0p-53;
    }

    /** Green ledges where the face steps back, and vines down from the top. */
    private static void ledgesAndVines(WorldGenLevel level, Config config, RandomSource random, List<Face> faces,
            int x0, int z0, BlockPos.MutableBlockPos p) {
        for (Face f : faces) {
            for (int y = f.top() - 2; y > f.foot(); y--) {
                BlockState s = level.getBlockState(p.set(f.x(), y, f.z()));
                if (s.isAir() || !s.isSolidRender(level, p) || !level.getBlockState(p.set(f.x(), y + 1, f.z())).isAir()
                        || random.nextFloat() >= config.ledges()) {
                    continue;
                }
                boolean moss = random.nextFloat() < 0.4f;
                level.setBlock(p.set(f.x(), y, f.z()), moss ? Blocks.MOSS_BLOCK.defaultBlockState()
                        : Blocks.GRASS_BLOCK.defaultBlockState(), 2);
                if (random.nextFloat() < 0.6f) {
                    BlockState plant = random.nextFloat() < 0.6f ? Blocks.SHORT_GRASS.defaultBlockState()
                            : Blocks.FERN.defaultBlockState();
                    level.setBlock(p.set(f.x(), y + 1, f.z()), plant, 2);
                }
            }
            if (!f.palette().vines() || random.nextFloat() >= config.vines() * 4) {
                continue;
            }
            for (Direction d : Direction.Plane.HORIZONTAL) {
                int ax = f.x() + d.getStepX();
                int az = f.z() + d.getStepZ();
                if (ax < x0 || ax > x0 + 15 || az < z0 || az > z0 + 15 || random.nextFloat() >= config.vines() * 2) {
                    continue;
                }
                int length = 2 + random.nextInt(5);
                for (int y = f.top() - 1 - random.nextInt(2), n = 0; n < length && y > f.foot(); y--, n++) {
                    if (!level.getBlockState(p.set(ax, y, az)).isAir()
                            || !level.getBlockState(p.set(f.x(), y, f.z())).isSolidRender(level, p)) {
                        break;
                    }
                    BlockState vine = Blocks.VINE.defaultBlockState()
                            .setValue(VineBlock.getPropertyForFace(d.getOpposite()), true);
                    level.setBlock(p.set(ax, y, az), vine, 2);
                }
            }
        }
    }

    /** Waterfalls: a source set into the face near the top, rock round it on three sides, so it pours down. */
    private static void falls(WorldGenLevel level, RandomSource random, List<Face> faces, int x0, int z0,
            BlockPos.MutableBlockPos p) {
        double rate = faces.stream().mapToDouble(f -> f.steep().falls()).max().orElse(0);
        int count = (int) rate + (random.nextDouble() < rate - Math.floor(rate) ? 1 : 0);
        for (int n = 0; n < count; n++) {
            Face f = faces.get(random.nextInt(faces.size()));
            if (f.top() - f.foot() < 8) {
                continue;
            }
            int y = f.top() - 1 - random.nextInt(3);
            for (Direction out : Direction.Plane.HORIZONTAL) {
                int ox = f.x() + out.getStepX();
                int oz = f.z() + out.getStepZ();
                if (ox < x0 || ox > x0 + 15 || oz < z0 || oz > z0 + 15
                        || !level.getBlockState(p.set(ox, y, oz)).isAir()) {
                    continue;
                }
                boolean held = level.getBlockState(p.set(f.x(), y - 1, f.z())).isSolidRender(level, p);
                for (Direction side : Direction.Plane.HORIZONTAL) {
                    if (side != out) {
                        held &= level.getBlockState(p.set(f.x() + side.getStepX(), y, f.z() + side.getStepZ()))
                                .isSolidRender(level, p);
                    }
                }
                if (held) {
                    level.setBlock(p.set(f.x(), y, f.z()), Blocks.WATER.defaultBlockState(), 2);
                    level.scheduleTick(p.immutable(), Fluids.WATER, 0);
                    break;
                }
            }
        }
    }

    /** Rocks breaking the surf in the shallows near a sea cliff's foot. */
    private static void surf(WorldGenLevel level, Config config, RandomSource random, List<Face> faces, int x0,
            int z0, int sea, BlockPos.MutableBlockPos p) {
        for (int n = 0; n < config.surf(); n++) {
            Face f = faces.get(random.nextInt(faces.size()));
            int x = Math.max(x0, Math.min(x0 + 15, f.x() + random.nextInt(13) - 6));
            int z = Math.max(z0, Math.min(z0 + 15, f.z() + random.nextInt(13) - 6));
            int floor = level.getHeight(Heightmap.Types.OCEAN_FLOOR, x, z) - 1;
            if (!level.getBlockState(p.set(x, floor + 1, z)).getFluidState().is(Fluids.WATER)
                    || sea - floor > 4 || sea - floor < 1) {
                continue;
            }
            BlockState rock = f.palette().pick(random.nextDouble());
            int above = 1 + random.nextInt(2);
            for (int y = floor + 1; y <= sea + above - 1; y++) {
                level.setBlock(p.set(x, y, z), rock, 2);
            }
            level.setBlock(p.set(x, sea + above, z), random.nextBoolean() ? Blocks.MOSSY_COBBLESTONE.defaultBlockState()
                    : rock, 2);
            if (random.nextBoolean()) { // a second stone beside it, lower: a small cluster, not a post
                Direction d = Direction.Plane.HORIZONTAL.getRandomDirection(random);
                int bx = x + d.getStepX();
                int bz = z + d.getStepZ();
                if (bx >= x0 && bx <= x0 + 15 && bz >= z0 && bz <= z0 + 15) {
                    int bfloor = level.getHeight(Heightmap.Types.OCEAN_FLOOR, bx, bz) - 1;
                    for (int y = bfloor + 1; y <= sea; y++) {
                        if (level.getBlockState(p.set(bx, y, bz)).getFluidState().is(Fluids.WATER)) {
                            level.setBlock(p, rock, 2);
                        }
                    }
                }
            }
        }
    }
}
