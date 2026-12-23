package com.porcupinestudios.tardisrb.creature.angel;

import com.porcupinestudios.tardisrb.TardisRB;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

/** How wide a player's view is, told to the server ({@link View}): what is on their screen is what they see. */
public final class AngelNet {
    private AngelNet() {}

    static void payloads(RegisterPayloadHandlersEvent event) {
        event.registrar("2").playToServer(View.TYPE, View.CODEC, (v, ctx) -> ctx.enqueueWork(() -> {
            if (ctx.player() instanceof ServerPlayer p) {
                AngelSight.set(p, v.tanX(), v.tanY());
            }
        }));
    }

    /** The tangents of half the view's width and height. */
    public record View(float tanX, float tanY) implements CustomPacketPayload {
        public static final Type<View> TYPE = new Type<>(TardisRB.id("angel_view"));
        public static final StreamCodec<ByteBuf, View> CODEC = StreamCodec.composite(ByteBufCodecs.FLOAT, View::tanX,
                ByteBufCodecs.FLOAT, View::tanY, View::new);

        @Override
        public Type<View> type() {
            return TYPE;
        }
    }
}
