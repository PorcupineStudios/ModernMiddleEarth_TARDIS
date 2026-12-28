package com.porcupinestudios.tardisrb.wiring;

import com.mojang.serialization.MapCodec;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.PipeBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * Thin plates that look like any block and hide the wires on the surfaces behind them. One block of them can cover
 * several of its sides. Wires run on inside as if nothing were there, and with a wiring tool in hand the plates are out
 * of the way: not drawn, and clicks go through.
 */
public final class CoverBlock extends BaseEntityBlock {
    public static final MapCodec<CoverBlock> CODEC = simpleCodec(CoverBlock::new);
    /** Stands further off, over the bigger buses. */
    public static final BooleanProperty THICK = BooleanProperty.create("thick");

    public CoverBlock(Properties p) {
        super(p);
        BlockState s = stateDefinition.any().setValue(THICK, false);
        for (Direction d : Direction.values()) {
            s = s.setValue(on(d), false);
        }
        registerDefaultState(s);
    }

    /** Whether the surface on that side is covered. */
    public static BooleanProperty on(Direction d) {
        return PipeBlock.PROPERTY_BY_DIRECTION.get(d);
    }

    /** How far the plates stand off, in pixels. */
    public static int depth(BlockState s) {
        return s.getValue(THICK) ? 8 : 5;
    }

    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) {
        b.add(PipeBlock.DOWN, PipeBlock.UP, PipeBlock.NORTH, PipeBlock.SOUTH, PipeBlock.WEST, PipeBlock.EAST, THICK);
    }

    @Override
    protected RenderShape getRenderShape(BlockState s) {
        return RenderShape.MODEL;
    }

    @Override
    protected VoxelShape getCollisionShape(BlockState s, BlockGetter level, BlockPos pos, CollisionContext c) {
        VoxelShape v = Shapes.empty();
        int n = depth(s);
        for (Direction d : Direction.values()) {
            if (s.getValue(on(d))) {
                v = Shapes.or(v, switch (d) {
                    case DOWN -> box(0, 0, 0, 16, n, 16);
                    case UP -> box(0, 16 - n, 0, 16, 16, 16);
                    case NORTH -> box(0, 0, 0, 16, 16, n);
                    case SOUTH -> box(0, 0, 16 - n, 16, 16, 16);
                    case WEST -> box(0, 0, 0, n, 16, 16);
                    case EAST -> box(16 - n, 0, 0, 16, 16, 16);
                });
            }
        }
        return v;
    }

    @Override
    protected VoxelShape getShape(BlockState s, BlockGetter level, BlockPos pos, CollisionContext c) {
        return WireSpoolItem.held(c) ? Shapes.empty() : getCollisionShape(s, level, pos, c);
    }

    @Override
    protected boolean canSurvive(BlockState s, LevelReader level, BlockPos pos) {
        for (Direction d : Direction.values()) {
            if (s.getValue(on(d)) && level.getBlockState(pos.relative(d)).isFaceSturdy(level, pos.relative(d),
                    d.getOpposite())) {
                return true;
            }
        }
        return false;
    }

    /** A plate whose surface is gone falls off. */
    @Override
    protected BlockState updateShape(BlockState s, Direction d, BlockState beside, LevelAccessor level, BlockPos pos,
            BlockPos besidePos) {
        if (!s.getValue(on(d)) || beside.isFaceSturdy(level, besidePos, d.getOpposite())) {
            return s;
        }
        if (level instanceof net.minecraft.server.level.ServerLevel server) {
            popResource(server, pos, new ItemStack(this));
        }
        BlockState left = s.setValue(on(d), false);
        return java.util.Arrays.stream(Direction.values()).anyMatch(x -> left.getValue(on(x))) ? left
                : net.minecraft.world.level.block.Blocks.AIR.defaultBlockState();
    }

    @Override
    protected List<ItemStack> getDrops(BlockState s, LootParams.Builder b) {
        return List.of(new ItemStack(this, (int) java.util.Arrays.stream(Direction.values())
                .filter(d -> s.getValue(on(d))).count()));
    }

    /** Picking one gives a plate that looks the same. */
    @Override
    public ItemStack getCloneItemStack(LevelReader level, BlockPos pos, BlockState s) {
        ItemStack stack = new ItemStack(this);
        if (level.getBlockEntity(pos) instanceof CoverBlockEntity be) {
            be.looks().values().stream().findFirst().ifPresent(l -> stack.set(Wiring.COVER_LOOK.get(), l));
        }
        return stack;
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState s) {
        return new CoverBlockEntity(pos, s);
    }
}
