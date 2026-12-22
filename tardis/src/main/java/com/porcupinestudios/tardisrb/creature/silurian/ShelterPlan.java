package com.porcupinestudios.tardisrb.creature.silurian;

import com.porcupinestudios.tardisrb.TardisRB;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.Random;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;

/**
 * A shelter worked out from a seed: which block stands where, asked one position at a time, nothing kept. Positions
 * are from the middle of the hub's floor (the core stands one over it). A domed hub, and a wing each way: barracks, laboratory with
 * cells, hatchery and vault, in the seed's order.
 */
final class ShelterPlan {
    enum Wing { BARRACKS, LABORATORY, HATCHERY, VAULT }

    static final int REACH = 30;
    static final int TOP = 11;
    /** Where the lift stands in the hub, and over it the one on the surface. */
    static final int LIFT_X = 5;
    static final int LIFT_Z = 5;
    private static final int HUB = 9;
    private static final int ROOM = 15;
    private static final int END = 28;
    private static final int HALF = 6;

    private final long seed;
    private final List<Wing> wings;

    ShelterPlan(long seed) {
        this.seed = seed;
        List<Wing> order = new ArrayList<>(List.of(Wing.values()));
        Collections.shuffle(order, new Random(seed));
        wings = List.copyOf(order);
    }

    /** A place seen from the hub: how far out along a wing, how far to its side, and which wing. */
    private record Local(int out, int side, Direction way) {
        static Local of(int x, int z) {
            Direction way = Math.abs(x) >= Math.abs(z) ? x >= 0 ? Direction.EAST : Direction.WEST
                    : z >= 0 ? Direction.SOUTH : Direction.NORTH;
            int out = x * way.getStepX() + z * way.getStepZ();
            Direction right = way.getClockWise();
            return new Local(out, x * right.getStepX() + z * right.getStepZ(), way);
        }

        /** The direction towards the wing's middle line. */
        Direction inward() {
            return side > 0 ? way.getCounterClockWise() : way.getClockWise();
        }
    }

    Wing wing(Direction way) {
        return wings.get(way.get2DDataValue());
    }

    /** Whether a position is inside the shelter, not its walls or the rock round them. */
    boolean inside(int x, int y, int z) {
        if (y < 1) {
            return false;
        }
        double r2 = x * x + z * z;
        if (r2 <= (HUB + 0.5) * (HUB + 0.5)) {
            return y <= 4 + (int) (Math.sqrt(Math.max(0, (HUB + 0.5) * (HUB + 0.5) - r2)) * 0.6);
        }
        Local l = Local.of(x, z);
        int side = Math.abs(l.side);
        if (l.out < ROOM) {
            return side <= 1 && l.out >= 0 && y <= 3;
        }
        return l.out <= END && side <= HALF && y <= (side >= HALF - 1 ? 4 : 5);
    }

    /** Whether a column is on one of the eight lines out from the core. */
    private static boolean rib(int x, int z) {
        return x == 0 || z == 0 || Math.abs(x) == Math.abs(z);
    }

