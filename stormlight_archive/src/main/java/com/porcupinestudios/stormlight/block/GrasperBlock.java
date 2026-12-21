package com.porcupinestudios.stormlight.block;

import com.porcupinestudios.stormlight.entity.CreatureStats;
import com.porcupinestudios.stormlight.entity.Cremling;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.AABB;

/**
 * A grasper in its hole (canon, TWoK 57: a small tentacled creature that lives in a hole and eats cremlings). How it
 * hunts is our guess: the hole (drawn on whatever rock it sits on) opens in the ground; a cremling that walks over it or wanders within reach is snatched
 * down by a burst of tentacles, which hang out for a while after (EXTENDED) before drawing back in. Anything else that
 * steps on it gets its ankle grabbed: a nip and a moment held. Numbers: creature/grasper.json.
 */
public class GrasperBlock extends Block {
    private static final CreatureStats STATS = CreatureStats.load("grasper");
    public static final BooleanProperty EXTENDED = BooleanProperty.create("extended");

    public GrasperBlock(Properties props) {
        super(props.randomTicks());
        registerDefaultState(defaultBlockState().setValue(EXTENDED, false));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(EXTENDED);
    }

    private static final net.minecraft.world.phys.shapes.VoxelShape SHAPE = Block.box(1, 0, 1, 15, 1, 15);

    @Override
    protected net.minecraft.world.phys.shapes.VoxelShape getShape(BlockState state, net.minecraft.world.level.BlockGetter level,
                                                                 BlockPos pos, net.minecraft.world.phys.shapes.CollisionContext ctx) {
        return SHAPE;
    }

    @Override
    protected net.minecraft.world.phys.shapes.VoxelShape getCollisionShape(BlockState state, net.minecraft.world.level.BlockGetter level,
                                                                          BlockPos pos, net.minecraft.world.phys.shapes.CollisionContext ctx) {
        return net.minecraft.world.phys.shapes.Shapes.empty();
    }

    @Override
    protected boolean canSurvive(BlockState state, net.minecraft.world.level.LevelReader level, BlockPos pos) {
        return level.getBlockState(pos.below()).isFaceSturdy(level, pos.below(), net.minecraft.core.Direction.UP);
    }

    @Override
    protected BlockState updateShape(BlockState state, net.minecraft.core.Direction dir, BlockState neighbour,
                                     net.minecraft.world.level.LevelAccessor level, BlockPos pos, BlockPos neighbourPos) {
        return dir == net.minecraft.core.Direction.DOWN && !canSurvive(state, level, pos)
                ? net.minecraft.world.level.block.Blocks.AIR.defaultBlockState()
                : super.updateShape(state, dir, neighbour, level, pos, neighbourPos);
    }

    /** Anything walking over the hole (not sneaking) is struck. */
    @Override
    protected void entityInside(BlockState state, Level level, BlockPos pos, Entity entity) {
        if (level instanceof ServerLevel sl && !state.getValue(EXTENDED) && entity instanceof LivingEntity living
                && !entity.isSteppingCarefully()) {
            strike(sl, pos, living);
        }
    }

    /** A cremling within reach on a random tick is taken too. */
    @Override
    protected void randomTick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        if (state.getValue(EXTENDED)) {
            return;
        }
        double r = STATS.get("reach");
        level.getEntitiesOfClass(Cremling.class, new AABB(pos).inflate(r, 0.5, r)).stream().findFirst()
                .ifPresent(c -> strike(level, pos, c));
    }

    /** Lashes out of the hole at {@code target}: a cremling is eaten, anything else nipped and held. Whether it struck. */
    public static boolean strike(ServerLevel level, BlockPos pos, LivingEntity target) {
        BlockState state = level.getBlockState(pos);
        if (!(state.getBlock() instanceof GrasperBlock) || state.getValue(EXTENDED)) {
            return false;
        }
        level.setBlock(pos, state.setValue(EXTENDED, true), Block.UPDATE_ALL);
        level.scheduleTick(pos, state.getBlock(), (int) STATS.get("hold_ticks"));
        level.playSound(null, pos, SoundEvents.SLIME_ATTACK, SoundSource.BLOCKS, 0.7f, 1.6f);
        level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, state), pos.getX() + 0.5, pos.getY() + 0.1,
                pos.getZ() + 0.5, 8, 0.25, 0.05, 0.25, 0.05);
        if (target instanceof Cremling) {
            target.kill();
        } else {
            target.hurt(level.damageSources().generic(), (float) STATS.get("nip_damage"));
            target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, (int) STATS.get("hold_ticks"),
                    (int) STATS.get("hold_strength")));
        }
        return true;
    }

    /** The tentacles draw back in. */
    @Override
    protected void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        if (state.getValue(EXTENDED)) {
            level.setBlock(pos, state.setValue(EXTENDED, false), Block.UPDATE_ALL);
        }
    }
}
