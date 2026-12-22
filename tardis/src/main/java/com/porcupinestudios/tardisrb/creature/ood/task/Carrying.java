package com.porcupinestudios.tardisrb.creature.ood.task;

import com.porcupinestudios.tardisrb.creature.ood.Ood;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.LevelChunk;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemHandlerHelper;

/** Work that fills an Ood's hands and brings the load to the nearest container round its post, or to who asked. */
abstract class Carrying implements OodTask.Work {
    protected final Ood ood;
    protected final int radius;
    private BlockPos store;

    Carrying(Ood ood, int radius) {
        this.ood = ood;
        this.radius = radius;
    }

    protected ServerLevel level() {
        return (ServerLevel) ood.level();
    }

    protected static Optional<IItemHandler> items(ServerLevel level, BlockPos pos) {
        return Optional.ofNullable(level.getCapability(Capabilities.ItemHandler.BLOCK, pos, null));
    }

    /** The nearest container within the radius of the Ood's post that passes the test. */
    protected Optional<BlockPos> container(java.util.function.Predicate<IItemHandler> test) {
        BlockPos post = ood.anchor();
        BlockPos best = null;
        ChunkPos a = new ChunkPos(post.offset(-radius, 0, -radius)), b = new ChunkPos(post.offset(radius, 0, radius));
        for (int cx = a.x; cx <= b.x; cx++) {
            for (int cz = a.z; cz <= b.z; cz++) {
                LevelChunk chunk = level().getChunkSource().getChunkNow(cx, cz);
                if (chunk == null) {
                    continue;
                }
                for (BlockPos p : chunk.getBlockEntities().keySet()) {
                    if (Math.abs(p.getY() - post.getY()) <= 4 && p.distSqr(post) <= radius * radius
                            && (best == null || p.distSqr(ood.blockPosition()) < best.distSqr(ood.blockPosition()))
                            && level().getBlockState(p).is(com.porcupinestudios.tardisrb.creature.ood.OodContent.STORES)
                            && items(level(), p).filter(test).isPresent()) {
                        best = p;
                    }
                }
            }
        }
        return Optional.ofNullable(best);
    }

    /** Takes the load to a container (or the one who asked, when there is none). False when there is nowhere to go. */
    protected boolean deliver() {
        ItemStack first = ood.firstCarried();
        if (first.isEmpty()) {
            store = null;
            return false;
        }
        if (store == null || ood.tickCount % 40 == 0) {
            store = container(h -> ItemHandlerHelper.insertItem(h, first.copy(), true).getCount() < first.getCount())
                    .orElse(null);
        }
        if (store != null) {
            if (!ood.near(store, 2.5)) {
                ood.walkTo(store, 1.0);
                return true;
            }
            BlockPos at = store;
            items(level(), at).ifPresent(h -> {
                for (int i = 0; i < ood.carried().getContainerSize(); i++) {
                    ood.carried().setItem(i, ItemHandlerHelper.insertItem(h, ood.carried().getItem(i), false));
                }
            });
            ood.swing(net.minecraft.world.InteractionHand.MAIN_HAND);
            store = null;
            return true;
        }
        Player boss = ood.boss();
        if (boss == null || boss.distanceToSqr(ood.anchor().getCenter()) > radius * radius * 4.0) {
            return false;
        }
        if (ood.distanceToSqr(boss) > 9) {
            ood.walkTo(boss.blockPosition(), 1.0);
        } else {
            ood.handOver(boss);
        }
        return true;
    }
}
