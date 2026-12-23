package com.porcupinestudios.tardisrb.creature.teselecta;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * The panel of one {@link Part} of the machine: levers at the back, which whoever uses them takes hold of
 * ({@link Stations}), and a row or two of keys at the front, one small order each. The key pressed is the one looked at;
 * which keys a panel has, in rows from the far side to the near, is {@code controls.panels} in tuning.json.
 */
public class PanelBlock extends StationBlock {
    /** The part of the top the keys cover, in sixteenths, on a panel facing south. */
    static final double LEFT = 1;
    static final double RIGHT = 15;
    static final double FAR = 8;
    static final double NEAR = 15;

    /** How its levers stand: 0 at rest, 1 and 2 pulled one way or the other. */
    static final IntegerProperty POSE = IntegerProperty.create("pose", 0, 2);

    private static final Map<Direction, VoxelShape> SHAPES = Direction.Plane.HORIZONTAL.stream()
            .collect(Collectors.toUnmodifiableMap(d -> d, PanelBlock::shape));

    private final Part panel;

    public PanelBlock(Properties properties, Part panel) {
        super(properties, Block.box(0, 0, 0, 16, 12, 16), (p, v, held) -> { });
        this.panel = panel;
        registerDefaultState(defaultBlockState().setValue(POSE, 0));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(POSE);
    }

    /** The top, and over its far half the levers. */
    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPES.get(state.getValue(FACING));
    }

    private static VoxelShape shape(Direction front) {
        VoxelShape levers = switch (front) {
            case NORTH -> Block.box(1, 12, 9, 15, 16, 15);
            case EAST -> Block.box(1, 12, 1, 7, 16, 15);
            case WEST -> Block.box(9, 12, 1, 15, 16, 15);
            default -> Block.box(1, 12, 1, 15, 16, 7);
        };
        return Shapes.or(Block.box(0, 0, 0, 16, 12, 16), levers);
    }

    static void pose(Level level, BlockPos pos, int pose) {
        BlockState state = level.getBlockState(pos);
        if (state.getBlock() instanceof PanelBlock && state.getValue(POSE) != pose) {
            level.setBlock(pos, state.setValue(POSE, pose), Block.UPDATE_CLIENTS);
        }
    }

    public Part panel() {
        return panel;
    }

    /** The button at {@code hit}, or null. Both sides. */
    @Nullable
    private Controls.Act button(BlockState state, BlockPos pos, BlockHitResult hit) {
        List<List<String>> rows = TeselectaTuning.get().controls().panels().getOrDefault(panel.id(), List.of());
        Vec3 in = hit.getLocation().subtract(Vec3.atLowerCornerOf(pos)).subtract(0.5, 0, 0.5);
        Direction front = state.getValue(FACING);
        Direction right = front.getCounterClockWise(); // as seen by someone in front of it
        double x = (in.x * right.getStepX() + in.z * right.getStepZ() + 0.5) * 16;
        double z = (in.x * front.getStepX() + in.z * front.getStepZ() + 0.5) * 16;
        if (hit.getDirection() != Direction.UP || in.y > 0.8 || rows.isEmpty()
                || x < LEFT || x >= RIGHT || z < FAR || z >= NEAR) {
            return null;
        }
        List<String> row = rows.get((int) ((z - FAR) / (NEAR - FAR) * rows.size()));
        return row.isEmpty() ? null : Controls.Act.of(row.get((int) ((x - LEFT) / (RIGHT - LEFT) * row.size())));
    }

    /** What to call the button at {@code hit}; for the screen. */
    public Optional<Component> label(BlockState state, BlockPos pos, BlockHitResult hit) {
        return Optional.ofNullable(button(state, pos, hit)).map(a -> Component.translatable(a.key()));
    }

    @Override
    protected void use(Level level, BlockPos pos, BlockState state, Player player, ItemStack held,
            BlockHitResult hit) {
        Controls.Act act = button(state, pos, hit);
        if (!(player instanceof ServerPlayer p)) {
            return;
        }
        Fleet.Vessel v = Fleet.at(level, pos).orElse(null);
        if (v == null) {
            p.displayClientMessage(Component.translatable("teselecta.station_dead"), true);
        } else if (!refuse(p, v) && !notCrew(p, v) && !Stations.taken(p, v, panel)) {
            work(p, v, level, pos, state, act, held);
        }
    }

    private void work(ServerPlayer p, Fleet.Vessel v, Level level, BlockPos pos, BlockState state,
            @Nullable Controls.Act act, ItemStack held) {
        if (act == null) {
            level.playSound(null, pos, SoundEvents.LEVER_CLICK, SoundSource.BLOCKS, 0.6F, 0.6F);
            Stations.take(p, v, panel, pos, state.getValue(FACING));
        } else {
            level.playSound(null, pos, TeselectaSounds.STATION.get(), SoundSource.BLOCKS, 0.5F,
                    0.8F + 0.06F * (act.ordinal() % 8));
            v.machine(p.server).ifPresentOrElse(m -> m.controls().press(p, act, held),
                    () -> p.displayClientMessage(Component.translatable("teselecta.helm_dead"), true));
        }
    }
}
