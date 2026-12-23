package com.porcupinestudios.tardisrb.creature.kantrofarri;

import com.porcupinestudios.tardisrb.TardisRB;
import com.porcupinestudios.tardisrb.creature.kantrofarri.dream.DreamEvents;
import io.netty.buffer.ByteBuf;
import java.util.Optional;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.dimension.BuiltinDimensionTypes;
import net.neoforged.neoforge.network.codec.NeoForgeStreamCodecs;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

/** What a dreamer's client is told ({@link State}), and what a player asks of what they look at ({@link Doubt}). */
public final class DreamNet {
    /** Client side, set by {@code client/DreamClient}. */
    public static Consumer<State> clientHandler = s -> { };

    private DreamNet() {}

    static void register(IEventBus modBus) {
        modBus.addListener((RegisterPayloadHandlersEvent e) -> {
            var r = e.registrar("1");
            r.playToClient(State.TYPE, State.CODEC, (p, ctx) -> ctx.enqueueWork(() -> clientHandler.accept(p)));
            r.playToServer(Doubt.TYPE, Doubt.CODEC, (p, ctx) -> ctx.enqueueWork(() -> {
                if (ctx.player() instanceof ServerPlayer sp) {
                    DreamEvents.doubt(sp, p.at());
                }
            }));
        });
    }

    /**
     * @param eyes what the eyes do: {@link #OPEN}, {@link #GRIPPED} (a crab over them) or {@link #SHUT}
     * @param pain the ache in the right temple, 0 to 1
     * @param waking how far waking has got, 0 to 1
     * @param fog blocks to the edge of the dream, 0 when awake
     * @param middle the middle of the dream
     * @param sun the day time the sky stands still at, or -1
     * @param like the dimension type of the place dreamt of, whose light and sky it has
     */
    public record State(byte eyes, float pain, float waking, int fog, BlockPos middle, long sun,
            ResourceLocation like) implements CustomPacketPayload {
        public static final byte OPEN = 0;
        public static final byte GRIPPED = 1;
        public static final byte SHUT = 2;
        public static final State AWAKE = blind(OPEN);
        public static final Type<State> TYPE = new Type<>(TardisRB.id("dream_state"));
        static final StreamCodec<ByteBuf, State> CODEC = NeoForgeStreamCodecs.composite(ByteBufCodecs.BYTE, State::eyes,
                ByteBufCodecs.FLOAT, State::pain, ByteBufCodecs.FLOAT, State::waking, ByteBufCodecs.VAR_INT, State::fog,
                BlockPos.STREAM_CODEC, State::middle, ByteBufCodecs.VAR_LONG, State::sun,
                ResourceLocation.STREAM_CODEC, State::like, State::new);

        /** Only the eyes: gripped, or shut. */
        public static State blind(byte eyes) {
            return new State(eyes, 0, 0, 0, BlockPos.ZERO, -1, BuiltinDimensionTypes.OVERWORLD.location());
        }

        @Override
        public Type<State> type() {
            return TYPE;
        }
    }

    /** Sneak + use with an empty hand: is this block (or, with none, the sky) as it should be? */
    public record Doubt(Optional<BlockPos> at) implements CustomPacketPayload {
        public static final Type<Doubt> TYPE = new Type<>(TardisRB.id("doubt"));
        static final StreamCodec<ByteBuf, Doubt> CODEC = StreamCodec.composite(
                ByteBufCodecs.optional(BlockPos.STREAM_CODEC), Doubt::at, Doubt::new);

        @Override
        public Type<Doubt> type() {
            return TYPE;
        }
    }
}
