package com.porcupinestudios.tardisrb.creature.ood.task;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.porcupinestudios.tardisrb.creature.ood.Ood;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.state.BlockState;

/** Reaps the ripe crops within {@code radius} of its post, sows them again from what they gave, and stores the rest. */
public record Farm(int radius, int height) implements OodTask {
    static final MapCodec<Farm> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
            Codec.intRange(1, 24).optionalFieldOf("radius", 9).forGetter(Farm::radius),
            Codec.intRange(0, 8).optionalFieldOf("height", 2).forGetter(Farm::height))
            .apply(i, Farm::new));

    @Override
    public MapCodec<Farm> codec() {
        return CODEC;
    }

    @Override
    public Work start(Ood ood) {
        return new Carrying(ood, radius) {
            private BlockPos goal;
            private boolean full;

            @Override
            public void tick() {
                if (ood.tickCount % 5 != 0) {
                    return;
                }
                if (full || goal == null) {
                    // carry what there is once no ripe crop is left, or when the hands are full
                    goal = !full && ood.tickCount % 40 == 0 ? find() : null;
                    if (goal == null && !(full = deliver() && !ood.firstCarried().isEmpty())) {
                        ood.homeward();
                    }
                    return;
                }
                BlockState state = level().getBlockState(goal);
                if (!ripe(state)) {
                    goal = find();
                } else if (!ood.near(goal, 2)) {
                    ood.walkTo(goal, 1.0);
                } else {
                    reap(goal, state);
                    full = !ood.hasRoom();
                    goal = full ? null : find();
                }
            }

            private void reap(BlockPos pos, BlockState state) {
                CropBlock crop = (CropBlock) state.getBlock();
                ItemStack seed = crop.getCloneItemStack(level(), pos, state);
                boolean sown = false;
                for (ItemStack drop : Block.getDrops(state, level(), pos, null, ood, ItemStack.EMPTY)) {
                    if (!sown && ItemStack.isSameItem(drop, seed)) {
                        drop.shrink(1);
                        sown = true;
                    }
                    ItemStack over = ood.carried().addItem(drop);
                    if (!over.isEmpty()) {
                        Block.popResource(level(), pos, over);
                    }
                }
                level().levelEvent(2001, pos, Block.getId(state));
                level().setBlock(pos, sown ? crop.getStateForAge(0)
                        : net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), 3);
                ood.swing(InteractionHand.MAIN_HAND);
            }

            private BlockPos find() {
                BlockPos post = ood.anchor(), best = null;
                for (BlockPos p : BlockPos.betweenClosed(post.offset(-radius, -height, -radius),
                        post.offset(radius, height, radius))) {
                    if ((best == null || p.distSqr(ood.blockPosition()) < best.distSqr(ood.blockPosition()))
                            && level().isLoaded(p) && ripe(level().getBlockState(p))) {
                        best = p.immutable();
                    }
                }
                return best;
            }
        };
    }

    private static boolean ripe(BlockState state) {
        return state.getBlock() instanceof CropBlock c && c.isMaxAge(state);
    }
}
