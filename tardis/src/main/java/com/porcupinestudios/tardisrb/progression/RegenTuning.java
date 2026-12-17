package com.porcupinestudios.tardisrb.progression;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.resources.ResourceLocation;

/**
 * The Regenerator (Kayla 2026-12-10; interior/Regenerator, docs/regenerator.md): rebuilding an interior in place.
 * Each block it changes costs {@code per_block} of {@code energy} (rounded up, paid before it starts). It works through
 * {@code blocks_per_tick} positions a tick (comparing, building, clearing), builds the fresh interior in the scratch
 * plot {@code scratch_plot} (never a TARDIS's), and the client shows blocks in the way for {@code highlight_seconds}.
 */
public record RegenTuning(ResourceLocation energy, double perBlock, int blocksPerTick, int scratchPlot,
        int highlightSeconds) {
    public static final RegenTuning DEFAULT = new RegenTuning(Energy.ARTRON, 0.0, 32768, -4096, 60);
    public static final Codec<RegenTuning> CODEC = RecordCodecBuilder.create(i -> i.group(
            ResourceLocation.CODEC.optionalFieldOf("energy", DEFAULT.energy).forGetter(RegenTuning::energy),
            Codec.doubleRange(0, 1000).optionalFieldOf("per_block", DEFAULT.perBlock).forGetter(RegenTuning::perBlock),
            Codec.intRange(256, 1 << 22).optionalFieldOf("blocks_per_tick", DEFAULT.blocksPerTick)
                    .forGetter(RegenTuning::blocksPerTick),
            Codec.INT.optionalFieldOf("scratch_plot", DEFAULT.scratchPlot).forGetter(RegenTuning::scratchPlot),
            Codec.intRange(1, 3600).optionalFieldOf("highlight_seconds", DEFAULT.highlightSeconds)
                    .forGetter(RegenTuning::highlightSeconds))
            .apply(i, RegenTuning::new));
}
