package com.porcupinestudios.tardisrb.wiring;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.porcupinestudios.ringbearer.api.logic.Signal;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;

/**
 * A strand in the world, from an output to an input, lying on the surfaces along {@code path} in one of 8 lanes.
 * {@code via} are blocks the player made it go past. Its value is not saved; it is read again from its start.
 */
public record Wire(int id, End from, End to, Signal kind, int color, int lane, List<Step> path, List<BlockPos> via) {
    public static final int LANES = 8;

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
            BlockPos.CODEC.listOf().optionalFieldOf("via", List.of()).forGetter(Wire::via)).apply(i, Wire::new));
}
