package com.porcupinestudios.tardisrb.wiring;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;

/** One end of a wire: a machine (its home block) and the name of the port on it. */
public record End(BlockPos pos, String port) {
    public static final Codec<End> CODEC = RecordCodecBuilder.create(i -> i.group(
            BlockPos.CODEC.fieldOf("pos").forGetter(End::pos),
            Codec.string(0, 64).fieldOf("port").forGetter(End::port)).apply(i, End::new));
}
