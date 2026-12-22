package com.porcupinestudios.tardisrb.creature.silence;

import com.porcupinestudios.tardisrb.TardisRB;
import io.netty.buffer.ByteBuf;
import java.util.function.Consumer;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

/** What the Silence do to a client's own memory. The client sets the handlers; nothing here names a client class. */
public final class SilenceNet {
    public static Consumer<Speak> speakHandler = p -> { };
    public static Consumer<Forget> forgetHandler = p -> { };
    public static Consumer<Compel> compelHandler = p -> { };

    private SilenceNet() {}

    static void register(IEventBus modBus) {
        modBus.addListener((RegisterPayloadHandlersEvent event) -> {
            var r = event.registrar("silence-1");
            r.playToClient(Speak.TYPE, Speak.CODEC, (p, ctx) -> ctx.enqueueWork(() -> speakHandler.accept(p)));
            r.playToClient(Forget.TYPE, Forget.CODEC, (p, ctx) -> ctx.enqueueWork(() -> forgetHandler.accept(p)));
            r.playToClient(Compel.TYPE, Compel.CODEC, (p, ctx) -> ctx.enqueueWork(() -> compelHandler.accept(p)));
        });
    }

    public static void speak(ServerPlayer player, String line, int ticks) {
        PacketDistributor.sendToPlayer(player, new Speak(line, ticks));
    }

    public static void forget(ServerPlayer player, float wounds) {
        PacketDistributor.sendToPlayer(player, new Forget(wounds));
    }

    public static void compel(ServerPlayer player, float yaw, int ticks) {
        PacketDistributor.sendToPlayer(player, new Compel(yaw, ticks));
    }

    /** Words heard from a Silent in sight: lang key and how long they hang in the air. Gone the moment it is. */
    public record Speak(String line, int ticks) implements CustomPacketPayload {
        public static final Type<Speak> TYPE = new Type<>(TardisRB.id("silence_speak"));
        static final StreamCodec<ByteBuf, Speak> CODEC = StreamCodec.composite(ByteBufCodecs.STRING_UTF8, Speak::line,
                ByteBufCodecs.VAR_INT, Speak::ticks, Speak::new);

        @Override
        public Type<Speak> type() {
            return TYPE;
        }
    }

    /** It is out of sight and out of mind, with {@code wounds} health lost to it that you don't remember losing. */
    public record Forget(float wounds) implements CustomPacketPayload {
        public static final Type<Forget> TYPE = new Type<>(TardisRB.id("silence_forget"));
        static final StreamCodec<ByteBuf, Forget> CODEC = StreamCodec.composite(ByteBufCodecs.FLOAT, Forget::wounds,
                Forget::new);

        @Override
        public Type<Forget> type() {
            return TYPE;
        }
    }

    /** Your feet take you this way for a while ({@link SuggestionAction.Walk}). */
    public record Compel(float yaw, int ticks) implements CustomPacketPayload {
        public static final Type<Compel> TYPE = new Type<>(TardisRB.id("silence_compel"));
        static final StreamCodec<ByteBuf, Compel> CODEC = StreamCodec.composite(ByteBufCodecs.FLOAT, Compel::yaw,
                ByteBufCodecs.VAR_INT, Compel::ticks, Compel::new);

        @Override
        public Type<Compel> type() {
            return TYPE;
        }
    }
}
