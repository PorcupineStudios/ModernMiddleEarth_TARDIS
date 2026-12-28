package com.porcupinestudios.tardisrb.wiring;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.porcupinestudios.ringbearer.api.logic.LogicTuning;
import com.porcupinestudios.ringbearer.api.logic.Signal;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;

/**
 * A strand in the world, from an output to an input, lying on the surfaces along {@code path} in one of 8 lanes.
 * {@code via} are blocks the player made it go past. Its value is not saved; it is read again from its start.
 *
 * <p>A strand in a {@link Bus} has no path of its own: {@code runs} are the buses it goes through, from its output to
 * its input, and its line in each.
 */
public record Wire(int id, End from, End to, Signal kind, int color, int lane, List<Step> path, List<BlockPos> via,
        List<Run> runs) {
    public static final int LANES = 8;

    /** A strand's way through one bus: its line, and whether it goes from the bus's end to its start. */
    public record Run(int bus, int lane, boolean back) {
        static final Codec<Run> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.INT.fieldOf("bus").forGetter(Run::bus),
                Codec.intRange(0, LogicTuning.LINES - 1).fieldOf("lane").forGetter(Run::lane),
                Codec.BOOL.optionalFieldOf("back", false).forGetter(Run::back)).apply(i, Run::new));
    }

    /** One stretch of a wire: the open block it lies in and the side of that block it lies against. */
    public record Step(BlockPos cell, Direction face) {
        static final Codec<Step> CODEC = RecordCodecBuilder.create(i -> i.group(
                BlockPos.CODEC.fieldOf("at").forGetter(Step::cell),
                Direction.CODEC.fieldOf("on").forGetter(Step::face)).apply(i, Step::new));
    }

    public static final Codec<Wire> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.INT.fieldOf("id").forGetter(Wire::id), End.CODEC.fieldOf("from").forGetter(Wire::from),
            End.CODEC.fieldOf("to").forGetter(Wire::to), Signal.CODEC.fieldOf("kind").forGetter(Wire::kind),
            Codec.intRange(0, 15).fieldOf("color").forGetter(Wire::color),
            Codec.intRange(0, LANES - 1).fieldOf("lane").forGetter(Wire::lane),
            Step.CODEC.listOf().fieldOf("path").forGetter(Wire::path),
            BlockPos.CODEC.listOf().optionalFieldOf("via", List.of()).forGetter(Wire::via),
            Run.CODEC.listOf().optionalFieldOf("runs", List.of()).forGetter(Wire::runs)).apply(i, Wire::new));

    public Wire(int id, End from, End to, Signal kind, int color, int lane, List<Step> path, List<BlockPos> via) {
        this(id, from, to, kind, color, lane, path, via, List.of());
    }

    /** Its line in a bus, or -1. */
    public int lane(int bus) {
        for (Run r : runs) {
            if (r.bus() == bus) {
                return r.lane();
            }
        }
        return -1;
    }

    Wire of(Signal k) {
        return new Wire(id, from, to, k, color, lane, path, via, runs);
    }
}
