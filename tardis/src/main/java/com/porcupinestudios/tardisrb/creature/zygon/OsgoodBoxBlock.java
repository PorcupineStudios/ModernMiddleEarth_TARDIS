package com.porcupinestudios.tardisrb.creature.zygon;

import com.mojang.serialization.MapCodec;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * An Osgood box, red or blue. Open it and there are two buttons, TRUTH and CONSEQUENCES, and nothing says what either
 * does; which is which is settled when the box is put down. Or close both boxes with a commander watching, and there is
 * a treaty.
 */
public class OsgoodBoxBlock extends BaseEntityBlock {
    /** What pressing a button does. */
    enum Outcome { UNMASK, STABILISE, PURGE, DETONATE }

    /** The two boxes and what each might do. */
    enum Kind {
        RED(Outcome.PURGE, Outcome.DETONATE), BLUE(Outcome.UNMASK, Outcome.STABILISE);

        final Outcome one;
        final Outcome other;

        Kind(Outcome one, Outcome other) {
            this.one = one;
            this.other = other;
        }
    }

    public static final DirectionProperty FACING = HorizontalDirectionalBlock.FACING;
    public static final BooleanProperty OPEN = BlockStateProperties.OPEN;
    private static final VoxelShape SHUT_X = Block.box(4, 0, 2, 12, 7, 14);
    private static final VoxelShape SHUT_Z = Block.box(2, 0, 4, 14, 7, 12);

    private final Kind kind;

    public OsgoodBoxBlock(Kind kind, Properties properties) {
        super(properties);
        this.kind = kind;
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(OPEN, false));
    }

    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() {
        return simpleCodec(p -> new OsgoodBoxBlock(kind, p));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, OPEN);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite());
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, @Nullable LivingEntity placer, ItemStack stack) {
        if (!level.isClientSide && level.getBlockEntity(pos) instanceof OsgoodBoxBlockEntity box) {
            box.shuffle(level.random);
        }
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player,
            BlockHitResult hit) {
        if (!(level instanceof ServerLevel server) || !(level.getBlockEntity(pos) instanceof OsgoodBoxBlockEntity box)) {
            return InteractionResult.sidedSuccess(level.isClientSide);
        }
        if (!state.getValue(OPEN)) {
            level.setBlockAndUpdate(pos, state.setValue(OPEN, true));
            level.playSound(null, pos, SoundEvents.IRON_TRAPDOOR_OPEN, SoundSource.BLOCKS, 0.8f, 1.3f);
            player.displayClientMessage(Component.translatable("zygon.box.open"), true);
            box.opened();
            return InteractionResult.CONSUME;
        }
        if (player.isSecondaryUseActive()) {
            close(server, pos, state);
            return InteractionResult.CONSUME;
        }
        if (box.spent()) {
            player.displayClientMessage(Component.translatable("zygon.box.dead"), true);
            return InteractionResult.CONSUME;
        }
        press(server, pos, state, truth(state, pos, hit));
        return InteractionResult.CONSUME;
    }

    /** TRUTH is the button on the left as you face the box, CONSEQUENCES the one on the right. */
    private static boolean truth(BlockState state, BlockPos pos, BlockHitResult hit) {
        Vec3 off = hit.getLocation().subtract(Vec3.atCenterOf(pos));
        Direction left = state.getValue(FACING).getClockWise(); // the front faces the player: their left
        return off.x * left.getStepX() + off.z * left.getStepZ() > 0;
    }

    /** Presses a button. */
    void press(ServerLevel level, BlockPos pos, BlockState state, boolean truth) {
        if (!(level.getBlockEntity(pos) instanceof OsgoodBoxBlockEntity box) || box.spent()) {
            return;
        }
        box.spend();
        level.playSound(null, pos, SoundEvents.STONE_BUTTON_CLICK_ON, SoundSource.BLOCKS, 1, 0.7f);
        run(truth == box.swapped() ? kind.other : kind.one, level, pos);
    }

    private static void run(Outcome outcome, ServerLevel level, BlockPos pos) {
        ZygonWorld world = ZygonWorld.get(level.getServer());
        long now = ZygonWorld.now(level.getServer());
        String said = "zygon.box." + outcome.name().toLowerCase(java.util.Locale.ROOT);
        switch (outcome) {
            case UNMASK -> world.unmaskAll(now); // each Zygon drops its form within a second, or when it next loads
            case STABILISE -> world.makeFormsPermanent();
            case PURGE -> world.purge(now);
            case DETONATE -> {
                level.removeBlock(pos, false);
                Vec3 c = Vec3.atCenterOf(pos);
                level.explode(null, c.x, c.y, c.z, ZygonRules.get().boxes().explosion(), true,
                        Level.ExplosionInteraction.MOB); // MOB: breaks blocks only when mobGriefing is on
            }
        }
        level.getServer().getPlayerList().broadcastSystemMessage(Component.translatable(said), false);
    }

    /** Shuts the lid. If its partner nearby was opened and shut again too, and a commander is there, that is a treaty. */
    void close(ServerLevel level, BlockPos pos, BlockState state) {
        level.setBlockAndUpdate(pos, state.setValue(OPEN, false));
        level.playSound(null, pos, SoundEvents.IRON_TRAPDOOR_CLOSE, SoundSource.BLOCKS, 0.8f, 1.1f);
        ZygonRules.Boxes rules = ZygonRules.get().boxes();
        int r = (int) Math.ceil(rules.pairRadius());
        BlockPos partner = null;
        for (BlockPos p : BlockPos.betweenClosed(pos.offset(-r, -r, -r), pos.offset(r, r, r))) {
            if (level.getBlockState(p).getBlock() instanceof OsgoodBoxBlock b && b.kind != kind
                    && level.getBlockEntity(p) instanceof OsgoodBoxBlockEntity box && box.offered()
                    && !level.getBlockState(p).getValue(OPEN)) {
                partner = p.immutable();
                break;
            }
        }
        if (partner == null || !(level.getBlockEntity(pos) instanceof OsgoodBoxBlockEntity mine) || !mine.offered()) {
            return;
        }
        List<Zygon> leaders = level.getEntitiesOfClass(Zygon.class, new AABB(pos).inflate(rules.commanderRadius()),
                z -> z.isAlive() && z.casteData().leads());
        if (leaders.isEmpty()) {
            return;
        }
        ZygonWorld world = ZygonWorld.get(level.getServer());
        world.sign();
        mine.spend();
        ((OsgoodBoxBlockEntity) level.getBlockEntity(partner)).spend();
        for (Zygon z : level.getEntitiesOfClass(Zygon.class, new AABB(pos).inflate(48))) {
            if (leaders.contains(z)) {
                z.setSplinter(false); // whoever signs, keeps it
            }
            if (!z.splinter()) {
                z.setTarget(null);
                z.setLastHurtByMob(null);
            }
        }
        level.getServer().getPlayerList().broadcastSystemMessage(Component.translatable("zygon.treaty.signed"), false);
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, List<Component> lines, TooltipFlag flag) {
        lines.add(Component.translatable("zygon.box.tooltip").withStyle(net.minecraft.ChatFormatting.GRAY));
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new OsgoodBoxBlockEntity(pos, state);
    }

    @Override
    protected RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return state.getValue(FACING).getAxis() == Direction.Axis.X ? SHUT_X : SHUT_Z;
    }

    @Override
    protected BlockState rotate(BlockState state, Rotation rotation) {
        return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
    }
}
