package com.porcupinestudios.stormlight.weather.crem;

import com.porcupinestudios.stormlight.StormlightArchive;
import io.netty.buffer.ByteBuf;
import java.util.function.Consumer;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

/** Sends a chunk's soft crem to the players who see it: whole, once a storm and at each thinning, or when scraped. */
public final class CremNet {
    /** Takes a chunk's crem; set by the client. Does nothing on a dedicated server. */
    public static Consumer<Coat> clientHandler = coat -> { };

    private CremNet() {}

    public record Coat(int cx, int cz, int[] blocks) implements CustomPacketPayload {
        public static final Type<Coat> TYPE = new Type<>(StormlightArchive.id("crem_coat"));
        public static final StreamCodec<ByteBuf, Coat> CODEC = StreamCodec.composite(ByteBufCodecs.INT, Coat::cx,
                ByteBufCodecs.INT, Coat::cz, CremCoat.PACKED, Coat::blocks, Coat::new);

        @Override
        public Type<Coat> type() {
            return TYPE;
        }
    }

    static void register(IEventBus modBus) {
        modBus.addListener((RegisterPayloadHandlersEvent e) -> e.registrar("1").playToClient(Coat.TYPE, Coat.CODEC,
                (p, ctx) -> ctx.enqueueWork(() -> clientHandler.accept(p))));
    }
}
