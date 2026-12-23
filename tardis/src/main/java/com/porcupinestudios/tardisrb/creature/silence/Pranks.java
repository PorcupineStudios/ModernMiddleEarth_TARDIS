package com.porcupinestudios.tardisrb.creature.silence;

import com.porcupinestudios.tardisrb.TardisRB;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

/** Small things done to a place: lights put out (for good, or drawn dark for a moment) and doors left open. */
public final class Pranks {
    /** Lit blocks Silents can put out: anything here with a {@code lit} state. */
    static final TagKey<Block> LIGHTS = TagKey.create(Registries.BLOCK, TardisRB.id("silence/lights"));

    /** A light drawn dark, to be lit again. Not saved: a server stopped in those seconds leaves it out. */
    private record Drained(GlobalPos pos, BlockState lit, long until) {}

    private static final List<Drained> DRAINED = new ArrayList<>();

    private Pranks() {}

    private static boolean lit(BlockState s) {
        return s.is(LIGHTS) && s.hasProperty(BlockStateProperties.LIT) && s.getValue(BlockStateProperties.LIT);
    }

    /** Opens the nearest closed wooden door or gate within {@code r}. */
    static boolean openDoor(ServerLevel level, BlockPos at, int r, Entity by) {
        for (BlockPos near : BlockPos.withinManhattan(at, r, 1, r)) {
            BlockPos p = near.immutable();
            BlockState s = level.getBlockState(p);
            if (s.getBlock() instanceof DoorBlock door && s.is(BlockTags.WOODEN_DOORS) && !door.isOpen(s)) {
                door.setOpen(by, level, s, p, true);
                return true;
            }
            if (s.getBlock() instanceof FenceGateBlock && !s.getValue(FenceGateBlock.OPEN)) {
                level.setBlock(p, s.setValue(FenceGateBlock.OPEN, true), Block.UPDATE_CLIENTS | Block.UPDATE_IMMEDIATE);
                level.playSound(null, p, SoundEvents.FENCE_GATE_OPEN, SoundSource.BLOCKS, 1, 1);
                return true;
            }
        }
        return false;
    }

    /** Puts out one light within {@code r}, for good. */
    static boolean douseOne(ServerLevel level, BlockPos at, int r) {
        for (BlockPos near : BlockPos.withinManhattan(at, r, r, r)) {
            BlockPos p = near.immutable();
            BlockState s = level.getBlockState(p);
            if (lit(s)) {
                level.setBlockAndUpdate(p, s.setValue(BlockStateProperties.LIT, false));
                level.playSound(null, p, SoundEvents.CANDLE_EXTINGUISH, SoundSource.BLOCKS, 1, 1);
                return true;
            }
        }
        return false;
    }

    /** Draws every light within {@code r} dark for {@code ticks}. */
    public static int drain(ServerLevel level, BlockPos at, int r, int ticks) {
        int n = 0;
        for (BlockPos p : BlockPos.betweenClosed(at.offset(-r, -r, -r), at.offset(r, r, r))) {
            if (level.isLoaded(p)) {
                BlockState s = level.getBlockState(p);
                if (lit(s)) {
                    DRAINED.add(new Drained(GlobalPos.of(level.dimension(), p.immutable()), s,
                            level.getGameTime() + ticks));
                    // no neighbour updates: a lamp must not notice it should be on
                    level.setBlock(p, s.setValue(BlockStateProperties.LIT, false), Block.UPDATE_CLIENTS);
                    n++;
                }
            }
        }
        return n;
    }

    static void tick(MinecraftServer server) {
        for (Iterator<Drained> it = DRAINED.iterator(); it.hasNext();) {
            Drained d = it.next();
            ServerLevel level = server.getLevel(d.pos.dimension());
            if (level == null) {
                it.remove();
            } else if (level.getGameTime() >= d.until) {
                it.remove();
                relight(level, d);
            }
        }
    }

    /** Lights everything again at once (the server is stopping). */
    static void restore(MinecraftServer server) {
        for (Drained d : DRAINED) {
            ServerLevel level = server.getLevel(d.pos.dimension());
            if (level != null) {
                relight(level, d);
            }
        }
        DRAINED.clear();
    }

    private static void relight(ServerLevel level, Drained d) {
        BlockPos p = d.pos.pos();
        // only if it is still that very block, dark
        if (level.isLoaded(p) && level.getBlockState(p) == d.lit.setValue(BlockStateProperties.LIT, false)) {
            level.setBlock(p, d.lit, Block.UPDATE_CLIENTS);
            // a lamp switched off meanwhile puts itself right
            level.neighborChanged(p, d.lit.getBlock(), p);
        }
    }
}
