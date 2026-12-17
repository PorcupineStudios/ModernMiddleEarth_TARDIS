package com.porcupinestudios.stormlight.block;

import com.porcupinestudios.stormlight.SAContent;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;

/**
 * Scalespray's trunk (docs/plans/roshar-regions/highlands.md; canon: its crown pulls into the trunk for a highstorm and
 * the tree shrinks to about half its height, the fruit left outside and easy to pick). The lowest log of a standing
 * trunk does it on random ticks, with the same lead as folding leaves ({@code fold_lead_ticks}): the top half of the
 * trunk goes and the crown and its fruit come down onto what is left, the fronds folded. {@code drawn} on that lowest
 * log keeps how many logs went, so after the storm it grows them back and lifts the crown up again.
 */
public class ScalesprayLogBlock extends RotatedPillarBlock {
    public static final IntegerProperty DRAWN = IntegerProperty.create("drawn", 0, 8);

    public ScalesprayLogBlock(Properties properties) {
        super(properties);
        registerDefaultState(defaultBlockState().setValue(DRAWN, 0));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(DRAWN);
    }

    @Override
    protected boolean isRandomlyTicking(BlockState state) {
        return state.getValue(AXIS) == Direction.Axis.Y;
    }

    @Override
    protected void randomTick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        if (level.getBlockState(pos.below()).is(this)) {
            return; // only the foot of a trunk acts
        }
        boolean storm = StormFoldingLeavesBlock.shouldFold(level, pos);
        int drawn = state.getValue(DRAWN);
        if (storm && drawn == 0) {
            int k = draw(level, pos);
            if (k > 0) {
                level.setBlock(pos, level.getBlockState(pos).setValue(DRAWN, k), Block.UPDATE_CLIENTS);
            }
        } else if (!storm && drawn > 0) {
            if (open(level, pos, drawn)) {
                level.setBlock(pos, level.getBlockState(pos).setValue(DRAWN, 0), Block.UPDATE_CLIENTS);
            }
        }
    }

    /** The trunk's height from its foot (logs straight up). */
    static int height(ServerLevel level, BlockPos foot) {
        int h = 0;
        while (h < 24 && level.getBlockState(foot.above(h)).is(SAContent.SCALESPRAY_LOG.get())) {
            h++;
        }
        return h;
    }

    /** Draws the tree in: removes the top half of the trunk and drops the crown onto the rest; logs removed. */
    public static int draw(ServerLevel level, BlockPos foot) {
        int h = height(level, foot);
        int k = Math.min(8, h / 2);
        if (k < 1) {
            return 0;
        }
        BlockPos top = foot.above(h - 1);
        List<Moved> crown = crown(level, top);
        for (Moved m : crown) {
            level.setBlock(m.pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
        }
        for (int i = 0; i < k; i++) {
            level.setBlock(top.below(i), Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
        }
        place(level, crown, -k, true);
        return k;
    }

    /** Opens the tree again: grows {@code k} logs back on top and lifts the crown; whether there was room. */
    public static boolean open(ServerLevel level, BlockPos foot, int k) {
        int h = height(level, foot);
        BlockPos top = foot.above(h - 1);
        List<Moved> crown = crown(level, top);
        Set<BlockPos> mine = new HashSet<>();
        crown.forEach(m -> mine.add(m.pos));
        for (int i = 1; i <= k; i++) {
            BlockPos p = top.above(i);
            if (!level.getBlockState(p).isAir() && !mine.contains(p)) {
                return false;
            }
        }
        for (Moved m : crown) {
            level.setBlock(m.pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
        }
        BlockState log = SAContent.SCALESPRAY_LOG.get().defaultBlockState();
        for (int i = 1; i <= k; i++) {
            level.setBlock(top.above(i), log, Block.UPDATE_CLIENTS);
        }
        place(level, crown, k, false);
        return true;
    }

    private record Moved(BlockPos pos, BlockState state) {}

    /** The fronds and fruit joined to the trunk's top, within four blocks of it. */
    private static List<Moved> crown(ServerLevel level, BlockPos top) {
        List<Moved> out = new ArrayList<>();
        Set<BlockPos> seen = new HashSet<>();
        ArrayDeque<BlockPos> todo = new ArrayDeque<>();
        for (Direction d : Direction.values()) {
            todo.add(top.relative(d));
        }
        while (!todo.isEmpty() && out.size() < 200) {
            BlockPos p = todo.poll();
            if (!seen.add(p) || Math.abs(p.getX() - top.getX()) > 4 || Math.abs(p.getZ() - top.getZ()) > 4
                    || Math.abs(p.getY() - top.getY()) > 4) {
                continue;
            }
            BlockState s = level.getBlockState(p);
            if (s.is(SAContent.SCALESPRAY_FRONDS.get()) || s.is(SAContent.SCALESPRAY_FRUIT.get())) {
                out.add(new Moved(p.immutable(), s));
                for (Direction d : Direction.values()) {
                    todo.add(p.relative(d));
                }
            }
        }
        return out;
    }

    /** Puts the crown back {@code dy} blocks up or down: fronds first (folded or open), then the fruit under them. */
    private static void place(ServerLevel level, List<Moved> crown, int dy, boolean folded) {
        for (boolean fruit : new boolean[] {false, true}) {
            for (Moved m : crown) {
                if (m.state.is(SAContent.SCALESPRAY_FRUIT.get()) != fruit) {
                    continue;
                }
                BlockPos p = m.pos.above(dy);
                BlockState s = m.state.hasProperty(StormFoldingLeavesBlock.FOLDED)
                        ? m.state.setValue(StormFoldingLeavesBlock.FOLDED, folded) : m.state;
                BlockState here = level.getBlockState(p);
                if (here.isAir() || (here.canBeReplaced() && here.getFluidState().isEmpty())) {
                    level.setBlock(p, s, fruit ? Block.UPDATE_CLIENTS : Block.UPDATE_ALL);
                }
            }
        }
    }
}
