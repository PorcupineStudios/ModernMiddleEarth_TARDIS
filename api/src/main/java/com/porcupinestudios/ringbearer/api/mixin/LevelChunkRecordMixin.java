package com.porcupinestudios.ringbearer.api.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.porcupinestudios.ringbearer.api.record.BlockLog;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

/**
 * The block recorder's hook: every block set in a loaded chunk of a recorded server level goes to {@link BlockLog}
 * with the block before (and its block entity's data, when the block is replaced). Chunks being generated are proto
 * chunks, so world generation is never recorded.
 */
@Mixin(LevelChunk.class)
public abstract class LevelChunkRecordMixin {
    @Shadow
    @Final
    Level level;

    @WrapMethod(method = "setBlockState")
    private BlockState ringbearer$record(BlockPos pos, BlockState state, boolean moving,
            Operation<BlockState> original) {
        BlockLog log = BlockLog.active();
        if (log == null || !(level instanceof ServerLevel server) || !BlockLog.recorded(server)) {
            return original.call(pos, state, moving);
        }
        LevelChunk self = (LevelChunk) (Object) this;
        CompoundTag data = null;
        BlockState old = self.getBlockState(pos);
        if (old.hasBlockEntity() && !old.is(state.getBlock())) {
            BlockEntity be = self.getBlockEntity(pos, LevelChunk.EntityCreationType.CHECK);
            if (be != null) {
                data = be.saveWithoutMetadata(server.registryAccess());
            }
        }
        BlockState before = original.call(pos, state, moving);
        if (before != null) {
            log.record(server, pos, before, state, data);
        }
        return before;
    }
}
