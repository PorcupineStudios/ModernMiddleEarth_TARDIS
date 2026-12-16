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
 * Akinah, the Rock of Secrets, in Aimia ({@code stormlight_archive:akinah}; docs/plans/roshar-regions/aimia.md). Canon
 (TWoK 33; Dawnshard; Fandom: Akinah): a city built among natural stone formations, its underlying pattern in
 * tenfold divine symmetry (one of the four cities whose pattern a cymatic plate reproduces); now in ruins under crem;
 * surrounded by massive spikes of Soulcast air; a working Oathgate hidden in caverns under a false one. Ours (the
 * formations' darkness and wall shape are guesses): dark rock walls standing in rings
 * that ripple ten times round (like a cymatic figure) and ten spokes between them, broken by gaps; the stumps of
 * buildings between them, crem thick over everything; a ten-sided dais in the middle; a ring of forty tall spikes round
 * the whole. The storm, the caverns, the Oathgate and the Sleepless are not built. Each column is worked out from its
 * place, so every chunk builds its own part.
 */
public class AkinahFeature extends Feature<AkinahFeature.Config> {
    public record Config(int x, int z, int radius, int ringStep, int spikeRadius, int spikes, int spikeHeight,
                         BlockState rock, BlockState ruin, BlockState crem, BlockState cremLayer, BlockState spike,
                         BlockState dais) implements FeatureConfiguration {
        public static final Codec<Config> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.INT.fieldOf("x").forGetter(Config::x),
                Codec.INT.fieldOf("z").forGetter(Config::z),
                Codec.intRange(24, 300).fieldOf("radius").forGetter(Config::radius),
                Codec.intRange(8, 60).fieldOf("ring_step").forGetter(Config::ringStep),
                Codec.intRange(24, 400).fieldOf("spike_radius").forGetter(Config::spikeRadius),
                Codec.intRange(0, 200).fieldOf("spikes").forGetter(Config::spikes),
                Codec.intRange(4, 40).fieldOf("spike_height").forGetter(Config::spikeHeight),
                BlockState.CODEC.fieldOf("rock").forGetter(Config::rock),
                BlockState.CODEC.fieldOf("ruin").forGetter(Config::ruin),
                BlockState.CODEC.fieldOf("crem").forGetter(Config::crem),
                BlockState.CODEC.fieldOf("crem_layer").forGetter(Config::cremLayer),
                BlockState.CODEC.fieldOf("spike").forGetter(Config::spike),
                BlockState.CODEC.fieldOf("dais").forGetter(Config::dais)).apply(i, Config::new));
    }

    /** What a column is (pure). */
    public enum Kind { OUTSIDE, OPEN, WALL, RUIN, DAIS, SPIKE, SPIKE_FOOT }

    private static final int DAIS = 7;

    public AkinahFeature() {
        super(Config.CODEC);
    }

    public static Kind kind(Config c, int x, int z) {
        double dx = x - c.x(), dz = z - c.z(), r = Math.sqrt(dx * dx + dz * dz), a = Math.atan2(dz, dx);
        if (c.spikes() > 0 && Math.abs(r - c.spikeRadius()) < 2) {
            double step = Mth.TWO_PI / c.spikes();
            double k = Math.round(a / step) * step;
            double sx = c.x() + Math.cos(k) * c.spikeRadius(), sz = c.z() + Math.sin(k) * c.spikeRadius();
            double d = Math.sqrt(Mth.square(x - sx) + Mth.square(z - sz));
            if (d < 0.75) {
                return Kind.SPIKE;
            }
            if (d < 1.6) {
                return Kind.SPIKE_FOOT;
            }
        }
        if (r > c.radius()) {
            return Kind.OUTSIDE;
        }
        // the ten-sided dais: a decagon
        double sector = Mth.TWO_PI / 10, local = Math.floorMod((long) Math.floor((a + Math.PI) / sector * 1000), 1000) / 1000.0;
        double decagon = DAIS * Math.cos(Math.PI / 10) / Math.cos((local - 0.5) * sector);
        if (r <= decagon) {
            return Kind.DAIS;
        }
        // rings that ripple ten times round, like a cymatic figure
        double rr = r / (1 + 0.09 * Math.cos(10 * a));
        double ring = rr / c.ringStep();
        long n = Math.round(ring);
        boolean onRing = n >= 1 && Math.abs(ring - n) * c.ringStep() < 1.3;
        // gates through each ring: two of the ten lobes on each, turning ring by ring
        double lobe = Math.floorMod((long) Math.floor((a + Math.PI) / sector + n * 3), 10L);
        if (onRing && !(lobe == 0 || lobe == 5 && n % 2 == 0)) {
            return breakage(x, z) ? Kind.OPEN : Kind.WALL;
        }
        // ten spokes between the first ring and the last, each broken where it passes a gate
        double spoke = Math.abs(Math.IEEEremainder(a, sector)) * r;
        if (spoke < 1.2 && rr > c.ringStep() && Math.abs(ring - n) * c.ringStep() > 3) {
            return breakage(x, z) ? Kind.OPEN : Kind.WALL;
        }
        // the stumps of buildings in the open between
        int cellX = Math.floorDiv(x - c.x(), 7), cellZ = Math.floorDiv(z - c.z(), 7);
        long key = cellX * 73428767L ^ cellZ * 912931L;
        int lx = Math.floorMod(x - c.x(), 7), lz = Math.floorMod(z - c.z(), 7);
        if (hash(key, 3) < 0.35 && (lx == 1 || lx == 5 || lz == 1 || lz == 5) && lx >= 1 && lx <= 5 && lz >= 1 && lz <= 5) {
            return Kind.RUIN;
        }
        return Kind.OPEN;
    }

    /** Old breaks in the walls: a few gaps along every run. */
    private static boolean breakage(int x, int z) {
        return hash(Math.floorDiv(x, 3) * 31L + Math.floorDiv(z, 3) * 1009L, 5) < 0.1;
    }

    @Override
    public boolean place(FeaturePlaceContext<Config> ctx) {
        WorldGenLevel level = ctx.level();
        Config c = ctx.config();
        int x0 = (ctx.origin().getX() >> 4) << 4, z0 = (ctx.origin().getZ() >> 4) << 4;
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
        boolean any = false;
        for (int x = x0; x < x0 + 16; x++) {
            for (int z = z0; z < z0 + 16; z++) {
                Kind k = kind(c, x, z);
                if (k == Kind.OUTSIDE) {
                    continue;
                }
                int ground = Shore.ground(level, x, z).getY();
                if (Shore.water(level, x, z) && k != Kind.SPIKE && k != Kind.SPIKE_FOOT) {
                    continue;                                   // over water: only the spikes stand in the sea
                }
                any = true;
                long h = x * 3129871L ^ z * 116129781L;
                switch (k) {
                    case WALL -> {          // a dark formation, tall and ragged-topped
                        int top = ground + 9 + (int) (hash(Math.floorDiv(x, 4) * 7L + Math.floorDiv(z, 4) * 13L, 6) * 8) - (int) (hash(h, 7) * 2);
                        for (int y = ground - 1; y < top; y++) {
                            level.setBlock(m.set(x, y, z), c.rock(), 2);
                        }
                        if (hash(h, 8) < 0.5) {
                            level.setBlock(m.set(x, top, z), c.cremLayer(), 2);
                        }
                    }
                    case RUIN -> {
                        int top = ground + 1 + (int) (hash(h, 9) * 3);
                        for (int y = ground; y < top; y++) {
                            level.setBlock(m.set(x, y, z), c.ruin(), 2);
                        }
                        level.setBlock(m.set(x, top, z), c.cremLayer(), 2);
                    }
                    case DAIS -> {
                        level.setBlock(m.set(x, ground, z), c.dais(), 2);
                        level.setBlock(m.set(x, ground + 1, z), hash(h, 10) < 0.4 ? c.cremLayer() : Blocks.AIR.defaultBlockState(), 2);
                    }
                    case SPIKE, SPIKE_FOOT -> {     // Soulcast spikes, from the sea bed or the ground up
                        int bed = ground - 1;
                        while (bed > level.getMinBuildHeight() + 1 && !level.getBlockState(m.set(x, bed, z)).isSolid()) {
                            bed--;
                        }
                        int surface = FeatureSurface.height(level, x, z);         // over water: from the sea's surface
                        int top = k == Kind.SPIKE ? surface + c.spikeHeight() : surface + 2 + (int) (hash(h, 11) * 2);
                        for (int y = bed; y < top; y++) {
                            level.setBlock(m.set(x, y, z), c.spike(), 2);
                        }
                    }
                    default -> {            // open ground: crem thick over it
                        double cr = hash(h, 12);
                        if (cr < 0.35) {
                            level.setBlock(m.set(x, ground - 1, z), c.crem(), 2);
                        } else if (cr < 0.6) {
                            level.setBlock(m.set(x, ground, z), c.cremLayer(), 2);
                        }
                    }
                }
            }
        }
        return any;
    }

    /** A steady 0-1 value for a number and a salt. */
    private static double hash(long n, int salt) {
        long h = n * 0x9E3779B97F4A7C15L + salt * 0xC2B2AE3D27D4EB4FL;
        h ^= h >>> 31;
        h *= 0xBF58476D1CE4E5B9L;
        h ^= h >>> 29;
        return (h >>> 11) * 0x1.0p-53;
    }
}
