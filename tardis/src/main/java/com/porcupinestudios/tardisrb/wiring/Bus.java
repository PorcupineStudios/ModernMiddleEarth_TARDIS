package com.porcupinestudios.tardisrb.wiring;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.porcupinestudios.ringbearer.api.logic.LogicTuning;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;

/**
 * An open casing from machine {@code a} to machine {@code b} that carries up to {@code size} strands, 8 side by side
 * and the rest in layers above. The strands are {@link Wire}s that name it in their runs. Either end may be a hub
 * ({@link HubBlock}), from which strands go on through other buses. {@code head}
 * and {@code tail} are the ways from its first and last block to the machines.
 */
public record Bus(int id, BlockPos a, BlockPos b, int size, List<Wire.Step> path, Direction head, Direction tail,
        List<BlockPos> via) {
    /** How many strands lie side by side. */
    public static final int ROW = 8;
    private static final double PX = WirePath.PX;

    public static final Codec<Bus> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.INT.fieldOf("id").forGetter(Bus::id), BlockPos.CODEC.fieldOf("a").forGetter(Bus::a),
            BlockPos.CODEC.fieldOf("b").forGetter(Bus::b),
            Codec.intRange(1, LogicTuning.LINES).fieldOf("size").forGetter(Bus::size),
            Wire.Step.CODEC.listOf().fieldOf("path").forGetter(Bus::path),
            Direction.CODEC.fieldOf("head").forGetter(Bus::head), Direction.CODEC.fieldOf("tail").forGetter(Bus::tail),
            BlockPos.CODEC.listOf().optionalFieldOf("via", List.of()).forGetter(Bus::via)).apply(i, Bus::new));

    public int layers() {
        return (size + ROW - 1) / ROW;
    }

    /** From the middle of the casing to its outside, in blocks. */
    public double half() {
        return (Math.min(size, ROW) + (size < ROW ? 0.5 : 0)) * PX;
    }

    /** How high the casing stands off the surface, in blocks. */
    public double height() {
        return (2 + (layers() - 1) * 1.25) * PX;
    }

    /** How far a strand is from the middle. Every second layer lies over the gaps of the one below. */
    public double across(int lane) {
        double n = Math.min(size, ROW);
        double at = lane % ROW - (n - 1) / 2;
        return layers() == 1 ? at * 2 * PX : (at * 1.85 + (lane / ROW % 2 == 0 ? -0.46 : 0.46)) * PX;
    }

    /** How far a strand's middle is from the surface. */
    public double above(int lane) {
        return (1 + lane / ROW * 1.25) * PX;
    }

    /** A strand's corners from end to end, the way the bus was laid (from {@code a} to {@code b}). */
    public List<net.minecraft.world.phys.Vec3> line(int lane) {
        return WirePath.strip(path, head, tail, across(lane), above(lane));
    }

    public boolean joins(BlockPos p, BlockPos q) {
        return a.equals(p) && b.equals(q) || a.equals(q) && b.equals(p);
    }
}
