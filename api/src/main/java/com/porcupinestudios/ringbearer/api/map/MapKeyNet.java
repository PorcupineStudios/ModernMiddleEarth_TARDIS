package com.porcupinestudios.ringbearer.api.map;

import com.porcupinestudios.ringbearer.api.RingBearerApi;
import com.porcupinestudios.ringbearer.api.provider.MapProvider;
import com.porcupinestudios.ringbearer.api.provider.Providers;
import io.netty.buffer.ByteBuf;
import java.util.Optional;
import java.util.function.Consumer;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

/**
 * The shared map key's packets: the client (key M, {@code client/MapKey}) asks for a map and the server sends the
 * player's {@link MapRules}, then opens the map that fits where the player is ({@link Providers#mapFor}). Where no mod
 * has a map, the client opens the API's ink map of the explored chunks alone ({@link OpenInkMap}): every dimension has
 * a map.
 */
public final class MapKeyNet {
    /** Set by the client: the server's rules arrived. Does nothing on a dedicated server. */
    public static Consumer<MapRules> rulesHandler = r -> { };
    /** Set by the client: open the ink map with no mod's painted map. */
    public static Runnable openInkHandler = () -> { };

    private MapKeyNet() {}

    public static void register(IEventBus modBus) {
        modBus.addListener((RegisterPayloadHandlersEvent e) -> {
            var r = e.registrar("1");
            r.playToServer(OpenMap.TYPE, OpenMap.CODEC, (p, ctx) -> ctx.enqueueWork(() -> {
                if (ctx.player() instanceof ServerPlayer sp) {
                    open(sp);
                }
            }));
            r.playToClient(MapRules.TYPE, MapRules.CODEC, (p, ctx) -> ctx.enqueueWork(() -> rulesHandler.accept(p)));
            r.playToClient(OpenInkMap.TYPE, OpenInkMap.CODEC, (p, ctx) -> ctx.enqueueWork(() -> openInkHandler.run()));
        });
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedInEvent e) -> {
            if (e.getEntity() instanceof ServerPlayer sp) {
                sendRules(sp);
            }
        });
    }

    /** Sends the player's rules, if their client has the API (never to a GameTest's mock player). */
    public static void sendRules(ServerPlayer player) {
        send(player, MapRules.of(player));
    }

    private static void send(ServerPlayer player, CustomPacketPayload payload) {
        if (player.connection != null && player.connection.hasChannel(payload)) {
            PacketDistributor.sendToPlayer(player, payload);
        }
    }

    /**
     * Opens the map that fits where the player is, else the ink map alone. False (and a message) only when the rules
     * hide the map from this player.
     */
    public static boolean open(ServerPlayer player) {
        MapRules rules = MapRules.of(player);
        send(player, rules);
        if (!rules.shows(MapAccess.MAP)) {
            player.displayClientMessage(net.minecraft.network.chat.Component.translatableWithFallback(
                    "message.ringbearer_api.no_map", "You have no map of this place"), true);
            return false;
        }
        Optional<MapProvider> map = Providers.mapFor(player);
        if (map.isPresent()) {
            map.get().open(player);
        } else {
            send(player, new OpenInkMap());
        }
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

    /** Server: no mod has a map of this place; open the ink map of the explored chunks. */
    public record OpenInkMap() implements CustomPacketPayload {
        public static final Type<OpenInkMap> TYPE = new Type<>(RingBearerApi.id("open_ink_map"));
        public static final StreamCodec<ByteBuf, OpenInkMap> CODEC = StreamCodec.unit(new OpenInkMap());

        @Override
        public Type<OpenInkMap> type() {
            return TYPE;
        }
    }
}
