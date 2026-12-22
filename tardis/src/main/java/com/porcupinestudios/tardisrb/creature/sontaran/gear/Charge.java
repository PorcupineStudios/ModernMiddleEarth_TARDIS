package com.porcupinestudios.tardisrb.creature.sontaran.gear;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

/** Shots left in a blaster. {@code full} travels with it so the client can draw the bar. */
public record Charge(int left, int full) {
    public static final Charge EMPTY = new Charge(0, 0);
    public static final Codec<Charge> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.INT.fieldOf("left").forGetter(Charge::left),
            Codec.INT.fieldOf("full").forGetter(Charge::full)).apply(i, Charge::new));
    public static final StreamCodec<ByteBuf, Charge> STREAM_CODEC = StreamCodec.composite(ByteBufCodecs.VAR_INT,
            Charge::left, ByteBufCodecs.VAR_INT, Charge::full, Charge::new);
}
