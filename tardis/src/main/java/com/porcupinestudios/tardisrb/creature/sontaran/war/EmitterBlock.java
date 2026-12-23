package com.porcupinestudios.tardisrb.creature.sontaran.war;

import com.mojang.serialization.MapCodec;
import com.porcupinestudios.tardisrb.creature.sontaran.SontaranData;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.joml.Vector3f;

/**
 * The cordolaine emitter: its signal jams bows, crossbows and guns round it ({@link EmitterField}). A redstone signal
 * switches it off. Set down by a player it spares that player and their Sontarans; the Empire's spares only its own.
 */
public final class EmitterBlock extends BaseEntityBlock {
    public static final MapCodec<EmitterBlock> CODEC = simpleCodec(EmitterBlock::new);
    public static final BooleanProperty LIT = BlockStateProperties.LIT;
    private static final VoxelShape SHAPE = Block.box(3, 0, 3, 13, 15, 13);
    private static final DustParticleOptions DUST = new DustParticleOptions(new Vector3f(1f, 0.45f, 0.15f), 0.9f);

    public EmitterBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(LIT, true));
    }

    @Override
    protected MapCodec<EmitterBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(LIT);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState().setValue(LIT, !context.getLevel().hasNeighborSignal(context.getClickedPos()));
    }

    @Override
    protected void neighborChanged(BlockState state, Level level, BlockPos pos, Block block, BlockPos from, boolean moved) {
        boolean on = !level.hasNeighborSignal(pos);
        if (!level.isClientSide && on != state.getValue(LIT)) {
            level.setBlock(pos, state.setValue(LIT, on), Block.UPDATE_CLIENTS);
        }
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, @Nullable LivingEntity placer, ItemStack stack) {
        if (placer instanceof Player p && level.getBlockEntity(pos) instanceof EmitterBlockEntity be) {
            be.setOwner(p.getUUID());
        }
    }

    @Override
    public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
        if (state.getValue(LIT)) { // a ring spreading over the ground
            for (int i = 0; i < 3; i++) {
                double a = random.nextDouble() * Math.PI * 2;
                double r = 0.4 + random.nextDouble() * 2.5;
                level.addParticle(DUST, pos.getX() + 0.5 + Math.cos(a) * r, pos.getY() + 0.9,
                        pos.getZ() + 0.5 + Math.sin(a) * r, 0, 0, 0);
            }
        }
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPE;
    }

    @Override
    protected RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new EmitterBlockEntity(pos, state);
    }

    /** The field's radius. */
    static double radius() {
        return SontaranData.settings().emitterRadius();
    }
}
