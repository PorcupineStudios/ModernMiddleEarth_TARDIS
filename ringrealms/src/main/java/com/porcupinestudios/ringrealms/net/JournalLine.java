package com.porcupinestudios.ringrealms.net;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.ResourceLocation;

/**
 * One journal entry as the player sees it: the colony's year (one in-game day is a year), the event type, who it is
 * about and the detail in words. {@link #text()} puts it in words with the lang key {@code ringrealms.journal.<path>}
 * (arguments: who, detail).
 */
public record JournalLine(int year, String type, String who, String detail) {
    public static final Codec<JournalLine> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.INT.fieldOf("year").forGetter(JournalLine::year),
            Codec.STRING.fieldOf("type").forGetter(JournalLine::type),
            Codec.STRING.fieldOf("who").forGetter(JournalLine::who),
            Codec.STRING.fieldOf("detail").forGetter(JournalLine::detail))
            .apply(i, JournalLine::new));
    public static final StreamCodec<FriendlyByteBuf, JournalLine> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, JournalLine::year,
            ByteBufCodecs.stringUtf8(128), JournalLine::type,
            ByteBufCodecs.stringUtf8(64), JournalLine::who,
            ByteBufCodecs.stringUtf8(256), JournalLine::detail,
            JournalLine::new);

    /** The event in words, without the year. */
    public Component text() {
        ResourceLocation id = ResourceLocation.tryParse(type);
        String key = "ringrealms.journal." + (id == null ? type : id.getPath());
        return Component.translatableWithFallback(key, (who.isEmpty() ? "" : who + ": ") + type
                + (detail.isEmpty() ? "" : " (" + detail + ")"), who, detail);
    }

    /** "Year 3 · Bran arrived (Man)". */
    public Component withYear() {
        return Component.translatable("ringrealms.journal.year", year).append(" · ").append(text());
    }
}
