package com.porcupinestudios.ringbearer.api.time;

import com.porcupinestudios.ringbearer.api.RingBearerApi;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

/** Sends clients the world's {@link DayModel}, so their sun is warped as the server's is. */
public final class ClockNet {
    private static DayModel sent;

    private ClockNet() {}

    /** The model, as the client gets it. */
    public record Model(DayModel model) implements CustomPacketPayload {
        public static final Type<Model> TYPE = new Type<>(RingBearerApi.id("day_model"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Model> CODEC = ByteBufCodecs
                .fromCodecWithRegistries(DayModel.CODEC).map(Model::new, Model::model);

        @Override
        public Type<Model> type() {
            return TYPE;
        }
    }

    public static void register(IEventBus modBus, IEventBus gameBus) {
        modBus.addListener((RegisterPayloadHandlersEvent e) -> e.registrar("1").optional()
                .playToClient(Model.TYPE, Model.CODEC, (p, ctx) -> SunMath.setClientModel(p.model())));
        gameBus.addListener((PlayerEvent.PlayerLoggedInEvent e) -> {
            if (e.getEntity() instanceof ServerPlayer p) {
                send(p, WorldClock.currentModel());
            }
        });
        gameBus.addListener((ServerTickEvent.Post e) -> {
            if (e.getServer().getTickCount() % 20 == 0) {
                broadcastIfChanged(e.getServer());
            }
        });
    }

    private static void broadcastIfChanged(MinecraftServer server) {
        DayModel now = WorldClock.currentModel();
        if (!now.equals(sent)) {
            sent = now;
            for (ServerPlayer p : server.getPlayerList().getPlayers()) {
                send(p, now);
            }
        }
    }

    private static void send(ServerPlayer p, DayModel model) {
        if (p.connection.hasChannel(Model.TYPE)) {
            PacketDistributor.sendToPlayer(p, new Model(model));
        }
    }
}
