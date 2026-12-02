package com.porcupinestudios.lotrport.content;

import com.mojang.serialization.MapCodec;
import com.porcupinestudios.lotrport.LotrPort;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * A plain block with a fixed box shape, used for converted blocks that have no closer vanilla kind yet. Their own
 * behaviour (tables, forges, beds...) is ported system by system in later phases.
 *
 * <p>Ground covers (withered moss, fallen leaves) are in the block tag {@code lotr_port:needs_ground}: like LOTR's
 * moss and fallen leaves they only stay on a block whose top face is solid, so world gen's patches (which ask whether
 * the block would survive) don't stack them on themselves or on plants, and they break, dropping nothing but what their
 * loot table gives, when the ground goes (issue #151). Those also in {@code lotr_port:rests_on_water} lie on still
 * water too, as LOTR's fallen leaves did.
 */
public class ShapedBlock extends Block implements net.minecraft.world.level.block.SimpleWaterloggedBlock {
    private final VoxelShape shape;

    public ShapedBlock(Properties properties, float[] box) {
        super(properties);
        registerDefaultState(Waterlog.dry(defaultBlockState()));
        this.shape = box == null ? Shapes.block()
                : Block.box(box[0], box[1], box[2], box[3], box[4], box[5]);
    }

    @Override
    protected void createBlockStateDefinition(
            net.minecraft.world.level.block.state.StateDefinition.Builder<Block, BlockState> builder) {
        Waterlog.define(builder);
    }

    @Override
    public BlockState getStateForPlacement(net.minecraft.world.item.context.BlockPlaceContext context) {
        return Waterlog.placed(defaultBlockState(), context);
    }

    @Override
    protected MapCodec<? extends Block> codec() {
        return simpleCodec(p -> new ShapedBlock(p, null));
    }

    public static final TagKey<Block> NEEDS_GROUND = TagKey.create(Registries.BLOCK, LotrPort.id("needs_ground"));
    public static final TagKey<Block> RESTS_ON_WATER = TagKey.create(Registries.BLOCK, LotrPort.id("rests_on_water"));

    @Override
    protected boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
        if (!state.is(NEEDS_GROUND)) {
            return super.canSurvive(state, level, pos);
        }
        BlockPos below = pos.below();
        if (level.getBlockState(below).isFaceSturdy(level, below, Direction.UP)) {
            return true;
        }
        FluidState fluid = level.getFluidState(below);
        return state.is(RESTS_ON_WATER) && fluid.is(Fluids.WATER) && fluid.isSource()
                && level.getFluidState(pos).isEmpty();
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return shape;
    }

    // ---- waterlogging (content/Waterlog): only blocks converter/waterlog.py marks have the property

    @Override
    public net.minecraft.world.level.material.FluidState getFluidState(BlockState state) {
        return Waterlog.fluid(state, super.getFluidState(state));
    }

    @Override
    public boolean canPlaceLiquid(net.minecraft.world.entity.player.Player player,
            net.minecraft.world.level.BlockGetter level, BlockPos pos, BlockState state,
            net.minecraft.world.level.material.Fluid fluid) {
        return Waterlog.has(state) && net.minecraft.world.level.block.SimpleWaterloggedBlock.super.canPlaceLiquid(
                player, level, pos, state, fluid);
    }

    @Override
    public boolean placeLiquid(net.minecraft.world.level.LevelAccessor level, BlockPos pos, BlockState state,
            net.minecraft.world.level.material.FluidState fluid) {
        return Waterlog.has(state)
                && net.minecraft.world.level.block.SimpleWaterloggedBlock.super.placeLiquid(level, pos, state, fluid);
    }

    @Override
    public net.minecraft.world.item.ItemStack pickupBlock(net.minecraft.world.entity.player.Player player,
            net.minecraft.world.level.LevelAccessor level, BlockPos pos, BlockState state) {
        return Waterlog.has(state) ? net.minecraft.world.level.block.SimpleWaterloggedBlock.super.pickupBlock(
                player, level, pos, state) : net.minecraft.world.item.ItemStack.EMPTY;
    }

    @Override
    protected BlockState updateShape(BlockState state, Direction dir, BlockState neighbor,
            net.minecraft.world.level.LevelAccessor level, BlockPos pos, BlockPos neighborPos) {
        if (dir == Direction.DOWN && state.is(NEEDS_GROUND) && !canSurvive(state, level, pos)) {
            return net.minecraft.world.level.block.Blocks.AIR.defaultBlockState();
        }
        Waterlog.tick(state, level, pos);
        return super.updateShape(state, dir, neighbor, level, pos, neighborPos);
    }
}
