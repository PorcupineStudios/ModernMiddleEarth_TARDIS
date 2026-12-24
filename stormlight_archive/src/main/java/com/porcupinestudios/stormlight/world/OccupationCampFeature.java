package com.porcupinestudios.stormlight.world;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.FeatureConfiguration;

/**
 * An occupiers' camp in Herdaz ({@code stormlight_archive:occupation_camp}; docs/plans/roshar-regions/herdaz.md).
 * Canon (Rhythm of War; Coppermind's summaries, paraphrased): Herdaz held out against Odium's armies after Alethkar fell,
 * and the Fused set out to crush it (RoW 1); singer soldiers and Fused garrison what they hold (Hearthstone, in Alethkar,
 * under Abiajan), and Herdazian refugees fled west into Alethkar.
 *
 * <p>Ours (all guesses): an army's camp, square and orderly where Hexi's nomad camps are low and round: a ditch with
 * a line of stakes inside it, open to the west; two rows of tall canvas tents with doors on the lane between them;
 * cookfires in the lane; a larger red pavilion on the east side for the officers, with banners (no canon colour for
 * the singers' armies: red echoes their eyes); a fenced pen of chulls for the supply carts (chulls draw carts all over
 * Roshar; singers using them is a guess); stacked supplies; and a lookout pole with a platform. Centred on its chunk; every block
 * within 20 of the middle.
 */
public class OccupationCampFeature extends Feature<OccupationCampFeature.Config> {
    public record Config(BlockState canvas, BlockState pavilion, BlockState stake, BlockState pen, BlockState fire,
                         BlockState banner, BlockState pole, BlockState platform, List<BlockState> supplies, int chulls)
            implements FeatureConfiguration {
        public static final Codec<Config> CODEC = RecordCodecBuilder.create(i -> i.group(
                BlockState.CODEC.fieldOf("canvas").forGetter(Config::canvas),
                BlockState.CODEC.fieldOf("pavilion").forGetter(Config::pavilion),
                BlockState.CODEC.fieldOf("stake").forGetter(Config::stake),
                BlockState.CODEC.fieldOf("pen").forGetter(Config::pen),
                BlockState.CODEC.fieldOf("fire").forGetter(Config::fire),
                BlockState.CODEC.fieldOf("banner").forGetter(Config::banner),
                BlockState.CODEC.fieldOf("pole").forGetter(Config::pole),
                BlockState.CODEC.fieldOf("platform").forGetter(Config::platform),
                BlockState.CODEC.listOf().fieldOf("supplies").forGetter(Config::supplies),
                Codec.intRange(0, 4).fieldOf("chulls").forGetter(Config::chulls)).apply(i, Config::new));
    }

    /** The ditch's half size; the tents' west corners (x) and the two rows (z). */
    static final int DITCH = 19;
    private static final int[] TENT_X = {-16, -9, -2};
    private static final int[] TENT_Z = {-10, 4};

    public OccupationCampFeature() {
        super(Config.CODEC);
    }

