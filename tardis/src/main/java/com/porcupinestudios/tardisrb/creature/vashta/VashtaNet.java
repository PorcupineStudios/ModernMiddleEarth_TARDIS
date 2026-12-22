package com.porcupinestudios.tardisrb.creature.vashta;

import com.porcupinestudios.tardisrb.TardisRB;
import java.util.function.Consumer;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.OnDatapackSyncEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

/** The talk with a hive: what it said and where things stand (to the client), what the player says (to the server). */
public final class VashtaNet {
    /**
     * @param suit the suit's entity id
     * @param name whose suit it is
     * @param said the hive's last words
     * @param anger 0 to 100
     * @param pledged whether this player's pledge holds
     * @param passage seconds of safe passage left
     * @param offering how much meat an offering takes
     */
    public record Talk(int suit, Component name, Component said, float anger, boolean pledged, int passage,
            int offering) implements CustomPacketPayload {
        public static final Type<Talk> TYPE = new Type<>(TardisRB.id("vashta_talk"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Talk> CODEC = StreamCodec.of((b, t) -> {
            b.writeVarInt(t.suit);
            ComponentSerialization.TRUSTED_STREAM_CODEC.encode(b, t.name);
            ComponentSerialization.TRUSTED_STREAM_CODEC.encode(b, t.said);
            b.writeFloat(t.anger);
            b.writeBoolean(t.pledged);
            b.writeVarInt(t.passage);
            b.writeVarInt(t.offering);
        }, b -> new Talk(b.readVarInt(), ComponentSerialization.TRUSTED_STREAM_CODEC.decode(b),
                ComponentSerialization.TRUSTED_STREAM_CODEC.decode(b), b.readFloat(), b.readBoolean(), b.readVarInt(),
                b.readVarInt()));

        @Override
        public Type<Talk> type() {
            return TYPE;
        }
    }

    public record Say(int suit, int topic) implements CustomPacketPayload {
        public static final Type<Say> TYPE = new Type<>(TardisRB.id("vashta_say"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Say> CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, Say::suit, ByteBufCodecs.VAR_INT, Say::topic, Say::new);

        @Override
        public Type<Say> type() {
            return TYPE;
        }
    }

    /** The server's numbers, which the client draws and aims with. Sent on joining and after {@code /reload}. */
    public record Numbers(VashtaTuning tuning) implements CustomPacketPayload {
        public static final Type<Numbers> TYPE = new Type<>(TardisRB.id("vashta_numbers"));
        public static final StreamCodec<io.netty.buffer.ByteBuf, Numbers> CODEC =
                ByteBufCodecs.fromCodec(VashtaTuning.CODEC).map(Numbers::new, Numbers::tuning);

        @Override
        public Type<Numbers> type() {
            return TYPE;
        }
    }

    /** Set by the client. */
    public static Consumer<Talk> clientHandler = t -> { };

    private VashtaNet() {}

    static void register(IEventBus modBus) {
        modBus.addListener((RegisterPayloadHandlersEvent e) -> {
            var r = e.registrar("1");
            r.playToClient(Talk.TYPE, Talk.CODEC, (t, ctx) -> ctx.enqueueWork(() -> clientHandler.accept(t)));
            r.playToClient(Numbers.TYPE, Numbers.CODEC, (n, ctx) -> ctx.enqueueWork(() ->
                    VashtaTuning.remote = n.tuning()));
            r.playToServer(Say.TYPE, Say.CODEC, (s, ctx) -> ctx.enqueueWork(() -> {
                if (ctx.player() instanceof ServerPlayer p) {
                    Parley.say(p, s.suit(), s.topic());
                }
            }));
        });
        NeoForge.EVENT_BUS.addListener((OnDatapackSyncEvent e) -> e.getRelevantPlayers().forEach(p ->
                PacketDistributor.sendToPlayer(p, new Numbers(VashtaTuning.get()))));
    }
}
