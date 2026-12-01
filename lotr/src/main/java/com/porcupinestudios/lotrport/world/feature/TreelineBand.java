package com.porcupinestudios.lotrport.world.feature;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.porcupinestudios.lotrport.world.map.MiddleEarthMap;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.levelgen.placement.PlacementContext;
import net.minecraft.world.level.levelgen.placement.PlacementFilter;
import net.minecraft.world.level.levelgen.placement.PlacementModifierType;

/**
 * Placement filter {@code lotr_port:treeline_band}: keeps a position only between {@code from} and {@code to} blocks over
 * the treeline ({@link com.porcupinestudios.lotrport.world.map.Treeline}): alpine meadows' flowers just over it, scree
 * higher up. {@code {"type": "lotr_port:treeline_band", "from": 0, "to": 40}}.
 */
public final class TreelineBand extends PlacementFilter {
    public static final MapCodec<TreelineBand> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
            Codec.INT.fieldOf("from").forGetter(f -> f.from),
            Codec.INT.fieldOf("to").forGetter(f -> f.to)).apply(i, TreelineBand::new));
    private final int from;
    private final int to;

    public TreelineBand(int from, int to) {
        this.from = from;
        this.to = to;
    }

    @Override
    protected boolean shouldPlace(PlacementContext context, RandomSource random, BlockPos pos) {
        double over = pos.getY() - MiddleEarthMap.get().treeline().at(pos.getX(), pos.getZ());
        return over >= from && over <= to;
    }

    @Override
    public PlacementModifierType<?> type() {
        return com.porcupinestudios.lotrport.world.LotrWorldgen.TREELINE_BAND.get();
    }
}
