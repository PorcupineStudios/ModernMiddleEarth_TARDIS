package com.porcupinestudios.ringbearer.api.map;

import com.porcupinestudios.ringbearer.api.RingBearerApi;
import com.porcupinestudios.ringbearer.api.provider.MapProvider;
import com.porcupinestudios.ringbearer.api.provider.Providers;
import io.netty.buffer.ByteBuf;
import java.util.Optional;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

/**
 * The shared map key's packet: the client (key M, {@code client/MapKey}) asks for a map and the server opens the one
 * that fits where the player is ({@link Providers#mapFor}), or says there is none.
 */
public final class MapKeyNet {
    private MapKeyNet() {}

    public static void register(IEventBus modBus) {
        modBus.addListener((RegisterPayloadHandlersEvent e) -> e.registrar("1").playToServer(OpenMap.TYPE,
                OpenMap.CODEC, (p, ctx) -> ctx.enqueueWork(() -> {
                    if (ctx.player() instanceof ServerPlayer sp) {
                        open(sp);
                    }
                })));
    }

    /** Opens the map that fits where the player is; false (and a message) when there is none. */
    public static boolean open(ServerPlayer player) {
        Optional<MapProvider> map = Providers.mapFor(player);
        if (map.isEmpty()) {
            player.displayClientMessage(Component.translatableWithFallback("message.ringbearer_api.no_map",
                    "There is no map of this place"), true);
            return false;
        }
        map.get().open(player);
        return true;
    }

    /** Client asks for the map of where the player is. */
    public record OpenMap() implements CustomPacketPayload {
        public static final Type<OpenMap> TYPE = new Type<>(RingBearerApi.id("open_map"));
        public static final StreamCodec<ByteBuf, OpenMap> CODEC = StreamCodec.unit(new OpenMap());

        @Override
        public Type<OpenMap> type() {
            return TYPE;
        }
    }
}
