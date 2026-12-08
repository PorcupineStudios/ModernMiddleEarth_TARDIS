package com.porcupinestudios.lotrport.content.goblin;

import com.porcupinestudios.lotrport.LotrPort;
import java.util.List;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * Goblin Town's own blocks (2026-11-26, Aaron: scrappy wood scaffolding, single wooden posts, tied in by contrast and
 * hue). Hand-registered; textures, models, loot and recipes are drawn and written by {@code converter/goblin_blocks.py}
 * from one palette (weathered warm browns, beige rope, dark iron), lang in {@code colonies.py UI_EN}, mining tags in
 * {@code tags.py HAND}.
 */
public final class GoblinBlocks {
    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(LotrPort.MOD_ID);
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(LotrPort.MOD_ID);

    private static BlockBehaviour.Properties wood() {
        return BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_BROWN).strength(2f, 3f).sound(SoundType.WOOD)
                .ignitedByLava();
    }

    public static final DeferredBlock<Block> GOBLIN_PLANKS = BLOCKS.register("goblin_planks", () -> new Block(wood()));
    public static final DeferredBlock<SlabBlock> GOBLIN_PLANK_SLAB = BLOCKS.register("goblin_plank_slab",
            () -> new SlabBlock(wood()));
    public static final DeferredBlock<StairBlock> GOBLIN_PLANK_STAIRS = BLOCKS.register("goblin_plank_stairs",
            () -> new StairBlock(GOBLIN_PLANKS.get().defaultBlockState(), wood()));
    public static final DeferredBlock<LashedPostBlock> LASHED_POST = BLOCKS.register("lashed_post",
            () -> new LashedPostBlock(wood().noOcclusion()));
    public static final DeferredBlock<Block> GOBLIN_SCAFFOLD = BLOCKS.register("goblin_scaffold",
            () -> new Block(wood().noOcclusion().isViewBlocking((s, l, p) -> false)));
    public static final DeferredBlock<RopeBridgeBlock> ROPE_BRIDGE = BLOCKS.register("rope_bridge",
            () -> new RopeBridgeBlock(wood().strength(1f, 1f).noOcclusion()));
    public static final DeferredBlock<RopeRailBlock> ROPE_RAIL = BLOCKS.register("rope_rail",
            () -> new RopeRailBlock(BlockBehaviour.Properties.of().mapColor(MapColor.SAND).strength(0.5f)
                    .sound(SoundType.WOOL).noOcclusion().ignitedByLava()));
    public static final DeferredBlock<Block> GOBLIN_CAGE = BLOCKS.register("goblin_cage",
            () -> new Block(BlockBehaviour.Properties.of().mapColor(MapColor.METAL).strength(4f, 6f)
                    .sound(SoundType.CHAIN).requiresCorrectToolForDrops().noOcclusion()
                    .isViewBlocking((s, l, p) -> false)));
    public static final DeferredBlock<BrazierBlock> GOBLIN_BRAZIER = BLOCKS.register("goblin_brazier",
            () -> new BrazierBlock(BlockBehaviour.Properties.of().mapColor(MapColor.METAL).strength(3f, 6f)
                    .sound(SoundType.LANTERN).requiresCorrectToolForDrops().noOcclusion().lightLevel(s -> 15)));
    public static final DeferredBlock<GoblinStrawBlock> GOBLIN_STRAW = BLOCKS.register("goblin_straw",
            () -> new GoblinStrawBlock(BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_YELLOW).strength(0.5f)
                    .sound(SoundType.GRASS).ignitedByLava()));
    public static final DeferredBlock<PorchFloorBlock> PORCH_FLOOR = BLOCKS.register("porch_floor",
            () -> new PorchFloorBlock(BlockBehaviour.Properties.of().mapColor(MapColor.STONE).strength(1.2f, 3f)
                    .sound(SoundType.GRAVEL)));

    private static final List<DeferredBlock<? extends Block>> ALL = List.of(GOBLIN_PLANKS, GOBLIN_PLANK_SLAB,
            GOBLIN_PLANK_STAIRS, LASHED_POST, GOBLIN_SCAFFOLD, ROPE_BRIDGE, ROPE_RAIL, GOBLIN_CAGE, GOBLIN_BRAZIER,
            GOBLIN_STRAW, PORCH_FLOOR);
    private static final List<DeferredItem<BlockItem>> ITEMS_ALL = ALL.stream()
            .map(b -> ITEMS.registerSimpleBlockItem(b)).toList();

    private static final ResourceKey<CreativeModeTab> TAB = ResourceKey.create(Registries.CREATIVE_MODE_TAB,
            ResourceLocation.fromNamespaceAndPath(LotrPort.MOD_ID, "blocks"));

    private GoblinBlocks() {}

    public static void register(IEventBus modBus) {
        BLOCKS.register(modBus);
        ITEMS.register(modBus);
        modBus.addListener(GoblinBlocks::tabs);
    }

    private static void tabs(BuildCreativeModeTabContentsEvent event) {
        if (event.getTabKey().equals(TAB)) {
            for (Supplier<? extends Item> i : ITEMS_ALL) {
                event.accept(i.get());
            }
        }
    }

    /**
     * A thin post with rope lashings; stands, or lies as a beam (axis like a log). Standing, it reaches a rope out to
     * each rope rail tied on to it, as a fence post reaches out to its neighbours (issue #168: the rail's rope ended
     * at its own block's edge, short of the thin post): {@link #NORTH} etc. say at which height ({@link Rope}), the
     * rail's rope height being either low (a rail in the post's block row) or high (a raised rail). Lying, the post
     * runs to the block's edge itself and needs none.
     */
    public static final class LashedPostBlock extends RotatedPillarBlock {
        private static final VoxelShape Y = Block.box(5, 0, 5, 11, 16, 11);
        private static final VoxelShape X = Block.box(0, 5, 5, 16, 11, 11);
        private static final VoxelShape Z = Block.box(5, 5, 0, 11, 11, 16);
        public static final EnumProperty<Rope> NORTH = EnumProperty.create("north", Rope.class);
        public static final EnumProperty<Rope> EAST = EnumProperty.create("east", Rope.class);
        public static final EnumProperty<Rope> SOUTH = EnumProperty.create("south", Rope.class);
        public static final EnumProperty<Rope> WEST = EnumProperty.create("west", Rope.class);

        /** A rope out of a standing post's side: none, at a low rail's height, or at a raised rail's. */
        public enum Rope implements net.minecraft.util.StringRepresentable {
            NONE, LOW, HIGH;

            @Override
            public String getSerializedName() {
                return name().toLowerCase(java.util.Locale.ROOT);
            }
        }

        public LashedPostBlock(BlockBehaviour.Properties p) {
            super(p);
            registerDefaultState(defaultBlockState().setValue(NORTH, Rope.NONE).setValue(EAST, Rope.NONE)
                    .setValue(SOUTH, Rope.NONE).setValue(WEST, Rope.NONE));
        }

        public static EnumProperty<Rope> side(Direction d) {
            return switch (d) {
                case NORTH -> NORTH;
                case EAST -> EAST;
                case SOUTH -> SOUTH;
                default -> WEST;
            };
        }

        @Override
        protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) {
            super.createBlockStateDefinition(b);
            b.add(NORTH, EAST, SOUTH, WEST);
        }

        /** The rope a standing post at pos reaches toward d: to a rail there that ties on to it, at its height. */
        public static Rope rope(BlockGetter level, BlockPos pos, Direction d) {
            BlockPos n = pos.relative(d);
            int low = 2 * pos.getY();
            for (BlockPos at : new BlockPos[] {n, n.below()}) {
                BlockState o = level.getBlockState(at);
                if (!(o.getBlock() instanceof RopeRailBlock)) {
                    continue;
                }
                // the rail as its neighbours make it, not as stored: worldgen post-processing may reach the post
                // before the rail (arms and ramp not worked out yet), and the post must not miss it
                o = RopeRailBlock.connected(o, level, at);
                int h;
                if (o.getValue(RopeRailBlock.SLOPE) == RopeSlope.FLAT) {
                    if (!at.equals(n) || !o.getValue(RopeRailBlock.arm(d.getOpposite()))) {
                        continue;
                    }
                    h = low + (o.getValue(RopeRailBlock.HALF) == Half.TOP ? 1 : 0);
                } else if (o.getValue(RopeRailBlock.AXIS) == d.getAxis()) {
                    h = RopeSlope.edge(o, at, d.getOpposite());
                } else {
                    continue;
                }
                if (h == low) {
                    return Rope.LOW;
                }
                if (h == low + 1) {
                    return Rope.HIGH;
                }
            }
            return Rope.NONE;
        }

        /** The post as its neighbours make it: ropes out to its rails while it stands, none lying. */
        public static BlockState roped(BlockState s, BlockGetter level, BlockPos pos) {
            boolean standing = s.getValue(AXIS) == Direction.Axis.Y;
            for (Direction d : Direction.Plane.HORIZONTAL) {
                s = s.setValue(side(d), standing ? rope(level, pos, d) : Rope.NONE);
            }
            return s;
        }

        @Override
        public BlockState getStateForPlacement(BlockPlaceContext ctx) {
            BlockState s = super.getStateForPlacement(ctx);
            return s == null ? null : roped(s, ctx.getLevel(), ctx.getClickedPos());
        }

        @Override
        protected BlockState updateShape(BlockState s, Direction d, BlockState n, LevelAccessor level, BlockPos pos,
                                         BlockPos np) {
            return d.getAxis().isHorizontal() ? roped(s, level, pos) : s;
        }

        @Override
        protected BlockState rotate(BlockState s, net.minecraft.world.level.block.Rotation r) {
            BlockState t = super.rotate(s, r);
            for (Direction d : Direction.Plane.HORIZONTAL) {
                t = t.setValue(side(r.rotate(d)), s.getValue(side(d)));
            }
            return t;
        }

        @Override
        protected BlockState mirror(BlockState s, net.minecraft.world.level.block.Mirror m) {
            BlockState t = s;
            for (Direction d : Direction.Plane.HORIZONTAL) {
                t = t.setValue(side(m.mirror(d)), s.getValue(side(d)));
            }
            return t;
        }

        @Override
        protected VoxelShape getShape(BlockState s, BlockGetter l, BlockPos p, CollisionContext c) {
            return switch (s.getValue(AXIS)) {
                case X -> X;
                case Z -> Z;
                default -> Y;
            };
        }
    }

    /**
     * A rope bridge's slatted deck, 3 pixels thick, low or raised half a block, and flat or a ramp up to a neighbour
     * half a block higher along its axis ({@link RopeSlope}), so a sagging bridge is one continuous walk.
     */
    public static final class RopeBridgeBlock extends Block {
        public static final EnumProperty<Direction.Axis> AXIS = BlockStateProperties.HORIZONTAL_AXIS;
        public static final EnumProperty<Half> HALF = BlockStateProperties.HALF;
        public static final EnumProperty<RopeSlope> SLOPE = RopeSlope.SLOPE;
        private static final VoxelShape BOTTOM = Block.box(0, 0, 0, 16, 3, 16);
        private static final VoxelShape TOP = Block.box(0, 8, 0, 16, 11, 16);

        public RopeBridgeBlock(BlockBehaviour.Properties p) {
            super(p);
            registerDefaultState(stateDefinition.any().setValue(AXIS, Direction.Axis.Z).setValue(HALF, Half.BOTTOM)
                    .setValue(SLOPE, RopeSlope.FLAT));
        }

        @Override
        protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) {
            b.add(AXIS, HALF, SLOPE);
        }

        @Override
        public BlockState getStateForPlacement(BlockPlaceContext ctx) {
            Direction face = ctx.getClickedFace();
            double y = ctx.getClickLocation().y - ctx.getClickedPos().getY();
            boolean top = face == Direction.DOWN || (face != Direction.UP && y > 0.5);
            BlockState s = defaultBlockState().setValue(AXIS, ctx.getHorizontalDirection().getAxis())
                    .setValue(HALF, top ? Half.TOP : Half.BOTTOM);
            return RopeSlope.shaped(s, ctx.getLevel(), ctx.getClickedPos());
        }

        @Override
        protected BlockState updateShape(BlockState s, Direction d, BlockState n, LevelAccessor level, BlockPos pos,
                                         BlockPos np) {
            return d.getAxis() == s.getValue(AXIS) ? RopeSlope.shaped(s, level, pos) : s;
        }

        @Override
        protected void onPlace(BlockState s, Level level, BlockPos pos, BlockState old, boolean moving) {
            RopeSlope.reshapeBelow(level, pos, this);
        }

        @Override
        protected void onRemove(BlockState s, Level level, BlockPos pos, BlockState now, boolean moving) {
            super.onRemove(s, level, pos, now, moving);
            if (now.getBlock() != this) {
                RopeSlope.reshapeBelow(level, pos, this);
            }
        }

        @Override
        protected VoxelShape getShape(BlockState s, BlockGetter l, BlockPos p, CollisionContext c) {
            RopeSlope slope = s.getValue(SLOPE);
            int y0 = s.getValue(HALF) == Half.TOP ? 8 : 0;
            if (slope == RopeSlope.FLAT) {
                return y0 == 8 ? TOP : BOTTOM;
            }
            // a ramp, as two treads (4 pixels apart, under the step-up height)
            Direction.Axis axis = s.getValue(AXIS);
            return RopeSlope.or(RopeSlope.box(axis, slope, 0, 8, 0, 16, y0, y0 + 7),
                    RopeSlope.box(axis, slope, 8, 16, 0, 16, y0 + 4, y0 + 11));
        }
    }

    /**
     * A rope handrail, 8 pixels over a rope bridge's deck (or 10 over a floor), low or raised half a block over a
     * raised deck. Flat, it joins its neighbours as a fence does (issue #143, and Aaron 2026-12-01: rope and poles
     * need fence logic): an arm toward every side that holds another rail at its height (any axis, or a ramp whose end
     * meets it), a lashed post (the pole a rope is tied to), a fence, wall or gate, or a solid face (tied off on the
     * rock); a rail with no arm is a plain line along its axis. A ramp ({@link RopeSlope}) follows the deck under it
     * and keeps only its line. Which arms a rail has is worked out from its neighbours alone ({@link #connected}), on
     * placement, on every neighbour change and, for generated rails, by the chunk's post-processing
     * ({@code DelveFeature} marks them), so a rail never depends on the order its neighbours were placed in.
     */
    public static final class RopeRailBlock extends Block {
        public static final EnumProperty<Direction.Axis> AXIS = BlockStateProperties.HORIZONTAL_AXIS;
        public static final EnumProperty<Half> HALF = BlockStateProperties.HALF;
        public static final EnumProperty<RopeSlope> SLOPE = RopeSlope.SLOPE;
        public static final BooleanProperty NORTH = BlockStateProperties.NORTH;
        public static final BooleanProperty EAST = BlockStateProperties.EAST;
        public static final BooleanProperty SOUTH = BlockStateProperties.SOUTH;
        public static final BooleanProperty WEST = BlockStateProperties.WEST;
        private static final VoxelShape WALL_Z = Block.box(7, 0, 0, 9, 24, 16);
        private static final VoxelShape WALL_X = Block.box(0, 0, 7, 16, 24, 9);
        private static final VoxelShape KNOT = Block.box(6.5, 0, 6.5, 9.5, 24, 9.5);

        public RopeRailBlock(BlockBehaviour.Properties p) {
            super(p);
            registerDefaultState(stateDefinition.any().setValue(AXIS, Direction.Axis.Z).setValue(HALF, Half.BOTTOM)
                    .setValue(SLOPE, RopeSlope.FLAT).setValue(NORTH, false).setValue(EAST, false)
                    .setValue(SOUTH, false).setValue(WEST, false));
        }

        public static BooleanProperty arm(Direction d) {
            return switch (d) {
                case NORTH -> NORTH;
                case EAST -> EAST;
                case SOUTH -> SOUTH;
                default -> WEST;
            };
        }

        /** Whether any arm is out. */
        public static boolean anyArm(BlockState s) {
            return s.getValue(NORTH) || s.getValue(EAST) || s.getValue(SOUTH) || s.getValue(WEST);
        }

        /**
         * Whether a flat rail at {@code pos} (at height {@code half}) ties on toward {@code d}: what a fence would join
         * (fences, walls, gates, solid faces), plus a rail at its height, a ramp whose end comes to its height, or a
         * lashed post standing, or lying end-on toward it.
         */
        public static boolean connects(BlockGetter level, BlockPos pos, Half half, Direction d) {
            BlockPos n = pos.relative(d);
            BlockState o = level.getBlockState(n);
            int here = 2 * pos.getY() + (half == Half.TOP ? 1 : 0);
            if (o.getBlock() instanceof RopeRailBlock) {
                if (o.getValue(SLOPE) == RopeSlope.FLAT) {
                    return o.getValue(HALF) == half;
                }
                return o.getValue(AXIS) == d.getAxis() && RopeSlope.edge(o, n, d.getOpposite()) == here;
            }
            // a ramp one down whose high end comes up to this rail
            BlockState below = level.getBlockState(n.below());
            if (below.getBlock() instanceof RopeRailBlock && below.getValue(SLOPE) != RopeSlope.FLAT
                    && below.getValue(AXIS) == d.getAxis()
                    && RopeSlope.edge(below, n.below(), d.getOpposite()) == here) {
                return true;
            }
            if (o.getBlock() instanceof LashedPostBlock) {
                Direction.Axis a = o.getValue(RotatedPillarBlock.AXIS);
                return a == Direction.Axis.Y || a == d.getAxis();
            }
            if (o.is(net.minecraft.tags.BlockTags.FENCES) || o.is(net.minecraft.tags.BlockTags.WALLS)
                    || o.getBlock() instanceof net.minecraft.world.level.block.FenceGateBlock) {
                return true;
            }
            return !Block.isExceptionForConnection(o) && o.isFaceSturdy(level, n, d.getOpposite());
        }

        /**
         * The rail at pos as its neighbours make it: its ramp (along its axis), then, if flat, its arms, and its axis
         * turned to the arms when they all lie along one axis (a lone rail keeps the axis it was placed with).
         */
        public static BlockState connected(BlockState s, BlockGetter level, BlockPos pos) {
            s = RopeSlope.shaped(s, level, pos);
            boolean flat = s.getValue(SLOPE) == RopeSlope.FLAT;
            boolean x = false;
            boolean z = false;
            for (Direction d : Direction.Plane.HORIZONTAL) {
                boolean c = flat && connects(level, pos, s.getValue(HALF), d);
                s = s.setValue(arm(d), c);
                if (c) {
                    x |= d.getAxis() == Direction.Axis.X;
                    z |= d.getAxis() == Direction.Axis.Z;
                }
            }
            if (x != z) {
                Direction.Axis axis = x ? Direction.Axis.X : Direction.Axis.Z;
                if (axis != s.getValue(AXIS)) {
                    // turned: its ramp is along the other axis now (still flat, or it wouldn't have arms)
                    s = s.setValue(AXIS, axis);
                }
            }
            return s;
        }

        @Override
        protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) {
            b.add(AXIS, HALF, SLOPE, NORTH, EAST, SOUTH, WEST);
        }

        @Override
        public BlockState getStateForPlacement(BlockPlaceContext ctx) {
            Direction face = ctx.getClickedFace();
            double y = ctx.getClickLocation().y - ctx.getClickedPos().getY();
            boolean top = face == Direction.DOWN || (face != Direction.UP && y > 0.5);
            BlockState s = defaultBlockState().setValue(AXIS, ctx.getHorizontalDirection().getAxis())
                    .setValue(HALF, top ? Half.TOP : Half.BOTTOM);
            return connected(s, ctx.getLevel(), ctx.getClickedPos());
        }

        @Override
        protected BlockState updateShape(BlockState s, Direction d, BlockState n, LevelAccessor level, BlockPos pos,
                                         BlockPos np) {
            return d.getAxis().isHorizontal() ? connected(s, level, pos) : s;
        }

        private static VoxelShape armBox(Direction d, double y0, double y1) {
            return switch (d) {
                case NORTH -> Block.box(6.5, y0, 0, 9.5, y1, 9.5);
                case SOUTH -> Block.box(6.5, y0, 6.5, 9.5, y1, 16);
                case EAST -> Block.box(6.5, y0, 6.5, 16, y1, 9.5);
                default -> Block.box(0, y0, 6.5, 9.5, y1, 9.5);
            };
        }

        @Override
        protected void onPlace(BlockState s, Level level, BlockPos pos, BlockState old, boolean moving) {
            RopeSlope.reshapeBelow(level, pos, this);
            reshapeAbove(level, pos);
        }

        @Override
        protected void onRemove(BlockState s, Level level, BlockPos pos, BlockState now, boolean moving) {
            super.onRemove(s, level, pos, now, moving);
            if (now.getBlock() != this) {
                RopeSlope.reshapeBelow(level, pos, this);
                reshapeAbove(level, pos);
            }
        }

        /** Rails one up diagonally may tie on to this one's ramp end, but aren't told when it changes. */
        private void reshapeAbove(Level level, BlockPos pos) {
            for (Direction d : Direction.Plane.HORIZONTAL) {
                BlockPos n = pos.relative(d).above();
                BlockState o = level.getBlockState(n);
                if (o.getBlock() == this) {
                    BlockState c = connected(o, level, n);
                    if (c != o) {
                        level.setBlock(n, c, Block.UPDATE_ALL);
                    }
                }
            }
        }

        @Override
        protected VoxelShape getShape(BlockState s, BlockGetter l, BlockPos p, CollisionContext c) {
            Direction.Axis axis = s.getValue(AXIS);
            RopeSlope slope = s.getValue(SLOPE);
            int y0 = s.getValue(HALF) == Half.TOP ? 8 : 0;
            if (slope == RopeSlope.FLAT) {
                if (!anyArm(s)) {
                    return RopeSlope.box(axis, slope, 0, 16, 6.5, 9.5, y0 + 9.5, y0 + 12.5);
                }
                VoxelShape shape = Block.box(6.5, y0 + 9.5, 6.5, 9.5, y0 + 12.5, 9.5);
                for (Direction d : Direction.Plane.HORIZONTAL) {
                    if (s.getValue(arm(d))) {
                        shape = Shapes.or(shape, armBox(d, y0 + 9.5, y0 + 12.5));
                    }
                }
                return shape;
            }
            return RopeSlope.or(RopeSlope.box(axis, slope, 0, 8, 6.5, 9.5, y0 + 9.5, y0 + 16.5),
                    RopeSlope.box(axis, slope, 8, 16, 6.5, 9.5, y0 + 13.5, y0 + 20.5));
        }

        @Override
        protected VoxelShape getCollisionShape(BlockState s, BlockGetter l, BlockPos p, CollisionContext c) {
            if (s.getValue(SLOPE) != RopeSlope.FLAT || !anyArm(s)) {
                return s.getValue(AXIS) == Direction.Axis.X ? WALL_X : WALL_Z;
            }
            VoxelShape wall = KNOT;
            for (Direction d : Direction.Plane.HORIZONTAL) {
                if (s.getValue(arm(d))) {
                    wall = Shapes.or(wall, armBox(d, 0, 24));
                }
            }
            return wall;
        }
    }

    /** An iron fire bowl on legs: Goblin Town's light, orange against the grey rock. */
    public static final class BrazierBlock extends Block {
        private static final VoxelShape SHAPE = Block.box(2, 0, 2, 14, 9, 14);

        public BrazierBlock(BlockBehaviour.Properties p) {
            super(p);
        }

        @Override
        protected VoxelShape getShape(BlockState s, BlockGetter l, BlockPos p, CollisionContext c) {
            return SHAPE;
        }

        @Override
        public void stepOn(Level level, BlockPos pos, BlockState state, Entity entity) {
            if (!entity.fireImmune() && !entity.isSteppingCarefully()) {
                entity.igniteForSeconds(3);
            }
            super.stepOn(level, pos, state, entity);
        }
    }

    /** Filthy straw: nothing that lands on it is hurt (the landing at the bottom of the Front Porch's chute). */
    public static final class GoblinStrawBlock extends Block {
        public GoblinStrawBlock(BlockBehaviour.Properties p) {
            super(p);
        }

        @Override
        public void fallOn(Level level, BlockState state, BlockPos pos, Entity entity, float fallDistance) {
            entity.causeFallDamage(fallDistance, 0f, level.damageSources().fall());
        }
    }

    /**
     * The Front Porch's floor (and its decoys'): one block, the same everywhere. What is under it decides: over a drop
     * of at least {@code min_drop} it gives way when someone stays on it ({@link GoblinTraps}), on rock it never does,
     * so neither looking nor F3 tells a trap from a decoy. A redstone signal springs one over a drop, so players can
     * build their own (and drive one from Create). Its {@code look} is the rock it passes for (issue #144: a patch of
     * one plain block gave the trap away): the porch's floor is laid in the same mix as the rock round it, and a
     * decoy's the same, so the look still tells a trap from a decoy nothing. Crafted, it is the dusty floor.
     */
    public static final class PorchFloorBlock extends Block {
        public enum Look implements net.minecraft.util.StringRepresentable {
            DUSTY, STONE, GRAVEL, ANDESITE, TUFF, COBBLESTONE;

            @Override
            public String getSerializedName() {
                return name().toLowerCase(java.util.Locale.ROOT);
            }
        }

        public static final EnumProperty<Look> LOOK = EnumProperty.create("look", Look.class);

        public PorchFloorBlock(BlockBehaviour.Properties p) {
            super(p);
            registerDefaultState(stateDefinition.any().setValue(LOOK, Look.DUSTY));
        }

        @Override
        protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) {
            b.add(LOOK);
        }

        @Override
        protected void neighborChanged(BlockState state, Level level, BlockPos pos, Block block, BlockPos from,
                                       boolean moving) {
            super.neighborChanged(state, level, pos, block, from, moving);
            if (level instanceof ServerLevel server && level.hasNeighborSignal(pos)) {
                GoblinTraps.spring(server, pos, null);
            }
        }

        /**
         * The block a floor of this look passes for (stone, gravel...), or null for the dusty look, which is its own.
         * Jade shows the disguise (compat/jade), and pick-block gives it, so neither gives the trap away (Aaron
         * 2026-12-01: WAILA "breaks immersion by showing it's the goblin trap block").
         */
        public static BlockState disguise(BlockState state) {
            if (!(state.getBlock() instanceof PorchFloorBlock)) {
                return null;
            }
            return switch (state.getValue(LOOK)) {
                case STONE -> net.minecraft.world.level.block.Blocks.STONE.defaultBlockState();
                case GRAVEL -> net.minecraft.world.level.block.Blocks.GRAVEL.defaultBlockState();
                case ANDESITE -> net.minecraft.world.level.block.Blocks.ANDESITE.defaultBlockState();
                case TUFF -> net.minecraft.world.level.block.Blocks.TUFF.defaultBlockState();
                case COBBLESTONE -> net.minecraft.world.level.block.Blocks.COBBLESTONE.defaultBlockState();
                case DUSTY -> null;
            };
        }

        @Override
        public net.minecraft.world.item.ItemStack getCloneItemStack(net.minecraft.world.level.LevelReader level,
                                                                    BlockPos pos, BlockState state) {
            BlockState look = disguise(state);
            return look != null ? new net.minecraft.world.item.ItemStack(look.getBlock())
                    : super.getCloneItemStack(level, pos, state);
        }
    }
}
