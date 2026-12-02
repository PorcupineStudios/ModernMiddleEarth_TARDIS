package com.porcupinestudios.ringbearer.api.paradox;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

/**
 * The echo component ({@code ringbearer_api:echo}): this stack is a duplicate made in a past ({@link Echoes}).
 *
 * @param past the past it was made in (a paradox meter id)
 * @param fadesAt the overworld game tick it fades at; 0 while it hasn't left its past
 */
public record Echo(String past, long fadesAt) {
    public static final Codec<Echo> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.STRING.fieldOf("past").forGetter(Echo::past),
            Codec.LONG.optionalFieldOf("fades_at", 0L).forGetter(Echo::fadesAt))
            .apply(i, Echo::new));
    public static final StreamCodec<ByteBuf, Echo> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.STRING_UTF8, Echo::past, ByteBufCodecs.VAR_LONG, Echo::fadesAt, Echo::new);

    public boolean carried() {
        return fadesAt > 0;
    }
}
