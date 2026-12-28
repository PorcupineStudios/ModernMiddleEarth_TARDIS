package com.porcupinestudios.tardisrb.wiring;

import com.mojang.serialization.MapCodec;
import com.porcupinestudios.ringbearer.api.logic.LogicTuning;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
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
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * A console you fit controls on ({@link Control}), in 4 x 2 slots with a clear gap round each. Mix them as you like: a
 * control is one line whatever its size, and the 8 slots are the 8 lines a console may hold ({@link LogicTuning#lines}),
 * so it can never need more than a bus carries. Consoles placed side by side join, up to {@link LogicTuning#joined}, and one
 * bus on any of them reaches all. Sneak while placing to keep it apart.
 */
public final class DeskBlock extends BaseEntityBlock {
    public static final MapCodec<DeskBlock> CODEC = simpleCodec(p -> new DeskBlock(p, Shape.DESK));
    /** The way its front faces. */
    public static final DirectionProperty FACING = HorizontalDirectionalBlock.FACING;
    /** Joined to the console on its left or right, as the player at its front sees it. */
    public static final BooleanProperty LEFT = BooleanProperty.create("left");
    public static final BooleanProperty RIGHT = BooleanProperty.create("right");

    public static final int COLUMNS = 4;
    public static final int ROWS = 2;
    /** From one slot to the next, in pixels, across and down, and how far the first row is from the top of the surface. */
    public static final double WIDE = 4;
    public static final double HIGH = 6.25;
    /** The bare edge round every slot, so that no two controls ever touch. */
    public static final double GAP = 0.6;
    public static final double TOP = 1;

    /**
     * Where the surface is, in pixels: its far edge ({@code depth} from the front of the block, {@code height} up) and
     * its near one. Controls lie on the line between them.
     */
    public enum Shape {
        /** Sloped toward the player. */
        DESK(15, 14.8, 1, 9),
        /** Level, like a table. */
        TABLE(15, 13, 1, 13),
        /** Hung on a wall. */
        WALL(11, 15, 11, 1);

        final double farDepth;
        final double farHeight;
        final double nearDepth;
        final double nearHeight;

        Shape(double farDepth, double farHeight, double nearDepth, double nearHeight) {
            this.farDepth = farDepth;
            this.farHeight = farHeight;
            this.nearDepth = nearDepth;
            this.nearHeight = nearHeight;
        }

        /** From the far edge to the near one, in pixels. */
        public double length() {
            return Math.hypot(farDepth - nearDepth, farHeight - nearHeight);
        }

        /** The way down the surface toward the player: how much depth it loses and height it gains, per pixel. */
        double[] down() {
            return new double[] {(nearDepth - farDepth) / length(), (nearHeight - farHeight) / length()};
        }

        public boolean stands() {
            return this != WALL;
        }
    }

    private final Shape shape;

    public DeskBlock(Properties p, Shape shape) {
        super(p);
        this.shape = shape;
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(LEFT, false)
                .setValue(RIGHT, false));
    }

    public Shape shape() {
        return shape;
    }

    public int lines() {
        return LogicTuning.get().lines(BuiltInRegistries.BLOCK.getKey(this));
    }

    /** Toward the right of someone at its front. */
    public static Direction right(BlockState s) {
        return s.getValue(FACING).getCounterClockWise();
    }

    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) {
        b.add(FACING, LEFT, RIGHT);
    }

    @Override
    protected RenderShape getRenderShape(BlockState s) {
        return RenderShape.MODEL;
    }

    // ------------------------------------------------------------------ the surface

    /** A point on the surface, {@code x} and {@code y} pixels from its top left and {@code out} off it, in the block. */
    public static Vec3 point(BlockState s, double x, double y, double out) {
        Shape f = ((DeskBlock) s.getBlock()).shape;
        double[] d = f.down();
        double depth = f.farDepth + d[0] * y + d[1] * out;
        double height = f.farHeight + d[1] * y - d[0] * out;
        Vec3 right = Vec3.atLowerCornerOf(right(s).getNormal());
        Vec3 back = Vec3.atLowerCornerOf(s.getValue(FACING).getOpposite().getNormal());
        return new Vec3(0.5, height / 16, 0.5).add(right.scale((x - 8) / 16)).add(back.scale((depth - 8) / 16));
    }

    /** The other way round: where on the surface a point of the block is, in pixels. */
    public static double[] square(BlockState s, Vec3 at) {
        Vec3 zero = point(s, 0, 0, 0);
        Vec3 d = at.subtract(zero).scale(16);
        return new double[] {d.dot(point(s, 1, 0, 0).subtract(zero).scale(16)),
            d.dot(point(s, 0, 1, 0).subtract(zero).scale(16)) - TOP};
    }

    private static VoxelShape turned(Direction f, double x0, double y0, double d0, double x1, double y1, double d1) {
        return switch (f) {
            case NORTH -> box(x0, y0, d0, x1, y1, d1);
            case SOUTH -> box(x0, y0, 16 - d1, x1, y1, 16 - d0);
            case WEST -> box(d0, y0, x0, d1, y1, x1);
            default -> box(16 - d1, y0, x0, 16 - d0, y1, x1);
        };
    }

    private final java.util.Map<Direction, VoxelShape> shapes = new java.util.EnumMap<>(Direction.class);

    @Override
    protected VoxelShape getShape(BlockState s, BlockGetter level, BlockPos pos, CollisionContext c) {
        synchronized (shapes) {
            return shapes.computeIfAbsent(s.getValue(FACING), this::outline);
        }
    }

    private VoxelShape outline(Direction f) {
        return switch (shape) {
            case WALL -> turned(f, 0, 1, 11, 16, 15, 16);
            case TABLE -> turned(f, 0, 0, 1, 16, 13, 15);
            case DESK -> {
                // a pixel a step, so that a click lands where the slope is
                VoxelShape v = turned(f, 0, 0, 2, 16, 8, 15);
                for (int i = 0; i < 14; i++) {
                    v = Shapes.or(v, turned(f, 0, 7, 1 + i, 16, 9 + (i + 0.5) * 5.8 / 14, 2 + i));
                }
                yield v.optimize();
            }
        };
    }

    // ------------------------------------------------------------------ standing side by side

    /** The consoles joined to the one here, itself included, from left to right. */
    public static List<BlockPos> row(BlockGetter level, BlockPos pos) {
        List<BlockPos> out = new ArrayList<>(List.of(pos));
        BlockState s = level.getBlockState(pos);
        if (!(s.getBlock() instanceof DeskBlock)) {
            return out;
        }
        for (boolean left : new boolean[] {true, false}) {
            BlockPos at = pos;
            BlockState now = s;
            while (now.getValue(left ? LEFT : RIGHT) && out.size() < 16) {
                at = at.relative(right(s), left ? -1 : 1);
                now = level.getBlockState(at);
                if (!(now.getBlock() instanceof DeskBlock)) {
                    break;
                }
                out.add(left ? 0 : out.size(), at);
            }
        }
        return out;
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext c) {
        BlockState s = defaultBlockState().setValue(FACING, c.getHorizontalDirection().getOpposite());
        if (c.getPlayer() != null && c.getPlayer().isSecondaryUseActive()) {
            return s;
        }
        int size = 1;
        for (boolean left : new boolean[] {true, false}) {
            BlockPos beside = c.getClickedPos().relative(right(s), left ? -1 : 1);
            BlockState n = c.getLevel().getBlockState(beside);
            if (n.getBlock() instanceof DeskBlock d && d.shape.stands() == shape.stands()
                    && n.getValue(FACING) == s.getValue(FACING)) {
                int more = row(c.getLevel(), beside).size();
                if (size + more <= LogicTuning.get().joined()) {
                    size += more;
                    s = s.setValue(left ? LEFT : RIGHT, true);
                }
            }
        }
        return s;
    }

    @Override
    protected void onPlace(BlockState s, Level level, BlockPos pos, BlockState old, boolean moved) {
        super.onPlace(s, level, pos, old, moved);
        if (!old.is(this) && !level.isClientSide) {
            join(s, level, pos, true);
            refresh(level, pos);
        }
    }

    /** Tells the consoles on either side that this one joined them, or left. */
    private static void join(BlockState s, Level level, BlockPos pos, boolean here) {
        for (boolean left : new boolean[] {true, false}) {
            BlockPos beside = pos.relative(right(s), left ? -1 : 1);
            BlockState n = level.getBlockState(beside);
            if (s.getValue(left ? LEFT : RIGHT) && n.getBlock() instanceof DeskBlock) {
                level.setBlock(beside, n.setValue(left ? RIGHT : LEFT, here), Block.UPDATE_ALL);
            }
        }
    }

    static void refresh(Level level, BlockPos pos) {
        if (level instanceof ServerLevel server) {
            WireNet.get(server).refresh(server, pos);
        }
    }

    @Override
    protected void onRemove(BlockState s, Level level, BlockPos pos, BlockState next, boolean moved) {
        boolean gone = !s.is(next.getBlock());
        if (gone && !level.isClientSide) {
            if (level.getBlockEntity(pos) instanceof DeskBlockEntity be) {
                be.drop();
            }
            join(s, level, pos, false);
        }
        super.onRemove(s, level, pos, next, moved);
    }

    @Override
    protected BlockState rotate(BlockState s, Rotation r) {
        return s.setValue(FACING, r.rotate(s.getValue(FACING)));
    }

    // ------------------------------------------------------------------ using

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState s, Level level, BlockPos pos, Player player,
            InteractionHand hand, BlockHitResult hit) {
        return WireSpoolItem.tool(stack) || stack.getItem() instanceof ControlItem
                || stack.getItem() instanceof net.minecraft.world.item.BlockItem b && b.getBlock() instanceof DeskBlock
                ? ItemInteractionResult.SKIP_DEFAULT_BLOCK_INTERACTION
                : ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState s, Level level, BlockPos pos, Player player,
            BlockHitResult hit) {
        if (!(level.getBlockEntity(pos) instanceof DeskBlockEntity be)) {
            return InteractionResult.PASS;
        }
        double[] at = square(s, hit.getLocation().subtract(Vec3.atLowerCornerOf(pos)));
        DeskBlockEntity.Fitted f = be.at(at[0], at[1]);
        if (f == null) {
            // a bare place on it: open the whole console
            if (player instanceof net.minecraft.server.level.ServerPlayer sp && player.mayBuild()) {
                com.porcupinestudios.tardisrb.net.WiringNet.openControl(sp, pos, -1);
            }
        } else if (!level.isClientSide) {
            be.use(player, f, at);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    /** A button comes up again, or what indicators show is sent on. */
    @Override
    protected void tick(BlockState s, ServerLevel level, BlockPos pos, RandomSource random) {
        if (level.getBlockEntity(pos) instanceof DeskBlockEntity be) {
            be.tick();
        }
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState s) {
        return new DeskBlockEntity(pos, s);
    }
}
