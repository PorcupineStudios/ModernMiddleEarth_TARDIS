package com.porcupinestudios.tardisrb.creature.angel;

import com.porcupinestudios.tardisrb.TardisRB;
import io.netty.buffer.ByteBuf;
import java.util.function.Consumer;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

/** A player's eyes, told to the server ({@link Eyes}), and what looking at angels does to them, told back ({@link Gaze}). */
public final class AngelNet {
    /** Set by the client. */
    public static Consumer<Gaze> gazeHandler = g -> { };

    private AngelNet() {}

    static void payloads(RegisterPayloadHandlersEvent event) {
        var r = event.registrar("1");
        r.playToServer(Eyes.TYPE, Eyes.CODEC, (e, ctx) -> ctx.enqueueWork(() -> {
            if (ctx.player() instanceof ServerPlayer p) {
                AngelSight.set(p, e.leftShut(), e.rightShut(), e.tanX(), e.tanY());
            }
        }));
        r.playToClient(Gaze.TYPE, Gaze.CODEC, (g, ctx) -> ctx.enqueueWork(() -> gazeHandler.accept(g)));
    }

    /** Which eyes are shut, and the tangents of half the view's width and height. */
    public record Eyes(boolean leftShut, boolean rightShut, float tanX, float tanY) implements CustomPacketPayload {
        public static final Type<Eyes> TYPE = new Type<>(TardisRB.id("angel_eyes"));
        public static final StreamCodec<ByteBuf, Eyes> CODEC = StreamCodec.composite(ByteBufCodecs.BOOL,
                Eyes::leftShut, ByteBufCodecs.BOOL, Eyes::rightShut, ByteBufCodecs.FLOAT, Eyes::tanX,
                ByteBufCodecs.FLOAT, Eyes::tanY, Eyes::new);

        @Override
        public Type<Eyes> type() {
            return TYPE;
        }
    }

    /**
     * @param show whether the eye is on the HUD
     * @param watching whether an angel (or a statue) is in view: the eyes are drying
     * @param wet how wet they are (0-1)
     * @param image the angel in the eye ({@link AngelVictim#image})
     * @param blink ticks left of a blink they couldn't hold back
     */
    public record Gaze(boolean show, boolean watching, float wet, float image, int blink)
            implements CustomPacketPayload {
        public static final Gaze NOTHING = new Gaze(false, false, 1, 0, 0);
        public static final Type<Gaze> TYPE = new Type<>(TardisRB.id("angel_gaze"));
        public static final StreamCodec<ByteBuf, Gaze> CODEC = StreamCodec.composite(ByteBufCodecs.BOOL, Gaze::show,
                ByteBufCodecs.BOOL, Gaze::watching, ByteBufCodecs.FLOAT, Gaze::wet, ByteBufCodecs.FLOAT, Gaze::image,
                ByteBufCodecs.VAR_INT, Gaze::blink, Gaze::new);

        @Override
        public Type<Gaze> type() {
            return TYPE;
        }
    }
}