    private boolean nearInside(int x, int y, int z) {
        for (int dx = -1; dx <= 1; dx++) {
            for (int dy = -1; dy <= 1; dy++) {
                for (int dz = -1; dz <= 1; dz++) {
                    if (inside(x + dx, y + dy, z + dz)) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    /** A steady number from 0 to {@code n - 1} for a position. */
    private int roll(int x, int y, int z, int n) {
        return Math.floorMod((int) (Mth.getSeed(x, y, z) ^ seed >> 7) >> 5, n);
    }

    /** The block at a position, or null to leave what is there. */
    BlockState at(int x, int y, int z) {
        if (inside(x, y, z)) {
            BlockState s = furnish(x, y, z);
            return s == null ? age(x, y, z) : s;
        }
        return nearInside(x, y, z) ? wall(x, y, z) : null;
    }

    /** What time did to the empty places: roots through the ceilings, webs in the corners. */
    private BlockState age(int x, int y, int z) {
        if (y >= 4 && !inside(x, y + 1, z)) {
            if (roll(x, y, z, x * x + z * z <= (HUB + 1) * (HUB + 1) ? 16 : 9) == 0) {
                return Blocks.HANGING_ROOTS.defaultBlockState();
            }
            Local l = Local.of(x, z);
            if (l.out > ROOM && Math.abs(l.side) == HALF && roll(x, y, z, 5) == 1) {
                return Blocks.COBWEB.defaultBlockState();
            }
        }
        return Blocks.AIR.defaultBlockState();
    }

    private BlockState wall(int x, int y, int z) {
        Local l = Local.of(x, z);
        if (y < 1) {
            double r = Math.sqrt(x * x + z * z);
            // lights let into the hub's floor round the core, and down the middle of the wings
            if (y == 0 && (r >= 5.6 && r < 6.6 && rib(x, z) || l.out >= ROOM && l.side == 0 && Math.floorMod(l.out, 5) == 2)) {
                return Silurians.LAMP.get().defaultBlockState();
            }
            boolean path = Math.abs(l.side) <= 1 || r <= 4;
            return (path ? Silurians.TILES : Silurians.STONE).get().defaultBlockState();
        }
        boolean hub = x * x + z * z <= (HUB + 2) * (HUB + 2);
        boolean warm = !hub && l.out >= ROOM && wing(l.way) == Wing.HATCHERY;
        // lamps along the walls at head height and in the ceilings; the hatchery is kept hot
        if (hub && y >= 5) {
            // eight ribs meet over the core, lit where they leave the wall and at the crown
            boolean lit = y == 5 || y == 7 || x * x + z * z <= 5;
            return rib(x, z) || x * x + z * z <= 5 ? lit ? Silurians.LAMP.get().defaultBlockState()
                    : Silurians.PILLAR.get().defaultBlockState() : Silurians.STONE.get().defaultBlockState();
        }
        if (y == 3 && !hub && Math.floorMod(l.out, warm ? 2 : 4) == 0 && Math.abs(l.side) == (l.out < ROOM ? 2 : HALF + 1)
                || hub && y == 4 && roll(x, 0, z, 5) == 0
                || !hub && y >= 5 && l.side == 0 && Math.floorMod(l.out, 4) == 2) {
            return Silurians.LAMP.get().defaultBlockState();
        }
        if (Math.floorMod(hub ? x + z : l.out, 4) == 0 && y <= 4) {
            return Silurians.PILLAR.get().defaultBlockState().setValue(RotatedPillarBlock.AXIS, Direction.Axis.Y);
        }
        return Silurians.STONE.get().defaultBlockState();
    }

    private BlockState furnish(int x, int y, int z) {
        double r2 = x * x + z * z;
        if (r2 <= (HUB + 0.5) * (HUB + 0.5)) {
            return hub(x, y, z, r2);
        }
        Local l = Local.of(x, z);
        if (l.out < ROOM) {
            return wing(l.way) == Wing.VAULT && l.out == ROOM - 1 ? Silurians.BARRIER.get().defaultBlockState() : null;
        }
        int side = Math.abs(l.side);
        return switch (wing(l.way)) {
            case BARRACKS -> side == HALF && Math.floorMod(l.out, 2) == 1 && l.out > ROOM && l.out < END ? pod(y, l.inward()) : null;
            case LABORATORY -> laboratory(l, side, y);
            case HATCHERY -> hatchery(l, side, x, y, z);
            case VAULT -> vault(l, side, y);
        };
    }

    private BlockState hub(int x, int y, int z, double r2) {
        if (x == 0 && z == 0 && y == 1) {
            return Silurians.CORE.get().defaultBlockState();
        }
        // four lit pillars stand between the core and the wings
        if (Math.abs(x) == 4 && Math.abs(z) == 4 && y <= 3) {
            return (y == 3 ? Silurians.LAMP : Silurians.PILLAR).get().defaultBlockState();
        }
        if (y == 1 && r2 <= 2) {
            return Silurians.SLAB.get().defaultBlockState();
        }
        if (x == LIFT_X && z == LIFT_Z && y == 1) {
            return Silurians.LIFT.get().defaultBlockState();
        }
        if (Math.abs(x) == 6 && Math.abs(z) == 6 && !(x > 0 && z > 0)) {
            // the elder's pod and two scholars', facing the core's side
            return pod(y, x > 0 ? Direction.WEST : Direction.EAST);
        }
        return null;
    }

    private static BlockState pod(int y, Direction facing) {
        return y > 2 ? null : Silurians.POD.get().defaultBlockState().setValue(PodBlock.FACING, facing)
                .setValue(PodBlock.HALF, y == 1 ? DoubleBlockHalf.LOWER : DoubleBlockHalf.UPPER).setValue(PodBlock.OCCUPIED, true);
    }

    private BlockState laboratory(Local l, int side, int y) {
        int cells = 23;
        if (l.out == cells) {
            return side == 2 ? Silurians.PILLAR.get().defaultBlockState() : Silurians.BARRIER.get().defaultBlockState();
        }
        if (l.out > cells) {
            if (side == 2) {
                return Silurians.STONE.get().defaultBlockState();
            }
            return y == 1 && l.out == 26 && (l.side == 0 || side == 4) ? Silurians.RESTRAINT.get().defaultBlockState() : null;
        }
        if (side == HALF && l.out == 17) {
            return pod(y, l.inward());
        }
        if (y == 1 && side == HALF && l.out >= 19 && l.out <= 21) {
            return l.out == 20 ? Blocks.CAULDRON.defaultBlockState() : Silurians.STONE.get().defaultBlockState();
        }
        return y == 2 && side == HALF && l.out == 19 ? Blocks.BREWING_STAND.defaultBlockState() : null;
    }

    private BlockState hatchery(Local l, int side, int x, int y, int z) {
        if (y != 1 || side > 4 || side < 2 || l.out < 17 || l.out > 26) {
            return null;
        }
        // two long nests of moss, an egg here and there on them
        return roll(x, 1, z, 6) == 0 ? Silurians.EGG.get().defaultBlockState() : Blocks.MOSS_CARPET.defaultBlockState();
    }

    private BlockState vault(Local l, int side, int y) {
        if (side == 3 && Math.floorMod(l.out, 4) == 2) {
            return Silurians.PILLAR.get().defaultBlockState();
        }
        return y == 1 && l.out == END - 1 && (l.side == 0 || side == 5) ? Blocks.CHEST.defaultBlockState()
                .setValue(net.minecraft.world.level.block.ChestBlock.FACING, l.way.getOpposite()) : null;
    }

    /** Who sleeps in the pod at a position. */
    Optional<ResourceLocation> sleeper(int x, int z) {
        if (x * x + z * z <= (HUB + 0.5) * (HUB + 0.5)) {
            return Optional.of(x < 0 && z < 0 ? Silurians.ELDER : Silurians.SCHOLAR);
        }
        Wing w = wing(Local.of(x, z).way);
        // some pods failed over the ages
        return w == Wing.LABORATORY ? Optional.of(Silurians.SCHOLAR)
                : roll(x, 7, z, 6) == 0 ? Optional.empty() : Optional.of(Silurians.WARRIOR);
    }

    /** Where the two raptors stand at first. */
    List<BlockPos> raptors() {
        for (Direction d : Direction.Plane.HORIZONTAL) {
            if (wing(d) == Wing.HATCHERY) {
                return List.of(BlockPos.ZERO.relative(d, 19).above(), BlockPos.ZERO.relative(d, 24).above());
            }
        }
        return List.of();
    }

    static ResourceLocation loot() {
        return TardisRB.id("chests/silurian_vault");
    }

    static Block standing(int height) {
        return height == 0 ? Silurians.PILLAR.get() : Silurians.STONE.get();
    }

    static BlockState slab() {
        return Silurians.SLAB.get().defaultBlockState().setValue(SlabBlock.TYPE, net.minecraft.world.level.block.state.properties.SlabType.BOTTOM);
    }
}