    @Override
    public boolean place(FeaturePlaceContext<Config> ctx) {
        WorldGenLevel level = ctx.level();
        RandomSource r = ctx.random();
        Config c = ctx.config();
        int cx = (ctx.origin().getX() >> 4) * 16 + 8, cz = (ctx.origin().getZ() >> 4) * 16 + 8;
        if (!level.getBlockState(top(level, cx, cz).below()).getFluidState().isEmpty()) {
            return false;
        }
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
        List<BlockPos> fences = new ArrayList<>();
        for (int d = -DITCH; d <= DITCH; d++) {                 // the ditch and the stakes, open on the west
            for (int[] p : new int[][] {{d, -DITCH}, {d, DITCH}, {DITCH, d}, {-DITCH, d}}) {
                if (p[0] == -DITCH && Math.abs(p[1]) <= 2) {
                    continue;
                }
                BlockPos g = top(level, cx + p[0], cz + p[1]);
                level.setBlock(g.below(), Blocks.AIR.defaultBlockState(), 2);
                int sx = p[0] - Integer.signum(p[0]) * (Math.abs(p[0]) == DITCH ? 1 : 0);
                int sz = p[1] - Integer.signum(p[1]) * (Math.abs(p[1]) == DITCH ? 1 : 0);
                if (Math.floorMod(d, 2) == 0 && !(sx <= -DITCH + 1 && Math.abs(sz) <= 2)) {
                    BlockPos s = top(level, cx + sx, cz + sz);
                    level.setBlock(s, c.stake(), 2);
                    fences.add(s);
                }
            }
        }
        for (int tx : TENT_X) {
            for (int tz : TENT_Z) {
                tent(level, cx + tx, cz + tz, tz < 0 ? Direction.SOUTH : Direction.NORTH, c.canvas(), 2, m);
            }
        }
        tent(level, cx + 8, cz - 4, Direction.WEST, c.pavilion(), 4, m);   // the officers' pavilion
        for (int dz : new int[] {-5, 5}) {
            BlockPos b = top(level, cx + 7, cz + dz);
            level.setBlock(b, c.pole(), 2);
            level.setBlock(b.above(), c.pole(), 2);
            level.setBlock(b.above(2), c.banner(), 2);
        }
        level.setBlock(top(level, cx - 10, cz - 1), c.fire(), 2);           // cookfires in the lane
        level.setBlock(top(level, cx - 2, cz + 1), c.fire(), 2);
        // the chull pen in the north-east corner
        int px0 = cx + 9, pz0 = cz - 17, px1 = cx + 17, pz1 = cz - 10;
        for (int x = px0; x <= px1; x++) {
            for (int z = pz0; z <= pz1; z++) {
                if ((x == px0 || x == px1 || z == pz0 || z == pz1) && !(x == px0 && z == pz0 + 3)) {
                    BlockPos p = top(level, x, z);
                    level.setBlock(p, c.pen(), 2);
                    fences.add(p);
                }
            }
        }
        for (BlockPos p : fences) {
            level.setBlock(p, Block.updateFromNeighbourShapes(level.getBlockState(p), level, p), 2);
        }
        for (int i = 0; i < c.chulls(); i++) {
            Mob chull = com.porcupinestudios.stormlight.entity.SAEntities.CHULL.get().create(level.getLevel());
            if (chull != null) {
                BlockPos p = top(level, px0 + 2 + r.nextInt(5), pz0 + 2 + r.nextInt(4));
                chull.moveTo(p.getX() + 0.5, p.getY(), p.getZ() + 0.5, r.nextFloat() * 360, 0);
                chull.setPersistenceRequired();
                level.addFreshEntityWithPassengers(chull);
            }
        }
        // supplies stacked in the south-east corner
        for (int x = cx + 10; x <= cx + 16; x++) {
            for (int z = cz + 9; z <= cz + 15; z++) {
                if (r.nextInt(3) == 0 || c.supplies().isEmpty()) {
                    continue;
                }
                BlockPos p = top(level, x, z);
                int h = 1 + r.nextInt(2);
                for (int y = 0; y < h; y++) {
                    level.setBlock(p.above(y), c.supplies().get(r.nextInt(c.supplies().size())), 2);
                }
            }
        }
        BlockPos look = top(level, cx - 16, cz + 16);                       // the lookout
        for (int y = 0; y < 9; y++) {
            level.setBlock(look.above(y), c.pole(), 2);
        }
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                level.setBlock(look.offset(dx, 9, dz), c.platform(), 2);
            }
        }
        return true;
    }

    /** A canvas tent: a gable of the given half width (2 or 4) running east to west, its door on one long side's middle
     *  or (for the pavilion, door WEST) on its west end. */
    private static void tent(WorldGenLevel level, int x0, int z0, Direction door, BlockState canvas, int half,
                             BlockPos.MutableBlockPos m) {
        int len = half == 2 ? 4 : 8, wide = 2 * half;
        int y0 = top(level, x0 + len / 2, z0 + half).getY();
        for (int dx = 0; dx <= len; dx++) {
            for (int dz = 0; dz <= wide; dz++) {
                int x = x0 + dx, z = z0 + dz;
                for (int y = y0 - 1; y > y0 - 4 && !level.getBlockState(m.set(x, y, z)).isSolid(); y--) {
                    level.setBlock(m, Blocks.DIRT.defaultBlockState(), 2);                  // footing where the ground dips
                }
                int roof = y0 + half - Math.abs(dz - half);                                // the slope of the canvas
                for (int y = y0; y <= y0 + half + 1; y++) {
                    level.setBlock(m.set(x, y, z), Blocks.AIR.defaultBlockState(), 2);
                }
                boolean end = dx == 0 || dx == len;
                for (int y = end ? y0 : roof; y <= roof; y++) {
                    boolean doorway = door == Direction.WEST ? dx == 0 && Math.abs(dz - half) <= 1 && y <= y0 + 1
                            : dx == len / 2 && y == y0 && (door == Direction.SOUTH ? dz == wide : dz == 0);
                    if (doorway) {
                        continue;
                    }
                    level.setBlock(m.set(x, y, z), canvas, 2);
                }
                if (roof == y0 && !end) {     // the eaves stand a block clear of the ground so the canvas reads as a tent
                    level.setBlock(m.set(x, y0, z), canvas, 2);
                }
            }
        }
    }

    private static BlockPos top(WorldGenLevel level, int x, int z) {
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos(x, FeatureSurface.height(level, x, z), z);
        while (m.getY() > level.getMinBuildHeight() + 1) {
            BlockState below = level.getBlockState(m.below());
            if (!below.isAir() && !below.canBeReplaced() && !below.is(Blocks.MOSS_CARPET) && !below.is(com.porcupinestudios.stormlight.SAContent.ROCK_MOSS_CARPET.get())
                    && !below.hasProperty(BlockStateProperties.WATERLOGGED)) {
                break;
            }
            m.move(0, -1, 0);
        }
        return m.immutable();
    }
}
