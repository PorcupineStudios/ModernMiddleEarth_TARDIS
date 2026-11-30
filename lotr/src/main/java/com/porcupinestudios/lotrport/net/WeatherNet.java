package com.porcupinestudios.lotrport.net;

import com.porcupinestudios.lotrport.LotrPort;
import java.util.function.Consumer;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

/**
 * The weather where a player stands in Middle-earth (weather/LocalWeather), sent every second by weather/Weathers;
 * the client (client/ClientWeather) eases toward it. Vanilla's world-wide rain packets are not sent there.
 */
public final class WeatherNet {
    /** Set by the client; nothing on a dedicated server. */
    public static Consumer<Local> handler = p -> { };

    /** rain mm/h, rain level 0-1, thunder 0-1, wind m/s (east, south), cloud 0-1, temperature C, dust 0-1. */
    public record Local(float rain, float level, float thunder, float windU, float windV, float cloud, float temperature,
            float dust) implements CustomPacketPayload {
        public static final Type<Local> TYPE = new Type<>(LotrPort.id("local_weather"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Local> CODEC = StreamCodec.of(
                (buf, p) -> {
                    buf.writeFloat(p.rain);
                    buf.writeFloat(p.level);
                    buf.writeFloat(p.thunder);
                    buf.writeFloat(p.windU);
                    buf.writeFloat(p.windV);
                    buf.writeFloat(p.cloud);
                    buf.writeFloat(p.temperature);
                    buf.writeFloat(p.dust);
                },
                buf -> new Local(buf.readFloat(), buf.readFloat(), buf.readFloat(), buf.readFloat(), buf.readFloat(),
                        buf.readFloat(), buf.readFloat(), buf.readFloat()));

        @Override
        public Type<Local> type() {
            return TYPE;
        }
    }

    private WeatherNet() {}

    public static void register(IEventBus modBus) {
        modBus.addListener((RegisterPayloadHandlersEvent event) -> event.registrar("1").playToClient(Local.TYPE,
                Local.CODEC, (p, ctx) -> ctx.enqueueWork(() -> handler.accept(p))));
    }
}
