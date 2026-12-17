package com.porcupinestudios.tardisrb.block;

import com.porcupinestudios.tardisrb.TardisRB;
import com.porcupinestudios.tardisrb.core.TardisManager;
import com.porcupinestudios.tardisrb.core.TardisRecord;
import com.porcupinestudios.tardisrb.look.Looks;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/**
 * Placing and lifting the TARDIS exterior. Only flight, the crash site and commands call these, so the exterior can be
 * anything a {@link Shell} makes. Since 2026-12-11 (Kayla: "get rid of our Tardis as a block. everything should use
 * their Tardis") the shell is The Cyberman Mod's TARDIS ({@code compat/cyberman/CybermanShell}); our police box block
 * ({@link ExteriorBlock}) is only the fallback when no shell is set, and one found in a saved world turns itself into
 * the shell's exterior when its chunk loads ({@link #convertLater}).
 */
public final class Exteriors {
    /** What stands in the world for a TARDIS. */
    public interface Shell {
        /** Stands the exterior of {@code tardis} at {@code base}, its doors facing {@code facing}. */
        void place(ServerLevel level, BlockPos base, Direction facing, TardisRecord tardis);

        /** Takes away the exterior standing at {@code base}; the way its doors faced, if one stood there. */
        Optional<Direction> lift(ServerLevel level, BlockPos base);

        /** The way the doors of the exterior at {@code base} face, if one stands there. */
        Optional<Direction> facing(ServerLevel level, BlockPos base);

        /** The TARDIS whose exterior is at {@code pos} (any block of it). */
        Optional<TardisRecord> tardisAt(ServerLevel level, BlockPos pos);

        /** What a loose box ({@code TardisBody}) is drawn as, for this shell's client side; empty: our police box. */
        default Optional<String> look(net.minecraft.server.MinecraftServer server, TardisRecord tardis) {
            return Optional.empty();
        }
    }

    private static Shell shell = new PoliceBox();

    private Exteriors() {}

    /** Sets what every TARDIS stands as from now on (compat/cyberman, at mod construction). */
    public static void setShell(Shell s) {
        shell = s;
    }

    /** Whether our own police box block is still what TARDISes stand as. */
    public static boolean policeBox() {
        return shell instanceof PoliceBox;
    }

    public static void place(ServerLevel level, BlockPos base, Direction facing, UUID tardis) {
        TardisManager.get(level.getServer()).get(tardis).ifPresentOrElse(t -> {
            PoliceBox.remove(level, base); // an old police box standing in the spot
            shell.place(level, base, facing, t);
        }, () -> TardisRB.LOG.warn("[exterior] no TARDIS {} to place at {}", tardis, base));
    }

    /** Removes the exterior at {@code base}; returns the way it faced (north if it wasn't there). */
    public static Direction lift(ServerLevel level, BlockPos base) {
        Optional<Direction> old = PoliceBox.remove(level, base);
        return shell.lift(level, base).or(() -> old).orElse(Direction.NORTH);
    }

    public static Direction facing(ServerLevel level, BlockPos base) {
        return shell.facing(level, base).or(() -> PoliceBox.facingOf(level, base)).orElse(Direction.NORTH);
    }

    /** What a loose box of {@code tardis} is drawn as ({@link Shell#look}). */
    public static Optional<String> look(net.minecraft.server.MinecraftServer server, TardisRecord tardis) {
        return shell.look(server, tardis);
    }

    /** Whether a TARDIS exterior stands at {@code base}. */
    public static boolean standsAt(ServerLevel level, BlockPos base) {
        return tardisAt(level, base).isPresent();
    }

    /** The TARDIS whose exterior is at {@code pos}. */
    public static Optional<TardisRecord> tardisAt(ServerLevel level, BlockPos pos) {
        return shell.tardisAt(level, pos).or(() -> ExteriorBlock.tardisAt(level, pos));
    }

    private record Pending(ServerLevel level, BlockPos base) {}

    private static final List<Pending> CONVERT = new ArrayList<>();

    public static void register() {
        NeoForge.EVENT_BUS.addListener((ServerTickEvent.Post e) -> {
            if (CONVERT.isEmpty()) {
                return;
            }
            List<Pending> now = new ArrayList<>(CONVERT);
            CONVERT.clear();
            now.forEach(p -> convert(p.level(), p.base()));
        });
    }

    /** An old police box block was loaded: it becomes the shell's exterior next tick (not during chunk loading). */
    static void convertLater(ServerLevel level, BlockPos base) {
        if (!policeBox()) {
            CONVERT.add(new Pending(level, base.immutable()));
        }
    }

    private static void convert(ServerLevel level, BlockPos base) {
        BlockState state = level.getBlockState(base);
        if (!(state.getBlock() instanceof ExteriorBlock) || !(level.getBlockEntity(base) instanceof ExteriorBlockEntity be)) {
            return;
        }
        Direction facing = state.getValue(ExteriorBlock.FACING);
        Optional<TardisRecord> t = be.tardis().flatMap(id -> TardisManager.get(level.getServer()).get(id));
        PoliceBox.remove(level, base);
        if (t.isEmpty()) {
            return; // a box with no TARDIS behind it: nothing to stand there
        }
        shell.place(level, base, facing, t.get());
        TardisRB.LOG.info("[exterior] {} at {} now stands as the new exterior", t.get().name(), base);
    }

    /** Our own two-block police box: only when no other shell is set, and to clear old ones away. */
    static final class PoliceBox implements Shell {
        @Override
        public void place(ServerLevel level, BlockPos base, Direction facing, TardisRecord tardis) {
            int look = Looks.exterior(level.getServer(), tardis);
            BlockState lower = TardisBlocks.EXTERIOR.get().defaultBlockState().setValue(ExteriorBlock.FACING, facing)
                    .setValue(ExteriorBlock.LOOK, look);
            level.setBlock(base, lower, Block.UPDATE_ALL);
            level.setBlock(base.above(), lower.setValue(ExteriorBlock.HALF, DoubleBlockHalf.UPPER), Block.UPDATE_ALL);
            if (level.getBlockEntity(base) instanceof ExteriorBlockEntity be) {
                be.setTardis(tardis.id());
            }
        }

        @Override
        public Optional<Direction> lift(ServerLevel level, BlockPos base) {
            return remove(level, base);
        }

        @Override
        public Optional<Direction> facing(ServerLevel level, BlockPos base) {
            return facingOf(level, base);
        }

        @Override
        public Optional<TardisRecord> tardisAt(ServerLevel level, BlockPos pos) {
            return ExteriorBlock.tardisAt(level, pos);
        }

        static Optional<Direction> facingOf(ServerLevel level, BlockPos base) {
            BlockState state = level.getBlockState(base);
            return state.getBlock() instanceof ExteriorBlock ? Optional.of(state.getValue(ExteriorBlock.FACING))
                    : Optional.empty();
        }

        static Optional<Direction> remove(ServerLevel level, BlockPos base) {
            Optional<Direction> facing = facingOf(level, base);
            if (level.getBlockState(base.above()).getBlock() instanceof ExteriorBlock) {
                level.setBlock(base.above(), Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL | Block.UPDATE_SUPPRESS_DROPS);
            }
            if (facing.isPresent()) {
                level.setBlock(base, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL | Block.UPDATE_SUPPRESS_DROPS);
            }
            return facing;
        }
    }
}
