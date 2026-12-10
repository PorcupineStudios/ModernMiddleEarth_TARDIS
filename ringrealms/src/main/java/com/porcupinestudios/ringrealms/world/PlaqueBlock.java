package com.porcupinestudios.ringrealms.world;

import com.mojang.serialization.MapCodec;
import com.porcupinestudios.ringrealms.def.Defs;
import com.porcupinestudios.ringrealms.net.RRNet;
import com.porcupinestudios.ringrealms.sim.Places;
import com.porcupinestudios.ringrealms.state.Colonies;
import com.porcupinestudios.ringrealms.state.Colony;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * The Building Plaque: hung on a wall or a fence, it registers the room or the fenced work site it belongs to with
 * the nearest colony its placer runs, as the type the player chooses on its screen. It may hang inside, or outside on the wall or fence (then the place behind it,
 * or behind a door beside it, is measured). Using it opens its screen, which controls the building; breaking it
 * forgets the place.
 */
public class PlaqueBlock extends HorizontalDirectionalBlock {
    public static final MapCodec<PlaqueBlock> CODEC = simpleCodec(PlaqueBlock::new);
    private static final VoxelShape NORTH = Block.box(2, 4, 15, 14, 12, 16);
    private static final VoxelShape SOUTH = Block.box(2, 4, 0, 14, 12, 1);
    private static final VoxelShape WEST = Block.box(15, 4, 2, 16, 12, 14);
    private static final VoxelShape EAST = Block.box(0, 4, 2, 1, 12, 14);

    public PlaqueBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH));
    }

    @Override
    protected MapCodec<? extends HorizontalDirectionalBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) {
        b.add(FACING);
    }

    /** Hangs on the clicked wall or fence, facing away from it (on a floor or ceiling: facing the player). */
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext ctx) {
        Direction face = ctx.getClickedFace();
        Direction facing = face.getAxis().isHorizontal() ? face : ctx.getHorizontalDirection().getOpposite();
        return defaultBlockState().setValue(FACING, facing);
    }

    @Override
    protected boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
        return true;
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) {
        return switch (state.getValue(FACING)) {
            case SOUTH -> SOUTH;
            case WEST -> WEST;
            case EAST -> EAST;
            default -> NORTH;
        };
    }

    @Override
    protected VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) {
        return Shapes.empty();
    }

    /**
     * Where to measure from, in order: the plaque's own cell (it hangs inside), the cell behind the wall or fence it
     * hangs on (it hangs outside; first when it hangs on a fence), and the far side of any door within two blocks.
     */
    public static List<BlockPos> starts(Level level, BlockPos pos) {
        List<BlockPos> out = new ArrayList<>();
        out.add(pos);
        BlockState st = level.getBlockState(pos);
        if (!(st.getBlock() instanceof PlaqueBlock)) {
            return out;
        }
        Direction back = st.getValue(FACING).getOpposite();
        BlockState wall = level.getBlockState(pos.relative(back));
        boolean onFence = wall.is(BlockTags.FENCES) || wall.is(BlockTags.WALLS) || wall.is(BlockTags.FENCE_GATES);
        // hung on a fence: the field behind it first, since the plaque's own side may be inside a walled town
        out.add(onFence ? 0 : 1, pos.relative(back, 2));
        for (BlockPos p : BlockPos.betweenClosed(pos.offset(-2, -1, -2), pos.offset(2, 0, 2))) {
            BlockState d = level.getBlockState(p);
            if (d.getBlock() instanceof DoorBlock) {
                Direction f = d.getValue(DoorBlock.FACING);
                for (Direction side : new Direction[] {f, f.getOpposite()}) {
                    BlockPos beyond = p.relative(side);
                    // the side of the door away from the plaque
                    if (beyond.distSqr(pos) > p.distSqr(pos) && !out.contains(beyond)) {
                        out.add(beyond.immutable());
                    }
                }
            }
        }
        return out;
    }

    private static Optional<Colony> colony(ServerLevel level, BlockPos pos, Player player) {
        return Colonies.get(level.getServer()).near(level.dimension(), pos, Defs.settings().sim().colonyRadius())
                .filter(c -> c.charter.owner().equals(player.getUUID()) || player.hasPermissions(2));
    }

    /** Placed by a colony's owner: the screen opens at once, to choose what the building is. */
    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, LivingEntity placer, ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);
        if (level instanceof ServerLevel sl && placer instanceof ServerPlayer p) {
            Optional<Colony> c = colony(sl, pos, p);
            if (c.isEmpty()) {
                p.displayClientMessage(Component.translatable("ringrealms.marker.no_colony"), true);
                return;
            }
            PlaqueItem.Planned planned = PlaqueItem.planned(stack);
            if (planned != null) {
                // planned in the hand: registered now if it fits, else it waits and registers itself
                p.displayClientMessage(com.porcupinestudios.ringrealms.sim.Planning.hang(sl, c.get(), pos,
                        planned.key()), false);
                Colonies.get(sl.getServer()).setDirty();
            }
            RRNet.openPlaque(p, c.get(), pos, null);
        }
    }

    /** Opens the plaque's screen: the building's controls, or the list of types to choose from. */
    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player,
            BlockHitResult hit) {
        if (level instanceof ServerLevel sl && player instanceof ServerPlayer p) {
            Optional<Colony> c = Colonies.get(sl.getServer()).near(sl.dimension(), pos,
                    Defs.settings().sim().colonyRadius());
            if (c.isEmpty()) {
                p.displayClientMessage(Component.translatable("ringrealms.marker.no_colony"), true);
            } else {
                RRNet.openPlaque(p, c.get(), pos, null);
            }
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean moved) {
        if (!state.is(newState.getBlock()) && level instanceof ServerLevel sl) {
            Colonies all = Colonies.get(sl.getServer());
            for (Colony c : all.all()) {
                if (c.charter.dimension().equals(sl.dimension()) && (Places.unmark(c, pos)
                        | c.planned.remove(pos) != null)) {
                    all.setDirty();
                }
            }
        }
        super.onRemove(state, level, pos, newState, moved);
    }
}
